package com.kalpe.app.data.distribution

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.repository.WorkspaceSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class ReturnablesComodatoRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val workspaceSession: WorkspaceSession
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Debes iniciar sesión.")

    private fun actorName(): String =
        (auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.email
            ?: "Logística").take(100)

    private fun requireWorkspaceRoot(): DocumentReference {
        val wsId = workspaceSession.activeWorkspaceId.value?.trim().orEmpty()
        require(wsId.isNotBlank()) {
            "Envases Retornables y Comodatos requieren un Espacio Corporativo activo."
        }
        return db.collection("workspaces").document(wsId)
    }

    private fun todayIso(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private inline fun <reified T> observeWorkspaceCollection(
        collectionName: String,
        crossinline sortSelector: (T) -> Long
    ): Flow<List<T>> = workspaceSession.activeWorkspaceId.flatMapLatest { wsId ->
        val cleanWs = wsId?.trim().orEmpty()
        if (cleanWs.isBlank()) {
            flowOf(emptyList())
        } else {
            flow {
                val snapFlow = db.collection("workspaces")
                    .document(cleanWs)
                    .collection(collectionName)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(T::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { sortSelector(it) }
                    }
                    .catch { err ->
                        val fs = generateSequence(err) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (fs == null && err is CancellationException) throw err
                        emit(emptyList())
                    }
                emitAll(snapFlow)
            }.flowOn(Dispatchers.IO)
        }
    }

    fun observeReturnableAccounts(): Flow<List<ReturnableContainerAccount>> =
        observeWorkspaceCollection("returnable_containers") { it.createdAt?.seconds ?: 0L }

    fun observeContainerMovements(): Flow<List<ContainerMovement>> =
        observeWorkspaceCollection("container_movements") { it.createdAt?.seconds ?: 0L }

    fun observeComodatoAssets(): Flow<List<ComodatoAsset>> =
        observeWorkspaceCollection("comodato_assets") { it.createdAt?.seconds ?: 0L }

    suspend fun recordContainerMovement(
        companyId: String,
        client: ClientSite,
        containerSku: String,
        containerName: String,
        movementType: ContainerMovementType,
        quantity: Int,
        unitDepositUsd: Double,
        documentRef: String,
        notes: String,
        bcvRate: Double,
        existingAccounts: List<ReturnableContainerAccount>
    ): Result<Int> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        require(companyId.isNotBlank()) { "Empresa activa requerida." }
        val cleanSku = containerSku.trim().uppercase(Locale.ROOT).take(40)
        val cleanName = containerName.trim().take(120)
        require(cleanSku.isNotEmpty() && cleanName.length >= 2) { "SKU y nombre de envase requeridos." }
        require(quantity > 0) { "La cantidad de envases debe ser entero mayor a cero." }

        val existing = existingAccounts.firstOrNull {
            it.companyId == companyId && it.clientId == client.id &&
                it.containerSku.equals(cleanSku, ignoreCase = true)
        }
        val safeSkuId = cleanSku.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "ENV" }
        val accountDocId = existing?.id?.takeIf { it.isNotBlank() } ?: "${client.id}_$safeSkuId"
        val accRef = root.collection("returnable_containers").document(accountDocId)
        val safeDep = unitDepositUsd.coerceAtLeast(0.0)
        val today = todayIso()
        var nextBalance = 0

        db.runTransaction { tx ->
            val ts = FieldValue.serverTimestamp()
            val accSnap = tx.get(accRef)
            val curBalance = if (accSnap.exists()) (accSnap.getLong("balanceQty")?.toInt() ?: 0) else 0

            nextBalance = DistributionCalculator.applyIntegerContainerDelta(curBalance, movementType, quantity)
            require(nextBalance in -100000..100000) { "Saldo de envases fuera de rango permitido." }

            if (accSnap.exists()) {
                val accUpdates = mutableMapOf<String, Any>(
                    "balanceQty" to nextBalance,
                    "updatedAt" to ts
                )
                if (safeDep > 0.0) {
                    accUpdates["unitDepositUsd"] = safeDep
                }
                tx.update(accRef, accUpdates)
            } else {
                tx.set(
                    accRef,
                    mapOf(
                        "userId" to uid,
                        "companyId" to companyId,
                        "clientId" to client.id,
                        "clientName" to client.name.trim().take(120),
                        "containerSku" to cleanSku,
                        "containerName" to cleanName,
                        "balanceQty" to nextBalance,
                        "unitDepositUsd" to safeDep,
                        "createdAt" to ts,
                        "updatedAt" to ts
                    )
                )
            }

            val totalDeposit = quantity * safeDep
            tx.set(
                root.collection("container_movements").document(),
                mapOf(
                    "userId" to uid,
                    "companyId" to companyId,
                    "clientId" to client.id,
                    "clientName" to client.name.trim().take(120),
                    "containerSku" to cleanSku,
                    "containerName" to cleanName,
                    "movementType" to movementType.code,
                    "quantity" to quantity,
                    "unitDepositUsd" to safeDep,
                    "totalDepositUsd" to totalDeposit,
                    "documentRef" to documentRef.trim().take(60),
                    "actorName" to actorName(),
                    "notes" to notes.trim().take(300),
                    "createdAt" to ts
                )
            )

            if (movementType == ContainerMovementType.COBRO_DEPOSITO && totalDeposit > 0.0) {
                tx.set(
                    root.collection("accounting_entries").document(),
                    mapOf(
                        "userId" to uid,
                        "companyId" to companyId,
                        "entryDate" to today,
                        "entryType" to "INGRESO",
                        "category" to "DEPOSITO_ENVASES",
                        "concept" to "Cobro garantía $cleanSku x$quantity — ${client.name}".take(200),
                        "documentRef" to documentRef.trim().ifBlank { cleanSku }.take(60),
                        "paymentMethod" to "GARANTIA_ENVASE",
                        "amountUsd" to totalDeposit,
                        "bcvRate" to bcvRate.coerceAtLeast(1.0),
                        "linkedServiceId" to client.id,
                        "notes" to notes.trim().take(300),
                        "createdAt" to ts,
                        "updatedAt" to ts
                    )
                )
            }
            null
        }.await()

        nextBalance
    }

    suspend fun saveComodatoAsset(
        existingId: String?,
        companyId: String,
        assetCode: String,
        assetName: String,
        serialNumber: String,
        client: ClientSite,
        installedDate: String,
        minMonthlyPurchaseUsd: Double,
        status: ComodatoStatus,
        lastAuditDate: String,
        photoAuditUrl: String,
        notes: String
    ): Result<String> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        val cleanCode = assetCode.trim().uppercase(Locale.ROOT).take(40)
        val cleanName = assetName.trim().take(120)
        require(companyId.isNotBlank()) { "Empresa activa requerida." }
        require(cleanCode.isNotEmpty() && cleanName.length >= 2) { "Código y nombre del equipo requeridos." }

        val ts = FieldValue.serverTimestamp()
        val payload = mutableMapOf<String, Any>(
            "userId" to uid,
            "companyId" to companyId,
            "assetCode" to cleanCode,
            "assetName" to cleanName,
            "serialNumber" to serialNumber.trim().take(80),
            "clientId" to client.id,
            "clientName" to client.name.trim().take(120),
            "installedDate" to installedDate.ifBlank { todayIso() },
            "minMonthlyPurchaseUsd" to minMonthlyPurchaseUsd.coerceAtLeast(0.0),
            "status" to status.code,
            "lastAuditDate" to lastAuditDate,
            "photoAuditUrl" to photoAuditUrl.trim().take(600),
            "notes" to notes.trim().take(400),
            "updatedAt" to ts
        )
        val col = root.collection("comodato_assets")
        if (existingId.isNullOrBlank()) {
            val ref = col.document()
            payload["createdAt"] = ts
            ref.set(payload).await()
            ref.id
        } else {
            payload.remove("userId")
            col.document(existingId).update(payload).await()
            existingId
        }
    }

    suspend fun scheduleComodatoPreventiveMaintenance(
        asset: ComodatoAsset,
        technicianName: String,
        scheduledDate: String,
        notes: String
    ): Result<String> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        val ref = root.collection("maintenance_tasks").document()
        val ts = FieldValue.serverTimestamp()
        ref.set(
            mapOf(
                "userId" to uid,
                "companyId" to asset.companyId,
                "assetId" to asset.id,
                "assetCode" to asset.assetCode,
                "assetDescription" to "${asset.assetName} (Comodato)",
                "location" to asset.clientName,
                "technicianName" to technicianName.ifBlank { "Técnico Planta" }.take(100),
                "frequency" to "MENSUAL",
                "shift" to "MAÑANA",
                "scheduledDate" to scheduledDate.ifBlank { todayIso() },
                "status" to "PENDIENTE",
                "notes" to notes.ifBlank { "Mantenimiento preventivo equipo en comodato ${asset.assetCode}" }.take(300),
                "createdAt" to ts,
                "updatedAt" to ts
            )
        ).await()
        ref.id
    }
}
