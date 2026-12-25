package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class HistoryRange(val label: String) {
    TODAY("Hoy"),
    WEEK("Semana"),
    MONTH("Mes"),
}

@Composable
fun SalesHistoryScreen(
    store: Store,
    sales: List<Sale>,
    isOwnerOrAdmin: Boolean = false,
    openLayawaysCount: Int = 0,
    onOpenLayaways: () -> Unit = {},
    onBack: () -> Unit,
    onSelectSale: (Sale) -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    var search by remember { mutableStateOf("") }
    var range by remember { mutableStateOf(HistoryRange.MONTH) }
    val dateFormat = remember { SimpleDateFormat("dd MMM • HH:mm", Locale("es", "ES")) }

    val cutoffMillis = remember(range) {
        val cal = Calendar.getInstance()
        when (range) {
            HistoryRange.TODAY -> {
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
            }
            HistoryRange.WEEK -> cal.add(Calendar.DAY_OF_YEAR, -7)
            HistoryRange.MONTH -> cal.add(Calendar.DAY_OF_YEAR, -31)
        }
        cal.timeInMillis
    }

    val filtered = remember(sales, search, cutoffMillis) {
        sales.filter { s ->
            val ts = s.createdAt?.toDate()?.time ?: System.currentTimeMillis()
            val matchesTime = ts >= cutoffMillis
            val matchesSearch = search.isBlank() ||
                s.folioNumber.contains(search, ignoreCase = true) ||
                s.customerName.contains(search, ignoreCase = true) ||
                s.paymentMethod.contains(search, ignoreCase = true)
            matchesTime && matchesSearch
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        KobaltTopBar(
            storeName = store.name,
            unreadNotifications = 0,
            onNotificationsClick = {},
            titleOverride = "Historial de ventas",
            onBackClick = onBack,
            trailingAction = {
                if (isOwnerOrAdmin) {
                    OutlinedButton(
                        onClick = onOpenLayaways,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("sales_history_layaways_button"),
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
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Buscar por #ticket, cliente o método…") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("sales_history_search_input"),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HistoryRange.entries.forEach { option ->
                FilterChip(
                    selected = range == option,
                    onClick = { range = option },
                    label = { Text(option.label) },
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = { Icon(Icons.Default.ReceiptLong, null, tint = MaterialTheme.colorScheme.primary) },
                        title = "No hay tickets en este rango",
                        subtitle = "Las ventas realizadas en caja aparecerán aquí sincronizadas en tiempo real.",
                    )
                }
            } else {
                items(filtered, key = { it.id }) { sale ->
                    val isVoided = sale.status == SaleStatusType.VOIDED.name
                    val methodLabel = PaymentMethodType.entries.firstOrNull { it.name == sale.paymentMethod }?.label ?: sale.paymentMethod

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
                                                "Anulada",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(sale.customerName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "$methodLabel • ${sale.items.sumOf { it.quantity }} uds",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
}
