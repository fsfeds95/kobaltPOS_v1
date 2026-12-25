package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.MemberPermissions
import com.example.data.model.Product
import com.example.data.model.ProductVariant
import com.example.data.model.ProductVideo
import com.example.data.model.Store
import com.example.ui.components.BicolorColorSwatch
import com.example.ui.components.BulletedDescriptionList
import com.example.ui.components.DualDiscountPriceBlock
import com.example.ui.components.KobaltProductImage
import com.example.ui.components.KobaltTopBar
import com.example.ui.components.KobaltVideoPlayer
import com.example.ui.components.KobaltVideoThumbnail
import com.example.ui.components.OfferDiscountBadge
import com.example.ui.components.ProductStoryItem
import com.example.ui.components.ProductStoryViewerDialog
import com.example.ui.components.formatDualMoney
import com.example.ui.components.formatProductOfferBadge
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import com.example.util.ProductImageProcessor
import com.example.util.ProductVideoProcessor
import kotlinx.coroutines.launch
import java.util.Locale

private sealed class GalleryMediaItem {
    data class Photo(val uri: String, val isCover: Boolean) : GalleryMediaItem()
    data class Video(val video: ProductVideo) : GalleryMediaItem()
}

@Composable
fun ProductDetailScreen(
    store: Store,
    product: Product,
    permissions: MemberPermissions,
    isOwnerOrAdmin: Boolean = false,
    isPhotoSyncPending: Boolean = false,
    photoSyncError: String? = null,
    onRetryPhotoUpload: () -> Unit = {},
    isVideoSyncPending: Boolean = false,
    videoSyncError: String? = null,
    onRetryVideoUpload: () -> Unit = {},
    onBack: () -> Unit,
    onEditProduct: () -> Unit,
    onAdjustStock: (variantId: String?, delta: Int) -> Unit,
    onAddToCart: (ProductVariant?) -> Unit,
    onDeleteProduct: () -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    val coroutineScope = rememberCoroutineScope()
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var fullscreenGalleryPage by remember { mutableStateOf<Int?>(null) }

    val galleryUris = remember(product.id, product.photoUri, product.photoUris) {
        product.resolvedPhotoUris()
    }
    val coverPhotoUri = remember(product.id, product.photoUri, product.photoUris) {
        product.resolvedCoverPhotoUri()
    }
    val productVideos = remember(product.id, product.videos) {
        product.resolvedVideos()
    }
    val galleryItems = remember(galleryUris, coverPhotoUri, productVideos) {
        buildList {
            galleryUris.forEach { uri ->
                add(GalleryMediaItem.Photo(uri = uri, isCover = uri == coverPhotoUri))
            }
            productVideos.forEach { video ->
                add(GalleryMediaItem.Video(video = video))
            }
        }
    }
    val initialGalleryPage = remember(product.id, galleryItems, coverPhotoUri) {
        galleryItems.indexOfFirst { it is GalleryMediaItem.Photo && it.uri == coverPhotoUri }
            .takeIf { it >= 0 } ?: 0
    }
    val pagerState = rememberPagerState(
        initialPage = initialGalleryPage.coerceIn(0, (galleryItems.size - 1).coerceAtLeast(0)),
        pageCount = { galleryItems.size },
    )

    Column(modifier = Modifier.fillMaxSize()) {
        KobaltTopBar(
            storeName = store.name,
            unreadNotifications = 0,
            onNotificationsClick = {},
            titleOverride = "Detalle de producto",
            onBackClick = onBack,
            trailingAction = {
                Row {
                    if (permissions.canEditPrices || permissions.canCreateProducts) {
                        IconButton(
                            onClick = onEditProduct,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("product_detail_edit_button"),
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Editar")
                        }
                    }
                    if (permissions.canCreateProducts) {
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, kobaltColors.subtleBorder),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (galleryItems.isNotEmpty()) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(232.dp)
                                .testTag("product_detail_gallery_pager"),
                        ) { page ->
                            val item = galleryItems[page]
                            when (item) {
                                is GalleryMediaItem.Photo -> {
                                    val photo = item.uri
                                    val isCover = item.isCover
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable { fullscreenGalleryPage = page },
                                    ) {
                                        KobaltProductImage(
                                            photoUri = photo,
                                            contentDescription = "${product.name} foto ${page + 1}",
                                            modifier = Modifier.fillMaxSize(),
                                            cornerRadius = 16.dp,
                                            placeholderIcon = Icons.Default.PhotoLibrary,
                                            placeholderIconSize = 40.dp,
                                            isSyncPending = ProductImageProcessor.isStagedLocalFile(photo) ||
                                                (isPhotoSyncPending && ProductImageProcessor.isStagedLocalFile(photo)),
                                            hasSyncError = photoSyncError != null && ProductImageProcessor.isStagedLocalFile(photo),
                                            showErrorDetails = true,
                                        )
                                        if (isCover) {
                                            Surface(
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(10.dp),
                                                shape = RoundedCornerShape(8.dp),
                                                color = kobaltColors.cyanHighlight,
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Star,
                                                        contentDescription = null,
                                                        tint = Color.Black,
                                                        modifier = Modifier.size(12.dp),
                                                    )
                                                    Text(
                                                        text = "Portada",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = Color.Black,
                                                    )
                                                }
                                            }
                                        }
                                        if (galleryItems.size > 1) {
                                            Surface(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(10.dp),
                                                shape = RoundedCornerShape(999.dp),
                                                color = Color.Black.copy(alpha = 0.65f),
                                            ) {
                                                Text(
                                                    text = "${page + 1} / ${galleryItems.size}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                        Surface(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(10.dp),
                                            shape = RoundedCornerShape(999.dp),
                                            color = Color.Black.copy(alpha = 0.58f),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ZoomIn,
                                                contentDescription = "Ampliar foto",
                                                tint = Color.White,
                                                modifier = Modifier
                                                    .padding(6.dp)
                                                    .size(16.dp),
                                            )
                                        }
                                    }
                                }

                                is GalleryMediaItem.Video -> {
                                    val isPageActive = pagerState.currentPage == page && fullscreenGalleryPage == null
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        KobaltVideoPlayer(
                                            video = item.video,
                                            isActive = isPageActive,
                                            autoPlay = false,
                                            onFullscreenClick = { fullscreenGalleryPage = page },
                                            cornerRadius = 16.dp,
                                            tagPrefix = "product_detail_video_$page",
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                        if (galleryItems.size > 1) {
                                            Surface(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(10.dp),
                                                shape = RoundedCornerShape(999.dp),
                                                color = Color.Black.copy(alpha = 0.65f),
                                            ) {
                                                Text(
                                                    text = "${page + 1} / ${galleryItems.size}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (galleryItems.size > 1) {
                            LazyRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("product_detail_thumbnail_strip"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                itemsIndexed(
                                    items = galleryItems,
                                    key = { idx, item ->
                                        when (item) {
                                            is GalleryMediaItem.Photo -> "photo_${idx}_${item.uri}"
                                            is GalleryMediaItem.Video -> "video_${idx}_${item.video.url}"
                                        }
                                    },
                                ) { idx, thumbItem ->
                                    val isCurrent = pagerState.currentPage == idx
                                    Surface(
                                        modifier = Modifier
                                            .size(58.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                coroutineScope.launch {
                                                    pagerState.animateScrollToPage(idx)
                                                }
                                            }
                                            .testTag("product_detail_thumb_$idx"),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(
                                            width = if (isCurrent) 2.dp else 1.dp,
                                            color = if (isCurrent) kobaltColors.cyanHighlight else kobaltColors.subtleBorder,
                                        ),
                                    ) {
                                        when (thumbItem) {
                                            is GalleryMediaItem.Photo -> {
                                                Box(modifier = Modifier.fillMaxSize()) {
                                                    KobaltProductImage(
                                                        photoUri = thumbItem.uri,
                                                        contentDescription = "Miniatura ${idx + 1}",
                                                        modifier = Modifier.fillMaxSize(),
                                                        cornerRadius = 11.dp,
                                                        isSyncPending = ProductImageProcessor.isStagedLocalFile(thumbItem.uri),
                                                    )
                                                    if (thumbItem.isCover) {
                                                        Icon(
                                                            imageVector = Icons.Default.Star,
                                                            contentDescription = "Portada",
                                                            tint = kobaltColors.cyanHighlight,
                                                            modifier = Modifier
                                                                .align(Alignment.TopStart)
                                                                .padding(3.dp)
                                                                .size(12.dp),
                                                        )
                                                    }
                                                }
                                            }
                                            is GalleryMediaItem.Video -> {
                                                val isLocalVid = ProductVideoProcessor.isStagedLocalFile(thumbItem.video.url)
                                                KobaltVideoThumbnail(
                                                    video = thumbItem.video,
                                                    contentDescription = "Video corto ${idx + 1}",
                                                    modifier = Modifier.fillMaxSize(),
                                                    cornerRadius = 11.dp,
                                                    showPlayIcon = true,
                                                    showDurationBadge = true,
                                                    isSyncPending = isLocalVid,
                                                    hasSyncError = videoSyncError != null && isLocalVid,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (galleryItems.isEmpty()) {
                            KobaltProductImage(
                                photoUri = null,
                                contentDescription = product.name,
                                modifier = Modifier.size(72.dp),
                                cornerRadius = 16.dp,
                                placeholderIconSize = 30.dp,
                                isSyncPending = isPhotoSyncPending,
                                hasSyncError = photoSyncError != null,
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = product.name,
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = ManropeFontFamily),
                            )
                            Text(
                                text = "SKU: ${product.sku} • ${product.category}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (product.barcode.isNotBlank()) {
                                Text(
                                    text = "Código: ${product.barcode}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = kobaltColors.cyanHighlight,
                                )
                            }
                            val offerBadge = formatProductOfferBadge(product, store)
                            if (offerBadge != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    OfferDiscountBadge(
                                        label = offerBadge,
                                        modifier = Modifier.testTag("product_detail_discount_badge"),
                                    )
                                    Text(
                                        text = "En oferta",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = kobaltColors.warning,
                                    )
                                }
                            }
                        }
                    }

                    if (isPhotoSyncPending || photoSyncError != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = if (photoSyncError != null) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (photoSyncError != null) Icons.Default.CloudOff else Icons.Default.CloudUpload,
                                    contentDescription = null,
                                    tint = if (photoSyncError != null) MaterialTheme.colorScheme.error else kobaltColors.cyanHighlight,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = photoSyncError ?: "Subiendo foto optimizada a ImgBB para compartir con la tienda…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (photoSyncError != null) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                if (photoSyncError != null) {
                                    TextButton(
                                        onClick = onRetryPhotoUpload,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("product_detail_retry_photo_button"),
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Reintentar")
                                    }
                                }
                            }
                        }
                    }

                    if (isVideoSyncPending || videoSyncError != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = if (videoSyncError != null) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (videoSyncError != null) Icons.Default.CloudOff else Icons.Default.CloudUpload,
                                    contentDescription = null,
                                    tint = if (videoSyncError != null) MaterialTheme.colorScheme.error else kobaltColors.cyanHighlight,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = videoSyncError ?: "Subiendo y optimizando video a .webm sin audio en Cloudinary…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (videoSyncError != null) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                if (videoSyncError != null) {
                                    TextButton(
                                        onClick = onRetryVideoUpload,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("product_detail_retry_video_button"),
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Reintentar")
                                    }
                                }
                            }
                        }
                    }

                    if (!product.description.isNullOrBlank()) {
                        BulletedDescriptionList(
                            rawDescription = product.description,
                            modifier = Modifier.testTag("product_detail_description_list"),
                        )
                    }

                    val taxMultiplier = if (product.taxExempt) 1.0 else (1.0 + store.taxRatePercent / 100.0)
                    val hasOffer = product.hasActiveDiscount()
                    val origExclUsd = product.basePriceExclTax
                    val effExclUsd = product.effectiveUnitPriceExclTax()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("Precio sin IVA", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            DualDiscountPriceBlock(
                                originalUsd = origExclUsd,
                                effectiveUsd = effExclUsd,
                                hasDiscount = hasOffer,
                                store = store,
                                horizontalAlignment = Alignment.Start,
                                effectiveStyle = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = ManropeFontFamily,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (product.taxExempt) "Exento de IVA" else "Con IVA (${store.taxRatePercent.toInt()}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            DualDiscountPriceBlock(
                                originalUsd = origExclUsd * taxMultiplier,
                                effectiveUsd = effExclUsd * taxMultiplier,
                                hasDiscount = hasOffer,
                                store = store,
                                horizontalAlignment = Alignment.End,
                                effectiveStyle = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = ManropeFontFamily,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                    }

                    if (isOwnerOrAdmin) {
                        val marginPct = product.marginPercent()
                        val profitUsd = product.unitProfitUsd()
                        val marginColor = when {
                            marginPct >= 20.0 -> kobaltColors.success
                            marginPct > 0.0 -> kobaltColors.warning
                            else -> MaterialTheme.colorScheme.error
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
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
                                    Text("Costo unitario", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = if (product.unitCostUsd > 0.0) formatDualMoney(product.unitCostUsd, store) else "Sin costo",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = if (hasOffer) "Utilidad (c/oferta)" else "Utilidad",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = formatDualMoney(profitUsd.coerceAtLeast(0.0), store),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        color = marginColor,
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Margen", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = "${"%.1f".format(Locale.US, marginPct)}%",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = marginColor,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = "Ajuste rápido de stock (${product.computedTotalStock} uds totales)",
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = ManropeFontFamily),
            )

            if (product.hasVariants && product.variants.isNotEmpty()) {
                product.variants.forEach { variant ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BicolorColorSwatch(
                                primaryHex = variant.primaryColorHex,
                                secondaryHex = variant.secondaryColorHex,
                                size = 28.dp,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Talla ${variant.size} • ${variant.colorName}", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${variant.stock} unidades",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (variant.stock <= product.lowStockThreshold) kobaltColors.warning else kobaltColors.success,
                                )
                            }
                            if (permissions.canAdjustStock) {
                                IconButton(
                                    onClick = { onAdjustStock(variant.variantId, -1) },
                                    enabled = variant.stock > 0,
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = "Restar 1")
                                }
                                Text(
                                    text = variant.stock.toString(),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                                IconButton(
                                    onClick = { onAdjustStock(variant.variantId, 1) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Sumar 1")
                                }
                            }
                            IconButton(
                                onClick = { onAddToCart(variant) },
                                enabled = variant.stock > 0,
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Default.AddShoppingCart, contentDescription = "Vender variante", tint = kobaltColors.cyanHighlight)
                            }
                        }
                    }
                }
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("Existencia general", style = MaterialTheme.typography.titleSmall)
                            Text("${product.totalStock} unidades", style = MaterialTheme.typography.bodySmall)
                        }
                        if (permissions.canAdjustStock) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onAdjustStock(null, -1) },
                                    enabled = product.totalStock > 0,
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = "Restar 1")
                                }
                                Text(
                                    text = product.totalStock.toString(),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                )
                                IconButton(
                                    onClick = { onAdjustStock(null, 1) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Sumar 1")
                                }
                            }
                        }
                    }
                }
            }

            if (permissions.canAdjustStock) {
                OutlinedButton(
                    onClick = { onAdjustStock(product.variants.firstOrNull()?.variantId, 5) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("+5 unidades rápidas")
                }
            }

            Button(
                onClick = { onAddToCart(product.variants.firstOrNull { it.stock > 0 }) },
                enabled = product.computedTotalStock > 0,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("product_detail_add_to_cart"),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Default.AddShoppingCart, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Agregar a venta rápida")
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("¿Eliminar producto?") },
            text = { Text("Se eliminará ${product.name} del catálogo de ${store.name}.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDeleteProduct()
                }) {
                    Text("Eliminar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancelar")
                }
            },
        )
    }

    fullscreenGalleryPage?.let { startPage ->
        if (galleryItems.isNotEmpty()) {
            val storyItems = remember(galleryItems) {
                galleryItems.map { item ->
                    when (item) {
                        is GalleryMediaItem.Photo -> ProductStoryItem.Photo(
                            uri = item.uri,
                            isCover = item.isCover,
                        )
                        is GalleryMediaItem.Video -> ProductStoryItem.Video(video = item.video)
                    }
                }
            }
            ProductStoryViewerDialog(
                productName = product.name,
                items = storyItems,
                initialIndex = startPage,
                onDismiss = { fullscreenGalleryPage = null },
            )
        }
    }
}
