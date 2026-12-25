package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Coupon
import com.example.data.model.Store
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import com.example.util.CouponUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private enum class CouponListFilter(val label: String) {
    ALL("Todos"),
    ACTIVE("Vigentes"),
    INACTIVE("Pausados / Vencidos"),
}

@Composable
fun CouponsManagementSection(
    store: Store,
    isOwner: Boolean,
    coupons: List<Coupon>,
    isBusy: Boolean,
    onSaveCoupon: (
        existingCoupon: Coupon?,
        code: String,
        discountPercent: Double,
        active: Boolean,
        maxUses: Int?,
        maxUsesPerUser: Int?,
        expiresAtMillis: Long?,
        onSaved: () -> Unit,
    ) -> Unit,
    onToggleCouponActive: (Coupon, Boolean) -> Unit,
    onDeleteCoupon: (Coupon) -> Unit,
    modifier: Modifier = Modifier,
) {
    val kobaltColors = LocalKobaltColors.current
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    if (!isOwner) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("coupons_owner_only_notice"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, kobaltColors.warning.copy(alpha = 0.5f)),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = kobaltColors.warning)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Gestión exclusiva del Dueño",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = ManropeFontFamily),
                        )
                    }
                    Text(
                        text = "Solo el Dueño de ${store.name} puede crear, editar, activar o eliminar cupones de descuento.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Todos los miembros del equipo (Dueño, Gerentes y Cajeros) pueden aplicar códigos de cupón vigentes directamente al cobrar en Caja.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        return
    }

    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(CouponListFilter.ALL) }
    var showFormSheet by remember { mutableStateOf(false) }
    var editingCoupon by remember { mutableStateOf<Coupon?>(null) }
    var couponPendingDelete by remember { mutableStateOf<Coupon?>(null) }

    val nowMillis = System.currentTimeMillis()
    val filteredCoupons = remember(coupons, search, filter, nowMillis) {
        coupons.filter { coupon ->
            val isUsable = coupon.active && !coupon.isExpired(nowMillis) && !coupon.isExhausted()
            val matchesFilter = when (filter) {
                CouponListFilter.ALL -> true
                CouponListFilter.ACTIVE -> isUsable
                CouponListFilter.INACTIVE -> !isUsable
            }
            val matchesQuery = search.isBlank() ||
                coupon.code.contains(search.trim(), ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Buscar código…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("coupons_search_input"),
                )
                Button(
                    onClick = {
                        editingCoupon = null
                        showFormSheet = true
                    },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("coupon_new_button"),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Nuevo")
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CouponListFilter.entries.forEach { tabFilter ->
                    FilterChip(
                        selected = filter == tabFilter,
                        onClick = { filter = tabFilter },
                        label = { Text(tabFilter.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                        ),
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (filteredCoupons.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = {
                            Icon(
                                Icons.Default.ConfirmationNumber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        title = if (coupons.isEmpty()) "Aún no tienes cupones" else "Sin cupones para este filtro",
                        subtitle = "Crea códigos personalizados o aleatorios con límite de usos, fecha límite y control por cliente.",
                    )
                }
            } else {
                items(filteredCoupons, key = { it.id }) { coupon ->
                    CouponCard(
                        coupon = coupon,
                        nowMillis = nowMillis,
                        isBusy = isBusy,
                        onCopyCode = {
                            clipboard.setText(AnnotatedString(coupon.code))
                            Toast.makeText(context, "Código ${coupon.code} copiado", Toast.LENGTH_SHORT).show()
                        },
                        onToggleActive = { active -> onToggleCouponActive(coupon, active) },
                        onEdit = {
                            editingCoupon = coupon
                            showFormSheet = true
                        },
                        onRequestDelete = { couponPendingDelete = coupon },
                    )
                }
            }
        }
    }

    if (showFormSheet) {
        CouponEditorSheet(
            existingCoupon = editingCoupon,
            existingCoupons = coupons,
            isBusy = isBusy,
            onDismiss = { showFormSheet = false },
            onSave = { code, discountPercent, active, maxUses, maxUsesPerUser, expiresAtMillis ->
                onSaveCoupon(
                    editingCoupon,
                    code,
                    discountPercent,
                    active,
                    maxUses,
                    maxUsesPerUser,
                    expiresAtMillis,
                ) {
                    showFormSheet = false
                }
            },
        )
    }

    couponPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { couponPendingDelete = null },
            title = { Text("Eliminar cupón ${target.code}") },
            text = {
                Text("¿Seguro que deseas eliminar este cupón? Las ventas ya cobradas conservarán su registro en el historial.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        couponPendingDelete = null
                        onDeleteCoupon(target)
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_delete_coupon_button"),
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { couponPendingDelete = null }) {
                    Text("Cancelar")
                }
            },
        )
    }
}

@Composable
private fun CouponCard(
    coupon: Coupon,
    nowMillis: Long,
    isBusy: Boolean,
    onCopyCode: () -> Unit,
    onToggleActive: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    val isExpired = coupon.isExpired(nowMillis)
    val isExhausted = coupon.isExhausted()
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale("es", "ES")) }

    val (statusLabel, statusColor) = when {
        !coupon.active -> "Pausado" to MaterialTheme.colorScheme.onSurfaceVariant
        isExpired -> "Vencido" to MaterialTheme.colorScheme.error
        isExhausted -> "Agotado" to kobaltColors.warning
        else -> "Activo" to kobaltColors.success
    }

    val perUserLabel = when (coupon.maxUsesPerUser) {
        1 -> "Máx. 1 uso/cliente"
        2 -> "Máx. 2 usos/cliente"
        else -> "Sin límite/cliente"
    }

    val expiryLabel = coupon.expiresAtMillis?.let { millis ->
        if (isExpired) "Venció ${dateFmt.format(Date(millis))}"
        else "Vence ${dateFmt.format(Date(millis))}"
    } ?: "Sin vencimiento"

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("coupon_card_${coupon.id}"),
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        onClick = onCopyCode,
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.testTag("coupon_copy_${coupon.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = coupon.code,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = "Copiar código ${coupon.code}",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = kobaltColors.cyanHighlight.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = "-${CouponUtils.formatPercentLabel(coupon.discountPercent)}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = kobaltColors.cyanHighlight,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = statusColor.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            // Usage counter & progress bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val max = coupon.maxUses
                    val usageText = if (max != null) {
                        "Usos registrados: ${coupon.usedCount} / $max"
                    } else {
                        "Usos registrados: ${coupon.usedCount} (Ilimitado)"
                    }
                    Text(
                        text = usageText,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = perUserLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = kobaltColors.cyanHighlight,
                    )
                }

                coupon.maxUses?.takeIf { it > 0 }?.let { max ->
                    val progress = (coupon.usedCount.toFloat() / max.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        color = if (isExhausted) kobaltColors.warning else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                }
            }

            HorizontalDivider(color = kobaltColors.subtleBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = expiryLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = coupon.active,
                        enabled = !isBusy,
                        onCheckedChange = onToggleActive,
                        modifier = Modifier.testTag("coupon_toggle_${coupon.id}"),
                    )
                    IconButton(
                        onClick = onEdit,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("coupon_edit_${coupon.id}"),
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Editar cupón ${coupon.code}")
                    }
                    IconButton(
                        onClick = onRequestDelete,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("coupon_delete_${coupon.id}"),
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Eliminar cupón ${coupon.code}",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CouponEditorSheet(
    existingCoupon: Coupon?,
    existingCoupons: List<Coupon>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        code: String,
        discountPercent: Double,
        active: Boolean,
        maxUses: Int?,
        maxUsesPerUser: Int?,
        expiresAtMillis: Long?,
    ) -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    val isEditing = existingCoupon != null
    val usedCount = existingCoupon?.usedCount ?: 0

    var codeText by remember(existingCoupon?.id) { mutableStateOf(existingCoupon?.code ?: "") }
    var percentText by remember(existingCoupon?.id) {
        mutableStateOf(
            existingCoupon?.discountPercent?.let {
                if (kotlin.math.abs(it - it.toInt()) < 0.01) it.toInt().toString()
                else "%.1f".format(Locale.US, it)
            } ?: "10"
        )
    }
    var active by remember(existingCoupon?.id) { mutableStateOf(existingCoupon?.active ?: true) }
    var hasMaxUsesLimit by remember(existingCoupon?.id) { mutableStateOf(existingCoupon?.maxUses != null) }
    var maxUsesText by remember(existingCoupon?.id) {
        mutableStateOf((existingCoupon?.maxUses ?: 50).toString())
    }
    var maxUsesPerUser by remember(existingCoupon?.id) { mutableStateOf(existingCoupon?.maxUsesPerUser) }
    var expiresAtMillis by remember(existingCoupon?.id) { mutableStateOf(existingCoupon?.expiresAtMillis) }
    var showDatePicker by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }

    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale("es", "ES")) }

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
                text = if (isEditing) "Editar cupón ${existingCoupon?.code}" else "Nuevo cupón de descuento",
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = ManropeFontFamily),
            )

            // Code + random generator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                OutlinedTextField(
                    value = codeText,
                    onValueChange = { raw ->
                        codeText = CouponUtils.sanitizeCouponCode(raw)
                        formError = null
                    },
                    label = { Text("Código del cupón") },
                    placeholder = { Text("Ej. VERANO20") },
                    supportingText = { Text("Mayúsculas, números, '-' o '_'") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("coupon_code_input"),
                )
                OutlinedButton(
                    onClick = {
                        codeText = CouponUtils.generateRandomCouponCode(
                            existingCodes = existingCoupons.map { it.code },
                        )
                        formError = null
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .height(52.dp)
                        .testTag("coupon_generate_code_button"),
                ) {
                    Icon(Icons.Default.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Aleatorio")
                }
            }

            // Percentage + presets
            OutlinedTextField(
                value = percentText,
                onValueChange = { raw ->
                    percentText = raw
                    formError = null
                },
                label = { Text("Porcentaje de descuento (%)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("coupon_percent_input"),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(5, 10, 15, 20, 25).forEach { pct ->
                    val isSelected = percentText.replace(",", ".").toDoubleOrNull()?.toInt() == pct
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            percentText = pct.toString()
                            formError = null
                        },
                        label = { Text("$pct%") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                        ),
                    )
                }
            }

            // Active switch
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
                        Text("Cupón activo", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                        Text(
                            text = "Si está pausado no podrá aplicarse en caja.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = active,
                        onCheckedChange = { active = it },
                        modifier = Modifier.testTag("coupon_active_switch"),
                    )
                }
            }

            // Global usage limit
            Text("Límite total de usos en tienda", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !hasMaxUsesLimit,
                    onClick = {
                        hasMaxUsesLimit = false
                        formError = null
                    },
                    label = { Text("Ilimitado") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.White,
                    ),
                )
                FilterChip(
                    selected = hasMaxUsesLimit,
                    onClick = {
                        hasMaxUsesLimit = true
                        if (maxUsesText.isBlank()) maxUsesText = maxOf(usedCount, 20).toString()
                        formError = null
                    },
                    label = { Text("Cantidad máxima") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.White,
                    ),
                )
            }
            if (hasMaxUsesLimit) {
                OutlinedTextField(
                    value = maxUsesText,
                    onValueChange = { raw ->
                        maxUsesText = raw.filter { it.isDigit() }.take(7)
                        formError = null
                    },
                    label = { Text("Máximo de usos globales") },
                    supportingText = if (usedCount > 0) {
                        { Text("Ya acumula $usedCount uso(s); el límite debe ser al menos $usedCount.") }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("coupon_max_uses_input"),
                )
            }

            // Per-user usage cap
            Text("Límite máximo por cliente", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    null to "Sin límite",
                    1 to "Máx. 1 vez",
                    2 to "Máx. 2 veces",
                ).forEach { (cap, label) ->
                    FilterChip(
                        selected = maxUsesPerUser == cap,
                        onClick = { maxUsesPerUser = cap },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                        ),
                        modifier = Modifier.testTag("coupon_per_user_${cap ?: 0}"),
                    )
                }
            }
            if (maxUsesPerUser != null) {
                Text(
                    text = "Requiere asociar un cliente registrado al cobrar en caja (no aplica a Consumidor final).",
                    style = MaterialTheme.typography.bodySmall,
                    color = kobaltColors.cyanHighlight,
                )
            }

            // Expiration date
            Text("Fecha límite de vigencia", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = expiresAtMillis == null,
                    onClick = { expiresAtMillis = null },
                    label = { Text("Sin vencimiento") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.White,
                    ),
                )
                listOf(7, 15, 30).forEach { days ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            expiresAtMillis = computeEndOfDayMillisAfterDays(days)
                        },
                        label = { Text("$days días") },
                    )
                }
                FilterChip(
                    selected = expiresAtMillis != null,
                    onClick = { showDatePicker = true },
                    leadingIcon = { Icon(Icons.Default.CalendarMonth, null, modifier = Modifier.size(16.dp)) },
                    label = {
                        Text(
                            expiresAtMillis?.let { "Vence ${dateFmt.format(Date(it))}" } ?: "Elegir fecha",
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.White,
                    ),
                    modifier = Modifier.testTag("coupon_pick_expiry_chip"),
                )
            }

            formError?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                ) {
                    Text("Cancelar")
                }
                Button(
                    onClick = {
                        val cleanCode = CouponUtils.sanitizeCouponCode(codeText)
                        val pct = percentText.replace(",", ".").toDoubleOrNull()
                        val parsedMax = if (hasMaxUsesLimit) maxUsesText.toIntOrNull() else null
                        val duplicateExists = existingCoupons.any {
                            it.id != existingCoupon?.id && CouponUtils.sanitizeCouponCode(it.code) == cleanCode
                        }

                        when {
                            !CouponUtils.isValidCouponCodeFormat(cleanCode) -> {
                                formError = "Ingresa un código válido (2 a 32 caracteres: A-Z, 0-9, '-' o '_')."
                            }
                            duplicateExists -> {
                                formError = "Ya existe otro cupón con el código $cleanCode."
                            }
                            pct == null || pct <= 0.0 || pct > 100.0 -> {
                                formError = "El porcentaje debe ser mayor a 0% y máximo 100%."
                            }
                            hasMaxUsesLimit && (parsedMax == null || parsedMax < 1 || parsedMax < usedCount) -> {
                                formError = if (usedCount > 0) {
                                    "El límite de usos debe ser al menos $usedCount (usos actuales)."
                                } else {
                                    "Ingresa un límite máximo de usos mayor o igual a 1."
                                }
                            }
                            else -> {
                                formError = null
                                onSave(cleanCode, pct, active, parsedMax, maxUsesPerUser, expiresAtMillis)
                            }
                        }
                    },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(50.dp)
                        .testTag("coupon_save_button"),
                ) {
                    Text(if (isBusy) "Guardando…" else if (isEditing) "Guardar cambios" else "Crear cupón")
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }

    if (showDatePicker) {
        val initialDateMillis = expiresAtMillis ?: computeEndOfDayMillisAfterDays(15)
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMillis ->
                            expiresAtMillis = normalizeUtcPickerDateToLocalEndOfDay(utcMillis)
                        }
                        showDatePicker = false
                    },
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancelar")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

private fun computeEndOfDayMillisAfterDays(days: Int): Long {
    val cal = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, days.coerceAtLeast(0))
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }
    return cal.timeInMillis
}

private fun normalizeUtcPickerDateToLocalEndOfDay(utcMidnightMillis: Long): Long {
    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = utcMidnightMillis
    }
    val localCal = Calendar.getInstance().apply {
        set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
        set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
        set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }
    return localCal.timeInMillis
}
