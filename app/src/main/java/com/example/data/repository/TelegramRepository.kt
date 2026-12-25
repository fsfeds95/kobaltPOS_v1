package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.AppNotification
import com.example.data.model.Layaway
import com.example.data.model.LayawayPayment
import com.example.data.model.LayawayStatus
import com.example.data.model.NotificationCategory
import com.example.data.model.PaymentMethodType
import com.example.data.model.Product
import com.example.data.model.Sale
import com.example.data.model.SaleStatusType
import com.example.data.model.Store
import com.example.data.model.TelegramBotSecret
import com.example.data.model.TelegramConfig
import com.example.data.model.TelegramOrder
import com.example.data.model.TelegramOrderStatus
import com.example.data.model.TelegramOrderType
import com.example.util.OperationType
import com.example.util.TelegramBotLogic
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

class TelegramRepository(
    private val db: FirebaseFirestore,
    private val appContext: Context,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        appContext = context.applicationContext,
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Usuario no autenticado con Google")

    fun observeTelegramConfig(storeId: String, uid: String): Flow<TelegramConfig?> = flow {
        val signedUid = requireUserId()
        check(signedUid == uid)
        val path = "stores/$storeId/telegram_config"
        emitAll(
            db.collection("stores").document(storeId).collection("telegram_config")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.firstOrNull { it.id == "settings" }
                        ?.toObject(TelegramConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeTelegramOrders(storeId: String, uid: String): Flow<List<TelegramOrder>> = flow {
        val signedUid = requireUserId()
        check(signedUid == uid)
        val path = "stores/$storeId/telegram_orders"
        emitAll(
            db.collection("stores").document(storeId).collection("telegram_orders")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(TelegramOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveTelegramConfig(store: Store, config: TelegramConfig) {
        val uid = requireUserId()
        val path = "stores/${store.id}/telegram_config/settings"
        val docRef = db.collection("stores").document(store.id)
            .collection("telegram_config").document("settings")
        val memberUids = (store.memberUids + uid).distinct().take(25)
        val normalized = config.copy(
            id = "settings",
            storeId = store.id,
            memberUids = memberUids,
            minLayawayDepositPercent = config.minLayawayDepositPercent.coerceIn(1.0, 99.0),
        )
        try {
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(normalized.toUpdateMap()).await()
            } else {
                docRef.set(normalized.toCreateMap()).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            throw e
        }
    }

    /**
     * Strictly Owner-only observer for `/stores/{storeId}/telegram_secrets/bot`.
     */
    fun observeTelegramBotSecret(storeId: String, uid: String): Flow<TelegramBotSecret?> = flow {
        val signedUid = requireUserId()
        check(signedUid == uid)
        val path = "stores/$storeId/telegram_secrets/bot"
        emitAll(
            db.collection("stores").document(storeId)
                .collection("telegram_secrets").document("bot")
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(TelegramBotSecret::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Calls Telegram Bot API `getMe` to validate the token and return its @username.
     */
    suspend fun verifyTelegramBotToken(rawToken: String): Result<String> = withContext(Dispatchers.IO) {
        val token = rawToken.trim()
        if (!TelegramBotLogic.isValidBotToken(token)) {
            return@withContext Result.failure(IllegalArgumentException("Formato de token inválido. Debe parecerse a 123456789:AAH..."))
        }
        try {
            val url = URL("https://api.telegram.org/bot$token/getMe")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            val json = JSONObject(body)
            if (code in 200..299 && json.optBoolean("ok", false)) {
                val username = json.optJSONObject("result")?.optString("username").orEmpty()
                Result.success(username)
            } else {
                val desc = json.optString("description", "Token rechazado por Telegram ($code)")
                Result.failure(IllegalArgumentException(desc))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException("No se pudo verificar el token con Telegram: ${e.localizedMessage}"))
        }
    }

    suspend fun saveTelegramBotSecret(store: Store, rawToken: String, botUsername: String) {
        val uid = requireUserId()
        val token = rawToken.trim()
        if (!TelegramBotLogic.isValidBotToken(token)) {
            throw IllegalArgumentException("Formato de token inválido.")
        }
        val path = "stores/${store.id}/telegram_secrets/bot"
        val storeRef = db.collection("stores").document(store.id)
        val secretRef = storeRef.collection("telegram_secrets").document("bot")
        val configRef = storeRef.collection("telegram_config").document("settings")
        val memberUids = (store.memberUids + uid).distinct().take(25)
        val cleanUsername = botUsername.trim().removePrefix("@").take(80)
        val secret = TelegramBotSecret(
            id = "bot",
            storeId = store.id,
            memberUids = memberUids,
            botToken = token,
            botUsername = cleanUsername,
        )
        try {
            val existingSecret = secretRef.get().await()
            if (existingSecret.exists()) {
                secretRef.update(secret.toUpdateMap()).await()
            } else {
                secretRef.set(secret.toCreateMap()).await()
            }
            // Mirror non-secret status metadata to telegram_config/settings so UI shows status without exposing token
            val existingConfig = configRef.get().await()
            if (existingConfig.exists()) {
                configRef.update(
                    mapOf(
                        "hasBotToken" to true,
                        "botUsername" to cleanUsername,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            throw e
        }
    }

    suspend fun deleteTelegramBotSecret(store: Store) {
        requireUserId()
        val path = "stores/${store.id}/telegram_secrets/bot"
        val storeRef = db.collection("stores").document(store.id)
        val secretRef = storeRef.collection("telegram_secrets").document("bot")
        val configRef = storeRef.collection("telegram_config").document("settings")
        try {
            secretRef.delete().await()
            val existingConfig = configRef.get().await()
            if (existingConfig.exists()) {
                configRef.update(
                    mapOf(
                        "hasBotToken" to false,
                        "botUsername" to "",
                        "enabled" to false,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            throw e
        }
    }

    /**
     * Atomically approves a PENDING_PAYMENT Telegram order.
     * Creates a real Sale (for FULL_SALE) or Layaway (for LAYAWAY) WITHOUT double-deducting stock,
     * because stock was already reserved when the order was submitted from Telegram.
     */
    suspend fun approveTelegramOrder(
        store: Store,
        order: TelegramOrder,
        reviewerName: String,
    ) {
        val uid = requireUserId()
        val storeRef = db.collection("stores").document(store.id)
        val orderRef = storeRef.collection("telegram_orders").document(order.id)
        val memberUids = (store.memberUids + order.memberUids + uid).distinct().take(25)
        val nowMillis = System.currentTimeMillis()
        val refSummary = TelegramBotLogic.buildPaymentReferenceSummary(order)

        try {
            db.runTransaction { tx ->
                val snap = tx.get(orderRef)
                val live = snap.toObject(TelegramOrder::class.java)
                    ?: throw IllegalStateException("El pedido de Telegram ya no existe.")
                if (live.status != TelegramOrderStatus.PENDING_PAYMENT.name) {
                    throw IllegalStateException("Este pedido ya fue revisado (${live.statusLabel}).")
                }

                val isLayaway = live.orderType == TelegramOrderType.LAYAWAY.name
                val customerId = live.telegramChatId.takeIf { it.isNotBlank() }?.let { "tg_$it" } ?: "consumidor_final"

                if (isLayaway) {
                    val layawayRef = storeRef.collection("layaways").document()
                    val payment = LayawayPayment(
                        paymentId = "tg_${UUID.randomUUID().toString().take(8)}",
                        amountUsd = live.depositAmountUsd,
                        paymentMethod = PaymentMethodType.MOBILE_PAY.name,
                        reference = refSummary,
                        collectedByUid = uid,
                        collectedByName = reviewerName.ifBlank { "Equipo" },
                        createdAtMillis = nowMillis,
                    )
                    val layaway = Layaway(
                        storeId = store.id,
                        memberUids = memberUids,
                        folioNumber = live.folioNumber,
                        createdByUid = uid,
                        createdByName = reviewerName.ifBlank { "Equipo" },
                        customerId = customerId,
                        customerName = live.customerName.ifBlank { "Cliente Telegram" },
                        customerPhone = live.customerPhone?.takeIf { it.isNotBlank() } ?: live.payerPhone,
                        currency = live.currency,
                        exchangeRateUsed = live.exchangeRateUsed,
                        subtotalExclTax = live.subtotalExclTax,
                        taxRatePercent = live.taxRatePercent,
                        taxAmount = live.taxAmount,
                        discountAmount = live.discountAmount,
                        totalAmountUsd = live.totalAmountUsd.coerceAtLeast(0.01),
                        paidAmountUsd = live.depositAmountUsd,
                        remainingBalanceUsd = live.remainingBalanceUsd.coerceAtLeast(0.0),
                        totalCostUsd = live.totalCostUsd,
                        status = LayawayStatus.OPEN.name,
                        linkedTelegramOrderId = order.id,
                        items = live.items,
                        payments = listOf(payment),
                    )
                    tx.set(layawayRef, layaway.toCreateMap())
                    tx.update(
                        orderRef,
                        mapOf(
                            "status" to TelegramOrderStatus.APPROVED.name,
                            "reviewedByUid" to uid,
                            "reviewedByName" to reviewerName.ifBlank { "Equipo" }.take(100),
                            "linkedLayawayId" to layawayRef.id,
                            "buyerNotified" to false,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                } else {
                    val saleRef = storeRef.collection("sales").document()
                    val grossProfit = TelegramBotLogic.round2(live.subtotalExclTax - live.totalCostUsd)
                    val sale = Sale(
                        storeId = store.id,
                        memberUids = memberUids,
                        folioNumber = live.folioNumber,
                        cashierUid = uid,
                        cashierName = reviewerName.ifBlank { "Equipo" },
                        customerId = customerId,
                        customerName = live.customerName.ifBlank { "Cliente Telegram" },
                        currency = live.currency,
                        exchangeRateUsed = live.exchangeRateUsed,
                        subtotalExclTax = live.subtotalExclTax,
                        taxRatePercent = live.taxRatePercent,
                        taxAmount = live.taxAmount,
                        discountAmount = live.discountAmount,
                        totalAmount = live.totalAmountUsd,
                        totalCostUsd = live.totalCostUsd,
                        grossProfitUsd = grossProfit,
                        paymentMethod = PaymentMethodType.MOBILE_PAY.name,
                        amountTendered = live.depositAmountUsd,
                        changeAmount = 0.0,
                        paymentReference = refSummary,
                        status = SaleStatusType.COMPLETED.name,
                        items = live.items,
                    )
                    tx.set(saleRef, sale.toCreateMap())
                    tx.update(
                        orderRef,
                        mapOf(
                            "status" to TelegramOrderStatus.APPROVED.name,
                            "reviewedByUid" to uid,
                            "reviewedByName" to reviewerName.ifBlank { "Equipo" }.take(100),
                            "linkedSaleId" to saleRef.id,
                            "buyerNotified" to false,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }

                val notifRef = storeRef.collection("notifications").document()
                val notif = AppNotification(
                    storeId = store.id,
                    memberUids = memberUids,
                    type = NotificationCategory.SALE.name,
                    title = if (isLayaway) "Apartado Telegram aprobado" else "Venta Telegram aprobada",
                    message = "Pedido ${live.folioNumber} de ${live.customerName} aprobado por $reviewerName.",
                )
                tx.set(notifRef, notif.toCreateMap())
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "stores/${store.id}/telegram_orders/${order.id}")
            throw e
        }
    }

    /**
     * Atomically rejects a PENDING_PAYMENT Telegram order and restores reserved stock.
     */
    suspend fun rejectTelegramOrder(
        store: Store,
        order: TelegramOrder,
        reviewerName: String,
        reason: String,
    ) {
        val uid = requireUserId()
        val storeRef = db.collection("stores").document(store.id)
        val orderRef = storeRef.collection("telegram_orders").document(order.id)
        val cleanReason = TelegramBotLogic.validateRejectionReason(reason)

        try {
            db.runTransaction { tx ->
                val snap = tx.get(orderRef)
                val live = snap.toObject(TelegramOrder::class.java)
                    ?: throw IllegalStateException("El pedido de Telegram ya no existe.")
                if (live.status != TelegramOrderStatus.PENDING_PAYMENT.name) {
                    throw IllegalStateException("Este pedido ya fue revisado (${live.statusLabel}).")
                }

                // Restore stock only if it was reserved when submitted
                if (live.stockReserved) {
                    val itemsByProduct = live.items.groupBy { it.productId }.filterKeys { it.isNotBlank() }
                    for ((productId, prodItems) in itemsByProduct) {
                        val prodRef = storeRef.collection("products").document(productId)
                        val prodSnap = tx.get(prodRef)
                        if (!prodSnap.exists()) continue
                        val prod = prodSnap.toObject(Product::class.java) ?: continue
                        if (prod.hasVariants && prod.variants.isNotEmpty()) {
                            val updatedVariants = prod.variants.map { variant ->
                                val restoreQty = prodItems
                                    .filter { it.variantId == variant.variantId }
                                    .sumOf { it.quantity.coerceAtLeast(0) }
                                if (restoreQty > 0) variant.copy(stock = variant.stock + restoreQty) else variant
                            }
                            val newTotal = updatedVariants.sumOf { it.stock.coerceAtLeast(0) }
                            tx.update(
                                prodRef,
                                mapOf(
                                    "variants" to updatedVariants.map { it.toMap() },
                                    "totalStock" to newTotal,
                                    "updatedAt" to FieldValue.serverTimestamp(),
                                )
                            )
                        } else {
                            val restoreQty = prodItems.sumOf { it.quantity.coerceAtLeast(0) }
                            tx.update(
                                prodRef,
                                mapOf(
                                    "totalStock" to (prod.totalStock + restoreQty),
                                    "updatedAt" to FieldValue.serverTimestamp(),
                                )
                            )
                        }
                    }
                }

                tx.update(
                    orderRef,
                    mapOf(
                        "status" to TelegramOrderStatus.REJECTED.name,
                        "stockReserved" to false,
                        "reviewedByUid" to uid,
                        "reviewedByName" to reviewerName.ifBlank { "Equipo" }.take(100),
                        "rejectionReason" to cleanReason,
                        "buyerNotified" to false,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "stores/${store.id}/telegram_orders/${order.id}")
            throw e
        }
    }
}
