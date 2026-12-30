package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PaymentMethodType
import com.example.data.model.Sale
import com.example.data.model.SaleStatusType
import com.example.data.model.Store
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KobaltTopBar
import com.example.ui.components.formatDualMoney
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import com.example.util.CashierOption
import com.example.util.SaleStatusFilter
import com.example.util.SalesHistoryFilterLogic
import com.example.util.SalesHistoryFilterState
import com.example.util.SalesHistoryRange
import com.example.util.SalesHistorySummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SalesHistoryScreen(
    store: Store,
    sales: List<Sale>,
    isOwnerOrAdmin: Boolean = false,
    currentUserUid: String = "",
    isBusy: Boolean = false,
    openLayawaysCount: Int = 0,
    onOpenLayaways: () -> Unit = {},
    onExportSummaryPdf: (title: String, filterSummary: String, summary: SalesHistorySummary, filteredSales: List<Sale>) -> Unit = { _, _, _, _ -> },
    onShareSummaryWhatsApp: (title: String, filterSummary: String, summary: SalesHistorySummary, filteredSales: List<Sale>) -> Unit = { _, _, _, _ -> },
    onBack: () -> Unit,
    onSelectSale: (Sale) -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    var filterState by remember { mutableStateOf(SalesHistoryFilterState()) }
    var showFilterSheet by remember { mutableStateOf(false) }
    val dateFormat = remember { SimpleDateFormat("dd MMM • HH:mm", Locale.forLanguageTag("es-ES")) }

    val cashiers = remember(sales) { SalesHistoryFilterLogic.availableCashiers(sales) }
    val filtered = remember(sales, filterState, currentUserUid, isOwnerOrAdmin) {
        SalesHistoryFilterLogic.filterSales(
            sales = sales,
            state = filterState,
            currentUserUid = currentUserUid,
            isOwnerOrAdmin = isOwnerOrAdmin,
        )
    }
    val summary = remember(filtered) { SalesHistoryFilterLogic.computeSummary(filtered) }
    val filterDescription = remember(filterState, cashiers, isOwnerOrAdmin) {
        SalesHistoryFilterLogic.buildFilterDescription(filterState, cashiers, isOwnerOrAdmin)
    }
    val reportTitle = if (isOwnerOrAdmin) "Historial de ventas" else "Resumen del día"

    Column(modifier = Modifier.fillMaxSize()) {
        KobaltTopBar(
            storeName = store.name,
            unreadNotifications = 0,
            onNotificationsClick = {},
            titleOverride = if (isOwnerOrAdmin) "Historial de ventas" else "Mi resumen de hoy",
            onBackClick = onBack,
            trailingAction = {
                if (isOwnerOrAdmin) {
                    OutlinedButton(
                        onClick = onOpenLayaways,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sales_history_layaways_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.BookmarkAdded,
                            contentDescription = "Apartados",
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Apartados ($openLayawaysCount)")
                    }
                }
            },
        )

        OutlinedTextField(
            value = filterState.search,
            onValueChange = { filterState = filterState.copy(search = it) },
            placeholder = {
                Text(
                    if (isOwnerOrAdmin) "Buscar por #ticket, cliente, cajero o método…"
                    else "Buscar en mis ventas de hoy…",
                )
            },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("sales_history_search_input"),
        )

        if (isOwnerOrAdmin) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(SalesHistoryRange.entries, key = { it.name }) { option ->
                    FilterChip(
                        selected = filterState.range == option,
                        onClick = { filterState = filterState.copy(range = option) },
                        label = { Text(option.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sales_history_range_${option.name.lowercase()}"),
                    )
                }
                item(key = "filter_button") {
                    FilterChip(
                        selected = filterState.hasExtraFilters(),
                        onClick = { showFilterSheet = true },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.FilterList,
                                contentDescription = "Filtros avanzados",
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        label = {
                            val count = filterState.activeFilterCount
                            Text(if (count > 0) "Filtros ($count)" else "Filtros")
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = kobaltColors.cyanHighlight.copy(alpha = 0.2f),
                            selectedLabelColor = kobaltColors.cyanHighlight,
                            selectedLeadingIconColor = kobaltColors.cyanHighlight,
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sales_history_filters_button"),
                    )
                }
            }

            if (filterState.hasExtraFilters()) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    filterState.paymentMethod?.let { method ->
                        InputChip(
                            selected = true,
                            onClick = { filterState = filterState.copy(paymentMethod = null) },
                            label = { Text(method.label) },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Quitar filtro método", modifier = Modifier.size(14.dp)) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        )
                    }
                    filterState.cashierUid?.let { uid ->
                        val name = cashiers.firstOrNull { it.uid == uid }?.name ?: uid
                        InputChip(
                            selected = true,
                            onClick = { filterState = filterState.copy(cashierUid = null) },
                            label = { Text("Cajero: $name") },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Quitar filtro cajero", modifier = Modifier.size(14.dp)) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        )
                    }
                    if (filterState.statusFilter != SaleStatusFilter.ALL) {
                        InputChip(
                            selected = true,
                            onClick = { filterState = filterState.copy(statusFilter = SaleStatusFilter.ALL) },
                            label = { Text(filterState.statusFilter.label) },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Quitar filtro estado", modifier = Modifier.size(14.dp)) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        )
                    }
                    TextButton(
                        onClick = { filterState = filterState.clearExtraFilters() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sales_history_clear_filters_button"),
                    ) {
                        Text("Limpiar")
                    }
                }
            }
        } else {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                shape = RoundedCornerShape(12.dp),
                color = kobaltColors.cyanHighlight.copy(alpha = 0.12f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.Today, contentDescription = null, tint = kobaltColors.cyanHighlight, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Mostrando únicamente tus ventas de hoy.",
                        style = MaterialTheme.typography.bodySmall,
                        color = kobaltColors.cyanHighlight,
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "summary_card") {
                SalesHistorySummaryCard(
                    store = store,
                    summary = summary,
                    isBusy = isBusy,
                    hasSales = filtered.isNotEmpty(),
                    onExportPdf = { onExportSummaryPdf(reportTitle, filterDescription, summary, filtered) },
                    onShareWhatsApp = { onShareSummaryWhatsApp(reportTitle, filterDescription, summary, filtered) },
                )
            }

            if (filtered.isEmpty()) {
                item(key = "empty_state") {
                    EmptyStateCard(
                        icon = { Icon(Icons.Default.ReceiptLong, null, tint = MaterialTheme.colorScheme.primary) },
                        title = if (isOwnerOrAdmin && filterState.hasExtraFilters()) {
                            "Ningún ticket coincide con los filtros"
                        } else {
                            "No hay tickets en este rango"
                        },
                        subtitle = if (isOwnerOrAdmin && filterState.hasExtraFilters()) {
                            "Prueba cambiando el método de pago, cajero, estado o rango de fechas."
                        } else {
                            "Las ventas realizadas en caja aparecerán aquí sincronizadas en tiempo real."
                        },
                        actionLabel = if (isOwnerOrAdmin && filterState.hasExtraFilters()) "Limpiar filtros" else null,
                        onAction = if (isOwnerOrAdmin && filterState.hasExtraFilters()) {
                            { filterState = filterState.clearExtraFilters() }
                        } else {
                            null
                        },
                    )
                }
            } else {
                items(filtered, key = { it.id }) { sale ->
                    val isVoided = sale.status == SaleStatusType.VOIDED.name
                    val methodLabel = PaymentMethodType.entries.firstOrNull { it.name == sale.paymentMethod }?.label ?: sale.paymentMethod
                    val cashierSuffix = if (isOwnerOrAdmin && sale.cashierName.isNotBlank()) " • ${sale.cashierName}" else ""

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectSale(sale) }
                            .testTag("sales_history_item_${sale.id}"),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "#${sale.folioNumber}",
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = ManropeFontFamily, fontWeight = FontWeight.Bold),
                                        color = kobaltColors.cyanHighlight,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = dateFormat.format(sale.createdAt?.toDate() ?: Date()),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (isVoided) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.errorContainer,
                                        ) {
                                            Text(
                                                text = "Anulada",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(sale.customerName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "$methodLabel$cashierSuffix • ${sale.items.sumOf { it.quantity }} uds",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = kobaltColors.success.copy(alpha = 0.16f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CloudDone,
                                        contentDescription = "Sincronizado",
                                        tint = kobaltColors.success,
                                        modifier = Modifier
                                            .padding(4.dp)
                                            .size(16.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = formatDualMoney(sale.totalAmount, store),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = ManropeFontFamily,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = if (isVoided) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet && isOwnerOrAdmin) {
        SalesHistoryFilterSheet(
            currentState = filterState,
            cashiers = cashiers,
            onDismiss = { showFilterSheet = false },
            onApply = { next ->
                filterState = next
                showFilterSheet = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SalesHistorySummaryCard(
    store: Store,
    summary: SalesHistorySummary,
    isBusy: Boolean,
    hasSales: Boolean,
    onExportPdf: () -> Unit,
    onShareWhatsApp: () -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sales_history_summary_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, kobaltColors.subtleBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Total neto cobrado",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = formatDualMoney(summary.netTotalUsd, store),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = ManropeFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = kobaltColors.cyanHighlight,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${summary.completedCount} comp. • ${summary.voidedCount} anul.",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${summary.unitsSold} uds • Prom ${formatDualMoney(summary.averageTicketUsd, store)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (summary.byPaymentMethodUsd.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    summary.byPaymentMethodUsd.forEach { (key, amountUsd) ->
                        val label = PaymentMethodType.entries.firstOrNull { it.name == key }?.label ?: key
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                text = "$label: ${formatDualMoney(amountUsd, store)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = kobaltColors.subtleBorder.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onExportPdf,
                    enabled = hasSales && !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sales_history_export_pdf_button"),
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ver PDF")
                }
                Button(
                    onClick = onShareWhatsApp,
                    enabled = hasSales && !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = kobaltColors.success,
                        contentColor = Color(0xFF002410),
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sales_history_whatsapp_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("WhatsApp", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SalesHistoryFilterSheet(
    currentState: SalesHistoryFilterState,
    cashiers: List<CashierOption>,
    onDismiss: () -> Unit,
    onApply: (SalesHistoryFilterState) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(currentState) { mutableStateOf(currentState) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.testTag("sales_history_filter_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Filtros avanzados",
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = ManropeFontFamily),
            )

            // Payment method
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Método de pago", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = draft.paymentMethod == null,
                        onClick = { draft = draft.copy(paymentMethod = null) },
                        label = { Text("Todos") },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    )
                    PaymentMethodType.entries.forEach { method ->
                        FilterChip(
                            selected = draft.paymentMethod == method,
                            onClick = { draft = draft.copy(paymentMethod = method) },
                            label = { Text(method.label) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("filter_method_${method.name.lowercase()}"),
                        )
                    }
                }
            }

            // Status
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Estado del ticket", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SaleStatusFilter.entries.forEach { st ->
                        FilterChip(
                            selected = draft.statusFilter == st,
                            onClick = { draft = draft.copy(statusFilter = st) },
                            label = { Text(st.label) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("filter_status_${st.name.lowercase()}"),
                        )
                    }
                }
            }

            // Cashier
            if (cashiers.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Cajero", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = draft.cashierUid == null,
                            onClick = { draft = draft.copy(cashierUid = null) },
                            label = { Text("Todos") },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        )
                        cashiers.forEach { cashier ->
                            FilterChip(
                                selected = draft.cashierUid == cashier.uid,
                                onClick = { draft = draft.copy(cashierUid = cashier.uid) },
                                label = { Text(cashier.name) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("filter_cashier_${cashier.uid}"),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { draft = draft.clearExtraFilters() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("filter_sheet_reset_button"),
                ) {
                    Text("Limpiar")
                }
                Button(
                    onClick = { onApply(draft) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("filter_sheet_apply_button"),
                ) {
                    Text("Aplicar", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
