package com.example

import com.example.data.model.CartItem
import com.example.data.model.CurrencyType
import com.example.data.model.DiscountType
import com.example.data.model.PaymentMethodType
import com.example.data.model.PaymentSplit
import com.example.data.model.Product
import com.example.data.model.Store
import com.example.util.CommercialCalculations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommercialCalculationsPrecisionTest {

    private fun testStore(taxRate: Double = 16.0, rateBs: Double = 45.0): Store = Store(
        id = "store_1",
        joinCode = "KBL123",
        name = "Tienda Test",
        ownerUid = "owner_1",
        memberUids = listOf("owner_1"),
        primaryCurrency = CurrencyType.USD.name,
        exchangeRateBsPerUsd = rateBs,
        taxRatePercent = taxRate,
    )

    private fun testCartItem(price: Double, qty: Int = 1, cost: Double = 0.0, taxExempt: Boolean = false): CartItem {
        val product = Product(
            id = "p_${price}_$taxExempt",
            storeId = "store_1",
            name = "Producto",
            basePriceExclTax = price,
            unitCostUsd = cost,
            taxExempt = taxExempt,
        )
        return CartItem(
            product = product,
            variant = null,
            quantity = qty,
        )
    }

    @Test
    fun `exact decimal addition avoids binary floating-point drift`() {
        val summary = CommercialCalculations.computeCartPricing(
            cartItems = listOf(
                testCartItem(price = 0.10, qty = 1, taxExempt = true),
                testCartItem(price = 0.20, qty = 1, taxExempt = true),
            ),
            store = testStore(taxRate = 0.0),
            discountType = DiscountType.PERCENT,
            rawDiscountValue = 0.0,
        )

        assertEquals(0.30, summary.subtotalExclTaxUsd, 0.0)
        assertEquals(0.30, summary.totalUsd, 0.0)
    }

    @Test
    fun `mixed payment decimal sum covers exact total without drift`() {
        val splits = listOf(
            PaymentSplit(method = PaymentMethodType.CARD.name, currency = "USD", originalAmount = 0.10, amountUsd = 0.10),
            PaymentSplit(method = PaymentMethodType.MOBILE_PAY.name, currency = "USD", originalAmount = 0.20, amountUsd = 0.20),
        )
        val result = CommercialCalculations.evaluateMixedPayments(splits, targetTotalUsd = 0.30)

        assertEquals(0.30, result.totalPaidUsd, 0.0)
        assertEquals(0.0, result.remainingUsd, 0.0)
        assertEquals(0.0, result.changeUsd, 0.0)
        assertTrue(result.isCoveredForSale)
    }

    @Test
    fun `NaN and Infinity inputs are sanitized safely without crashing`() {
        assertEquals(0.0, CommercialCalculations.toBaseUsd(Double.NaN, CurrencyType.USD, 45.0), 0.0)
        assertEquals(0.0, CommercialCalculations.toBaseUsd(Double.POSITIVE_INFINITY, CurrencyType.BS, 45.0), 0.0)
        assertEquals(0.0, CommercialCalculations.fromBaseUsd(Double.NaN, CurrencyType.BS, 45.0), 0.0)
        assertEquals(0.0, CommercialCalculations.computeProductMarginPercent(Double.NaN, 5.0), 0.0)
        assertEquals(100.0, CommercialCalculations.computeProductMarginPercent(10.0, Double.POSITIVE_INFINITY), 0.0)

        val summary = CommercialCalculations.computeCartPricing(
            cartItems = listOf(testCartItem(price = Double.NaN, qty = 1, cost = Double.NEGATIVE_INFINITY)),
            store = testStore(taxRate = Double.NaN, rateBs = Double.NaN),
            discountType = DiscountType.PERCENT,
            rawDiscountValue = Double.NaN,
        )
        assertEquals(0.0, summary.totalUsd, 0.0)
        assertEquals(0.0, summary.effectiveDiscountPercent, 0.0)
        assertEquals(0.0, summary.marginPercent, 0.0)

        val mixed = CommercialCalculations.evaluateMixedPayments(
            splits = listOf(
                PaymentSplit(method = PaymentMethodType.CASH.name, currency = "USD", originalAmount = Double.NaN, amountUsd = Double.NaN),
                PaymentSplit(method = PaymentMethodType.CARD.name, currency = "USD", originalAmount = 10.0, amountUsd = Double.POSITIVE_INFINITY),
            ),
            targetTotalUsd = Double.NaN,
        )
        assertTrue(mixed.splits.isEmpty())
        assertFalse(mixed.isCoveredForSale)
    }
}
