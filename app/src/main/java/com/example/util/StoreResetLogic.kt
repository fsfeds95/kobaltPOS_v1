package com.example.util

enum class StoreResetCategory(
    val collectionName: String,
    val label: String,
    val subtitle: String,
) {
    PRODUCTS("products", "Productos", "Catálogo, variantes e inventario"),
    CUSTOMERS("customers", "Clientes", "Fichas, direcciones y notas"),
    SALES("sales", "Ventas", "Recibos históricos y estadísticas"),
    LAYAWAYS("layaways", "Apartados", "Apartados abiertos y cerrados"),
    COUPONS("coupons", "Cupones", "Códigos de descuento y límites"),
    NOTIFICATIONS("notifications", "Notificaciones", "Alertas e historial de avisos"),
}

object StoreResetLogic {
    const val CONFIRM_KEYWORD = "REINICIAR"
    const val MAX_BATCH_SIZE = 400

    fun isConfirmationValid(
        keywordInput: String,
        storeNameInput: String,
        expectedStoreName: String,
    ): Boolean {
        val cleanExpected = expectedStoreName.trim()
        if (cleanExpected.isEmpty()) return false
        return keywordInput.trim() == CONFIRM_KEYWORD &&
            storeNameInput.trim() == cleanExpected
    }

    fun nonEmptyCategories(counts: Map<StoreResetCategory, Int>): Set<StoreResetCategory> =
        StoreResetCategory.entries
            .filter { (counts[it] ?: 0) > 0 }
            .toSet()

    fun isFullResetSelected(
        selected: Set<StoreResetCategory>,
        counts: Map<StoreResetCategory, Int>,
    ): Boolean {
        val available = nonEmptyCategories(counts)
        return available.isNotEmpty() && selected.containsAll(available)
    }

    fun totalSelectedCount(
        selected: Set<StoreResetCategory>,
        counts: Map<StoreResetCategory, Int>,
    ): Int = selected.sumOf { (counts[it] ?: 0).coerceAtLeast(0) }

    fun <T> chunkForBatch(
        items: List<T>,
        maxBatchSize: Int = MAX_BATCH_SIZE,
    ): List<List<T>> {
        if (items.isEmpty()) return emptyList()
        val safeSize = maxBatchSize.coerceAtLeast(1)
        return items.chunked(safeSize)
    }
}
