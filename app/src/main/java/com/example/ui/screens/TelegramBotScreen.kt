package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.CurrencyType
import com.example.data.model.Store
import com.example.data.model.TelegramBotSecret
import com.example.data.model.TelegramConfig
import com.example.data.model.TelegramOrder
import com.example.data.model.TelegramOrderStatus
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.formatDualMoney
import com.example.ui.theme.LocalKobaltColors
import com.example.util.TelegramBotLogic
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelegramBotScreen(
    store: Store,
    config: TelegramConfig?,
    botSecret: TelegramBotSecret? = null,
    orders: List<TelegramOrder>,
    isOwner: Boolean = false,
    canEditConfig: Boolean,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSaveConfig: (TelegramConfig) -> Unit,
    onSaveBotToken: (token: String, onError: (String) -> Unit, onSaved: () -> Unit) -> Unit = { _, _, _ -> },
    onDeleteBotToken: () -> Unit = {},
    onApproveOrder: (TelegramOrder, onDone: () -> Unit) -> Unit,
    onRejectOrder: (TelegramOrder, reason: String, onDone: () -> Unit) -> Unit,
    onFeedback: (String) -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedOrder by remember { mutableStateOf<TelegramOrder?>(null) }

    val pendingCount = remember(orders) {
        orders.count { it.status == TelegramOrderStatus.PENDING_PAYMENT.name }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Bot Telegram", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text(
                            text = if (config?.enabled == true) "Activo • $pendingCount pendientes" else "Desactivado",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (config?.enabled == true) kobaltColors.cyanHighlight else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("tg_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(if (pendingCount > 0) "Pedidos ($pendingCount)" else "Pedidos") },
                    icon = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("tg_tab_orders"),
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Configuración") },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("tg_tab_config"),
                )
            }

            if (selectedTab == 0) {
                TelegramOrdersTab(
                    store = store,
                    orders = orders,
                    onSelectOrder = { selectedOrder = it },
                )
            } else {
                TelegramConfigTab(
                    store = store,
                    config = config,
                    botSecret = botSecret,
                    isOwner = isOwner,
                    canEdit = canEditConfig,
                    isBusy = isBusy,
                    onSaveConfig = onSaveConfig,
                    onSaveBotToken = onSaveBotToken,
                    onDeleteBotToken = onDeleteBotToken,
                    onFeedback = onFeedback,
                )
            }
        }
    }

    selectedOrder?.let { order ->
        val latestOrder = orders.firstOrNull { it.id == order.id } ?: order
        TelegramOrderDetailSheet(
            store = store,
            order = latestOrder,
            isBusy = isBusy,
            onDismiss = { selectedOrder = null },
            onApprove = {
                onApproveOrder(latestOrder) { selectedOrder = null }
            },
            onReject = { reason ->
                onRejectOrder(latestOrder, reason) { selectedOrder = null }
            },
        )
    }
}

