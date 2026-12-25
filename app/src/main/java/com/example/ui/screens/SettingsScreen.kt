package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CurrencyType
import com.example.data.model.MemberPermissions
import com.example.data.model.MemberRole
import com.example.data.model.Store
import com.example.data.model.StoreMember
import com.example.data.model.ThemePreference
import com.example.ui.components.KobaltBrandFooter
import com.example.ui.components.KobaltTopBar
import com.example.ui.components.QrCodeCard
import com.example.ui.components.StoreResetEntryCard
import com.example.ui.components.StoreResetSheet
import com.example.ui.components.SyncVisualState
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import com.example.util.StoreResetCategory
import com.example.util.VersionUtils
import com.google.firebase.auth.FirebaseUser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    user: FirebaseUser?,
    store: Store,
    stores: List<Store>,
    members: List<StoreMember>,
    currentRole: MemberRole,
    permissions: MemberPermissions,
    themePreference: ThemePreference,
    lowStockAlertsEnabled: Boolean,
    lastSyncAtMillis: Long,
    lastBackupAtMillis: Long,
    syncState: SyncVisualState,
    unreadNotifications: Int,
    isBusy: Boolean,
    onNavigateNotifications: () -> Unit,
    onOpenAdminConsole: () -> Unit,
    onOpenAbout: () -> Unit,
    customersCount: Int = 0,
    onOpenCustomers: () -> Unit = {},
    telegramPendingCount: Int = 0,
    telegramEnabled: Boolean = false,
    onOpenTelegramBot: () -> Unit = {},
    onThemeChange: (ThemePreference) -> Unit,
    onLowStockAlertsChange: (Boolean) -> Unit,
    onUpdateStoreConfig: (
        name: String,
        currency: CurrencyType,
        exchangeRate: Double,
        taxRate: Double,
        lowStockDefault: Int,
        autoBackup: Boolean,
    ) -> Unit,
    onJoinStoreByCode: (String) -> Unit,
    onCreateStore: (
        name: String,
        currency: CurrencyType,
        exchangeRate: Double,
        taxRate: Double,
    ) -> Unit,
    onDeleteStore: (Store) -> Unit,
    onLeaveStore: (Store) -> Unit,
    onOpenScannerForJoin: () -> Unit,
    onSwitchStore: (String) -> Unit,
    onForceSync: () -> Unit,
    onExportEncryptedBackup: () -> Unit,
    resetCounts: Map<StoreResetCategory, Int> = emptyMap(),
    onResetStoreData: (
        categories: Set<StoreResetCategory>,
        onProgress: (completed: Int, total: Int, label: String) -> Unit,
        onError: (String) -> Unit,
        onSuccess: () -> Unit,
    ) -> Unit = { _, _, _, _ -> },
    onFeedback: (String) -> Unit,
) {
    val context = LocalContext.current
    val versionInfo = remember(context) { VersionUtils.getAppVersionInfo(context) }
    val kobaltColors = LocalKobaltColors.current

    var showQrModal by remember { mutableStateOf(false) }
    var showJoinModal by remember { mutableStateOf(false) }
    var showCreateStoreModal by remember { mutableStateOf(false) }
    var showFinanceSheet by remember { mutableStateOf(false) }
    var storePendingDelete by remember { mutableStateOf<Store?>(null) }
    var storePendingLeave by remember { mutableStateOf<Store?>(null) }
    var showStoreResetSheet by remember { mutableStateOf(false) }
    var joinCodeInput by remember { mutableStateOf("") }
    val isActiveStoreOwner = store.ownerUid == user?.uid

    val timeFmt = remember { SimpleDateFormat("dd MMM • HH:mm", Locale("es", "ES")) }
    val userName = user?.displayName ?: user?.email?.substringBefore("@") ?: "Usuario"
    val initials = userName.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "KP" }

    Column(modifier = Modifier.fillMaxSize()) {
        KobaltTopBar(
            storeName = store.name,
            unreadNotifications = unreadNotifications,
            onNotificationsClick = onNavigateNotifications,
            titleOverride = "Ajustes",
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Profile card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            modifier = Modifier.size(50.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(initials, style = MaterialTheme.typography.titleMedium, color = Color.White)
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(userName, style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                ) {
                                    Text(
                                        text = currentRole.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = kobaltColors.cyanHighlight,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            if (!user?.email.isNullOrBlank()) {
                                Text(
                                    text = user!!.email!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Active store sharing & multi-store switch
            item {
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text("SUCURSAL ACTIVA", style = MaterialTheme.typography.labelSmall, color = kobaltColors.cyanHighlight)
                                Text(store.name, style = MaterialTheme.typography.titleLarge.copy(fontFamily = ManropeFontFamily))
                                Text(
                                    text = "ID: ${store.joinCode}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Surface(
                                onClick = { showQrModal = true },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.testTag("settings_show_qr_button"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Icon(Icons.Default.QrCode2, contentDescription = "Ver QR", tint = kobaltColors.cyanHighlight)
                                    Text("QR", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("ID Tienda", store.joinCode))
                                    onFeedback("ID ${store.joinCode} copiado al portapapeles")
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .testTag("settings_copy_store_id"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copiar ID")
                            }
                            Button(
                                onClick = {
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Conéctate a ${store.name} en kobaltPOS con el ID: ${store.joinCode}"
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Compartir tienda"))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .testTag("settings_share_store_id"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Default.Share, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Compartir")
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { showJoinModal = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_join_another_store"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Default.GroupAdd, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Unirme")
                            }
                            OutlinedButton(
                                onClick = { showCreateStoreModal = true },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_create_store_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Default.AddBusiness, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Crear tienda")
                            }
                        }

                        if (isActiveStoreOwner) {
                            OutlinedButton(
                                onClick = { storePendingDelete = store },
                                enabled = !isBusy,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_delete_active_store_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Default.DeleteForever, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Eliminar esta tienda")
                            }
                        } else {
                            OutlinedButton(
                                onClick = { storePendingLeave = store },
                                enabled = !isBusy,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_leave_active_store_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ExitToApp, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Salir de esta tienda")
                            }
                        }

                        if (stores.size > 1) {
                            Text("Cambiar entre tus tiendas", style = MaterialTheme.typography.labelMedium)
                            stores.forEach { st ->
                                val ownsSt = st.ownerUid == user?.uid
                                Surface(
                                    onClick = { onSwitchStore(st.id) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (st.id == store.id) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${st.name} (${st.joinCode})", style = MaterialTheme.typography.bodyMedium)
                                            Text(
                                                text = if (ownsSt) "Dueño" else "Miembro",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (ownsSt) kobaltColors.cyanHighlight else MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.SwapHoriz, null, tint = kobaltColors.cyanHighlight)
                                            IconButton(
                                                onClick = {
                                                    if (ownsSt) storePendingDelete = st else storePendingLeave = st
                                                },
                                                modifier = Modifier.testTag(
                                                    if (ownsSt) "settings_delete_store_${st.id}" else "settings_leave_store_${st.id}"
                                                ),
                                            ) {
                                                Icon(
                                                    imageVector = if (ownsSt) Icons.Default.DeleteOutline else Icons.AutoMirrored.Filled.ExitToApp,
                                                    contentDescription = if (ownsSt) "Eliminar tienda ${st.name}" else "Salir de tienda ${st.name}",
                                                    tint = MaterialTheme.colorScheme.error,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Currency & Tax config
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showFinanceSheet = true }
                        .testTag("settings_finance_card"),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.CurrencyExchange, null, tint = kobaltColors.cyanHighlight)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Moneda, Tasa e IVA", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${store.primaryCurrency} • Tasa ${store.exchangeRateBsPerUsd} Bs/USD • IVA ${store.taxRatePercent}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                    }
                }
            }

            // Customers directory
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenCustomers)
                        .testTag("settings_customers_card"),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.People,
                            contentDescription = "Clientes",
                            tint = kobaltColors.cyanHighlight,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Clientes", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (customersCount == 1) "1 cliente registrado • Editar y ver historial"
                                else "$customersCount clientes registrados • Editar y ver historial",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    }
                }
            }

            // Bot Telegram panel
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenTelegramBot)
                        .testTag("settings_telegram_bot_card"),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(
                        1.dp,
                        if (telegramPendingCount > 0) kobaltColors.cyanHighlight.copy(alpha = 0.55f) else kobaltColors.subtleBorder,
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Bot Telegram",
                            tint = kobaltColors.cyanHighlight,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Bot Telegram", style = MaterialTheme.typography.titleSmall)
                                if (telegramPendingCount > 0) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = kobaltColors.cyanHighlight.copy(alpha = 0.2f),
                                    ) {
                                        Text(
                                            text = "$telegramPendingCount pend.",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = kobaltColors.cyanHighlight,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = when {
                                    telegramPendingCount > 0 -> "Pagos y apartados por revisar • Pago Móvil / Transf."
                                    telegramEnabled -> "Activo • Catálogo, pedidos y alertas a admins"
                                    else -> "Configurar catálogo, Pago Móvil, Transferencias y admins"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    }
                }
            }

            // Admin Console / Team & Permissions
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AdminPanelSettings, null, tint = kobaltColors.cyanHighlight)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Usuarios y permisos", style = MaterialTheme.typography.titleMedium)
                            }
                            Text("${members.size} activos", style = MaterialTheme.typography.labelSmall, color = kobaltColors.cyanHighlight)
                        }
                        members.take(3).forEach { m ->
                            val roleLabel = MemberRole.entries.firstOrNull { it.name == m.role }?.label ?: m.role
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(m.displayName, style = MaterialTheme.typography.bodyMedium)
                                Text(roleLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenAdminConsole,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_open_admin_console"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(
                                when {
                                    isActiveStoreOwner -> "Gestionar equipo, roles y expulsiones"
                                    permissions.canManageUsers -> "Gestionar roles y accesos"
                                    else -> "Ver equipo o salir de tienda"
                                }
                            )
                        }
                    }
                }
            }

            // Sync & AES-256 Backup
            item {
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Sync, null, tint = kobaltColors.cyanHighlight)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Sincronización y Respaldo", style = MaterialTheme.typography.titleMedium)
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = kobaltColors.success.copy(alpha = 0.16f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Default.Lock, null, tint = kobaltColors.success, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("AES-256", style = MaterialTheme.typography.labelSmall, color = kobaltColors.success)
                                }
                            }
                        }

                        val syncText = if (lastSyncAtMillis > 0L) "Última sinc.: ${timeFmt.format(Date(lastSyncAtMillis))}" else "Sincronización en tiempo real activa"
                        val backupText = if (lastBackupAtMillis > 0L) "Último respaldo: ${timeFmt.format(Date(lastBackupAtMillis))}" else "Sin respaldos cifrados aún"
                        Text(syncText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(backupText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onForceSync,
                                enabled = !isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .testTag("settings_force_sync_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Sincronizar")
                            }
                            OutlinedButton(
                                onClick = onExportEncryptedBackup,
                                enabled = !isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .testTag("settings_backup_button"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Respaldo AES")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Respaldo automático", style = MaterialTheme.typography.titleSmall)
                                Text("Guardar copia cifrada tras cada venta", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = store.autoBackupEnabled,
                                onCheckedChange = { enabled ->
                                    onUpdateStoreConfig(
                                        store.name,
                                        CurrencyType.entries.firstOrNull { it.name == store.primaryCurrency } ?: CurrencyType.USD,
                                        store.exchangeRateBsPerUsd,
                                        store.taxRatePercent,
                                        store.lowStockDefaultThreshold,
                                        enabled,
                                    )
                                },
                            )
                        }
                    }
                }
            }

            // Appearance & Low-Stock notifications
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Apariencia", style = MaterialTheme.typography.titleMedium)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemePreference.entries.forEach { mode ->
                                val icon = when (mode) {
                                    ThemePreference.LIGHT -> Icons.Default.LightMode
                                    ThemePreference.DARK -> Icons.Default.DarkMode
                                    ThemePreference.SYSTEM -> Icons.Default.SettingsBrightness
                                }
                                FilterChip(
                                    selected = themePreference == mode,
                                    onClick = { onThemeChange(mode) },
                                    leadingIcon = { Icon(icon, null, modifier = Modifier.size(16.dp)) },
                                    label = { Text(mode.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = Color.White,
                                        selectedLeadingIconColor = kobaltColors.cyanHighlight,
                                    ),
                                    modifier = Modifier.testTag("settings_theme_${mode.name.lowercase()}"),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Alertas de stock bajo", style = MaterialTheme.typography.titleSmall)
                                Text("Notificar cuando queden menos del mínimo", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = lowStockAlertsEnabled,
                                onCheckedChange = onLowStockAlertsChange,
                            )
                        }
                    }
                }
            }

            // Owner-only Store Reset (Danger Zone)
            if (isActiveStoreOwner) {
                item {
                    StoreResetEntryCard(
                        onClick = { showStoreResetSheet = true },
                        isBusy = isBusy,
                    )
                }
            }

            // About row
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenAbout)
                        .testTag("settings_about_card"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Info, null, tint = kobaltColors.cyanHighlight)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Acerca de kobaltPOS y sesión", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Versión ${versionInfo.versionName} • Compilación #${versionInfo.versionCode}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("settings_about_version_subtitle"),
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                    }
                }
            }

            item {
                KobaltBrandFooter(syncState = syncState, onAboutClick = onOpenAbout)
            }
        }
    }

    if (showStoreResetSheet && isActiveStoreOwner) {
        StoreResetSheet(
            store = store,
            counts = resetCounts,
            isBusy = isBusy,
            onDismiss = { showStoreResetSheet = false },
            onExportBackup = onExportEncryptedBackup,
            onConfirmReset = onResetStoreData,
        )
    }

    if (showQrModal) {
        AlertDialog(
            onDismissRequest = { showQrModal = false },
            title = { Text("QR de ${store.name}") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    QrCodeCard(payload = "kobaltpos://join/${store.joinCode}", size = 200.dp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("ID: ${store.joinCode}", style = MaterialTheme.typography.titleMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = { showQrModal = false }) { Text("Cerrar") }
            },
        )
    }

    if (showJoinModal) {
        AlertDialog(
            onDismissRequest = { showJoinModal = false },
            title = { Text("Conectar a tienda por ID") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = joinCodeInput,
                        onValueChange = { joinCodeInput = it.uppercase() },
                        label = { Text("ID de tienda (ej. KBL-8225-XK)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = {
                            showJoinModal = false
                            onOpenScannerForJoin()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.QrCodeScanner, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Escanear QR")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onJoinStoreByCode(joinCodeInput)
                        showJoinModal = false
                    },
                    enabled = joinCodeInput.isNotBlank(),
                ) {
                    Text("Conectar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinModal = false }) { Text("Cancelar") }
            },
        )
    }

    if (showFinanceSheet) {
        var nameEdit by remember(store.id) { mutableStateOf(store.name) }
        var currencyEdit by remember(store.id) {
            mutableStateOf(CurrencyType.entries.firstOrNull { it.name == store.primaryCurrency } ?: CurrencyType.USD)
        }
        var rateEdit by remember(store.id) { mutableStateOf(store.exchangeRateBsPerUsd.toString()) }
        var taxEdit by remember(store.id) { mutableStateOf(store.taxRatePercent.toString()) }
        var minStockEdit by remember(store.id) { mutableStateOf(store.lowStockDefaultThreshold.toString()) }

        ModalBottomSheet(
            onDismissRequest = { showFinanceSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Configuración financiera de tienda", style = MaterialTheme.typography.titleLarge.copy(fontFamily = ManropeFontFamily))
                OutlinedTextField(
                    value = nameEdit,
                    onValueChange = { nameEdit = it },
                    label = { Text("Nombre de tienda") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CurrencyType.entries.forEach { cur ->
                        FilterChip(
                            selected = currencyEdit == cur,
                            onClick = { currencyEdit = cur },
                            label = { Text(cur.label) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = rateEdit,
                        onValueChange = { rateEdit = it },
                        label = { Text("Tasa Bs/USD") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    )
                    OutlinedTextField(
                        value = taxEdit,
                        onValueChange = { taxEdit = it },
                        label = { Text("IVA (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    )
                    OutlinedTextField(
                        value = minStockEdit,
                        onValueChange = { minStockEdit = it },
                        label = { Text("Mín. stock") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.9f),
                        shape = RoundedCornerShape(14.dp),
                    )
                }
                Button(
                    onClick = {
                        onUpdateStoreConfig(
                            nameEdit,
                            currencyEdit,
                            rateEdit.toDoubleOrNull()?.coerceAtLeast(0.01) ?: store.exchangeRateBsPerUsd,
                            taxEdit.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: store.taxRatePercent,
                            minStockEdit.toIntOrNull()?.coerceIn(0, 10000) ?: store.lowStockDefaultThreshold,
                            store.autoBackupEnabled,
                        )
                        showFinanceSheet = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Guardar cambios")
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    if (showCreateStoreModal) {
        CreateStoreDialog(
            isBusy = isBusy,
            onDismiss = { showCreateStoreModal = false },
            onConfirm = { name, currency, rate, tax ->
                onCreateStore(name, currency, rate, tax)
                showCreateStoreModal = false
            },
        )
    }

    storePendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { storePendingDelete = null },
            title = { Text("Eliminar tienda") },
            text = {
                Text(
                    "¿Seguro que deseas eliminar \"${target.name}\" (${target.joinCode})? Se borrarán permanentemente su catálogo, clientes, ventas, miembros y código de invitación."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        storePendingDelete = null
                        onDeleteStore(target)
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_delete_store_button"),
                ) {
                    Text("Eliminar tienda")
                }
            },
            dismissButton = {
                TextButton(onClick = { storePendingDelete = null }) {
                    Text("Cancelar")
                }
            },
        )
    }

    storePendingLeave?.let { target ->
        AlertDialog(
            onDismissRequest = { storePendingLeave = null },
            title = { Text("Salir de la tienda") },
            text = {
                Text(
                    "¿Seguro que deseas salir de \"${target.name}\" (${target.joinCode})? Perderás el acceso a esta tienda hasta que te vuelvan a invitar."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        storePendingLeave = null
                        onLeaveStore(target)
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_leave_store_button"),
                ) {
                    Text("Salir de tienda")
                }
            },
            dismissButton = {
                TextButton(onClick = { storePendingLeave = null }) {
                    Text("Cancelar")
                }
            },
        )
    }
}
