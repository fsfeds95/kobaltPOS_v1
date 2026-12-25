package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TelegramOrderType(val label: String) {
    FULL_SALE("Compra completa"),
    LAYAWAY("Apartado"),
}

enum class TelegramOrderStatus(val label: String) {
    PENDING_PAYMENT("Pendiente"),
    APPROVED("Aprobado"),
    REJECTED("Rechazado"),
}

enum class TelegramPaymentMethod(val label: String) {
    PAGO_MOVIL("Pago Móvil"),
    TRANSFER("Transferencia"),
}

@Keep
@IgnoreExtraProperties
data class TelegramConfig(
    @DocumentId val id: String = "settings",
    val storeId: String = "",
    val memberUids: List<String> = emptyList(),
    val enabled: Boolean = false,
    val minLayawayDepositPercent: Double = 30.0,
    val pagoMovilBank: String = "",
    val pagoMovilPhone: String = "",
    val pagoMovilTaxId: String = "",
    val pagoMovilHolder: String = "",
    val transferBank: String = "",
    val transferAccountNumber: String = "",
    val transferAccountType: String = "Corriente",
    val transferTaxId: String = "",
    val transferHolder: String = "",
    val adminChatIds: List<String> = emptyList(),
    val botUsername: String = "",
    val hasBotToken: Boolean = false,
    val assistantEnabled: Boolean = true,
    val businessSector: String = "",
    val businessHours: String = "",
    val returnPolicy: String = "",
    val advisorContact: String = "",
    val pickupInfo: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("storeId", storeId)
        put("memberUids", memberUids.distinct().take(25))
        put("enabled", enabled)
        put("minLayawayDepositPercent", minLayawayDepositPercent.coerceIn(1.0, 99.0))
        if (pagoMovilBank.isNotBlank()) put("pagoMovilBank", pagoMovilBank.trim().take(80))
        if (pagoMovilPhone.isNotBlank()) put("pagoMovilPhone", pagoMovilPhone.trim().take(40))
        if (pagoMovilTaxId.isNotBlank()) put("pagoMovilTaxId", pagoMovilTaxId.trim().take(40))
        if (pagoMovilHolder.isNotBlank()) put("pagoMovilHolder", pagoMovilHolder.trim().take(120))
        if (transferBank.isNotBlank()) put("transferBank", transferBank.trim().take(80))
        if (transferAccountNumber.isNotBlank()) put("transferAccountNumber", transferAccountNumber.trim().take(60))
        if (transferAccountType.isNotBlank()) put("transferAccountType", transferAccountType.trim().take(40))
        if (transferTaxId.isNotBlank()) put("transferTaxId", transferTaxId.trim().take(40))
        if (transferHolder.isNotBlank()) put("transferHolder", transferHolder.trim().take(120))
        put("adminChatIds", adminChatIds.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(20))
        if (botUsername.isNotBlank()) put("botUsername", botUsername.trim().take(80))
        put("hasBotToken", hasBotToken)
        put("assistantEnabled", assistantEnabled)
        if (businessSector.isNotBlank()) put("businessSector", businessSector.trim().take(100))
        if (businessHours.isNotBlank()) put("businessHours", businessHours.trim().take(200))
        if (returnPolicy.isNotBlank()) put("returnPolicy", returnPolicy.trim().take(400))
        if (advisorContact.isNotBlank()) put("advisorContact", advisorContact.trim().take(160))
        if (pickupInfo.isNotBlank()) put("pickupInfo", pickupInfo.trim().take(240))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = buildMap {
        put("memberUids", memberUids.distinct().take(25))
        put("enabled", enabled)
        put("minLayawayDepositPercent", minLayawayDepositPercent.coerceIn(1.0, 99.0))
        put("pagoMovilBank", pagoMovilBank.trim().take(80))
        put("pagoMovilPhone", pagoMovilPhone.trim().take(40))
        put("pagoMovilTaxId", pagoMovilTaxId.trim().take(40))
        put("pagoMovilHolder", pagoMovilHolder.trim().take(120))
        put("transferBank", transferBank.trim().take(80))
        put("transferAccountNumber", transferAccountNumber.trim().take(60))
        put("transferAccountType", transferAccountType.trim().take(40))
        put("transferTaxId", transferTaxId.trim().take(40))
        put("transferHolder", transferHolder.trim().take(120))
        put("adminChatIds", adminChatIds.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(20))
        put("botUsername", botUsername.trim().take(80))
        put("hasBotToken", hasBotToken)
        put("assistantEnabled", assistantEnabled)
        put("businessSector", businessSector.trim().take(100))
        put("businessHours", businessHours.trim().take(200))
        put("returnPolicy", returnPolicy.trim().take(400))
        put("advisorContact", advisorContact.trim().take(160))
        put("pickupInfo", pickupInfo.trim().take(240))
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class TelegramBotSecret(
    @DocumentId val id: String = "bot",
    val storeId: String = "",
    val memberUids: List<String> = emptyList(),
    val botToken: String = "",
    val botUsername: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("storeId", storeId)
        put("memberUids", memberUids.distinct().take(25))
        put("botToken", botToken.trim())
        if (botUsername.isNotBlank()) put("botUsername", botUsername.trim().take(80))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = buildMap {
        put("memberUids", memberUids.distinct().take(25))
        put("botToken", botToken.trim())
        put("botUsername", botUsername.trim().take(80))
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class TelegramOrder(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val memberUids: List<String> = emptyList(),
    val folioNumber: String = "TG-0001",
    val orderType: String = TelegramOrderType.FULL_SALE.name,
    val status: String = TelegramOrderStatus.PENDING_PAYMENT.name,
    val telegramChatId: String = "",
    val telegramUserId: String? = null,
    val telegramUsername: String? = null,
    val customerName: String = "",
    val customerPhone: String? = null,
    val customerTaxId: String? = null,
    val currency: String = CurrencyType.USD.name,
    val exchangeRateUsed: Double = 45.0,
    val subtotalExclTax: Double = 0.0,
    val taxRatePercent: Double = 16.0,
    val taxAmount: Double = 0.0,
    val discountAmount: Double = 0.0,
    val totalAmountUsd: Double = 0.0,
    val totalCostUsd: Double = 0.0,
    val depositAmountUsd: Double = 0.0,
    val remainingBalanceUsd: Double = 0.0,
    val paymentMethod: String = TelegramPaymentMethod.PAGO_MOVIL.name,
    val paymentReference: String = "",
    val payerPhone: String = "",
    val proofImageUrl: String? = null,
    val proofTelegramFileId: String? = null,
    val items: List<SaleItem> = emptyList(),
    val stockReserved: Boolean = true,
    val buyerNotified: Boolean = false,
    val reviewedByUid: String? = null,
    val reviewedByName: String? = null,
    val rejectionReason: String? = null,
    val linkedSaleId: String? = null,
    val linkedLayawayId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val isPending: Boolean get() = status == TelegramOrderStatus.PENDING_PAYMENT.name
    val isLayaway: Boolean get() = orderType == TelegramOrderType.LAYAWAY.name
    val orderTypeLabel: String get() = TelegramOrderType.entries.firstOrNull { it.name == orderType }?.label ?: orderType
    val statusLabel: String get() = TelegramOrderStatus.entries.firstOrNull { it.name == status }?.label ?: status
    val paymentMethodLabel: String get() = TelegramPaymentMethod.entries.firstOrNull { it.name == paymentMethod }?.label ?: paymentMethod
}
