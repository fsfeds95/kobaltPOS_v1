package com.example.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import com.example.data.model.CurrencyType
import com.example.data.model.Store
import com.example.data.model.TelegramOrder
import com.example.data.model.TelegramOrderStatus
import com.example.ui.components.formatDualMoney
import com.example.ui.theme.LocalKobaltColors
import com.example.util.TelegramBotLogic

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelegramOrderDetailSheet(
    store: Store,
    order: TelegramOrder,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onApprove: () -> Unit,
    onReject: (reason: String) -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showProofZoom by remember { mutableStateOf(false) }
    var showApproveConfirm by remember { mutableStateOf(false) }
    var showRejectDialog by remember { mutableStateOf(false) }
    var rejectionReason by remember { mutableStateOf("") }

    val statusColor = when (order.status) {
        TelegramOrderStatus.APPROVED.name -> Color(0xFF10B981)
        TelegramOrderStatus.REJECTED.name -> MaterialTheme.colorScheme.error
        else -> kobaltColors.cyanHighlight
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${order.folioNumber} • ${order.orderTypeLabel}",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = order.customerName + (order.telegramUsername?.takeIf { it.isNotBlank() }?.let { " (@$it)" } ?: ""),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = statusColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                ) {
                    Text(
                        text = order.statusLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            // Payment validation details
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "DATOS DEL PAGO (${order.paymentMethodLabel.uppercase()})",
                        style = MaterialTheme.typography.labelSmall,
                        color = kobaltColors.cyanHighlight,
                    )
                    DetailLine("Referencia bancaria", order.paymentReference)
                    DetailLine("Teléfono emisor", order.payerPhone)
                    order.customerPhone?.takeIf { it.isNotBlank() && it != order.payerPhone }?.let {
                        DetailLine("Teléfono contacto", it)
                    }
                    order.customerTaxId?.takeIf { it.isNotBlank() }?.let {
                        DetailLine("Cédula / RIF", it)
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = kobaltColors.subtleBorder)
                    DetailLine(
                        label = "Total del pedido",
                        value = formatDualMoney(order.totalAmountUsd, store),
                    )
                    DetailLine(
                        label = if (order.isLayaway) "Abono inicial reportado" else "Monto pagado",
                        value = formatDualMoney(order.depositAmountUsd, store),
                        highlight = true,
                    )
                    if (order.isLayaway) {
                        DetailLine(
                            label = "Saldo restante",
                            value = formatDualMoney(order.remainingBalanceUsd, store),
                        )
                    }
                }
            }

            // Proof screenshot preview
            if (!order.proofImageUrl.isNullOrBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "COMPROBANTE ADJUNTO (TOCA PARA AMPLIAR)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showProofZoom = true }
                            .testTag("tg_proof_preview"),
                    ) {
                        SubcomposeAsyncImage(
                            model = order.proofImageUrl,
                            contentDescription = "Comprobante de pago del pedido ${order.folioNumber}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            loading = {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                }
                            },
                            error = {
                                Surface(
                                    modifier = Modifier.fillMaxSize(),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Icon(Icons.Default.Image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(Modifier.height(6.dp))
                                        Text("No se pudo cargar la imagen", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            },
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = kobaltColors.cyanHighlight)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (!order.proofTelegramFileId.isNullOrBlank()) {
                                "Comprobante enviado en Telegram (revisa el mensaje del bot para ver la captura en alta resolución)."
                            } else {
                                "Sin captura URL externa registrada."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Items list
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "PRODUCTOS (${order.items.sumOf { it.quantity }} unid.)",
                        style = MaterialTheme.typography.labelSmall,
                        color = kobaltColors.cyanHighlight,
                    )
                    order.items.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${item.quantity}x ${item.productName}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                )
                                val meta = listOf(item.size, item.colorName, item.sku).filter { it.isNotBlank() }.joinToString(" • ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Text(
                                text = formatDualMoney(item.lineTotal, store),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }

            if (order.stockReserved && order.isPending) {
                Text(
                    text = "El stock ya está reservado temporalmente. Al aprobar se registrará la ${if (order.isLayaway) "reserva de apartado" else "venta"} sin volver a descontar stock.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!order.reviewedByName.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = statusColor.copy(alpha = 0.1f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Revisado por: ${order.reviewedByName}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = statusColor,
                        )
                        order.rejectionReason?.takeIf { it.isNotBlank() }?.let {
                            Text(text = "Motivo: $it", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (TelegramBotLogic.canApprove(order)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { showRejectDialog = true },
                        enabled = !isBusy,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("tg_reject_order_button"),
                    ) {
                        Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Rechazar")
                    }
                    Button(
                        onClick = { showApproveConfirm = true },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("tg_approve_order_button"),
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Aprobar pago")
                    }
                }
            }
        }
    }

    if (showProofZoom && !order.proofImageUrl.isNullOrBlank()) {
        Dialog(
            onDismissRequest = { showProofZoom = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(modifier = Modifier.fillMaxSize().clickable { showProofZoom = false }) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color.Black.copy(alpha = 0.94f)) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        SubcomposeAsyncImage(
                            model = order.proofImageUrl,
                            contentDescription = "Comprobante ampliado",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                        )
                        IconButton(
                            onClick = { showProofZoom = false },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(16.dp)
                                .testTag("tg_proof_zoom_close"),
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Cerrar vista ampliada", tint = Color.White)
                        }
                    }
                }
            }
        }
    }

    if (showApproveConfirm) {
        AlertDialog(
            onDismissRequest = { showApproveConfirm = false },
            title = { Text("Confirmar aprobación") },
            text = {
                Text(
                    if (order.isLayaway) {
                        "¿Confirmas que verificaste el abono de ${formatDualMoney(order.depositAmountUsd, store)}? Se creará el apartado ${order.folioNumber} y se notificará al cliente en Telegram."
                    } else {
                        "¿Confirmas que verificaste el pago total de ${formatDualMoney(order.totalAmountUsd, store)}? Se registrará la venta ${order.folioNumber} y se notificará al cliente en Telegram."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showApproveConfirm = false
                        onApprove()
                    },
                    modifier = Modifier.testTag("tg_confirm_approve_button"),
                ) {
                    Text("Aprobar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showApproveConfirm = false }) { Text("Cancelar") }
            },
        )
    }

    if (showRejectDialog) {
        AlertDialog(
            onDismissRequest = { showRejectDialog = false },
            title = { Text("Rechazar pedido ${order.folioNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("El stock reservado volverá automáticamente al inventario y se avisará al cliente en Telegram.")
                    OutlinedTextField(
                        value = rejectionReason,
                        onValueChange = { rejectionReason = it.take(300) },
                        label = { Text("Motivo del rechazo") },
                        placeholder = { Text("Ej. Referencia no encontrada en banco") },
                        modifier = Modifier.fillMaxWidth().testTag("tg_reject_reason_input"),
                        maxLines = 3,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRejectDialog = false
                        onReject(rejectionReason)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("tg_confirm_reject_button"),
                ) {
                    Text("Rechazar y devolver stock")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRejectDialog = false }) { Text("Cancelar") }
            },
        )
    }
}

@Composable
private fun DetailLine(label: String, value: String, highlight: Boolean = false) {
    val kobaltColors = LocalKobaltColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium),
            color = if (highlight) kobaltColors.cyanHighlight else MaterialTheme.colorScheme.onSurface,
        )
    }
}
