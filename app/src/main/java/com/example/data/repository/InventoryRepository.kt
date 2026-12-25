package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import com.example.R
import com.example.data.local.CachedProductEntity
import com.example.data.local.KobaltDatabase
import com.example.data.local.PendingPhotoUploadEntity
import com.example.data.local.PendingVideoUploadEntity
import com.example.data.local.PhotoSyncAction
import com.example.data.local.PhotoSyncStatus
import com.example.data.model.AppNotification
import com.example.data.model.DiscountType
import com.example.data.model.NotificationCategory
import com.example.data.model.Product
import com.example.data.model.ProductVariant
import com.example.data.model.ProductVideo
import com.example.data.model.Store
import com.example.data.worker.ProductPhotoSyncScheduler
import com.example.data.worker.ProductVideoSyncScheduler
import com.example.util.NotificationHelper
import com.example.util.OperationType
import com.example.util.ProductImageProcessor
import com.example.util.ProductVideoProcessor
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class InventoryRepository(
    private val db: FirebaseFirestore,
    private val appContext: Context,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        appContext = context.applicationContext,
    )

    private val cacheDao by lazy { KobaltDatabase.getInstance(appContext).cacheDao() }
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun isNetworkConnected(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Usuario no autenticado con Google")

    fun observePendingPhotoUploads(storeId: String): Flow<List<PendingPhotoUploadEntity>> {
        return cacheDao.observePendingPhotoUploads(storeId)
    }

    fun observePendingVideoUploads(storeId: String): Flow<List<PendingVideoUploadEntity>> {
        return cacheDao.observePendingVideoUploads(storeId)
    }

    fun observeProducts(storeId: String, uid: String): Flow<List<Product>> = flow {
        val signedUid = requireUserId()
        check(signedUid == uid)
        val path = "stores/$storeId/products"
        val firestoreProductsFlow = db.collection("stores").document(storeId).collection("products")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snapshot ->
                val list = snapshot.toObjects(
                    Product::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.name.lowercase() }
                runCatching { syncProductsToRoom(storeId, list) }
                list
            }
            .catch { error ->
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(error, OperationType.LIST, path)
                }
                throw error
            }

        emitAll(
            combine(
                firestoreProductsFlow,
                cacheDao.observePendingPhotoUploads(storeId).catch { err ->
                    android.util.Log.w("InventoryRepository", "observePendingPhotoUploads failed for $storeId", err)
                    emit(emptyList())
                },
                cacheDao.observePendingVideoUploads(storeId).catch { err ->
                    android.util.Log.w("InventoryRepository", "observePendingVideoUploads failed for $storeId", err)
                    emit(emptyList())
                },
            ) { remoteList, pendingPhotos, pendingVideos ->
                mergePendingVideos(mergePendingPhotos(remoteList, pendingPhotos), pendingVideos)
            }
        )
    }

    fun observeOfflineCachedProducts(storeId: String): Flow<List<Product>> {
        return combine(
            cacheDao.observeProducts(storeId),
            cacheDao.observePendingPhotoUploads(storeId).catch { err ->
                android.util.Log.w("InventoryRepository", "offline observePendingPhotoUploads failed for $storeId", err)
                emit(emptyList())
            },
            cacheDao.observePendingVideoUploads(storeId).catch { err ->
                android.util.Log.w("InventoryRepository", "offline observePendingVideoUploads failed for $storeId", err)
                emit(emptyList())
            },
        ) { entities, pendingPhotos, pendingVideos ->
            val mapped = entities.map { entity ->
                val cachedGallery = parseStringListJson(entity.photoUrisJson)
                val coverUri = entity.photoUri?.takeIf { it.isNotBlank() } ?: cachedGallery.firstOrNull()
                Product(
                    id = entity.id,
                    storeId = entity.storeId,
                    name = entity.name,
                    sku = entity.sku,
                    barcode = entity.barcode,
                    category = entity.category,
                    photoUri = coverUri,
                    photoUris = buildList {
                        if (coverUri != null && coverUri !in cachedGallery) add(coverUri)
                        addAll(cachedGallery)
                    }.distinct(),
                    videos = parseVideosJson(entity.videosJson),
                    basePriceExclTax = entity.basePriceExclTax,
                    unitCostUsd = entity.unitCostUsd,
                    discountEnabled = entity.discountEnabled,
                    discountType = entity.discountType,
                    discountValue = entity.discountValue,
                    totalStock = entity.totalStock,
                    lowStockThreshold = entity.lowStockThreshold,
                    hasVariants = entity.variantsJson != "[]",
                    variants = parseVariantsJson(entity.variantsJson),
                )
            }
            mergePendingVideos(mergePendingPhotos(mapped, pendingPhotos), pendingVideos)
        }
    }

    private fun mergePendingPhotos(
        products: List<Product>,
        pendingList: List<PendingPhotoUploadEntity>,
    ): List<Product> {
        if (pendingList.isEmpty()) return products
        val byProductId = pendingList.groupBy { it.productId }
        return products.map { product ->
            val pendingForProduct = byProductId[product.id]
                ?.sortedWith(compareBy<PendingPhotoUploadEntity> { it.sortOrder }.thenBy { it.updatedAtMillis })
                ?: return@map product

            if (pendingForProduct.any { it.action == PhotoSyncAction.CLEAR_REMOTE_PHOTO.name }) {
                return@map product.copy(photoUri = null, photoUris = emptyList())
            }

            val mergedGallery = product.resolvedPhotoUris().toMutableList()
            var pendingCoverUri: String? = null

            pendingForProduct.forEach { pending ->
                if (pending.action == PhotoSyncAction.UPLOAD.name) {
                    val file = File(pending.localFilePath)
                    if (file.exists() && file.length() > 0L) {
                        val localUri = ProductImageProcessor.toLocalFileUri(file.absolutePath)
                        if (localUri !in mergedGallery) {
                            val insertIdx = pending.sortOrder.coerceIn(0, mergedGallery.size)
                            mergedGallery.add(insertIdx, localUri)
                        }
                        if (pending.isCover) {
                            pendingCoverUri = localUri
                        }
                    }
                }
            }

            val finalGallery = mergedGallery.distinct()
            val finalCover = pendingCoverUri
                ?: product.resolvedCoverPhotoUri()
                ?: finalGallery.firstOrNull()

            product.copy(
                photoUri = finalCover,
                photoUris = finalGallery,
            )
        }
    }

    private fun mergePendingVideos(
        products: List<Product>,
        pendingList: List<PendingVideoUploadEntity>,
    ): List<Product> {
        if (pendingList.isEmpty()) return products
        val byProductId = pendingList.groupBy { it.productId }
        return products.map { product ->
            val pendingForProduct = byProductId[product.id]
                ?.sortedWith(compareBy<PendingVideoUploadEntity> { it.sortOrder }.thenBy { it.updatedAtMillis })
                ?: return@map product

            if (pendingForProduct.any { it.action == PhotoSyncAction.CLEAR_REMOTE_PHOTO.name }) {
                return@map product.copy(videos = emptyList())
            }

            val mergedVideos = product.resolvedVideos().toMutableList()
            pendingForProduct.forEach { pending ->
                if (pending.action == PhotoSyncAction.UPLOAD.name) {
                    val file = File(pending.localFilePath)
                    if (file.exists() && file.length() > 0L) {
                        val localUri = ProductVideoProcessor.toLocalFileUri(file.absolutePath)
                        val thumbUri = pending.thumbnailPath
                            .takeIf { it.isNotBlank() && File(it).exists() }
                            ?.let { ProductVideoProcessor.toLocalFileUri(it) }
                            .orEmpty()
                        if (mergedVideos.none { it.url == localUri }) {
                            val insertIdx = pending.sortOrder.coerceIn(0, mergedVideos.size)
                            mergedVideos.add(
                                insertIdx,
                                ProductVideo(
                                    url = localUri,
                                    thumbnailUrl = thumbUri,
                                    durationMs = pending.durationMs,
                                    sizeBytes = pending.sizeBytes,
                                ),
                            )
                        }
                    }
                }
            }

            product.copy(
                videos = mergedVideos
                    .distinctBy { it.url }
                    .take(ProductVideo.MAX_VIDEOS_PER_PRODUCT),
            )
        }
    }

    private data class ResolvedGalleryEntry(
        val resolvedUri: String,
        val localFilePath: String?,
        val isCover: Boolean,
        val sortOrder: Int,
    )

    private data class ResolvedVideoEntry(
        val video: ProductVideo,
        val localFilePath: String?,
        val localThumbnailPath: String,
        val sortOrder: Int,
    )

    suspend fun saveProduct(
        store: Store,
        existingProductId: String?,
        product: Product,
        previousRemotePhotoUrl: String? = null,
        hadPreviousRemotePhotos: Boolean = !previousRemotePhotoUrl.isNullOrBlank(),
        hadPreviousRemoteVideos: Boolean = false,
        includeCostField: Boolean = true,
        includeDiscountFields: Boolean = includeCostField,
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (store.id.isBlank()) {
            return Result.failure(IllegalStateException("Tienda activa no disponible"))
        }
        val isCreate = existingProductId.isNullOrBlank()
        val colRef = db.collection("stores").document(store.id).collection("products")
        val docRef = if (isCreate) colRef.document() else colRef.document(existingProductId)
        val path = docRef.path

        return try {
            val memberUids = (store.memberUids + uid).distinct().take(25)
            val computedTotal = if (product.hasVariants && product.variants.isNotEmpty()) {
                product.variants.sumOf { it.stock.coerceAtLeast(0) }
            } else {
                product.totalStock.coerceAtLeast(0)
            }

            val resolvedDiscountType = product.resolvedDiscountType().name
            val sanitizedDiscountValue = when {
                !product.discountEnabled -> 0.0
                resolvedDiscountType == DiscountType.PERCENT.name -> product.discountValue.coerceIn(0.0, 100.0)
                else -> product.discountValue.coerceAtLeast(0.0)
            }
            val sanitizedDiscountEnabled = product.discountEnabled && sanitizedDiscountValue > 0.0

            val requestedGallery = product.resolvedPhotoUris()
            val requestedCover = product.resolvedCoverPhotoUri()
            val priorPendingList = runCatching { cacheDao.getPendingPhotoUploadsForProduct(docRef.id) }.getOrDefault(emptyList())

            val resolvedEntries = mutableListOf<ResolvedGalleryEntry>()
            requestedGallery.forEachIndexed { idx, rawUri ->
                val isSelectedCover = rawUri == requestedCover
                if (ProductImageProcessor.isRemoteHttpUrl(rawUri)) {
                    resolvedEntries.add(
                        ResolvedGalleryEntry(
                            resolvedUri = rawUri,
                            localFilePath = null,
                            isCover = isSelectedCover,
                            sortOrder = idx,
                        )
                    )
                } else if (ProductImageProcessor.isLocalPhotoReference(rawUri)) {
                    val resolvedPath = ProductImageProcessor.extractLocalFilePath(rawUri)
                        ?.takeIf { File(it).exists() }
                        ?: ProductImageProcessor.stageProductPhoto(appContext, store.id, Uri.parse(rawUri))
                            .getOrNull()?.filePath
                    if (!resolvedPath.isNullOrBlank()) {
                        resolvedEntries.add(
                            ResolvedGalleryEntry(
                                resolvedUri = ProductImageProcessor.toLocalFileUri(resolvedPath),
                                localFilePath = resolvedPath,
                                isCover = isSelectedCover,
                                sortOrder = idx,
                            )
                        )
                    }
                }
            }

            val cachedGalleryUris = resolvedEntries.map { it.resolvedUri }.distinct()
            val cachedCoverUri = resolvedEntries.firstOrNull { it.isCover }?.resolvedUri
                ?: cachedGalleryUris.firstOrNull()

            val firestoreRemoteGalleryUrls = resolvedEntries
                .filter { it.localFilePath == null && ProductImageProcessor.isRemoteHttpUrl(it.resolvedUri) }
                .map { it.resolvedUri.take(2000) }
                .distinct()
                .take(500)
            val firestoreCoverRemoteUrl = resolvedEntries
                .firstOrNull { it.isCover && it.localFilePath == null && ProductImageProcessor.isRemoteHttpUrl(it.resolvedUri) }
                ?.resolvedUri
                ?.take(2000)
                ?: firestoreRemoteGalleryUrls.firstOrNull()

            val shouldClearRemote = !isCreate && resolvedEntries.isEmpty()

            // Resolve product short .webm videos (remote Cloudinary URLs + staged local files)
            val requestedVideos = product.resolvedVideos()
            val priorPendingVideos = runCatching { cacheDao.getPendingVideoUploadsForProduct(docRef.id) }.getOrDefault(emptyList())
            val resolvedVideos = mutableListOf<ResolvedVideoEntry>()
            requestedVideos.forEachIndexed { idx, video ->
                val rawUrl = video.url.trim()
                if (ProductVideoProcessor.isRemoteHttpUrl(rawUrl)) {
                    resolvedVideos.add(
                        ResolvedVideoEntry(
                            video = video.copy(
                                url = rawUrl.take(2000),
                                thumbnailUrl = video.thumbnailUrl.trim().take(2000),
                                durationMs = video.durationMs.coerceIn(1L, ProductVideo.MAX_PRODUCT_VIDEO_DURATION_MS),
                                sizeBytes = video.sizeBytes.coerceIn(1L, ProductVideo.MAX_PRODUCT_VIDEO_SIZE_BYTES),
                            ),
                            localFilePath = null,
                            localThumbnailPath = "",
                            sortOrder = idx,
                        )
                    )
                } else if (ProductVideoProcessor.isLocalVideoReference(rawUrl)) {
                    val localPath = ProductVideoProcessor.extractLocalFilePath(rawUrl)
                        ?.takeIf { File(it).exists() && File(it).length() > 0L }
                    if (localPath != null) {
                        val thumbPath = ProductVideoProcessor.extractLocalFilePath(video.thumbnailUrl)
                            ?.takeIf { File(it).exists() }
                            .orEmpty()
                        resolvedVideos.add(
                            ResolvedVideoEntry(
                                video = video.copy(
                                    url = ProductVideoProcessor.toLocalFileUri(localPath),
                                    thumbnailUrl = if (thumbPath.isNotBlank()) ProductVideoProcessor.toLocalFileUri(thumbPath) else "",
                                    durationMs = video.durationMs.coerceIn(1L, ProductVideo.MAX_PRODUCT_VIDEO_DURATION_MS),
                                    sizeBytes = video.sizeBytes.coerceIn(1L, ProductVideo.MAX_PRODUCT_VIDEO_SIZE_BYTES),
                                ),
                                localFilePath = localPath,
                                localThumbnailPath = thumbPath,
                                sortOrder = idx,
                            )
                        )
                    }
                }
            }
            val cachedVideoModels = resolvedVideos.map { it.video }.distinctBy { it.url }.take(ProductVideo.MAX_VIDEOS_PER_PRODUCT)
            val firestoreRemoteVideos = resolvedVideos
                .filter { it.localFilePath == null && it.video.url.startsWith("https://", ignoreCase = true) }
                .map { it.video }
                .distinctBy { it.url }
                .take(ProductVideo.MAX_VIDEOS_PER_PRODUCT)
            val shouldClearRemoteVideos = !isCreate && resolvedVideos.isEmpty()

            val cachedEntity = CachedProductEntity(
                id = docRef.id,
                storeId = store.id,
                name = product.name.ifBlank { "Producto" }.take(140),
                sku = product.sku.ifBlank { "SKU-001" }.take(64),
                barcode = product.barcode.take(128),
                category = product.category.ifBlank { "General" }.take(64),
                basePriceExclTax = product.basePriceExclTax.coerceAtLeast(0.0),
                totalStock = computedTotal.coerceIn(0, 1000000),
                lowStockThreshold = product.lowStockThreshold.coerceIn(0, 10000),
                variantsJson = serializeVariantsJson(if (product.hasVariants) product.variants.take(40) else emptyList()),
                updatedAtMillis = System.currentTimeMillis(),
                photoUri = cachedCoverUri,
                photoUrisJson = serializeStringListJson(cachedGalleryUris),
                unitCostUsd = product.unitCostUsd.coerceAtLeast(0.0),
                discountEnabled = if (includeDiscountFields) sanitizedDiscountEnabled else if (isCreate) false else product.discountEnabled,
                discountType = if (includeDiscountFields) resolvedDiscountType else if (isCreate) DiscountType.PERCENT.name else product.resolvedDiscountType().name,
                discountValue = if (includeDiscountFields) sanitizedDiscountValue else if (isCreate) 0.0 else product.discountValue,
                videosJson = serializeVideosJson(cachedVideoModels),
            )
            runCatching { cacheDao.upsertProducts(listOf(cachedEntity)) }

            val writeTask = if (isCreate) {
                val toSave = product.copy(
                    storeId = store.id,
                    memberUids = memberUids,
                    photoUri = firestoreCoverRemoteUrl,
                    photoUris = firestoreRemoteGalleryUrls,
                    videos = firestoreRemoteVideos,
                    unitCostUsd = if (includeCostField) product.unitCostUsd.coerceAtLeast(0.0) else 0.0,
                    discountEnabled = if (includeDiscountFields) sanitizedDiscountEnabled else false,
                    discountType = if (includeDiscountFields) resolvedDiscountType else DiscountType.PERCENT.name,
                    discountValue = if (includeDiscountFields) sanitizedDiscountValue else 0.0,
                    totalStock = computedTotal,
                )
                docRef.set(toSave.toCreateMap())
            } else {
                val updates = buildMap<String, Any> {
                    put("memberUids", memberUids)
                    put("barcode", product.barcode.take(128))
                    put("barcodeFormat", product.barcodeFormat)
                    put("sku", product.sku.ifBlank { "SKU-001" }.take(64))
                    put("name", product.name.ifBlank { "Producto" }.take(140))
                    product.description?.takeIf { it.isNotBlank() }?.let { put("description", it.take(1000)) }
                    put("category", product.category.ifBlank { "General" }.take(64))
                    if (firestoreCoverRemoteUrl != null) {
                        put("photoUri", firestoreCoverRemoteUrl)
                    } else {
                        put("photoUri", FieldValue.delete())
                    }
                    put("photoUris", firestoreRemoteGalleryUrls)
                    put("videos", firestoreRemoteVideos.map { it.toMap() })
                    put("basePriceExclTax", product.basePriceExclTax.coerceAtLeast(0.0))
                    if (includeCostField) {
                        put("unitCostUsd", product.unitCostUsd.coerceAtLeast(0.0))
                    }
                    if (includeDiscountFields) {
                        put("discountEnabled", sanitizedDiscountEnabled)
                        put("discountType", resolvedDiscountType)
                        put("discountValue", sanitizedDiscountValue)
                    }
                    put("taxExempt", product.taxExempt)
                    put("lowStockThreshold", product.lowStockThreshold.coerceIn(0, 10000))
                    put("hasVariants", product.hasVariants)
                    put("variants", product.variants.take(40).map { it.toMap() })
                    put("totalStock", computedTotal.coerceIn(0, 1000000))
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updates)
            }

            writeTask.addOnFailureListener { err ->
                handleFirestoreError(err, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            }

            if (isNetworkConnected()) {
                withTimeoutOrNull(350L) {
                    writeTask.await()
                }
            }

            val pendingLocalEntries = resolvedEntries.filter { !it.localFilePath.isNullOrBlank() }
            val activeStagedPaths = pendingLocalEntries.mapNotNull { it.localFilePath }.toSet()
            priorPendingList.forEach { prev ->
                if (prev.localFilePath.isNotBlank() && prev.localFilePath !in activeStagedPaths) {
                    ProductImageProcessor.deleteStagedFile(prev.localFilePath)
                }
            }
            runCatching { cacheDao.deletePendingPhotoUploadsForProduct(docRef.id) }

            when {
                pendingLocalEntries.isNotEmpty() -> {
                    val nowMillis = System.currentTimeMillis()
                    val queueRows = pendingLocalEntries.mapIndexed { idx, entry ->
                        val localPath = entry.localFilePath.orEmpty()
                        val effectiveIsCover = entry.isCover ||
                            (cachedCoverUri == null && idx == 0) ||
                            (entry.resolvedUri == cachedCoverUri)
                        PendingPhotoUploadEntity(
                            uploadId = "${docRef.id}::${idx}::${File(localPath).name}",
                            productId = docRef.id,
                            storeId = store.id,
                            localFilePath = localPath,
                            remoteUrl = null,
                            isCover = effectiveIsCover,
                            sortOrder = entry.sortOrder,
                            action = PhotoSyncAction.UPLOAD.name,
                            status = PhotoSyncStatus.PENDING.name,
                            errorMessage = null,
                            updatedAtMillis = nowMillis,
                        )
                    }
                    cacheDao.upsertPendingPhotoUploads(queueRows)
                    ProductPhotoSyncScheduler.enqueue(appContext, store.id, docRef.id)
                }

                shouldClearRemote && hadPreviousRemotePhotos && !isNetworkConnected() -> {
                    cacheDao.upsertPendingPhotoUpload(
                        PendingPhotoUploadEntity(
                            uploadId = "${docRef.id}::clear",
                            productId = docRef.id,
                            storeId = store.id,
                            localFilePath = "",
                            remoteUrl = null,
                            isCover = true,
                            sortOrder = 0,
                            action = PhotoSyncAction.CLEAR_REMOTE_PHOTO.name,
                            status = PhotoSyncStatus.PENDING.name,
                            errorMessage = null,
                            updatedAtMillis = System.currentTimeMillis(),
                        )
                    )
                    ProductPhotoSyncScheduler.enqueue(appContext, store.id, docRef.id)
                }

                else -> {
                    ProductPhotoSyncScheduler.cancelForProduct(appContext, docRef.id)
                }
            }

            // Enqueue background Cloudinary uploads for staged .webm videos
            val pendingLocalVideos = resolvedVideos.filter { !it.localFilePath.isNullOrBlank() }
            val activeStagedVideoPaths = pendingLocalVideos.mapNotNull { it.localFilePath }.toSet()
            val activeStagedThumbPaths = pendingLocalVideos.map { it.localThumbnailPath }.filter { it.isNotBlank() }.toSet()
            priorPendingVideos.forEach { prev ->
                if (prev.localFilePath.isNotBlank() && prev.localFilePath !in activeStagedVideoPaths) {
                    ProductVideoProcessor.deleteStagedFile(prev.localFilePath)
                }
                if (prev.thumbnailPath.isNotBlank() && prev.thumbnailPath !in activeStagedThumbPaths) {
                    ProductVideoProcessor.deleteStagedFile(prev.thumbnailPath)
                }
            }
            runCatching { cacheDao.deletePendingVideoUploadsForProduct(docRef.id) }

            when {
                pendingLocalVideos.isNotEmpty() -> {
                    val nowMillis = System.currentTimeMillis()
                    val queueRows = pendingLocalVideos.mapIndexed { idx, entry ->
                        val localPath = entry.localFilePath.orEmpty()
                        PendingVideoUploadEntity(
                            uploadId = "${docRef.id}::vid::${idx}::${File(localPath).name}",
                            productId = docRef.id,
                            storeId = store.id,
                            localFilePath = localPath,
                            thumbnailPath = entry.localThumbnailPath,
                            durationMs = entry.video.durationMs,
                            sizeBytes = entry.video.sizeBytes,
                            sortOrder = entry.sortOrder,
                            action = PhotoSyncAction.UPLOAD.name,
                            status = PhotoSyncStatus.PENDING.name,
                            errorMessage = null,
                            updatedAtMillis = nowMillis,
                        )
                    }
                    cacheDao.upsertPendingVideoUploads(queueRows)
                    ProductVideoSyncScheduler.enqueue(appContext, store.id, docRef.id)
                }

                shouldClearRemoteVideos && hadPreviousRemoteVideos && !isNetworkConnected() -> {
                    cacheDao.upsertPendingVideoUpload(
                        PendingVideoUploadEntity(
                            uploadId = "${docRef.id}::vid::clear",
                            productId = docRef.id,
                            storeId = store.id,
                            localFilePath = "",
                            action = PhotoSyncAction.CLEAR_REMOTE_PHOTO.name,
                            status = PhotoSyncStatus.PENDING.name,
                            errorMessage = null,
                            updatedAtMillis = System.currentTimeMillis(),
                        )
                    )
                    ProductVideoSyncScheduler.enqueue(appContext, store.id, docRef.id)
                }

                else -> {
                    ProductVideoSyncScheduler.cancelForProduct(appContext, docRef.id)
                }
            }

            if (computedTotal <= product.lowStockThreshold) {
                backgroundScope.launch {
                    createLowStockAlert(
                        store = store,
                        memberUids = memberUids,
                        productId = docRef.id,
                        variantId = null,
                        sku = product.sku,
                        productName = product.name,
                        currentStock = computedTotal,
                        threshold = product.lowStockThreshold,
                    )
                }
            }

            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun retryPhotoUpload(storeId: String, productId: String): Result<Unit> {
        return try {
            requireUserId()
            val pendingList = cacheDao.getPendingPhotoUploadsForProduct(productId)
            if (pendingList.isEmpty()) return Result.success(Unit)
            val validRows = mutableListOf<PendingPhotoUploadEntity>()
            var missingFile = false
            pendingList.forEach { pending ->
                if (pending.action == PhotoSyncAction.UPLOAD.name) {
                    val file = File(pending.localFilePath)
                    if (!file.exists() || file.length() <= 0L) {
                        cacheDao.deletePendingPhotoUploadById(pending.uploadId)
                        missingFile = true
                    } else {
                        validRows.add(
                            pending.copy(
                                status = PhotoSyncStatus.PENDING.name,
                                errorMessage = null,
                                updatedAtMillis = System.currentTimeMillis(),
                            )
                        )
                    }
                } else {
                    validRows.add(
                        pending.copy(
                            status = PhotoSyncStatus.PENDING.name,
                            errorMessage = null,
                            updatedAtMillis = System.currentTimeMillis(),
                        )
                    )
                }
            }
            if (validRows.isEmpty()) {
                return if (missingFile) {
                    Result.failure(IllegalStateException("La foto local ya no está disponible. Seleccionala nuevamente."))
                } else {
                    Result.success(Unit)
                }
            }
            cacheDao.upsertPendingPhotoUploads(validRows)
            ProductPhotoSyncScheduler.enqueue(appContext, storeId, productId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun retryVideoUpload(storeId: String, productId: String): Result<Unit> {
        return try {
            requireUserId()
            val pendingList = cacheDao.getPendingVideoUploadsForProduct(productId)
            if (pendingList.isEmpty()) return Result.success(Unit)
            val validRows = mutableListOf<PendingVideoUploadEntity>()
            var missingFile = false
            pendingList.forEach { pending ->
                if (pending.action == PhotoSyncAction.UPLOAD.name) {
                    val file = File(pending.localFilePath)
                    if (!file.exists() || file.length() <= 0L) {
                        cacheDao.deletePendingVideoUploadById(pending.uploadId)
                        if (pending.thumbnailPath.isNotBlank()) {
                            ProductVideoProcessor.deleteStagedFile(pending.thumbnailPath)
                        }
                        missingFile = true
                    } else {
                        validRows.add(
                            pending.copy(
                                status = PhotoSyncStatus.PENDING.name,
                                errorMessage = null,
                                updatedAtMillis = System.currentTimeMillis(),
                            )
                        )
                    }
                } else {
                    validRows.add(
                        pending.copy(
                            status = PhotoSyncStatus.PENDING.name,
                            errorMessage = null,
                            updatedAtMillis = System.currentTimeMillis(),
                        )
                    )
                }
            }
            if (validRows.isEmpty()) {
                return if (missingFile) {
                    Result.failure(IllegalStateException("El video local ya no está disponible. Selecciónalo nuevamente."))
                } else {
                    Result.success(Unit)
                }
            }
            cacheDao.upsertPendingVideoUploads(validRows)
            ProductVideoSyncScheduler.enqueue(appContext, storeId, productId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun adjustStock(
        store: Store,
        product: Product,
        variantId: String?,
        delta: Int,
    ): Result<Unit> {
        val path = "stores/${store.id}/products/${product.id}"
        return try {
            val uid = requireUserId()
            val memberUids = (store.memberUids + uid).distinct().take(25)
            val updatedVariants: List<ProductVariant>
            val newTotalStock: Int

            if (product.hasVariants && product.variants.isNotEmpty() && !variantId.isNullOrBlank()) {
                updatedVariants = product.variants.map { variant ->
                    if (variant.variantId == variantId) {
                        variant.copy(stock = (variant.stock + delta).coerceAtLeast(0))
                    } else variant
                }
                newTotalStock = updatedVariants.sumOf { it.stock }
            } else {
                updatedVariants = product.variants
                newTotalStock = (product.totalStock + delta).coerceAtLeast(0)
            }

            db.collection("stores").document(store.id)
                .collection("products").document(product.id)
                .update(
                    mapOf(
                        "memberUids" to memberUids,
                        "variants" to updatedVariants.map { it.toMap() },
                        "totalStock" to newTotalStock,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()

            val targetVariant = updatedVariants.firstOrNull { it.variantId == variantId }
            val checkedStock = targetVariant?.stock ?: newTotalStock
            if (checkedStock <= product.lowStockThreshold) {
                val label = if (targetVariant != null) {
                    "${product.name} • ${targetVariant.size} • ${targetVariant.colorName}"
                } else product.name
                createLowStockAlert(
                    store = store,
                    memberUids = memberUids,
                    productId = product.id,
                    variantId = variantId,
                    sku = product.sku,
                    productName = label,
                    currentStock = checkedStock,
                    threshold = product.lowStockThreshold,
                )
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProduct(storeId: String, productId: String): Result<Unit> {
        val path = "stores/$storeId/products/$productId"
        return try {
            requireUserId()
            ProductPhotoSyncScheduler.cancelForProduct(appContext, productId)
            ProductVideoSyncScheduler.cancelForProduct(appContext, productId)
            val pendingList = runCatching { cacheDao.getPendingPhotoUploadsForProduct(productId) }.getOrDefault(emptyList())
            pendingList.forEach { pending ->
                if (pending.localFilePath.isNotBlank()) {
                    ProductImageProcessor.deleteStagedFile(pending.localFilePath)
                }
            }
            val pendingVideoList = runCatching { cacheDao.getPendingVideoUploadsForProduct(productId) }.getOrDefault(emptyList())
            pendingVideoList.forEach { pending ->
                if (pending.localFilePath.isNotBlank()) {
                    ProductVideoProcessor.deleteStagedFile(pending.localFilePath)
                }
                if (pending.thumbnailPath.isNotBlank()) {
                    ProductVideoProcessor.deleteStagedFile(pending.thumbnailPath)
                }
            }
            runCatching { cacheDao.deletePendingPhotoUploadsForProduct(productId) }
            runCatching { cacheDao.deletePendingVideoUploadsForProduct(productId) }
            runCatching { cacheDao.deleteProductById(productId) }

            db.collection("stores").document(storeId)
                .collection("products").document(productId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private suspend fun createLowStockAlert(
        store: Store,
        memberUids: List<String>,
        productId: String,
        variantId: String?,
        sku: String,
        productName: String,
        currentStock: Int,
        threshold: Int,
    ) {
        runCatching {
            val notifRef = db.collection("stores").document(store.id)
                .collection("notifications").document()
            val message = "Quedan $currentStock unidades (mínimo $threshold)"
            val notif = AppNotification(
                storeId = store.id,
                memberUids = memberUids,
                type = NotificationCategory.LOW_STOCK.name,
                title = productName.take(140),
                message = message,
                productId = productId,
                variantId = variantId,
                sku = sku,
                currentStock = currentStock,
                minThreshold = threshold,
                read = false,
            )
            notifRef.set(notif.toCreateMap()).await()
            NotificationHelper.showLowStockNotification(
                context = appContext,
                notificationId = (productId + (variantId ?: "")).hashCode(),
                title = "Stock bajo: $productName",
                message = message,
            )
        }
    }

    private suspend fun syncProductsToRoom(storeId: String, products: List<Product>) {
        val entities = products.map { p ->
            CachedProductEntity(
                id = p.id,
                storeId = storeId,
                name = p.name,
                sku = p.sku,
                barcode = p.barcode,
                category = p.category,
                basePriceExclTax = p.basePriceExclTax,
                totalStock = p.computedTotalStock,
                lowStockThreshold = p.lowStockThreshold,
                variantsJson = serializeVariantsJson(p.variants),
                updatedAtMillis = p.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                photoUri = p.resolvedCoverPhotoUri(),
                photoUrisJson = serializeStringListJson(p.resolvedPhotoUris()),
                unitCostUsd = p.unitCostUsd,
                discountEnabled = p.discountEnabled,
                discountType = p.resolvedDiscountType().name,
                discountValue = p.discountValue,
                videosJson = serializeVideosJson(p.resolvedVideos()),
            )
        }
        cacheDao.clearProductsForStore(storeId)
        cacheDao.upsertProducts(entities)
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

    private fun parseVideosJson(json: String): List<ProductVideo> {
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val url = obj.optString("url").trim()
                    if (url.isNotBlank()) {
                        add(
                            ProductVideo(
                                url = url,
                                thumbnailUrl = obj.optString("thumbnailUrl").trim(),
                                durationMs = obj.optLong("durationMs", 0L),
                                sizeBytes = obj.optLong("sizeBytes", 0L),
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun serializeStringListJson(values: List<String>): String {
        val arr = JSONArray()
        values.forEach { arr.put(it) }
        return arr.toString()
    }

    private fun parseStringListJson(json: String): List<String> {
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optString(i).trim().takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun serializeVariantsJson(variants: List<ProductVariant>): String {
        val arr = JSONArray()
        variants.forEach { v ->
            arr.put(
                JSONObject().apply {
                    put("variantId", v.variantId)
                    put("size", v.size)
                    put("colorName", v.colorName)
                    put("primaryColorHex", v.primaryColorHex)
                    put("secondaryColorHex", v.secondaryColorHex ?: "")
                    put("stock", v.stock)
                    v.priceExclTaxOverride?.let { put("priceExclTaxOverride", it) }
                }
            )
        }
        return arr.toString()
    }

    private fun parseVariantsJson(json: String): List<ProductVariant> {
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        ProductVariant(
                            variantId = obj.optString("variantId"),
                            size = obj.optString("size", "Única"),
                            colorName = obj.optString("colorName", "Negro"),
                            primaryColorHex = obj.optString("primaryColorHex", "#121319"),
                            secondaryColorHex = obj.optString("secondaryColorHex").takeIf { it.isNotBlank() },
                            stock = obj.optInt("stock", 0),
                            priceExclTaxOverride = if (obj.has("priceExclTaxOverride")) obj.optDouble("priceExclTaxOverride") else null,
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
