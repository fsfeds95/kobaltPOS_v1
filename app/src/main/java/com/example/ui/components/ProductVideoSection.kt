package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ProductVideo
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import com.example.util.ProductVideoProcessor

@Composable
fun ProductVideoFormCard(
    videos: List<ProductVideo>,
    existingRemoteVideoUrls: Set<String>,
    isValidatingVideo: Boolean,
    validatingCount: Int,
    validationError: String?,
    videoSyncPending: Boolean,
    videoSyncError: String?,
    onPickVideoClick: () -> Unit,
    onPreviewVideo: (ProductVideo) -> Unit,
    onRemoveVideo: (ProductVideo) -> Unit,
    onRetryVideoUpload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val kobaltColors = LocalKobaltColors.current
    val maxVideos = ProductVideo.MAX_VIDEOS_PER_PRODUCT
    val canAddMore = videos.size < maxVideos && !isValidatingVideo
    val stagedLocalCount = videos.count { ProductVideoProcessor.isStagedLocalFile(it.url) }

    Card(
        modifier = modifier.fillMaxWidth(),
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
                        text = "Videos cortos (.mp4 / .webm)",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = ManropeFontFamily),
                    )
                    Text(
                        text = "Máx. 30 s · Máx. 15 MB · Se optimizan a .webm 720p sin audio",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (videos.isNotEmpty()) {
                        kobaltColors.cyanHighlight.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ) {
                    Text(
                        text = "${videos.size} / $maxVideos",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (videos.isNotEmpty()) {
                            kobaltColors.cyanHighlight
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            OutlinedButton(
                onClick = onPickVideoClick,
                enabled = canAddMore,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("product_pick_video_button"),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.VideoLibrary,
                    contentDescription = null,
                    tint = if (canAddMore) kobaltColors.cyanHighlight else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (videos.size >= maxVideos) "Límite de $maxVideos videos alcanzado" else "Agregar video (.mp4 o .webm)",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            AnimatedVisibility(visible = isValidatingVideo) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(999.dp)),
                        color = kobaltColors.cyanHighlight,
                    )
                    Text(
                        text = "Validando $validatingCount video(s)…",
                        style = MaterialTheme.typography.labelSmall,
                        color = kobaltColors.cyanHighlight,
                    )
                }
            }

            if (videos.isEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = canAddMore, onClick = onPickVideoClick),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp, horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Videocam,
                            contentDescription = null,
                            tint = kobaltColors.cyanHighlight,
                            modifier = Modifier.size(28.dp),
                        )
                        Text(
                            text = "Agrega clips cortos .mp4 o .webm para mostrar este producto en acción",
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "Se convertirán y comprimirán automáticamente a .webm sin audio en Cloudinary.",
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
                        .testTag("product_video_row"),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(
                        items = videos,
                        key = { idx, item -> "${idx}_${item.url}" },
                    ) { idx, video ->
                        val isStagedLocal = ProductVideoProcessor.isStagedLocalFile(video.url)
                        val hasItemError = videoSyncError != null &&
                            (isStagedLocal || video.url in existingRemoteVideoUrls)

                        Surface(
                            modifier = Modifier
                                .width(136.dp)
                                .testTag("product_video_card_$idx"),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (hasItemError) MaterialTheme.colorScheme.error else kobaltColors.subtleBorder,
                            ),
                        ) {
                            Column {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(92.dp)
                                        .clickable { onPreviewVideo(video) },
                                ) {
                                    KobaltVideoThumbnail(
                                        video = video,
                                        contentDescription = "Video corto ${idx + 1}",
                                        modifier = Modifier.fillMaxSize(),
                                        cornerRadius = 12.dp,
                                        isSyncPending = isStagedLocal || (videoSyncPending && isStagedLocal),
                                        hasSyncError = hasItemError,
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 8.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = ProductVideoProcessor.formatFileSize(video.sizeBytes),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                        )
                                        val statusLabel = when {
                                            hasItemError -> "Error"
                                            isStagedLocal -> "Pendiente"
                                            else -> "Listo"
                                        }
                                        Text(
                                            text = statusLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when {
                                                hasItemError -> MaterialTheme.colorScheme.error
                                                isStagedLocal -> kobaltColors.cyanHighlight
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                        )
                                    }

                                    IconButton(
                                        onClick = { onRemoveVideo(video) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("product_video_remove_button_$idx"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Quitar video ${idx + 1}",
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
                validationError != null -> {
                    Text(
                        text = validationError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                videoSyncError != null -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Error Cloudinary: $videoSyncError",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = onRetryVideoUpload,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reintentar")
                        }
                    }
                }
                stagedLocalCount > 0 -> {
                    val plural = if (stagedLocalCount == 1) "1 video listo" else "$stagedLocalCount videos listos"
                    Text(
                        text = "$plural • Se convertirán a .webm sin audio en Cloudinary al guardar.",
                        style = MaterialTheme.typography.labelSmall,
                        color = kobaltColors.cyanHighlight,
                    )
                }
            }
        }
    }
}
