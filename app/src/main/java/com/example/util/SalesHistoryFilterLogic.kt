package com.example.util

import com.example.data.model.PaymentMethodType
import com.example.data.model.Sale
import com.example.data.model.SaleStatusType
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar

enum class SalesHistoryRange(val label: String) {
    TODAY("Hoy"),
    WEEK("Semana"),
    MONTH("Mes"),
    ALL("Todos"),
}

enum class SaleStatusFilter(val label: String) {
    ALL("Todos"),
    COMPLETED("Completadas"),
    VOIDED("Anuladas"),
}

data class CashierOption(
    val uid: String,
    val name: String,
)

data class SalesHistoryFilterState(
    val search: String = "",
    val range: SalesHistoryRange = SalesHistoryRange.MONTH,
    val paymentMethod: PaymentMethodType? = null,
    val cashierUid: String? = null,
    val statusFilter: SaleStatusFilter = SaleStatusFilter.ALL,
) {
    val activeFilterCount: Int
        get() = listOfNotNull(
            paymentMethod,
            cashierUid,
            statusFilter.takeIf { it != SaleStatusFilter.ALL },
        ).size

    fun hasExtraFilters(): Boolean = activeFilterCount > 0

    fun clearExtraFilters(): SalesHistoryFilterState = copy(
        paymentMethod = null,
        cashierUid = null,
        statusFilter = SaleStatusFilter.ALL,
    )
}

data class SalesHistorySummary(
    val completedCount: Int = 0,
    val voidedCount: Int = 0,
    val unitsSold: Int = 0,
    val netTotalUsd: Double = 0.0,
    val voidedTotalUsd: Double = 0.0,
    val averageTicketUsd: Double = 0.0,
    val byPaymentMethodUsd: Map<String, Double> = emptyMap(),
)

/**
 * Pure filtering and BigDecimal summary calculations for Sales History.
 * Enforces Cashier role restriction (today + own sales only).
 */
object SalesHistoryFilterLogic {

