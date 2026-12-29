package com.example

import com.example.data.model.Product
import com.example.data.model.ProductVariant
import com.example.data.model.SaleItem
import com.example.util.SaleExchangeLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class SaleExchangeLogicTest {

    private val variantBlackM = ProductVariant(
        variantId = "v_m_negro",
        size = "M",
        colorName = "Negro",
        primaryColorHex = "#121319",
        stock = 3,
    )
    private val variantWhiteL = ProductVariant(
        variantId = "v_l_blanco",
        size = "L",
        colorName = "Blanco",
        primaryColorHex = "#FFFFFF",
        stock = 5,
    )
    private val variantRedXLOverride = ProductVariant(
        variantId = "v_xl_rojo",
        size = "XL",
        colorName = "Rojo",
        primaryColorHex = "#EF4444",
        stock = 4,
        priceExclTaxOverride = 30.0,
    )
    private val sampleProduct = Product(
        id = "prod_1",
        name = "Franela Oversize",
        basePriceExclTax = 20.0,
        hasVariants = true,
        variants = listOf(variantBlackM, variantWhiteL, variantRedXLOverride),
        totalStock = 12,
    )
    private val sampleItem = SaleItem(
        productId = "prod_1",
        variantId = "v_m_negro",
        productName = "Franela Oversize",
        sku = "FR-01",
        size = "M",
        colorName = "Negro",
        quantity = 3,
        unitPriceExclTax = 20.0,
        lineTotal = 10.0,
    )

    @Test
    fun fullExchangeReplacesVariantInPlaceAndPreservesTotal() {
        val result = SaleExchangeLogic.applyVariantExchangeToItems(
            items = listOf(sampleItem),
            itemIndex = 0,
            targetVariant = variantWhiteL,
            exchangeQty = 3,
        )
        assertTrue(result.isSuccess)
        val updated = result.getOrThrow()
        assertEquals(1, updated.size)
        assertEquals("v_l_blanco", updated[0].variantId)
        assertEquals("L", updated[0].size)
        assertEquals("Blanco", updated[0].colorName)
        assertEquals(3, updated[0].quantity)
        assertEquals(10.0, updated[0].lineTotal, 0.0)
    }

    @Test
    fun partialExchangeSplitsLineWithExactTotalSum() {
        val result = SaleExchangeLogic.applyVariantExchangeToItems(
            items = listOf(sampleItem),
            itemIndex = 0,
            targetVariant = variantWhiteL,
            exchangeQty = 1,
        )
        assertTrue(result.isSuccess)
        val updated = result.getOrThrow()
        assertEquals(2, updated.size)
        assertEquals(2, updated[0].quantity)
        assertEquals("v_m_negro", updated[0].variantId)
        assertEquals(1, updated[1].quantity)
        assertEquals("v_l_blanco", updated[1].variantId)
        assertEquals("L", updated[1].size)
        assertEquals("Blanco", updated[1].colorName)

        val sum = BigDecimal.valueOf(updated[0].lineTotal)
            .add(BigDecimal.valueOf(updated[1].lineTotal))
        assertEquals(0, sum.compareTo(BigDecimal.valueOf(10.0)))
    }

    @Test
    fun stockSwapRestoresSourceAndDeductsTargetAtomically() {
        val result = SaleExchangeLogic.applyVariantExchangeToProduct(
            product = sampleProduct,
            sourceVariantId = "v_m_negro",
            targetVariantId = "v_l_blanco",
            exchangeQty = 2,
        )
        assertTrue(result.isSuccess)
        val variants = result.getOrThrow()
        assertEquals(5, variants.first { it.variantId == "v_m_negro" }.stock)
        assertEquals(3, variants.first { it.variantId == "v_l_blanco" }.stock)
        assertEquals(12, variants.sumOf { it.stock })
    }

    @Test
    fun rejectsInsufficientStockAndDifferentPriceAndSameVariant() {
        val insufficient = SaleExchangeLogic.applyVariantExchangeToProduct(
            product = sampleProduct,
            sourceVariantId = "v_m_negro",
            targetVariantId = "v_l_blanco",
            exchangeQty = 6,
        )
        assertTrue(insufficient.isFailure)

        val differentPrice = SaleExchangeLogic.applyVariantExchangeToProduct(
            product = sampleProduct,
            sourceVariantId = "v_m_negro",
            targetVariantId = "v_xl_rojo",
            exchangeQty = 1,
        )
        assertTrue(differentPrice.isFailure)

        val sameVariant = SaleExchangeLogic.applyVariantExchangeToItems(
            items = listOf(sampleItem),
            itemIndex = 0,
            targetVariant = variantBlackM,
            exchangeQty = 1,
        )
        assertTrue(sameVariant.isFailure)
    }

    @Test
    fun rejectsInvalidIndexOrQuantity() {
        assertTrue(
            SaleExchangeLogic.applyVariantExchangeToItems(
                items = listOf(sampleItem),
                itemIndex = 2,
                targetVariant = variantWhiteL,
                exchangeQty = 1,
            ).isFailure
        )
        assertTrue(
            SaleExchangeLogic.applyVariantExchangeToItems(
                items = listOf(sampleItem),
                itemIndex = 0,
                targetVariant = variantWhiteL,
                exchangeQty = 0,
            ).isFailure
        )
        assertTrue(
            SaleExchangeLogic.applyVariantExchangeToItems(
                items = listOf(sampleItem),
                itemIndex = 0,
                targetVariant = variantWhiteL,
                exchangeQty = 4,
            ).isFailure
        )
    }
}
