package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Customer
import com.example.data.model.Sale
import com.example.data.model.SaleStatusType
import com.example.data.model.Store
import com.example.ui.components.formatDualMoney
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerDetailSheet(
    customer: Customer,
    sales: List<Sale>,
    store: Store,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenReceipt: (saleId: String) -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy • HH:mm", Locale.forLanguageTag("es-ES")) }
    val shortDateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("es-ES")) }
    val initials = remember(customer.name) { CustomerDirectoryLogic.initialsFor(customer.name) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier.size(52.dp),
                    shape = CircleShape,
                    color = if (customer.vip) {
                        kobaltColors.cyanHighlight.copy(alpha = 0.2f)
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (customer.vip) kobaltColors.cyanHighlight else Color.White,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = customer.name,
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = ManropeFontFamily),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (customer.vip) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = kobaltColors.cyanHighlight.copy(alpha = 0.2f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = kobaltColors.cyanHighlight,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = "VIP",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = kobaltColors.cyanHighlight,
                                    )
                                }
                            }
                        }
                    }
                    customer.lastPurchaseAt?.toDate()?.let { date ->
                        Text(
                            text = "Última compra: ${shortDateFmt.format(date)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Stats card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, kobaltColors.subtleBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Total comprado",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = formatDualMoney(customer.totalSpent, store),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = kobaltColors.cyanHighlight,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Compras",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${customer.purchasesCount}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }

            // Contact & details
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, kobaltColors.subtleBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Información del cliente",
                        style = MaterialTheme.typography.labelMedium,
                        color = kobaltColors.cyanHighlight,
                    )
                    CustomerInfoRow(Icons.Default.Phone, "Teléfono", customer.phone)
                    CustomerInfoRow(Icons.Default.Email, "Correo", customer.email)
                    CustomerInfoRow(Icons.Default.Badge, "Cédula / RIF / ID", customer.taxId)
                    CustomerInfoRow(Icons.Default.LocationOn, "Dirección", customer.address)
                    CustomerInfoRow(Icons.AutoMirrored.Filled.Notes, "Notas", customer.notes)
                }
            }

            // Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onEdit,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("customer_detail_edit_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Editar")
                }
                OutlinedButton(
                    onClick = onDelete,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("customer_detail_delete_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Eliminar")
                }
            }

            HorizontalDivider(color = kobaltColors.subtleBorder)

            // Purchase history
            Text(
                text = "Historial de compras (${sales.size})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )

            if (sales.isEmpty()) {
                Text(
                    text = "Este cliente todavía no tiene ventas registradas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    sales.forEach { sale ->
                        val isVoided = sale.status == SaleStatusType.VOIDED.name
                        val dateLabel = sale.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Fecha reciente"
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenReceipt(sale.id) }
                                .testTag("customer_sale_item_${sale.id}"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            ),
                            border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                    contentDescription = null,
                                    tint = if (isVoided) MaterialTheme.colorScheme.error else kobaltColors.cyanHighlight,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = "Folio #${sale.folioNumber}",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (isVoided) {
                                                MaterialTheme.colorScheme.error.copy(alpha = 0.18f)
                                            } else {
                                                kobaltColors.cyanHighlight.copy(alpha = 0.18f)
                                            },
                                        ) {
                                            Text(
                                                text = if (isVoided) "Anulada" else "Completada",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isVoided) MaterialTheme.colorScheme.error else kobaltColors.cyanHighlight,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = "$dateLabel • ${formatDualMoney(sale.totalAmount, store)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Ver recibo #${sale.folioNumber}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CustomerInfoRow(
    icon: ImageVector,
    label: String,
    value: String?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value?.takeIf { it.isNotBlank() } ?: "No registrado",
                style = MaterialTheme.typography.bodyMedium,
                color = if (value.isNullOrBlank()) {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerFormSheet(
    initialCustomer: Customer?,
    isBusy: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        phone: String?,
        email: String?,
        taxId: String?,
        address: String?,
        notes: String?,
        vip: Boolean,
    ) -> Unit,
) {
    val isEditing = initialCustomer != null
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(initialCustomer) { mutableStateOf(initialCustomer?.name.orEmpty()) }
    var phone by remember(initialCustomer) { mutableStateOf(initialCustomer?.phone.orEmpty()) }
    var email by remember(initialCustomer) { mutableStateOf(initialCustomer?.email.orEmpty()) }
    var taxId by remember(initialCustomer) { mutableStateOf(initialCustomer?.taxId.orEmpty()) }
    var address by remember(initialCustomer) { mutableStateOf(initialCustomer?.address.orEmpty()) }
    var notes by remember(initialCustomer) { mutableStateOf(initialCustomer?.notes.orEmpty()) }
    var vip by remember(initialCustomer) { mutableStateOf(initialCustomer?.vip ?: false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
            Text(
                text = if (isEditing) "Editar cliente" else "Nuevo cliente",
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = ManropeFontFamily),
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(CustomerDirectoryLogic.MAX_NAME_LENGTH) },
                label = { Text("Nombre completo *") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_form_name_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.take(CustomerDirectoryLogic.MAX_PHONE_LENGTH) },
                    label = { Text("Teléfono") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("customer_form_phone_input"),
                )
                OutlinedTextField(
                    value = taxId,
                    onValueChange = { taxId = it.take(CustomerDirectoryLogic.MAX_TAX_ID_LENGTH) },
                    label = { Text("Cédula / RIF / ID") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("customer_form_tax_id_input"),
                )
            }

            OutlinedTextField(
                value = email,
                onValueChange = { email = it.take(CustomerDirectoryLogic.MAX_EMAIL_LENGTH) },
                label = { Text("Correo electrónico") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_form_email_input"),
            )

            OutlinedTextField(
                value = address,
                onValueChange = { address = it.take(CustomerDirectoryLogic.MAX_ADDRESS_LENGTH) },
                label = { Text("Dirección") },
                minLines = 2,
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                supportingText = { Text("${address.length}/${CustomerDirectoryLogic.MAX_ADDRESS_LENGTH}") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_form_address_input"),
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it.take(CustomerDirectoryLogic.MAX_NOTES_LENGTH) },
                label = { Text("Notas") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                supportingText = { Text("${notes.length}/${CustomerDirectoryLogic.MAX_NOTES_LENGTH}") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_form_notes_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Cliente VIP", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Destaca al cliente en el directorio y selector",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = vip,
                    onCheckedChange = { vip = it },
                    modifier = Modifier.testTag("customer_form_vip_switch"),
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("customer_form_error"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("customer_form_cancel_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Cancelar")
                }
                Button(
                    onClick = {
                        onSave(
                            name.trim(),
                            phone.trim().takeIf { it.isNotBlank() },
                            email.trim().takeIf { it.isNotBlank() },
                            taxId.trim().takeIf { it.isNotBlank() },
                            address.trim().takeIf { it.isNotBlank() },
                            notes.trim().takeIf { it.isNotBlank() },
                            vip,
                        )
                    },
                    enabled = !isBusy && name.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("customer_form_save_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(if (isEditing) "Guardar cambios" else "Registrar")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