    private fun startOfDayMillis(nowMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun cutoffMillisForRange(range: SalesHistoryRange, nowMillis: Long): Long {
        if (range == SalesHistoryRange.ALL) return Long.MIN_VALUE
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        return when (range) {
            SalesHistoryRange.TODAY -> startOfDayMillis(nowMillis)
            SalesHistoryRange.WEEK -> {
                cal.add(Calendar.DAY_OF_YEAR, -7)
                cal.timeInMillis
            }
            SalesHistoryRange.MONTH -> {
                cal.add(Calendar.DAY_OF_YEAR, -31)
                cal.timeInMillis
            }
            SalesHistoryRange.ALL -> Long.MIN_VALUE
        }
    }

    fun availableCashiers(sales: List<Sale>): List<CashierOption> {
        return sales
            .filter { it.cashierUid.isNotBlank() }
            .groupBy { it.cashierUid }
            .map { (uid, list) ->
                val displayName = list.firstOrNull { it.cashierName.isNotBlank() }?.cashierName ?: uid
                CashierOption(uid = uid, name = displayName)
            }
            .sortedBy { it.name.lowercase() }
    }

    fun filterSales(
        sales: List<Sale>,
        state: SalesHistoryFilterState,
        currentUserUid: String,
        isOwnerOrAdmin: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<Sale> {
        val effectiveRange = if (isOwnerOrAdmin) state.range else SalesHistoryRange.TODAY
        val cutoff = cutoffMillisForRange(effectiveRange, nowMillis)
        val q = state.search.trim()

        return sales.filter { sale ->
            val ts = sale.createdAt?.toDate()?.time ?: nowMillis
            if (ts < cutoff) return@filter false

            // Role lock: cashiers strictly see their own sales from today
            if (!isOwnerOrAdmin && currentUserUid.isNotBlank() && sale.cashierUid != currentUserUid) {
                return@filter false
            }

            if (isOwnerOrAdmin) {
                if (state.paymentMethod != null && sale.paymentMethod != state.paymentMethod.name) {
                    return@filter false
                }
                if (state.cashierUid != null && sale.cashierUid != state.cashierUid) {
                    return@filter false
                }
                val isVoided = sale.status == SaleStatusType.VOIDED.name
                when (state.statusFilter) {
                    SaleStatusFilter.ALL -> Unit
                    SaleStatusFilter.COMPLETED -> if (isVoided) return@filter false
                    SaleStatusFilter.VOIDED -> if (!isVoided) return@filter false
                }
            }

            if (q.isNotBlank()) {
                val methodLabel = PaymentMethodType.entries
                    .firstOrNull { it.name == sale.paymentMethod }?.label.orEmpty()
                val matches = sale.folioNumber.contains(q, ignoreCase = true) ||
                    sale.customerName.contains(q, ignoreCase = true) ||
                    sale.cashierName.contains(q, ignoreCase = true) ||
                    sale.paymentMethod.contains(q, ignoreCase = true) ||
                    methodLabel.contains(q, ignoreCase = true)
                if (!matches) return@filter false
            }

            true
        }
    }

    fun computeSummary(sales: List<Sale>): SalesHistorySummary {
        var completedCount = 0
        var voidedCount = 0
        var unitsSold = 0
        var netTotalBd = BigDecimal.ZERO
        var voidedTotalBd = BigDecimal.ZERO
        val byMethodBd = linkedMapOf<String, BigDecimal>()

        for (sale in sales) {
            val saleTotalBd = BigDecimal.valueOf(sale.totalAmount.coerceAtLeast(0.0))
            if (sale.status == SaleStatusType.VOIDED.name) {
                voidedCount += 1
                voidedTotalBd = voidedTotalBd.add(saleTotalBd)
                continue
            }

            completedCount += 1
            unitsSold += sale.items.sumOf { it.quantity.coerceAtLeast(0) }
            netTotalBd = netTotalBd.add(saleTotalBd)

            if (sale.paymentMethod == PaymentMethodType.MIXED.name && sale.paymentSplits.isNotEmpty()) {
                sale.paymentSplits.forEach { split ->
                    val amountBd = BigDecimal.valueOf(split.amountUsd.coerceAtLeast(0.0))
                    val key = split.method.ifBlank { PaymentMethodType.CASH.name }
                    byMethodBd[key] = (byMethodBd[key] ?: BigDecimal.ZERO).add(amountBd)
                }
            } else {
                val key = sale.paymentMethod.ifBlank { PaymentMethodType.CASH.name }
                byMethodBd[key] = (byMethodBd[key] ?: BigDecimal.ZERO).add(saleTotalBd)
            }
        }

        val avgBd = if (completedCount > 0) {
            netTotalBd.divide(BigDecimal.valueOf(completedCount.toLong()), 2, RoundingMode.HALF_UP)
        } else {
            BigDecimal.ZERO
        }

        return SalesHistorySummary(
            completedCount = completedCount,
            voidedCount = voidedCount,
            unitsSold = unitsSold,
            netTotalUsd = netTotalBd.setScale(2, RoundingMode.HALF_UP).toDouble(),
            voidedTotalUsd = voidedTotalBd.setScale(2, RoundingMode.HALF_UP).toDouble(),
            averageTicketUsd = avgBd.toDouble(),
            byPaymentMethodUsd = byMethodBd.mapValues { (_, v) ->
                v.setScale(2, RoundingMode.HALF_UP).toDouble()
            },
        )
    }

    fun buildFilterDescription(
        state: SalesHistoryFilterState,
        cashiers: List<CashierOption>,
        isOwnerOrAdmin: Boolean,
    ): String {
        if (!isOwnerOrAdmin) {
            return "Mi resumen de hoy"
        }
        val parts = mutableListOf(state.range.label)
        state.paymentMethod?.let { parts.add(it.label) }
        state.cashierUid?.let { uid ->
            val name = cashiers.firstOrNull { it.uid == uid }?.name ?: uid
            parts.add("Cajero: $name")
        }
        if (state.statusFilter != SaleStatusFilter.ALL) {
            parts.add(state.statusFilter.label)
        }
        if (state.search.isNotBlank()) {
            parts.add("Búsqueda: ${state.search.trim()}")
        }
        return parts.joinToString(" • ")
    }
}
