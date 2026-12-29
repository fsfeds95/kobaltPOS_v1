package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.local.CachedSaleEntity
import com.example.data.local.EncryptedBackupEntity
import com.example.data.local.KobaltDatabase
import com.example.data.model.AppNotification
import com.example.data.model.CartItem
import com.example.data.model.Coupon
import com.example.data.model.Customer
import com.example.data.model.DiscountType
import com.example.data.model.Layaway
import com.example.data.model.LayawayPayment
import com.example.data.model.LayawayStatus
import com.example.data.model.NotificationCategory
import com.example.data.model.PaymentMethodType
import com.example.data.model.PaymentSplit
import com.example.data.model.Product
import com.example.data.model.Sale
import com.example.data.model.SaleItem
import com.example.data.model.SaleStatusType
import com.example.data.model.Store
import com.example.util.CommercialCalculations
import com.example.util.CouponUtils
import com.example.util.CryptoAes256
import com.example.util.NotificationHelper
import com.example.util.OperationType
import com.example.util.StoreResetCategory
import com.example.util.StoreResetLogic
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

class PosRepository(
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

    private val cacheDao by lazy { KobaltDatabase.getInstance(appContext).cacheDao() }

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Usuario no autenticado con Google")

    fun observeCustomers(storeId: String, uid: String): Flow<List<Customer>> = flow {
        val signedUid = requireUserId()
        check(signedUid == uid)
        val path = "stores/$storeId/customers"
        emitAll(
            db.collection("stores").document(storeId).collection("customers")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Customer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .catch { error ->
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSales(storeId: String, uid: String): Flow<List<Sale>> = flow {
        val signedUid = requireUserId()
        check(signedUid == uid)
        val path = "stores/$storeId/sales"
        emitAll(
            db.collection("stores").document(storeId).collection("sales")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    val sales = snapshot.toObjects(
                        Sale::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    runCatching { syncSalesToRoom(storeId, sales) }
                    sales
                }
                .catch { error ->
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeNotifications(storeId: String, uid: String): Flow<List<AppNotification>> = flow {
        val signedUid = requireUserId()
        check(signedUid == uid)
        val path = "stores/$storeId/notifications"
        emitAll(
            db.collection("stores").document(storeId).collection("notifications")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AppNotification::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeEncryptedBackups(storeId: String): Flow<List<EncryptedBackupEntity>> =
        cacheDao.observeBackups(storeId)

    fun observeLayaways(storeId: String, uid: String): Flow<List<Layaway>> = flow {
        val signedUid = requireUserId()
        check(signedUid == uid)
        emitAll(
            db.collection("stores").document(storeId).collection("layaways")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Layaway::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val isDenied = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .any { it.code == FirebaseFirestoreException.Code.PERMISSION_DENIED }
                    if (isDenied) {
                        emit(emptyList())
                    } else {
                        if (auth.currentUser?.uid == uid) {
                            handleFirestoreError(error, OperationType.LIST, "stores/$storeId/layaways")
                        }
                        throw error
                    }
                }
        )
    }

    fun observeCoupons(storeId: String, uid: String): Flow<List<Coupon>> = flow {
        val signedUid = requireUserId()
        check(signedUid == uid)
        val path = "stores/$storeId/coupons"
        emitAll(
            db.collection("stores").document(storeId).collection("coupons")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Coupon::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<Coupon> { it.active }
                            .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    )
                }
                .catch { error ->
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveCoupon(
        store: Store,
        existingCoupon: Coupon?,
        existingCoupons: List<Coupon>,
        code: String,
        discountPercent: Double,
        active: Boolean,
        maxUses: Int?,
        maxUsesPerUser: Int?,
        expiresAtMillis: Long?,
    ): Result<Coupon> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanCode = CouponUtils.sanitizeCouponCode(code)
        val path = if (existingCoupon == null) {
            "stores/${store.id}/coupons"
        } else {
            "stores/${store.id}/coupons/${existingCoupon.id}"
        }
        return try {
            require(store.ownerUid == uid) { "Solo el dueño de la tienda puede crear o editar cupones" }
            require(CouponUtils.isValidCouponCodeFormat(cleanCode)) {
                "El código debe tener entre 2 y 32 caracteres válidos (A-Z, 0-9, '-', '_')"
            }
            val cleanPercent = discountPercent.coerceIn(0.0, 100.0)
            require(cleanPercent > 0.0) { "El porcentaje de descuento debe ser mayor a 0%" }
            require(maxUses == null || maxUses in 1..1_000_000) {
                "El límite total de usos debe ser al menos 1"
            }
            require(maxUsesPerUser == null || maxUsesPerUser in 1..2) {
                "El límite por usuario debe ser sin límite, 1 o 2 veces"
            }
            val duplicate = existingCoupons.any {
                it.id != existingCoupon?.id && CouponUtils.sanitizeCouponCode(it.code) == cleanCode
            }
            require(!duplicate) { "Ya existe un cupón con el código $cleanCode" }

            val storeRef = db.collection("stores").document(store.id)
            val memberUids = (store.memberUids + uid).distinct().take(25)

            if (existingCoupon == null) {
                val docRef = storeRef.collection("coupons").document()
                val coupon = Coupon(
                    id = docRef.id,
                    storeId = store.id,
                    memberUids = memberUids,
                    code = cleanCode,
                    discountPercent = cleanPercent,
                    active = active,
                    maxUses = maxUses,
                    usedCount = 0,
                    maxUsesPerUser = maxUsesPerUser,
                    userUsageCounts = emptyMap(),
                    expiresAtMillis = expiresAtMillis,
                    createdByUid = uid,
                )
                docRef.set(coupon.toCreateMap()).await()
                Result.success(coupon)
            } else {
                require(maxUses == null || maxUses >= existingCoupon.usedCount) {
                    "El límite total ($maxUses) no puede ser menor a los usos actuales (${existingCoupon.usedCount})"
                }
                val updates = mutableMapOf<String, Any>(
                    "memberUids" to memberUids,
                    "code" to cleanCode,
                    "discountPercent" to cleanPercent,
                    "active" to active,
                    "maxUses" to (maxUses ?: FieldValue.delete()),
                    "maxUsesPerUser" to (maxUsesPerUser ?: FieldValue.delete()),
                    "expiresAtMillis" to (expiresAtMillis?.takeIf { it > 0L } ?: FieldValue.delete()),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                storeRef.collection("coupons").document(existingCoupon.id).update(updates).await()
                Result.success(
                    existingCoupon.copy(
                        memberUids = memberUids,
                        code = cleanCode,
                        discountPercent = cleanPercent,
                        active = active,
                        maxUses = maxUses,
                        maxUsesPerUser = maxUsesPerUser,
                        expiresAtMillis = expiresAtMillis,
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingCoupon == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleCouponActive(store: Store, coupon: Coupon, active: Boolean): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "stores/${store.id}/coupons/${coupon.id}"
        return try {
            require(store.ownerUid == uid) { "Solo el dueño puede activar o pausar cupones" }
            db.collection("stores").document(store.id)
                .collection("coupons").document(coupon.id)
                .update(
                    mapOf(
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCoupon(store: Store, couponId: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "stores/${store.id}/coupons/$couponId"
        return try {
            require(store.ownerUid == uid) { "Solo el dueño puede eliminar cupones" }
            db.collection("stores").document(store.id)
                .collection("coupons").document(couponId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createCustomer(
        store: Store,
        name: String,
        phone: String?,
        email: String?,
        taxId: String?,
        vip: Boolean,
        address: String? = null,
        notes: String? = null,
    ): Result<Customer> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) {
            return Result.failure(IllegalArgumentException("El nombre del cliente es obligatorio"))
        }
        val docRef = db.collection("stores").document(store.id).collection("customers").document()
        val path = docRef.path
        return try {
            val memberUids = (store.memberUids + uid).distinct().take(25)
            val customer = Customer(
                id = docRef.id,
                storeId = store.id,
                memberUids = memberUids,
                name = trimmedName.take(120),
                phone = phone?.trim()?.takeIf { it.isNotBlank() }?.take(40),
                email = email?.trim()?.takeIf { it.isNotBlank() }?.take(200),
                taxId = taxId?.trim()?.takeIf { it.isNotBlank() }?.take(40),
                address = address?.trim()?.takeIf { it.isNotBlank() }?.take(300),
                notes = notes?.trim()?.takeIf { it.isNotBlank() }?.take(1000),
                vip = vip,
            )
            docRef.set(customer.toCreateMap()).await()
            Result.success(customer)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCustomer(
        storeId: String,
        customerId: String,
        name: String,
        phone: String?,
        email: String?,
        taxId: String?,
        address: String?,
        notes: String?,
        vip: Boolean,
    ): Result<Unit> {
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) {
            return Result.failure(IllegalArgumentException("El nombre del cliente es obligatorio"))
        }
        val docRef = db.collection("stores").document(storeId).collection("customers").document(customerId)
        val path = docRef.path
        return try {
            val cleanPhone = phone?.trim()?.takeIf { it.isNotBlank() }?.take(40)
            val cleanEmail = email?.trim()?.takeIf { it.isNotBlank() }?.take(200)
            val cleanTaxId = taxId?.trim()?.takeIf { it.isNotBlank() }?.take(40)
            val cleanAddress = address?.trim()?.takeIf { it.isNotBlank() }?.take(300)
            val cleanNotes = notes?.trim()?.takeIf { it.isNotBlank() }?.take(1000)

            val updates = mapOf<String, Any>(
                "name" to trimmedName.take(120),
                "phone" to (cleanPhone ?: FieldValue.delete()),
                "email" to (cleanEmail ?: FieldValue.delete()),
                "taxId" to (cleanTaxId ?: FieldValue.delete()),
                "address" to (cleanAddress ?: FieldValue.delete()),
                "notes" to (cleanNotes ?: FieldValue.delete()),
                "vip" to vip,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomer(
        storeId: String,
        customerId: String,
    ): Result<Unit> {
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = db.collection("stores").document(storeId).collection("customers").document(customerId)
        val path = docRef.path
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun completeSale(
        store: Store,
        cashierName: String,
        customer: Customer?,
        cartItems: List<CartItem>,
        allProducts: List<Product>,
        paymentMethod: PaymentMethodType,
        amountTendered: Double,
        discountAmount: Double,
        discountType: DiscountType = DiscountType.FIXED,
        discountPercent: Double = 0.0,
        appliedCoupon: Coupon? = null,
        paymentReference: String?,
        paymentSplits: List<PaymentSplit> = emptyList(),
        folioNumber: String,
        lowStockAlertsEnabled: Boolean,
    ): Result<Sale> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        require(cartItems.isNotEmpty()) { "El carrito está vacío" }

        val storeRef = db.collection("stores").document(store.id)
        val saleRef = storeRef.collection("sales").document()
        val path = saleRef.path

        return try {
            val memberUids = (store.memberUids + uid).distinct().take(25)
            val taxRate = store.taxRatePercent.coerceIn(0.0, 100.0)

            var subtotal = 0.0
            var taxTotal = 0.0
            var totalCostUsd = 0.0
            val saleItems = cartItems.map { ci ->
                val lineSub = ci.unitPriceExclTax * ci.quantity
                val lineTax = if (ci.product.taxExempt) 0.0 else lineSub * (taxRate / 100.0)
                val unitCost = ci.unitCostUsd.coerceAtLeast(0.0)
                subtotal += lineSub
                taxTotal += lineTax
                totalCostUsd += unitCost * ci.quantity
                SaleItem(
                    productId = ci.product.id,
                    variantId = ci.variant?.variantId ?: "",
                    productName = ci.product.name,
                    sku = ci.product.sku,
                    size = ci.variant?.size ?: "",
                    colorName = ci.variant?.colorName ?: "",
                    quantity = ci.quantity,
                    unitPriceExclTax = ci.unitPriceExclTax,
                    originalUnitPriceExclTax = if (ci.hasProductDiscount) ci.originalUnitPriceExclTax else 0.0,
                    productDiscountPercent = if (ci.hasProductDiscount) ci.productDiscountPercent else 0.0,
                    productDiscountUsd = if (ci.hasProductDiscount) ci.productDiscountPerUnitUsd * ci.quantity else 0.0,
                    unitCostUsd = unitCost,
                    lineTotal = lineSub + lineTax,
                )
            }

            val grossBeforeDiscount = (subtotal + taxTotal).coerceAtLeast(0.0)
            val cleanDiscount = discountAmount.coerceIn(0.0, grossBeforeDiscount)
            val effectivePercent = if (discountType == DiscountType.PERCENT) {
                discountPercent.coerceIn(0.0, 100.0)
            } else if (grossBeforeDiscount > 0.0) {
                ((cleanDiscount / grossBeforeDiscount) * 100.0).coerceIn(0.0, 100.0)
            } else {
                0.0
            }
            val grandTotal = (grossBeforeDiscount - cleanDiscount).coerceAtLeast(0.0)
            val netRevenueExclTax = (subtotal - (cleanDiscount * (if (grossBeforeDiscount > 0.0) subtotal / grossBeforeDiscount else 1.0)))
                .coerceAtLeast(0.0)
            val grossProfitUsd = netRevenueExclTax - totalCostUsd

            val cleanSplits = paymentSplits.filter { it.amountUsd > 0.0 && it.originalAmount > 0.0 }
            val splitEval = if (paymentMethod == PaymentMethodType.MIXED && cleanSplits.isNotEmpty()) {
                CommercialCalculations.evaluateMixedPayments(cleanSplits, grandTotal)
            } else {
                null
            }
            val tendered = when {
                splitEval != null -> splitEval.totalPaidUsd.coerceAtLeast(grandTotal)
                paymentMethod == PaymentMethodType.CASH || paymentMethod == PaymentMethodType.MIXED ->
                    amountTendered.coerceAtLeast(grandTotal)
                else -> grandTotal
            }
            val change = splitEval?.changeUsd ?: (tendered - grandTotal).coerceAtLeast(0.0)
            val resolvedRef = paymentReference?.trim()?.takeIf { it.isNotBlank() }
                ?: cleanSplits.mapNotNull { it.reference?.trim()?.takeIf { r -> r.isNotBlank() } }
                    .distinct()
                    .joinToString(" / ")
                    .takeIf { it.isNotBlank() }

            val sale = Sale(
                id = saleRef.id,
                storeId = store.id,
                memberUids = memberUids,
                folioNumber = folioNumber,
                cashierUid = uid,
                cashierName = cashierName.ifBlank { "Cajero" },
                customerId = customer?.id?.takeIf { it.isNotBlank() } ?: "consumidor_final",
                customerName = customer?.name?.takeIf { it.isNotBlank() } ?: "Consumidor final",
                currency = store.primaryCurrency,
                exchangeRateUsed = store.exchangeRateBsPerUsd,
                subtotalExclTax = subtotal,
                taxRatePercent = taxRate,
                taxAmount = taxTotal,
                discountType = if (appliedCoupon != null) DiscountType.PERCENT.name else discountType.name,
                discountPercent = effectivePercent,
                discountAmount = cleanDiscount,
                couponId = appliedCoupon?.id,
                couponCode = appliedCoupon?.code,
                totalAmount = grandTotal,
                totalCostUsd = totalCostUsd,
                grossProfitUsd = grossProfitUsd,
                paymentMethod = paymentMethod.name,
                amountTendered = tendered,
                changeAmount = change,
                paymentReference = resolvedRef,
                paymentSplits = if (paymentMethod == PaymentMethodType.MIXED) cleanSplits else emptyList(),
                status = SaleStatusType.COMPLETED.name,
                items = saleItems,
            )

            // Prepare stock updates & notification payloads
            val groupedByProduct = cartItems.groupBy { it.product.id }
            val lowStockTriggers = mutableListOf<Triple<String, Int, Product>>()
            val productUpdates = groupedByProduct.map { (productId, itemsForProduct) ->
                val product = allProducts.firstOrNull { it.id == productId } ?: itemsForProduct.first().product
                val productRef = storeRef.collection("products").document(productId)
                val updateMap = if (product.hasVariants && product.variants.isNotEmpty()) {
                    val updatedVariants = product.variants.map { variant ->
                        val soldQty = itemsForProduct
                            .filter { it.variant?.variantId == variant.variantId }
                            .sumOf { it.quantity }
                        val newStock = (variant.stock - soldQty).coerceAtLeast(0)
                        if (soldQty > 0 && newStock <= product.lowStockThreshold) {
                            lowStockTriggers.add(Triple("${product.name} • ${variant.size} • ${variant.colorName}", newStock, product))
                        }
                        variant.copy(stock = newStock)
                    }
                    val newTotal = updatedVariants.sumOf { it.stock }
                    mapOf(
                        "memberUids" to memberUids,
                        "variants" to updatedVariants.map { it.toMap() },
                        "totalStock" to newTotal,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                } else {
                    val soldQty = itemsForProduct.sumOf { it.quantity }
                    val newTotal = (product.totalStock - soldQty).coerceAtLeast(0)
                    if (newTotal <= product.lowStockThreshold) {
                        lowStockTriggers.add(Triple(product.name, newTotal, product))
                    }
                    mapOf(
                        "memberUids" to memberUids,
                        "totalStock" to newTotal,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                }
                productRef to updateMap
            }

            val custRef = if (customer != null && customer.id.isNotBlank()) {
                storeRef.collection("customers").document(customer.id)
            } else null
            val custUpdateMap = mapOf(
                "memberUids" to memberUids,
                "totalSpent" to FieldValue.increment(grandTotal),
                "purchasesCount" to FieldValue.increment(1L),
                "lastPurchaseAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            val saleNotifRef = storeRef.collection("notifications").document()
            val currencySym = if (store.primaryCurrency == "BS") "Bs " else "$"
            val saleNotif = AppNotification(
                storeId = store.id,
                memberUids = memberUids,
                type = NotificationCategory.SALE.name,
                title = "Venta #$folioNumber • ${sale.customerName}",
                message = "Cobro por $currencySym${"%.2f".format(Locale.US, grandTotal)} (${paymentMethod.label})",
                read = false,
            )

            val lowStockNotifs = if (lowStockAlertsEnabled) {
                lowStockTriggers.map { (label, stock, prod) ->
                    val alertRef = storeRef.collection("notifications").document()
                    val alert = AppNotification(
                        storeId = store.id,
                        memberUids = memberUids,
                        type = NotificationCategory.LOW_STOCK.name,
                        title = label.take(140),
                        message = "Quedan $stock unidades (mínimo ${prod.lowStockThreshold})",
                        productId = prod.id,
                        sku = prod.sku,
                        currentStock = stock,
                        minThreshold = prod.lowStockThreshold,
                        read = false,
                    )
                    alertRef to alert.toCreateMap()
                }
            } else emptyList()

            if (appliedCoupon != null) {
                val couponRef = storeRef.collection("coupons").document(appliedCoupon.id)
                db.runTransaction { tx ->
                    val couponSnap = tx.get(couponRef)
                    val liveCoupon = couponSnap.toObject(Coupon::class.java)
                        ?: throw IllegalStateException("El cupón ${appliedCoupon.code} ya no está disponible")
                    require(liveCoupon.active) { "El cupón ${liveCoupon.code} fue pausado" }
                    require(!liveCoupon.isExpired()) { "El cupón ${liveCoupon.code} ya venció" }
                    require(!liveCoupon.isExhausted()) { "El cupón ${liveCoupon.code} alcanzó su límite de usos" }
                    require(kotlin.math.abs(liveCoupon.discountPercent - appliedCoupon.discountPercent) < 0.01) {
                        "El porcentaje del cupón cambió; vuelve a aplicarlo"
                    }

                    val couponUpdates = buildMap<String, Any> {
                        put("usedCount", liveCoupon.usedCount + 1)
                        put("updatedAt", FieldValue.serverTimestamp())
                        val perUserCap = liveCoupon.maxUsesPerUser
                        if (perUserCap != null) {
                            val custKey = customer?.id?.takeIf { it.isNotBlank() && it != "consumidor_final" }
                                ?: throw IllegalStateException("Selecciona un cliente registrado para este cupón")
                            val prev = liveCoupon.userUsageCounts[custKey] ?: 0
                            require(prev < perUserCap) {
                                "${customer.name} ya alcanzó el máximo de $perUserCap uso(s) para ${liveCoupon.code}"
                            }
                            val nextCounts = liveCoupon.userUsageCounts.toMutableMap().apply {
                                put(custKey, prev + 1)
                            }
                            put("userUsageCounts", nextCounts)
                            put("lastUsageKey", custKey)
                        }
                    }

                    tx.update(couponRef, couponUpdates)
                    tx.set(saleRef, sale.toCreateMap())
                    productUpdates.forEach { (ref, map) -> tx.update(ref, map) }
                    if (custRef != null) tx.update(custRef, custUpdateMap)
                    tx.set(saleNotifRef, saleNotif.toCreateMap())
                    lowStockNotifs.forEach { (ref, map) -> tx.set(ref, map) }
                    null
                }.await()
            } else {
                val batch = db.batch()
                batch.set(saleRef, sale.toCreateMap())
                productUpdates.forEach { (ref, map) -> batch.update(ref, map) }
                if (custRef != null) batch.update(custRef, custUpdateMap)
                batch.set(saleNotifRef, saleNotif.toCreateMap())
                lowStockNotifs.forEach { (ref, map) -> batch.set(ref, map) }
                batch.commit().await()
            }

            if (lowStockAlertsEnabled) {
                lowStockTriggers.forEachIndexed { idx, (label, stock, prod) ->
                    NotificationHelper.showLowStockNotification(
                        context = appContext,
                        notificationId = (prod.id.hashCode() + idx),
                        title = "Stock bajo: $label",
                        message = "Quedan $stock unidades (mínimo ${prod.lowStockThreshold})",
                    )
                }
            }

            Result.success(sale)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun voidSale(
        store: Store,
        sale: Sale,
        allProducts: List<Product>,
    ): Result<Unit> {
        val path = "stores/${store.id}/sales/${sale.id}"
        return try {
            val uid = requireUserId()
            require(sale.status == SaleStatusType.COMPLETED.name) { "Esta venta ya fue anulada" }
            val memberUids = (store.memberUids + uid).distinct().take(25)
            val storeRef = db.collection("stores").document(store.id)
            val batch = db.batch()

            batch.update(
                storeRef.collection("sales").document(sale.id),
                mapOf(
                    "status" to SaleStatusType.VOIDED.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )

            // Restore inventory
            sale.items.groupBy { it.productId }.forEach { (productId, items) ->
                val product = allProducts.firstOrNull { it.id == productId } ?: return@forEach
                val productRef = storeRef.collection("products").document(productId)
                if (product.hasVariants && product.variants.isNotEmpty()) {
                    val restored = product.variants.map { variant ->
                        val qty = items.filter { it.variantId == variant.variantId }.sumOf { it.quantity }
                        variant.copy(stock = variant.stock + qty)
                    }
                    batch.update(
                        productRef,
                        mapOf(
                            "memberUids" to memberUids,
                            "variants" to restored.map { it.toMap() },
                            "totalStock" to restored.sumOf { it.stock },
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                } else {
                    val qty = items.sumOf { it.quantity }
                    batch.update(
                        productRef,
                        mapOf(
                            "memberUids" to memberUids,
                            "totalStock" to (product.totalStock + qty),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun exchangeSaleItemVariant(
        store: Store,
        saleId: String,
        itemIndex: Int,
        productId: String,
        sourceVariantId: String,
        targetVariantId: String,
        exchangeQty: Int,
    ): Result<Unit> {
        val path = "stores/${store.id}/sales/$saleId"
        return try {
            val uid = requireUserId()
            val memberUids = (store.memberUids + uid).distinct().take(25)
            val storeRef = db.collection("stores").document(store.id)
            val saleRef = storeRef.collection("sales").document(saleId)
            val productRef = storeRef.collection("products").document(productId)

            db.runTransaction { tx ->
                val saleSnap = tx.get(saleRef)
                val productSnap = tx.get(productRef)

                val sale = saleSnap.toObject(Sale::class.java)
                    ?: throw IllegalStateException("No se encontró la venta")
                if (sale.status != SaleStatusType.COMPLETED.name) {
                    throw IllegalStateException("Solo se pueden hacer cambios en ventas completadas")
                }

                val product = productSnap.toObject(Product::class.java)
                    ?: throw IllegalStateException("El producto ya no existe en el catálogo")

                val targetVariant = product.variants.firstOrNull { it.variantId == targetVariantId }
                    ?: throw IllegalStateException("La variante seleccionada no existe")

                val updatedVariants = com.example.util.SaleExchangeLogic.applyVariantExchangeToProduct(
                    product = product,
                    sourceVariantId = sourceVariantId,
                    targetVariantId = targetVariantId,
                    exchangeQty = exchangeQty,
                ).getOrThrow()

                val updatedItems = com.example.util.SaleExchangeLogic.applyVariantExchangeToItems(
                    items = sale.items,
                    itemIndex = itemIndex,
                    targetVariant = targetVariant,
                    exchangeQty = exchangeQty,
                ).getOrThrow()

                tx.update(
                    saleRef,
                    mapOf(
                        "items" to updatedItems.map { it.toMap() },
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                tx.update(
                    productRef,
                    mapOf(
                        "memberUids" to memberUids,
                        "variants" to updatedVariants.map { it.toMap() },
                        "totalStock" to updatedVariants.sumOf { it.stock },
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                null
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    data class LayawayPaymentResult(
        val layaway: Layaway,
        val completedSale: Sale?,
    )

    suspend fun createLayaway(
        store: Store,
        createdByName: String,
        customer: Customer,
        cartItems: List<CartItem>,
        allProducts: List<Product>,
        paymentMethod: PaymentMethodType,
        initialAmountUsd: Double,
        paymentReference: String?,
        paymentSplits: List<PaymentSplit>,
        discountAmount: Double,
        discountType: DiscountType,
        discountPercent: Double,
        appliedCoupon: Coupon? = null,
        dueDateMillis: Long?,
        folioNumber: String,
        lowStockAlertsEnabled: Boolean,
    ): Result<Layaway> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        require(cartItems.isNotEmpty()) { "El carrito está vacío" }
        require(customer.id.isNotBlank() && customer.id != "consumidor_final") {
            "Selecciona un cliente registrado para crear un apartado"
        }

        val storeRef = db.collection("stores").document(store.id)
        val layawayRef = storeRef.collection("layaways").document()
        val path = layawayRef.path

        return try {
            val memberUids = (store.memberUids + uid).distinct().take(25)
            val taxRate = store.taxRatePercent.coerceIn(0.0, 100.0)

            var subtotal = 0.0
            var taxTotal = 0.0
            var totalCostUsd = 0.0
            val saleItems = cartItems.map { ci ->
                val lineSub = ci.unitPriceExclTax * ci.quantity
                val lineTax = if (ci.product.taxExempt) 0.0 else lineSub * (taxRate / 100.0)
                val unitCost = ci.unitCostUsd.coerceAtLeast(0.0)
                subtotal += lineSub
                taxTotal += lineTax
                totalCostUsd += unitCost * ci.quantity
                SaleItem(
                    productId = ci.product.id,
                    variantId = ci.variant?.variantId ?: "",
                    productName = ci.product.name,
                    sku = ci.product.sku,
                    size = ci.variant?.size ?: "",
                    colorName = ci.variant?.colorName ?: "",
                    quantity = ci.quantity,
                    unitPriceExclTax = ci.unitPriceExclTax,
                    originalUnitPriceExclTax = if (ci.hasProductDiscount) ci.originalUnitPriceExclTax else 0.0,
                    productDiscountPercent = if (ci.hasProductDiscount) ci.productDiscountPercent else 0.0,
                    productDiscountUsd = if (ci.hasProductDiscount) ci.productDiscountPerUnitUsd * ci.quantity else 0.0,
                    unitCostUsd = unitCost,
                    lineTotal = lineSub + lineTax,
                )
            }

            val grossBeforeDiscount = (subtotal + taxTotal).coerceAtLeast(0.0)
            val cleanDiscount = discountAmount.coerceIn(0.0, grossBeforeDiscount)
            val effectivePercent = if (discountType == DiscountType.PERCENT) {
                discountPercent.coerceIn(0.0, 100.0)
            } else if (grossBeforeDiscount > 0.0) {
                ((cleanDiscount / grossBeforeDiscount) * 100.0).coerceIn(0.0, 100.0)
            } else {
                0.0
            }
            val grandTotal = (grossBeforeDiscount - cleanDiscount).coerceAtLeast(0.0)
            val cleanSplits = paymentSplits.filter { it.amountUsd > 0.0 && it.originalAmount > 0.0 }
            val resolvedPaidUsd = if (paymentMethod == PaymentMethodType.MIXED && cleanSplits.isNotEmpty()) {
                cleanSplits.sumOf { it.amountUsd }
            } else {
                initialAmountUsd.coerceAtLeast(0.0)
            }
            require(resolvedPaidUsd > 0.005) { "Ingresa un abono inicial mayor a cero" }
            require(resolvedPaidUsd < grandTotal - 0.005) {
                "El abono cubre el total completo; procesa una venta directa"
            }

            val resolvedRef = paymentReference?.trim()?.takeIf { it.isNotBlank() }
                ?: cleanSplits.mapNotNull { it.reference?.trim()?.takeIf { r -> r.isNotBlank() } }
                    .distinct()
                    .joinToString(" / ")
                    .takeIf { it.isNotBlank() }

            val initialPayment = LayawayPayment(
                paymentId = UUID.randomUUID().toString(),
                amountUsd = resolvedPaidUsd,
                paymentMethod = paymentMethod.name,
                paymentSplits = if (paymentMethod == PaymentMethodType.MIXED) cleanSplits else emptyList(),
                reference = resolvedRef,
                collectedByUid = uid,
                collectedByName = createdByName.ifBlank { "Administrador" },
                createdAtMillis = System.currentTimeMillis(),
            )

            val remaining = (grandTotal - resolvedPaidUsd).coerceAtLeast(0.0)
            val layaway = Layaway(
                id = layawayRef.id,
                storeId = store.id,
                memberUids = memberUids,
                folioNumber = folioNumber,
                createdByUid = uid,
                createdByName = createdByName.ifBlank { "Administrador" },
                customerId = customer.id,
                customerName = customer.name,
                customerPhone = customer.phone,
                currency = store.primaryCurrency,
                exchangeRateUsed = store.exchangeRateBsPerUsd,
                subtotalExclTax = subtotal,
                taxRatePercent = taxRate,
                taxAmount = taxTotal,
                discountType = if (appliedCoupon != null) DiscountType.PERCENT.name else discountType.name,
                discountPercent = effectivePercent,
                discountAmount = cleanDiscount,
                couponId = appliedCoupon?.id,
                couponCode = appliedCoupon?.code,
                totalAmountUsd = grandTotal,
                paidAmountUsd = resolvedPaidUsd,
                remainingBalanceUsd = remaining,
                totalCostUsd = totalCostUsd,
                dueDateMillis = dueDateMillis,
                status = LayawayStatus.OPEN.name,
                linkedSaleId = null,
                items = saleItems,
                payments = listOf(initialPayment),
            )

            // Reserve stock immediately upon creating layaway
            val groupedByProduct = cartItems.groupBy { it.product.id }
            val lowStockTriggers = mutableListOf<Triple<String, Int, Product>>()
            val productUpdates = groupedByProduct.map { (productId, itemsForProduct) ->
                val product = allProducts.firstOrNull { it.id == productId } ?: itemsForProduct.first().product
                val productRef = storeRef.collection("products").document(productId)
                val updateMap = if (product.hasVariants && product.variants.isNotEmpty()) {
                    val updatedVariants = product.variants.map { variant ->
                        val reservedQty = itemsForProduct
                            .filter { it.variant?.variantId == variant.variantId }
                            .sumOf { it.quantity }
                        val newStock = (variant.stock - reservedQty).coerceAtLeast(0)
                        if (reservedQty > 0 && newStock <= product.lowStockThreshold) {
                            lowStockTriggers.add(Triple("${product.name} • ${variant.size} • ${variant.colorName}", newStock, product))
                        }
                        variant.copy(stock = newStock)
                    }
                    mapOf(
                        "memberUids" to memberUids,
                        "variants" to updatedVariants.map { it.toMap() },
                        "totalStock" to updatedVariants.sumOf { it.stock },
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                } else {
                    val reservedQty = itemsForProduct.sumOf { it.quantity }
                    val newTotal = (product.totalStock - reservedQty).coerceAtLeast(0)
                    if (newTotal <= product.lowStockThreshold) {
                        lowStockTriggers.add(Triple(product.name, newTotal, product))
                    }
                    mapOf(
                        "memberUids" to memberUids,
                        "totalStock" to newTotal,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                }
                productRef to updateMap
            }

            val currencySym = if (store.primaryCurrency == "BS") "Bs " else "$"
            val scale = if (store.primaryCurrency == "BS") store.exchangeRateBsPerUsd else 1.0
            val notifRef = storeRef.collection("notifications").document()
            val notif = AppNotification(
                storeId = store.id,
                memberUids = memberUids,
                type = NotificationCategory.SALE.name,
                title = "Apartado #$folioNumber • ${customer.name}",
                message = "Abono inicial $currencySym${"%.2f".format(Locale.US, resolvedPaidUsd * scale)} • Restan $currencySym${"%.2f".format(Locale.US, remaining * scale)}",
                read = false,
            )

            val lowStockNotifs = if (lowStockAlertsEnabled) {
                lowStockTriggers.map { (label, stock, prod) ->
                    val alertRef = storeRef.collection("notifications").document()
                    val alert = AppNotification(
                        storeId = store.id,
                        memberUids = memberUids,
                        type = NotificationCategory.LOW_STOCK.name,
                        title = label.take(140),
                        message = "Quedan $stock unidades (mínimo ${prod.lowStockThreshold})",
                        productId = prod.id,
                        sku = prod.sku,
                        currentStock = stock,
                        minThreshold = prod.lowStockThreshold,
                        read = false,
                    )
                    alertRef to alert.toCreateMap()
                }
            } else emptyList()

            if (appliedCoupon != null) {
                val couponRef = storeRef.collection("coupons").document(appliedCoupon.id)
                db.runTransaction { tx ->
                    val couponSnap = tx.get(couponRef)
                    val liveCoupon = couponSnap.toObject(Coupon::class.java)
                        ?: throw IllegalStateException("El cupón ${appliedCoupon.code} ya no está disponible")
                    require(liveCoupon.active) { "El cupón ${liveCoupon.code} fue pausado" }
                    require(!liveCoupon.isExpired()) { "El cupón ${liveCoupon.code} ya venció" }
                    require(!liveCoupon.isExhausted()) { "El cupón ${liveCoupon.code} alcanzó su límite de usos" }
                    require(kotlin.math.abs(liveCoupon.discountPercent - appliedCoupon.discountPercent) < 0.01) {
                        "El porcentaje del cupón cambió; vuelve a aplicarlo"
                    }

                    val couponUpdates = buildMap<String, Any> {
                        put("usedCount", liveCoupon.usedCount + 1)
                        put("updatedAt", FieldValue.serverTimestamp())
                        val perUserCap = liveCoupon.maxUsesPerUser
                        if (perUserCap != null) {
                            val custKey = customer.id
                            val prev = liveCoupon.userUsageCounts[custKey] ?: 0
                            require(prev < perUserCap) {
                                "${customer.name} ya alcanzó el máximo de $perUserCap uso(s) para ${liveCoupon.code}"
                            }
                            val nextCounts = liveCoupon.userUsageCounts.toMutableMap().apply {
                                put(custKey, prev + 1)
                            }
                            put("userUsageCounts", nextCounts)
                            put("lastUsageKey", custKey)
                        }
                    }

                    tx.update(couponRef, couponUpdates)
                    tx.set(layawayRef, layaway.toCreateMap())
                    productUpdates.forEach { (ref, map) -> tx.update(ref, map) }
                    tx.set(notifRef, notif.toCreateMap())
                    lowStockNotifs.forEach { (ref, map) -> tx.set(ref, map) }
                    null
                }.await()
            } else {
                val batch = db.batch()
                batch.set(layawayRef, layaway.toCreateMap())
                productUpdates.forEach { (ref, map) -> batch.update(ref, map) }
                batch.set(notifRef, notif.toCreateMap())
                lowStockNotifs.forEach { (ref, map) -> batch.set(ref, map) }
                batch.commit().await()
            }

            if (lowStockAlertsEnabled) {
                lowStockTriggers.forEachIndexed { idx, (label, stock, prod) ->
                    NotificationHelper.showLowStockNotification(
                        context = appContext,
                        notificationId = (prod.id.hashCode() + idx),
                        title = "Stock bajo: $label",
                        message = "Quedan $stock unidades (mínimo ${prod.lowStockThreshold})",
                    )
                }
            }

            Result.success(layaway)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addLayawayPayment(
        store: Store,
        layaway: Layaway,
        collectedByName: String,
        paymentMethod: PaymentMethodType,
        singleAmountUsd: Double,
        reference: String?,
        paymentSplits: List<PaymentSplit>,
        nextSaleFolioNumber: String,
    ): Result<LayawayPaymentResult> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val path = "stores/${store.id}/layaways/${layaway.id}"
        return try {
            require(layaway.status == LayawayStatus.OPEN.name) { "Este apartado ya no está activo" }
            val memberUids = (store.memberUids + uid).distinct().take(25)
            val cleanSplits = paymentSplits.filter { it.amountUsd > 0.0 && it.originalAmount > 0.0 }
            val rawPaymentUsd = if (paymentMethod == PaymentMethodType.MIXED && cleanSplits.isNotEmpty()) {
                cleanSplits.sumOf { it.amountUsd }
            } else {
                singleAmountUsd.coerceAtLeast(0.0)
            }
            require(rawPaymentUsd > 0.005) { "El monto del abono debe ser mayor a cero" }

            val appliedUsd = rawPaymentUsd.coerceAtMost(layaway.remainingBalanceUsd)
            val newPaidUsd = (layaway.paidAmountUsd + appliedUsd).coerceAtMost(layaway.totalAmountUsd)
            val newRemainingUsd = (layaway.totalAmountUsd - newPaidUsd).coerceAtLeast(0.0)
            val isSettled = newRemainingUsd <= 0.005
            val resolvedRef = reference?.trim()?.takeIf { it.isNotBlank() }
                ?: cleanSplits.mapNotNull { it.reference?.trim()?.takeIf { r -> r.isNotBlank() } }
                    .distinct()
                    .joinToString(" / ")
                    .takeIf { it.isNotBlank() }

            val payment = LayawayPayment(
                paymentId = UUID.randomUUID().toString(),
                amountUsd = appliedUsd,
                paymentMethod = paymentMethod.name,
                paymentSplits = if (paymentMethod == PaymentMethodType.MIXED) cleanSplits else emptyList(),
                reference = resolvedRef,
                collectedByUid = uid,
                collectedByName = collectedByName.ifBlank { "Administrador" },
                createdAtMillis = System.currentTimeMillis(),
            )
            val updatedPayments = (layaway.payments + payment).take(50)

            val storeRef = db.collection("stores").document(store.id)
            val layawayRef = storeRef.collection("layaways").document(layaway.id)
            val batch = db.batch()

            var completedSale: Sale? = null
            if (isSettled) {
                val saleRef = storeRef.collection("sales").document()
                val grossBeforeDiscount = (layaway.subtotalExclTax + layaway.taxAmount).coerceAtLeast(0.0)
                val netRevenueExclTax = (layaway.subtotalExclTax - (layaway.discountAmount * (if (grossBeforeDiscount > 0.0) layaway.subtotalExclTax / grossBeforeDiscount else 1.0)))
                    .coerceAtLeast(0.0)
                val grossProfitUsd = netRevenueExclTax - layaway.totalCostUsd

                val aggregatedSplits = updatedPayments.flatMap { p ->
                    if (p.paymentSplits.isNotEmpty()) {
                        p.paymentSplits
                    } else {
                        listOf(
                            PaymentSplit(
                                method = p.paymentMethod,
                                currency = store.primaryCurrency,
                                originalAmount = CommercialCalculations.fromBaseUsd(
                                    p.amountUsd,
                                    if (store.primaryCurrency == "BS") com.example.data.model.CurrencyType.BS else com.example.data.model.CurrencyType.USD,
                                    store.exchangeRateBsPerUsd
                                ),
                                amountUsd = p.amountUsd,
                                reference = p.reference,
                            )
                        )
                    }
                }.take(10)

                val changeUsd = (rawPaymentUsd - layaway.remainingBalanceUsd).coerceAtLeast(0.0)
                val sale = Sale(
                    id = saleRef.id,
                    storeId = store.id,
                    memberUids = memberUids,
                    folioNumber = nextSaleFolioNumber,
                    cashierUid = uid,
                    cashierName = collectedByName.ifBlank { "Administrador" },
                    customerId = layaway.customerId,
                    customerName = layaway.customerName,
                    currency = store.primaryCurrency,
                    exchangeRateUsed = store.exchangeRateBsPerUsd,
                    subtotalExclTax = layaway.subtotalExclTax,
                    taxRatePercent = layaway.taxRatePercent,
                    taxAmount = layaway.taxAmount,
                    discountType = layaway.discountType,
                    discountPercent = layaway.discountPercent,
                    discountAmount = layaway.discountAmount,
                    couponId = layaway.couponId,
                    couponCode = layaway.couponCode,
                    totalAmount = layaway.totalAmountUsd,
                    totalCostUsd = layaway.totalCostUsd,
                    grossProfitUsd = grossProfitUsd,
                    paymentMethod = if (aggregatedSplits.size > 1) PaymentMethodType.MIXED.name else paymentMethod.name,
                    amountTendered = layaway.totalAmountUsd + changeUsd,
                    changeAmount = changeUsd,
                    paymentReference = "Apartado ${layaway.folioNumber}",
                    paymentSplits = if (aggregatedSplits.size > 1) aggregatedSplits else emptyList(),
                    status = SaleStatusType.COMPLETED.name,
                    items = layaway.items,
                )
                batch.set(saleRef, sale.toCreateMap())
                completedSale = sale

                batch.update(
                    layawayRef,
                    mapOf(
                        "memberUids" to memberUids,
                        "paidAmountUsd" to layaway.totalAmountUsd,
                        "remainingBalanceUsd" to 0.0,
                        "status" to LayawayStatus.COMPLETED.name,
                        "linkedSaleId" to saleRef.id,
                        "payments" to updatedPayments.map { it.toMap() },
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )

                if (layaway.customerId.isNotBlank() && layaway.customerId != "consumidor_final") {
                    batch.update(
                        storeRef.collection("customers").document(layaway.customerId),
                        mapOf(
                            "memberUids" to memberUids,
                            "totalSpent" to FieldValue.increment(layaway.totalAmountUsd),
                            "purchasesCount" to FieldValue.increment(1L),
                            "lastPurchaseAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }

                val currencySym = if (store.primaryCurrency == "BS") "Bs " else "$"
                val scale = if (store.primaryCurrency == "BS") store.exchangeRateBsPerUsd else 1.0
                val notifRef = storeRef.collection("notifications").document()
                val notif = AppNotification(
                    storeId = store.id,
                    memberUids = memberUids,
                    type = NotificationCategory.SALE.name,
                    title = "Apartado ${layaway.folioNumber} liquidado • Venta #$nextSaleFolioNumber",
                    message = "${layaway.customerName} completó el pago ($currencySym${"%.2f".format(Locale.US, layaway.totalAmountUsd * scale)})",
                    read = false,
                )
                batch.set(notifRef, notif.toCreateMap())

                batch.commit().await()
                val updatedLayaway = layaway.copy(
                    paidAmountUsd = layaway.totalAmountUsd,
                    remainingBalanceUsd = 0.0,
                    status = LayawayStatus.COMPLETED.name,
                    linkedSaleId = sale.id,
                    payments = updatedPayments,
                )
                Result.success(LayawayPaymentResult(updatedLayaway, completedSale))
            } else {
                batch.update(
                    layawayRef,
                    mapOf(
                        "memberUids" to memberUids,
                        "paidAmountUsd" to newPaidUsd,
                        "remainingBalanceUsd" to newRemainingUsd,
                        "payments" to updatedPayments.map { it.toMap() },
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                batch.commit().await()
                val updatedLayaway = layaway.copy(
                    paidAmountUsd = newPaidUsd,
                    remainingBalanceUsd = newRemainingUsd,
                    payments = updatedPayments,
                )
                Result.success(LayawayPaymentResult(updatedLayaway, null))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelLayaway(
        store: Store,
        layaway: Layaway,
        allProducts: List<Product>,
    ): Result<Unit> {
        val path = "stores/${store.id}/layaways/${layaway.id}"
        return try {
            val uid = requireUserId()
            require(layaway.status == LayawayStatus.OPEN.name) { "Solo se pueden cancelar apartados activos" }
            val memberUids = (store.memberUids + uid).distinct().take(25)
            val storeRef = db.collection("stores").document(store.id)
            val batch = db.batch()

            batch.update(
                storeRef.collection("layaways").document(layaway.id),
                mapOf(
                    "status" to LayawayStatus.CANCELLED.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )

            // Restore reserved inventory
            layaway.items.groupBy { it.productId }.forEach { (productId, items) ->
                val product = allProducts.firstOrNull { it.id == productId } ?: return@forEach
                val productRef = storeRef.collection("products").document(productId)
                if (product.hasVariants && product.variants.isNotEmpty()) {
                    val restored = product.variants.map { variant ->
                        val qty = items.filter { it.variantId == variant.variantId }.sumOf { it.quantity }
                        variant.copy(stock = variant.stock + qty)
                    }
                    batch.update(
                        productRef,
                        mapOf(
                            "memberUids" to memberUids,
                            "variants" to restored.map { it.toMap() },
                            "totalStock" to restored.sumOf { it.stock },
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                } else {
                    val qty = items.sumOf { it.quantity }
                    batch.update(
                        productRef,
                        mapOf(
                            "memberUids" to memberUids,
                            "totalStock" to (product.totalStock + qty),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(storeId: String, notificationId: String): Result<Unit> {
        val path = "stores/$storeId/notifications/$notificationId"
        return try {
            requireUserId()
            db.collection("stores").document(storeId)
                .collection("notifications").document(notificationId)
                .update(mapOf("read" to true, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(storeId: String, notifications: List<AppNotification>): Result<Unit> {
        val path = "stores/$storeId/notifications"
        return try {
            requireUserId()
            val unread = notifications.filter { !it.read }
            if (unread.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            val col = db.collection("stores").document(storeId).collection("notifications")
            unread.forEach { n ->
                batch.update(col.document(n.id), mapOf("read" to true, "updatedAt" to FieldValue.serverTimestamp()))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createEncryptedBackup(
        store: Store,
        products: List<Product>,
        customers: List<Customer>,
        sales: List<Sale>,
    ): Result<File> {
        val path = "stores/${store.id}"
        return try {
            requireUserId()
            val payloadJson = JSONObject().apply {
                put("storeId", store.id)
                put("storeName", store.name)
                put("joinCode", store.joinCode)
                put("exportedAtMillis", System.currentTimeMillis())
                put("productsCount", products.size)
                put("customersCount", customers.size)
                put("salesCount", sales.size)
                put("products", JSONArray(products.map { JSONObject().put("sku", it.sku).put("name", it.name).put("stock", it.computedTotalStock).put("price", it.basePriceExclTax) }))
                put("sales", JSONArray(sales.map { JSONObject().put("folio", it.folioNumber).put("customer", it.customerName).put("total", it.totalAmount).put("status", it.status) }))
            }.toString()

            val encrypted = CryptoAes256.encrypt(payloadJson, store.id)
            val digest = CryptoAes256.sha256Digest(encrypted)

            cacheDao.insertBackup(
                EncryptedBackupEntity(
                    storeId = store.id,
                    storeName = store.name,
                    digestSha256 = digest,
                    encryptedPayload = encrypted,
                    createdAtMillis = System.currentTimeMillis(),
                )
            )

            // Persist SHA-256 digest on store doc if permitted
            runCatching {
                db.collection("stores").document(store.id).update(
                    mapOf(
                        "encryptedBackupDigest" to digest,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            val backupDir = File(appContext.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(backupDir, "kobaltPOS_backup_${store.joinCode}.kposenc")
            outFile.writeText(encrypted, Charsets.UTF_8)
            Result.success(outFile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun syncSalesToRoom(storeId: String, sales: List<Sale>) {
        val entities = sales.map { s ->
            CachedSaleEntity(
                id = s.id,
                storeId = storeId,
                folioNumber = s.folioNumber,
                customerName = s.customerName,
                totalAmount = s.totalAmount,
                currency = s.currency,
                paymentMethod = s.paymentMethod,
                status = s.status,
                createdAtMillis = s.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
            )
        }
        cacheDao.upsertSales(entities)
    }

    suspend fun resetStoreData(
        store: Store,
        categories: Set<StoreResetCategory>,
        onProgress: (completedDocs: Int, totalDocs: Int, currentLabel: String) -> Unit = { _, _, _ -> },
    ): Result<Int> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (store.ownerUid != uid) {
            return Result.failure(SecurityException("Solo el dueño de la tienda puede reiniciarla"))
        }
        if (categories.isEmpty()) {
            return Result.success(0)
        }
        val storeRef = db.collection("stores").document(store.id)
        var currentPath = storeRef.path
        return try {
            val orderedCategories = StoreResetCategory.entries.filter { it in categories }
            val docsByCategory = mutableListOf<Pair<StoreResetCategory, List<com.google.firebase.firestore.DocumentReference>>>()
            var totalDocs = 0

            for (category in orderedCategories) {
                currentPath = "${storeRef.path}/${category.collectionName}"
                val snap = storeRef.collection(category.collectionName)
                    .whereArrayContains("memberUids", uid)
                    .get()
                    .await()
                val refs = snap.documents.map { it.reference }
                if (refs.isNotEmpty()) {
                    docsByCategory += category to refs
                    totalDocs += refs.size
                }
            }

            var deletedCount = 0
            for ((category, refs) in docsByCategory) {
                currentPath = "${storeRef.path}/${category.collectionName}"
                val chunks = StoreResetLogic.chunkForBatch(refs, StoreResetLogic.MAX_BATCH_SIZE)
                for (chunk in chunks) {
                    val batch = db.batch()
                    chunk.forEach { ref -> batch.delete(ref) }
                    batch.commit().await()
                    deletedCount += chunk.size
                    onProgress(deletedCount, totalDocs, category.label)
                }
            }

            if (StoreResetCategory.PRODUCTS in categories) {
                cacheDao.clearProductsForStore(store.id)
                cacheDao.clearPendingPhotoUploadsForStore(store.id)
                cacheDao.clearPendingVideoUploadsForStore(store.id)
            }
            if (StoreResetCategory.SALES in categories) {
                cacheDao.clearSalesForStore(store.id)
            }

            Result.success(deletedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, currentPath)
            Result.failure(e)
        }
    }
}
