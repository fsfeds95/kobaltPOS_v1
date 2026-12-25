package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CurrencyType
import com.example.data.model.Layaway
import com.example.data.model.LayawayStatus
import com.example.data.model.PaymentMethodType
import com.example.data.model.PaymentSplit
import com.example.data.model.Store
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KobaltTopBar
import com.example.ui.components.MixedPaymentBuilder
import com.example.ui.components.PaymentSplitDraft
import com.example.ui.components.formatDualMoney
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import com.example.util.CommercialCalculations
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayawaysScreen(
    store: Store,
    layaways: List<Layaway>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onAddPayment: (
        layaway: Layaway,
        method: PaymentMethodType,
        singleAmountStoreCurrency: Double,
        reference: String?,
        splits: List<PaymentSplit>,
    ) -> Unit,
    onCancelLayaway: (Layaway) -> Unit,
    onShareWhatsApp: (Layaway) -> Unit,
    onOpenLinkedSale: (String) -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    var search by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(LayawayStatus.OPEN) }
    var paymentTarget by remember { mutableStateOf<Layaway?>(null) }
    var cancelTarget by remember { mutableStateOf<Layaway?>(null) }
    val expandedIds = remember { mutableStateOf(setOf<String>()) }
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale("es", "ES")) }
    val timeFormat = remember { SimpleDateFormat("dd MMM • HH:mm", Locale("es", "ES")) }

    val filtered = remember(layaways, search, selectedFilter) {
        layaways.filter { l ->
            val matchesStatus = l.status == selectedFilter.name
            val matchesQuery = search.isBlank() ||
                l.customerName.contains(search, ignoreCase = true) ||
                l.folioNumber.contains(search, ignoreCase = true) ||
                l.items.any { it.productName.contains(search, ignoreCase = true) }
            matchesStatus && matchesQuery
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        KobaltTopBar(
            storeName = store.name,
            unreadNotifications = 0,
            onNotificationsClick = {},
            titleOverride = "Apartados de clientes",
            onBackClick = onBack,
            trailingAction = {},
        )

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Buscar por cliente, #folio o producto…") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("layaways_search_input"),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LayawayStatus.entries.forEach { status ->
                val count = layaways.count { it.status == status.name }
                FilterChip(
                    selected = selectedFilter == status,
                    onClick = { selectedFilter = status },
                    label = { Text("${status.label} ($count)") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.White,
                    ),
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = { Icon(Icons.Default.BookmarkAdded, null, tint = MaterialTheme.colorScheme.primary) },
                        title = "Sin apartados ${selectedFilter.label.lowercase()}s",
                        subtitle = "Crea apartados desde Caja en modo Administrador o Dueño para reservar stock con abonos parciales.",
                    )
                }
            } else {
                items(filtered, key = { it.id }) { layaway ->
                    val isOpen = layaway.status == LayawayStatus.OPEN.name
                    val isExpanded = layaway.id in expandedIds.value
                    val progress = if (layaway.totalAmountUsd > 0.0) {
                        (layaway.paidAmountUsd / layaway.totalAmountUsd).toFloat().coerceIn(0f, 1f)
                    } else 0f

                    val statusColor = when (layaway.status) {
                        LayawayStatus.COMPLETED.name -> kobaltColors.success
                        LayawayStatus.CANCELLED.name -> MaterialTheme.colorScheme.error
                        else -> kobaltColors.cyanHighlight
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("layaway_card_${layaway.id}"),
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
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "#${layaway.folioNumber} • ${layaway.customerName}",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = ManropeFontFamily,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val metaParts = listOfNotNull(
                                        layaway.customerPhone?.takeIf { it.isNotBlank() },
                                        layaway.dueDateMillis?.let { "Vence ${dateFormat.format(Date(it))}" },
                                    ).joinToString(" • ")
                                    if (metaParts.isNotBlank()) {
                                        Text(
                                            text = metaParts,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = statusColor.copy(alpha = 0.16f),
                                ) {
                                    Text(
                                        text = LayawayStatus.entries.firstOrNull { it.name == layaway.status }?.label
                                            ?: layaway.status,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = statusColor,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            Text(
                                text = layaway.items.joinToString(", ") { "${it.quantity}x ${it.productName}" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )

                            if (!layaway.couponCode.isNullOrBlank() || layaway.discountAmount > 0.0) {
                                val label = if (!layaway.couponCode.isNullOrBlank()) {
                                    "Cupón ${layaway.couponCode} (-${formatDualMoney(layaway.discountAmount, store)})"
                                } else {
                                    "Descuento aplicado (-${formatDualMoney(layaway.discountAmount, store)})"
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = kobaltColors.success,
                                )
                            }

                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp),
                                color = statusColor,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text("Abonado", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = formatDualMoney(layaway.paidAmountUsd, store),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        color = kobaltColors.success,
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("Total", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = formatDualMoney(layaway.totalAmountUsd, store),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Saldo restante", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = formatDualMoney(layaway.remainingBalanceUsd, store),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = if (isOpen) kobaltColors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            // Payment history toggle
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        expandedIds.value = if (isExpanded) {
                                            expandedIds.value - layaway.id
                                        } else {
                                            expandedIds.value + layaway.id
                                        }
                                    }
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Historial de abonos (${layaway.payments.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = kobaltColors.cyanHighlight,
                                )
                                Icon(
                                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = kobaltColors.cyanHighlight,
                                )
                            }

                            AnimatedVisibility(visible = isExpanded) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    HorizontalDivider(color = kobaltColors.subtleBorder)
                                    layaway.payments.forEach { p ->
                                        val methodLabel = PaymentMethodType.entries.firstOrNull { it.name == p.paymentMethod }?.label
                                            ?: p.paymentMethod
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "$methodLabel • ${p.collectedByName}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                )
                                                Text(
                                                    text = timeFormat.format(Date(p.createdAtMillis)) +
                                                        (p.reference?.let { " • Ref: $it" } ?: ""),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Text(
                                                text = formatDualMoney(p.amountUsd, store),
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontFeatureSettings = "tnum",
                                                ),
                                                color = kobaltColors.success,
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = kobaltColors.subtleBorder)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { onShareWhatsApp(layaway) },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("layaway_whatsapp_button_${layaway.id}"),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Send, null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("WhatsApp", maxLines = 1)
                                }

                                if (isOpen) {
                                    Button(
                                        onClick = { paymentTarget = layaway },
                                        enabled = !isBusy,
                                        modifier = Modifier
                                            .weight(1.2f)
                                            .height(44.dp)
                                            .testTag("layaway_add_payment_button_${layaway.id}"),
                                        shape = RoundedCornerShape(12.dp),
                                    ) {
                                        Text("Registrar abono", maxLines = 1)
                                    }
                                } else if (layaway.status == LayawayStatus.COMPLETED.name && !layaway.linkedSaleId.isNullOrBlank()) {
                                    Button(
                                        onClick = { onOpenLinkedSale(layaway.linkedSaleId) },
                                        modifier = Modifier
                                            .weight(1.2f)
                                            .height(44.dp),
                                        shape = RoundedCornerShape(12.dp),
                                    ) {
                                        Icon(Icons.Default.ReceiptLong, null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Ver venta", maxLines = 1)
                                    }
                                }
                            }

                            if (isOpen) {
                                TextButton(
                                    onClick = { cancelTarget = layaway },
                                    enabled = !isBusy,
                                    modifier = Modifier.align(Alignment.End),
                                ) {
                                    Icon(Icons.Default.Cancel, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Cancelar y devolver stock", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    paymentTarget?.let { target ->
        LayawayPaymentSheet(
            store = store,
            layaway = target,
            isBusy = isBusy,
            onDismiss = { paymentTarget = null },
            onConfirmPayment = { method, singleAmountStoreCur, ref, splits ->
                paymentTarget = null
                onAddPayment(target, method, singleAmountStoreCur, ref, splits)
            },
        )
    }

    cancelTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { cancelTarget = null },
            title = { Text("¿Cancelar apartado #${target.folioNumber}?") },
            text = {
                Text("Se marcará el apartado de ${target.customerName} como cancelado y se devolverán automáticamente las unidades reservadas al inventario.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val toCancel = target
                        cancelTarget = null
                        onCancelLayaway(toCancel)
                    }
                ) {
                    Text("Sí, cancelar y restaurar stock", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { cancelTarget = null }) {
                    Text("Volver")
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LayawayPaymentSheet(
    store: Store,
    layaway: Layaway,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirmPayment: (
        method: PaymentMethodType,
        singleAmountStoreCurrency: Double,
        reference: String?,
        splits: List<PaymentSplit>,
    ) -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    val storeCurrency = if (store.primaryCurrency == CurrencyType.BS.name) CurrencyType.BS else CurrencyType.USD
    val remainingInStoreCurrency = CommercialCalculations.fromBaseUsd(
        layaway.remainingBalanceUsd,
        storeCurrency,
        store.exchangeRateBsPerUsd,
    )

    var selectedMethod by remember { mutableStateOf(PaymentMethodType.CASH) }
    var amountText by remember(layaway.id) {
        mutableStateOf("%.2f".format(Locale.US, remainingInStoreCurrency))
    }
    var referenceText by remember { mutableStateOf("") }
    var mixedDrafts by remember(layaway.id) {
        mutableStateOf(
            listOf(
                PaymentSplitDraft(
                    method = PaymentMethodType.CASH,
                    currency = storeCurrency,
                    amountText = "%.2f".format(Locale.US, remainingInStoreCurrency),
                )
            )
        )
    }

    val resolvedSplits = remember(mixedDrafts, store.exchangeRateBsPerUsd) {
        mixedDrafts.mapNotNull { it.toPaymentSplit(store.exchangeRateBsPerUsd) }
    }
    val singleAmount = amountText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val isValid = if (selectedMethod == PaymentMethodType.MIXED) {
        resolvedSplits.sumOf { it.amountUsd } > 0.005
    } else {
        singleAmount > 0.005
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Abonar a #${layaway.folioNumber}",
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = ManropeFontFamily),
            )
            Text(
                text = "${layaway.customerName} • Saldo pendiente: ${formatDualMoney(layaway.remainingBalanceUsd, store)}",
                style = MaterialTheme.typography.bodySmall,
                color = kobaltColors.warning,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PaymentMethodType.entries.forEach { method ->
                    val icon = when (method) {
                        PaymentMethodType.CASH -> Icons.Default.Payments
                        PaymentMethodType.CARD -> Icons.Default.CreditCard
                        PaymentMethodType.MOBILE_PAY -> Icons.Default.PhoneAndroid
                        PaymentMethodType.MIXED -> Icons.Default.AccountBalanceWallet
                    }
                    FilterChip(
                        selected = selectedMethod == method,
                        onClick = { selectedMethod = method },
                        leadingIcon = { Icon(icon, null, modifier = Modifier.size(15.dp)) },
                        label = { Text(method.label, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                        ),
                    )
                }
            }

            if (selectedMethod == PaymentMethodType.MIXED) {
                MixedPaymentBuilder(
                    store = store,
                    targetTotalUsd = layaway.remainingBalanceUsd,
                    drafts = mixedDrafts,
                    isLayawayDeposit = true,
                    onDraftsChange = { mixedDrafts = it },
                )
            } else {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Monto del abono (${store.primaryCurrency})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "25%" to remainingInStoreCurrency * 0.25,
                        "50%" to remainingInStoreCurrency * 0.50,
                        "Liquidar 100%" to remainingInStoreCurrency,
                    ).forEach { (label, valAmt) ->
                        Surface(
                            onClick = { amountText = "%.2f".format(Locale.US, valAmt) },
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                if (selectedMethod != PaymentMethodType.CASH) {
                    OutlinedTextField(
                        value = referenceText,
                        onValueChange = { referenceText = it },
                        label = { Text("Referencia / últimos 4 dígitos (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                }
            }

            Button(
                onClick = {
                    onConfirmPayment(
                        selectedMethod,
                        singleAmount,
                        referenceText.trim().takeIf { it.isNotBlank() },
                        if (selectedMethod == PaymentMethodType.MIXED) resolvedSplits else emptyList(),
                    )
                },
                enabled = !isBusy && isValid,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("layaway_confirm_payment_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) {
                Text(if (isBusy) "Registrando…" else "Confirmar abono")
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
