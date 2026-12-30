package com.example

import com.example.data.model.PaymentMethodType
import com.example.data.model.PaymentSplit
import com.example.data.model.Sale
import com.example.data.model.SaleItem
import com.example.data.model.SaleStatusType
import com.example.util.SaleStatusFilter
import com.example.util.SalesHistoryFilterLogic
import com.example.util.SalesHistoryFilterState
import com.example.util.SalesHistoryRange
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.Date

class SalesHistoryFilterLogicTest {

    private fun saleAt(
        id: String,
        cashierUid: String,
        cashierName: String,
        method: String,
        status: String = SaleStatusType.COMPLETED.name,
        total: Double,
        daysAgo: Int = 0,
        qty: Int = 1,
        splits: List<PaymentSplit> = emptyList(),
    ): Sale {
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -daysAgo)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
        }
        return Sale(
            id = id,
            folioNumber = "00$id",
            cashierUid = cashierUid,
            cashierName = cashierName,
            customerName = "Cliente $id",
            paymentMethod = method,
            paymentSplits = splits,
            status = status,
            totalAmount = total,
            items = listOf(SaleItem(quantity = qty)),
            createdAt = Timestamp(Date(cal.timeInMillis)),
        )
    }

    @Test
    fun cashierRoleSeesOnlyOwnSalesFromToday() {
        val sales = listOf(
            saleAt("1", "cashier_a", "Ana", PaymentMethodType.CASH.name, total = 20.0, daysAgo = 0),
            saleAt("2", "cashier_b", "Bob", PaymentMethodType.CARD.name, total = 35.0, daysAgo = 0),
            saleAt("3", "cashier_a", "Ana", PaymentMethodType.CASH.name, total = 50.0, daysAgo = 2),
        )
        val filtered = SalesHistoryFilterLogic.filterSales(
            sales = sales,
            state = SalesHistoryFilterState(
                range = SalesHistoryRange.ALL,
                cashierUid = "cashier_b",
                paymentMethod = PaymentMethodType.CARD,
            ),
            currentUserUid = "cashier_a",
            isOwnerOrAdmin = false,
        )
        assertEquals(listOf("1"), filtered.map { it.id })
    }

    @Test
    fun ownerAdminCanFilterByMethodCashierStatusAndRange() {
        val sales = listOf(
            saleAt("1", "u1", "Alice", PaymentMethodType.CASH.name, total = 10.0, daysAgo = 0),
            saleAt("2", "u2", "Bob", PaymentMethodType.MOBILE_PAY.name, total = 25.0, daysAgo = 3),
            saleAt("3", "u2", "Bob", PaymentMethodType.MOBILE_PAY.name, status = SaleStatusType.VOIDED.name, total = 15.0, daysAgo = 3),
            saleAt("4", "u2", "Bob", PaymentMethodType.MOBILE_PAY.name, total = 40.0, daysAgo = 45),
        )

        val filtered = SalesHistoryFilterLogic.filterSales(
            sales = sales,
            state = SalesHistoryFilterState(
                range = SalesHistoryRange.MONTH,
                paymentMethod = PaymentMethodType.MOBILE_PAY,
                cashierUid = "u2",
                statusFilter = SaleStatusFilter.COMPLETED,
            ),
            currentUserUid = "u1",
            isOwnerOrAdmin = true,
        )
        assertEquals(listOf("2"), filtered.map { it.id })

        val allTime = SalesHistoryFilterLogic.filterSales(
            sales = sales,
            state = SalesHistoryFilterState(
                range = SalesHistoryRange.ALL,
                paymentMethod = PaymentMethodType.MOBILE_PAY,
                cashierUid = "u2",
                statusFilter = SaleStatusFilter.ALL,
            ),
            currentUserUid = "u1",
            isOwnerOrAdmin = true,
        )
        assertEquals(listOf("2", "3", "4"), allTime.map { it.id })
    }

    @Test
    fun summaryExcludesVoidedFromNetTotalAndSplitsMixedPayments() {
        val sales = listOf(
            saleAt("1", "u1", "Alice", PaymentMethodType.CASH.name, total = 10.10, qty = 2),
            saleAt(
                "2", "u2", "Bob", PaymentMethodType.MIXED.name, total = 20.20, qty = 1,
                splits = listOf(
                    PaymentSplit(method = PaymentMethodType.CASH.name, amountUsd = 10.20),
                    PaymentSplit(method = PaymentMethodType.MOBILE_PAY.name, amountUsd = 10.00),
                ),
            ),
            saleAt("3", "u1", "Alice", PaymentMethodType.CARD.name, status = SaleStatusType.VOIDED.name, total = 50.0, qty = 5),
        )

        val summary = SalesHistoryFilterLogic.computeSummary(sales)
        assertEquals(2, summary.completedCount)
        assertEquals(1, summary.voidedCount)
        assertEquals(3, summary.unitsSold)
        assertEquals(30.30, summary.netTotalUsd, 0.001)
        assertEquals(50.00, summary.voidedTotalUsd, 0.001)
        assertEquals(15.15, summary.averageTicketUsd, 0.001)
        assertEquals(20.30, summary.byPaymentMethodUsd[PaymentMethodType.CASH.name] ?: 0.0, 0.001)
        assertEquals(10.00, summary.byPaymentMethodUsd[PaymentMethodType.MOBILE_PAY.name] ?: 0.0, 0.001)
    }
}
