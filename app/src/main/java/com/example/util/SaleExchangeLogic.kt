package com.example.util

import com.example.data.model.Product
import com.example.data.model.ProductVariant
import com.example.data.model.SaleItem
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

/**
 * Pure business logic for same-price variant exchanges (size/color) on completed sales.
 * Ensures exact BigDecimal line total preservation and atomic variant stock adjustments.
 */
object SaleExchangeLogic {

    private const val MAX_SALE_ITEMS = 100
    private const val PRICE_EPSILON = 0.005

    fun effectiveVariantBasePrice(product: Product, variant: ProductVariant): Double {
        return (variant.priceExclTaxOverride ?: product.basePriceExclTax).coerceAtLeast(0.0)
    }

    fun isSamePriceVariant(
        product: Product,
        sourceVariant: ProductVariant,
        targetVariant: ProductVariant,
    ): Boolean {
        val sourcePrice = effectiveVariantBasePrice(product, sourceVariant)
        val targetPrice = effectiveVariantBasePrice(product, targetVariant)
        return abs(sourcePrice - targetPrice) <= PRICE_EPSILON
    }

    /**
     * Validates and builds the updated [SaleItem] list for an exchange of [exchangeQty] units
     * at [itemIndex] into [targetVariant].
     *
     * - When `exchangeQty == item.quantity`, replaces the item in place.
     * - When `exchangeQty < item.quantity`, splits the line into remaining + exchanged lines
     *   using HALF_UP BigDecimal math so the sum of `lineTotal` stays exact.
     */
    fun applyVariantExchangeToItems(
        items: List<SaleItem>,
        itemIndex: Int,
        targetVariant: ProductVariant,
        exchangeQty: Int,
    ): Result<List<SaleItem>> {
        if (itemIndex !in items.indices) {
            return Result.failure(IllegalArgumentException("Artículo de venta inválido"))
        }
        val current = items[itemIndex]
        if (exchangeQty < 1 || exchangeQty > current.quantity) {
            return Result.failure(IllegalArgumentException("Cantidad inválida para cambio (1–${current.quantity})"))
        }
        if (targetVariant.variantId.isBlank()) {
            return Result.failure(IllegalArgumentException("La variante de destino no es válida"))
        }
        if (current.variantId == targetVariant.variantId) {
            return Result.failure(IllegalArgumentException("Selecciona una talla o color diferente"))
        }

        val updated = items.toMutableList()
        if (exchangeQty == current.quantity) {
            updated[itemIndex] = current.copy(
                variantId = targetVariant.variantId,
                size = targetVariant.size,
                colorName = targetVariant.colorName,
            )
            return Result.success(updated)
        }

        if (items.size + 1 > MAX_SALE_ITEMS) {
            return Result.failure(IllegalStateException("El ticket alcanzó el límite máximo de líneas ($MAX_SALE_ITEMS)"))
        }

        val originalTotalBd = BigDecimal.valueOf(current.lineTotal.coerceAtLeast(0.0))
        val qtyTotalBd = BigDecimal.valueOf(current.quantity.toLong())
        val exchangeQtyBd = BigDecimal.valueOf(exchangeQty.toLong())

        val exchangedLineTotalBd = originalTotalBd
            .multiply(exchangeQtyBd)
            .divide(qtyTotalBd, 2, RoundingMode.HALF_UP)
        val remainingLineTotalBd = originalTotalBd
            .subtract(exchangedLineTotalBd)
            .max(BigDecimal.ZERO)
            .setScale(2, RoundingMode.HALF_UP)

        val remainingItem = current.copy(
            quantity = current.quantity - exchangeQty,
            lineTotal = remainingLineTotalBd.toDouble(),
        )
        val exchangedItem = current.copy(
            variantId = targetVariant.variantId,
            size = targetVariant.size,
            colorName = targetVariant.colorName,
            quantity = exchangeQty,
            lineTotal = exchangedLineTotalBd.toDouble(),
        )

        updated[itemIndex] = remainingItem
        updated.add(itemIndex + 1, exchangedItem)
        return Result.success(updated)
    }

    /**
     * Validates and returns the updated [ProductVariant] list after swapping [exchangeQty] units:
     * restores `+exchangeQty` to [sourceVariantId] and deducts `-exchangeQty` from [targetVariantId].
     */
    fun applyVariantExchangeToProduct(
        product: Product,
        sourceVariantId: String,
        targetVariantId: String,
        exchangeQty: Int,
    ): Result<List<ProductVariant>> {
        if (!product.hasVariants || product.variants.size < 2) {
            return Result.failure(IllegalStateException("Este producto no tiene otras variantes disponibles"))
        }
        if (exchangeQty < 1) {
            return Result.failure(IllegalArgumentException("La cantidad a cambiar debe ser al menos 1"))
        }
        if (sourceVariantId == targetVariantId) {
            return Result.failure(IllegalArgumentException("Selecciona una talla o color diferente"))
        }

        val source = product.variants.firstOrNull { it.variantId == sourceVariantId }
            ?: return Result.failure(IllegalStateException("No se encontró la variante vendida originalmente"))
        val target = product.variants.firstOrNull { it.variantId == targetVariantId }
            ?: return Result.failure(IllegalStateException("No se encontró la variante de destino"))

        if (!isSamePriceVariant(product, source, target)) {
            return Result.failure(IllegalStateException("El cambio solo aplica entre variantes del mismo precio"))
        }
        if (target.stock < exchangeQty) {
            return Result.failure(
                IllegalStateException("Stock insuficiente en ${target.size} • ${target.colorName} (disponible: ${target.stock})")
            )
        }

        val updatedVariants = product.variants.map { variant ->
            when (variant.variantId) {
                sourceVariantId -> variant.copy(stock = variant.stock + exchangeQty)
                targetVariantId -> variant.copy(stock = variant.stock - exchangeQty)
                else -> variant
            }
        }
        return Result.success(updatedVariants)
    }
}
