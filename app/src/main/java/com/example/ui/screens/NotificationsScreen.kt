package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.ShoppingCartCheckout
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.AppNotification
import com.example.data.model.NotificationCategory
import com.example.data.model.Product
import com.example.data.model.Store
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KobaltBrandFooter
import com.example.ui.components.KobaltTopBar
import com.example.ui.components.SyncVisualState
import com.example.ui.theme.LocalKobaltColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotificationsScreen(
    store: Store,
    notifications: List<AppNotification>,
    products: List<Product>,
    syncState: SyncVisualState,
    onBack: () -> Unit,
    onMarkAllRead: () -> Unit,
    onMarkOneRead: (String) -> Unit,
    onRestockProduct: (Product, String?) -> Unit,
    onOpenProductDetail: (String) -> Unit,
) {
    val context = LocalContext.current
    val kobaltColors = LocalKobaltColors.current
    var selectedTab by remember { mutableStateOf(NotificationCategory.LOW_STOCK) }

    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else true
        )
    }
    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasNotifPermission = granted }

    val filtered = remember(notifications, selectedTab) {
        notifications.filter { it.type == selectedTab.name }
    }
    val timeFmt = remember { SimpleDateFormat("dd MMM • HH:mm", Locale("es", "ES")) }

    Column(modifier = Modifier.fillMaxSize()) {
        KobaltTopBar(
            storeName = store.name,
            unreadNotifications = 0,
            onNotificationsClick = {},
            titleOverride = "Notificaciones",
            onBackClick = onBack,
            trailingAction = {
                TextButton(
                    onClick = onMarkAllRead,
                    modifier = Modifier.testTag("notifications_mark_all_read"),
                ) {
                    Icon(Icons.Default.DoneAll, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Marcar leído")
                }
            },
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NotificationCategory.entries.forEach { cat ->
                val count = notifications.count { it.type == cat.name && !it.read }
                FilterChip(
                    selected = selectedTab == cat,
                    onClick = { selectedTab = cat },
                    label = {
                        Text(if (count > 0) "${cat.label} ($count)" else cat.label)
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.White,
                    ),
                )
            }
        }

        if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.NotificationsActive, null)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Activa notificaciones push", style = MaterialTheme.typography.titleSmall)
                        Text("Recibe alertas del sistema en tu teléfono ante stock bajo.", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                        Text("Permitir")
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (selectedTab == NotificationCategory.LOW_STOCK && filtered.isNotEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, kobaltColors.warning.copy(alpha = 0.4f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                modifier = Modifier.size(40.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = kobaltColors.warning.copy(alpha = 0.16f),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Inventory, null, tint = kobaltColors.warning)
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("Stock bajo detectado", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${filtered.size} alertas registradas en piso de venta",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = { Icon(Icons.Default.NotificationsNone, null, tint = MaterialTheme.colorScheme.primary) },
                        title = "Sin notificaciones en ${selectedTab.label}",
                        subtitle = "Aquí verás avisos automáticos de inventario, cobros y sincronización.",
                    )
                }
            } else {
                items(filtered, key = { it.id }) { notif ->
                    val linkedProduct = notif.productId?.let { pid -> products.firstOrNull { it.id == pid } }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (!notif.read) onMarkOneRead(notif.id)
                                if (linkedProduct != null) onOpenProductDetail(linkedProduct.id)
                            },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(
                            1.dp,
                            if (!notif.read) kobaltColors.cyanHighlight.copy(alpha = 0.45f) else kobaltColors.subtleBorder
                        ),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!notif.read) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .padding(end = 2.dp),
                                    ) {
                                        Surface(modifier = Modifier.fillMaxSize(), shape = CircleShape, color = kobaltColors.cyanHighlight) {}
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(
                                    text = listOfNotNull(
                                        notif.sku?.let { "SKU: $it" },
                                        timeFmt.format(notif.createdAt?.toDate() ?: Date())
                                    ).joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            Text(notif.title, style = MaterialTheme.typography.titleMedium)

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (notif.type == NotificationCategory.LOW_STOCK.name) {
                                    Icon(Icons.Default.Warning, null, tint = kobaltColors.warning, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text(
                                    text = notif.message,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = if (notif.type == NotificationCategory.LOW_STOCK.name) kobaltColors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            if (notif.type == NotificationCategory.LOW_STOCK.name && linkedProduct != null) {
                                Button(
                                    onClick = {
                                        onRestockProduct(linkedProduct, notif.variantId)
                                        onMarkOneRead(notif.id)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .testTag("notification_restock_${notif.id}"),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Icon(Icons.Default.ShoppingCartCheckout, null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Reabastecer (+5 uds)")
                                }
                            }
                        }
                    }
                }
            }

            item {
                KobaltBrandFooter(syncState = syncState)
            }
        }
    }
}
