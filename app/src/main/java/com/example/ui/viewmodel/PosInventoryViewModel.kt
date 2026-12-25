package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.EncryptedBackupEntity
import com.example.data.local.PendingPhotoUploadEntity
import com.example.data.local.PendingVideoUploadEntity
import com.example.data.local.PhotoSyncAction
import com.example.data.local.PhotoSyncStatus
import com.example.data.local.PreferencesManager
import com.example.data.model.AppNotification
import com.example.data.model.CartItem
import com.example.data.model.Coupon
import com.example.data.model.CurrencyType
import com.example.data.model.Customer
import com.example.data.model.DiscountType
import com.example.data.model.Layaway
import com.example.data.model.LayawayStatus
import com.example.data.model.PaymentMethodType
import com.example.data.model.PaymentSplit
import com.example.data.model.Product
import com.example.data.model.ProductVariant
import com.example.data.model.Sale
import com.example.data.model.SaleStatusType
import com.example.data.model.Store
import com.example.data.model.TelegramBotSecret
import com.example.data.model.TelegramConfig
import com.example.data.model.TelegramOrder
import com.example.data.model.TelegramOrderStatus
import com.example.data.repository.InventoryRepository
import com.example.data.repository.PosRepository
import com.example.data.repository.TelegramRepository
import com.example.ui.components.SyncVisualState
import com.example.ui.components.formatDualMoney
import com.example.util.CartPricingSummary
import com.example.util.CommercialCalculations
import com.example.util.CouponUtils
import com.example.util.CouponValidationResult
import com.example.util.MonthlyReportSummary
import com.example.util.PdfReportGenerator
import com.example.widget.KobaltWidgetProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class PosUiState(
    val products: List<Product> = emptyList(),
    val customers: List<Customer> = emptyList(),
    val sales: List<Sale> = emptyList(),
    val layaways: List<Layaway> = emptyList(),
    val coupons: List<Coupon> = emptyList(),
    val notifications: List<AppNotification> = emptyList(),
    val telegramConfig: TelegramConfig? = null,
    val telegramBotSecret: TelegramBotSecret? = null,
    val telegramOrders: List<TelegramOrder> = emptyList(),
    val backups: List<EncryptedBackupEntity> = emptyList(),
    val cartItems: List<CartItem> = emptyList(),
    val selectedCustomer: Customer? = null,
    val discountType: DiscountType = DiscountType.FIXED,
    val discountInputValue: Double = 0.0,
    val discountUsd: Double = 0.0,
    val appliedCoupon: Coupon? = null,
    val couponError: String? = null,
    val couponNotice: String? = null,
    val isOnline: Boolean = true,
    val isBusy: Boolean = false,
    val lastCompletedSale: Sale? = null,
    val generatedPdfFile: File? = null,
    val generatedPdfTitle: String? = null,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null,
    val photoSyncStates: Map<String, List<PendingPhotoUploadEntity>> = emptyMap(),
    val videoSyncStates: Map<String, List<PendingVideoUploadEntity>> = emptyMap(),
) {
    val cartCount: Int get() = cartItems.sumOf { it.quantity }
    val unreadNotificationsCount: Int get() = notifications.count { !it.read }
    val openLayawaysCount: Int get() = layaways.count { it.status == LayawayStatus.OPEN.name }
    val pendingTelegramOrdersCount: Int get() = telegramOrders.count { it.status == TelegramOrderStatus.PENDING_PAYMENT.name }
    val hasPendingPhotoUploads: Boolean
        get() = photoSyncStates.values.flatten().any {
            it.status == PhotoSyncStatus.PENDING.name || it.status == PhotoSyncStatus.UPLOADING.name
        }
    val hasPendingVideoUploads: Boolean
        get() = videoSyncStates.values.flatten().any {
            it.status == PhotoSyncStatus.PENDING.name || it.status == PhotoSyncStatus.UPLOADING.name
        }
    val syncState: SyncVisualState
        get() = when {
            !isOnline -> SyncVisualState.OFFLINE
            isBusy || hasPendingPhotoUploads || hasPendingVideoUploads -> SyncVisualState.SYNCING
            else -> SyncVisualState.SYNCED
        }

    fun isPhotoSyncPending(productId: String): Boolean {
        val list = photoSyncStates[productId] ?: return false
        return list.any {
            it.action == PhotoSyncAction.UPLOAD.name &&
                (it.status == PhotoSyncStatus.PENDING.name || it.status == PhotoSyncStatus.UPLOADING.name)
        }
    }

    fun pendingPhotoCount(productId: String): Int {
        val list = photoSyncStates[productId] ?: return 0
        return list.count {
            it.action == PhotoSyncAction.UPLOAD.name &&
                (it.status == PhotoSyncStatus.PENDING.name || it.status == PhotoSyncStatus.UPLOADING.name)
        }
    }

    fun photoSyncError(productId: String): String? {
        val list = photoSyncStates[productId] ?: return null
        return list.firstOrNull { it.status == PhotoSyncStatus.FAILED.name }?.errorMessage
    }

    fun isVideoSyncPending(productId: String): Boolean {
        val list = videoSyncStates[productId] ?: return false
        return list.any {
            it.action == PhotoSyncAction.UPLOAD.name &&
                (it.status == PhotoSyncStatus.PENDING.name || it.status == PhotoSyncStatus.UPLOADING.name)
        }
    }

    fun videoSyncError(productId: String): String? {
        val list = videoSyncStates[productId] ?: return null
        return list.firstOrNull { it.status == PhotoSyncStatus.FAILED.name }?.errorMessage
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class PosInventoryViewModel(
    application: Application,
    private val userId: String,
    private val activeStoreFlow: Flow<Store?>,
    private val isOwnerOrAdminFlow: Flow<Boolean> = flowOf(false),
) : AndroidViewModel(application) {

    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        application.getString(R.string.firestore_database_id)
    )
    private val inventoryRepository = InventoryRepository(db, application)
    private val posRepository = PosRepository(db, application)
    private val telegramRepository = TelegramRepository(db, application)
    private val prefsManager = PreferencesManager(application)

    private val _cartItems = MutableStateFlow<List<CartItem>>(emptyList())
    private val _selectedCustomer = MutableStateFlow<Customer?>(null)
    private val _discountType = MutableStateFlow(DiscountType.FIXED)
    private val _discountInputValue = MutableStateFlow(0.0)
    private val _discountUsd = MutableStateFlow(0.0)
    private val _appliedCoupon = MutableStateFlow<Coupon?>(null)
    private val _couponError = MutableStateFlow<String?>(null)
    private val _couponNotice = MutableStateFlow<String?>(null)
    private val _isBusy = MutableStateFlow(false)
    private val _lastSale = MutableStateFlow<Sale?>(null)
    private val _generatedPdfFile = MutableStateFlow<File?>(null)
    private val _generatedPdfTitle = MutableStateFlow<String?>(null)
    private val _feedback = MutableStateFlow<String?>(null)
    private val _error = MutableStateFlow<String?>(null)

    private val networkFlow: Flow<Boolean> = callbackFlow {
        val cm = application.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        fun isConnected(): Boolean {
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        trySend(isConnected())
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { trySend(true) }
            override fun onLost(network: Network) { trySend(isConnected()) }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                trySend(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
            }
        }
        cm.registerNetworkCallback(NetworkRequest.Builder().build(), callback)
        awaitClose { runCatching { cm.unregisterNetworkCallback(callback) } }
    }.distinctUntilChanged()

    private val storeIdFlow = activeStoreFlow.flatMapLatest { store -> flowOf(store?.id) }.distinctUntilChanged()

    private val productsFlow = storeIdFlow.flatMapLatest { storeId ->
        if (storeId.isNullOrBlank() || userId.isBlank()) {
            flowOf(emptyList())
        } else {
            inventoryRepository.observeProducts(storeId, userId).catch { err ->
                val isPermissionDenied = generateSequence(err) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .any { it.code == FirebaseFirestoreException.Code.PERMISSION_DENIED }
                if (!isPermissionDenied) {
                    _error.value = err.localizedMessage
                }
                // Fall back to Room offline cache if remote query errors
                inventoryRepository.observeOfflineCachedProducts(storeId).collect { emit(it) }
            }
        }
    }

    private val customersFlow = storeIdFlow.flatMapLatest { storeId ->
        if (storeId.isNullOrBlank() || userId.isBlank()) flowOf(emptyList())
        else posRepository.observeCustomers(storeId, userId).catch { emit(emptyList()) }
    }

    private val salesFlow = storeIdFlow.flatMapLatest { storeId ->
        if (storeId.isNullOrBlank() || userId.isBlank()) flowOf(emptyList())
        else posRepository.observeSales(storeId, userId).catch { emit(emptyList()) }
    }

    private val notificationsFlow = storeIdFlow.flatMapLatest { storeId ->
        if (storeId.isNullOrBlank() || userId.isBlank()) flowOf(emptyList())
        else posRepository.observeNotifications(storeId, userId).catch { emit(emptyList()) }
    }

    private val backupsFlow = storeIdFlow.flatMapLatest { storeId ->
        if (storeId.isNullOrBlank()) flowOf(emptyList())
        else posRepository.observeEncryptedBackups(storeId).catch { emit(emptyList()) }
    }

    private val pendingPhotoUploadsFlow = storeIdFlow.flatMapLatest { storeId ->
        if (storeId.isNullOrBlank()) flowOf(emptyList())
        else inventoryRepository.observePendingPhotoUploads(storeId).catch { emit(emptyList()) }
    }

    private val pendingVideoUploadsFlow = storeIdFlow.flatMapLatest { storeId ->
        if (storeId.isNullOrBlank()) flowOf(emptyList())
        else inventoryRepository.observePendingVideoUploads(storeId).catch { emit(emptyList()) }
    }

    private val layawaysFlow = combine(
        storeIdFlow,
        isOwnerOrAdminFlow.distinctUntilChanged(),
    ) { storeId, allowed -> storeId to allowed }.flatMapLatest { (storeId, allowed) ->
        if (!allowed || storeId.isNullOrBlank() || userId.isBlank()) {
            flowOf(emptyList())
        } else {
            posRepository.observeLayaways(storeId, userId).catch { emit(emptyList()) }
        }
    }

    private val couponsFlow = storeIdFlow.flatMapLatest { storeId ->
        if (storeId.isNullOrBlank() || userId.isBlank()) flowOf(emptyList())
        else posRepository.observeCoupons(storeId, userId).catch { emit(emptyList()) }
    }

    private val telegramConfigFlow = storeIdFlow.flatMapLatest { storeId ->
        if (storeId.isNullOrBlank() || userId.isBlank()) flowOf(null)
        else telegramRepository.observeTelegramConfig(storeId, userId).catch { emit(null) }
    }

    private val telegramOrdersFlow = storeIdFlow.flatMapLatest { storeId ->
        if (storeId.isNullOrBlank() || userId.isBlank()) flowOf(emptyList())
        else telegramRepository.observeTelegramOrders(storeId, userId).catch { emit(emptyList()) }
    }

    private val telegramBotSecretFlow = activeStoreFlow.flatMapLatest { store ->
        if (store == null || userId.isBlank() || store.ownerUid != userId) flowOf(null)
        else telegramRepository.observeTelegramBotSecret(store.id, userId).catch { emit(null) }
    }

    private val telegramBundleFlow = combine(
        telegramConfigFlow,
        telegramOrdersFlow,
        telegramBotSecretFlow,
    ) { cfg, orders, secret -> Triple(cfg, orders, secret) }

    private data class CouponUiBundle(
        val coupons: List<Coupon>,
        val appliedCoupon: Coupon?,
        val couponError: String?,
        val couponNotice: String?,
    )

    private val couponBundleFlow = combine(
        couponsFlow,
        _appliedCoupon,
        _couponError,
        _couponNotice,
    ) { coupons, applied, err, notice ->
        CouponUiBundle(coupons, applied, err, notice)
    }

    private val discountConfigFlow = combine(
        _discountType,
        _discountInputValue,
        _discountUsd,
    ) { type, inputVal, usdVal -> Triple(type, inputVal, usdVal) }

    private val mediaPendingFlow = combine(
        pendingPhotoUploadsFlow,
        pendingVideoUploadsFlow,
    ) { photos, videos -> photos to videos }

    private val commerceMetaFlow = combine(
        combine(layawaysFlow, notificationsFlow, backupsFlow) { l, n, b -> Triple(l, n, b) },
        mediaPendingFlow,
        couponBundleFlow,
        telegramBundleFlow,
    ) { lnb, mediaPending, couponBundle, telegramBundle ->
        listOf(lnb.first, lnb.second, lnb.third, mediaPending, couponBundle, telegramBundle)
    }

    val uiState: StateFlow<PosUiState> = combine(
        productsFlow,
        customersFlow,
        salesFlow,
        commerceMetaFlow,
        _cartItems,
        _selectedCustomer,
        discountConfigFlow,
        networkFlow,
        _isBusy,
        _lastSale,
        _generatedPdfFile,
        _generatedPdfTitle,
        _feedback,
        _error,
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val products = arr[0] as List<Product>
        @Suppress("UNCHECKED_CAST")
        val customers = arr[1] as List<Customer>
        @Suppress("UNCHECKED_CAST")
        val sales = arr[2] as List<Sale>
        @Suppress("UNCHECKED_CAST")
        val meta = arr[3] as List<Any>
        @Suppress("UNCHECKED_CAST")
        val layaways = meta[0] as List<Layaway>
        @Suppress("UNCHECKED_CAST")
        val notifications = meta[1] as List<AppNotification>
        @Suppress("UNCHECKED_CAST")
        val backups = meta[2] as List<EncryptedBackupEntity>
        @Suppress("UNCHECKED_CAST")
        val mediaPending = meta[3] as Pair<List<PendingPhotoUploadEntity>, List<PendingVideoUploadEntity>>
        val pendingPhotos = mediaPending.first.groupBy { it.productId }
        val pendingVideos = mediaPending.second.groupBy { it.productId }
        val couponBundle = meta[4] as CouponUiBundle
        @Suppress("UNCHECKED_CAST")
        val telegramBundle = meta[5] as Triple<TelegramConfig?, List<TelegramOrder>, TelegramBotSecret?>
        @Suppress("UNCHECKED_CAST")
        val cart = arr[4] as List<CartItem>
        val customer = arr[5] as Customer?
        @Suppress("UNCHECKED_CAST")
        val discountCfg = arr[6] as Triple<DiscountType, Double, Double>
        val online = arr[7] as Boolean
        val busy = arr[8] as Boolean
        val lastSale = arr[9] as Sale?
        val pdfFile = arr[10] as File?
        val pdfTitle = arr[11] as String?
        val feedback = arr[12] as String?
        val error = arr[13] as String?

        // Re-validate applied coupon against live store coupons, cart items, and selected customer
        var activeCoupon = couponBundle.appliedCoupon
        var activeCouponError = couponBundle.couponError
        var activeCouponNotice = couponBundle.couponNotice
        if (activeCoupon != null) {
            val validation = CouponUtils.validateCouponForCheckout(
                coupons = couponBundle.coupons,
                rawCode = activeCoupon.code,
                cartItems = cart,
                selectedCustomer = customer,
            )
            when (validation) {
                is CouponValidationResult.Valid -> {
                    activeCoupon = validation.coupon
                    activeCouponNotice = validation.noticeMessage
                }
                is CouponValidationResult.Invalid -> {
                    activeCoupon = null
                    activeCouponError = validation.reason
                    activeCouponNotice = null
                }
            }
        }

        val resolvedDiscountType = if (activeCoupon != null) DiscountType.PERCENT else if (couponBundle.appliedCoupon != null) DiscountType.FIXED else discountCfg.first
        val resolvedDiscountInput = if (activeCoupon != null) activeCoupon.discountPercent else if (couponBundle.appliedCoupon != null) 0.0 else discountCfg.second
        val resolvedDiscountUsd = if (couponBundle.appliedCoupon != null && activeCoupon == null) 0.0 else discountCfg.third

        PosUiState(
            products = products,
            customers = customers,
            sales = sales,
            layaways = layaways,
            coupons = couponBundle.coupons,
            notifications = notifications,
            telegramConfig = telegramBundle.first,
            telegramBotSecret = telegramBundle.third,
            telegramOrders = telegramBundle.second,
            backups = backups,
            cartItems = cart,
            selectedCustomer = customer,
            discountType = resolvedDiscountType,
            discountInputValue = resolvedDiscountInput,
            discountUsd = resolvedDiscountUsd,
            appliedCoupon = activeCoupon,
            couponError = activeCouponError,
            couponNotice = activeCouponNotice,
            isOnline = online,
            isBusy = busy,
            lastCompletedSale = lastSale,
            generatedPdfFile = pdfFile,
            generatedPdfTitle = pdfTitle,
            feedbackMessage = feedback,
            errorMessage = error,
            photoSyncStates = pendingPhotos,
            videoSyncStates = pendingVideos,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PosUiState(),
    )

    init {
        viewModelScope.launch {
            combine(activeStoreFlow, productsFlow, salesFlow) { store, products, sales ->
                Triple(store, products, sales)
            }.collect { (store, products, sales) ->
                if (store != null) {
                    val todayStart = Calendar.getInstance().apply {
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }.timeInMillis
                    val todaySalesTotal = sales
                        .filter {
                            it.status == SaleStatusType.COMPLETED.name &&
                                (it.createdAt?.toDate()?.time ?: System.currentTimeMillis()) >= todayStart
                        }
                        .sumOf { it.totalAmount }
                    val lowStockCount = products.count { it.computedTotalStock <= it.lowStockThreshold }
                    KobaltWidgetProvider.pushSnapshot(
                        context = getApplication(),
                        storeName = store.name,
                        salesTodayFormatted = formatDualMoney(todaySalesTotal, store),
                        lowStockCount = lowStockCount,
                    )
                }
            }
        }
    }

    fun addToCart(product: Product, variant: ProductVariant? = null, qtyToAdd: Int = 1) {
        val current = _cartItems.value.toMutableList()
        val chosenVariant = variant ?: if (product.hasVariants && product.variants.isNotEmpty()) {
            product.variants.firstOrNull { it.stock > 0 } ?: product.variants.first()
        } else null

        val targetKey = "${product.id}::${chosenVariant?.variantId ?: "default"}"
        val available = chosenVariant?.stock ?: product.computedTotalStock
        if (available <= 0) {
            _error.value = "Sin stock disponible para ${product.name}"
            return
        }

        val existingIdx = current.indexOfFirst { it.key == targetKey }
        if (existingIdx >= 0) {
            val existing = current[existingIdx]
            val nextQty = (existing.quantity + qtyToAdd).coerceAtMost(available)
            current[existingIdx] = existing.copy(quantity = nextQty)
        } else {
            current.add(
                CartItem(
                    product = product,
                    variant = chosenVariant,
                    quantity = qtyToAdd.coerceAtMost(available),
                )
            )
        }
        _cartItems.value = current
        _feedback.value = "Agregado: ${product.name}"
    }

    fun updateCartItemQuantity(itemKey: String, delta: Int) {
        val current = _cartItems.value.toMutableList()
        val idx = current.indexOfFirst { it.key == itemKey }
        if (idx < 0) return
        val existing = current[idx]
        val next = existing.quantity + delta
        if (next <= 0) {
            current.removeAt(idx)
        } else {
            current[idx] = existing.copy(quantity = next.coerceAtMost(existing.availableStock.coerceAtLeast(1)))
        }
        _cartItems.value = current
    }

    fun removeCartItem(itemKey: String) {
        _cartItems.value = _cartItems.value.filterNot { it.key == itemKey }
    }

    fun selectCustomer(customer: Customer?) {
        _selectedCustomer.value = customer
        _couponError.value = null
    }

    fun setDiscountUsd(discount: Double) {
        _appliedCoupon.value = null
        _couponError.value = null
        _couponNotice.value = null
        _discountType.value = DiscountType.FIXED
        _discountInputValue.value = discount.coerceAtLeast(0.0)
        _discountUsd.value = discount.coerceAtLeast(0.0)
    }

    fun setDiscountConfig(type: DiscountType, rawValue: Double, store: Store) {
        _appliedCoupon.value = null
        _couponError.value = null
        _couponNotice.value = null
        val clean = rawValue.coerceAtLeast(0.0)
        _discountType.value = type
        _discountInputValue.value = if (type == DiscountType.PERCENT) clean.coerceIn(0.0, 100.0) else clean
        _discountUsd.value = CommercialCalculations.computeCartPricing(
            cartItems = _cartItems.value,
            store = store,
            discountType = type,
            rawDiscountValue = _discountInputValue.value,
        ).discountUsd
    }

    fun applyCouponCode(rawCode: String, store: Store) {
        val result = CouponUtils.validateCouponForCheckout(
            coupons = uiState.value.coupons,
            rawCode = rawCode,
            cartItems = _cartItems.value,
            selectedCustomer = _selectedCustomer.value,
        )
        when (result) {
            is CouponValidationResult.Valid -> {
                _appliedCoupon.value = result.coupon
                _couponError.value = null
                _couponNotice.value = result.noticeMessage
                // Replace any manual discount with the coupon's percentage
                _discountType.value = DiscountType.PERCENT
                _discountInputValue.value = result.coupon.discountPercent
                _discountUsd.value = CommercialCalculations.computeCartPricing(
                    cartItems = _cartItems.value,
                    store = store,
                    discountType = DiscountType.PERCENT,
                    rawDiscountValue = result.coupon.discountPercent,
                ).discountUsd
                _feedback.value = "Cupón ${result.coupon.code} (-${CouponUtils.formatPercentLabel(result.coupon.discountPercent)}) aplicado"
            }
            is CouponValidationResult.Invalid -> {
                _appliedCoupon.value = null
                _couponError.value = result.reason
                _couponNotice.value = null
                _discountType.value = DiscountType.FIXED
                _discountInputValue.value = 0.0
                _discountUsd.value = 0.0
            }
        }
    }

    fun clearCoupon() {
        _appliedCoupon.value = null
        _couponError.value = null
        _couponNotice.value = null
        _discountType.value = DiscountType.FIXED
        _discountInputValue.value = 0.0
        _discountUsd.value = 0.0
    }

    fun clearCart() {
        _cartItems.value = emptyList()
        _selectedCustomer.value = null
        _appliedCoupon.value = null
        _couponError.value = null
        _couponNotice.value = null
        _discountType.value = DiscountType.FIXED
        _discountInputValue.value = 0.0
        _discountUsd.value = 0.0
    }

    fun computeCartPricing(store: Store): CartPricingSummary {
        val activeCoupon = uiState.value.appliedCoupon
        val dType = if (activeCoupon != null) DiscountType.PERCENT else _discountType.value
        val dInput = activeCoupon?.discountPercent ?: _discountInputValue.value
        return CommercialCalculations.computeCartPricing(
            cartItems = _cartItems.value,
            store = store,
            discountType = dType,
            rawDiscountValue = dInput,
        )
    }

    fun computeCartTotals(store: Store): Triple<Double, Double, Double> {
        val pricing = computeCartPricing(store)
        return Triple(pricing.subtotalExclTaxUsd, pricing.taxUsd, pricing.totalUsd)
    }

    fun createCustomer(
        store: Store,
        name: String,
        phone: String?,
        email: String?,
        taxId: String?,
        vip: Boolean,
        address: String? = null,
        notes: String? = null,
        selectAfterCreate: Boolean = true,
        onError: ((String) -> Unit)? = null,
        onCreated: (Customer) -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            posRepository.createCustomer(
                store = store,
                name = name,
                phone = phone,
                email = email,
                taxId = taxId,
                vip = vip,
                address = address,
                notes = notes,
            )
                .onSuccess { customer ->
                    if (selectAfterCreate) {
                        _selectedCustomer.value = customer
                    }
                    _feedback.value = "Cliente ${customer.name} registrado"
                    onCreated(customer)
                }
                .onFailure { err ->
                    val message = err.localizedMessage ?: "No se pudo registrar al cliente"
                    if (onError != null) {
                        onError(message)
                    } else {
                        _error.value = message
                    }
                }
            _isBusy.value = false
        }
    }

    fun updateCustomer(
        store: Store,
        customerId: String,
        name: String,
        phone: String?,
        email: String?,
        taxId: String?,
        address: String?,
        notes: String?,
        vip: Boolean,
        onError: ((String) -> Unit)? = null,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            posRepository.updateCustomer(
                storeId = store.id,
                customerId = customerId,
                name = name,
                phone = phone,
                email = email,
                taxId = taxId,
                address = address,
                notes = notes,
                vip = vip,
            )
                .onSuccess {
                    val current = _selectedCustomer.value
                    if (current?.id == customerId) {
                        _selectedCustomer.value = current.copy(
                            name = name.trim().take(120),
                            phone = phone?.trim()?.takeIf { it.isNotBlank() }?.take(40),
                            email = email?.trim()?.takeIf { it.isNotBlank() }?.take(200),
                            taxId = taxId?.trim()?.takeIf { it.isNotBlank() }?.take(40),
                            address = address?.trim()?.takeIf { it.isNotBlank() }?.take(300),
                            notes = notes?.trim()?.takeIf { it.isNotBlank() }?.take(1000),
                            vip = vip,
                        )
                    }
                    _feedback.value = "Cliente actualizado"
                    onSuccess()
                }
                .onFailure { err ->
                    val message = err.localizedMessage ?: "No se pudo actualizar al cliente"
                    if (onError != null) {
                        onError(message)
                    } else {
                        _error.value = message
                    }
                }
            _isBusy.value = false
        }
    }

    fun deleteCustomer(
        store: Store,
        customerId: String,
        customerName: String,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            posRepository.deleteCustomer(storeId = store.id, customerId = customerId)
                .onSuccess {
                    if (_selectedCustomer.value?.id == customerId) {
                        _selectedCustomer.value = null
                    }
                    _feedback.value = "Cliente $customerName eliminado"
                    onSuccess()
                }
                .onFailure { err ->
                    _error.value = err.localizedMessage ?: "No se pudo eliminar al cliente"
                }
            _isBusy.value = false
        }
    }

    fun completeSale(
        store: Store,
        cashierName: String,
        paymentMethod: PaymentMethodType,
        amountTenderedStoreCurrency: Double,
        paymentReference: String?,
        paymentSplits: List<PaymentSplit> = emptyList(),
        lowStockAlertsEnabled: Boolean,
        onSuccess: (Sale) -> Unit,
    ) {
        val cart = _cartItems.value
        if (cart.isEmpty()) {
            _error.value = "Agrega productos al carrito antes de cobrar"
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val folio = prefsManager.nextFolioAndIncrement()
            val currency = if (store.primaryCurrency == CurrencyType.BS.name) CurrencyType.BS else CurrencyType.USD
            val tenderedInBase = CommercialCalculations.toBaseUsd(
                amountInCurrency = amountTenderedStoreCurrency,
                currency = currency,
                exchangeRateBsPerUsd = store.exchangeRateBsPerUsd,
            )
            val activeCoupon = uiState.value.appliedCoupon
            if (_appliedCoupon.value != null && activeCoupon == null) {
                _error.value = uiState.value.couponError ?: "El cupón ya no es válido para este cobro"
                _isBusy.value = false
                return@launch
            }
            val pricing = computeCartPricing(store)

            posRepository.completeSale(
                store = store,
                cashierName = cashierName,
                customer = _selectedCustomer.value,
                cartItems = cart,
                allProducts = uiState.value.products,
                paymentMethod = paymentMethod,
                amountTendered = tenderedInBase,
                discountAmount = pricing.discountUsd,
                discountType = if (activeCoupon != null) DiscountType.PERCENT else _discountType.value,
                discountPercent = pricing.effectiveDiscountPercent,
                appliedCoupon = activeCoupon,
                paymentReference = paymentReference,
                paymentSplits = paymentSplits,
                folioNumber = folio,
                lowStockAlertsEnabled = lowStockAlertsEnabled,
            ).onSuccess { sale ->
                _lastSale.value = sale
                clearCart()
                prefsManager.recordSyncTimestamp(System.currentTimeMillis())
                if (store.autoBackupEnabled) {
                    launch(Dispatchers.IO) {
                        posRepository.createEncryptedBackup(
                            store = store,
                            products = uiState.value.products,
                            customers = uiState.value.customers,
                            sales = listOf(sale) + uiState.value.sales,
                        )
                        prefsManager.recordBackupTimestamp(System.currentTimeMillis())
                    }
                }
                _feedback.value = "Venta #${sale.folioNumber} cobrada con éxito"
                onSuccess(sale)
            }.onFailure { err ->
                _error.value = err.localizedMessage ?: "No se pudo procesar el cobro"
            }
            _isBusy.value = false
        }
    }

    fun createLayaway(
        store: Store,
        createdByName: String,
        paymentMethod: PaymentMethodType,
        initialAmountStoreCurrency: Double,
        paymentReference: String?,
        paymentSplits: List<PaymentSplit> = emptyList(),
        dueDateMillis: Long?,
        lowStockAlertsEnabled: Boolean,
        onSuccess: (Layaway) -> Unit,
    ) {
        val cart = _cartItems.value
        val customer = _selectedCustomer.value
        if (cart.isEmpty()) {
            _error.value = "Agrega productos al carrito antes de crear un apartado"
            return
        }
        if (customer == null || customer.id.isBlank() || customer.id == "consumidor_final") {
            _error.value = "Selecciona un cliente registrado para crear el apartado"
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val folio = "AP-${prefsManager.nextFolioAndIncrement()}"
            val currency = if (store.primaryCurrency == CurrencyType.BS.name) CurrencyType.BS else CurrencyType.USD
            val initialUsd = CommercialCalculations.toBaseUsd(
                amountInCurrency = initialAmountStoreCurrency,
                currency = currency,
                exchangeRateBsPerUsd = store.exchangeRateBsPerUsd,
            )
            val activeCoupon = uiState.value.appliedCoupon
            if (_appliedCoupon.value != null && activeCoupon == null) {
                _error.value = uiState.value.couponError ?: "El cupón ya no es válido para este apartado"
                _isBusy.value = false
                return@launch
            }
            val pricing = computeCartPricing(store)

            posRepository.createLayaway(
                store = store,
                createdByName = createdByName,
                customer = customer,
                cartItems = cart,
                allProducts = uiState.value.products,
                paymentMethod = paymentMethod,
                initialAmountUsd = initialUsd,
                paymentReference = paymentReference,
                paymentSplits = paymentSplits,
                discountAmount = pricing.discountUsd,
                discountType = if (activeCoupon != null) DiscountType.PERCENT else _discountType.value,
                discountPercent = pricing.effectiveDiscountPercent,
                appliedCoupon = activeCoupon,
                dueDateMillis = dueDateMillis,
                folioNumber = folio,
                lowStockAlertsEnabled = lowStockAlertsEnabled,
            ).onSuccess { layaway ->
                clearCart()
                prefsManager.recordSyncTimestamp(System.currentTimeMillis())
                _feedback.value = "Apartado #${layaway.folioNumber} creado para ${layaway.customerName}"
                onSuccess(layaway)
            }.onFailure { err ->
                _error.value = err.localizedMessage ?: "No se pudo registrar el apartado"
            }
            _isBusy.value = false
        }
    }

    fun addLayawayPayment(
        store: Store,
        layaway: Layaway,
        collectedByName: String,
        paymentMethod: PaymentMethodType,
        singleAmountStoreCurrency: Double,
        reference: String?,
        paymentSplits: List<PaymentSplit> = emptyList(),
        onSuccess: (PosRepository.LayawayPaymentResult) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val currency = if (store.primaryCurrency == CurrencyType.BS.name) CurrencyType.BS else CurrencyType.USD
            val amountUsd = CommercialCalculations.toBaseUsd(
                amountInCurrency = singleAmountStoreCurrency,
                currency = currency,
                exchangeRateBsPerUsd = store.exchangeRateBsPerUsd,
            )
            val nextSaleFolio = prefsManager.nextFolioAndIncrement()
            posRepository.addLayawayPayment(
                store = store,
                layaway = layaway,
                collectedByName = collectedByName,
                paymentMethod = paymentMethod,
                singleAmountUsd = amountUsd,
                reference = reference,
                paymentSplits = paymentSplits,
                nextSaleFolioNumber = nextSaleFolio,
            ).onSuccess { result ->
                if (result.completedSale != null) {
                    _lastSale.value = result.completedSale
                    _feedback.value = "Apartado #${layaway.folioNumber} liquidado • Venta #${result.completedSale.folioNumber}"
                } else {
                    _feedback.value = "Abono registrado en apartado #${layaway.folioNumber}"
                }
                prefsManager.recordSyncTimestamp(System.currentTimeMillis())
                onSuccess(result)
            }.onFailure { err ->
                _error.value = err.localizedMessage ?: "No se pudo registrar el abono"
            }
            _isBusy.value = false
        }
    }

    fun cancelLayaway(store: Store, layaway: Layaway, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            posRepository.cancelLayaway(store, layaway, uiState.value.products)
                .onSuccess {
                    _feedback.value = "Apartado #${layaway.folioNumber} cancelado y stock restaurado"
                    onComplete()
                }
                .onFailure { err ->
                    _error.value = err.localizedMessage ?: "No se pudo cancelar el apartado"
                }
            _isBusy.value = false
        }
    }

    fun voidSale(store: Store, sale: Sale, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            posRepository.voidSale(store, sale, uiState.value.products)
                .onSuccess {
                    _feedback.value = "Venta #${sale.folioNumber} anulada y stock restaurado"
                    onComplete()
                }
                .onFailure { err ->
                    _error.value = err.localizedMessage ?: "No se pudo anular la venta"
                }
            _isBusy.value = false
        }
    }

    fun saveProduct(
        store: Store,
        existingProductId: String?,
        product: Product,
        previousRemotePhotoUrl: String? = null,
        hadPreviousRemotePhotos: Boolean = !previousRemotePhotoUrl.isNullOrBlank(),
        hadPreviousRemoteVideos: Boolean = false,
        includeCostField: Boolean = true,
        includeDiscountFields: Boolean = includeCostField,
        onSaved: (String) -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                inventoryRepository.saveProduct(
                    store = store,
                    existingProductId = existingProductId,
                    product = product,
                    previousRemotePhotoUrl = previousRemotePhotoUrl,
                    hadPreviousRemotePhotos = hadPreviousRemotePhotos,
                    hadPreviousRemoteVideos = hadPreviousRemoteVideos,
                    includeCostField = includeCostField,
                    includeDiscountFields = includeDiscountFields,
                )
                    .onSuccess { savedId ->
                        launch { prefsManager.recordSyncTimestamp(System.currentTimeMillis()) }
                        _feedback.value = if (existingProductId.isNullOrBlank()) {
                            "Producto registrado en catálogo"
                        } else {
                            "Producto actualizado"
                        }
                        onSaved(savedId)
                    }
                    .onFailure { err ->
                        _error.value = err.localizedMessage ?: "No se pudo guardar el producto"
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun retryPhotoUpload(storeId: String, productId: String) {
        viewModelScope.launch {
            inventoryRepository.retryPhotoUpload(storeId, productId)
                .onSuccess {
                    _feedback.value = "Reintentando subida de foto a ImgBB…"
                }
                .onFailure { err ->
                    _error.value = err.localizedMessage ?: "No se pudo reintentar la subida de la foto"
                }
        }
    }

    fun retryVideoUpload(storeId: String, productId: String) {
        viewModelScope.launch {
            inventoryRepository.retryVideoUpload(storeId, productId)
                .onSuccess {
                    _feedback.value = "Reintentando subida de video a Cloudinary…"
                }
                .onFailure { err ->
                    _error.value = err.localizedMessage ?: "No se pudo reintentar la subida del video"
                }
        }
    }

    fun adjustStock(store: Store, product: Product, variantId: String?, delta: Int) {
        viewModelScope.launch {
            inventoryRepository.adjustStock(store, product, variantId, delta)
                .onFailure { err ->
                    _error.value = err.localizedMessage ?: "Error al ajustar stock"
                }
        }
    }

    fun deleteProduct(storeId: String, productId: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            inventoryRepository.deleteProduct(storeId, productId)
                .onSuccess {
                    _feedback.value = "Producto eliminado"
                    onDeleted()
                }
                .onFailure { err ->
                    _error.value = err.localizedMessage ?: "No se pudo eliminar"
                }
            _isBusy.value = false
        }
    }

    fun markNotificationRead(storeId: String, notificationId: String) {
        viewModelScope.launch {
            posRepository.markNotificationRead(storeId, notificationId)
        }
    }

    fun markAllNotificationsRead(storeId: String) {
        viewModelScope.launch {
            posRepository.markAllNotificationsRead(storeId, uiState.value.notifications)
                .onSuccess { _feedback.value = "Notificaciones marcadas como leídas" }
        }
    }

    fun createEncryptedBackup(store: Store, onDone: (File?) -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = withContext(Dispatchers.IO) {
                posRepository.createEncryptedBackup(
                    store = store,
                    products = uiState.value.products,
                    customers = uiState.value.customers,
                    sales = uiState.value.sales,
                )
            }
            res.onSuccess { file ->
                prefsManager.recordBackupTimestamp(System.currentTimeMillis())
                _feedback.value = "Respaldo cifrado AES-256 completado"
                onDone(file)
            }.onFailure { err ->
                _error.value = err.localizedMessage ?: "No se pudo crear el respaldo"
                onDone(null)
            }
            _isBusy.value = false
        }
    }

    fun resetStoreData(
        store: Store,
        categories: Set<com.example.util.StoreResetCategory>,
        onProgress: (completed: Int, total: Int, currentLabel: String) -> Unit = { _, _, _ -> },
        onError: (String) -> Unit = {},
        onSuccess: (Int) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            posRepository.resetStoreData(
                store = store,
                categories = categories,
                onProgress = onProgress,
            )
                .onSuccess { deletedCount ->
                    if (com.example.util.StoreResetCategory.PRODUCTS in categories) {
                        _cartItems.value = emptyList()
                        _discountInputValue.value = 0.0
                        _discountUsd.value = 0.0
                        _appliedCoupon.value = null
                        _couponError.value = null
                        _couponNotice.value = null
                    }
                    if (com.example.util.StoreResetCategory.CUSTOMERS in categories) {
                        _selectedCustomer.value = null
                    }
                    if (com.example.util.StoreResetCategory.COUPONS in categories) {
                        _appliedCoupon.value = null
                        _couponError.value = null
                        _couponNotice.value = null
                    }
                    if (com.example.util.StoreResetCategory.SALES in categories) {
                        _lastSale.value = null
                    }
                    _feedback.value = if (deletedCount == 0) {
                        "La tienda ya estaba limpia"
                    } else {
                        "Reinicio completado: $deletedCount registros eliminados"
                    }
                    onSuccess(deletedCount)
                }
                .onFailure { err ->
                    val message = err.localizedMessage ?: "No se pudo completar el reinicio"
                    _error.value = message
                    onError(message)
                }
            _isBusy.value = false
        }
    }

    fun buildMonthlyReport(year: Int, monthZeroBased: Int, store: Store): MonthlyReportSummary {
        val cal = Calendar.getInstance()
        val monthSales = uiState.value.sales.filter { sale ->
            if (sale.status != SaleStatusType.COMPLETED.name) return@filter false
            val date = sale.createdAt?.toDate() ?: return@filter false
            cal.time = date
            cal.get(Calendar.YEAR) == year && cal.get(Calendar.MONTH) == monthZeroBased
        }

        val scale = if (store.primaryCurrency == CurrencyType.BS.name) store.exchangeRateBsPerUsd else 1.0
        val total = monthSales.sumOf { it.totalAmount * scale }
        val tax = monthSales.sumOf { it.taxAmount * scale }
        val count = monthSales.size
        val avg = if (count > 0) total / count else 0.0
        val units = monthSales.sumOf { sale -> sale.items.sumOf { it.quantity } }

        val totalCost = monthSales.sumOf { it.totalCostUsd * scale }
        var totalNetRevenueExclTax = 0.0
        var totalGrossProfit = 0.0
        monthSales.forEach { sale ->
            val grossBefore = (sale.subtotalExclTax + sale.taxAmount).coerceAtLeast(0.0)
            val netSub = (sale.subtotalExclTax - (sale.discountAmount * (if (grossBefore > 0.0) sale.subtotalExclTax / grossBefore else 1.0)))
                .coerceAtLeast(0.0)
            totalNetRevenueExclTax += netSub * scale
            val saleProfitUsd = if (sale.totalCostUsd > 0.0 || sale.grossProfitUsd != 0.0) {
                sale.grossProfitUsd
            } else {
                netSub - sale.totalCostUsd
            }
            totalGrossProfit += saleProfitUsd * scale
        }
        val avgMargin = if (totalNetRevenueExclTax > 0.0) (totalGrossProfit / totalNetRevenueExclTax) * 100.0 else 0.0

        val labelCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
        }
        val monthLabel = SimpleDateFormat("MMMM yyyy", Locale("es", "ES"))
            .format(labelCal.time)
            .replaceFirstChar { it.uppercase() }

        val convertedList = monthSales.map { s ->
            s.copy(
                totalAmount = s.totalAmount * scale,
                taxAmount = s.taxAmount * scale,
                subtotalExclTax = s.subtotalExclTax * scale,
                totalCostUsd = s.totalCostUsd * scale,
                grossProfitUsd = s.grossProfitUsd * scale,
            )
        }

        return MonthlyReportSummary(
            monthLabel = monthLabel,
            totalSales = total,
            ticketCount = count,
            averageTicket = avg,
            totalTax = tax,
            totalUnitsSold = units,
            salesList = convertedList,
            totalCost = totalCost,
            grossProfit = totalGrossProfit,
            averageMarginPercent = avgMargin,
        )
    }

    fun exportMonthlyPdf(
        store: Store,
        year: Int,
        monthZeroBased: Int,
        includeProfitability: Boolean = false,
        onReady: () -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val summary = buildMonthlyReport(year, monthZeroBased, store)
            val cleanMonth = summary.monthLabel.replace(" ", "_")
            val fileName = "Reporte_Mensual_${cleanMonth}.pdf"
            val file = withContext(Dispatchers.IO) {
                PdfReportGenerator.generateMonthlyReportPdf(
                    context = getApplication(),
                    store = store,
                    report = summary,
                    fileName = fileName,
                    includeProfitability = includeProfitability,
                )
            }
            _generatedPdfFile.value = file
            _generatedPdfTitle.value = fileName
            _isBusy.value = false
            onReady()
        }
    }

    fun exportReceiptPdf(store: Store, sale: Sale, onReady: (File) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    PdfReportGenerator.generateSaleReceiptPdf(getApplication(), store, sale)
                }
            }
            _isBusy.value = false
            result.onSuccess { file ->
                _generatedPdfFile.value = file
                _generatedPdfTitle.value = file.name
                onReady(file)
            }.onFailure { err ->
                _error.value = err.localizedMessage ?: "No se pudo generar el recibo PDF"
            }
        }
    }

    fun exportLayawayPdf(store: Store, layaway: Layaway, onReady: (File) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    PdfReportGenerator.generateLayawayReceiptPdf(getApplication(), store, layaway)
                }
            }
            _isBusy.value = false
            result.onSuccess { file ->
                _generatedPdfFile.value = file
                _generatedPdfTitle.value = file.name
                onReady(file)
            }.onFailure { err ->
                _error.value = err.localizedMessage ?: "No se pudo generar el PDF del apartado"
            }
        }
    }

    fun saveCoupon(
        store: Store,
        existingCoupon: Coupon?,
        code: String,
        discountPercent: Double,
        active: Boolean,
        maxUses: Int?,
        maxUsesPerUser: Int?,
        expiresAtMillis: Long?,
        onSaved: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            posRepository.saveCoupon(
                store = store,
                existingCoupon = existingCoupon,
                existingCoupons = uiState.value.coupons,
                code = code,
                discountPercent = discountPercent,
                active = active,
                maxUses = maxUses,
                maxUsesPerUser = maxUsesPerUser,
                expiresAtMillis = expiresAtMillis,
            ).onSuccess { coupon ->
                _feedback.value = if (existingCoupon == null) {
                    "Cupón ${coupon.code} creado"
                } else {
                    "Cupón ${coupon.code} actualizado"
                }
                onSaved()
            }.onFailure { err ->
                _error.value = err.localizedMessage ?: "No se pudo guardar el cupón"
            }
            _isBusy.value = false
        }
    }

    fun toggleCouponActive(store: Store, coupon: Coupon, active: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            posRepository.toggleCouponActive(store, coupon, active)
                .onSuccess {
                    _feedback.value = if (active) "Cupón ${coupon.code} activado" else "Cupón ${coupon.code} pausado"
                }
                .onFailure { err ->
                    _error.value = err.localizedMessage ?: "No se pudo actualizar el estado del cupón"
                }
            _isBusy.value = false
        }
    }

    fun deleteCoupon(store: Store, coupon: Coupon) {
        viewModelScope.launch {
            _isBusy.value = true
            posRepository.deleteCoupon(store, coupon.id)
                .onSuccess {
                    _feedback.value = "Cupón ${coupon.code} eliminado"
                }
                .onFailure { err ->
                    _error.value = err.localizedMessage ?: "No se pudo eliminar el cupón"
                }
            _isBusy.value = false
        }
    }

    fun saveTelegramConfig(store: Store, config: TelegramConfig, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            runCatching { telegramRepository.saveTelegramConfig(store, config) }
                .onSuccess {
                    _feedback.value = "Configuración de Bot Telegram guardada"
                    onSaved()
                }
                .onFailure { err ->
                    _error.value = err.localizedMessage ?: "No se pudo guardar la configuración de Telegram"
                }
            _isBusy.value = false
        }
    }

    fun saveTelegramBotToken(
        store: Store,
        rawToken: String,
        onError: (String) -> Unit = {},
        onSaved: (String) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val verifyResult = telegramRepository.verifyTelegramBotToken(rawToken)
            verifyResult
                .onSuccess { username ->
                    runCatching {
                        telegramRepository.saveTelegramBotSecret(store, rawToken, username)
                    }.onSuccess {
                        _feedback.value = if (username.isNotBlank()) {
                            "Bot @$username conectado y guardado para ${store.name}"
                        } else {
                            "Token de Bot Telegram guardado para ${store.name}"
                        }
                        onSaved(username)
                    }.onFailure { err ->
                        val msg = err.localizedMessage ?: "No se pudo guardar el token"
                        _error.value = msg
                        onError(msg)
                    }
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "Token inválido"
                    _error.value = msg
                    onError(msg)
                }
            _isBusy.value = false
        }
    }

    fun deleteTelegramBotToken(store: Store, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            runCatching { telegramRepository.deleteTelegramBotSecret(store) }
                .onSuccess {
                    _feedback.value = "Token de Bot Telegram eliminado y bot pausado"
                    onDone()
                }
                .onFailure { err ->
                    _error.value = err.localizedMessage ?: "No se pudo eliminar el token"
                }
            _isBusy.value = false
        }
    }

    fun approveTelegramOrder(
        store: Store,
        order: TelegramOrder,
        reviewerName: String,
        onDone: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            runCatching { telegramRepository.approveTelegramOrder(store, order, reviewerName) }
                .onSuccess {
                    _feedback.value = if (order.isLayaway) {
                        "Apartado ${order.folioNumber} aprobado y registrado"
                    } else {
                        "Venta ${order.folioNumber} aprobada y registrada"
                    }
                    onDone()
                }
                .onFailure { err ->
                    _error.value = err.localizedMessage ?: "No se pudo aprobar el pedido de Telegram"
                }
            _isBusy.value = false
        }
    }

    fun rejectTelegramOrder(
        store: Store,
        order: TelegramOrder,
        reviewerName: String,
        reason: String,
        onDone: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            runCatching { telegramRepository.rejectTelegramOrder(store, order, reviewerName, reason) }
                .onSuccess {
                    _feedback.value = "Pedido ${order.folioNumber} rechazado y stock devuelto"
                    onDone()
                }
                .onFailure { err ->
                    _error.value = err.localizedMessage ?: "No se pudo rechazar el pedido de Telegram"
                }
            _isBusy.value = false
        }
    }

    fun clearMessages() {
        _feedback.value = null
        _error.value = null
        _couponError.value = null
    }
}

