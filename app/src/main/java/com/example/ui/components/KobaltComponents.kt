package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.CurrencyType
import com.example.data.model.DiscountType
import com.example.data.model.Product
import com.example.data.model.Store
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import com.example.util.KobaltImageLoader
import com.example.util.VersionUtils
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class SyncVisualState(val label: String) {
    SYNCED("Sincronizado"),
    SYNCING("Sincronizando…"),
    OFFLINE("Modo local")
}

fun formatMoney(
    amountInStoreCurrency: Double,
    currencyCode: String,
): String {
    val sym = if (currencyCode == CurrencyType.BS.name) "Bs " else "$"
    return "$sym${"%,.2f".format(Locale.US, amountInStoreCurrency)}"
}

fun formatDualMoney(
    amountBaseUsd: Double,
    store: Store,
): String {
    val isBs = store.primaryCurrency == CurrencyType.BS.name
    return if (isBs) {
        val bs = amountBaseUsd * store.exchangeRateBsPerUsd
        "Bs ${"%,.2f".format(Locale.US, bs)}"
    } else {
        "$${"%,.2f".format(Locale.US, amountBaseUsd)}"
    }
}

fun formatProductOfferBadge(
    product: Product,
    store: Store,
    unitPriceExclTaxUsd: Double = product.basePriceExclTax,
): String? {
    if (!product.hasActiveDiscount(unitPriceExclTaxUsd)) return null
    return when (product.resolvedDiscountType()) {
        DiscountType.PERCENT -> {
            val pct = product.discountValue.coerceIn(0.0, 100.0)
            if (abs(pct - pct.roundToInt()) < 0.05) {
                "-${pct.roundToInt()}%"
            } else {
                "-${"%.1f".format(Locale.US, pct)}%"
            }
        }
        DiscountType.FIXED -> {
            "-${formatDualMoney(product.unitDiscountUsd(unitPriceExclTaxUsd), store)}"
        }
    }
}

@Composable
fun OfferDiscountBadge(
    label: String,
    modifier: Modifier = Modifier,
    solid: Boolean = false,
) {
    val kobaltColors = LocalKobaltColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = if (solid) MaterialTheme.colorScheme.tertiary else kobaltColors.warning.copy(alpha = 0.18f),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = if (solid) MaterialTheme.colorScheme.onTertiary else kobaltColors.warning,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            maxLines = 1,
        )
    }
}

@Composable
fun DualDiscountPriceBlock(
    originalUsd: Double,
    effectiveUsd: Double,
    hasDiscount: Boolean,
    store: Store,
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.End,
    effectiveStyle: TextStyle = MaterialTheme.typography.titleMedium.copy(
        fontFamily = ManropeFontFamily,
        fontFeatureSettings = "tnum",
    ),
    originalStyle: TextStyle = MaterialTheme.typography.labelSmall.copy(
        fontFeatureSettings = "tnum",
    ),
) {
    val kobaltColors = LocalKobaltColors.current
    Column(
        modifier = modifier,
        horizontalAlignment = horizontalAlignment,
    ) {
        if (hasDiscount) {
            Text(
                text = formatDualMoney(originalUsd, store),
                style = originalStyle.copy(textDecoration = TextDecoration.LineThrough),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Text(
            text = formatDualMoney(effectiveUsd, store),
            style = effectiveStyle,
            color = kobaltColors.cyanHighlight,
            maxLines = 1,
        )
    }
}

fun parseColorHex(hex: String?, fallback: Color = Color(0xFF1E293B)): Color {
    if (hex.isNullOrBlank()) return fallback
    return runCatching {
        Color(AndroidColor.parseColor(hex))
    }.getOrDefault(fallback)
}

@Composable
fun BicolorColorSwatch(
    primaryHex: String,
    secondaryHex: String? = null,
    size: Dp = 22.dp,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val primary = parseColorHex(primaryHex)
    val secondary = secondaryHex?.let { parseColorHex(it) }
    val ringColor = if (selected) LocalKobaltColors.current.cyanHighlight else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = ringColor,
                shape = CircleShape,
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val circlePath = Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(0f, 0f, this@Canvas.size.width, this@Canvas.size.height))
            }
            clipPath(circlePath) {
                drawRect(color = primary)
                if (secondary != null) {
                    val diagonal = Path().apply {
                        moveTo(this@Canvas.size.width, 0f)
                        lineTo(this@Canvas.size.width, this@Canvas.size.height)
                        lineTo(0f, this@Canvas.size.height)
                        close()
                    }
                    drawPath(path = diagonal, color = secondary)
                    drawLine(
                        color = Color.White.copy(alpha = 0.35f),
                        start = Offset(0f, this@Canvas.size.height),
                        end = Offset(this@Canvas.size.width, 0f),
                        strokeWidth = 1.5f
                    )
                }
            }
        }
    }
}

