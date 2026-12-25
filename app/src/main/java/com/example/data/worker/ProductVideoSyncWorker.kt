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
import com.example.data.model.ProductVideo
import com.example.data.remote.CloudinaryUploadOutcome
import com.example.data.remote.CloudinaryVideoUploader
import com.example.util.ProductVideoProcessor
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

class ProductVideoSyncWorker(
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
        val rows = dao.getPendingVideoUploadsForProduct(productId)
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
                        "videos" to emptyList<Map<String, Any>>(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                val latest = dao.getPendingVideoUploadById(clearRow.uploadId)
                if (latest?.action == PhotoSyncAction.CLEAR_REMOTE_PHOTO.name) {
                    dao.deletePendingVideoUploadsForProduct(productId)
                    dao.updateProductVideos(productId, "[]")
                }
                Result.success()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is FirebaseFirestoreException &&
                    (e.code == FirebaseFirestoreException.Code.NOT_FOUND ||
                        e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
                ) {
                    dao.deletePendingVideoUploadsForProduct(productId)
                    Result.failure()
                } else {
                    Result.retry()
                }
            }
        }

        val uploader = CloudinaryVideoUploader()
        var hadPermanentFailure = false

        for (pending in rows) {
            if (pending.action != PhotoSyncAction.UPLOAD.name) continue
            val file = File(pending.localFilePath)
            if (!file.exists() || file.length() <= 0L) {
                dao.deletePendingVideoUploadById(pending.uploadId)
                continue
            }

            dao.upsertPendingVideoUpload(
                pending.copy(
                    status = PhotoSyncStatus.UPLOADING.name,
                    errorMessage = null,
                    updatedAtMillis = System.currentTimeMillis(),
                )
            )

            when (
                val outcome = uploader.upload(
                    videoFile = file,
                    fallbackDurationMs = pending.durationMs,
                    fallbackSizeBytes = pending.sizeBytes,
                )
            ) {
                is CloudinaryUploadOutcome.Success -> {
                    val latestRow = dao.getPendingVideoUploadById(pending.uploadId)
                    if (latestRow == null ||
                        latestRow.action != PhotoSyncAction.UPLOAD.name ||
                        latestRow.localFilePath != pending.localFilePath
                    ) {
                        return Result.success()
                    }

                    try {
                        val snapshot = docRef.get().await()
                        if (!snapshot.exists()) {
                            dao.deletePendingVideoUploadsForProduct(productId)
                            return Result.failure()
                        }

                        val compressedSizeBytes = uploader.prewarmAndMeasureWebmSize(
                            webmUrl = outcome.secureUrl,
                            fallbackSizeBytes = outcome.sizeBytes,
                        )
                        val remoteVideos = parseVideosFromSnapshot(snapshot.get("videos")).toMutableList()
                        val uploadedVideo = ProductVideo(
                            url = outcome.secureUrl,
                            thumbnailUrl = outcome.thumbnailUrl,
                            durationMs = outcome.durationMs.coerceIn(1L, ProductVideo.MAX_PRODUCT_VIDEO_DURATION_MS),
                            sizeBytes = compressedSizeBytes.coerceIn(1L, ProductVideo.MAX_PRODUCT_VIDEO_SIZE_BYTES),
                        )

                        if (remoteVideos.none { it.url == uploadedVideo.url }) {
                            val insertIdx = latestRow.sortOrder.coerceIn(0, remoteVideos.size)
                            remoteVideos.add(insertIdx, uploadedVideo)
                        }

                        val finalVideos = remoteVideos
                            .distinctBy { it.url }
                            .take(ProductVideo.MAX_VIDEOS_PER_PRODUCT)

                        docRef.update(
                            mapOf(
                                "videos" to finalVideos.map { it.toMap() },
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        ).await()

                        val latestAfterFirestore = dao.getPendingVideoUploadById(pending.uploadId)
                        if (latestAfterFirestore != null &&
                            latestAfterFirestore.action == PhotoSyncAction.UPLOAD.name &&
                            latestAfterFirestore.localFilePath == pending.localFilePath
                        ) {
                            dao.deletePendingVideoUploadById(pending.uploadId)
                            dao.updateProductVideos(
                                productId = productId,
                                videosJson = serializeVideosJson(finalVideos),
                            )
                            ProductVideoProcessor.deleteStagedFile(pending.localFilePath)
                            if (pending.thumbnailPath.isNotBlank()) {
                                ProductVideoProcessor.deleteStagedFile(pending.thumbnailPath)
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (e is FirebaseFirestoreException &&
                            (e.code == FirebaseFirestoreException.Code.NOT_FOUND ||
                                e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
                        ) {
                            dao.upsertPendingVideoUpload(
                                pending.copy(
                                    status = PhotoSyncStatus.FAILED.name,
                                    errorMessage = e.localizedMessage ?: "Sin permisos para actualizar el producto.",
                                    updatedAtMillis = System.currentTimeMillis(),
                                )
                            )
                            hadPermanentFailure = true
                        } else {
                            dao.upsertPendingVideoUpload(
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

                is CloudinaryUploadOutcome.RetryableFailure -> {
                    dao.upsertPendingVideoUpload(
                        pending.copy(
                            status = PhotoSyncStatus.PENDING.name,
                            errorMessage = outcome.reason,
                            updatedAtMillis = System.currentTimeMillis(),
                        )
                    )
                    return Result.retry()
                }

                is CloudinaryUploadOutcome.PermanentFailure -> {
                    dao.upsertPendingVideoUpload(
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

    private fun parseVideosFromSnapshot(raw: Any?): List<ProductVideo> {
        val list = raw as? List<*> ?: return emptyList()
        return list.mapNotNull { entry ->
            val map = entry as? Map<*, *> ?: return@mapNotNull null
            val url = (map["url"] as? String)?.trim().orEmpty()
            if (url.isBlank()) return@mapNotNull null
            val thumb = (map["thumbnailUrl"] as? String)?.trim().orEmpty()
            val durationMs = (map["durationMs"] as? Number)?.toLong() ?: 0L
            val sizeBytes = (map["sizeBytes"] as? Number)?.toLong() ?: 0L
            ProductVideo(
                url = url,
                thumbnailUrl = thumb,
                durationMs = durationMs.coerceIn(1L, ProductVideo.MAX_PRODUCT_VIDEO_DURATION_MS),
                sizeBytes = sizeBytes.coerceIn(1L, ProductVideo.MAX_PRODUCT_VIDEO_SIZE_BYTES),
            )
        }
    }

    private fun serializeVideosJson(videos: List<ProductVideo>): String {
        val arr = JSONArray()
        videos.forEach { v ->
            arr.put(
                JSONObject().apply {
                    put("url", v.url)
                    put("thumbnailUrl", v.thumbnailUrl)
                    put("durationMs", v.durationMs)
                    put("sizeBytes", v.sizeBytes)
                }
            )
        }
        return arr.toString()
    }

    companion object {
        const val KEY_STORE_ID = "store_id"
        const val KEY_PRODUCT_ID = "product_id"
    }
}

object ProductVideoSyncScheduler {
    fun uniqueWorkName(productId: String): String = "product_video_sync_$productId"
    fun storeTag(storeId: String): String = "video_sync_store_$storeId"

    fun enqueue(context: Context, storeId: String, productId: String) {
        if (storeId.isBlank() || productId.isBlank()) return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<ProductVideoSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .addTag(storeTag(storeId))
            .setInputData(
                workDataOf(
                    ProductVideoSyncWorker.KEY_STORE_ID to storeId,
                    ProductVideoSyncWorker.KEY_PRODUCT_ID to productId,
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
