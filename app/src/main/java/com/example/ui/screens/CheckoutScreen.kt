package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CartItem
import com.example.data.model.Coupon
import com.example.data.model.CurrencyType
import com.example.data.model.Customer
import com.example.data.model.DiscountType
import com.example.data.model.PaymentMethodType
import com.example.data.model.PaymentSplit
import com.example.data.model.Store
import com.example.ui.components.KobaltTopBar
import com.example.ui.components.MixedPaymentBuilder
import com.example.ui.components.OfferDiscountBadge
import com.example.ui.components.PaymentSplitDraft
import com.example.ui.components.formatDualMoney
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import com.example.util.CommercialCalculations
import com.example.util.CouponUtils
import java.util.Locale
import kotlin.math.roundToInt

private enum class CheckoutOperationMode(val label: String) {
    DIRECT_SALE("Venta directa"),
    LAYAWAY("Apartar con abono"),
}

@Composable
fun CheckoutScreen(
    store: Store,
    cartItems: List<CartItem>,
    customers: List<Customer>,
    selectedCustomer: Customer?,
    subtotalUsd: Double,
    taxUsd: Double,
    productDiscountSavingsUsd: Double = 0.0,
    discountedItemsCount: Int = 0,
    eligibleItemsCount: Int = cartItems.sumOf { if (it.hasProductDiscount) 0 else it.quantity },
    discountType: DiscountType = DiscountType.FIXED,
    discountInputValue: Double = 0.0,
    discountUsd: Double,
    totalUsd: Double,
    appliedCoupon: Coupon? = null,
    couponError: String? = null,
    couponNotice: String? = null,
    isOwnerOrAdmin: Boolean = false,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSelectCustomer: (Customer?) -> Unit,
    onCreateCustomer: (String, String?, String?, String?, Boolean) -> Unit,
    onSetDiscount: (DiscountType, Double) -> Unit,
    onApplyCoupon: (String) -> Unit = {},
    onClearCoupon: () -> Unit = {},
    onConfirmPayment: (
        method: PaymentMethodType,
        amountTenderedStoreCurrency: Double,
        reference: String?,
        paymentSplits: List<PaymentSplit>,
    ) -> Unit,
    onCreateLayaway: (
        method: PaymentMethodType,
        initialAmountStoreCurrency: Double,
        reference: String?,
        paymentSplits: List<PaymentSplit>,
        dueDateMillis: Long?,
    ) -> Unit = { _, _, _, _, _ -> },
    onManageCustomers: (() -> Unit)? = null,
) {
    val kobaltColors = LocalKobaltColors.current
    val storeCurrency = if (store.primaryCurrency == CurrencyType.BS.name) CurrencyType.BS else CurrencyType.USD
    val isBs = storeCurrency == CurrencyType.BS
    val totalInStoreCurrency = CommercialCalculations.fromBaseUsd(totalUsd, storeCurrency, store.exchangeRateBsPerUsd)
    val allItemsHaveProductDiscount = discountedItemsCount > 0 && eligibleItemsCount == 0
    val hasMixedDiscountEligibility = discountedItemsCount > 0 && eligibleItemsCount > 0

    var operationMode by remember(isOwnerOrAdmin) { mutableStateOf(CheckoutOperationMode.DIRECT_SALE) }
    var selectedMethod by remember { mutableStateOf(PaymentMethodType.CASH) }
    var tenderedText by remember(totalInStoreCurrency, operationMode) {
        mutableStateOf(
            if (operationMode == CheckoutOperationMode.LAYAWAY) {
                "%.2f".format(Locale.US, totalInStoreCurrency * 0.30)
            } else {
                "%.2f".format(Locale.US, totalInStoreCurrency)
            }
        )
    }
    var referenceText by remember { mutableStateOf("") }
    var couponCodeText by remember(appliedCoupon?.id) {
        mutableStateOf(appliedCoupon?.code ?: "")
    }
    var discountText by remember(discountType, appliedCoupon?.id) {
        mutableStateOf(
            if (appliedCoupon == null && discountInputValue > 0.0) {
                if (discountType == DiscountType.PERCENT) discountInputValue.toInt().toString()
                else "%.2f".format(Locale.US, discountInputValue)
            } else ""
        )
    }
    var dueDays by remember { mutableStateOf<Int?>(15) }
    var mixedDrafts by remember(totalUsd) {
        mutableStateOf(
            listOf(
                PaymentSplitDraft(
                    method = PaymentMethodType.CASH,
                    currency = CurrencyType.USD,
                    amountText = "",
                ),
                PaymentSplitDraft(
                    method = PaymentMethodType.MOBILE_PAY,
                    currency = CurrencyType.BS,
                    amountText = "",
                ),
            )
        )
    }
    var showCustomerSheet by remember { mutableStateOf(false) }

    val tenderedAmount = tenderedText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val changeInStoreCurrency = (tenderedAmount - totalInStoreCurrency).coerceAtLeast(0.0)
    val currencySym = if (isBs) "Bs " else "$"

    val resolvedSplits = remember(mixedDrafts, store.exchangeRateBsPerUsd) {
        mixedDrafts.mapNotNull { it.toPaymentSplit(store.exchangeRateBsPerUsd) }
    }
    val mixedEval = remember(resolvedSplits, totalUsd) {
        CommercialCalculations.evaluateMixedPayments(resolvedSplits, totalUsd)
    }

    val singleAmountUsd = CommercialCalculations.toBaseUsd(tenderedAmount, storeCurrency, store.exchangeRateBsPerUsd)
    val layawayDepositUsd = if (selectedMethod == PaymentMethodType.MIXED) mixedEval.totalPaidUsd else singleAmountUsd
    val layawayRemainingUsd = (totalUsd - layawayDepositUsd).coerceAtLeast(0.0)
    val hasRegisteredCustomer = selectedCustomer != null && selectedCustomer.id.isNotBlank() && selectedCustomer.id != "consumidor_final"

    val isActionEnabled = when {
        isBusy || cartItems.isEmpty() -> false
        operationMode == CheckoutOperationMode.LAYAWAY -> {
            hasRegisteredCustomer && layawayDepositUsd > 0.005 && layawayDepositUsd < totalUsd - 0.005
        }
        selectedMethod == PaymentMethodType.MIXED -> mixedEval.isCoveredForSale
        selectedMethod == PaymentMethodType.CASH -> tenderedAmount + 0.01 >= totalInStoreCurrency
        else -> true
    }

    Column(modifier = Modifier.fillMaxSize()) {
        KobaltTopBar(
            storeName = store.name,
            unreadNotifications = 0,
            onNotificationsClick = {},
            titleOverride = "Cobrar ${formatDualMoney(totalUsd, store)}",
            onBackClick = onBack,
            trailingAction = {},
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Customer assignment card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showCustomerSheet = true }
                    .testTag("checkout_customer_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, kobaltColors.cyanHighlight.copy(alpha = 0.45f)),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Person, null, tint = kobaltColors.cyanHighlight)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Comprador", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = selectedCustomer?.name ?: "Consumidor final",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        selectedCustomer?.phone?.takeIf { it.isNotBlank() }?.let { ph ->
                            Text(ph, style = MaterialTheme.typography.labelSmall, color = kobaltColors.cyanHighlight)
                        }
                    }
                    Text("Elegir / Nuevo", style = MaterialTheme.typography.labelMedium, color = kobaltColors.cyanHighlight)
                }
            }

            // Summary + Discounts Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, kobaltColors.subtleBorder),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Resumen (${cartItems.sumOf { it.quantity }} uds)", style = MaterialTheme.typography.titleSmall)
                    cartItems.forEach { ci ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "${ci.quantity}x ${ci.product.name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f, fill = false),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (ci.hasProductDiscount) {
                                    OfferDiscountBadge(label = "-${ci.productDiscountPercent.roundToInt()}%")
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (ci.hasProductDiscount) {
                                    Text(
                                        text = formatDualMoney(ci.originalUnitPriceExclTax * ci.quantity, store),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            textDecoration = TextDecoration.LineThrough,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = formatDualMoney(ci.unitPriceExclTax * ci.quantity, store),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = kobaltColors.subtleBorder)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Subtotal sin IVA", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatDualMoney(subtotalUsd, store), style = MaterialTheme.typography.bodySmall)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("IVA (${store.taxRatePercent.toInt()}%)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatDualMoney(taxUsd, store), style = MaterialTheme.typography.bodySmall)
                    }
                    if (productDiscountSavingsUsd > 0.0) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Ahorro ofertas en productos", style = MaterialTheme.typography.bodySmall, color = kobaltColors.warning)
                            Text(
                                text = "-${formatDualMoney(productDiscountSavingsUsd, store)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = kobaltColors.warning,
                            )
                        }
                    }

                    // Coupon redemption section (available to all roles: Owner, Admin, Cashier)
                    HorizontalDivider(color = kobaltColors.subtleBorder)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Cupón de descuento", style = MaterialTheme.typography.labelLarge)
                        if (appliedCoupon != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = kobaltColors.success.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, kobaltColors.success.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("checkout_applied_coupon_banner"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Cupón ${appliedCoupon.code} (-${CouponUtils.formatPercentLabel(appliedCoupon.discountPercent)})",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = kobaltColors.success,
                                        )
                                        Text(
                                            text = "Aplicado a artículos sin oferta previa",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            couponCodeText = ""
                                            onClearCoupon()
                                        },
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .height(40.dp)
                                            .testTag("checkout_clear_coupon_button"),
                                    ) {
                                        Text("Quitar")
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = couponCodeText,
                                    enabled = !isBusy && !allItemsHaveProductDiscount,
                                    onValueChange = { raw ->
                                        couponCodeText = CouponUtils.sanitizeCouponCode(raw)
                                    },
                                    placeholder = { Text("Ej. VERANO20") },
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("checkout_coupon_input"),
                                )
                                Button(
                                    onClick = { onApplyCoupon(couponCodeText) },
                                    enabled = !isBusy && !allItemsHaveProductDiscount && couponCodeText.isNotBlank(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(52.dp)
                                        .testTag("checkout_apply_coupon_button"),
                                ) {
                                    Text("Aplicar")
                                }
                            }
                        }

                        couponNotice?.takeIf { it.isNotBlank() }?.let { notice ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("checkout_coupon_notice"),
                            ) {
                                Text(
                                    text = notice,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = kobaltColors.cyanHighlight,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }

                        couponError?.takeIf { it.isNotBlank() }?.let { err ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("checkout_coupon_error"),
                            ) {
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                    }

                    if (isOwnerOrAdmin) {
                        val manualControlsEnabled = !allItemsHaveProductDiscount && appliedCoupon == null
                        HorizontalDivider(color = kobaltColors.subtleBorder)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.LocalOffer, null, tint = kobaltColors.cyanHighlight, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Descuento adicional en caja", style = MaterialTheme.typography.labelLarge)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                DiscountType.entries.forEach { dType ->
                                    FilterChip(
                                        selected = appliedCoupon == null && discountType == dType,
                                        enabled = manualControlsEnabled,
                                        onClick = {
                                            discountText = ""
                                            onSetDiscount(dType, 0.0)
                                        },
                                        label = {
                                            Text(if (dType == DiscountType.PERCENT) "%" else store.primaryCurrency)
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = Color.White,
                                        ),
                                        modifier = Modifier.testTag("discount_type_${dType.name.lowercase()}"),
                                    )
                                }
                            }
                        }

                        if (appliedCoupon != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("checkout_coupon_blocks_manual_notice"),
                            ) {
                                Text(
                                    text = "Cupón ${appliedCoupon.code} activo: no se combina con descuento manual en caja. Quita el cupón si deseas aplicar otro descuento.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        } else if (allItemsHaveProductDiscount) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = kobaltColors.warning.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, kobaltColors.warning.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("checkout_no_double_discount_notice"),
                            ) {
                                Text(
                                    text = "Todos los artículos ya tienen descuento de producto. No se aplica descuento extra en caja.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = kobaltColors.warning,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        } else if (hasMixedDiscountEligibility) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("checkout_partial_discount_notice"),
                            ) {
                                Text(
                                    text = "Este descuento solo aplica a los $eligibleItemsCount artículo(s) sin oferta de producto.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }

                        OutlinedTextField(
                            value = discountText,
                            enabled = manualControlsEnabled,
                            onValueChange = { raw ->
                                discountText = raw
                                val parsed = raw.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                                onSetDiscount(discountType, parsed)
                            },
                            label = {
                                Text(
                                    if (discountType == DiscountType.PERCENT) "Porcentaje de descuento (%)"
                                    else "Monto de descuento (${store.primaryCurrency})"
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("checkout_discount_input"),
                            shape = RoundedCornerShape(12.dp),
                        )

                        if (discountType == DiscountType.PERCENT && appliedCoupon == null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0, 5, 10, 15, 20).forEach { pct ->
                                    Surface(
                                        onClick = {
                                            if (manualControlsEnabled) {
                                                discountText = if (pct == 0) "" else pct.toString()
                                                onSetDiscount(DiscountType.PERCENT, pct.toDouble())
                                            }
                                        },
                                        enabled = manualControlsEnabled,
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (discountInputValue.toInt() == pct && pct > 0 && manualControlsEnabled) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                    ) {
                                        Text(
                                            text = if (pct == 0) "Quitar" else "$pct%",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = when {
                                                !manualControlsEnabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                                discountInputValue.toInt() == pct && pct > 0 -> Color.White
                                                else -> MaterialTheme.colorScheme.onSurface
                                            },
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (discountUsd > 0.0) {
                        val discountLabel = if (appliedCoupon != null) {
                            "Descuento (Cupón ${appliedCoupon.code} • ${CouponUtils.formatPercentLabel(appliedCoupon.discountPercent)})"
                        } else {
                            "Descuento extra en caja"
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(discountLabel, style = MaterialTheme.typography.bodySmall, color = kobaltColors.success)
                            Text(
                                text = "-${formatDualMoney(discountUsd, store)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = kobaltColors.success,
                            )
                        }
                    }

                    HorizontalDivider(color = kobaltColors.subtleBorder)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Total a pagar", style = MaterialTheme.typography.titleMedium)
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatDualMoney(totalUsd, store),
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = ManropeFontFamily,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = kobaltColors.cyanHighlight,
                            )
                            val altText = if (isBs) {
                                "Equiv. $${"%.2f".format(Locale.US, totalUsd)} USD"
                            } else {
                                "Equiv. Bs ${"%,.2f".format(Locale.US, totalUsd * store.exchangeRateBsPerUsd)}"
                            }
                            Text(altText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // Operation Mode Toggle (Owner / Admin can choose Venta vs Apartado)
            if (isOwnerOrAdmin) {
                Text("Modalidad de cobro", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CheckoutOperationMode.entries.forEach { mode ->
                        FilterChip(
                            selected = operationMode == mode,
                            onClick = { operationMode = mode },
                            leadingIcon = {
                                Icon(
                                    if (mode == CheckoutOperationMode.LAYAWAY) Icons.Default.BookmarkAdded else Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = { Text(mode.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = Color.White,
                                selectedLeadingIconColor = kobaltColors.cyanHighlight,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("checkout_mode_${mode.name.lowercase()}"),
                        )
                    }
                }
            }

            if (operationMode == CheckoutOperationMode.LAYAWAY && isOwnerOrAdmin) {
                if (!hasRegisteredCustomer) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = kobaltColors.warning.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, kobaltColors.warning.copy(alpha = 0.5f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Para apartar mercancía debes asociar un cliente registrado.",
                                style = MaterialTheme.typography.bodySmall,
                                color = kobaltColors.warning,
                            )
                            OutlinedButton(
                                onClick = { showCustomerSheet = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text("Seleccionar o crear cliente")
                            }
                        }
                    }
                }

                // Due date selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        null to "Sin vencimiento",
                        7 to "Vence 7 días",
                        15 to "Vence 15 días",
                        30 to "Vence 30 días",
                    ).forEach { (days, label) ->
                        FilterChip(
                            selected = dueDays == days,
                            onClick = { dueDays = days },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }
                }
            }

            // Payment Method selector
            Text("Método de pago", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PaymentMethodType.entries.forEach { method ->
                    val icon = when (method) {
                        PaymentMethodType.CASH -> Icons.Default.Payments
                        PaymentMethodType.CARD -> Icons.Default.CreditCard
                        PaymentMethodType.MOBILE_PAY -> Icons.Default.PhoneAndroid
                        PaymentMethodType.MIXED -> Icons.Default.AccountBalanceWallet
                    }
                    FilterChip(
                        selected = selectedMethod == method,
                        onClick = { selectedMethod = method },
                        leadingIcon = { Icon(icon, null, modifier = Modifier.size(16.dp)) },
                        label = { Text(method.label, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = kobaltColors.cyanHighlight,
                        ),
                        modifier = Modifier.testTag("checkout_method_${method.name.lowercase()}"),
                    )
                }
            }

            when {
                selectedMethod == PaymentMethodType.MIXED -> {
                    MixedPaymentBuilder(
                        store = store,
                        targetTotalUsd = totalUsd,
                        drafts = mixedDrafts,
                        isLayawayDeposit = operationMode == CheckoutOperationMode.LAYAWAY,
                        onDraftsChange = { mixedDrafts = it },
                    )
                }

                operationMode == CheckoutOperationMode.LAYAWAY -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = tenderedText,
                                onValueChange = { tenderedText = it },
                                label = { Text("Abono inicial (${store.primaryCurrency})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("checkout_layaway_deposit_input"),
                                shape = RoundedCornerShape(14.dp),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(25, 30, 50).forEach { pct ->
                                    val amt = totalInStoreCurrency * (pct / 100.0)
                                    Surface(
                                        onClick = { tenderedText = "%.2f".format(Locale.US, amt) },
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    ) {
                                        Text(
                                            text = "$pct%",
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        )
                                    }
                                }
                            }
                            if (selectedMethod != PaymentMethodType.CASH) {
                                OutlinedTextField(
                                    value = referenceText,
                                    onValueChange = { referenceText = it },
                                    label = { Text("Referencia / últimos 4 dígitos") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Saldo pendiente al apartar:", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = formatDualMoney(layawayRemainingUsd, store),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = ManropeFontFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = kobaltColors.warning,
                                )
                            }
                            if (layawayDepositUsd >= totalUsd - 0.005) {
                                Text(
                                    text = "El abono cubre el 100% del total; usa 'Venta directa' para cobrarlo completo.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }

                selectedMethod == PaymentMethodType.CASH -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = tenderedText,
                                onValueChange = { tenderedText = it },
                                label = { Text("Monto recibido (${store.primaryCurrency})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("checkout_tendered_input"),
                                shape = RoundedCornerShape(14.dp),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    "Exacto" to totalInStoreCurrency,
                                    "+10" to (totalInStoreCurrency + 10.0),
                                    "+20" to (totalInStoreCurrency + 20.0),
                                    "+50" to (totalInStoreCurrency + 50.0),
                                ).forEach { (label, amount) ->
                                    Surface(
                                        onClick = { tenderedText = "%.2f".format(Locale.US, amount) },
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Vuelto / Cambio:", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "$currencySym${"%,.2f".format(Locale.US, changeInStoreCurrency)}",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = ManropeFontFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = kobaltColors.success,
                                )
                            }
                        }
                    }
                }

                else -> {
                    OutlinedTextField(
                        value = referenceText,
                        onValueChange = { referenceText = it },
                        label = { Text("Referencia / últimos 4 dígitos") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                }
            }

            Button(
                onClick = {
                    val cleanRef = referenceText.trim().takeIf { it.isNotBlank() }
                    val splitsToSend = if (selectedMethod == PaymentMethodType.MIXED) resolvedSplits else emptyList()
                    if (operationMode == CheckoutOperationMode.LAYAWAY && isOwnerOrAdmin) {
                        val dueMillis = dueDays?.let { d -> System.currentTimeMillis() + d * 86_400_000L }
                        onCreateLayaway(
                            selectedMethod,
                            tenderedAmount,
                            cleanRef,
                            splitsToSend,
                            dueMillis,
                        )
                    } else {
                        onConfirmPayment(
                            selectedMethod,
                            tenderedAmount,
                            cleanRef,
                            splitsToSend,
                        )
                    }
                },
                enabled = isActionEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("checkout_confirm_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) {
                Icon(
                    if (operationMode == CheckoutOperationMode.LAYAWAY) Icons.Default.BookmarkAdded else Icons.Default.CheckCircle,
                    null,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    when {
                        isBusy && operationMode == CheckoutOperationMode.LAYAWAY -> "Creando apartado…"
                        isBusy -> "Procesando cobro…"
                        operationMode == CheckoutOperationMode.LAYAWAY -> "Crear apartado"
                        else -> "Confirmar cobro"
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showCustomerSheet) {
        CustomerPickerSheet(
            store = store,
            customers = customers,
            selectedCustomer = selectedCustomer,
            isBusy = isBusy,
            onDismiss = { showCustomerSheet = false },
            onSelectCustomer = onSelectCustomer,
            onCreateCustomer = { name, phone, email, taxId, vip ->
                onCreateCustomer(name, phone, email, taxId, vip)
                showCustomerSheet = false
            },
            onManageCustomers = onManageCustomers,
        )
    }
}
