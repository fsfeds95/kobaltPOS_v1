package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import com.example.data.model.DashboardWidgetType
import com.example.data.model.MemberPermissions
import com.example.data.model.Product
import com.example.data.model.Sale
import com.example.data.model.SaleStatusType
import com.example.data.model.Store
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KobaltBrandFooter
import com.example.ui.components.KobaltTopBar
import com.example.ui.components.SyncVisualState
import com.example.ui.components.formatDualMoney
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    store: Store,
    permissions: MemberPermissions,
    isOwnerOrAdmin: Boolean = false,
    products: List<Product>,
    sales: List<Sale>,
    openLayawaysCount: Int = 0,
    unreadNotifications: Int,
    syncState: SyncVisualState,
    enabledWidgetIds: List<String>,
    onUpdateWidgets: (List<String>) -> Unit,
    onNavigateQuickSale: () -> Unit,
    onNavigateScanner: () -> Unit,
    onNavigateNewProduct: () -> Unit,
    onNavigateReports: () -> Unit,
    onNavigateLayaways: () -> Unit = {},
    onNavigateNotifications: () -> Unit,
    onNavigateInventory: () -> Unit,
    onNavigateSaleDetail: (String) -> Unit,
    onNavigateProductDetail: (String) -> Unit,
    onNavigateAbout: () -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    var showCustomizeWidgets by remember { mutableStateOf(false) }

    val todayStart = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val todayCompletedSales = remember(sales) {
        sales.filter {
            it.status == SaleStatusType.COMPLETED.name &&
                (it.createdAt?.toDate()?.time ?: System.currentTimeMillis()) >= todayStart
        }
    }
    val todayTotalUsd = remember(todayCompletedSales) { todayCompletedSales.sumOf { it.totalAmount } }
    val lowStockProducts = remember(products) {
        products.filter { it.computedTotalStock <= it.lowStockThreshold }
    }
    val totalUnits = remember(products) { products.sumOf { it.computedTotalStock } }

    Column(modifier = Modifier.fillMaxSize()) {
        KobaltTopBar(
            storeName = store.name,
            unreadNotifications = unreadNotifications,
            onNotificationsClick = onNavigateNotifications,
            trailingAction = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showCustomizeWidgets = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_customize_widgets_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Personalizar widgets",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(
                        onClick = onNotificationsClickBridge(onNavigateNotifications),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_notifications_button"),
                    ) {
                        androidx.compose.material3.BadgedBox(
                            badge = {
                                if (unreadNotifications > 0) {
                                    androidx.compose.material3.Badge(
                                        containerColor = kobaltColors.cyanHighlight,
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
                            )
                        }
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            enabledWidgetIds.forEach { widgetId ->
                when (widgetId) {
                    DashboardWidgetType.SALES_KPI.id -> item(key = widgetId) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Ventas de hoy",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White.copy(alpha = 0.85f),
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.White.copy(alpha = 0.14f),
                                    ) {
                                        Text(
                                            text = "ID: ${store.joinCode}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = kobaltColors.cyanHighlight,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = formatDualMoney(todayTotalUsd, store),
                                    style = MaterialTheme.typography.displayMedium.copy(
                                        fontFamily = ManropeFontFamily,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = Color.White,
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                    Text(
                                        text = "${todayCompletedSales.size} tickets hoy",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.85f),
                                    )
                                    Text(
                                        text = "${lowStockProducts.size} alertas stock",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (lowStockProducts.isNotEmpty()) kobaltColors.warning else kobaltColors.cyanHighlight,
                                    )
                                }
                            }
                        }
                    }

                    DashboardWidgetType.QUICK_ACTIONS.id -> item(key = widgetId) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Accesos rápidos",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = ManropeFontFamily),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                QuickActionTile(
                                    label = "Venta rápida",
                                    icon = { Icon(Icons.Default.PointOfSale, null, tint = Color.White) },
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    onClick = onNavigateQuickSale,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_action_quick_sale"),
                                )
                                QuickActionTile(
                                    label = "Escanear",
                                    icon = { Icon(Icons.Default.QrCodeScanner, null, tint = kobaltColors.cyanHighlight) },
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    onClick = onNavigateScanner,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_action_scan"),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (permissions.canCreateProducts) {
                                    QuickActionTile(
                                        label = "Nuevo SKU",
                                        icon = { Icon(Icons.Default.AddBox, null, tint = kobaltColors.success) },
                                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        onClick = onNavigateNewProduct,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("home_action_new_product"),
                                    )
                                }
                                if (permissions.canViewReports) {
                                    QuickActionTile(
                                        label = "Reportes PDF",
                                        icon = { Icon(Icons.Default.Assessment, null, tint = kobaltColors.warning) },
                                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        onClick = onNavigateReports,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("home_action_reports"),
                                    )
                                }
                            }
                            if (isOwnerOrAdmin) {
                                QuickActionTile(
                                    label = "Apartados ($openLayawaysCount activos)",
                                    icon = { Icon(Icons.Default.BookmarkAdded, null, tint = kobaltColors.cyanHighlight) },
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    onClick = onNavigateLayaways,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("home_action_layaways"),
                                )
                            }
                        }
                    }

                    DashboardWidgetType.LOW_STOCK_ALERTS.id -> item(key = widgetId) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Alertas de stock bajo",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = ManropeFontFamily),
                                )
                                TextButton(onClick = onNavigateInventory) {
                                    Text("Ver catálogo")
                                }
                            }
                            if (lowStockProducts.isEmpty()) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                                ) {
                                    Text(
                                        text = "Todo tu inventario está por encima del nivel mínimo.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(16.dp),
                                    )
                                }
                            } else {
                                lowStockProducts.take(3).forEach { prod ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onNavigateProductDetail(prod.id) },
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                        border = BorderStroke(1.dp, kobaltColors.warning.copy(alpha = 0.4f)),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Warning,
                                                contentDescription = null,
                                                tint = kobaltColors.warning,
                                                modifier = Modifier.size(22.dp),
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = prod.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "SKU: ${prod.sku} • Quedan ${prod.computedTotalStock} (mín ${prod.lowStockThreshold})",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = kobaltColors.warning,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    DashboardWidgetType.RECENT_SALES.id -> item(key = widgetId) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Últimas ventas",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = ManropeFontFamily),
                            )
                            if (sales.isEmpty()) {
                                EmptyStateCard(
                                    icon = { Icon(Icons.Default.PointOfSale, null, tint = MaterialTheme.colorScheme.primary) },
                                    title = "Sin ventas registradas",
                                    subtitle = "Realiza tu primer cobro desde Venta rápida o el Escáner.",
                                    actionLabel = "Abrir caja",
                                    onAction = onNavigateQuickSale,
                                )
                            } else {
                                val timeFmt = remember { SimpleDateFormat("dd MMM • HH:mm", Locale("es", "ES")) }
                                sales.take(4).forEach { sale ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onNavigateSaleDetail(sale.id) },
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                        border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "#${sale.folioNumber} • ${sale.customerName}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = timeFmt.format(sale.createdAt?.toDate() ?: Date()),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Text(
                                                text = formatDualMoney(sale.totalAmount, store),
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontFamily = ManropeFontFamily,
                                                    fontFeatureSettings = "tnum",
                                                ),
                                                color = if (sale.status == SaleStatusType.VOIDED.name) MaterialTheme.colorScheme.error
                                                else kobaltColors.cyanHighlight,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    DashboardWidgetType.INVENTORY_SNAPSHOT.id -> item(key = widgetId) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onNavigateInventory),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    modifier = Modifier.size(44.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Inventory2, null, tint = kobaltColors.cyanHighlight)
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Estado del inventario", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${products.size} productos • $totalUnits unidades en piso",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "home_footer") {
                KobaltBrandFooter(
                    syncState = syncState,
                    onAboutClick = onNavigateAbout,
                )
            }
        }
    }

    if (showCustomizeWidgets) {
        ModalBottomSheet(
            onDismissRequest = { showCustomizeWidgets = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Personalizar widgets de Inicio",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = ManropeFontFamily),
                )
                Text(
                    text = "Activa, oculta o reordena tus bloques principales.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                val allOrdered = remember(enabledWidgetIds) {
                    val missing = DashboardWidgetType.entries.map { it.id }.filterNot { it in enabledWidgetIds }
                    enabledWidgetIds + missing
                }

                allOrdered.forEachIndexed { index, id ->
                    val widget = DashboardWidgetType.entries.firstOrNull { it.id == id } ?: return@forEachIndexed
                    val enabled = id in enabledWidgetIds
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(widget.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    widget.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (enabled && enabledWidgetIds.size > 1) {
                                val enabledIdx = enabledWidgetIds.indexOf(id)
                                IconButton(
                                    onClick = {
                                        if (enabledIdx > 0) {
                                            val mutable = enabledWidgetIds.toMutableList()
                                            val tmp = mutable[enabledIdx - 1]
                                            mutable[enabledIdx - 1] = mutable[enabledIdx]
                                            mutable[enabledIdx] = tmp
                                            onUpdateWidgets(mutable)
                                        }
                                    },
                                    enabled = enabledIdx > 0,
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Subir")
                                }
                                IconButton(
                                    onClick = {
                                        if (enabledIdx < enabledWidgetIds.lastIndex) {
                                            val mutable = enabledWidgetIds.toMutableList()
                                            val tmp = mutable[enabledIdx + 1]
                                            mutable[enabledIdx + 1] = mutable[enabledIdx]
                                            mutable[enabledIdx] = tmp
                                            onUpdateWidgets(mutable)
                                        }
                                    },
                                    enabled = enabledIdx < enabledWidgetIds.lastIndex,
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Bajar")
                                }
                            }
                            Switch(
                                checked = enabled,
                                onCheckedChange = { checked ->
                                    val updated = if (checked) {
                                        (enabledWidgetIds + id).distinct()
                                    } else {
                                        enabledWidgetIds.filterNot { it == id }.ifEmpty { listOf(id) }
                                    }
                                    onUpdateWidgets(updated)
                                },
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

private fun onNotificationsClickBridge(action: () -> Unit): () -> Unit = action

@Composable
private fun QuickActionTile(
    label: String,
    icon: @Composable () -> Unit,
    containerColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .height(64.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, LocalKobaltColors.current.subtleBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon()
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (containerColor == MaterialTheme.colorScheme.primary) Color.White else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
