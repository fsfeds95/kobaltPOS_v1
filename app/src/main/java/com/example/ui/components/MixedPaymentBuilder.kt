package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CurrencyType
import com.example.data.model.PaymentMethodType
import com.example.data.model.PaymentSplit
import com.example.data.model.Store
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import com.example.util.CommercialCalculations
import java.util.Locale
import java.util.UUID

data class PaymentSplitDraft(
    val id: String = UUID.randomUUID().toString(),
    val method: PaymentMethodType = PaymentMethodType.CASH,
    val currency: CurrencyType = CurrencyType.USD,
    val amountText: String = "",
    val referenceText: String = "",
) {
    fun toPaymentSplit(exchangeRateBsPerUsd: Double): PaymentSplit? {
        val raw = amountText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        if (raw <= 0.0) return null
        val amountUsd = CommercialCalculations.toBaseUsd(
            amountInCurrency = raw,
            currency = currency,
            exchangeRateBsPerUsd = exchangeRateBsPerUsd,
        )
        return PaymentSplit(
            method = method.name,
            currency = currency.name,
            originalAmount = raw,
            amountUsd = amountUsd,
            reference = referenceText.trim().takeIf { it.isNotBlank() },
        )
    }
}

@Composable
fun MixedPaymentBuilder(
    store: Store,
    targetTotalUsd: Double,
    drafts: List<PaymentSplitDraft>,
    isLayawayDeposit: Boolean,
    onDraftsChange: (List<PaymentSplitDraft>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val kobaltColors = LocalKobaltColors.current
    val resolvedSplits = drafts.mapNotNull { it.toPaymentSplit(store.exchangeRateBsPerUsd) }
    val eval = CommercialCalculations.evaluateMixedPayments(resolvedSplits, targetTotalUsd)
    val progress = if (targetTotalUsd > 0.0) (eval.totalPaidUsd / targetTotalUsd).toFloat().coerceIn(0f, 1f) else 0f
    val hasCash = resolvedSplits.any { it.method == PaymentMethodType.CASH.name }
    val nonCashOverpaid = eval.changeUsd > 0.005 && !hasCash

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, kobaltColors.subtleBorder),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isLayawayDeposit) "Abono combinado" else "Pagos mixtos",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = ManropeFontFamily),
                )
                Text(
                    text = "Cubierto: ${formatDualMoney(eval.totalPaidUsd, store)}",
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = if (eval.isCoveredForSale || (isLayawayDeposit && eval.isValidForLayawayDeposit)) {
                        kobaltColors.success
                    } else {
                        kobaltColors.cyanHighlight
                    },
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = if (eval.isCoveredForSale) kobaltColors.success else kobaltColors.cyanHighlight,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            )

            drafts.forEachIndexed { index, draft ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Pago #${index + 1}",
                                style = MaterialTheme.typography.labelLarge,
                                color = kobaltColors.cyanHighlight,
                            )
                            if (drafts.size > 1) {
                                IconButton(
                                    onClick = {
                                        onDraftsChange(drafts.filterNot { it.id == draft.id })
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Quitar forma de pago",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }

                        // Method selector (Cash, Card, Mobile Pay)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(
                                PaymentMethodType.CASH,
                                PaymentMethodType.CARD,
                                PaymentMethodType.MOBILE_PAY,
                            ).forEach { m ->
                                FilterChip(
                                    selected = draft.method == m,
                                    onClick = {
                                        onDraftsChange(
                                            drafts.map { if (it.id == draft.id) it.copy(method = m) else it }
                                        )
                                    },
                                    label = { Text(m.label, maxLines = 1) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = Color.White,
                                    ),
                                )
                            }
                        }

                        // Currency & Amount row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    CurrencyType.entries.forEach { cur ->
                                        FilterChip(
                                            selected = draft.currency == cur,
                                            onClick = {
                                                onDraftsChange(
                                                    drafts.map { if (it.id == draft.id) it.copy(currency = cur) else it }
                                                )
                                            },
                                            label = { Text(if (cur == CurrencyType.USD) "USD" else "Bs") },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = kobaltColors.cyanHighlight,
                                                selectedLabelColor = Color(0xFF00242A),
                                            ),
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = draft.amountText,
                                onValueChange = { input ->
                                    onDraftsChange(
                                        drafts.map { if (it.id == draft.id) it.copy(amountText = input) else it }
                                    )
                                },
                                label = { Text("Monto (${draft.currency.symbol.trim()})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mixed_split_amount_$index"),
                                shape = RoundedCornerShape(12.dp),
                            )
                        }

                        // Fill remaining shortcut when there's remaining balance
                        if (eval.remainingUsd > 0.01 && !isLayawayDeposit) {
                            val remInDraftCur = CommercialCalculations.fromBaseUsd(
                                eval.remainingUsd,
                                draft.currency,
                                store.exchangeRateBsPerUsd,
                            )
                            val curAmount = draft.amountText.replace(",", ".").toDoubleOrNull() ?: 0.0
                            val targetForThisRow = curAmount + remInDraftCur
                            Surface(
                                onClick = {
                                    onDraftsChange(
                                        drafts.map {
                                            if (it.id == draft.id) {
                                                it.copy(amountText = "%.2f".format(Locale.US, targetForThisRow))
                                            } else it
                                        }
                                    )
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            ) {
                                Text(
                                    text = "Completar restante (+${draft.currency.symbol}${"%.2f".format(Locale.US, remInDraftCur)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = kobaltColors.cyanHighlight,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }

                        if (draft.method != PaymentMethodType.CASH) {
                            OutlinedTextField(
                                value = draft.referenceText,
                                onValueChange = { input ->
                                    onDraftsChange(
                                        drafts.map { if (it.id == draft.id) it.copy(referenceText = input) else it }
                                    )
                                },
                                label = { Text("Referencia / últimos 4 dígitos (opcional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                            )
                        }
                    }
                }
            }

            if (drafts.size < 6) {
                OutlinedButton(
                    onClick = {
                        val defaultCurrency = if (store.primaryCurrency == CurrencyType.BS.name) {
                            CurrencyType.BS
                        } else {
                            CurrencyType.USD
                        }
                        onDraftsChange(
                            drafts + PaymentSplitDraft(
                                method = PaymentMethodType.MOBILE_PAY,
                                currency = defaultCurrency,
                            )
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("mixed_add_split_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Agregar otra forma de pago")
                }
            }

            // Live status row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    eval.remainingUsd > 0.005 -> {
                        Text(
                            text = if (isLayawayDeposit) "Saldo restante del apartado:" else "Falta por cubrir:",
                            style = MaterialTheme.typography.bodySmall,
                            color = kobaltColors.warning,
                        )
                        Text(
                            text = formatDualMoney(eval.remainingUsd, store),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = kobaltColors.warning,
                        )
                    }
                    eval.changeUsd > 0.005 -> {
                        Text(
                            text = if (nonCashOverpaid) "Excedente sin efectivo:" else "Vuelto / Cambio:",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (nonCashOverpaid) MaterialTheme.colorScheme.error else kobaltColors.success,
                        )
                        Text(
                            text = formatDualMoney(eval.changeUsd, store),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = if (nonCashOverpaid) MaterialTheme.colorScheme.error else kobaltColors.success,
                        )
                    }
                    else -> {
                        Text("Monto exacto cubierto", style = MaterialTheme.typography.bodySmall, color = kobaltColors.success)
                        Text("Listo", style = MaterialTheme.typography.labelLarge, color = kobaltColors.success)
                    }
                }
            }

            if (nonCashOverpaid && !isLayawayDeposit) {
                Text(
                    text = "Solo se permite vuelto cuando al menos una forma de pago es Efectivo.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
