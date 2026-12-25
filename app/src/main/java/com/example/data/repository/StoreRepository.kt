package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.CurrencyType
import com.example.data.model.MemberPermissions
import com.example.data.model.MemberRole
import com.example.data.model.MemberStatus
import com.example.data.model.Store
import com.example.data.model.StoreCode
import com.example.data.model.StoreMember
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.security.SecureRandom

class StoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Usuario no autenticado con Google")

    fun observeUserStores(uid: String): Flow<List<Store>> = flow {
        val signedUid = requireUserId()
        check(signedUid == uid)
        val path = "stores"
        emitAll(
            db.collection(path)
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Store::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeStore(storeId: String): Flow<Store?> = flow {
        requireUserId()
        require(storeId.isNotBlank())
        val path = "stores/$storeId"
        emitAll(
            db.collection("stores").document(storeId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(Store::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    if (auth.currentUser != null) {
                        handleFirestoreError(error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeMembers(storeId: String, uid: String): Flow<List<StoreMember>> = flow {
        val signedUid = requireUserId()
        check(signedUid == uid)
        val path = "stores/$storeId/members"
        emitAll(
            db.collection("stores").document(storeId).collection("members")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(StoreMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareBy<StoreMember> { it.role != MemberRole.OWNER.name }
                                .thenBy { it.displayName.lowercase() }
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

    suspend fun createDefaultStoreIfNeeded(
        uid: String,
        displayName: String,
        email: String?,
        photoUrl: String?,
    ): Result<Store> {
        var path = "stores"
        return try {
            val signedUid = requireUserId()
            check(signedUid == uid)

            runCatching { db.enableNetwork().await() }
            val existing = runCatching {
                withTimeout(6_000L) {
                    db.collection("stores")
                        .whereArrayContains("memberUids", uid)
                        .limit(1)
                        .get(Source.SERVER)
                        .await()
                }
            }.getOrElse { err ->
                if (err is CancellationException && err !is TimeoutCancellationException) throw err
                db.collection("stores")
                    .whereArrayContains("memberUids", uid)
                    .limit(1)
                    .get()
                    .await()
            }

            if (!existing.isEmpty) {
                val store = existing.documents.first()
                    .toObject(Store::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (store != null) return Result.success(store)
            }

            val cachedExisting = runCatching {
                db.collection("stores")
                    .whereArrayContains("memberUids", uid)
                    .limit(1)
                    .get(Source.CACHE)
                    .await()
            }.getOrNull()

            val cachedOwnedStore = cachedExisting
                ?.takeIf { !it.isEmpty }
                ?.documents
                ?.firstOrNull()
                ?.toObject(Store::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.takeIf { it.ownerUid == uid && it.id.isNotBlank() && it.joinCode.isNotBlank() }

            val storeRef = if (cachedOwnedStore != null) {
                db.collection("stores").document(cachedOwnedStore.id)
            } else {
                db.collection("stores").document()
            }
            val storeId = storeRef.id
            path = storeRef.path
            val joinCode = cachedOwnedStore?.joinCode ?: generateJoinCode()

            val store = cachedOwnedStore?.copy(
                id = storeId,
                joinCode = joinCode,
                memberUids = (cachedOwnedStore.memberUids + uid).distinct(),
            ) ?: Store(
                id = storeId,
                joinCode = joinCode,
                name = "Mi Tienda kobaltPOS",
                ownerUid = uid,
                memberUids = listOf(uid),
                primaryCurrency = CurrencyType.USD.name,
                exchangeRateBsPerUsd = 45.0,
                taxRatePercent = 16.0,
                lowStockDefaultThreshold = 5,
                autoBackupEnabled = true,
            )
            val storeCode = StoreCode(
                id = joinCode,
                storeId = storeId,
                storeName = store.name,
                joinCode = joinCode,
                ownerUid = uid,
                active = true,
            )
            val ownerMember = StoreMember(
                id = uid,
                uid = uid,
                storeId = storeId,
                memberUids = store.memberUids.ifEmpty { listOf(uid) },
                displayName = displayName.ifBlank { email?.substringBefore("@") ?: "Dueño" },
                email = email,
                photoUrl = photoUrl,
                role = MemberRole.OWNER.name,
                status = MemberStatus.ACTIVE.name,
                permissions = MemberPermissions.forRole(MemberRole.OWNER),
            )

            val batch = db.batch()
            batch.set(storeRef, store.toCreateMap())
            batch.set(db.collection("store_codes").document(joinCode), storeCode.toCreateMap())
            batch.set(storeRef.collection("members").document(uid), ownerMember.toCreateMap())
            try {
                withTimeout(8_000L) {
                    batch.commit().await()
                }
            } catch (_: TimeoutCancellationException) {
                // Queued in Firestore offline persistence cache; will sync automatically when connected.
            }

            // Best-effort update activeStoreId on user profile
            runCatching {
                db.collection("users").document(uid).update(
                    mapOf("activeStoreId" to storeId, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }

            Result.success(store)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createStore(
        uid: String,
        storeName: String,
        primaryCurrency: CurrencyType = CurrencyType.USD,
        exchangeRateBsPerUsd: Double = 45.0,
        taxRatePercent: Double = 16.0,
        lowStockThreshold: Int = 5,
        displayName: String,
        email: String?,
        photoUrl: String?,
    ): Result<Store> {
        var path = "stores"
        return try {
            val signedUid = requireUserId()
            check(signedUid == uid)
            runCatching { db.enableNetwork().await() }

            val storeRef = db.collection("stores").document()
            val storeId = storeRef.id
            path = storeRef.path
            val joinCode = generateJoinCode()
            val safeName = storeName.trim().ifBlank { "Mi Tienda kobaltPOS" }.take(100)

            val store = Store(
                id = storeId,
                joinCode = joinCode,
                name = safeName,
                ownerUid = uid,
                memberUids = listOf(uid),
                primaryCurrency = primaryCurrency.name,
                exchangeRateBsPerUsd = exchangeRateBsPerUsd.coerceAtLeast(0.01),
                taxRatePercent = taxRatePercent.coerceIn(0.0, 100.0),
                lowStockDefaultThreshold = lowStockThreshold.coerceIn(0, 10000),
                autoBackupEnabled = true,
            )
            val storeCode = StoreCode(
                id = joinCode,
                storeId = storeId,
                storeName = safeName,
                joinCode = joinCode,
                ownerUid = uid,
                active = true,
            )
            val ownerMember = StoreMember(
                id = uid,
                uid = uid,
                storeId = storeId,
                memberUids = listOf(uid),
                displayName = displayName.ifBlank { email?.substringBefore("@") ?: "Dueño" },
                email = email,
                photoUrl = photoUrl,
                role = MemberRole.OWNER.name,
                status = MemberStatus.ACTIVE.name,
                permissions = MemberPermissions.forRole(MemberRole.OWNER),
            )

            val batch = db.batch()
            batch.set(storeRef, store.toCreateMap())
            batch.set(db.collection("store_codes").document(joinCode), storeCode.toCreateMap())
            batch.set(storeRef.collection("members").document(uid), ownerMember.toCreateMap())
            withTimeout(15_000L) {
                batch.commit().await()
            }

            runCatching {
                db.collection("users").document(uid).update(
                    mapOf("activeStoreId" to storeId, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }

            Result.success(store)
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                handleFirestoreError(e, OperationType.CREATE, path)
                Result.failure(
                    IllegalStateException(
                        "Tiempo de espera agotado al crear la tienda. Verifica tu conexión e intenta nuevamente.",
                        e
                    )
                )
            } else {
                throw e
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStoreConfiguration(
        store: Store,
        name: String,
        primaryCurrency: CurrencyType,
        exchangeRateBsPerUsd: Double,
        taxRatePercent: Double,
        lowStockThreshold: Int,
        autoBackupEnabled: Boolean,
    ): Result<Unit> {
        val path = "stores/${store.id}"
        return try {
            requireUserId()
            require(store.id.isNotBlank())
            val safeName = name.trim().ifBlank { "Mi Tienda kobaltPOS" }.take(100)
            val batch = db.batch()
            val storeRef = db.collection("stores").document(store.id)
            batch.update(
                storeRef,
                mapOf(
                    "name" to safeName,
                    "primaryCurrency" to primaryCurrency.name,
                    "exchangeRateBsPerUsd" to exchangeRateBsPerUsd.coerceAtLeast(0.01),
                    "taxRatePercent" to taxRatePercent.coerceIn(0.0, 100.0),
                    "lowStockDefaultThreshold" to lowStockThreshold.coerceIn(0, 10000),
                    "autoBackupEnabled" to autoBackupEnabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            if (store.ownerUid == auth.currentUser?.uid && store.joinCode.isNotBlank()) {
                val codeRef = db.collection("store_codes").document(store.joinCode)
                batch.update(
                    codeRef,
                    mapOf(
                        "storeName" to safeName,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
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

    suspend fun joinStoreByCode(
        rawCode: String,
        uid: String,
        displayName: String,
        email: String?,
        photoUrl: String?,
    ): Result<String> {
        val normalizedCode = rawCode.trim().uppercase().replace(" ", "")
        var path = "store_codes/$normalizedCode"
        return try {
            val signedUid = requireUserId()
            check(signedUid == uid)
            require(normalizedCode.matches(Regex("^[A-Z0-9_\\-]+$"))) {
                "El ID de tienda solo puede contener letras, números y guiones"
            }

            val codeSnap = getDocumentFromServerWithRetry(
                db.collection("store_codes").document(normalizedCode)
            )
            if (!codeSnap.exists()) {
                return Result.failure(IllegalArgumentException("No se encontró ninguna tienda con el ID $normalizedCode"))
            }
            val active = codeSnap.getBoolean("active") ?: false
            val targetStoreId = codeSnap.getString("storeId") ?: ""
            val ownerUid = codeSnap.getString("ownerUid")?.trim().orEmpty()
            if (!active || targetStoreId.isBlank()) {
                return Result.failure(IllegalStateException("El código de tienda no está activo"))
            }

            path = "stores/$targetStoreId"
            val alreadyMember = runCatching {
                withTimeout(8_000L) {
                    db.collection("stores")
                        .whereArrayContains("memberUids", uid)
                        .get(Source.SERVER)
                        .await()
                }
            }.getOrElse { err ->
                if (err is CancellationException && err !is TimeoutCancellationException) throw err
                null
            }?.documents?.any { it.id == targetStoreId } == true

            if (alreadyMember) {
                runCatching {
                    db.collection("users").document(uid).update(
                        mapOf("activeStoreId" to targetStoreId, "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                }
                return Result.success(targetStoreId)
            }

            val storeRef = db.collection("stores").document(targetStoreId)
            val memberRef = storeRef.collection("members").document(uid)
            val initialMemberUids = listOfNotNull(
                ownerUid.takeIf { it.isNotBlank() },
                uid,
            ).distinct().take(25)

            val cashierMember = StoreMember(
                id = uid,
                uid = uid,
                storeId = targetStoreId,
                memberUids = initialMemberUids,
                displayName = displayName.ifBlank { email?.substringBefore("@") ?: "Colaborador" },
                email = email,
                photoUrl = photoUrl,
                role = MemberRole.CASHIER.name,
                status = MemberStatus.ACTIVE.name,
                permissions = MemberPermissions.forRole(MemberRole.CASHIER),
            )

            val batch = db.batch()
            batch.update(
                storeRef,
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.set(memberRef, cashierMember.toCreateMap())
            try {
                withTimeout(15_000L) {
                    batch.commit().await()
                }
            } catch (e: TimeoutCancellationException) {
                return Result.failure(
                    IllegalStateException(
                        "No se pudo completar la conexión con la tienda. Verifica tu conexión a internet e intenta nuevamente.",
                        e
                    )
                )
            }

            runCatching {
                db.collection("users").document(uid).update(
                    mapOf("activeStoreId" to targetStoreId, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }

            Result.success(targetStoreId)
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                handleFirestoreError(e, OperationType.WRITE, path)
                Result.failure(
                    IllegalStateException(
                        "Tiempo de espera agotado al conectar con el servidor de kobaltPOS. Verifica tu conexión e intenta nuevamente.",
                        e
                    )
                )
            } else {
                throw e
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            val mapped = if (isOfflineOrUnavailableError(e)) {
                IllegalStateException(
                    "No se pudo conectar con el servidor de kobaltPOS. Verifica tu Wi-Fi o datos móviles e intenta nuevamente.",
                    e
                )
            } else {
                e
            }
            Result.failure(mapped)
        }
    }

    private suspend fun getDocumentFromServerWithRetry(docRef: DocumentReference): DocumentSnapshot {
        var lastError: Throwable? = null
        repeat(2) { attempt ->
            runCatching { db.enableNetwork().await() }
            try {
                return withTimeout(12_000L) {
                    docRef.get(Source.SERVER).await()
                }
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) {
                    lastError = e
                    if (attempt == 0) delay(450L)
                } else {
                    throw e
                }
            } catch (e: Exception) {
                lastError = e
                val transient = isOfflineOrUnavailableError(e)
                if (!transient || attempt == 1) {
                    throw e
                }
                delay(450L)
            }
        }
        throw IllegalStateException(
            "No se pudo conectar con el servidor de kobaltPOS. Verifica tu Wi-Fi o datos móviles e intenta nuevamente.",
            lastError
        )
    }

    private fun isOfflineOrUnavailableError(error: Throwable): Boolean {
        if (error is TimeoutCancellationException) return true
        val causes = generateSequence(error) { it.cause }.toList()
        val fsEx = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        if (fsEx != null && (
                fsEx.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                    fsEx.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
                )
        ) {
            return true
        }
        return causes.any { cause ->
            val msg = cause.message?.lowercase().orEmpty()
            msg.contains("client is offline") ||
                msg.contains("unavailable") ||
                msg.contains("failed to get document because")
        }
    }

    suspend fun propagateMemberUids(store: Store): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (store.id.isBlank() || store.memberUids.isEmpty()) return Result.success(Unit)
        val path = "stores/${store.id}"
        return try {
            val targetMembers = store.memberUids.distinct().take(25)
            val storeRef = db.collection("stores").document(store.id)

            // 1. Sync "members" collection directly by member UID when caller is owner/manager.
            //    This ensures newly joined members (or older ones missing ownerUid in memberUids)
            //    become visible to the owner and all managers right away.
            val canManageMembers = store.ownerUid == uid || runCatching {
                val selfDoc = storeRef.collection("members").document(uid).get().await()
                val status = selfDoc.getString("status")
                val canManage = (selfDoc.get("permissions") as? Map<*, *>)?.get("canManageUsers") as? Boolean
                status == MemberStatus.ACTIVE.name && canManage == true
            }.getOrDefault(false)

            if (canManageMembers) {
                val memberBatch = db.batch()
                var memberOpsCount = 0
                for (memberUid in targetMembers) {
                    val memberDocRef = storeRef.collection("members").document(memberUid)
                    val doc = runCatching {
                        withTimeout(6_000L) { memberDocRef.get(Source.SERVER).await() }
                    }.getOrElse { err ->
                        if (err is CancellationException && err !is TimeoutCancellationException) throw err
                        runCatching { memberDocRef.get().await() }.getOrNull()
                    }
                    if (doc != null && doc.exists()) {
                        val existingUids = (doc.get("memberUids") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                        if (existingUids.toSet() != targetMembers.toSet()) {
                            memberBatch.update(
                                doc.reference,
                                mapOf(
                                    "memberUids" to targetMembers,
                                    "updatedAt" to FieldValue.serverTimestamp(),
                                )
                            )
                            memberOpsCount++
                        }
                    }
                }
                if (memberOpsCount > 0) {
                    memberBatch.commit().await()
                }
            }

            // 2. Sync operational subcollections visible to the current member.
            val operationalCollections = listOf("products", "customers", "sales", "notifications", "coupons")
            val batch = db.batch()
            var opsCount = 0

            for (colName in operationalCollections) {
                val docs = storeRef.collection(colName)
                    .whereArrayContains("memberUids", uid)
                    .get()
                    .await()
                for (doc in docs.documents) {
                    val existingUids = (doc.get("memberUids") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                    if (existingUids.toSet() != targetMembers.toSet()) {
                        batch.update(
                            doc.reference,
                            mapOf(
                                "memberUids" to targetMembers,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                        opsCount++
                    }
                }
            }
            // Also propagate layaways memberUids strictly when caller is Owner or Admin
            val isAdminOrOwner = store.ownerUid == uid || runCatching {
                val selfDoc = storeRef.collection("members").document(uid).get().await()
                val status = selfDoc.getString("status")
                val role = selfDoc.getString("role")
                status == MemberStatus.ACTIVE.name && (role == MemberRole.OWNER.name || role == MemberRole.ADMIN.name)
            }.getOrDefault(false)
            if (isAdminOrOwner) {
                runCatching {
                    val layawayDocs = storeRef.collection("layaways")
                        .whereArrayContains("memberUids", uid)
                        .get()
                        .await()
                    for (doc in layawayDocs.documents) {
                        val existingUids = (doc.get("memberUids") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                        if (existingUids.toSet() != targetMembers.toSet()) {
                            batch.update(
                                doc.reference,
                                mapOf(
                                    "memberUids" to targetMembers,
                                    "updatedAt" to FieldValue.serverTimestamp(),
                                )
                            )
                            opsCount++
                        }
                    }
                }
            }
            if (opsCount > 0) {
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemberAccess(
        storeId: String,
        memberUid: String,
        role: MemberRole,
        status: MemberStatus,
        permissions: MemberPermissions,
    ): Result<Unit> {
        val path = "stores/$storeId/members/$memberUid"
        return try {
            requireUserId()
            db.collection("stores").document(storeId)
                .collection("members").document(memberUid)
                .update(
                    mapOf(
                        "role" to role.name,
                        "status" to status.name,
                        "permissions" to permissions.toMap(),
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

    suspend fun removeMember(store: Store, memberUid: String): Result<Unit> {
        val path = "stores/${store.id}/members/$memberUid"
        return try {
            val uid = requireUserId()
            require(store.id.isNotBlank())
            require(store.ownerUid == uid) { "Solo el dueño puede expulsar miembros de la tienda" }
            require(memberUid.isNotBlank() && memberUid != store.ownerUid) {
                "No se puede expulsar al dueño de la tienda"
            }

            runCatching { db.enableNetwork().await() }
            val storeRef = db.collection("stores").document(store.id)
            val updatedMemberUids = store.memberUids
                .filter { it != memberUid }
                .ifEmpty { listOf(store.ownerUid) }
                .distinct()
                .take(25)

            val batch = db.batch()
            batch.update(
                storeRef,
                mapOf(
                    "memberUids" to updatedMemberUids,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.delete(storeRef.collection("members").document(memberUid))
            withTimeout(15_000L) {
                batch.commit().await()
            }

            // Best-effort remove the expelled member from subcollection memberUids
            runCatching {
                propagateMemberUids(store.copy(memberUids = updatedMemberUids))
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                handleFirestoreError(e, OperationType.DELETE, path)
                Result.failure(
                    IllegalStateException(
                        "Tiempo de espera agotado al expulsar al miembro. Verifica tu conexión.",
                        e
                    )
                )
            } else {
                throw e
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveStore(store: Store): Result<Unit> {
        val path = "stores/${store.id}"
        return try {
            val uid = requireUserId()
            require(store.id.isNotBlank())
            require(store.ownerUid != uid) {
                "Como dueño no puedes salir de tu tienda; puedes eliminarla desde Ajustes."
            }

            runCatching { db.enableNetwork().await() }
            val storeRef = db.collection("stores").document(store.id)
            val remainingMembers = store.memberUids
                .filter { it != uid }
                .ifEmpty { listOfNotNull(store.ownerUid.takeIf { it.isNotBlank() }) }
                .distinct()
                .take(25)

            // Best-effort strip self from operational subcollections while still a member
            if (remainingMembers.isNotEmpty()) {
                runCatching {
                    val operationalCollections = listOf("products", "customers", "sales", "notifications", "coupons")
                    val cleanupBatch = db.batch()
                    var cleanupOps = 0
                    for (colName in operationalCollections) {
                        val docs = storeRef.collection(colName)
                            .whereArrayContains("memberUids", uid)
                            .get()
                            .await()
                        for (doc in docs.documents) {
                            if (cleanupOps >= 450) break
                            cleanupBatch.update(
                                doc.reference,
                                mapOf(
                                    "memberUids" to FieldValue.arrayRemove(uid),
                                    "updatedAt" to FieldValue.serverTimestamp(),
                                )
                            )
                            cleanupOps++
                        }
                    }
                    if (cleanupOps > 0) {
                        withTimeout(8_000L) { cleanupBatch.commit().await() }
                    }
                }
            }

            val batch = db.batch()
            batch.update(
                storeRef,
                mapOf(
                    "memberUids" to FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.delete(storeRef.collection("members").document(uid))
            withTimeout(15_000L) {
                batch.commit().await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                handleFirestoreError(e, OperationType.DELETE, path)
                Result.failure(
                    IllegalStateException(
                        "Tiempo de espera agotado al salir de la tienda. Verifica tu conexión.",
                        e
                    )
                )
            } else {
                throw e
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStore(store: Store): Result<Unit> {
        val path = "stores/${store.id}"
        return try {
            val uid = requireUserId()
            require(store.id.isNotBlank())
            require(store.ownerUid == uid) {
                "Solo el dueño puede eliminar esta tienda."
            }

            runCatching { db.enableNetwork().await() }
            val storeRef = db.collection("stores").document(store.id)

            // 1. Delete products, customers, notifications, coupons, and layaways in chunks
            val deletableRefs = mutableListOf<DocumentReference>()
            for (colName in listOf("products", "customers", "notifications", "coupons", "layaways")) {
                val snap = runCatching {
                    withTimeout(8_000L) {
                        storeRef.collection(colName)
                            .whereArrayContains("memberUids", uid)
                            .get(Source.SERVER)
                            .await()
                    }
                }.getOrElse { err ->
                    if (err is CancellationException && err !is TimeoutCancellationException) throw err
                    storeRef.collection(colName)
                        .whereArrayContains("memberUids", uid)
                        .get()
                        .await()
                }
                snap.documents.forEach { deletableRefs.add(it.reference) }
            }

            // 2. Collect non-owner member docs (both via query and direct UID lookup)
            val nonOwnerMemberRefs = linkedMapOf<String, DocumentReference>()
            val memberQuerySnap = runCatching {
                storeRef.collection("members")
                    .whereArrayContains("memberUids", uid)
                    .get()
                    .await()
            }.getOrNull()
            memberQuerySnap?.documents?.forEach { doc ->
                if (doc.id != uid) {
                    nonOwnerMemberRefs[doc.id] = doc.reference
                }
            }
            for (memberUid in store.memberUids) {
                if (memberUid != uid && !nonOwnerMemberRefs.containsKey(memberUid)) {
                    val ref = storeRef.collection("members").document(memberUid)
                    val exists = runCatching { ref.get().await().exists() }.getOrDefault(false)
                    if (exists) {
                        nonOwnerMemberRefs[memberUid] = ref
                    }
                }
            }
            deletableRefs.addAll(nonOwnerMemberRefs.values)
            deleteReferencesInChunks(deletableRefs)

            // 3. Collect sales so they can be atomically deleted with the parent store document
            val salesSnap = runCatching {
                withTimeout(8_000L) {
                    storeRef.collection("sales")
                        .whereArrayContains("memberUids", uid)
                        .get(Source.SERVER)
                        .await()
                }
            }.getOrElse { err ->
                if (err is CancellationException && err !is TimeoutCancellationException) throw err
                storeRef.collection("sales")
                    .whereArrayContains("memberUids", uid)
                    .get()
                    .await()
            }

            // 4. Final atomic batch: delete sales (within batch limit), owner member doc, store_code, and store
            val finalBatch = db.batch()
            var opsRemaining = 490
            if (store.joinCode.isNotBlank()) {
                finalBatch.delete(db.collection("store_codes").document(store.joinCode))
                opsRemaining--
            }
            finalBatch.delete(storeRef.collection("members").document(uid))
            opsRemaining--
            finalBatch.delete(storeRef)
            opsRemaining--

            for (saleDoc in salesSnap.documents) {
                if (opsRemaining <= 0) break
                finalBatch.delete(saleDoc.reference)
                opsRemaining--
            }

            withTimeout(15_000L) {
                finalBatch.commit().await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                handleFirestoreError(e, OperationType.DELETE, path)
                Result.failure(
                    IllegalStateException(
                        "Tiempo de espera agotado al eliminar la tienda. Verifica tu conexión e intenta nuevamente.",
                        e
                    )
                )
            } else {
                throw e
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private suspend fun deleteReferencesInChunks(refs: List<DocumentReference>) {
        if (refs.isEmpty()) return
        refs.chunked(450).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { ref -> batch.delete(ref) }
            withTimeout(15_000L) {
                batch.commit().await()
            }
        }
    }

    private fun generateJoinCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val rng = SecureRandom()
        val num = (1000 + rng.nextInt(9000)).toString()
        val suffix = buildString {
            repeat(2) { append(chars[rng.nextInt(chars.length)]) }
        }
        return "KBL-$num-$suffix"
    }
}
