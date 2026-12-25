package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Coupon
import com.example.data.model.MemberPermissions
import com.example.data.model.MemberRole
import com.example.data.model.MemberStatus
import com.example.data.model.Store
import com.example.data.model.StoreMember
import com.example.ui.components.KobaltTopBar
import com.example.ui.components.QrCodeCard
import com.example.ui.components.StoreResetSheet
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import com.example.util.StoreResetCategory

private enum class AdminConsoleTab {
    TEAM,
    COUPONS,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminConsoleScreen(
    store: Store,
    currentUserUid: String,
    members: List<StoreMember>,
    coupons: List<Coupon> = emptyList(),
    canEditPermissions: Boolean,
    isBusy: Boolean,
    onBack: () -> Unit,
    onUpdateMemberAccess: (
        memberUid: String,
        role: MemberRole,
        status: MemberStatus,
        permissions: MemberPermissions,
    ) -> Unit,
    onRemoveMember: (StoreMember) -> Unit,
    onLeaveStore: () -> Unit,
    onSaveCoupon: (
        existingCoupon: Coupon?,
        code: String,
        discountPercent: Double,
        active: Boolean,
        maxUses: Int?,
        maxUsesPerUser: Int?,
        expiresAtMillis: Long?,
        onSaved: () -> Unit,
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onToggleCouponActive: (Coupon, Boolean) -> Unit = { _, _ -> },
    onDeleteCoupon: (Coupon) -> Unit = {},
    resetCounts: Map<StoreResetCategory, Int> = emptyMap(),
    telegramPendingCount: Int = 0,
    onOpenTelegramBot: () -> Unit = {},
    onExportEncryptedBackup: () -> Unit = {},
    onResetStoreData: (
        categories: Set<StoreResetCategory>,
        onProgress: (completed: Int, total: Int, label: String) -> Unit,
        onError: (String) -> Unit,
        onSuccess: () -> Unit,
    ) -> Unit = { _, _, _, _ -> },
) {
    val kobaltColors = LocalKobaltColors.current
    val isOwner = store.ownerUid == currentUserUid
    var selectedTab by remember { mutableStateOf(AdminConsoleTab.TEAM) }
    var search by remember { mutableStateOf("") }
    var roleFilter by remember { mutableStateOf<MemberRole?>(null) }
    var selectedMemberUid by remember { mutableStateOf<String?>(null) }
    val selectedMember = remember(members, selectedMemberUid) {
        members.firstOrNull { it.uid == selectedMemberUid } ?: members.firstOrNull()
    }
    var showMobileEditorSheet by remember { mutableStateOf(false) }
    var showInviteDialog by remember { mutableStateOf(false) }
    var memberPendingRemoval by remember { mutableStateOf<StoreMember?>(null) }
    var showLeaveStoreDialog by remember { mutableStateOf(false) }
    var showStoreResetSheet by remember { mutableStateOf(false) }

    val filtered = remember(members, search, roleFilter) {
        members.filter { m ->
            val matchesRole = roleFilter == null || m.role == roleFilter!!.name
            val matchesQuery = search.isBlank() ||
                m.displayName.contains(search, ignoreCase = true) ||
                (m.email?.contains(search, ignoreCase = true) == true)
            matchesRole && matchesQuery
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        KobaltTopBar(
            storeName = store.name,
            unreadNotifications = 0,
            onNotificationsClick = {},
            titleOverride = if (selectedTab == AdminConsoleTab.TEAM) "Consola Admin • Equipo" else "Consola Admin • Cupones",
            onBackClick = onBack,
            trailingAction = {
                if (selectedTab == AdminConsoleTab.TEAM) {
                    OutlinedButton(
                        onClick = { showInviteDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("admin_invite_user_button"),
                    ) {
                        Icon(Icons.Default.GroupAdd, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Invitar")
                    }
                }
            },
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = selectedTab == AdminConsoleTab.TEAM,
                onClick = { selectedTab = AdminConsoleTab.TEAM },
                label = { Text("Equipo y roles (${members.size})") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = Color.White,
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("admin_tab_team"),
            )
            FilterChip(
                selected = selectedTab == AdminConsoleTab.COUPONS,
                onClick = { selectedTab = AdminConsoleTab.COUPONS },
                label = { Text("Cupones (${coupons.size})") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = Color.White,
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("admin_tab_coupons"),
            )
        }

        if (selectedTab == AdminConsoleTab.COUPONS) {
            CouponsManagementSection(
                store = store,
                isOwner = isOwner,
                coupons = coupons,
                isBusy = isBusy,
                onSaveCoupon = onSaveCoupon,
                onToggleCouponActive = onToggleCouponActive,
                onDeleteCoupon = onDeleteCoupon,
                modifier = Modifier.weight(1f),
            )
        } else {
            BoxWithConstraints(modifier = Modifier.weight(1f)) {
                val isTablet = maxWidth >= 680.dp

                if (isTablet) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            AdminFiltersHeader(
                                search = search,
                                onSearchChange = { search = it },
                                roleFilter = roleFilter,
                                onRoleFilterChange = { roleFilter = it },
                            )
                            LazyColumn(
                                contentPadding = PaddingValues(vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(filtered, key = { it.uid }) { member ->
                                    MemberListCard(
                                        member = member,
                                        isSelected = selectedMember?.uid == member.uid,
                                        onClick = { selectedMemberUid = member.uid },
                                    )
                                }
                            }
                        }
                        Surface(
                            modifier = Modifier
                                .weight(1.1f)
                                .fillMaxHeight(),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                        ) {
                            val active = selectedMember
                            if (active != null) {
                                MemberPermissionsEditor(
                                    member = active,
                                    canEdit = canEditPermissions,
                                    canRemoveMember = isOwner &&
                                        active.uid != store.ownerUid &&
                                        active.role != MemberRole.OWNER.name,
                                    isBusy = isBusy,
                                    onCancel = null,
                                    onSave = { role, status, perms ->
                                        onUpdateMemberAccess(active.uid, role, status, perms)
                                    },
                                    onRequestRemove = { memberPendingRemoval = active },
                                )
                            }
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                            AdminFiltersHeader(
                                search = search,
                                onSearchChange = { search = it },
                                roleFilter = roleFilter,
                                onRoleFilterChange = { roleFilter = it },
                            )
                        }
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(filtered, key = { it.uid }) { member ->
                                MemberListCard(
                                    member = member,
                                    isSelected = selectedMember?.uid == member.uid,
                                    onClick = {
                                        selectedMemberUid = member.uid
                                        showMobileEditorSheet = true
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isOwner || canEditPermissions) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp),
                color = Color.Transparent,
            ) {
                OutlinedButton(
                    onClick = onOpenTelegramBot,
                    border = BorderStroke(1.dp, kobaltColors.cyanHighlight.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("admin_open_telegram_bot_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        tint = kobaltColors.cyanHighlight,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (telegramPendingCount > 0) {
                            "Bot Telegram y Token ($telegramPendingCount pend.)"
                        } else {
                            "Bot Telegram y Token"
                        },
                        color = kobaltColors.cyanHighlight,
                    )
                }
            }
        }

        if (isOwner) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                color = Color.Transparent,
            ) {
                OutlinedButton(
                    onClick = { showStoreResetSheet = true },
                    enabled = !isBusy,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("admin_open_store_reset_button"),
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Reiniciar tienda (total o parcial)")
                }
            }
        } else {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                color = Color.Transparent,
            ) {
                OutlinedButton(
                    onClick = { showLeaveStoreDialog = true },
                    enabled = !isBusy,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("admin_leave_store_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ExitToApp, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Salir de esta tienda")
                }
            }
        }
    }

    if (showStoreResetSheet && isOwner) {
        StoreResetSheet(
            store = store,
            counts = resetCounts,
            isBusy = isBusy,
            onDismiss = { showStoreResetSheet = false },
            onExportBackup = onExportEncryptedBackup,
            onConfirmReset = onResetStoreData,
        )
    }

    if (showMobileEditorSheet && selectedMember != null) {
        val active = selectedMember
        ModalBottomSheet(
            onDismissRequest = { showMobileEditorSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            MemberPermissionsEditor(
                member = active,
                canEdit = canEditPermissions,
                canRemoveMember = isOwner &&
                    active.uid != store.ownerUid &&
                    active.role != MemberRole.OWNER.name,
                isBusy = isBusy,
                onCancel = { showMobileEditorSheet = false },
                onSave = { role, status, perms ->
                    onUpdateMemberAccess(active.uid, role, status, perms)
                    showMobileEditorSheet = false
                },
                onRequestRemove = {
                    showMobileEditorSheet = false
                    memberPendingRemoval = active
                },
            )
        }
    }

    if (showInviteDialog) {
        AlertDialog(
            onDismissRequest = { showInviteDialog = false },
            title = { Text("Invitar colaborador a ${store.name}") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Comparte este QR o ID con tu cajero/gerente para que se conecte desde su dispositivo:",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    QrCodeCard(payload = "kobaltpos://join/${store.joinCode}", size = 160.dp)
                    Text("ID de Tienda: ${store.joinCode}", style = MaterialTheme.typography.titleMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = { showInviteDialog = false }) { Text("Listo") }
            },
        )
    }

    memberPendingRemoval?.let { target ->
        AlertDialog(
            onDismissRequest = { memberPendingRemoval = null },
            title = { Text("Expulsar miembro") },
            text = {
                Text(
                    "¿Seguro que deseas expulsar a ${target.displayName} de ${store.name}? Perderá el acceso a esta tienda de inmediato."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        memberPendingRemoval = null
                        onRemoveMember(target)
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_remove_member_button"),
                ) {
                    Text("Expulsar")
                }
            },
            dismissButton = {
                TextButton(onClick = { memberPendingRemoval = null }) {
                    Text("Cancelar")
                }
            },
        )
    }

    if (showLeaveStoreDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveStoreDialog = false },
            title = { Text("Salir de la tienda") },
            text = {
                Text("¿Seguro que deseas salir de ${store.name}? Necesitarás un código de invitación para volver a entrar.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveStoreDialog = false
                        onLeaveStore()
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_admin_leave_store_button"),
                ) {
                    Text("Salir de tienda")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveStoreDialog = false }) {
                    Text("Cancelar")
                }
            },
        )
    }
}

@Composable
private fun AdminFiltersHeader(
    search: String,
    onSearchChange: (String) -> Unit,
    roleFilter: MemberRole?,
    onRoleFilterChange: (MemberRole?) -> Unit,
) {
    OutlinedTextField(
        value = search,
        onValueChange = onSearchChange,
        placeholder = { Text("Buscar colaborador…") },
        leadingIcon = { Icon(Icons.Default.Search, null) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(
            selected = roleFilter == null,
            onClick = { onRoleFilterChange(null) },
            label = { Text("Todos") },
        )
        MemberRole.entries.forEach { r ->
            FilterChip(
                selected = roleFilter == r,
                onClick = { onRoleFilterChange(r) },
                label = { Text(r.label) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = Color.White,
                ),
            )
        }
    }
}

@Composable
private fun MemberListCard(
    member: StoreMember,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    val roleLabel = MemberRole.entries.firstOrNull { it.name == member.role }?.label ?: member.role
    val statusLabel = MemberStatus.entries.firstOrNull { it.name == member.status }?.label ?: member.status
    val initials = member.displayName.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "US" }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("admin_member_${member.uid}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, if (isSelected) kobaltColors.cyanHighlight else kobaltColors.subtleBorder),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(42.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(initials, style = MaterialTheme.typography.titleSmall, color = Color.White)
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(member.displayName, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = listOfNotNull(roleLabel, member.email).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (member.status == MemberStatus.ACTIVE.name) kobaltColors.success.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.errorContainer,
            ) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (member.status == MemberStatus.ACTIVE.name) kobaltColors.success else MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun MemberPermissionsEditor(
    member: StoreMember,
    canEdit: Boolean,
    canRemoveMember: Boolean,
    isBusy: Boolean,
    onCancel: (() -> Unit)?,
    onSave: (MemberRole, MemberStatus, MemberPermissions) -> Unit,
    onRequestRemove: () -> Unit,
) {
    var role by remember(member.uid, member.role) {
        mutableStateOf(MemberRole.entries.firstOrNull { it.name == member.role } ?: MemberRole.CASHIER)
    }
    var status by remember(member.uid, member.status) {
        mutableStateOf(MemberStatus.entries.firstOrNull { it.name == member.status } ?: MemberStatus.ACTIVE)
    }
    var perms by remember(member.uid, member.permissions) { mutableStateOf(member.permissions) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Shield, null, tint = LocalKobaltColors.current.cyanHighlight)
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text("Permisos", style = MaterialTheme.typography.titleLarge.copy(fontFamily = ManropeFontFamily))
                Text(
                    text = "Configurando accesos para ${member.displayName} (${role.label})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Text("Rol asignado", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MemberRole.entries.forEach { r ->
                FilterChip(
                    selected = role == r,
                    onClick = {
                        if (canEdit) {
                            role = r
                            perms = MemberPermissions.forRole(r)
                        }
                    },
                    label = { Text(r.label) },
                )
            }
        }

        PermissionToggleRow("Crear productos", "Dar de alta nuevos SKUs, tallas y variantes", perms.canCreateProducts, canEdit) {
            perms = perms.copy(canCreateProducts = it)
        }
        PermissionToggleRow("Editar precios", "Modificar precios de lista y descuentos", perms.canEditPrices, canEdit) {
            perms = perms.copy(canEditPrices = it)
        }
        PermissionToggleRow("Ajustar stock", "Registrar entradas, mermas y traspasos", perms.canAdjustStock, canEdit) {
            perms = perms.copy(canAdjustStock = it)
        }
        PermissionToggleRow("Cobrar", "Procesar ventas en caja y emitir tickets", perms.canProcessSales, canEdit) {
            perms = perms.copy(canProcessSales = it)
        }
        PermissionToggleRow("Ver reportes", "Consultar cortes de caja y métricas de venta", perms.canViewReports, canEdit) {
            perms = perms.copy(canViewReports = it)
        }
        PermissionToggleRow("Exportar PDF", "Descargar reportes financieros e inventario", perms.canExportPdf, canEdit) {
            perms = perms.copy(canExportPdf = it)
        }
        PermissionToggleRow("Gestionar usuarios", "Invitar personal y editar roles asignados", perms.canManageUsers, canEdit) {
            perms = perms.copy(canManageUsers = it)
        }

        if (canEdit) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (onCancel != null) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Cancelar")
                    }
                }
                Button(
                    onClick = { onSave(role, status, perms) },
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .testTag("admin_save_permissions_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(if (isBusy) "Guardando…" else "Guardar cambios")
                }
            }
        } else {
            Text(
                text = "Solo el Dueño o usuarios con permiso de gestión pueden editar roles.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (canRemoveMember) {
            OutlinedButton(
                onClick = onRequestRemove,
                enabled = !isBusy,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("admin_remove_member_button"),
            ) {
                Icon(Icons.Default.PersonRemove, null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Expulsar de la tienda")
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun PermissionToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange,
            )
        }
    }
}
