package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Store
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import com.example.util.StoreResetCategory
import com.example.util.StoreResetLogic

@Composable
fun StoreResetEntryCard(
    onClick: () -> Unit,
    isBusy: Boolean,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.22f),
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
                Text(
                    text = "Zona peligrosa • Solo Dueño",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                text = "Restaura tu tienda desde cero o borra solo Productos, Clientes, Ventas, Apartados, Cupones o Notificaciones. Tu tienda, código QR, moneda, IVA y equipo se conservan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = onClick,
                enabled = !isBusy,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_store_reset_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Reiniciar tienda (total o parcial)")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreResetSheet(
    store: Store,
    counts: Map<StoreResetCategory, Int>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onExportBackup: () -> Unit,
    onConfirmReset: (
        categories: Set<StoreResetCategory>,
        onProgress: (completed: Int, total: Int, label: String) -> Unit,
        onError: (String) -> Unit,
        onSuccess: () -> Unit,
    ) -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selected by remember(counts) { mutableStateOf<Set<StoreResetCategory>>(emptySet()) }
    var showConfirmDialog by remember { mutableStateOf(false) }

    var isResetting by remember { mutableStateOf(false) }
    var progressCompleted by remember { mutableIntStateOf(0) }
    var progressTotal by remember { mutableIntStateOf(0) }
    var progressLabel by remember { mutableStateOf("") }
    var resetError by remember { mutableStateOf<String?>(null) }

    val availableCategories = remember(counts) { StoreResetLogic.nonEmptyCategories(counts) }
    val isFullSelected = remember(selected, counts) { StoreResetLogic.isFullResetSelected(selected, counts) }
    val totalSelectedDocs = remember(selected, counts) { StoreResetLogic.totalSelectedCount(selected, counts) }

    ModalBottomSheet(
        onDismissRequest = { if (!isResetting) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.RestartAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(26.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Reiniciar tienda",
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = ManropeFontFamily),
                    )
                    Text(
                        text = store.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Se conservarán la tienda, el código QR, moneda, tasa, IVA y tu equipo. Solo se borrarán las secciones que selecciones.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
            }

            // Quick full-reset toggle
            OutlinedButton(
                onClick = {
                    selected = if (isFullSelected) emptySet() else availableCategories
                },
                enabled = availableCategories.isNotEmpty() && !isBusy && !isResetting,
                border = BorderStroke(
                    1.dp,
                    if (isFullSelected) MaterialTheme.colorScheme.error else kobaltColors.subtleBorder,
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = if (isFullSelected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("store_reset_toggle_full_button"),
            ) {
                Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    when {
                        availableCategories.isEmpty() -> "La tienda ya está vacía"
                        isFullSelected -> "Quitar selección total"
                        else -> "Formateo total (seleccionar todo)"
                    }
                )
            }

            // Category checklist
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StoreResetCategory.entries.forEach { category ->
                    val count = counts[category] ?: 0
                    val isChecked = category in selected
                    val isEnabled = count > 0 && !isResetting

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = isEnabled) {
                                selected = if (isChecked) selected - category else selected + category
                            }
                            .testTag("store_reset_category_${category.collectionName}"),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isChecked) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (isChecked) MaterialTheme.colorScheme.error.copy(alpha = 0.6f) else kobaltColors.subtleBorder,
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = if (isEnabled) {
                                    { checked ->
                                        selected = if (checked) selected + category else selected - category
                                    }
                                } else null,
                                enabled = isEnabled,
                                colors = CheckboxDefaults.colors(
                                    checkedColor = MaterialTheme.colorScheme.error,
                                    checkmarkColor = Color.White,
                                ),
                            )
                            Icon(
                                imageVector = categoryIcon(category),
                                contentDescription = null,
                                tint = when {
                                    !isEnabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                    isChecked -> MaterialTheme.colorScheme.error
                                    else -> kobaltColors.cyanHighlight
                                },
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = category.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isEnabled) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    },
                                )
                                Text(
                                    text = category.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                        alpha = if (isEnabled) 0.9f else 0.55f,
                                    ),
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (count > 0) {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                } else {
                                    Color.Transparent
                                },
                            ) {
                                Text(
                                    text = "$count",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (count > 0) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Preventive encrypted backup button
            OutlinedButton(
                onClick = onExportBackup,
                enabled = !isBusy && !isResetting,
                border = BorderStroke(1.dp, kobaltColors.cyanHighlight.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = kobaltColors.cyanHighlight),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("store_reset_backup_first_button"),
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Guardar respaldo cifrado antes de borrar")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isResetting,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("store_reset_cancel_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Cancelar")
                }
                Button(
                    onClick = {
                        resetError = null
                        progressCompleted = 0
                        progressTotal = totalSelectedDocs
                        progressLabel = ""
                        showConfirmDialog = true
                    },
                    enabled = selected.isNotEmpty() && totalSelectedDocs > 0 && !isBusy && !isResetting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("store_reset_continue_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Continuar ($totalSelectedDocs)")
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }

    if (showConfirmDialog) {
        ConfirmStoreResetDialog(
            storeName = store.name,
            selected = selected,
            counts = counts,
            isResetting = isResetting,
            progressCompleted = progressCompleted,
            progressTotal = progressTotal,
            progressLabel = progressLabel,
            errorMessage = resetError,
            onDismiss = {
                if (!isResetting) {
                    showConfirmDialog = false
                    resetError = null
                }
            },
            onExecute = {
                isResetting = true
                resetError = null
                progressCompleted = 0
                progressTotal = totalSelectedDocs
                onConfirmReset(
                    selected,
                    { done, total, label ->
                        progressCompleted = done
                        progressTotal = total
                        progressLabel = label
                    },
                    { err ->
                        isResetting = false
                        resetError = err
                    },
                    {
                        isResetting = false
                        showConfirmDialog = false
                        onDismiss()
                    },
                )
            },
        )
    }
}

@Composable
private fun ConfirmStoreResetDialog(
    storeName: String,
    selected: Set<StoreResetCategory>,
    counts: Map<StoreResetCategory, Int>,
    isResetting: Boolean,
    progressCompleted: Int,
    progressTotal: Int,
    progressLabel: String,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onExecute: () -> Unit,
) {
    var keywordInput by remember { mutableStateOf("") }
    var storeNameInput by remember { mutableStateOf("") }

    val summaryLines = remember(selected, counts) {
        StoreResetCategory.entries
            .filter { it in selected && (counts[it] ?: 0) > 0 }
            .joinToString(", ") { "${it.label} (${counts[it] ?: 0})" }
    }
    val canConfirm = StoreResetLogic.isConfirmationValid(
        keywordInput = keywordInput,
        storeNameInput = storeNameInput,
        expectedStoreName = storeName,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(32.dp),
            )
        },
        title = { Text("Confirmar reinicio") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Se eliminarán permanentemente: $summaryLines.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                ) {
                    Text(
                        text = "Esta acción es irreversible y borra los datos en la nube y en este dispositivo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(10.dp),
                    )
                }

                OutlinedTextField(
                    value = keywordInput,
                    onValueChange = { keywordInput = it },
                    enabled = !isResetting,
                    singleLine = true,
                    label = { Text("Escribe ${StoreResetLogic.CONFIRM_KEYWORD}") },
                    placeholder = { Text(StoreResetLogic.CONFIRM_KEYWORD) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("store_reset_keyword_input"),
                )

                OutlinedTextField(
                    value = storeNameInput,
                    onValueChange = { storeNameInput = it },
                    enabled = !isResetting,
                    singleLine = true,
                    label = { Text("Escribe el nombre de la tienda") },
                    placeholder = { Text(storeName) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("store_reset_name_input"),
                )

                if (isResetting) {
                    val fraction = if (progressTotal > 0) {
                        (progressCompleted.toFloat() / progressTotal.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { fraction },
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = if (progressLabel.isNotBlank()) {
                                "Eliminando $progressLabel… ($progressCompleted/$progressTotal)"
                            } else {
                                "Preparando eliminación…"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("store_reset_error"),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onExecute,
                enabled = canConfirm && !isResetting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = Color.White,
                ),
                modifier = Modifier.testTag("store_reset_confirm_execute_button"),
            ) {
                if (isResetting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(if (isResetting) "Reiniciando…" else "Ejecutar reinicio")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isResetting,
                modifier = Modifier.testTag("store_reset_confirm_cancel_button"),
            ) {
                Text("Cancelar")
            }
        },
    )
}

private fun categoryIcon(category: StoreResetCategory): ImageVector = when (category) {
    StoreResetCategory.PRODUCTS -> Icons.Default.Inventory2
    StoreResetCategory.CUSTOMERS -> Icons.Default.People
    StoreResetCategory.SALES -> Icons.AutoMirrored.Filled.ReceiptLong
    StoreResetCategory.LAYAWAYS -> Icons.Default.Schedule
    StoreResetCategory.COUPONS -> Icons.Default.ConfirmationNumber
    StoreResetCategory.NOTIFICATIONS -> Icons.Default.Notifications
}
