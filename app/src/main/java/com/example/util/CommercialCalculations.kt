package com.example.util

import com.example.data.model.CartItem
import com.example.data.model.CurrencyType
import com.example.data.model.DiscountType
import com.example.data.model.PaymentMethodType
import com.example.data.model.PaymentSplit
import com.example.data.model.Store
import kotlin.math.roundToInt

data class CartPricingSummary(
    val subtotalExclTaxUsd: Double = 0.0,
    val taxUsd: Double = 0.0,
    val productDiscountSavingsUsd: Double = 0.0,
    val discountedItemsCount: Int = 0,
    val eligibleItemsCount: Int = 0,
    val eligibleGrossUsd: Double = 0.0,
    val discountUsd: Double = 0.0,
    val effectiveDiscountPercent: Double = 0.0,
    val totalUsd: Double = 0.0,
    val totalCostUsd: Double = 0.0,
    val grossProfitUsd: Double = 0.0,
    val marginPercent: Double = 0.0,
) {
    val hasAnyProductDiscount: Boolean
        get() = discountedItemsCount > 0

    val allItemsHaveProductDiscount: Boolean
        get() = discountedItemsCount > 0 && eligibleItemsCount == 0
}

data class MixedPaymentSummary(
    val splits: List<PaymentSplit>,
    val totalPaidUsd: Double,
    val remainingUsd: Double,
    val changeUsd: Double,
    val isCoveredForSale: Boolean,
    val isValidForLayawayDeposit: Boolean,
)

object CommercialCalculations {
    private const val EPSILON = 0.005

    fun toBaseUsd(amountInCurrency: Double, currency: CurrencyType, exchangeRateBsPerUsd: Double): Double {
        val clean = amountInCurrency.coerceAtLeast(0.0)
        return if (currency == CurrencyType.BS && exchangeRateBsPerUsd > 0.0) {
            clean / exchangeRateBsPerUsd
        } else {
            clean
        }
    }

    fun fromBaseUsd(amountBaseUsd: Double, currency: CurrencyType, exchangeRateBsPerUsd: Double): Double {
        val clean = amountBaseUsd.coerceAtLeast(0.0)
        return if (currency == CurrencyType.BS && exchangeRateBsPerUsd > 0.0) {
            clean * exchangeRateBsPerUsd
        } else {
            clean
        }
    }

    fun computeProductMarginPercent(sellingPriceExclTaxUsd: Double, unitCostUsd: Double): Double {
        if (sellingPriceExclTaxUsd <= 0.0) return 0.0
        return ((sellingPriceExclTaxUsd - unitCostUsd.coerceAtLeast(0.0)) / sellingPriceExclTaxUsd) * 100.0
    }

    fun computeCartPricing(
        cartItems: List<CartItem>,
        store: Store,
        discountType: DiscountType,
        rawDiscountValue: Double,
        discountInputCurrency: CurrencyType = if (store.primaryCurrency == CurrencyType.BS.name) CurrencyType.BS else CurrencyType.USD,
    ): CartPricingSummary {
        val taxRate = store.taxRatePercent.coerceIn(0.0, 100.0)
        var subtotal = 0.0
        var tax = 0.0
        var cost = 0.0
        var productSavings = 0.0
        var discountedQty = 0
        var eligibleQty = 0
        var eligibleGross = 0.0

        cartItems.forEach { ci ->
            val qty = ci.quantity.coerceAtLeast(1)
            val lineSub = ci.unitPriceExclTax.coerceAtLeast(0.0) * qty
            val lineTax = if (ci.product.taxExempt) 0.0 else lineSub * (taxRate / 100.0)
            val lineGross = lineSub + lineTax

            subtotal += lineSub
            tax += lineTax
            cost += ci.unitCostUsd.coerceAtLeast(0.0) * qty
            productSavings += ci.productDiscountPerUnitUsd.coerceAtLeast(0.0) * qty

            if (ci.hasProductDiscount) {
                discountedQty += qty
            } else {
                eligibleQty += qty
                eligibleGross += lineGross
            }
        }

        val grossBeforeDiscount = (subtotal + tax).coerceAtLeast(0.0)
        val cleanValue = rawDiscountValue.coerceAtLeast(0.0)

        val computedDiscountUsd: Double
        val effectivePercent: Double

        if (grossBeforeDiscount <= 0.0 || eligibleGross <= 0.0) {
            computedDiscountUsd = 0.0
            effectivePercent = 0.0
        } else if (discountType == DiscountType.PERCENT) {
            val pct = cleanValue.coerceIn(0.0, 100.0)
            computedDiscountUsd = (eligibleGross * (pct / 100.0)).coerceIn(0.0, eligibleGross)
            effectivePercent = ((computedDiscountUsd / grossBeforeDiscount) * 100.0).coerceIn(0.0, 100.0)
        } else {
            val fixedUsd = toBaseUsd(cleanValue, discountInputCurrency, store.exchangeRateBsPerUsd)
            computedDiscountUsd = fixedUsd.coerceIn(0.0, eligibleGross)
            effectivePercent = ((computedDiscountUsd / grossBeforeDiscount) * 100.0).coerceIn(0.0, 100.0)
        }

        val total = (grossBeforeDiscount - computedDiscountUsd).coerceAtLeast(0.0)
        val netRevenueExclTax = (subtotal - (computedDiscountUsd * (if (grossBeforeDiscount > 0.0) subtotal / grossBeforeDiscount else 1.0)))
            .coerceAtLeast(0.0)
        val profit = netRevenueExclTax - cost
        val marginPct = if (netRevenueExclTax > 0.0) (profit / netRevenueExclTax) * 100.0 else 0.0

        return CartPricingSummary(
            subtotalExclTaxUsd = subtotal,
            taxUsd = tax,
            productDiscountSavingsUsd = productSavings,
            discountedItemsCount = discountedQty,
            eligibleItemsCount = eligibleQty,
            eligibleGrossUsd = eligibleGross,
            discountUsd = computedDiscountUsd,
            effectiveDiscountPercent = (effectivePercent * 100.0).roundToInt() / 100.0,
            totalUsd = total,
            totalCostUsd = cost,
            grossProfitUsd = profit,
            marginPercent = marginPct,
        )
    }

    fun evaluateMixedPayments(
        splits: List<PaymentSplit>,
        targetTotalUsd: Double,
    ): MixedPaymentSummary {
        val validSplits = splits.filter { it.amountUsd > 0.0 && it.originalAmount > 0.0 }
        val totalPaid = validSplits.sumOf { it.amountUsd }
        val target = targetTotalUsd.coerceAtLeast(0.0)
        val remaining = (target - totalPaid).coerceAtLeast(0.0)
        val change = (totalPaid - target).coerceAtLeast(0.0)
        val hasCashSplit = validSplits.any { it.method == PaymentMethodType.CASH.name }
        val isCovered = totalPaid + EPSILON >= target && validSplits.isNotEmpty()
        // Allow overpayment as cash change; if no cash split, exact or slight rounding tolerance works
        val validSaleCoverage = isCovered && (change <= EPSILON || hasCashSplit)
        val validDeposit = totalPaid > EPSILON && totalPaid <= target + EPSILON && validSplits.isNotEmpty()

        return MixedPaymentSummary(
            splits = validSplits,
            totalPaidUsd = totalPaid,
            remainingUsd = if (remaining < EPSILON) 0.0 else remaining,
            changeUsd = if (change < EPSILON) 0.0 else change,
            isCoveredForSale = validSaleCoverage,
            isValidForLayawayDeposit = validDeposit,
        )
    }
}
