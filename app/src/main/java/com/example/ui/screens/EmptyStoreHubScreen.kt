package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.CurrencyType
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily

@Composable
fun EmptyStoreHubScreen(
    userDisplayName: String,
    isBusy: Boolean,
    errorMessage: String?,
    prefilledJoinCode: String? = null,
    onCreateStore: (
        name: String,
        currency: CurrencyType,
        exchangeRate: Double,
        taxRate: Double,
    ) -> Unit,
    onJoinStoreByCode: (String) -> Unit,
    onOpenQrScannerForJoin: () -> Unit,
    onSignOut: () -> Unit,
    onClearError: () -> Unit = {},
) {
    val kobaltColors = LocalKobaltColors.current
    var joinCodeInput by remember(prefilledJoinCode) { mutableStateOf(prefilledJoinCode ?: "") }
    var showCreateDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 580.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "kobaltPOS",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = ManropeFontFamily),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                TextButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("empty_store_sign_out_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Cerrar sesión")
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, kobaltColors.subtleBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        modifier = Modifier.size(64.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Storefront,
                                contentDescription = null,
                                tint = kobaltColors.cyanHighlight,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                    Text(
                        text = "Hola, $userDisplayName",
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = ManropeFontFamily),
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "No tienes tiendas activas en este momento. Crea una nueva tienda como dueño o únete a una existente con su ID.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = {
                            onClearError()
                            showCreateDialog = true
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("empty_store_create_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Default.AddBusiness, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Crear nueva tienda")
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, kobaltColors.subtleBorder),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.GroupAdd, contentDescription = null, tint = kobaltColors.cyanHighlight)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Unirme a una tienda",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = ManropeFontFamily),
                        )
                    }
                    OutlinedTextField(
                        value = joinCodeInput,
                        onValueChange = {
                            joinCodeInput = it.uppercase()
                            if (!errorMessage.isNullOrBlank()) onClearError()
                        },
                        label = { Text("ID de Tienda") },
                        placeholder = { Text("KBL-1234-AB") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("empty_store_join_input"),
                        shape = RoundedCornerShape(14.dp),
                    )
                    OutlinedButton(
                        onClick = {
                            onClearError()
                            onOpenQrScannerForJoin()
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("empty_store_scan_qr_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Escanear QR de tienda")
                    }
                    Button(
                        onClick = { onJoinStoreByCode(joinCodeInput) },
                        enabled = !isBusy && joinCodeInput.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("empty_store_join_confirm_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(if (isBusy) "Conectando…" else "Conectar a tienda")
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateStoreDialog(
            isBusy = isBusy,
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, currency, rate, tax ->
                onCreateStore(name, currency, rate, tax)
                showCreateDialog = false
            },
        )
    }
}

@Composable
fun CreateStoreDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (
        name: String,
        currency: CurrencyType,
        exchangeRate: Double,
        taxRate: Double,
    ) -> Unit,
) {
    var nameInput by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf(CurrencyType.USD) }
    var rateInput by remember { mutableStateOf("45.0") }
    var taxInput by remember { mutableStateOf("16.0") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Crear nueva tienda") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Nombre de la tienda") },
                    placeholder = { Text("Ej. Sucursal Centro") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_store_name_input"),
                    shape = RoundedCornerShape(12.dp),
                )
                Text("Moneda principal", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CurrencyType.entries.forEach { c ->
                        FilterChip(
                            selected = currency == c,
                            onClick = { currency = c },
                            label = { Text(c.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rateInput,
                        onValueChange = { rateInput = it },
                        label = { Text("Tasa Bs/USD") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    )
                    OutlinedTextField(
                        value = taxInput,
                        onValueChange = { taxInput = it },
                        label = { Text("IVA (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val rate = rateInput.toDoubleOrNull()?.coerceAtLeast(0.01) ?: 45.0
                    val tax = taxInput.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 16.0
                    onConfirm(nameInput.trim(), currency, rate, tax)
                },
                enabled = !isBusy && nameInput.trim().isNotBlank(),
                modifier = Modifier.testTag("create_store_confirm_button"),
            ) {
                Text(if (isBusy) "Creando…" else "Crear tienda")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        },
    )
}
