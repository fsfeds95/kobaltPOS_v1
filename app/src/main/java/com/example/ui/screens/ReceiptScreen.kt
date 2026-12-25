package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CurrencyType
import com.example.data.model.PaymentMethodType
import com.example.data.model.Sale
import com.example.data.model.Store
import com.example.ui.components.KobaltTopBar
import com.example.ui.components.OfferDiscountBadge
import com.example.ui.components.formatDualMoney
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ReceiptScreen(
    store: Store,
    sale: Sale,
    isBusy: Boolean = false,
    onBackToQuickSale: () -> Unit,
    onSharePdfReceipt: (Sale) -> Unit,
    onShareWhatsApp: (Sale) -> Unit = {},
) {
    val kobaltColors = LocalKobaltColors.current
    val fmt = remember { SimpleDateFormat("dd MMM yyyy • HH:mm", Locale("es", "ES")) }
    val paymentLabel = PaymentMethodType.entries.firstOrNull { it.name == sale.paymentMethod }?.label ?: sale.paymentMethod

    Column(modifier = Modifier.fillMaxSize()) {
        KobaltTopBar(
            storeName = store.name,
            unreadNotifications = 0,
            onNotificationsClick = {},
            titleOverride = "Recibo #${sale.folioNumber}",
            onBackClick = onBackToQuickSale,
            trailingAction = {},
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                modifier = Modifier.size(68.dp),
                shape = CircleShape,
                color = kobaltColors.success.copy(alpha = 0.16f),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = kobaltColors.success,
                        modifier = Modifier.size(38.dp),
                    )
                }
            }

            Text(
                text = "¡Venta completada!",
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = ManropeFontFamily),
            )
            Text(
                text = fmt.format(sale.createdAt?.toDate() ?: Date()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, kobaltColors.subtleBorder),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Folio", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("#${sale.folioNumber}", style = MaterialTheme.typography.titleSmall)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Cliente", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(sale.customerName, style = MaterialTheme.typography.titleSmall)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Cajero", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(sale.cashierName, style = MaterialTheme.typography.bodySmall)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Método", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(paymentLabel, style = MaterialTheme.typography.bodySmall)
                    }

                    HorizontalDivider(color = kobaltColors.subtleBorder)

                    sale.items.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "${item.quantity}x ${item.productName}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f, fill = false),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (item.hasProductDiscount) {
                                        OfferDiscountBadge(label = "-${item.productDiscountPercent.roundToInt()}%")
                                    }
                                }
                                val variantDesc = listOfNotNull(
                                    item.size.takeIf { it.isNotBlank() },
                                    item.colorName.takeIf { it.isNotBlank() },
                                ).joinToString(" • ")
                                if (variantDesc.isNotBlank()) {
                                    Text(variantDesc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                if (item.hasProductDiscount) {
                                    Text(
                                        text = formatDualMoney(item.resolvedOriginalLineTotal(), store),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            textDecoration = TextDecoration.LineThrough,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = formatDualMoney(item.lineTotal, store),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = kobaltColors.subtleBorder)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Subtotal", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatDualMoney(sale.subtotalExclTax, store), style = MaterialTheme.typography.bodySmall)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("IVA (${sale.taxRatePercent.toInt()}%)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatDualMoney(sale.taxAmount, store), style = MaterialTheme.typography.bodySmall)
                    }
                    val productSavingsUsd = sale.items.sumOf {
                        if (it.hasProductDiscount) it.productDiscountUsd * it.quantity.coerceAtLeast(1) else 0.0
                    }
                    if (productSavingsUsd > 0.0) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Ahorro ofertas en productos", style = MaterialTheme.typography.bodySmall, color = kobaltColors.warning)
                            Text("-${formatDualMoney(productSavingsUsd, store)}", style = MaterialTheme.typography.bodySmall, color = kobaltColors.warning)
                        }
                    }
                    if (sale.discountAmount > 0.0) {
                        val couponPrefix = sale.couponCode?.takeIf { it.isNotBlank() }?.let { " • Cupón $it" } ?: ""
                        val pctSuffix = if (sale.discountPercent > 0.0) " (${"%.1f".format(Locale.US, sale.discountPercent)}%)" else ""
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Descuento$couponPrefix$pctSuffix", style = MaterialTheme.typography.bodySmall, color = kobaltColors.success)
                            Text("-${formatDualMoney(sale.discountAmount, store)}", style = MaterialTheme.typography.bodySmall, color = kobaltColors.success)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Total pagado", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = formatDualMoney(sale.totalAmount, store),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = ManropeFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = kobaltColors.cyanHighlight,
                        )
                    }
                    if (sale.paymentSplits.isNotEmpty()) {
                        HorizontalDivider(color = kobaltColors.subtleBorder)
                        Text("Desglose de pago mixto", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        sale.paymentSplits.forEach { split ->
                            val methodName = PaymentMethodType.entries.firstOrNull { it.name == split.method }?.label ?: split.method
                            val sym = if (split.currency == CurrencyType.BS.name) "Bs " else "$"
                            val refPart = split.reference?.takeIf { it.isNotBlank() }?.let { " • Ref $it" } ?: ""
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("$methodName$refPart", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("$sym${"%,.2f".format(Locale.US, split.originalAmount)}", style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"))
                            }
                        }
                    }
                    if (sale.changeAmount > 0.0) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Vuelto entregado", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(formatDualMoney(sale.changeAmount, store), style = MaterialTheme.typography.titleSmall, color = kobaltColors.success)
                        }
                    }
                }
            }

            Button(
                onClick = { onShareWhatsApp(sale) },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("receipt_whatsapp_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = kobaltColors.success,
                    contentColor = Color(0xFF002410),
                ),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF002410),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Preparando PDF...", fontWeight = FontWeight.SemiBold)
                } else {
                    Icon(Icons.AutoMirrored.Filled.Send, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Enviar recibo por WhatsApp", fontWeight = FontWeight.SemiBold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = { onSharePdfReceipt(sale) },
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("receipt_share_pdf_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.Share, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Compartir PDF")
                }
                Button(
                    onClick = onBackToQuickSale,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("receipt_new_sale_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.AddShoppingCart, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Nueva venta")
                }
            }
        }
    }
}
