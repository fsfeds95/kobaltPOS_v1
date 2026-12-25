package com.example.util

import com.example.data.model.TelegramConfig
import com.example.data.model.TelegramOrder
import com.example.data.model.TelegramOrderStatus
import kotlin.math.ceil

object TelegramBotLogic {
    const val MIN_DEPOSIT_PERCENT = 1.0
    const val MAX_DEPOSIT_PERCENT = 99.0
    const val DEFAULT_DEPOSIT_PERCENT = 30.0
    const val MAX_ADMIN_CHAT_IDS = 20
    private val BOT_TOKEN_REGEX = Regex("^[0-9]{6,15}:[A-Za-z0-9_-]{30,80}$")

    fun round2(value: Double): Double = kotlin.math.round(value * 100.0) / 100.0

    fun isValidBotToken(raw: String): Boolean =
        BOT_TOKEN_REGEX.matches(raw.trim())

    fun maskBotToken(token: String): String {
        val clean = token.trim()
        val colonIdx = clean.indexOf(':')
        if (colonIdx <= 0 || clean.length < colonIdx + 8) return "••••••••"
        val prefix = clean.substring(0, colonIdx)
        val suffix = clean.takeLast(4)
        return "$prefix:••••••••$suffix"
    }

    fun computeMinLayawayDepositUsd(totalUsd: Double, minDepositPercent: Double): Double {
        if (totalUsd <= 0.0) return 0.0
        val pct = minDepositPercent.coerceIn(MIN_DEPOSIT_PERCENT, MAX_DEPOSIT_PERCENT)
        // Round up to the nearest cent so buyer never falls short of the configured minimum %
        return ceil(totalUsd * (pct / 100.0) * 100.0) / 100.0
    }

    fun isValidChatId(raw: String): Boolean {
        val cleaned = raw.trim()
        return cleaned.matches(Regex("^-?\\d{4,20}$"))
    }

    fun parseAdminChatIds(rawInput: String): List<String> =
        rawInput
            .split(",", ";", "\n", " ")
            .map { it.trim() }
            .filter { it.isNotBlank() && isValidChatId(it) }
            .distinct()
            .take(MAX_ADMIN_CHAT_IDS)

    fun validateConfig(config: TelegramConfig): String? {
        if (config.minLayawayDepositPercent < MIN_DEPOSIT_PERCENT ||
            config.minLayawayDepositPercent > MAX_DEPOSIT_PERCENT
        ) {
            return "El porcentaje mínimo de abono debe estar entre 1% y 99%."
        }
        val hasPagoMovil = config.pagoMovilBank.isNotBlank() &&
            config.pagoMovilPhone.isNotBlank() &&
            config.pagoMovilTaxId.isNotBlank()
        val hasTransfer = config.transferBank.isNotBlank() &&
            config.transferAccountNumber.isNotBlank() &&
            config.transferTaxId.isNotBlank()
        if (config.enabled && !hasPagoMovil && !hasTransfer) {
            return "Configura al menos Pago Móvil o Transferencia antes de activar el bot."
        }
        if (config.enabled && config.adminChatIds.isEmpty()) {
            return "Agrega al menos un Chat ID de administrador para recibir alertas de pedidos."
        }
        if (config.adminChatIds.any { !isValidChatId(it) }) {
            return "Todos los Chat IDs deben ser numéricos (ej. 123456789 o -1001234567890)."
        }
        if (config.businessSector.trim().length > 100) {
            return "El rubro no debe superar los 100 caracteres."
        }
        if (config.businessHours.trim().length > 200) {
            return "El horario de atención no debe superar los 200 caracteres."
        }
        if (config.returnPolicy.trim().length > 400) {
            return "La política de devoluciones no debe superar los 400 caracteres."
        }
        if (config.advisorContact.trim().length > 160) {
            return "El contacto del asesor no debe superar los 160 caracteres."
        }
        if (config.pickupInfo.trim().length > 240) {
            return "La nota de entrega personal no debe superar los 240 caracteres."
        }
        return null
    }

    fun filterOrders(
        orders: List<TelegramOrder>,
        statusFilter: TelegramOrderStatus?,
        query: String,
    ): List<TelegramOrder> {
        val trimmed = query.trim().lowercase()
        return orders.filter { order ->
            val matchesStatus = statusFilter == null || order.status == statusFilter.name
            val matchesQuery = trimmed.isEmpty() ||
                order.folioNumber.lowercase().contains(trimmed) ||
                order.customerName.lowercase().contains(trimmed) ||
                order.paymentReference.lowercase().contains(trimmed) ||
                order.payerPhone.lowercase().contains(trimmed) ||
                (order.telegramUsername?.lowercase()?.contains(trimmed) == true)
            matchesStatus && matchesQuery
        }
    }

    fun canApprove(order: TelegramOrder): Boolean =
        order.status == TelegramOrderStatus.PENDING_PAYMENT.name

    fun canReject(order: TelegramOrder): Boolean =
        order.status == TelegramOrderStatus.PENDING_PAYMENT.name

    fun buildPaymentReferenceSummary(order: TelegramOrder): String {
        val methodShort = if (order.paymentMethod == "TRANSFER") "TRANSFER" else "PAGO_MOVIL"
        return "$methodShort Ref:${order.paymentReference} Tel:${order.payerPhone}".take(120)
    }

    fun validateRejectionReason(reason: String): String =
        reason.trim().ifBlank { "Comprobante no verificado o datos incorrectos." }.take(300)
}
