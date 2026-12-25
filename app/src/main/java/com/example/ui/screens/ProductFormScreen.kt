package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.data.model.BarcodeFormatType
import com.example.data.model.CurrencyType
import com.example.data.model.DiscountType
import com.example.data.model.Product
import com.example.data.model.ProductVariant
import com.example.data.model.ProductVideo
import com.example.data.model.Store
import com.example.ui.components.BicolorColorSwatch
import com.example.ui.components.BulletedDescriptionList
import com.example.ui.components.CustomColorDialog
import com.example.ui.components.CustomSizeDialog
import com.example.ui.components.KobaltProductImage
import com.example.ui.components.KobaltTopBar
import com.example.ui.components.KobaltVideoPlayer
import com.example.ui.components.OfferDiscountBadge
import com.example.ui.components.ProductVideoFormCard
import com.example.ui.components.formatDualMoney
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import com.example.util.DEFAULT_COLOR_PRESETS
import com.example.util.DEFAULT_PRODUCT_CATEGORIES
import com.example.util.DEFAULT_SIZE_PRESETS
import com.example.util.DescriptionListUtils
import com.example.util.MAX_CATEGORY_LENGTH
import com.example.util.ProductImageProcessor
import com.example.util.ProductVideoProcessor
import com.example.util.VariantColorPreset
import com.example.util.isReservedCategoryName
import com.example.util.normalizeHexColor
import com.example.util.sanitizeCategoryName
import com.example.util.sanitizeColorName
import com.example.util.sanitizeSizeName
import kotlinx.coroutines.launch
import com.example.util.CommercialCalculations
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)

