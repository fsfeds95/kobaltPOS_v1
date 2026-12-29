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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.data.model.Product
import com.example.data.model.ProductVariant
import com.example.data.model.Sale
import com.example.data.model.SaleItem
import com.example.data.model.SaleStatusType
import com.example.data.model.Store
import com.example.ui.components.BicolorColorSwatch
import com.example.ui.components.KobaltTopBar
import com.example.ui.components.OfferDiscountBadge
import com.example.ui.components.formatDualMoney
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import com.example.util.SaleExchangeLogic
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private data class ExchangeRequest(
    val itemIndex: Int,
    val item: SaleItem,
    val product: Product,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaleDetailScreen(
    store: Store,
    sale: Sale,
    isBusy: Boolean,
    products: List<Product> = emptyList(),
    canManageExchange: Boolean = false,
    onBack: () -> Unit,
    onExportPdf: (Sale) -> Unit,
    onShareWhatsApp: (Sale) -> Unit = {},
    onVoidSale: (Sale) -> Unit,
    onExchangeItemVariant: (sale: Sale, itemIndex: Int, targetVariant: ProductVariant, exchangeQty: Int) -> Unit = { _, _, _, _ -> },
) {
    val kobaltColors = LocalKobaltColors.current
    var showVoidConfirm by remember { mutableStateOf(false) }
    var activeExchange by remember { mutableStateOf<ExchangeRequest?>(null) }
    val isVoided = sale.status == SaleStatusType.VOIDED.name
    val fmt = remember { SimpleDateFormat("dd MMM yyyy • HH:mm", Locale("es", "ES")) }
    val paymentLabel = PaymentMethodType.entries.firstOrNull { it.name == sale.paymentMethod }?.label ?: sale.paymentMethod
    val initials = sale.customerName.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "CF" }

    Column(modifier = Modifier.fillMaxSize()) {
        KobaltTopBar(
            storeName = store.name,
            unreadNotifications = 0,
            onNotificationsClick = {},
            titleOverride = "Venta #${sale.folioNumber}",
            onBackClick = onBack,
            trailingAction = {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isVoided) MaterialTheme.colorScheme.errorContainer else kobaltColors.success.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = if (isVoided) "Anulada" else "Completada",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isVoided) MaterialTheme.colorScheme.onErrorContainer else kobaltColors.success,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = fmt.format(sale.createdAt?.toDate() ?: Date()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Customer card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, kobaltColors.subtleBorder),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier.size(44.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(initials, style = MaterialTheme.typography.titleSmall, color = Color.White)
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(sale.customerName, style = MaterialTheme.typography.titleMedium)
                        Text("Comprador asociado", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Items
            Text(
                text = "Artículos vendidos (${sale.items.sumOf { it.quantity }} uds.)",
                style = MaterialTheme.typography.titleSmall,
            )
            sale.items.forEachIndexed { index, item ->
                val matchedProduct = products.firstOrNull { it.id == item.productId }
                val canExchangeItem = canManageExchange &&
                    !isVoided &&
                    matchedProduct != null &&
                    matchedProduct.hasVariants &&
                    matchedProduct.variants.size > 1 &&
                    item.variantId.isNotBlank()
                val soldVariant = matchedProduct?.variants?.firstOrNull { it.variantId == item.variantId }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = item.productName,
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f, fill = false),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (item.hasProductDiscount) {
                                        OfferDiscountBadge(label = "-${item.productDiscountPercent.roundToInt()}%")
                                    }
                                }
                                Text("SKU: ${item.sku}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                val chips = listOfNotNull(
                                    item.size.takeIf { it.isNotBlank() }?.let { "Talla: $it" },
                                    item.colorName.takeIf { it.isNotBlank() }?.let { "Color: $it" },
                                )
                                if (chips.isNotEmpty() || soldVariant != null) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (soldVariant != null) {
                                            BicolorColorSwatch(
                                                primaryHex = soldVariant.primaryColorHex,
                                                secondaryHex = soldVariant.secondaryColorHex,
                                                size = 16.dp,
                                            )
                                        }
                                        chips.forEach { chip ->
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            ) {
                                                Text(
                                                    text = chip,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                )
                                            }
                                        }
                                    }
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
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = ManropeFontFamily, fontFeatureSettings = "tnum"),
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = "${item.quantity} ×",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (item.hasProductDiscount) {
                                        Text(
                                            text = formatDualMoney(item.resolvedOriginalUnitPriceExclTax(), store),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                textDecoration = TextDecoration.LineThrough,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = formatDualMoney(item.unitPriceExclTax, store),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        if (canExchangeItem && matchedProduct != null) {
                            HorizontalDivider(color = kobaltColors.subtleBorder.copy(alpha = 0.6f))
                            TextButton(
                                onClick = {
                                    activeExchange = ExchangeRequest(
                                        itemIndex = index,
                                        item = item,
                                        product = matchedProduct,
                                    )
                                },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .align(Alignment.End)
                                    .testTag("sale_item_exchange_btn_$index"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = "Cambiar talla o color",
                                    tint = kobaltColors.cyanHighlight,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Cambiar talla/color",
                                    color = kobaltColors.cyanHighlight,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }

            // Totals Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, kobaltColors.subtleBorder),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        val couponPrefix = sale.couponCode?.takeIf { it.isNotBlank() }?.let { " • Cupón $it" } ?: ""
                        val pctSuffix = if (sale.discountPercent > 0.0) " (${"%.1f".format(Locale.US, sale.discountPercent)}%)" else ""
                        Text(
                            text = "Descuento$couponPrefix$pctSuffix",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (!sale.couponCode.isNullOrBlank()) kobaltColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (sale.discountAmount > 0.0) "-${formatDualMoney(sale.discountAmount, store)}" else formatDualMoney(0.0, store),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (!sale.couponCode.isNullOrBlank()) kobaltColors.success else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    HorizontalDivider(color = kobaltColors.subtleBorder)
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
                        Text("Desglose mixto", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                }
            }

            // Payment & Cashier info row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.CreditCard, null, tint = kobaltColors.cyanHighlight, modifier = Modifier.size(18.dp))
                        Text("Método", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(paymentLabel, style = MaterialTheme.typography.titleSmall)
                    }
                }
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.Badge, null, tint = kobaltColors.cyanHighlight, modifier = Modifier.size(18.dp))
                        Text("Cajero", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(sale.cashierName, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }

            Button(
                onClick = { onShareWhatsApp(sale) },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("sale_detail_whatsapp_button"),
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

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { onExportPdf(sale) },
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sale_detail_reprint_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.Print, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reimprimir")
                }
                Button(
                    onClick = { onExportPdf(sale) },
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sale_detail_export_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.Share, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Exportar")
                }
            }

            if (!isVoided) {
                OutlinedButton(
                    onClick = { showVoidConfirm = true },
                    enabled = !isBusy,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("sale_detail_void_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.Cancel, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Anular venta", color = MaterialTheme.colorScheme.error)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }

    if (showVoidConfirm) {
        AlertDialog(
            onDismissRequest = { showVoidConfirm = false },
            title = { Text("¿Anular venta #${sale.folioNumber}?") },
            text = { Text("Esta acción marcará el ticket como anulado y devolverá automáticamente las unidades al inventario.") },
            confirmButton = {
                TextButton(onClick = {
                    showVoidConfirm = false
                    onVoidSale(sale)
                }) {
                    Text("Sí, anular venta", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showVoidConfirm = false }) {
                    Text("Cancelar")
                }
            },
        )
    }

    activeExchange?.let { request ->
        VariantExchangeBottomSheet(
            request = request,
            isBusy = isBusy,
            onDismiss = { activeExchange = null },
            onConfirm = { targetVariant, qty ->
                activeExchange = null
                onExchangeItemVariant(sale, request.itemIndex, targetVariant, qty)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VariantExchangeBottomSheet(
    request: ExchangeRequest,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (targetVariant: ProductVariant, exchangeQty: Int) -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val item = request.item
    val product = request.product
    val sourceVariant = remember(product, item.variantId) {
        product.variants.firstOrNull { it.variantId == item.variantId }
    }
    var exchangeQty by remember(request) { mutableIntStateOf(1) }
    var selectedVariantId by remember(request) { mutableStateOf<String?>(null) }

    val selectedVariant = remember(product, selectedVariantId) {
        product.variants.firstOrNull { it.variantId == selectedVariantId }
    }
    val canSubmit = selectedVariant != null &&
        selectedVariant.variantId != item.variantId &&
        selectedVariant.stock >= exchangeQty &&
        sourceVariant != null &&
        SaleExchangeLogic.isSamePriceVariant(product, sourceVariant, selectedVariant) &&
        !isBusy

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.testTag("variant_exchange_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.SwapHoriz,
                    contentDescription = null,
                    tint = kobaltColors.cyanHighlight,
                )
                Column {
                    Text(
                        text = "Cambiar talla o color",
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = ManropeFontFamily),
                    )
                    Text(
                        text = item.productName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = kobaltColors.cyanHighlight.copy(alpha = 0.12f),
            ) {
                Text(
                    text = "Mismo precio — ajuste atómico de stock (+$exchangeQty a original, -$exchangeQty a nueva variante).",
                    style = MaterialTheme.typography.bodySmall,
                    color = kobaltColors.cyanHighlight,
                    modifier = Modifier.padding(12.dp),
                )
            }

            // Current sold variant summary
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (sourceVariant != null) {
                        BicolorColorSwatch(
                            primaryHex = sourceVariant.primaryColorHex,
                            secondaryHex = sourceVariant.secondaryColorHex,
                            size = 24.dp,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Variante actual",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Talla ${item.size} • ${item.colorName} (${item.quantity} uds vendidas)",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }

            // Partial quantity selector if quantity > 1
            if (item.quantity > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Unidades a cambiar", style = MaterialTheme.typography.titleSmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { exchangeQty = (exchangeQty - 1).coerceAtLeast(1) },
                            enabled = exchangeQty > 1,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("exchange_qty_minus"),
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Restar unidad")
                        }
                        Text(
                            text = "$exchangeQty / ${item.quantity}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                        IconButton(
                            onClick = { exchangeQty = (exchangeQty + 1).coerceAtMost(item.quantity) },
                            enabled = exchangeQty < item.quantity,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("exchange_qty_plus"),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Sumar unidad")
                        }
                    }
                }
            }

            Text(
                text = "Selecciona la nueva variante",
                style = MaterialTheme.typography.titleSmall,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                product.variants.forEach { variant ->
                    val isSource = variant.variantId == item.variantId
                    val samePrice = sourceVariant != null &&
                        SaleExchangeLogic.isSamePriceVariant(product, sourceVariant, variant)
                    val hasStock = variant.stock >= exchangeQty
                    val enabled = !isSource && samePrice && hasStock
                    val isSelected = selectedVariantId == variant.variantId

                    val statusText = when {
                        isSource -> "Vendida originalmente"
                        !samePrice -> "Precio distinto"
                        !hasStock -> "Stock insuficiente (${variant.stock})"
                        else -> "Disponible: ${variant.stock} uds"
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = enabled) {
                                selectedVariantId = variant.variantId
                            }
                            .testTag("exchange_variant_option_${variant.variantId}"),
                        shape = RoundedCornerShape(14.dp),
                        color = when {
                            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            enabled -> MaterialTheme.colorScheme.surfaceContainerHigh
                            else -> MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) kobaltColors.cyanHighlight else kobaltColors.subtleBorder,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            BicolorColorSwatch(
                                primaryHex = variant.primaryColorHex,
                                secondaryHex = variant.secondaryColorHex,
                                size = 26.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Talla ${variant.size} • ${variant.colorName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        isSource -> MaterialTheme.colorScheme.onSurfaceVariant
                                        !samePrice || !hasStock -> MaterialTheme.colorScheme.error
                                        else -> kobaltColors.success
                                    },
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Seleccionada",
                                    tint = kobaltColors.cyanHighlight,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("exchange_cancel_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Cancelar")
                }
                Button(
                    onClick = {
                        selectedVariant?.let { onConfirm(it, exchangeQty) }
                    },
                    enabled = canSubmit,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("exchange_confirm_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(
                        text = if (exchangeQty == item.quantity) "Confirmar cambio" else "Cambiar $exchangeQty ud(s)",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

