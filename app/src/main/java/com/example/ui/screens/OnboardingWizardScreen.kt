package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.CurrencyType
import com.example.data.model.Store
import com.example.ui.components.QrCodeCard
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily

@Composable
fun OnboardingWizardScreen(
    store: Store,
    userDisplayName: String,
    isBusy: Boolean,
    errorMessage: String?,
    prefilledJoinCode: String? = null,
    onSaveStoreConfig: (
        name: String,
        currency: CurrencyType,
        exchangeRate: Double,
        taxRate: Double,
        onDone: () -> Unit,
    ) -> Unit,
    onJoinStoreByCode: (String) -> Unit,
    onOpenQrScannerForJoin: () -> Unit,
    onFinishOnboarding: () -> Unit,
    onClearError: () -> Unit = {},
) {
    val context = LocalContext.current
    val kobaltColors = LocalKobaltColors.current

    var step by remember(prefilledJoinCode) {
        mutableIntStateOf(if (!prefilledJoinCode.isNullOrBlank()) 3 else 0)
    }
    var storeName by remember(store.id) { mutableStateOf(store.name) }
    var selectedCurrency by remember(store.id) {
        mutableStateOf(
            CurrencyType.entries.firstOrNull { it.name == store.primaryCurrency } ?: CurrencyType.USD
        )
    }
    var exchangeRateInput by remember(store.id) { mutableStateOf(store.exchangeRateBsPerUsd.toString()) }
    var taxRateInput by remember(store.id) { mutableStateOf(store.taxRatePercent.toString()) }
    var joinCodeInput by remember(prefilledJoinCode) { mutableStateOf(prefilledJoinCode ?: "") }
    var copiedFeedback by remember { mutableStateOf(false) }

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
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (step > 0) {
                    IconButton(
                        onClick = {
                            onClearError()
                            step = if (step == 3) 0 else step - 1
                        },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás")
                    }
                } else {
                    Spacer(modifier = Modifier.size(48.dp))
                }

                Text(
                    text = if (step == 3) "Unirme a una tienda" else "Configura tu tienda (${step + 1}/3)",
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = ManropeFontFamily),
                    color = MaterialTheme.colorScheme.onBackground,
                )

                TextButton(
                    onClick = onFinishOnboarding,
                    modifier = Modifier.testTag("onboarding_skip_button"),
                ) {
                    Text("Omitir")
                }
            }

            // Progress dots
            if (step < 3) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    repeat(3) { index ->
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (index == step) 32.dp else 14.dp)
                                .background(
                                    color = if (index <= step) kobaltColors.cyanHighlight
                                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                                    shape = CircleShape,
                                )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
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

            when (step) {
                0 -> {
                    // Step 1: Default store auto-created, personalize & set currency/tax
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    modifier = Modifier.size(44.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Storefront, null, tint = kobaltColors.cyanHighlight)
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Hola, $userDisplayName",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Ya creamos tu tienda predeterminada",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = kobaltColors.success,
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = storeName,
                                onValueChange = { storeName = it },
                                label = { Text("Nombre comercial de la tienda") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("onboarding_store_name_input"),
                                shape = RoundedCornerShape(14.dp),
                            )

                            Text(
                                text = "Moneda principal de ventas",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CurrencyType.entries.forEach { currency ->
                                    FilterChip(
                                        selected = selectedCurrency == currency,
                                        onClick = { selectedCurrency = currency },
                                        label = { Text(currency.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = Color.White,
                                        ),
                                        modifier = Modifier.testTag("onboarding_currency_${currency.name.lowercase()}"),
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                OutlinedTextField(
                                    value = exchangeRateInput,
                                    onValueChange = { exchangeRateInput = it },
                                    label = { Text("Tasa Bs / USD") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                )
                                OutlinedTextField(
                                    value = taxRateInput,
                                    onValueChange = { taxRateInput = it },
                                    label = { Text("IVA (%)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                )
                            }

                            Button(
                                onClick = {
                                    val rate = exchangeRateInput.toDoubleOrNull()?.coerceAtLeast(0.01) ?: 45.0
                                    val tax = taxRateInput.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 16.0
                                    onSaveStoreConfig(
                                        storeName.ifBlank { "Mi Tienda kobaltPOS" },
                                        selectedCurrency,
                                        rate,
                                        tax,
                                    ) {
                                        step = 1
                                    }
                                },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("onboarding_step1_continue"),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text("Guardar y continuar")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedButton(
                        onClick = { step = 3 },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("onboarding_go_join_store"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Default.GroupAdd, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ya tengo un ID de tienda para unirme")
                    }
                }

                1 -> {
                    // Step 2: Share Store ID & QR for multi-device collaboration
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Text(
                                text = "Comparte tu tienda",
                                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = ManropeFontFamily),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Otros dispositivos y miembros de tu equipo pueden conectarse escaneando este QR o pegando el ID.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )

                            QrCodeCard(payload = "kobaltpos://join/${store.joinCode}", size = 180.dp)

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, kobaltColors.cyanHighlight.copy(alpha = 0.5f)),
                            ) {
                                Text(
                                    text = store.joinCode,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = ManropeFontFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = kobaltColors.cyanHighlight,
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("ID Tienda kobaltPOS", store.joinCode))
                                        copiedFeedback = true
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("onboarding_copy_id"),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (copiedFeedback) "¡Copiado!" else "Copiar ID")
                                }
                                Button(
                                    onClick = {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                "Únete a ${store.name} en kobaltPOS usando el ID de tienda: ${store.joinCode}"
                                            )
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Compartir ID de tienda"))
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("onboarding_share_id"),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Compartir")
                                }
                            }

                            Button(
                                onClick = { step = 2 },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("onboarding_step2_continue"),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text("Continuar")
                            }
                        }
                    }
                }

                2 -> {
                    // Step 3: Store ready
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Surface(
                                modifier = Modifier.size(72.dp),
                                shape = CircleShape,
                                color = kobaltColors.success.copy(alpha = 0.18f),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = kobaltColors.success,
                                        modifier = Modifier.size(40.dp),
                                    )
                                }
                            }
                            Text(
                                text = "¡Tu tienda está lista!",
                                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = ManropeFontFamily),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${store.name} está sincronizada con respaldo automático AES-256, modo offline y escáner en tiempo real.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )

                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text("ID de Tienda: ${store.joinCode}", style = MaterialTheme.typography.labelLarge)
                                    Text("Moneda: ${store.primaryCurrency} • IVA: ${store.taxRatePercent}%", style = MaterialTheme.typography.bodySmall)
                                }
                            }

                            Button(
                                onClick = onFinishOnboarding,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("onboarding_finish_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            ) {
                                Text("Ir al panel de control")
                            }
                        }
                    }
                }

                else -> {
                    // Step 3: Join existing store
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Text(
                                text = "Conectar a una tienda existente",
                                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = ManropeFontFamily),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Pega el ID de tienda compartido por el administrador (ej. KBL-8225-XK) o escanea su código QR.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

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
                                    .testTag("join_store_code_input"),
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
                                    .testTag("join_store_scan_qr_button"),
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
                                    .height(52.dp)
                                    .testTag("join_store_confirm_button"),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text(if (isBusy) "Conectando…" else "Conectar a tienda")
                            }
                        }
                    }
                }
            }
        }
    }
}
