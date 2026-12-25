package com.example

import com.example.util.StoreResetCategory
import com.example.util.StoreResetLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StoreResetLogicTest {

    @Test
    fun isConfirmationValidRequiresExactKeywordAndStoreName() {
        assertTrue(
            StoreResetLogic.isConfirmationValid(
                keywordInput = "REINICIAR",
                storeNameInput = "Mi Tienda",
                expectedStoreName = "Mi Tienda",
            ),
        )
        assertTrue(
            StoreResetLogic.isConfirmationValid(
                keywordInput = "  REINICIAR ",
                storeNameInput = " Mi Tienda ",
                expectedStoreName = "Mi Tienda",
            ),
        )
        assertFalse(
            StoreResetLogic.isConfirmationValid(
                keywordInput = "reiniciar",
                storeNameInput = "Mi Tienda",
                expectedStoreName = "Mi Tienda",
            ),
        )
        assertFalse(
            StoreResetLogic.isConfirmationValid(
                keywordInput = "REINICIAR",
                storeNameInput = "Otra Tienda",
                expectedStoreName = "Mi Tienda",
            ),
        )
        assertFalse(
            StoreResetLogic.isConfirmationValid(
                keywordInput = "REINICIAR",
                storeNameInput = "",
                expectedStoreName = "",
            ),
        )
    }

    @Test
    fun fullResetSelectionAndCountsSkipEmptyCategories() {
        val counts = mapOf(
            StoreResetCategory.PRODUCTS to 12,
            StoreResetCategory.CUSTOMERS to 0,
            StoreResetCategory.SALES to 5,
            StoreResetCategory.LAYAWAYS to 2,
            StoreResetCategory.COUPONS to 0,
            StoreResetCategory.NOTIFICATIONS to 3,
        )

        val nonEmpty = StoreResetLogic.nonEmptyCategories(counts)
        assertEquals(
            setOf(
                StoreResetCategory.PRODUCTS,
                StoreResetCategory.SALES,
                StoreResetCategory.LAYAWAYS,
                StoreResetCategory.NOTIFICATIONS,
            ),
            nonEmpty,
        )
        assertTrue(StoreResetLogic.isFullResetSelected(nonEmpty, counts))
        assertFalse(StoreResetLogic.isFullResetSelected(setOf(StoreResetCategory.PRODUCTS), counts))
        assertEquals(22, StoreResetLogic.totalSelectedCount(nonEmpty, counts))
        assertEquals(17, StoreResetLogic.totalSelectedCount(setOf(StoreResetCategory.PRODUCTS, StoreResetCategory.SALES), counts))
    }

    @Test
    fun fullResetSelectionIsFalseWhenStoreIsEmpty() {
        val emptyCounts = StoreResetCategory.entries.associateWith { 0 }
        assertTrue(StoreResetLogic.nonEmptyCategories(emptyCounts).isEmpty())
        assertFalse(StoreResetLogic.isFullResetSelected(emptySet(), emptyCounts))
        assertEquals(0, StoreResetLogic.totalSelectedCount(StoreResetCategory.entries.toSet(), emptyCounts))
    }

    @Test
    fun chunkForBatchSplitsLargeCollectionsSafely() {
        val items = (1..950).toList()
        val chunks = StoreResetLogic.chunkForBatch(items, maxBatchSize = 400)
        assertEquals(3, chunks.size)
        assertEquals(400, chunks[0].size)
        assertEquals(400, chunks[1].size)
        assertEquals(150, chunks[2].size)
        assertTrue(StoreResetLogic.chunkForBatch(emptyList<Int>()).isEmpty())
    }
}
