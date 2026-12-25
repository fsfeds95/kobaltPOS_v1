package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.KobaltDatabase
import com.example.data.local.PreferencesManager
import com.example.data.local.UserAppPreferences
import com.example.data.model.CurrencyType
import com.example.data.model.MemberPermissions
import com.example.data.model.MemberRole
import com.example.data.model.MemberStatus
import com.example.data.model.Store
import com.example.data.model.StoreMember
import com.example.data.model.ThemePreference
import com.example.data.repository.AuthRepository
import com.example.data.repository.StoreRepository
import com.example.util.VariantColorPreset
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class StoreSessionUiState(
    val user: FirebaseUser? = null,
    val isLoadingStore: Boolean = true,
    val stores: List<Store> = emptyList(),
    val activeStore: Store? = null,
    val members: List<StoreMember> = emptyList(),
    val currentMember: StoreMember? = null,
    val preferences: UserAppPreferences = UserAppPreferences(),
    val needsOnboarding: Boolean = false,
    val isBusy: Boolean = false,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null,
) {
    val activePermissions: MemberPermissions
        get() = when {
            currentMember != null -> currentMember.permissions
            activeStore != null && activeStore.ownerUid == user?.uid -> MemberPermissions.forRole(MemberRole.OWNER)
            else -> MemberPermissions.forRole(MemberRole.CASHIER)
        }

    val currentRole: MemberRole
        get() {
            val raw = currentMember?.role
            return MemberRole.entries.firstOrNull { it.name == raw }
                ?: if (activeStore?.ownerUid == user?.uid) MemberRole.OWNER else MemberRole.CASHIER
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
class StoreSessionViewModel(
    application: Application,
    private val userId: String,
) : AndroidViewModel(application) {

    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        application.getString(R.string.firestore_database_id)
    )
    private val authRepository = AuthRepository(db)
    private val storeRepository = StoreRepository(db)
    private val prefsManager = PreferencesManager(application)

    private val _isLoadingStore = MutableStateFlow(true)
    private val _isBusy = MutableStateFlow(false)
    private val _feedback = MutableStateFlow<String?>(null)
    private val _error = MutableStateFlow<String?>(null)
    private val _lastPropagatedMemberSignature = MutableStateFlow("")

    private val storesFlow = if (userId.isNotBlank()) {
        storeRepository.observeUserStores(userId).catch { err ->
            _error.value = err.localizedMessage ?: "Error cargando tienda"
            emit(emptyList())
        }
    } else {
        flowOf(emptyList())
    }

    private val activeStoreFlow = combine(storesFlow, prefsManager.preferences) { stores, prefs ->
        val selected = stores.firstOrNull { it.id == prefs.activeStoreId } ?: stores.firstOrNull()
        selected
    }.distinctUntilChanged()

    private val membersFlow = activeStoreFlow.flatMapLatest { store ->
        if (store == null || userId.isBlank()) {
            flowOf(emptyList())
        } else {
            storeRepository.observeMembers(store.id, userId).catch {
                emit(emptyList())
            }
        }
    }

    val uiState: StateFlow<StoreSessionUiState> = combine(
        storesFlow,
        activeStoreFlow,
        membersFlow,
        prefsManager.preferences,
        _isLoadingStore,
        _isBusy,
        _feedback,
        _error,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val stores = values[0] as List<Store>
        val activeStore = values[1] as Store?
        @Suppress("UNCHECKED_CAST")
        val members = values[2] as List<StoreMember>
        val prefs = values[3] as UserAppPreferences
        val loadingStore = values[4] as Boolean
        val busy = values[5] as Boolean
        val feedback = values[6] as String?
        val error = values[7] as String?

        val firebaseUser = Firebase.auth.currentUser
        val currentMember = members.firstOrNull { it.uid == userId }
        val needsOnboarding = userId.isNotBlank() &&
            activeStore != null &&
            prefs.onboardingCompletedForUid != userId

        StoreSessionUiState(
            user = firebaseUser,
            isLoadingStore = loadingStore,
            stores = stores,
            activeStore = activeStore,
            members = members,
            currentMember = currentMember,
            preferences = prefs,
            needsOnboarding = needsOnboarding,
            isBusy = busy,
            feedbackMessage = feedback,
            errorMessage = error,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StoreSessionUiState(user = Firebase.auth.currentUser, isLoadingStore = true)
    )

    init {
        if (userId.isNotBlank()) {
            bootstrapUserAndDefaultStore()
            observeAndPropagateMemberships()
        } else {
            _isLoadingStore.value = false
        }
    }

    private fun bootstrapUserAndDefaultStore() {
        viewModelScope.launch {
            _isLoadingStore.value = true
            val user = Firebase.auth.currentUser
            if (user != null && user.uid == userId) {
                runCatching { db.enableNetwork().await() }
                authRepository.ensureUserProfile(user)
                val prefs = runCatching { prefsManager.preferences.first() }.getOrNull()
                val alreadyBootstrapped = prefs != null && (
                    prefs.defaultStoreBootstrappedForUid == user.uid ||
                        prefs.onboardingCompletedForUid == user.uid
                    )
                if (!alreadyBootstrapped) {
                    val result = storeRepository.createDefaultStoreIfNeeded(
                        uid = user.uid,
                        displayName = user.displayName ?: user.email?.substringBefore("@") ?: "Dueño kobaltPOS",
                        email = user.email,
                        photoUrl = user.photoUrl?.toString(),
                    )
                    result.onSuccess { store ->
                        prefsManager.markDefaultStoreBootstrapped(user.uid)
                        if (prefs?.activeStoreId.isNullOrBlank()) {
                            prefsManager.setActiveStoreId(store.id)
                        }
                        prefsManager.recordSyncTimestamp(System.currentTimeMillis())
                    }.onFailure { err ->
                        _error.value = err.localizedMessage ?: "No se pudo inicializar la tienda predeterminada"
                    }
                } else if (prefs.defaultStoreBootstrappedForUid != user.uid) {
                    prefsManager.markDefaultStoreBootstrapped(user.uid)
                }
            }
            _isLoadingStore.value = false
        }
    }

    private fun observeAndPropagateMemberships() {
        viewModelScope.launch {
            activeStoreFlow
                .map { store -> store }
                .collect { store ->
                    if (store != null && store.memberUids.isNotEmpty()) {
                        val signature = "${store.id}:${store.memberUids.sorted().joinToString(",")}"
                        if (signature != _lastPropagatedMemberSignature.value) {
                            val result = storeRepository.propagateMemberUids(store)
                            if (result.isSuccess) {
                                _lastPropagatedMemberSignature.value = signature
                            }
                        }
                    }
                }
        }
    }

    fun updateStoreConfiguration(
        name: String,
        primaryCurrency: CurrencyType,
        exchangeRateBsPerUsd: Double,
        taxRatePercent: Double,
        lowStockThreshold: Int,
        autoBackupEnabled: Boolean,
        onComplete: (() -> Unit)? = null,
    ) {
        val store = uiState.value.activeStore ?: return
        viewModelScope.launch {
            _error.value = null
            _feedback.value = null
            _isBusy.value = true
            storeRepository.updateStoreConfiguration(
                store = store,
                name = name,
                primaryCurrency = primaryCurrency,
                exchangeRateBsPerUsd = exchangeRateBsPerUsd,
                taxRatePercent = taxRatePercent,
                lowStockThreshold = lowStockThreshold,
                autoBackupEnabled = autoBackupEnabled,
            ).onSuccess {
                prefsManager.recordSyncTimestamp(System.currentTimeMillis())
                _feedback.value = "Configuración guardada y sincronizada"
                onComplete?.invoke()
            }.onFailure { err ->
                _error.value = err.localizedMessage ?: "No se pudo guardar la configuración"
            }
            _isBusy.value = false
        }
    }

    fun joinStoreByCode(rawCode: String, onSuccess: (() -> Unit)? = null) {
        val user = Firebase.auth.currentUser ?: return
        val cleanCode = rawCode.trim()
            .removePrefix("kobaltpos://join/")
            .removePrefix("KOBALTPOS://JOIN/")
            .trim()
        viewModelScope.launch {
            _error.value = null
            _feedback.value = null
            _isBusy.value = true
            storeRepository.joinStoreByCode(
                rawCode = cleanCode,
                uid = user.uid,
                displayName = user.displayName ?: user.email?.substringBefore("@") ?: "Colaborador",
                email = user.email,
                photoUrl = user.photoUrl?.toString(),
            ).onSuccess { newStoreId ->
                prefsManager.setActiveStoreId(newStoreId)
                prefsManager.markOnboardingCompleted(user.uid)
                prefsManager.recordSyncTimestamp(System.currentTimeMillis())
                _feedback.value = "Conectado a la tienda $cleanCode"
                onSuccess?.invoke()
            }.onFailure { err ->
                _error.value = err.localizedMessage ?: "No se pudo unir con ese ID de tienda"
            }
            _isBusy.value = false
        }
    }

    fun switchActiveStore(storeId: String) {
        viewModelScope.launch {
            prefsManager.setActiveStoreId(storeId)
            _feedback.value = "Tienda activa actualizada"
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            if (userId.isNotBlank()) {
                prefsManager.markOnboardingCompleted(userId)
            }
        }
    }

    fun reopenOnboarding() {
        viewModelScope.launch {
            prefsManager.markOnboardingCompleted("")
        }
    }

    fun updateMemberAccess(
        memberUid: String,
        role: MemberRole,
        status: MemberStatus,
        permissions: MemberPermissions,
    ) {
        val storeId = uiState.value.activeStore?.id ?: return
        viewModelScope.launch {
            _isBusy.value = true
            storeRepository.updateMemberAccess(storeId, memberUid, role, status, permissions)
                .onSuccess {
                    _feedback.value = "Permisos de miembro actualizados"
                }
                .onFailure { err ->
                    _error.value = err.localizedMessage ?: "Error al actualizar permisos"
                }
            _isBusy.value = false
        }
    }

    fun createStore(
        name: String,
        primaryCurrency: CurrencyType = CurrencyType.USD,
        exchangeRateBsPerUsd: Double = 45.0,
        taxRatePercent: Double = 16.0,
        onSuccess: (() -> Unit)? = null,
    ) {
        val user = Firebase.auth.currentUser ?: return
        viewModelScope.launch {
            _error.value = null
            _feedback.value = null
            _isBusy.value = true
            storeRepository.createStore(
                uid = user.uid,
                storeName = name,
                primaryCurrency = primaryCurrency,
                exchangeRateBsPerUsd = exchangeRateBsPerUsd,
                taxRatePercent = taxRatePercent,
                displayName = user.displayName ?: user.email?.substringBefore("@") ?: "Dueño kobaltPOS",
                email = user.email,
                photoUrl = user.photoUrl?.toString(),
            ).onSuccess { newStore ->
                prefsManager.markDefaultStoreBootstrapped(user.uid)
                prefsManager.markOnboardingCompleted(user.uid)
                prefsManager.setActiveStoreId(newStore.id)
                prefsManager.recordSyncTimestamp(System.currentTimeMillis())
                _feedback.value = "Tienda \"${newStore.name}\" creada (${newStore.joinCode})"
                onSuccess?.invoke()
            }.onFailure { err ->
                _error.value = err.localizedMessage ?: "No se pudo crear la tienda"
            }
            _isBusy.value = false
        }
    }

    fun deleteStore(targetStore: Store, onSuccess: (() -> Unit)? = null) {
        viewModelScope.launch {
            _error.value = null
            _feedback.value = null
            _isBusy.value = true
            val remainingStoreId = uiState.value.stores.firstOrNull { it.id != targetStore.id }?.id.orEmpty()
            storeRepository.deleteStore(targetStore)
                .onSuccess {
                    clearLocalCacheForStore(targetStore.id)
                    if (userId.isNotBlank()) {
                        prefsManager.markDefaultStoreBootstrapped(userId)
                        prefsManager.markOnboardingCompleted(userId)
                        runCatching {
                            db.collection("users").document(userId).update(
                                mapOf(
                                    "activeStoreId" to if (remainingStoreId.isNotBlank()) remainingStoreId else FieldValue.delete(),
                                    "updatedAt" to FieldValue.serverTimestamp(),
                                )
                            ).await()
                        }
                    }
                    prefsManager.setActiveStoreId(remainingStoreId)
                    prefsManager.recordSyncTimestamp(System.currentTimeMillis())
                    _error.value = null
                    _feedback.value = "Tienda \"${targetStore.name}\" eliminada"
                    onSuccess?.invoke()
                }
                .onFailure { err ->
                    _error.value = err.localizedMessage ?: "No se pudo eliminar la tienda"
                }
            _isBusy.value = false
        }
    }

    fun removeMember(targetStore: Store, member: StoreMember, onSuccess: (() -> Unit)? = null) {
        viewModelScope.launch {
            _error.value = null
            _feedback.value = null
            _isBusy.value = true
            storeRepository.removeMember(targetStore, member.uid)
                .onSuccess {
                    prefsManager.recordSyncTimestamp(System.currentTimeMillis())
                    _feedback.value = "${member.displayName} fue expulsado de ${targetStore.name}"
                    onSuccess?.invoke()
                }
                .onFailure { err ->
                    _error.value = err.localizedMessage ?: "No se pudo expulsar al miembro"
                }
            _isBusy.value = false
        }
    }

    fun leaveStore(targetStore: Store, onSuccess: (() -> Unit)? = null) {
        viewModelScope.launch {
            _error.value = null
            _feedback.value = null
            _isBusy.value = true
            val remainingStoreId = uiState.value.stores.firstOrNull { it.id != targetStore.id }?.id.orEmpty()
            storeRepository.leaveStore(targetStore)
                .onSuccess {
                    clearLocalCacheForStore(targetStore.id)
                    if (userId.isNotBlank()) {
                        prefsManager.markDefaultStoreBootstrapped(userId)
                        prefsManager.markOnboardingCompleted(userId)
                        runCatching {
                            db.collection("users").document(userId).update(
                                mapOf(
                                    "activeStoreId" to if (remainingStoreId.isNotBlank()) remainingStoreId else FieldValue.delete(),
                                    "updatedAt" to FieldValue.serverTimestamp(),
                                )
                            ).await()
                        }
                    }
                    prefsManager.setActiveStoreId(remainingStoreId)
                    prefsManager.recordSyncTimestamp(System.currentTimeMillis())
                    _error.value = null
                    _feedback.value = "Saliste de \"${targetStore.name}\""
                    onSuccess?.invoke()
                }
                .onFailure { err ->
                    _error.value = err.localizedMessage ?: "No se pudo salir de la tienda"
                }
            _isBusy.value = false
        }
    }

    private suspend fun clearLocalCacheForStore(storeId: String) {
        withContext(Dispatchers.IO) {
            runCatching {
                com.example.data.worker.ProductPhotoSyncScheduler.cancelForStore(getApplication(), storeId)
                com.example.data.worker.ProductVideoSyncScheduler.cancelForStore(getApplication(), storeId)
                val dao = KobaltDatabase.getInstance(getApplication()).cacheDao()
                dao.clearProductsForStore(storeId)
                dao.clearPendingPhotoUploadsForStore(storeId)
                dao.clearPendingVideoUploadsForStore(storeId)
                dao.clearSalesForStore(storeId)
                dao.clearBackupsForStore(storeId)
                com.example.util.ProductImageProcessor.clearStoreStagedPhotos(getApplication(), storeId)
                com.example.util.ProductVideoProcessor.clearStoreStagedVideos(getApplication(), storeId)
            }
        }
    }

    fun setThemePreference(theme: ThemePreference) {
        viewModelScope.launch {
            prefsManager.setTheme(theme)
        }
    }

    fun setLowStockAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsManager.setLowStockAlertsEnabled(enabled)
        }
    }

    fun setWidgetsOrder(order: List<String>) {
        viewModelScope.launch {
            prefsManager.setWidgetOrder(order)
        }
    }

    fun addCustomCategory(category: String) {
        viewModelScope.launch {
            prefsManager.addCustomCategory(category)
        }
    }

    fun addCustomSize(size: String) {
        viewModelScope.launch {
            prefsManager.addCustomSize(size)
        }
    }

    fun addCustomColor(color: VariantColorPreset) {
        viewModelScope.launch {
            prefsManager.addCustomColor(color)
        }
    }

    fun forceSync(onDone: (() -> Unit)? = null) {
        val store = uiState.value.activeStore
        viewModelScope.launch {
            _isBusy.value = true
            runCatching { db.enableNetwork().await() }
            if (store != null && store.memberUids.isNotEmpty()) {
                storeRepository.propagateMemberUids(store)
            }
            prefsManager.recordSyncTimestamp(System.currentTimeMillis())
            _feedback.value = "Sincronización completada"
            _isBusy.value = false
            onDone?.invoke()
        }
    }

    fun signOut(context: Context, onComplete: () -> Unit = {}) {
        val credManager = CredentialManager.create(context)
        authRepository.signOut(credManager, viewModelScope, onComplete)
    }

    fun clearMessages() {
        _feedback.value = null
        _error.value = null
    }
}
