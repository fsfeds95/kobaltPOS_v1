package com.example.util

import com.example.data.model.CartItem
import com.example.data.model.CurrencyType
import com.example.data.model.DiscountType
import com.example.data.model.PaymentMethodType
import com.example.data.model.PaymentSplit
import com.example.data.model.Store
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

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
    private val EPSILON_BD = BigDecimal("0.005")
    private val HUNDRED_BD = BigDecimal("100")
    private val MC = MathContext.DECIMAL64

    private fun finiteNonNegative(value: Double): Double =
        if (!value.isFinite() || value <= 0.0) 0.0 else value

    private fun toDecimal(value: Double): BigDecimal =
        BigDecimal.valueOf(finiteNonNegative(value))

    private fun roundPercent2(value: BigDecimal): Double {
        if (value.signum() == 0) return 0.0
        return value.setScale(2, RoundingMode.HALF_UP).toDouble()
    }

    private fun BigDecimal.clamp(min: BigDecimal, max: BigDecimal): BigDecimal =
        when {
            this < min -> min
            this > max -> max
            else -> this
        }

    fun toBaseUsd(amountInCurrency: Double, currency: CurrencyType, exchangeRateBsPerUsd: Double): Double {
        val clean = toDecimal(amountInCurrency)
        val rate = finiteNonNegative(exchangeRateBsPerUsd)
        return if (currency == CurrencyType.BS && rate > 0.0) {
            clean.divide(BigDecimal.valueOf(rate), MC).toDouble()
        } else {
            clean.toDouble()
        }
    }

    fun fromBaseUsd(amountBaseUsd: Double, currency: CurrencyType, exchangeRateBsPerUsd: Double): Double {
        val clean = toDecimal(amountBaseUsd)
        val rate = finiteNonNegative(exchangeRateBsPerUsd)
        return if (currency == CurrencyType.BS && rate > 0.0) {
            clean.multiply(BigDecimal.valueOf(rate), MC).toDouble()
        } else {
            clean.toDouble()
        }
    }

    fun computeProductMarginPercent(sellingPriceExclTaxUsd: Double, unitCostUsd: Double): Double {
        val price = finiteNonNegative(sellingPriceExclTaxUsd)
        if (price <= 0.0) return 0.0
        val priceBd = BigDecimal.valueOf(price)
        val costBd = toDecimal(unitCostUsd)
        return priceBd.subtract(costBd, MC)
            .divide(priceBd, MC)
            .multiply(HUNDRED_BD, MC)
            .toDouble()
    }

    fun computeCartPricing(
        cartItems: List<CartItem>,
        store: Store,
        discountType: DiscountType,
        rawDiscountValue: Double,
        discountInputCurrency: CurrencyType = if (store.primaryCurrency == CurrencyType.BS.name) CurrencyType.BS else CurrencyType.USD,
    ): CartPricingSummary {
        val taxRateBd = toDecimal(store.taxRatePercent).clamp(BigDecimal.ZERO, HUNDRED_BD)
        val taxFraction = taxRateBd.divide(HUNDRED_BD, MC)

        var subtotalBd = BigDecimal.ZERO
        var taxBd = BigDecimal.ZERO
        var costBd = BigDecimal.ZERO
        var productSavingsBd = BigDecimal.ZERO
        var discountedQty = 0
        var eligibleQty = 0
        var eligibleGrossBd = BigDecimal.ZERO

        cartItems.forEach { ci ->
            val qty = ci.quantity.coerceAtLeast(1)
            val qtyBd = BigDecimal.valueOf(qty.toLong())
            val lineSub = toDecimal(ci.unitPriceExclTax).multiply(qtyBd, MC)
            val lineTax = if (ci.product.taxExempt) BigDecimal.ZERO else lineSub.multiply(taxFraction, MC)
            val lineGross = lineSub.add(lineTax, MC)

            subtotalBd = subtotalBd.add(lineSub, MC)
            taxBd = taxBd.add(lineTax, MC)
            costBd = costBd.add(toDecimal(ci.unitCostUsd).multiply(qtyBd, MC), MC)
            productSavingsBd = productSavingsBd.add(toDecimal(ci.productDiscountPerUnitUsd).multiply(qtyBd, MC), MC)

            if (ci.hasProductDiscount) {
                discountedQty += qty
            } else {
                eligibleQty += qty
                eligibleGrossBd = eligibleGrossBd.add(lineGross, MC)
            }
        }

        val grossBeforeDiscountBd = subtotalBd.add(taxBd, MC).max(BigDecimal.ZERO)
        val cleanValueBd = toDecimal(rawDiscountValue)

        val computedDiscountBd: BigDecimal
        val effectivePercentBd: BigDecimal

        if (grossBeforeDiscountBd <= BigDecimal.ZERO || eligibleGrossBd <= BigDecimal.ZERO) {
            computedDiscountBd = BigDecimal.ZERO
            effectivePercentBd = BigDecimal.ZERO
        } else if (discountType == DiscountType.PERCENT) {
            val pctBd = cleanValueBd.clamp(BigDecimal.ZERO, HUNDRED_BD)
            computedDiscountBd = eligibleGrossBd.multiply(pctBd.divide(HUNDRED_BD, MC), MC)
                .clamp(BigDecimal.ZERO, eligibleGrossBd)
            effectivePercentBd = computedDiscountBd.divide(grossBeforeDiscountBd, MC)
                .multiply(HUNDRED_BD, MC)
                .clamp(BigDecimal.ZERO, HUNDRED_BD)
        } else {
            val fixedUsd = toBaseUsd(cleanValueBd.toDouble(), discountInputCurrency, store.exchangeRateBsPerUsd)
            computedDiscountBd = toDecimal(fixedUsd).clamp(BigDecimal.ZERO, eligibleGrossBd)
            effectivePercentBd = computedDiscountBd.divide(grossBeforeDiscountBd, MC)
                .multiply(HUNDRED_BD, MC)
                .clamp(BigDecimal.ZERO, HUNDRED_BD)
        }

        val totalBd = grossBeforeDiscountBd.subtract(computedDiscountBd, MC).max(BigDecimal.ZERO)
        val netShare = if (grossBeforeDiscountBd > BigDecimal.ZERO) {
            subtotalBd.divide(grossBeforeDiscountBd, MC)
        } else {
            BigDecimal.ONE
        }
        val netRevenueExclTaxBd = subtotalBd.subtract(computedDiscountBd.multiply(netShare, MC), MC)
            .max(BigDecimal.ZERO)
        val profitBd = netRevenueExclTaxBd.subtract(costBd, MC)
        val marginPct = if (netRevenueExclTaxBd > BigDecimal.ZERO) {
            profitBd.divide(netRevenueExclTaxBd, MC).multiply(HUNDRED_BD, MC).toDouble()
        } else {
            0.0
        }

        return CartPricingSummary(
            subtotalExclTaxUsd = subtotalBd.toDouble(),
            taxUsd = taxBd.toDouble(),
            productDiscountSavingsUsd = productSavingsBd.toDouble(),
            discountedItemsCount = discountedQty,
            eligibleItemsCount = eligibleQty,
            eligibleGrossUsd = eligibleGrossBd.toDouble(),
            discountUsd = computedDiscountBd.toDouble(),
            effectiveDiscountPercent = roundPercent2(effectivePercentBd),
            totalUsd = totalBd.toDouble(),
            totalCostUsd = costBd.toDouble(),
            grossProfitUsd = profitBd.toDouble(),
            marginPercent = marginPct,
        )
    }

    fun evaluateMixedPayments(
        splits: List<PaymentSplit>,
        targetTotalUsd: Double,
    ): MixedPaymentSummary {
        val validSplits = splits.filter {
            it.amountUsd.isFinite() && it.amountUsd > 0.0 &&
                it.originalAmount.isFinite() && it.originalAmount > 0.0
        }
        var totalPaidBd = BigDecimal.ZERO
        validSplits.forEach { split ->
            totalPaidBd = totalPaidBd.add(BigDecimal.valueOf(split.amountUsd), MC)
        }
        val targetBd = toDecimal(targetTotalUsd)
        val remainingBd = targetBd.subtract(totalPaidBd, MC).max(BigDecimal.ZERO)
        val changeBd = totalPaidBd.subtract(targetBd, MC).max(BigDecimal.ZERO)
        val hasCashSplit = validSplits.any { it.method == PaymentMethodType.CASH.name }
        val isCovered = totalPaidBd.add(EPSILON_BD, MC) >= targetBd && validSplits.isNotEmpty()
        // Allow overpayment as cash change; if no cash split, exact or slight rounding tolerance works
        val validSaleCoverage = isCovered && (changeBd <= EPSILON_BD || hasCashSplit)
        val validDeposit = totalPaidBd > EPSILON_BD &&
            totalPaidBd <= targetBd.add(EPSILON_BD, MC) &&
            validSplits.isNotEmpty()

        return MixedPaymentSummary(
            splits = validSplits,
            totalPaidUsd = totalPaidBd.toDouble(),
            remainingUsd = if (remainingBd < EPSILON_BD) 0.0 else remainingBd.toDouble(),
            changeUsd = if (changeBd < EPSILON_BD) 0.0 else changeBd.toDouble(),
            isCoveredForSale = validSaleCoverage,
            isValidForLayawayDeposit = validDeposit,
        )
    }
}