@Composable
fun QrCodeCard(
    payload: String,
    size: Dp = 180.dp,
    modifier: Modifier = Modifier,
) {
    val bitmap = remember(payload) {
        runCatching {
            val hints = mapOf(EncodeHintType.MARGIN to 1)
            val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 512, 512, hints)
            val w = matrix.width
            val h = matrix.height
            val pixels = IntArray(w * h)
            for (y in 0 until h) {
                val offset = y * w
                for (x in 0 until w) {
                    pixels[offset + x] = if (matrix.get(x, y)) AndroidColor.BLACK else AndroidColor.WHITE
                }
            }
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, w, 0, 0, w, h)
            }
        }.getOrNull()
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Código QR de tienda $payload",
                modifier = Modifier
                    .padding(12.dp)
                    .size(size),
            )
        } else {
            Box(
                modifier = Modifier.size(size),
                contentAlignment = Alignment.Center,
            ) {
                Text("QR", color = Color.Black, style = MaterialTheme.typography.headlineMedium)
            }
        }
    }
}

@Composable
fun KobaltTopBar(
    storeName: String,
    unreadNotifications: Int,
    onNotificationsClick: () -> Unit,
    modifier: Modifier = Modifier,
    titleOverride: String? = null,
    onBackClick: (() -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            if (onBackClick != null) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("top_bar_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            } else {
                Surface(
                    modifier = Modifier.size(38.dp),
                    shape = RoundedCornerShape(11.dp),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Storefront,
                            contentDescription = "kobaltPOS",
                            tint = LocalKobaltColors.current.cyanHighlight,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = titleOverride ?: "kobaltPOS",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = ManropeFontFamily),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (titleOverride == null) {
                    Text(
                        text = storeName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (trailingAction != null) {
                trailingAction()
            } else {
                IconButton(
                    onClick = onNotificationsClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("notifications_bell_button"),
                ) {
                    BadgedBox(
                        badge = {
                            if (unreadNotifications > 0) {
                                Badge(
                                    containerColor = LocalKobaltColors.current.cyanHighlight,
                                    contentColor = Color(0xFF00242A),
                                ) {
                                    Text(
                                        text = if (unreadNotifications > 99) "99+" else unreadNotifications.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = "Notificaciones",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun KobaltBrandFooter(
    syncState: SyncVisualState,
    onAboutClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val versionInfo = remember(context) { VersionUtils.getAppVersionInfo(context) }
    val kobaltColors = LocalKobaltColors.current
    val dotColor = when (syncState) {
        SyncVisualState.SYNCED -> kobaltColors.success
        SyncVisualState.SYNCING -> kobaltColors.warning
        SyncVisualState.OFFLINE -> MaterialTheme.colorScheme.error
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onAboutClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onAboutClick)
                } else Modifier
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.footer_brand_version, versionInfo.versionName),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            modifier = Modifier.testTag("footer_version_text"),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = syncState.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
            )
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, LocalKobaltColors.current.subtleBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                modifier = Modifier.size(52.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
            ) {
                Box(contentAlignment = Alignment.Center) { icon() }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

enum class KobaltImageLoadState {
    LOADING,
    SUCCESS,
    ERROR,
}

@Composable
fun KobaltProductImage(
    photoUri: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    placeholderIcon: ImageVector = Icons.Default.Inventory2,
    placeholderIconSize: Dp = 24.dp,
    isSyncPending: Boolean = false,
    hasSyncError: Boolean = false,
    showErrorDetails: Boolean = false,
    contentScale: ContentScale = ContentScale.Crop,
    backgroundColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    onLoadStateChanged: ((KobaltImageLoadState) -> Unit)? = null,
) {
    val context = LocalContext.current
    val kobaltColors = LocalKobaltColors.current

    Surface(
        modifier = modifier.clip(RoundedCornerShape(cornerRadius)),
        shape = RoundedCornerShape(cornerRadius),
        color = backgroundColor,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val cleanPhotoUri = remember(photoUri) {
                KobaltImageLoader.normalizeImageUrl(photoUri)
            }
            var retryCounter by remember(cleanPhotoUri) { mutableIntStateOf(0) }
            var lastErrorLabel by remember(cleanPhotoUri, retryCounter) { mutableStateOf<String?>(null) }
            var currentLoadState by remember(cleanPhotoUri, retryCounter) {
                mutableStateOf(
                    if (cleanPhotoUri != null) KobaltImageLoadState.LOADING else KobaltImageLoadState.ERROR
                )
            }

            LaunchedEffect(currentLoadState, cleanPhotoUri, retryCounter) {
                onLoadStateChanged?.invoke(currentLoadState)
            }

            if (cleanPhotoUri != null) {
                val request = remember(cleanPhotoUri, retryCounter) {
                    ImageRequest.Builder(context)
                        .data(cleanPhotoUri)
                        .crossfade(true)
                        .apply {
                            if (retryCounter > 0) {
                                memoryCachePolicy(CachePolicy.DISABLED)
                                diskCachePolicy(CachePolicy.WRITE_ONLY)
                                setParameter("retry_attempt", retryCounter)
                            }
                        }
                        .build()
                }
                SubcomposeAsyncImage(
                    model = request,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize(),
                    onLoading = {
                        currentLoadState = KobaltImageLoadState.LOADING
                    },
                    onSuccess = {
                        currentLoadState = KobaltImageLoadState.SUCCESS
                    },
                    onError = { state ->
                        Log.w("KobaltProductImage", "Failed to load image: $cleanPhotoUri", state.result.throwable)
                        lastErrorLabel = KobaltImageLoader.formatImageLoadError(state.result.throwable, cleanPhotoUri)
                        currentLoadState = KobaltImageLoadState.ERROR
                    },
                    loading = {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = kobaltColors.cyanHighlight,
                            )
                        }
                    },
                    error = {
                        if (showErrorDetails) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = placeholderIcon,
                                    contentDescription = null,
                                    tint = kobaltColors.cyanHighlight.copy(alpha = 0.8f),
                                    modifier = Modifier.size(placeholderIconSize),
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = lastErrorLabel ?: "No se pudo cargar la imagen",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                TextButton(
                                    onClick = { retryCounter++ },
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = kobaltColors.cyanHighlight,
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("retry_product_image_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Reintentar",
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = placeholderIcon,
                                    contentDescription = null,
                                    tint = kobaltColors.cyanHighlight.copy(alpha = 0.75f),
                                    modifier = Modifier.size(placeholderIconSize),
                                )
                            }
                        }
                    },
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = placeholderIcon,
                        contentDescription = null,
                        tint = kobaltColors.cyanHighlight,
                        modifier = Modifier.size(placeholderIconSize),
                    )
                }
            }

            if (isSyncPending || hasSyncError) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp),
                    shape = CircleShape,
                    color = if (hasSyncError) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f)
                    } else {
                        Color.Black.copy(alpha = 0.72f)
                    },
                ) {
                    Icon(
                        imageVector = if (hasSyncError) Icons.Default.CloudOff else Icons.Default.CloudUpload,
                        contentDescription = if (hasSyncError) {
                            "Error al subir foto"
                        } else {
                            "Foto pendiente de sincronizar"
                        },
                        tint = if (hasSyncError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            kobaltColors.cyanHighlight
                        },
                        modifier = Modifier
                            .padding(4.dp)
                            .size(13.dp),
                    )
                }
            }
        }
    }
}