@Composable
fun ProductFormScreen(
    store: Store,
    existingProduct: Product?,
    prefilledBarcode: String?,
    prefilledFormat: BarcodeFormatType?,
    isBusy: Boolean,
    isOwnerOrAdmin: Boolean = false,
    availableCategories: List<String> = DEFAULT_PRODUCT_CATEGORIES,
    availableSizes: List<String> = DEFAULT_SIZE_PRESETS,
    availableColors: List<VariantColorPreset> = DEFAULT_COLOR_PRESETS,
    photoSyncPending: Boolean = false,
    photoSyncError: String? = null,
    onRetryPhotoUpload: () -> Unit = {},
    videoSyncPending: Boolean = false,
    videoSyncError: String? = null,
    onRetryVideoUpload: () -> Unit = {},
    onAddCustomCategory: (String) -> Unit = {},
    onAddCustomSize: (String) -> Unit = {},
    onAddCustomColor: (VariantColorPreset) -> Unit = {},
    onBack: () -> Unit,
    onOpenBarcodeScanner: () -> Unit,
    onSaveProduct: (Product) -> Unit,
) {
    val context = LocalContext.current
    val kobaltColors = LocalKobaltColors.current
    val coroutineScope = rememberCoroutineScope()

    var name by remember(existingProduct?.id) { mutableStateOf(existingProduct?.name ?: "") }
    var descriptionFieldValue by remember(existingProduct?.id) {
        val formatted = DescriptionListUtils.formatForBulletEditor(existingProduct?.description)
        mutableStateOf(TextFieldValue(text = formatted, selection = TextRange(formatted.length)))
    }
    var sku by remember(existingProduct?.id) {
        mutableStateOf(
            existingProduct?.sku ?: "SKU-${(100..999).random()}"
        )
    }
    var barcode by remember(existingProduct?.id, prefilledBarcode) {
        mutableStateOf(prefilledBarcode ?: existingProduct?.barcode ?: "")
    }
    var barcodeFormat by remember(existingProduct?.id, prefilledFormat) {
        mutableStateOf(
            prefilledFormat?.name ?: existingProduct?.barcodeFormat ?: BarcodeFormatType.BARCODE.name
        )
    }
    var category by remember(existingProduct?.id) {
        mutableStateOf(
            existingProduct?.category?.takeIf { it.isNotBlank() }
                ?: availableCategories.firstOrNull()
                ?: "Gorras"
        )
    }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var customCategoryInput by remember { mutableStateOf("") }
    val categoryRowState = rememberLazyListState()

    val displayedCategories = remember(availableCategories, category) {
        val list = availableCategories.toMutableList()
        val cleanSelected = sanitizeCategoryName(category)
        if (cleanSelected.isNotBlank() &&
            !isReservedCategoryName(cleanSelected) &&
            list.none { it.equals(cleanSelected, ignoreCase = true) }
        ) {
            list.add(cleanSelected)
        }
        list
    }

    LaunchedEffect(category, displayedCategories) {
        val idx = displayedCategories.indexOfFirst { it.equals(category, ignoreCase = true) }
        if (idx >= 0) {
            categoryRowState.animateScrollToItem(idx)
        }
    }
    val galleryPhotos = remember(existingProduct?.id) {
        mutableStateListOf<String>().apply {
            addAll(existingProduct?.resolvedPhotoUris().orEmpty())
        }
    }
    var coverPhotoUri by remember(existingProduct?.id) {
        mutableStateOf(existingProduct?.resolvedCoverPhotoUri() ?: galleryPhotos.firstOrNull())
    }
    val existingPersistedLocalPaths = remember(existingProduct?.id) {
        existingProduct?.resolvedPhotoUris().orEmpty()
            .mapNotNull { ProductImageProcessor.extractLocalFilePath(it) }
            .toSet()
    }
    val productVideos = remember(existingProduct?.id) {
        mutableStateListOf<ProductVideo>().apply {
            addAll(existingProduct?.resolvedVideos().orEmpty())
        }
    }
    val existingRemoteVideoUrls = remember(existingProduct?.id, existingProduct?.videos) {
        existingProduct?.resolvedVideos().orEmpty()
            .map { it.url }
            .filter { ProductVideoProcessor.isRemoteHttpUrl(it) }
            .toSet()
    }
    val existingPersistedLocalVideoPaths = remember(existingProduct?.id) {
        existingProduct?.resolvedVideos().orEmpty()
            .mapNotNull { ProductVideoProcessor.extractLocalFilePath(it.url) }
            .toSet()
    }
    val existingPersistedLocalVideoThumbPaths = remember(existingProduct?.id) {
        existingProduct?.resolvedVideos().orEmpty()
            .mapNotNull { ProductVideoProcessor.extractLocalFilePath(it.thumbnailUrl) }
            .toSet()
    }
    val storeCurrency = if (store.primaryCurrency == CurrencyType.BS.name) CurrencyType.BS else CurrencyType.USD
    var priceExclTaxText by remember(existingProduct?.id) {
        mutableStateOf(
            if (existingProduct != null && existingProduct.basePriceExclTax > 0) {
                val displayPrice = CommercialCalculations.fromBaseUsd(
                    existingProduct.basePriceExclTax,
                    storeCurrency,
                    store.exchangeRateBsPerUsd,
                )
                "%.2f".format(Locale.US, displayPrice)
            } else ""
        )
    }
    var costText by remember(existingProduct?.id) {
        mutableStateOf(
            if (existingProduct != null && existingProduct.unitCostUsd > 0) {
                val displayCost = CommercialCalculations.fromBaseUsd(
                    existingProduct.unitCostUsd,
                    storeCurrency,
                    store.exchangeRateBsPerUsd,
                )
                "%.2f".format(Locale.US, displayCost)
            } else ""
        )
    }
    var taxExempt by remember(existingProduct?.id) { mutableStateOf(existingProduct?.taxExempt ?: false) }
    var discountEnabled by remember(existingProduct?.id) {
        mutableStateOf(existingProduct?.discountEnabled == true && (existingProduct.discountValue > 0.0))
    }
    var discountType by remember(existingProduct?.id) {
        mutableStateOf(existingProduct?.resolvedDiscountType() ?: DiscountType.PERCENT)
    }
    var discountValueText by remember(existingProduct?.id) {
        mutableStateOf(
            if (existingProduct != null && existingProduct.discountEnabled && existingProduct.discountValue > 0.0) {
                if (existingProduct.resolvedDiscountType() == DiscountType.PERCENT) {
                    val pct = existingProduct.discountValue.coerceIn(0.0, 100.0)
                    if (abs(pct - pct.roundToInt()) < 0.05) pct.roundToInt().toString()
                    else "%.1f".format(Locale.US, pct)
                } else {
                    val displayDisc = CommercialCalculations.fromBaseUsd(
                        existingProduct.discountValue,
                        storeCurrency,
                        store.exchangeRateBsPerUsd,
                    )
                    "%.2f".format(Locale.US, displayDisc)
                }
            } else ""
        )
    }
    var lowStockThresholdText by remember(existingProduct?.id) {
        mutableStateOf((existingProduct?.lowStockThreshold ?: store.lowStockDefaultThreshold).toString())
    }
    var hasVariants by remember(existingProduct?.id) { mutableStateOf(existingProduct?.hasVariants ?: true) }
    var simpleStockText by remember(existingProduct?.id) {
        mutableStateOf((existingProduct?.totalStock ?: 10).toString())
    }

    val variantsList = remember(existingProduct?.id) {
        mutableStateListOf<ProductVariant>().apply {
            if (existingProduct != null && existingProduct.variants.isNotEmpty()) {
                addAll(existingProduct.variants)
            } else {
                add(
                    ProductVariant(
                        variantId = UUID.randomUUID().toString().take(8),
                        size = "Única",
                        colorName = "Negro",
                        primaryColorHex = "#121319",
                        stock = 8,
                    )
                )
            }
        }
    }

    // Variant builder state
    var draftSize by remember { mutableStateOf("M") }
    var draftColorPreset by remember {
        mutableStateOf(
            availableColors.getOrNull(4) ?: availableColors.firstOrNull() ?: DEFAULT_COLOR_PRESETS[4]
        )
    }
    var draftVariantStock by remember { mutableStateOf("6") }
    var showAddSizeDialog by remember { mutableStateOf(false) }
    var showAddColorDialog by remember { mutableStateOf(false) }
    val sizeRowState = rememberLazyListState()
    val colorRowState = rememberLazyListState()

    val displayedSizes = remember(availableSizes, draftSize, variantsList.toList()) {
        val list = availableSizes.toMutableList()
        fun addIfMissing(candidate: String) {
            val clean = sanitizeSizeName(candidate)
            if (clean.isNotBlank() && list.none { it.equals(clean, ignoreCase = true) }) {
                list.add(clean)
            }
        }
        addIfMissing(draftSize)
        variantsList.forEach { addIfMissing(it.size) }
        list
    }

    val displayedColors = remember(availableColors, draftColorPreset, variantsList.toList()) {
        val list = availableColors.toMutableList()
        fun addIfMissing(candidate: VariantColorPreset) {
            val cleanName = sanitizeColorName(candidate.name)
            if (cleanName.isBlank()) return
            val pHex = normalizeHexColor(candidate.primaryHex)
            val sHex = candidate.secondaryHex?.takeIf { it.isNotBlank() }?.let { normalizeHexColor(it) }
            val exists = list.any {
                it.name.equals(cleanName, ignoreCase = true) &&
                    it.primaryHex.equals(pHex, ignoreCase = true) &&
                    (it.secondaryHex ?: "").equals(sHex ?: "", ignoreCase = true)
            }
            if (!exists) {
                list.add(VariantColorPreset(cleanName, pHex, sHex))
            }
        }
        addIfMissing(draftColorPreset)
        variantsList.forEach { v ->
            addIfMissing(VariantColorPreset(v.colorName, v.primaryColorHex, v.secondaryColorHex))
        }
        list
    }

    LaunchedEffect(draftSize, displayedSizes) {
        val idx = displayedSizes.indexOfFirst { it.equals(draftSize, ignoreCase = true) }
        if (idx >= 0) {
            sizeRowState.animateScrollToItem(idx)
        }
    }

    LaunchedEffect(draftColorPreset, displayedColors) {
        val idx = displayedColors.indexOfFirst {
            it.name.equals(draftColorPreset.name, ignoreCase = true) &&
                it.primaryHex.equals(draftColorPreset.primaryHex, ignoreCase = true) &&
                (it.secondaryHex ?: "").equals(draftColorPreset.secondaryHex ?: "", ignoreCase = true)
        }
        if (idx >= 0) {
            colorRowState.animateScrollToItem(idx)
        }
    }

    var optimizingPhotoCount by remember { mutableIntStateOf(0) }
    val isOptimizingPhoto = optimizingPhotoCount > 0
    var photoOptimizeError by remember { mutableStateOf<String?>(null) }
    var previewFullscreenUri by remember { mutableStateOf<String?>(null) }

    var validatingVideoCount by remember { mutableIntStateOf(0) }
    val isValidatingVideo = validatingVideoCount > 0
    var videoValidationError by remember { mutableStateOf<String?>(null) }
    var previewFullscreenVideo by remember { mutableStateOf<ProductVideo?>(null) }

    fun stageSelectedUris(uris: List<Uri>, rawTempFiles: List<File> = emptyList()) {
        if (uris.isEmpty()) return
        photoOptimizeError = null
        optimizingPhotoCount += uris.size
        coroutineScope.launch {
            try {
                var firstError: String? = null
                uris.forEach { uri ->
                    ProductImageProcessor.stageProductPhoto(context, store.id, uri)
                        .onSuccess { staged ->
                            if (staged.fileUri !in galleryPhotos) {
                                galleryPhotos.add(staged.fileUri)
                            }
                            if (coverPhotoUri.isNullOrBlank()) {
                                coverPhotoUri = staged.fileUri
                            }
                        }
                        .onFailure { err ->
                            if (firstError == null) {
                                firstError = err.localizedMessage ?: "No se pudo procesar alguna foto seleccionada."
                            }
                        }
                }
                if (firstError != null) {
                    photoOptimizeError = firstError
                }
            } finally {
                rawTempFiles.forEach { runCatching { it.delete() } }
                optimizingPhotoCount = (optimizingPhotoCount - uris.size).coerceAtLeast(0)
            }
        }
    }

    fun stageSelectedVideoUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        videoValidationError = null
        val remainingSlots = (ProductVideo.MAX_VIDEOS_PER_PRODUCT - productVideos.size).coerceAtLeast(0)
        if (remainingSlots <= 0) {
            videoValidationError = "Ya alcanzaste el límite de ${ProductVideo.MAX_VIDEOS_PER_PRODUCT} videos por producto."
            return
        }
        val acceptedUris = uris.take(remainingSlots)
        val overflowCount = (uris.size - acceptedUris.size).coerceAtLeast(0)
        validatingVideoCount += acceptedUris.size
        coroutineScope.launch {
            try {
                var firstError: String? = if (overflowCount > 0) {
                    "Solo se agregaron $remainingSlots video(s) por el límite de ${ProductVideo.MAX_VIDEOS_PER_PRODUCT}."
                } else null

                acceptedUris.forEach { uri ->
                    ProductVideoProcessor.stageProductVideo(context, store.id, uri)
                        .onSuccess { staged ->
                            if (productVideos.size < ProductVideo.MAX_VIDEOS_PER_PRODUCT &&
                                productVideos.none { it.url == staged.fileUri }
                            ) {
                                productVideos.add(
                                    ProductVideo(
                                        url = staged.fileUri,
                                        thumbnailUrl = staged.thumbnailUri,
                                        durationMs = staged.durationMs,
                                        sizeBytes = staged.sizeBytes,
                                    )
                                )
                            }
                        }
                        .onFailure { err ->
                            if (firstError == null) {
                                firstError = err.localizedMessage ?: "No se pudo validar el video seleccionado."
                            }
                        }
                }
                if (firstError != null) {
                    videoValidationError = firstError
                }
            } finally {
                validatingVideoCount = (validatingVideoCount - acceptedUris.size).coerceAtLeast(0)
            }
        }
    }

    fun removeGalleryPhoto(uri: String) {
        val localPath = ProductImageProcessor.extractLocalFilePath(uri)
        if (localPath != null && localPath !in existingPersistedLocalPaths) {
            ProductImageProcessor.deleteStagedFile(localPath)
        }
        galleryPhotos.remove(uri)
        if (coverPhotoUri == uri) {
            coverPhotoUri = galleryPhotos.firstOrNull()
        }
        if (previewFullscreenUri == uri) {
            previewFullscreenUri = null
        }
    }

    fun removeProductVideo(video: ProductVideo) {
        val localPath = ProductVideoProcessor.extractLocalFilePath(video.url)
        if (localPath != null && localPath !in existingPersistedLocalVideoPaths) {
            ProductVideoProcessor.deleteStagedFile(localPath)
        }
        val localThumbPath = ProductVideoProcessor.extractLocalFilePath(video.thumbnailUrl)
        if (localThumbPath != null && localThumbPath !in existingPersistedLocalVideoThumbPaths) {
            ProductVideoProcessor.deleteStagedFile(localThumbPath)
        }
        productVideos.removeAll { it.url == video.url }
        if (previewFullscreenVideo?.url == video.url) {
            previewFullscreenVideo = null
        }
        videoValidationError = null
    }

    fun setAsCoverPhoto(uri: String) {
        if (uri in galleryPhotos) {
            coverPhotoUri = uri
        }
    }

    // Zero-permission multi-select Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            stageSelectedUris(uris)
        }
    }

    // Zero-permission multi-select Video Picker (strictly VideoOnly, no READ_MEDIA_VIDEO)
    val videoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = ProductVideo.MAX_VIDEOS_PER_PRODUCT)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            stageSelectedVideoUris(uris)
        }
    }

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val capturedUri = pendingCameraUri
        val rawFile = pendingCameraFile
        pendingCameraUri = null
        pendingCameraFile = null
        if (success && capturedUri != null) {
            stageSelectedUris(listOf(capturedUri), listOfNotNull(rawFile))
        } else {
            runCatching { rawFile?.delete() }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val file = File(File(context.cacheDir, "photos").apply { mkdirs() }, "prod_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCameraFile = file
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        }
    }

    val enteredPrice = priceExclTaxText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val basePriceUsd = CommercialCalculations.toBaseUsd(enteredPrice, storeCurrency, store.exchangeRateBsPerUsd)
    val enteredCost = costText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val unitCostUsd = if (isOwnerOrAdmin) {
        CommercialCalculations.toBaseUsd(enteredCost, storeCurrency, store.exchangeRateBsPerUsd)
    } else {
        existingProduct?.unitCostUsd ?: 0.0
    }
    val parsedDiscountInput = discountValueText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val effectiveDiscountEnabled = if (isOwnerOrAdmin) {
        discountEnabled && parsedDiscountInput > 0.0
    } else {
        existingProduct?.discountEnabled == true && (existingProduct.discountValue > 0.0)
    }
    val effectiveDiscountType = if (isOwnerOrAdmin) {
        discountType
    } else {
        existingProduct?.resolvedDiscountType() ?: DiscountType.PERCENT
    }
    val effectiveDiscountValueUsdOrPct = if (isOwnerOrAdmin) {
        if (!effectiveDiscountEnabled) 0.0
        else if (effectiveDiscountType == DiscountType.PERCENT) parsedDiscountInput.coerceIn(0.0, 100.0)
        else CommercialCalculations.toBaseUsd(parsedDiscountInput, storeCurrency, store.exchangeRateBsPerUsd)
    } else {
        existingProduct?.discountValue ?: 0.0
    }
    val unitDiscountUsd = if (!effectiveDiscountEnabled || basePriceUsd <= 0.0 || effectiveDiscountValueUsdOrPct <= 0.0) {
        0.0
    } else if (effectiveDiscountType == DiscountType.PERCENT) {
        (basePriceUsd * (effectiveDiscountValueUsdOrPct.coerceIn(0.0, 100.0) / 100.0)).coerceIn(0.0, basePriceUsd)
    } else {
        effectiveDiscountValueUsdOrPct.coerceIn(0.0, basePriceUsd)
    }
    val hasActiveOffer = unitDiscountUsd > 0.0001
    val effectiveBasePriceUsd = (basePriceUsd - unitDiscountUsd).coerceAtLeast(0.0)
    val unitProfitUsd = effectiveBasePriceUsd - unitCostUsd
    val marginPct = CommercialCalculations.computeProductMarginPercent(effectiveBasePriceUsd, unitCostUsd)
    val origWithIvaUsd = if (taxExempt) basePriceUsd else basePriceUsd * (1.0 + store.taxRatePercent / 100.0)
    val ivaAmountUsd = if (taxExempt) 0.0 else effectiveBasePriceUsd * (store.taxRatePercent / 100.0)
    val finalWithIvaUsd = effectiveBasePriceUsd + ivaAmountUsd

    Column(modifier = Modifier.fillMaxSize()) {
        KobaltTopBar(
            storeName = store.name,
            unreadNotifications = 0,
            onNotificationsClick = {},
            titleOverride = if (existingProduct == null) "Nuevo producto" else "Editar producto",
            onBackClick = onBack,
            trailingAction = {},
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Multi-photo gallery card
            val existingRemoteGallerySet = remember(existingProduct?.id, existingProduct?.photoUris, existingProduct?.photoUri) {
                existingProduct?.resolvedPhotoUris().orEmpty().toSet()
            }
            val stagedLocalCount = galleryPhotos.count { ProductImageProcessor.isStagedLocalFile(it) }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, kobaltColors.subtleBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Imágenes del producto",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = ManropeFontFamily),
                            )
                            Text(
                                text = if (galleryPhotos.isEmpty()) {
                                    "Agrega todas las fotos que necesites"
                                } else {
                                    val label = if (galleryPhotos.size == 1) "1 foto" else "${galleryPhotos.size} fotos"
                                    "$label • Toca ★ para definir portada"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (galleryPhotos.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = kobaltColors.cyanHighlight.copy(alpha = 0.16f),
                            ) {
                                Text(
                                    text = "${galleryPhotos.size}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = kobaltColors.cyanHighlight,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                    PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    val file = File(File(context.cacheDir, "photos").apply { mkdirs() }, "prod_${System.currentTimeMillis()}.jpg")
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                    pendingCameraFile = file
                                    pendingCameraUri = uri
                                    takePictureLauncher.launch(uri)
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            enabled = !isOptimizingPhoto,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("product_take_photo_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(
                                Icons.Default.AddAPhoto,
                                contentDescription = null,
                                tint = kobaltColors.cyanHighlight,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Tomar foto", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isOptimizingPhoto,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("product_pick_photo_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(
                                Icons.Default.PhotoLibrary,
                                contentDescription = null,
                                tint = kobaltColors.cyanHighlight,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Agregar fotos", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    if (isOptimizingPhoto) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(999.dp)),
                                color = kobaltColors.cyanHighlight,
                            )
                            Text(
                                text = "Optimizando $optimizingPhotoCount imagen(es) a 1080 px…",
                                style = MaterialTheme.typography.labelSmall,
                                color = kobaltColors.cyanHighlight,
                            )
                        }
                    }

                    if (galleryPhotos.isEmpty()) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = !isOptimizingPhoto) {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 20.dp, horizontal = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhotoLibrary,
                                    contentDescription = null,
                                    tint = kobaltColors.cyanHighlight,
                                    modifier = Modifier.size(28.dp),
                                )
                                Text(
                                    text = "Toca para seleccionar varias fotos",
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = "Puedes agregar tantas imágenes como necesites.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    } else {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("product_gallery_row"),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            itemsIndexed(
                                items = galleryPhotos,
                                key = { idx, itemUri -> "${idx}_${itemUri}" },
                            ) { idx, itemUri ->
                                val isCover = itemUri == (coverPhotoUri ?: galleryPhotos.firstOrNull())
                                val isStagedLocal = ProductImageProcessor.isStagedLocalFile(itemUri)
                                val hasItemSyncError = photoSyncError != null && itemUri in existingRemoteGallerySet

                                Surface(
                                    modifier = Modifier
                                        .width(126.dp)
                                        .testTag("product_gallery_card_$idx"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(
                                        width = if (isCover) 2.dp else 1.dp,
                                        color = if (isCover) kobaltColors.cyanHighlight else kobaltColors.subtleBorder,
                                    ),
                                ) {
                                    Column {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(104.dp)
                                                .clickable { previewFullscreenUri = itemUri },
                                        ) {
                                            KobaltProductImage(
                                                photoUri = itemUri,
                                                contentDescription = "Foto ${idx + 1} del producto",
                                                modifier = Modifier.fillMaxSize(),
                                                cornerRadius = 12.dp,
                                                placeholderIcon = Icons.Default.PhotoLibrary,
                                                placeholderIconSize = 26.dp,
                                                isSyncPending = isStagedLocal || (photoSyncPending && isStagedLocal),
                                                hasSyncError = hasItemSyncError,
                                            )

                                            if (isCover) {
                                                Surface(
                                                    modifier = Modifier
                                                        .align(Alignment.TopStart)
                                                        .padding(6.dp)
                                                        .testTag("product_gallery_cover_badge_$idx"),
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = kobaltColors.cyanHighlight,
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Star,
                                                            contentDescription = null,
                                                            tint = Color.Black,
                                                            modifier = Modifier.size(11.dp),
                                                        )
                                                        Text(
                                                            text = "Portada",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = Color.Black,
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp, vertical = 2.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            IconButton(
                                                onClick = { setAsCoverPhoto(itemUri) },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("product_gallery_cover_button_$idx"),
                                            ) {
                                                Icon(
                                                    imageVector = if (isCover) Icons.Default.Star else Icons.Default.StarBorder,
                                                    contentDescription = if (isCover) "Es portada principal" else "Usar como portada",
                                                    tint = if (isCover) kobaltColors.cyanHighlight else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }

                                            IconButton(
                                                onClick = { removeGalleryPhoto(itemUri) },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("product_gallery_remove_button_$idx"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.DeleteOutline,
                                                    contentDescription = "Eliminar foto ${idx + 1}",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    when {
                        photoOptimizeError != null -> {
                            Text(
                                text = photoOptimizeError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        photoSyncError != null -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Error ImgBB: $photoSyncError",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = onRetryPhotoUpload,
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reintentar")
                                }
                            }
                        }
                        stagedLocalCount > 0 -> {
                            val plural = if (stagedLocalCount == 1) "1 foto optimizada" else "$stagedLocalCount fotos optimizadas"
                            Text(
                                text = "$plural a 1080 px • Se subirán automáticamente a ImgBB al guardar.",
                                style = MaterialTheme.typography.labelSmall,
                                color = kobaltColors.cyanHighlight,
                            )
                        }
                    }
                }
            }

            // Short .webm videos management card
            ProductVideoFormCard(
                videos = productVideos,
                existingRemoteVideoUrls = existingRemoteVideoUrls,
                isValidatingVideo = isValidatingVideo,
                validatingCount = validatingVideoCount,
                validationError = videoValidationError,
                videoSyncPending = videoSyncPending,
                videoSyncError = videoSyncError,
                onPickVideoClick = {
                    videoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                    )
                },
                onPreviewVideo = { previewFullscreenVideo = it },
                onRemoveVideo = { removeProductVideo(it) },
                onRetryVideoUpload = onRetryVideoUpload,
            )

            // Barcode & SKU
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = barcode,
                    onValueChange = { barcode = it },
                    label = { Text("Código de barras / QR") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = onOpenBarcodeScanner) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = "Escanear código")
                        }
                    },
                    modifier = Modifier
                        .weight(1.3f)
                        .testTag("product_barcode_input"),
                    shape = RoundedCornerShape(14.dp),
                )
                OutlinedTextField(
                    value = sku,
                    onValueChange = { sku = it.uppercase() },
                    label = { Text("SKU") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.9f)
                        .testTag("product_sku_input"),
                    shape = RoundedCornerShape(14.dp),
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nombre del producto *") },
                placeholder = { Text("Ej. Gorra Snapback Bicolor") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("product_name_input"),
                shape = RoundedCornerShape(14.dp),
            )

            OutlinedTextField(
                value = descriptionFieldValue,
                onValueChange = { incoming ->
                    descriptionFieldValue = DescriptionListUtils.applyBulletEditorChange(
                        previous = descriptionFieldValue,
                        incoming = incoming,
                    )
                },
                label = { Text("Descripción en lista (1 punto por línea)") },
                placeholder = { Text("• 100% algodón peinado\n• Corte oversize") },
                supportingText = {
                    Text("Cada salto de línea (Enter) agrega una nueva viñeta automáticamente")
                },
                minLines = 3,
                maxLines = 7,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("product_description_input"),
                shape = RoundedCornerShape(14.dp),
            )

            val previewItems = remember(descriptionFieldValue.text) {
                DescriptionListUtils.parseDescriptionLines(descriptionFieldValue.text)
            }
            AnimatedVisibility(visible = previewItems.isNotEmpty()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_description_preview"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Vista previa de lista",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = kobaltColors.cyanHighlight,
                            )
                            Text(
                                text = "${previewItems.size} ${if (previewItems.size == 1) "punto" else "puntos"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BulletedDescriptionList(
                            rawDescription = descriptionFieldValue.text,
                            textStyle = MaterialTheme.typography.bodySmall,
                            bulletSize = 5.dp,
                            bulletTopOffset = 6.dp,
                            itemSpacing = 4.dp,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Categoría", style = MaterialTheme.typography.labelLarge)
                AssistChip(
                    onClick = {
                        customCategoryInput = ""
                        showAddCategoryDialog = true
                    },
                    label = { Text("Nueva categoría") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Agregar categoría personalizada",
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        leadingIconContentColor = kobaltColors.cyanHighlight,
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("product_add_category_chip"),
                )
            }
            LazyRow(
                state = categoryRowState,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(displayedCategories, key = { it.lowercase() }) { cat ->
                    FilterChip(
                        selected = category.equals(cat, ignoreCase = true),
                        onClick = { category = cat },
                        label = { Text(cat) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                        ),
                        modifier = Modifier.testTag("product_category_chip_${cat.lowercase().replace(" ", "_")}"),
                    )
                }
            }

            // Pricing without IVA + live preview
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, kobaltColors.subtleBorder),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = priceExclTaxText,
                            onValueChange = { priceExclTaxText = it },
                            label = { Text("Precio sin IVA (${store.primaryCurrency}) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("product_price_input"),
                            shape = RoundedCornerShape(14.dp),
                        )
                        OutlinedTextField(
                            value = lowStockThresholdText,
                            onValueChange = { lowStockThresholdText = it },
                            label = { Text("Stock mín.") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.8f),
                            shape = RoundedCornerShape(14.dp),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Producto exento de IVA", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = taxExempt, onCheckedChange = { taxExempt = it })
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text("Precio final al público", style = MaterialTheme.typography.bodySmall)
                                if (hasActiveOffer) {
                                    Text(
                                        text = "Incluye oferta activa",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = kobaltColors.warning,
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                if (hasActiveOffer) {
                                    Text(
                                        text = formatDualMoney(origWithIvaUsd, store),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            textDecoration = TextDecoration.LineThrough,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = formatDualMoney(finalWithIvaUsd, store),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = ManropeFontFamily,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = kobaltColors.cyanHighlight,
                                )
                            }
                        }
                    }
                    if (isOwnerOrAdmin) {
                        OutlinedTextField(
                            value = costText,
                            onValueChange = { costText = it },
                            label = { Text("Costo unitario (${store.primaryCurrency}) • Solo gestión") },
                            placeholder = { Text("0.00") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("product_cost_input"),
                            shape = RoundedCornerShape(14.dp),
                        )
                        val marginColor = when {
                            marginPct >= 20.0 -> kobaltColors.success
                            marginPct > 0.0 -> kobaltColors.warning
                            else -> MaterialTheme.colorScheme.error
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(
                                        text = if (hasActiveOffer) "Ganancia neta (c/oferta)" else "Ganancia unitaria",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = formatDualMoney(unitProfitUsd.coerceAtLeast(0.0), store) +
                                            if (unitProfitUsd < 0.0) " (pérdida)" else "",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        color = marginColor,
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = marginColor.copy(alpha = 0.16f),
                                ) {
                                    Text(
                                        text = "Margen: ${"%.1f".format(Locale.US, marginPct)}%",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = marginColor,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isOwnerOrAdmin) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_discount_section_card"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(
                        1.dp,
                        if (discountEnabled) kobaltColors.warning.copy(alpha = 0.55f) else kobaltColors.subtleBorder,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LocalOffer,
                                    contentDescription = null,
                                    tint = kobaltColors.warning,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Descuento de producto • Solo gestión",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = "No se acumula con el descuento general en caja",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Switch(
                                checked = discountEnabled,
                                onCheckedChange = { discountEnabled = it },
                                modifier = Modifier.testTag("product_discount_switch"),
                            )
                        }

                        AnimatedVisibility(visible = discountEnabled) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    DiscountType.entries.forEach { typeOption ->
                                        val isPercent = typeOption == DiscountType.PERCENT
                                        FilterChip(
                                            selected = discountType == typeOption,
                                            onClick = {
                                                if (discountType != typeOption) {
                                                    discountType = typeOption
                                                    discountValueText = ""
                                                }
                                            },
                                            label = {
                                                Text(
                                                    if (isPercent) "Porcentaje (%)"
                                                    else "Monto fijo (${store.primaryCurrency})"
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                                selectedLabelColor = Color.White,
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("product_discount_type_${typeOption.name.lowercase()}"),
                                        )
                                    }
                                }

                                val exceedsMax = (discountType == DiscountType.PERCENT && parsedDiscountInput > 100.0) ||
                                    (discountType == DiscountType.FIXED && enteredPrice > 0.0 && parsedDiscountInput > enteredPrice)
                                OutlinedTextField(
                                    value = discountValueText,
                                    onValueChange = { discountValueText = it },
                                    label = {
                                        Text(
                                            if (discountType == DiscountType.PERCENT) "Porcentaje de descuento (%)"
                                            else "Descuento por unidad (${store.primaryCurrency})"
                                        )
                                    },
                                    placeholder = {
                                        Text(if (discountType == DiscountType.PERCENT) "Ej. 15" else "0.00")
                                    },
                                    isError = exceedsMax,
                                    supportingText = if (exceedsMax) {
                                        {
                                            Text(
                                                if (discountType == DiscountType.PERCENT) {
                                                    "Máximo 100%; se ajustará al guardar."
                                                } else {
                                                    "Supera el precio base; el precio final quedará en $0.00."
                                                }
                                            )
                                        }
                                    } else null,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("product_discount_input"),
                                    shape = RoundedCornerShape(14.dp),
                                )

                                val quickOptions: List<Pair<String, Double>> = if (discountType == DiscountType.PERCENT) {
                                    listOf(
                                        "5%" to 5.0,
                                        "10%" to 10.0,
                                        "15%" to 15.0,
                                        "20%" to 20.0,
                                        "30%" to 30.0,
                                        "Quitar" to 0.0,
                                    )
                                } else if (storeCurrency == CurrencyType.BS) {
                                    listOf(
                                        "Bs 50" to 50.0,
                                        "Bs 100" to 100.0,
                                        "Bs 200" to 200.0,
                                        "Bs 500" to 500.0,
                                        "Quitar" to 0.0,
                                    )
                                } else {
                                    listOf(
                                        "$1" to 1.0,
                                        "$2" to 2.0,
                                        "$5" to 5.0,
                                        "$10" to 10.0,
                                        "Quitar" to 0.0,
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    quickOptions.forEach { (chipLabel, chipVal) ->
                                        val isChipSelected = chipVal > 0.0 && abs(parsedDiscountInput - chipVal) < 0.01
                                        FilterChip(
                                            selected = isChipSelected,
                                            onClick = {
                                                if (chipVal <= 0.0) {
                                                    discountValueText = ""
                                                    discountEnabled = false
                                                } else {
                                                    discountValueText = if (discountType == DiscountType.PERCENT) {
                                                        chipVal.roundToInt().toString()
                                                    } else {
                                                        "%.2f".format(Locale.US, chipVal)
                                                    }
                                                }
                                            },
                                            label = { Text(chipLabel) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                                selectedLabelColor = Color.White,
                                            ),
                                            modifier = Modifier.testTag("product_discount_chip_${chipVal.roundToInt()}"),
                                        )
                                    }
                                }

                                if (hasActiveOffer) {
                                    val badgeLabel = if (effectiveDiscountType == DiscountType.PERCENT) {
                                        val pct = effectiveDiscountValueUsdOrPct.coerceIn(0.0, 100.0)
                                        if (abs(pct - pct.roundToInt()) < 0.05) "-${pct.roundToInt()}%" else "-${"%.1f".format(Locale.US, pct)}%"
                                    } else {
                                        "-${formatDualMoney(unitDiscountUsd, store)}"
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.testTag("product_discount_preview"),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                OfferDiscountBadge(label = badgeLabel)
                                                Text(
                                                    text = "Ahorro ${formatDualMoney(unitDiscountUsd, store)}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = kobaltColors.success,
                                                )
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    text = formatDualMoney(origWithIvaUsd, store),
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        textDecoration = TextDecoration.LineThrough,
                                                        fontFeatureSettings = "tnum",
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Text(
                                                    text = formatDualMoney(finalWithIvaUsd, store),
                                                    style = MaterialTheme.typography.titleSmall.copy(
                                                        fontFamily = ManropeFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                        fontFeatureSettings = "tnum",
                                                    ),
                                                    color = kobaltColors.cyanHighlight,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Variants (Apparel Sizes + Solid/Bicolor Swatches)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, kobaltColors.subtleBorder),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Variantes por talla y color", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Ideal para franelas y gorras unicolor o bicolor",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = hasVariants, onCheckedChange = { hasVariants = it })
                    }

                    if (!hasVariants) {
                        OutlinedTextField(
                            value = simpleStockText,
                            onValueChange = { simpleStockText = it },
                            label = { Text("Stock disponible") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Talla", style = MaterialTheme.typography.labelMedium)
                            AssistChip(
                                onClick = { showAddSizeDialog = true },
                                label = { Text("Nueva talla") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Agregar talla personalizada",
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    leadingIconContentColor = kobaltColors.cyanHighlight,
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("variant_add_size_chip"),
                            )
                        }
                        LazyRow(
                            state = sizeRowState,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(displayedSizes, key = { it.lowercase() }) { sz ->
                                FilterChip(
                                    selected = draftSize.equals(sz, ignoreCase = true),
                                    onClick = { draftSize = sz },
                                    label = { Text(sz) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = Color.White,
                                    ),
                                    modifier = Modifier.testTag("variant_size_chip_${sz.lowercase().replace(" ", "_")}"),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Color (unicolor o bicolor)", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    text = "${draftColorPreset.name} • ${if (draftColorPreset.isBicolor) "Bicolor" else "Un solo color"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = kobaltColors.cyanHighlight,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            AssistChip(
                                onClick = { showAddColorDialog = true },
                                label = { Text("Nuevo color") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Agregar color personalizado",
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    leadingIconContentColor = kobaltColors.cyanHighlight,
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("variant_add_color_chip"),
                            )
                        }
                        LazyRow(
                            state = colorRowState,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(
                                items = displayedColors,
                                key = { "${it.name.lowercase()}|${it.primaryHex}|${it.secondaryHex ?: ""}" },
                            ) { preset ->
                                val isSelected = preset.name.equals(draftColorPreset.name, ignoreCase = true) &&
                                    preset.primaryHex.equals(draftColorPreset.primaryHex, ignoreCase = true) &&
                                    (preset.secondaryHex ?: "").equals(draftColorPreset.secondaryHex ?: "", ignoreCase = true)

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .widthIn(min = 54.dp, max = 72.dp)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { draftColorPreset = preset }
                                        .padding(horizontal = 4.dp, vertical = 4.dp)
                                        .testTag("variant_color_swatch_${preset.name.lowercase().replace(" ", "_")}"),
                                ) {
                                    BicolorColorSwatch(
                                        primaryHex = preset.primaryHex,
                                        secondaryHex = preset.secondaryHex,
                                        size = 34.dp,
                                        selected = isSelected,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) kobaltColors.cyanHighlight else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = draftVariantStock,
                                onValueChange = { draftVariantStock = it },
                                label = { Text("Stock") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                            )
                            Button(
                                onClick = {
                                    val qty = draftVariantStock.toIntOrNull()?.coerceAtLeast(0) ?: 1
                                    variantsList.add(
                                        ProductVariant(
                                            variantId = UUID.randomUUID().toString().take(8),
                                            size = draftSize,
                                            colorName = draftColorPreset.name,
                                            primaryColorHex = draftColorPreset.primaryHex,
                                            secondaryColorHex = draftColorPreset.secondaryHex,
                                            stock = qty,
                                        )
                                    )
                                },
                                modifier = Modifier
                                    .height(52.dp)
                                    .testTag("product_add_variant_button"),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(Icons.Default.Add, null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Añadir variante")
                            }
                        }

                        variantsList.forEachIndexed { idx, v ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    BicolorColorSwatch(
                                        primaryHex = v.primaryColorHex,
                                        secondaryHex = v.secondaryColorHex,
                                        size = 24.dp,
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${v.size} • ${v.colorName}", style = MaterialTheme.typography.titleSmall)
                                        Text("${v.stock} uds", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (variantsList.size > 1) {
                                        IconButton(
                                            onClick = { variantsList.removeAt(idx) },
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Quitar variante", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val threshold = lowStockThresholdText.toIntOrNull()?.coerceIn(0, 10000) ?: store.lowStockDefaultThreshold
                    val simpleStock = simpleStockText.toIntOrNull()?.coerceAtLeast(0) ?: 0
                    val finalGallery = galleryPhotos.toList()
                    val resolvedCover = coverPhotoUri?.takeIf { it in finalGallery } ?: finalGallery.firstOrNull()
                    val productToSave = Product(
                        id = existingProduct?.id ?: "",
                        storeId = store.id,
                        memberUids = store.memberUids,
                        barcode = barcode.trim(),
                        barcodeFormat = barcodeFormat,
                        sku = sku.trim().ifBlank { "SKU-001" },
                        name = name.trim(),
                        description = DescriptionListUtils.serializeDescriptionLines(descriptionFieldValue.text),
                        category = sanitizeCategoryName(category).ifBlank { "General" },
                        photoUri = resolvedCover,
                        photoUris = finalGallery,
                        videos = productVideos.toList(),
                        basePriceExclTax = basePriceUsd,
                        unitCostUsd = unitCostUsd,
                        discountEnabled = effectiveDiscountEnabled,
                        discountType = effectiveDiscountType.name,
                        discountValue = if (effectiveDiscountEnabled) effectiveDiscountValueUsdOrPct else 0.0,
                        taxExempt = taxExempt,
                        lowStockThreshold = threshold,
                        hasVariants = hasVariants,
                        variants = if (hasVariants) variantsList.toList() else emptyList(),
                        totalStock = if (hasVariants) variantsList.sumOf { it.stock } else simpleStock,
                    )
                    onSaveProduct(productToSave)
                },
                enabled = !isBusy && !isOptimizingPhoto && !isValidatingVideo && name.isNotBlank() && enteredPrice > 0.0,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("product_save_button"),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    when {
                        isOptimizingPhoto -> "Optimizando imagen…"
                        isValidatingVideo -> "Validando video…"
                        isBusy -> "Guardando…"
                        else -> "Guardar producto"
                    }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showAddCategoryDialog) {
        val cleanCandidate = sanitizeCategoryName(customCategoryInput)
        val isReserved = isReservedCategoryName(cleanCandidate)
        val matchingExisting = displayedCategories.firstOrNull { it.equals(cleanCandidate, ignoreCase = true) }

        AlertDialog(
            onDismissRequest = { showAddCategoryDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Nueva categoría") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Crea una categoría para organizar tu catálogo y filtrar más rápido en inventario y caja.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = customCategoryInput,
                        onValueChange = { if (it.length <= MAX_CATEGORY_LENGTH) customCategoryInput = it },
                        label = { Text("Nombre de la categoría") },
                        placeholder = { Text("Ej. Calzado, Bolsos, Lentes") },
                        singleLine = true,
                        isError = isReserved,
                        supportingText = when {
                            isReserved -> {
                                { Text("Ese nombre está reservado para los filtros del sistema.") }
                            }
                            matchingExisting != null -> {
                                { Text("Ya existe como \"$matchingExisting\"; se seleccionará al confirmar.") }
                            }
                            else -> null
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_category_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val resolved = matchingExisting ?: cleanCandidate
                        if (matchingExisting == null) {
                            onAddCustomCategory(resolved)
                        }
                        category = resolved
                        customCategoryInput = ""
                        showAddCategoryDialog = false
                    },
                    enabled = cleanCandidate.isNotBlank() && !isReserved,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("custom_category_confirm_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(if (matchingExisting != null) "Seleccionar" else "Agregar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAddCategoryDialog = false },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("custom_category_cancel_button"),
                ) {
                    Text("Cancelar")
                }
            },
        )
    }

    if (showAddSizeDialog) {
        CustomSizeDialog(
            existingSizes = displayedSizes,
            onDismiss = { showAddSizeDialog = false },
            onConfirm = { resolved ->
                if (displayedSizes.none { it.equals(resolved, ignoreCase = true) }) {
                    onAddCustomSize(resolved)
                }
                draftSize = resolved
                showAddSizeDialog = false
            },
        )
    }

    if (showAddColorDialog) {
        CustomColorDialog(
            onDismiss = { showAddColorDialog = false },
            onConfirm = { newColor ->
                onAddCustomColor(newColor)
                draftColorPreset = newColor
                showAddColorDialog = false
            },
        )
    }

    previewFullscreenUri?.let { previewUri ->
        Dialog(
            onDismissRequest = { previewFullscreenUri = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color.Black.copy(alpha = 0.94f),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    KobaltProductImage(
                        photoUri = previewUri,
                        contentDescription = "Vista previa de imagen del producto",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp)
                            .align(Alignment.Center)
                            .padding(horizontal = 16.dp),
                        cornerRadius = 18.dp,
                    )
                    IconButton(
                        onClick = { previewFullscreenUri = null },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                            .minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar vista previa",
                            tint = Color.White,
                        )
                    }
                }
            }
        }
    }

    previewFullscreenVideo?.let { video ->
        Dialog(
            onDismissRequest = { previewFullscreenVideo = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color.Black.copy(alpha = 0.96f),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    KobaltVideoPlayer(
                        video = video,
                        isActive = true,
                        autoPlay = true,
                        cornerRadius = 18.dp,
                        tagPrefix = "product_form_video_preview",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                            .align(Alignment.Center)
                            .padding(horizontal = 16.dp),
                    )
                    IconButton(
                        onClick = { previewFullscreenVideo = null },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                            .minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar vista previa de video",
                            tint = Color.White,
                        )
                    }
                }
            }
        }
    }
}