@Composable
private fun TelegramOrdersTab(
    store: Store,
    orders: List<TelegramOrder>,
    onSelectOrder: (TelegramOrder) -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    var statusFilter by remember { mutableStateOf<TelegramOrderStatus?>(TelegramOrderStatus.PENDING_PAYMENT) }
    var searchQuery by remember { mutableStateOf("") }
    val dateFmt = remember { SimpleDateFormat("dd MMM • HH:mm", Locale("es", "ES")) }

    val filtered = remember(orders, statusFilter, searchQuery) {
        TelegramBotLogic.filterOrders(orders, statusFilter, searchQuery)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Buscar folio, cliente o referencia...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("tg_orders_search_input"),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val options = listOf<Pair<String, TelegramOrderStatus?>>(
                "Pendientes" to TelegramOrderStatus.PENDING_PAYMENT,
                "Aprobados" to TelegramOrderStatus.APPROVED,
                "Rechazados" to TelegramOrderStatus.REJECTED,
                "Todos" to null,
            )
            options.forEach { (label, status) ->
                val selected = statusFilter == status
                FilterChip(
                    selected = selected,
                    onClick = { statusFilter = status },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                        selectedLabelColor = kobaltColors.cyanHighlight,
                    ),
                    modifier = Modifier.testTag("tg_filter_${status?.name?.lowercase() ?: "all"}"),
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                EmptyStateCard(
                    icon = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(32.dp), tint = kobaltColors.cyanHighlight) },
                    title = "Sin pedidos en esta vista",
                    subtitle = if (orders.isEmpty()) {
                        "Cuando un cliente envíe una compra o apartado desde el bot de Telegram aparecerá aquí con su comprobante."
                    } else {
                        "Prueba otro filtro o limpia el texto de búsqueda."
                    },
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filtered, key = { it.id }) { order ->
                    val statusColor = when (order.status) {
                        TelegramOrderStatus.APPROVED.name -> Color(0xFF10B981)
                        TelegramOrderStatus.REJECTED.name -> MaterialTheme.colorScheme.error
                        else -> kobaltColors.cyanHighlight
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectOrder(order) }
                            .testTag("tg_order_card_${order.id}"),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, if (order.isPending) kobaltColors.cyanHighlight.copy(alpha = 0.4f) else kobaltColors.subtleBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${order.folioNumber} • ${order.orderTypeLabel}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = statusColor.copy(alpha = 0.16f),
                                ) {
                                    Text(
                                        text = order.statusLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = statusColor,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            Text(
                                text = order.customerName + (order.telegramUsername?.takeIf { it.isNotBlank() }?.let { " (@$it)" } ?: ""),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "${order.paymentMethodLabel} • Ref ${order.paymentReference} • Tel ${order.payerPhone}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (order.isLayaway) {
                                        "Abono: ${formatDualMoney(order.depositAmountUsd, store)}"
                                    } else {
                                        "Total: ${formatDualMoney(order.totalAmountUsd, store)}"
                                    },
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = kobaltColors.cyanHighlight,
                                )
                                Text(
                                    text = order.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Reciente",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TelegramConfigTab(
    store: Store,
    config: TelegramConfig?,
    botSecret: TelegramBotSecret?,
    isOwner: Boolean,
    canEdit: Boolean,
    isBusy: Boolean,
    onSaveConfig: (TelegramConfig) -> Unit,
    onSaveBotToken: (token: String, onError: (String) -> Unit, onSaved: () -> Unit) -> Unit,
    onDeleteBotToken: () -> Unit,
    onFeedback: (String) -> Unit,
) {
    val context = LocalContext.current
    val kobaltColors = LocalKobaltColors.current

    var enabled by remember(config) { mutableStateOf(config?.enabled ?: false) }
    var minDepositInput by remember(config) {
        mutableStateOf((config?.minLayawayDepositPercent ?: TelegramBotLogic.DEFAULT_DEPOSIT_PERCENT).let {
            if (it % 1.0 == 0.0) it.toInt().toString() else it.toString()
        })
    }
    var pmBank by remember(config) { mutableStateOf(config?.pagoMovilBank ?: "") }
    var pmPhone by remember(config) { mutableStateOf(config?.pagoMovilPhone ?: "") }
    var pmTaxId by remember(config) { mutableStateOf(config?.pagoMovilTaxId ?: "") }
    var pmHolder by remember(config) { mutableStateOf(config?.pagoMovilHolder ?: store.name) }

    var trBank by remember(config) { mutableStateOf(config?.transferBank ?: "") }
    var trAccount by remember(config) { mutableStateOf(config?.transferAccountNumber ?: "") }
    var trType by remember(config) { mutableStateOf(config?.transferAccountType ?: "Corriente") }
    var trTaxId by remember(config) { mutableStateOf(config?.transferTaxId ?: "") }
    var trHolder by remember(config) { mutableStateOf(config?.transferHolder ?: store.name) }

    var chatIds by remember(config) { mutableStateOf(config?.adminChatIds ?: emptyList()) }
    var newChatIdInput by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    // Virtual sales assistant profile state (per store)
    var assistantEnabled by remember(config) { mutableStateOf(config?.assistantEnabled ?: true) }
    var businessSector by remember(config) { mutableStateOf(config?.businessSector ?: "") }
    var businessHours by remember(config) { mutableStateOf(config?.businessHours ?: "") }
    var returnPolicy by remember(config) { mutableStateOf(config?.returnPolicy ?: "") }
    var advisorContact by remember(config) { mutableStateOf(config?.advisorContact ?: "") }
    var pickupInfo by remember(config) { mutableStateOf(config?.pickupInfo ?: "") }

    // Per-store Bot Token state (Owner-only editing)
    var tokenInput by remember(botSecret?.botToken) { mutableStateOf(botSecret?.botToken ?: "") }
    var showTokenPlain by remember { mutableStateOf(false) }
    var tokenError by remember { mutableStateOf<String?>(null) }
    var showDeleteTokenConfirm by remember { mutableStateOf(false) }

    val configuredUsername = (botSecret?.botUsername?.takeIf { it.isNotBlank() } ?: config?.botUsername).orEmpty()
    val hasTokenConfigured = !botSecret?.botToken.isNullOrBlank() || config?.hasBotToken == true

    LaunchedEffect(enabled, minDepositInput, chatIds) {
        validationError = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Per-store Bot Token card (configured right inside each store's Admin Panel)
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(
                1.dp,
                if (hasTokenConfigured) Color(0xFF10B981).copy(alpha = 0.45f) else kobaltColors.cyanHighlight.copy(alpha = 0.45f),
            ),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (hasTokenConfigured) Color(0xFF10B981) else kobaltColors.cyanHighlight,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "TOKEN DEL BOT (@BOTFATHER)",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasTokenConfigured) Color(0xFF10B981) else kobaltColors.cyanHighlight,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = (if (hasTokenConfigured) Color(0xFF10B981) else MaterialTheme.colorScheme.error).copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = if (hasTokenConfigured) {
                                if (configuredUsername.isNotBlank()) "@$configuredUsername" else "Configurado"
                            } else {
                                "Sin token"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (hasTokenConfigured) Color(0xFF10B981) else MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }

                if (isOwner) {
                    Text(
                        text = "Pega aquí el token exclusivo de esta sucursal (${store.name}). Se guarda cifrado por reglas solo accesibles para el Dueño y el servidor del bot lo detecta automáticamente.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = {
                            tokenInput = it.trim()
                            tokenError = null
                        },
                        label = { Text("Token de Telegram") },
                        placeholder = { Text("123456789:AAH...") },
                        visualTransformation = if (showTokenPlain) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = { showTokenPlain = !showTokenPlain },
                                modifier = Modifier.testTag("tg_toggle_token_visibility"),
                            ) {
                                Icon(
                                    imageVector = if (showTokenPlain) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showTokenPlain) "Ocultar token" else "Mostrar token",
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tg_bot_token_input"),
                    )
                    val savedToken = botSecret?.botToken
                    if (!savedToken.isNullOrBlank() && !showTokenPlain) {
                        Text(
                            text = "Guardado: ${TelegramBotLogic.maskBotToken(savedToken)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    tokenError?.let { err ->
                        Text(text = err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                if (!TelegramBotLogic.isValidBotToken(tokenInput)) {
                                    tokenError = "Formato de token inválido. Debe parecerse a 123456789:AAH..."
                                } else {
                                    onSaveBotToken(
                                        tokenInput,
                                        { err -> tokenError = err },
                                        { tokenError = null },
                                    )
                                }
                            },
                            enabled = !isBusy && tokenInput.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("tg_save_token_button"),
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Verificar y guardar")
                        }
                        if (!botSecret?.botToken.isNullOrBlank()) {
                            IconButton(
                                onClick = { showDeleteTokenConfirm = true },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("tg_delete_token_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Eliminar token",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = if (hasTokenConfigured) {
                            "El Dueño ya vinculó el bot${if (configuredUsername.isNotBlank()) " @$configuredUsername" else ""}. Por seguridad, el token no es visible para Gerentes ni Cajeros."
                        } else {
                            "El Dueño de la tienda debe ingresar el token de @BotFather desde esta pantalla para activar el bot."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Store ID card for multi-store server info
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, kobaltColors.subtleBorder),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("CONEXIÓN MULTI-TIENDA", style = MaterialTheme.typography.labelSmall, color = kobaltColors.cyanHighlight)
                Text(
                    text = "El servidor Node.js (carpeta telegram-bot/) detecta automáticamente todas las tiendas con token configurado aquí. ID de esta sucursal:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = store.id,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("STORE_ID", store.id))
                            onFeedback("STORE_ID copiado al portapapeles")
                        },
                        modifier = Modifier.testTag("tg_copy_store_id_button"),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copiar STORE_ID", tint = kobaltColors.cyanHighlight)
                    }
                }
            }
        }

        // General switch + Min Layaway %
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, kobaltColors.subtleBorder),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Recibir pedidos por Telegram", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (canEdit) "Activa o pausa el catálogo y checkout en el bot" else "Solo el Dueño o Gerente puede modificar estos ajustes",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { if (canEdit) enabled = it },
                        enabled = canEdit,
                        modifier = Modifier.testTag("tg_enabled_switch"),
                    )
                }
                OutlinedTextField(
                    value = minDepositInput,
                    onValueChange = { if (canEdit) minDepositInput = it.filter { ch -> ch.isDigit() || ch == '.' }.take(5) },
                    label = { Text("Abono mínimo para Apartados (%)") },
                    supportingText = { Text("Rango permitido: 1% a 99% (por defecto 30%)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    enabled = canEdit,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tg_min_deposit_input"),
                )
            }
        }

        // Virtual Sales Assistant (per-store business context + human handoff)
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(
                1.dp,
                if (assistantEnabled) kobaltColors.cyanHighlight.copy(alpha = 0.4f) else kobaltColors.subtleBorder,
            ),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.SupportAgent,
                            contentDescription = null,
                            tint = kobaltColors.cyanHighlight,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "ASISTENTE VIRTUAL DE VENTAS",
                                style = MaterialTheme.typography.labelSmall,
                                color = kobaltColors.cyanHighlight,
                            )
                            Text(
                                text = "Respuestas IA (Gemini) con catálogo real",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Switch(
                        checked = assistantEnabled,
                        onCheckedChange = { if (canEdit) assistantEnabled = it },
                        enabled = canEdit,
                        modifier = Modifier.testTag("tg_assistant_enabled_switch"),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = kobaltColors.cyanHighlight.copy(alpha = 0.1f),
                ) {
                    Text(
                        text = "Entregas personales activas — el comando /envios está inhabilitado por ahora.",
                        style = MaterialTheme.typography.labelSmall,
                        color = kobaltColors.cyanHighlight,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }

                OutlinedTextField(
                    value = businessSector,
                    onValueChange = { businessSector = it.take(100) },
                    label = { Text("Rubro del negocio (opcional)") },
                    placeholder = { Text("Ej. Gorras, ropa urbana y accesorios") },
                    enabled = canEdit,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tg_business_sector_input"),
                )
                OutlinedTextField(
                    value = businessHours,
                    onValueChange = { businessHours = it.take(200) },
                    label = { Text("Horario de atención") },
                    placeholder = { Text("Ej. Lun a Sáb 9:00 AM - 6:00 PM") },
                    enabled = canEdit,
                    minLines = 1,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("tg_business_hours_input"),
                )
                OutlinedTextField(
                    value = returnPolicy,
                    onValueChange = { returnPolicy = it.take(400) },
                    label = { Text("Política de devoluciones / cambios") },
                    placeholder = { Text("Ej. Cambios por talla dentro de 48 h con etiqueta") },
                    enabled = canEdit,
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("tg_return_policy_input"),
                )
                OutlinedTextField(
                    value = advisorContact,
                    onValueChange = { advisorContact = it.take(160) },
                    label = { Text("Contacto del asesor humano") },
                    placeholder = { Text("Ej. @asesor_tienda o +58 412-0000000") },
                    supportingText = { Text("Se muestra en /asesor, reclamos o falta de datos") },
                    enabled = canEdit,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tg_advisor_contact_input"),
                )
                OutlinedTextField(
                    value = pickupInfo,
                    onValueChange = { pickupInfo = it.take(240) },
                    label = { Text("Punto / nota de entrega personal") },
                    placeholder = { Text("Ej. Retiro en tienda o punto céntrico previo acuerdo") },
                    enabled = canEdit,
                    minLines = 1,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("tg_pickup_info_input"),
                )
            }
        }

        // Pago Móvil
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, kobaltColors.subtleBorder),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("PAGO MÓVIL", style = MaterialTheme.typography.labelSmall, color = kobaltColors.cyanHighlight)
                OutlinedTextField(value = pmBank, onValueChange = { pmBank = it.take(80) }, label = { Text("Banco") }, enabled = canEdit, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("tg_pm_bank"))
                OutlinedTextField(value = pmPhone, onValueChange = { pmPhone = it.take(40) }, label = { Text("Teléfono") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), enabled = canEdit, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("tg_pm_phone"))
                OutlinedTextField(value = pmTaxId, onValueChange = { pmTaxId = it.take(40) }, label = { Text("Cédula / RIF") }, enabled = canEdit, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("tg_pm_tax_id"))
                OutlinedTextField(value = pmHolder, onValueChange = { pmHolder = it.take(120) }, label = { Text("Titular") }, enabled = canEdit, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("tg_pm_holder"))
            }
        }

        // Transferencia Bancaria
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, kobaltColors.subtleBorder),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("TRANSFERENCIA BANCARIA", style = MaterialTheme.typography.labelSmall, color = kobaltColors.cyanHighlight)
                OutlinedTextField(value = trBank, onValueChange = { trBank = it.take(80) }, label = { Text("Banco") }, enabled = canEdit, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("tg_tr_bank"))
                OutlinedTextField(value = trAccount, onValueChange = { trAccount = it.take(60) }, label = { Text("Número de cuenta") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), enabled = canEdit, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("tg_tr_account"))
                OutlinedTextField(value = trType, onValueChange = { trType = it.take(40) }, label = { Text("Tipo (Corriente / Ahorro)") }, enabled = canEdit, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("tg_tr_type"))
                OutlinedTextField(value = trTaxId, onValueChange = { trTaxId = it.take(40) }, label = { Text("Cédula / RIF") }, enabled = canEdit, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("tg_tr_tax_id"))
                OutlinedTextField(value = trHolder, onValueChange = { trHolder = it.take(120) }, label = { Text("Titular") }, enabled = canEdit, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("tg_tr_holder"))
            }
        }

        // Admin Chat IDs
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, kobaltColors.subtleBorder),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = kobaltColors.cyanHighlight, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("CHAT IDs DE ADMINISTRADORES", style = MaterialTheme.typography.labelSmall, color = kobaltColors.cyanHighlight)
                }
                Text(
                    text = "Recibirán alertas instantáneas con comprobante y botones Aprobar/Rechazar. Escribe /miid en tu bot para obtener tu Chat ID.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (canEdit) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = newChatIdInput,
                            onValueChange = { newChatIdInput = it },
                            placeholder = { Text("Ej. 123456789") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("tg_add_chat_id_input"),
                        )
                        IconButton(
                            onClick = {
                                val parsed = TelegramBotLogic.parseAdminChatIds(newChatIdInput)
                                if (parsed.isEmpty()) {
                                    validationError = "Ingresa un Chat ID numérico válido."
                                } else {
                                    chatIds = (chatIds + parsed).distinct().take(TelegramBotLogic.MAX_ADMIN_CHAT_IDS)
                                    newChatIdInput = ""
                                }
                            },
                            modifier = Modifier.testTag("tg_add_chat_id_button"),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Agregar Chat ID", tint = kobaltColors.cyanHighlight)
                        }
                    }
                }
                if (chatIds.isEmpty()) {
                    Text(
                        text = "Aún no hay administradores configurados.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        chatIds.forEach { id ->
                            InputChip(
                                selected = false,
                                onClick = { if (canEdit) chatIds = chatIds - id },
                                label = { Text(id) },
                                trailingIcon = if (canEdit) {
                                    { Icon(Icons.Default.Close, contentDescription = "Quitar $id", modifier = Modifier.size(16.dp)) }
                                } else null,
                            )
                        }
                    }
                }
            }
        }

        validationError?.let { err ->
            Text(text = err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        if (canEdit) {
            Button(
                onClick = {
                    val pct = minDepositInput.toDoubleOrNull() ?: 0.0
                    val candidate = TelegramConfig(
                        id = "settings",
                        storeId = store.id,
                        memberUids = store.memberUids,
                        enabled = enabled,
                        minLayawayDepositPercent = pct,
                        pagoMovilBank = pmBank,
                        pagoMovilPhone = pmPhone,
                        pagoMovilTaxId = pmTaxId,
                        pagoMovilHolder = pmHolder,
                        transferBank = trBank,
                        transferAccountNumber = trAccount,
                        transferAccountType = trType,
                        transferTaxId = trTaxId,
                        transferHolder = trHolder,
                        adminChatIds = chatIds,
                        botUsername = configuredUsername,
                        hasBotToken = hasTokenConfigured,
                        assistantEnabled = assistantEnabled,
                        businessSector = businessSector,
                        businessHours = businessHours,
                        returnPolicy = returnPolicy,
                        advisorContact = advisorContact,
                        pickupInfo = pickupInfo,
                    )
                    val err = TelegramBotLogic.validateConfig(candidate)
                    if (err != null) {
                        validationError = err
                    } else {
                        onSaveConfig(candidate)
                    }
                },
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("tg_save_config_button"),
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Guardar configuración")
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    if (showDeleteTokenConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteTokenConfirm = false },
            title = { Text("Eliminar token del bot") },
            text = { Text("Se desconectará y pausará el bot de Telegram de ${store.name}. Podrás ingresar otro token en cualquier momento.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteTokenConfirm = false
                        tokenInput = ""
                        onDeleteBotToken()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("tg_confirm_delete_token_button"),
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteTokenConfirm = false }) { Text("Cancelar") }
            },
        )
    }
}
