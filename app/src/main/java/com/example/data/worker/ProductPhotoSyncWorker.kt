package com.example.data.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.R
import com.example.data.local.KobaltDatabase
import com.example.data.local.PhotoSyncAction
import com.example.data.local.PhotoSyncStatus
import com.example.data.remote.ImgBbUploadOutcome
import com.example.data.remote.ImgBbUploader
import com.example.util.ProductImageProcessor
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import java.io.File
import java.util.concurrent.TimeUnit

class ProductPhotoSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val storeId = inputData.getString(KEY_STORE_ID).orEmpty()
        val productId = inputData.getString(KEY_PRODUCT_ID).orEmpty()
        if (storeId.isBlank() || productId.isBlank()) {
            return Result.failure()
        }

        val dao = KobaltDatabase.getInstance(applicationContext).cacheDao()
        val rows = dao.getPendingPhotoUploadsForProduct(productId)
            .filter { it.storeId == storeId }
        if (rows.isEmpty()) {
            return Result.success()
        }

        if (Firebase.auth.currentUser == null) {
            return Result.retry()
        }

        val db = FirebaseFirestore.getInstance(
            applicationContext.getString(R.string.firestore_database_id)
        )
        val docRef = db.collection("stores").document(storeId)
            .collection("products").document(productId)

        val clearRow = rows.firstOrNull { it.action == PhotoSyncAction.CLEAR_REMOTE_PHOTO.name }
        if (clearRow != null) {
            return try {
                docRef.update(
                    mapOf(
                        "photoUri" to FieldValue.delete(),
                        "photoUris" to emptyList<String>(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                val latest = dao.getPendingPhotoUploadById(clearRow.uploadId)
                if (latest?.action == PhotoSyncAction.CLEAR_REMOTE_PHOTO.name) {
                    dao.deletePendingPhotoUploadsForProduct(productId)
                    dao.updateProductGallery(productId, null, "[]")
                }
                Result.success()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is FirebaseFirestoreException &&
                    (e.code == FirebaseFirestoreException.Code.NOT_FOUND ||
                        e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
                ) {
                    dao.deletePendingPhotoUploadsForProduct(productId)
                    Result.failure()
                } else {
                    Result.retry()
                }
            }
        }

        val uploader = ImgBbUploader()
        var hadPermanentFailure = false

        for (pending in rows) {
            if (pending.action != PhotoSyncAction.UPLOAD.name) continue
            val file = File(pending.localFilePath)
            if (!file.exists() || file.length() <= 0L) {
                dao.deletePendingPhotoUploadById(pending.uploadId)
                continue
            }

            dao.upsertPendingPhotoUpload(
                pending.copy(
                    status = PhotoSyncStatus.UPLOADING.name,
                    errorMessage = null,
                    updatedAtMillis = System.currentTimeMillis(),
                )
            )

            when (val outcome = uploader.upload(file, imageName = "kobalt_${storeId}_${productId}_${pending.sortOrder}")) {
                is ImgBbUploadOutcome.Success -> {
                    val latestRow = dao.getPendingPhotoUploadById(pending.uploadId)
                    if (latestRow == null ||
                        latestRow.action != PhotoSyncAction.UPLOAD.name ||
                        latestRow.localFilePath != pending.localFilePath
                    ) {
                        // Superseded by a newer product save.
                        return Result.success()
                    }

                    try {
                        val snapshot = docRef.get().await()
                        if (!snapshot.exists()) {
                            dao.deletePendingPhotoUploadsForProduct(productId)
                            return Result.failure()
                        }

                        val existingRemoteList = (snapshot.get("photoUris") as? List<*>)
                            ?.mapNotNull { it as? String }
                            ?.map { it.trim() }
                            ?.filter { it.isNotBlank() }
                            ?: emptyList()
                        val existingRemoteCover = snapshot.getString("photoUri")?.trim()?.takeIf { it.isNotBlank() }

                        val mergedGallery = buildList {
                            if (existingRemoteCover != null && existingRemoteCover !in existingRemoteList) {
                                add(existingRemoteCover)
                            }
                            addAll(existingRemoteList)
                        }.distinct().toMutableList()

                        if (outcome.imageUrl !in mergedGallery) {
                            val insertIdx = latestRow.sortOrder.coerceIn(0, mergedGallery.size)
                            mergedGallery.add(insertIdx, outcome.imageUrl)
                        }

                        val finalGallery = mergedGallery.distinct().take(500).map { it.take(2000) }
                        val finalCover = if (latestRow.isCover) {
                            outcome.imageUrl.take(2000)
                        } else {
                            existingRemoteCover?.take(2000) ?: finalGallery.firstOrNull()
                        }

                        val updateMap = mutableMapOf<String, Any>(
                            "photoUris" to finalGallery,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                        if (finalCover != null) {
                            updateMap["photoUri"] = finalCover
                        }
                        docRef.update(updateMap).await()

                        val latestAfterFirestore = dao.getPendingPhotoUploadById(pending.uploadId)
                        if (latestAfterFirestore != null &&
                            latestAfterFirestore.action == PhotoSyncAction.UPLOAD.name &&
                            latestAfterFirestore.localFilePath == pending.localFilePath
                        ) {
                            dao.deletePendingPhotoUploadById(pending.uploadId)
                            dao.updateProductGallery(
                                productId = productId,
                                photoUri = finalCover,
                                photoUrisJson = serializeStringsJson(finalGallery),
                            )
                            ProductImageProcessor.deleteStagedFile(pending.localFilePath)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (e is FirebaseFirestoreException &&
                            (e.code == FirebaseFirestoreException.Code.NOT_FOUND ||
                                e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
                        ) {
                            dao.upsertPendingPhotoUpload(
                                pending.copy(
                                    status = PhotoSyncStatus.FAILED.name,
                                    errorMessage = e.localizedMessage ?: "Sin permisos para actualizar el producto.",
                                    updatedAtMillis = System.currentTimeMillis(),
                                )
                            )
                            hadPermanentFailure = true
                        } else {
                            dao.upsertPendingPhotoUpload(
                                pending.copy(
                                    status = PhotoSyncStatus.PENDING.name,
                                    errorMessage = e.localizedMessage,
                                    updatedAtMillis = System.currentTimeMillis(),
                                )
                            )
                            return Result.retry()
                        }
                    }
                }

                is ImgBbUploadOutcome.RetryableFailure -> {
                    dao.upsertPendingPhotoUpload(
                        pending.copy(
                            status = PhotoSyncStatus.PENDING.name,
                            errorMessage = outcome.reason,
                            updatedAtMillis = System.currentTimeMillis(),
                        )
                    )
                    return Result.retry()
                }

                is ImgBbUploadOutcome.PermanentFailure -> {
                    dao.upsertPendingPhotoUpload(
                        pending.copy(
                            status = PhotoSyncStatus.FAILED.name,
                            errorMessage = outcome.reason,
                            updatedAtMillis = System.currentTimeMillis(),
                        )
                    )
                    hadPermanentFailure = true
                }
            }
        }

        return if (hadPermanentFailure) Result.failure() else Result.success()
    }

    private fun serializeStringsJson(values: List<String>): String {
        val arr = JSONArray()
        values.forEach { arr.put(it) }
        return arr.toString()
    }

    companion object {
        const val KEY_STORE_ID = "store_id"
        const val KEY_PRODUCT_ID = "product_id"
    }
}

object ProductPhotoSyncScheduler {
    fun uniqueWorkName(productId: String): String = "product_photo_sync_$productId"
    fun storeTag(storeId: String): String = "photo_sync_store_$storeId"

    fun enqueue(context: Context, storeId: String, productId: String) {
        if (storeId.isBlank() || productId.isBlank()) return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<ProductPhotoSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .addTag(storeTag(storeId))
            .setInputData(
                workDataOf(
                    ProductPhotoSyncWorker.KEY_STORE_ID to storeId,
                    ProductPhotoSyncWorker.KEY_PRODUCT_ID to productId,
                )
            )
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            uniqueWorkName(productId),
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun cancelForProduct(context: Context, productId: String) {
        if (productId.isBlank()) return
        runCatching {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(uniqueWorkName(productId))
        }
    }

    fun cancelForStore(context: Context, storeId: String) {
        if (storeId.isBlank()) return
        runCatching {
            WorkManager.getInstance(context.applicationContext)
                .cancelAllWorkByTag(storeTag(storeId))
        }
    }
}
