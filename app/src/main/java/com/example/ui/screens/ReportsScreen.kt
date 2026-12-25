package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.MemberPermissions
import com.example.data.model.Sale
import com.example.data.model.Store
import com.example.ui.components.KobaltTopBar
import com.example.ui.components.formatMoney
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import com.example.util.MonthlyReportSummary
import java.util.Calendar
import java.util.Locale

@Composable
fun ReportsScreen(
    store: Store,
    permissions: MemberPermissions,
    isOwnerOrAdmin: Boolean = false,
    isBusy: Boolean,
    buildReport: (year: Int, monthZeroBased: Int) -> MonthlyReportSummary,
    onBack: () -> Unit,
    onExportMonthlyPdf: (year: Int, monthZeroBased: Int) -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    val now = remember { Calendar.getInstance() }
    var selectedYear by remember { mutableIntStateOf(now.get(Calendar.YEAR)) }
    var selectedMonth by remember { mutableIntStateOf(now.get(Calendar.MONTH)) }

    val summary = remember(selectedYear, selectedMonth, store) {
        buildReport(selectedYear, selectedMonth)
    }

    val dailyBuckets = remember(summary.salesList) {
        val buckets = DoubleArray(10) { 0.0 }
        val cal = Calendar.getInstance()
        summary.salesList.forEach { s: Sale ->
            val date = s.createdAt?.toDate() ?: return@forEach
            cal.time = date
            val day = cal.get(Calendar.DAY_OF_MONTH)
            val idx = ((day - 1) / 3).coerceIn(0, 9)
            buckets[idx] += s.totalAmount
        }
        buckets.toList()
    }
    val maxDayValue = remember(dailyBuckets) { (dailyBuckets.maxOrNull() ?: 0.0).coerceAtLeast(1.0) }

    val topProducts = remember(summary.salesList) {
        val qtyMap = mutableMapOf<String, Triple<String, String, Int>>()
        summary.salesList.forEach { sale ->
            sale.items.forEach { item ->
                val cur = qtyMap[item.sku]
                qtyMap[item.sku] = Triple(item.productName, item.sku, (cur?.third ?: 0) + item.quantity)
            }
        }
        qtyMap.values.sortedByDescending { it.third }.take(5)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        KobaltTopBar(
            storeName = store.name,
            unreadNotifications = 0,
            onNotificationsClick = {},
            titleOverride = "Reportes",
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
            // Month picker pill
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, kobaltColors.subtleBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = {
                            if (selectedMonth == 0) {
                                selectedMonth = 11
                                selectedYear -= 1
                            } else {
                                selectedMonth -= 1
                            }
                        },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Mes anterior")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CalendarMonth, null, tint = kobaltColors.cyanHighlight, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(summary.monthLabel, style = MaterialTheme.typography.titleMedium)
                    }
                    IconButton(
                        onClick = {
                            if (selectedMonth == 11) {
                                selectedMonth = 0
                                selectedYear += 1
                            } else {
                                selectedMonth += 1
                            }
                        },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Mes siguiente")
                    }
                }
            }

            // 2x2 KPI grid
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ReportKpiCard(
                    title = "Ventas",
                    value = formatMoney(summary.totalSales, store.primaryCurrency),
                    subtitle = "${summary.totalUnitsSold} prendas/gorras",
                    icon = { Icon(Icons.Default.Payments, null, tint = kobaltColors.cyanHighlight, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.weight(1f),
                )
                ReportKpiCard(
                    title = "Tickets",
                    value = summary.ticketCount.toString(),
                    subtitle = "Completados",
                    icon = { Icon(Icons.Default.Receipt, null, tint = kobaltColors.cyanHighlight, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ReportKpiCard(
                    title = "Promedio",
                    value = formatMoney(summary.averageTicket, store.primaryCurrency),
                    subtitle = "Por ticket",
                    icon = { Icon(Icons.Default.Assessment, null, tint = kobaltColors.cyanHighlight, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.weight(1f),
                )
                ReportKpiCard(
                    title = "IVA",
                    value = formatMoney(summary.totalTax, store.primaryCurrency),
                    subtitle = "${store.taxRatePercent.toInt()}% calculado",
                    icon = { Icon(Icons.Default.AccountBalance, null, tint = kobaltColors.cyanHighlight, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.weight(1f),
                )
            }

            if (isOwnerOrAdmin) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ReportKpiCard(
                        title = "Costo vendido",
                        value = formatMoney(summary.totalCost, store.primaryCurrency),
                        subtitle = "Costo registrado",
                        icon = { Icon(Icons.Default.Inventory2, null, tint = kobaltColors.warning, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.weight(1f),
                    )
                    ReportKpiCard(
                        title = "Utilidad bruta",
                        value = formatMoney(summary.grossProfit, store.primaryCurrency),
                        subtitle = "Margen prom: ${"%.1f".format(Locale.US, summary.averageMarginPercent)}%",
                        icon = { Icon(Icons.Default.TrendingUp, null, tint = kobaltColors.success, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Daily bar chart
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, kobaltColors.subtleBorder),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Ventas por período", style = MaterialTheme.typography.titleMedium.copy(fontFamily = ManropeFontFamily))
                            Text("${summary.monthLabel} (${store.primaryCurrency})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                        ) {
                            Text(
                                text = "Máx: ${formatMoney(dailyBuckets.maxOrNull() ?: 0.0, store.primaryCurrency)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = kobaltColors.cyanHighlight,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }

                    val peakIdx = dailyBuckets.indices.maxByOrNull { dailyBuckets[it] } ?: -1
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                    ) {
                        val barCount = dailyBuckets.size
                        val spacing = 10.dp.toPx()
                        val barWidth = (size.width - spacing * (barCount - 1)) / barCount
                        dailyBuckets.forEachIndexed { idx, value ->
                            val ratio = (value / maxDayValue).toFloat().coerceIn(0.08f, 1f)
                            val barHeight = size.height * ratio
                            val left = idx * (barWidth + spacing)
                            val top = size.height - barHeight
                            drawRoundRect(
                                color = CobaltPrimary,
                                topLeft = Offset(left, top),
                                size = Size(barWidth, barHeight),
                                cornerRadius = CornerRadius(10f, 10f),
                            )
                            if (idx == peakIdx && value > 0.0) {
                                drawRoundRect(
                                    color = CyanAccent,
                                    topLeft = Offset(left, top),
                                    size = Size(barWidth, barHeight),
                                    cornerRadius = CornerRadius(10f, 10f),
                                    style = Stroke(width = 3f),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        listOf("01", "04", "07", "10", "13", "16", "19", "22", "25", "28").forEach { day ->
                            Text(day, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // Top 5 products
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, kobaltColors.subtleBorder),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Top 5 productos", style = MaterialTheme.typography.titleMedium.copy(fontFamily = ManropeFontFamily))
                        Text("Unidades", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (topProducts.isEmpty()) {
                        Text(
                            text = "No hay ventas completadas en ${summary.monthLabel}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        topProducts.forEach { (prodName, sku, qty) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    modifier = Modifier.size(36.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Inventory2, null, tint = kobaltColors.cyanHighlight, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(prodName, style = MaterialTheme.typography.titleSmall)
                                    Text("SKU: $sku", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    text = "$qty uds",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = ManropeFontFamily),
                                    color = kobaltColors.cyanHighlight,
                                )
                            }
                        }
                    }
                }
            }

            if (permissions.canExportPdf) {
                Button(
                    onClick = { onExportMonthlyPdf(selectedYear, selectedMonth) },
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("reports_export_pdf_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.PictureAsPdf, null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isBusy) "Generando PDF…" else "Exportar PDF mensual")
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun ReportKpiCard(
    title: String,
    value: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, LocalKobaltColors.current.subtleBorder),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                icon()
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = ManropeFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
            )
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = LocalKobaltColors.current.cyanHighlight)
        }
    }
}
