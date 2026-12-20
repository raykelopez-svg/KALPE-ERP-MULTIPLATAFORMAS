package com.kalpe.app.data.repository

import android.content.Context
import com.kalpe.app.R
import com.kalpe.app.data.firebase.OperationType
import com.kalpe.app.data.firebase.handleFirestoreError
import com.kalpe.app.data.importer.ParsedMachineryRow
import com.kalpe.app.data.importer.ParsedWorkerRow
import com.kalpe.app.data.model.EppBatchLineInput
import com.kalpe.app.data.model.EppRecord
import com.kalpe.app.data.model.EppRecordType
import com.kalpe.app.data.model.MachineryAsset
import com.kalpe.app.data.model.MachineryMoveType
import com.kalpe.app.data.model.MachineryMovement
import com.kalpe.app.data.model.MachineryStatus
import com.kalpe.app.data.model.MaintenanceFrequency
import com.kalpe.app.data.model.MaintenanceShift
import com.kalpe.app.data.model.MaintenanceStatus
import com.kalpe.app.data.model.MaintenanceTask
import com.kalpe.app.data.model.MovementType
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.Worker
import com.kalpe.app.data.model.WorkerStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class EppMachineryRepository private constructor(
    private val dbProvider: Lazy<FirebaseFirestore>,
    private val workspaceSession: WorkspaceSession
) {
    constructor(db: FirebaseFirestore, workspaceSession: WorkspaceSession) : this(
        lazyOf(db),
        workspaceSession
    )

    constructor(context: Context, workspaceSession: WorkspaceSession) : this(
        lazy { com.kalpe.app.data.firebase.FirestoreProvider.get(context) },
        workspaceSession
    )

    private val db: FirebaseFirestore get() = dbProvider.value
    private val auth by lazy { Firebase.auth }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para acceder al ERP.")

    private fun userRoot(uid: String) = workspaceSession.resolveRoot(db, uid)

    private fun <T> observeSubcollection(
        subcollection: String,
        clazz: Class<T>
    ): Flow<List<T>> = workspaceSession.activeWorkspaceId.flatMapLatest { wsId ->
        flow {
            val uid = requireUserId()
            val path = "${workspaceSession.resolvePathPrefix(uid, wsId)}/$subcollection"
            emitAll(
                workspaceSession.resolveRoot(db, uid, wsId).collection(subcollection)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val ex = firestoreError ?: (error as? Exception)
                        if (ex != null && auth.currentUser?.uid == uid) {
                            handleFirestoreError(ex, OperationType.LIST, path)
                        }
                        throw error
                    }
            )
        }
    }.flowOn(Dispatchers.IO)

    fun observeWorkers(): Flow<List<Worker>> = observeSubcollection("workers", Worker::class.java)
    fun observeEppRecords(pageSize: Long = 40L): Flow<List<EppRecord>> =
        workspaceSession.activeWorkspaceId.flatMapLatest { wsId ->
            flow {
                val uid = requireUserId()
                val path = "${workspaceSession.resolvePathPrefix(uid, wsId)}/epp_records"
                emitAll(
                    workspaceSession.resolveRoot(db, uid, wsId)
                        .collection("epp_records")
                        .orderBy("createdAt", Query.Direction.DESCENDING)
                        .limit(pageSize)
                        .snapshots()
                        .map { snapshot ->
                            snapshot.toObjects(EppRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        }
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            val ex = firestoreError ?: (error as? Exception)
                            if (ex != null && auth.currentUser?.uid == uid) {
                                handleFirestoreError(ex, OperationType.LIST, path)
                            }
                            throw error
                        }
                )
            }
        }.flowOn(Dispatchers.IO)
    fun observeMachineryAssets(): Flow<List<MachineryAsset>> = observeSubcollection("machinery_assets", MachineryAsset::class.java)
    fun observeMachineryMovements(): Flow<List<MachineryMovement>> = observeSubcollection("machinery_movements", MachineryMovement::class.java)
    fun observeMaintenanceTasks(): Flow<List<MaintenanceTask>> = observeSubcollection("maintenance_tasks", MaintenanceTask::class.java)

    // Workers, EPP, and Machinery data are loaded strictly from real project files (no fake sample data).

    // --- PHASE 3: WORKERS & EPP/UNIFORMS ---

    suspend fun saveWorker(
        existingId: String?,
        companyId: String,
        companyName: String,
        cedula: String,
        fullName: String,
        role: String,
        workCenter: String,
        status: WorkerStatus,
        hireDate: String,
        exitDate: String,
        shirtSize: String,
        pantsSize: String,
        bootSize: String,
        workStartTime: String = "07:00",
        workEndTime: String = "16:00",
        workDaysPattern: String = "Lun-Vie",
        isInterdiario: Boolean = false
    ): Result<Unit> {
        var path = "users/unknown/workers"
        return try {
            val uid = requireUserId()
            val cleanCedula = cedula.trim().uppercase(Locale.ROOT).take(30)
            val cleanName = fullName.trim().take(120)
            require(companyId.isNotBlank()) { "Empresa activa requerida." }
            require(cleanCedula.length >= 4) { "Cédula inválida (mín. 4 caracteres)." }
            require(cleanName.length >= 2) { "Nombre completo requerido." }

            val col = userRoot(uid).collection("workers")
            val ts = FieldValue.serverTimestamp()
            val data = mutableMapOf<String, Any>(
                "companyId" to companyId,
                "companyName" to companyName.trim().ifBlank { "Mi Empresa" }.take(120),
                "cedula" to cleanCedula,
                "fullName" to cleanName,
                "role" to role.trim().take(100),
                "workCenter" to workCenter.trim().take(120),
                "status" to status.code,
                "hireDate" to hireDate.trim().take(30),
                "exitDate" to exitDate.trim().take(30),
                "shirtSize" to shirtSize.trim().ifBlank { "M" }.uppercase(Locale.ROOT).take(12),
                "pantsSize" to pantsSize.trim().ifBlank { "32" }.uppercase(Locale.ROOT).take(12),
                "bootSize" to bootSize.trim().ifBlank { "40" }.uppercase(Locale.ROOT).take(12),
                "workStartTime" to workStartTime.trim().ifBlank { "07:00" }.take(16),
                "workEndTime" to workEndTime.trim().ifBlank { "16:00" }.take(16),
                "workDaysPattern" to workDaysPattern.trim().ifBlank { "Lun-Vie" }.take(60),
                "isInterdiario" to isInterdiario,
                "updatedAt" to ts
            )
            if (existingId.isNullOrBlank()) {
                val ref = col.document()
                path = ref.path
                data["userId"] = uid
                data["createdAt"] = ts
                ref.set(data).await()
            } else {
                val ref = col.document(existingId)
                path = ref.path
                ref.update(data).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteWorker(workerId: String): Result<Unit> {
        var path = "users/unknown/workers/$workerId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("workers").document(workerId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun recordEppMovement(
        companyId: String,
        recordType: EppRecordType,
        worker: Worker,
        linkedProduct: Product?,
        itemCode: String,
        itemDescription: String,
        size: String,
        quantity: Double,
        reason: String,
        notes: String,
        deliveredBy: String,
        existingRecordCount: Int
    ): Result<String> {
        var path = "users/unknown/epp_records"
        return try {
            val uid = requireUserId()
            require(companyId.isNotBlank()) { "Empresa activa requerida." }
            val cleanCode = (linkedProduct?.sku ?: itemCode).trim().uppercase(Locale.ROOT).take(40)
            val cleanDesc = (linkedProduct?.description ?: itemDescription).trim().take(160)
            val cleanSize = size.trim().ifBlank { "U" }.uppercase(Locale.ROOT).take(16)
            val cleanReason = reason.trim().take(120)
            require(cleanCode.isNotEmpty()) { "Código del EPP o uniforme requerido." }
            require(cleanDesc.length >= 2) { "Descripción del artículo requerida." }
            require(quantity > 0.0 && quantity <= 10_000.0) { "Cantidad inválida." }
            require(cleanReason.length >= 2) { "Indica el motivo del movimiento." }

            if (linkedProduct != null && recordType == EppRecordType.ENTREGA) {
                require(linkedProduct.currentStock >= quantity) {
                    "Stock insuficiente en almacén para ${linkedProduct.sku}. Disponible: ${linkedProduct.currentStock}."
                }
            }

            val prefix = if (recordType == EppRecordType.ENTREGA) "EPP" else "RET"
            val controlNumber = String.format(Locale.US, "%s-2026-%04d", prefix, existingRecordCount + 1)
            val todayIso = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())

            val root = userRoot(uid)
            val recRef = root.collection("epp_records").document()
            path = recRef.path
            val ts = FieldValue.serverTimestamp()
            val actor = deliveredBy.trim().ifBlank { "Seguridad y Salud" }.take(100)

            val batch = db.batch()
            batch.set(recRef, mapOf(
                "userId" to uid,
                "companyId" to companyId,
                "controlNumber" to controlNumber,
                "recordType" to recordType.code,
                "workerId" to worker.id,
                "workerCedula" to worker.cedula,
                "workerName" to worker.fullName,
                "workerRole" to worker.role,
                "workCenter" to worker.workCenter,
                "productId" to (linkedProduct?.id ?: ""),
                "itemCode" to cleanCode,
                "itemDescription" to cleanDesc,
                "size" to cleanSize,
                "quantity" to quantity,
                "reason" to cleanReason,
                "notes" to notes.trim().take(300),
                "deliveredBy" to actor,
                "recordDate" to todayIso,
                "createdAt" to ts
            ))

            if (linkedProduct != null) {
                val newStock = if (recordType == EppRecordType.ENTREGA) {
                    (linkedProduct.currentStock - quantity).coerceAtLeast(0.0)
                } else {
                    linkedProduct.currentStock + quantity
                }
                batch.update(
                    root.collection("products").document(linkedProduct.id),
                    mapOf("currentStock" to newStock, "updatedAt" to ts)
                )
                val movType = if (recordType == EppRecordType.ENTREGA) {
                    MovementType.SALIDA_ENTREGA
                } else {
                    MovementType.RETORNO
                }
                batch.set(root.collection("kardex").document(), mapOf(
                    "userId" to uid,
                    "companyId" to linkedProduct.companyId,
                    "productId" to linkedProduct.id,
                    "productSku" to linkedProduct.sku,
                    "productName" to linkedProduct.description,
                    "movementType" to movType.code,
                    "documentRef" to controlNumber,
                    "quantity" to quantity,
                    "unitCostUsd" to linkedProduct.averageCostUsd,
                    "resultingStock" to newStock,
                    "notes" to "${recordType.label} EPP talla $cleanSize • ${worker.fullName} (${worker.cedula})".take(240),
                    "actorName" to actor,
                    "createdAt" to ts
                ))
            }

            batch.commit().await()
            Result.success(controlNumber)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Records a complete multi-item EPP/Uniforms Delivery Note or Return Note atomically.
     * All delivery lines share one sequential numeric N° Control (e.g. "2643"), while returns
     * can preserve each returned item's original delivery N° Control.
     */
    suspend fun recordEppBatchNote(
        companyId: String,
        recordType: EppRecordType,
        worker: Worker,
        lines: List<EppBatchLineInput>,
        notes: String,
        deliveredBy: String,
        controlNumber: String,
        recordDateIso: String = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
    ): Result<Pair<String, List<EppRecord>>> {
        var path = "users/unknown/epp_records"
        return try {
            val uid = requireUserId()
            require(companyId.isNotBlank()) { "Empresa activa requerida." }
            require(lines.isNotEmpty()) { "Agrega al menos un equipo o prenda a la nota." }
            val cleanControl = controlNumber.trim().take(40)
            require(cleanControl.isNotEmpty()) { "Número de control requerido." }
            val cleanDate = recordDateIso.trim().take(30)
            val actor = deliveredBy.trim().ifBlank { "Seguridad y Salud" }.take(100)
            val cleanNotes = notes.trim().take(300)

            val root = userRoot(uid)
            val ts = FieldValue.serverTimestamp()
            val batch = db.batch()
            val runningStockByProd = mutableMapOf<String, Double>()
            val createdRecords = ArrayList<EppRecord>(lines.size)

            lines.forEach { line ->
                val linked = line.linkedProduct
                val cleanCode = (linked?.sku ?: line.itemCode).trim().uppercase(Locale.ROOT).ifBlank { "NUEVO" }.take(40)
                val cleanDesc = (linked?.description ?: line.itemDescription).trim().take(160)
                val cleanSize = line.size.trim().ifBlank { "U" }.uppercase(Locale.ROOT).take(16)
                val cleanReason = line.reason.trim().take(120)
                require(cleanDesc.length >= 2) { "Descripción del artículo requerida." }
                require(line.quantity > 0.0 && line.quantity <= 10_000.0) { "Cantidad inválida para $cleanDesc." }
                require(cleanReason.length >= 2) { "Indica el motivo del movimiento para $cleanDesc." }

                val lineControl = if (recordType == EppRecordType.RETORNO && line.referenceControlNumber.isNotBlank()) {
                    line.referenceControlNumber.trim().take(40)
                } else {
                    cleanControl
                }

                val recRef = root.collection("epp_records").document()
                path = recRef.path
                batch.set(recRef, mapOf(
                    "userId" to uid,
                    "companyId" to companyId,
                    "controlNumber" to lineControl,
                    "recordType" to recordType.code,
                    "workerId" to worker.id,
                    "workerCedula" to worker.cedula,
                    "workerName" to worker.fullName,
                    "workerRole" to worker.role,
                    "workCenter" to worker.workCenter,
                    "productId" to (linked?.id ?: ""),
                    "itemCode" to cleanCode,
                    "itemDescription" to cleanDesc,
                    "size" to cleanSize,
                    "quantity" to line.quantity,
                    "reason" to cleanReason,
                    "notes" to cleanNotes,
                    "deliveredBy" to actor,
                    "recordDate" to cleanDate,
                    "createdAt" to ts
                ))

                createdRecords.add(
                    EppRecord(
                        id = recRef.id,
                        userId = uid,
                        companyId = companyId,
                        controlNumber = lineControl,
                        recordType = recordType.code,
                        workerId = worker.id,
                        workerCedula = worker.cedula,
                        workerName = worker.fullName,
                        workerRole = worker.role,
                        workCenter = worker.workCenter,
                        productId = linked?.id ?: "",
                        itemCode = cleanCode,
                        itemDescription = cleanDesc,
                        size = cleanSize,
                        quantity = line.quantity,
                        reason = cleanReason,
                        notes = cleanNotes,
                        deliveredBy = actor,
                        recordDate = cleanDate
                    )
                )

                if (recordType == EppRecordType.ENTREGA) {
                    require(linked != null) {
                        "Para dar, debes tener en inventario: selecciona un artículo real de EPP/Uniformes con stock disponible para \"$cleanDesc\"."
                    }
                }
                if (linked != null) {
                    val prevStock = runningStockByProd[linked.id] ?: linked.currentStock
                    if (recordType == EppRecordType.ENTREGA) {
                        require(prevStock >= line.quantity) {
                            "Stock insuficiente para ${linked.description} (${linked.sku}): disponible $prevStock vs requerido ${line.quantity}."
                        }
                    }
                    val newStock = if (recordType == EppRecordType.ENTREGA) {
                        (prevStock - line.quantity).coerceAtLeast(0.0)
                    } else {
                        prevStock + line.quantity
                    }
                    runningStockByProd[linked.id] = newStock
                    batch.update(
                        root.collection("products").document(linked.id),
                        mapOf("currentStock" to newStock, "updatedAt" to ts)
                    )
                    val movType = if (recordType == EppRecordType.ENTREGA) {
                        MovementType.SALIDA_ENTREGA
                    } else {
                        MovementType.RETORNO
                    }
                    batch.set(root.collection("kardex").document(), mapOf(
                        "userId" to uid,
                        "companyId" to linked.companyId,
                        "productId" to linked.id,
                        "productSku" to linked.sku,
                        "productName" to linked.description,
                        "movementType" to movType.code,
                        "documentRef" to lineControl,
                        "quantity" to line.quantity,
                        "unitCostUsd" to linked.averageCostUsd,
                        "resultingStock" to newStock,
                        "notes" to "EPP ${recordType.label}: ${worker.fullName} (${worker.cedula}) Talla $cleanSize".take(240),
                        "actorName" to actor,
                        "createdAt" to ts
                    ))
                }
            }

            batch.commit().await()
            Result.success(cleanControl to createdRecords)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun importWorkersBatch(
        companyId: String,
        rows: List<ParsedWorkerRow>,
        replaceExisting: Boolean,
        existingWorkers: List<Worker>
    ): Result<Pair<Int, Int>> {
        var path = "users/unknown/workers"
        return try {
            val uid = requireUserId()
            require(companyId.isNotBlank()) { "Empresa activa requerida." }
            require(rows.isNotEmpty()) { "No hay trabajadores válidos para importar." }

            val col = userRoot(uid).collection("workers")
            path = col.path
            val ts = FieldValue.serverTimestamp()
            val byCedula = existingWorkers.associateBy { it.cedula.trim().uppercase(Locale.ROOT) }

            val ops = mutableListOf<() -> Unit>()
            var created = 0
            var updated = 0

            val uniqueRows = rows.associateBy { it.cedula.trim().uppercase(Locale.ROOT) }.values.toList()
            val toDelete = if (replaceExisting) {
                val incomingSet = uniqueRows.map { it.cedula.trim().uppercase(Locale.ROOT) }.toSet()
                existingWorkers.filter { it.cedula.trim().uppercase(Locale.ROOT) !in incomingSet }
            } else emptyList()

            val chunks = mutableListOf<com.google.firebase.firestore.WriteBatch>()
            var batch = db.batch()
            var countInBatch = 0
            fun flushIfFull() {
                if (countInBatch >= 400) {
                    chunks.add(batch)
                    batch = db.batch()
                    countInBatch = 0
                }
            }

            toDelete.forEach { w ->
                batch.delete(col.document(w.id))
                countInBatch++
                flushIfFull()
            }

            uniqueRows.forEach { row ->
                val key = row.cedula.trim().uppercase(Locale.ROOT)
                val existing = byCedula[key]
                val payload = mutableMapOf<String, Any>(
                    "companyId" to companyId,
                    "companyName" to row.companyName.ifBlank { "Mi Empresa" }.take(120),
                    "cedula" to key.take(30),
                    "fullName" to row.fullName.take(120),
                    "role" to row.role.take(100),
                    "workCenter" to row.workCenter.take(120),
                    "status" to row.status.code,
                    "hireDate" to row.hireDate.take(30),
                    "exitDate" to row.exitDate.take(30),
                    "shirtSize" to row.shirtSize.take(12),
                    "pantsSize" to row.pantsSize.take(12),
                    "bootSize" to row.bootSize.take(12),
                    "updatedAt" to ts
                )
                if (existing != null) {
                    batch.update(col.document(existing.id), payload)
                    updated++
                } else {
                    payload["userId"] = uid
                    payload["createdAt"] = ts
                    batch.set(col.document(), payload)
                    created++
                }
                countInBatch++
                flushIfFull()
            }

            if (countInBatch > 0) chunks.add(batch)
            chunks.forEach { it.commit().await() }
            Result.success(created to updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- PHASE 4: MACHINERY FLEET, TR/RT MOVEMENTS & MAINTENANCE ---

    suspend fun saveMachineryAsset(
        existingId: String?,
        companyId: String,
        code: String,
        previousCode: String,
        category: String,
        description: String,
        model: String,
        quantity: Double,
        currentLocation: String,
        status: MachineryStatus,
        observations: String
    ): Result<Unit> {
        var path = "users/unknown/machinery_assets"
        return try {
            val uid = requireUserId()
            val cleanCode = code.trim().uppercase(Locale.ROOT).take(40)
            val cleanDesc = description.trim().take(160)
            require(companyId.isNotBlank()) { "Empresa activa requerida." }
            require(cleanCode.length >= 2) { "Código de equipo requerido (ej. AM-AS-010)." }
            require(cleanDesc.length >= 2) { "Descripción del equipo requerida." }

            val col = userRoot(uid).collection("machinery_assets")
            val ts = FieldValue.serverTimestamp()
            val payload = mutableMapOf<String, Any>(
                "companyId" to companyId,
                "code" to cleanCode,
                "previousCode" to previousCode.trim().uppercase(Locale.ROOT).take(40),
                "category" to category.trim().ifBlank { "MAQUINARIA" }.uppercase(Locale.ROOT).take(80),
                "description" to cleanDesc,
                "model" to model.trim().take(80),
                "quantity" to quantity.coerceAtLeast(1.0),
                "currentLocation" to currentLocation.trim().ifBlank { "ALMACEN PRINCIPAL" }.take(120),
                "status" to status.code,
                "observations" to observations.trim().take(300),
                "updatedAt" to ts
            )
            if (existingId.isNullOrBlank()) {
                val ref = col.document()
                path = ref.path
                payload["userId"] = uid
                payload["createdAt"] = ts
                ref.set(payload).await()
            } else {
                val ref = col.document(existingId)
                path = ref.path
                ref.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMachineryAsset(assetId: String): Result<Unit> {
        var path = "users/unknown/machinery_assets/$assetId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("machinery_assets").document(assetId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun recordMachineryMovement(
        companyId: String,
        asset: MachineryAsset,
        movementType: MachineryMoveType,
        destinationLocation: String,
        resultingStatus: MachineryStatus,
        transportName: String,
        receiverName: String,
        dispatcherName: String,
        reason: String,
        notes: String,
        existingMoveCount: Int
    ): Result<String> {
        var path = "users/unknown/machinery_movements"
        return try {
            val uid = requireUserId()
            val cleanDest = destinationLocation.trim().take(120)
            val cleanReceiver = receiverName.trim().take(100)
            val cleanReason = reason.trim().take(200)
            require(cleanDest.isNotEmpty()) { "Indica la ubicación de destino." }
            require(cleanReceiver.isNotEmpty()) { "Indica quién recibe el equipo." }
            require(cleanReason.length >= 2) { "Indica el motivo del ${movementType.label.lowercase()}." }

            val controlNumber = String.format(Locale.US, "%s-2026-%04d", movementType.prefix, existingMoveCount + 1)
            val root = userRoot(uid)
            val movRef = root.collection("machinery_movements").document()
            val assetRef = root.collection("machinery_assets").document(asset.id)
            path = movRef.path
            val ts = FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.set(movRef, mapOf(
                "userId" to uid,
                "companyId" to companyId,
                "controlNumber" to controlNumber,
                "movementType" to movementType.code,
                "assetId" to asset.id,
                "assetCode" to asset.code,
                "assetDescription" to asset.description,
                "originLocation" to asset.currentLocation.ifBlank { "ALMACEN PRINCIPAL" },
                "destinationLocation" to cleanDest,
                "resultingStatus" to resultingStatus.code,
                "transportName" to transportName.trim().take(100),
                "receiverName" to cleanReceiver,
                "dispatcherName" to dispatcherName.trim().ifBlank { "Almacén" }.take(100),
                "reason" to cleanReason,
                "notes" to notes.trim().take(300),
                "createdAt" to ts
            ))
            val assetUpdate = mutableMapOf<String, Any>(
                "currentLocation" to cleanDest,
                "status" to resultingStatus.code,
                "updatedAt" to ts
            )
            if (notes.isNotBlank()) {
                assetUpdate["observations"] = "${controlNumber}: ${notes.trim()}".take(300)
            }
            batch.update(assetRef, assetUpdate)
            batch.commit().await()
            Result.success(controlNumber)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveMaintenanceTask(
        existingId: String?,
        companyId: String,
        asset: MachineryAsset?,
        assetCode: String,
        assetDescription: String,
        location: String,
        technicianName: String,
        frequency: MaintenanceFrequency,
        shift: MaintenanceShift,
        scheduledDate: String,
        status: MaintenanceStatus,
        notes: String
    ): Result<Unit> {
        var path = "users/unknown/maintenance_tasks"
        return try {
            val uid = requireUserId()
            val cleanCode = (asset?.code ?: assetCode).trim().uppercase(Locale.ROOT).take(40)
            val cleanDesc = (asset?.description ?: assetDescription).trim().take(160)
            val cleanLoc = (if (location.isNotBlank()) location else asset?.currentLocation.orEmpty()).trim().take(120)
            val cleanTech = technicianName.trim().take(100)
            val cleanDate = scheduledDate.trim().take(30)
            require(companyId.isNotBlank()) { "Empresa activa requerida." }
            require(cleanCode.isNotEmpty()) { "Código de equipo requerido." }
            require(cleanDesc.length >= 2) { "Descripción del equipo requerida." }
            require(cleanLoc.isNotEmpty()) { "Ubicación de visita requerida." }
            require(cleanTech.length >= 2) { "Nombre del técnico requerido." }
            require(cleanDate.length >= 4) { "Fecha programada requerida (ej. 2026-12-20)." }

            val col = userRoot(uid).collection("maintenance_tasks")
            val ts = FieldValue.serverTimestamp()
            val payload = mutableMapOf<String, Any>(
                "assetId" to (asset?.id ?: ""),
                "assetCode" to cleanCode,
                "assetDescription" to cleanDesc,
                "location" to cleanLoc,
                "technicianName" to cleanTech,
                "frequency" to frequency.code,
                "shift" to shift.code,
                "scheduledDate" to cleanDate,
                "status" to status.code,
                "notes" to notes.trim().take(300),
                "updatedAt" to ts
            )
            if (existingId.isNullOrBlank()) {
                val ref = col.document()
                path = ref.path
                payload["userId"] = uid
                payload["companyId"] = companyId
                payload["createdAt"] = ts
                ref.set(payload).await()
            } else {
                val ref = col.document(existingId)
                path = ref.path
                ref.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMaintenanceStatus(
        taskId: String,
        newStatus: MaintenanceStatus,
        notes: String,
        newDate: String? = null
    ): Result<Unit> {
        var path = "users/unknown/maintenance_tasks/$taskId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("maintenance_tasks").document(taskId)
            path = ref.path
            val payload = mutableMapOf<String, Any>(
                "status" to newStatus.code,
                "notes" to notes.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!newDate.isNullOrBlank()) {
                payload["scheduledDate"] = newDate.trim().take(30)
            }
            ref.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMaintenanceTask(taskId: String): Result<Unit> {
        var path = "users/unknown/maintenance_tasks/$taskId"
        return try {
            val uid = requireUserId()
            val ref = userRoot(uid).collection("maintenance_tasks").document(taskId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMaintenanceTasksForMonth(
        companyId: String,
        yearMonth: String
    ): Result<Int> {
        var path = "users/unknown/maintenance_tasks"
        return try {
            val uid = requireUserId()
            val cleanYm = yearMonth.trim()
            require(companyId.isNotBlank() && Regex("^\\d{4}-\\d{2}$").matches(cleanYm)) {
                "Empresa y periodo AAAA-MM requeridos."
            }
            val col = userRoot(uid).collection("maintenance_tasks")
            path = col.path
            val snap = col.whereEqualTo("companyId", companyId).get().await()
            val targets = snap.documents.filter { doc ->
                val date = doc.getString("scheduledDate").orEmpty().trim()
                date.startsWith("$cleanYm-")
            }
            var batch = db.batch()
            var countInBatch = 0
            val batches = mutableListOf<com.google.firebase.firestore.WriteBatch>()
            targets.forEach { doc ->
                batch.delete(doc.reference)
                countInBatch++
                if (countInBatch >= 400) {
                    batches.add(batch)
                    batch = db.batch()
                    countInBatch = 0
                }
            }
            if (countInBatch > 0) batches.add(batch)
            batches.forEach { it.commit().await() }
            Result.success(targets.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun importMachineryBatch(
        companyId: String,
        rows: List<ParsedMachineryRow>,
        replaceExisting: Boolean,
        existingAssets: List<MachineryAsset>
    ): Result<Pair<Int, Int>> {
        var path = "users/unknown/machinery_assets"
        return try {
            val uid = requireUserId()
            require(companyId.isNotBlank()) { "Empresa activa requerida." }
            require(rows.isNotEmpty()) { "No hay equipos válidos para importar." }

            val col = userRoot(uid).collection("machinery_assets")
            path = col.path
            val ts = FieldValue.serverTimestamp()
            val byCode = existingAssets.associateBy { it.code.trim().uppercase(Locale.ROOT) }
            val uniqueRows = rows.associateBy { it.code.trim().uppercase(Locale.ROOT) }.values.toList()

            val toDelete = if (replaceExisting) {
                val incomingCodes = uniqueRows.map { it.code.trim().uppercase(Locale.ROOT) }.toSet()
                existingAssets.filter { it.code.trim().uppercase(Locale.ROOT) !in incomingCodes }
            } else emptyList()

            val chunks = mutableListOf<com.google.firebase.firestore.WriteBatch>()
            var batch = db.batch()
            var countInBatch = 0
            fun flushIfFull() {
                if (countInBatch >= 400) {
                    chunks.add(batch)
                    batch = db.batch()
                    countInBatch = 0
                }
            }

            toDelete.forEach { asset ->
                batch.delete(col.document(asset.id))
                countInBatch++
                flushIfFull()
            }

            var created = 0
            var updated = 0
            uniqueRows.forEach { row ->
                val key = row.code.trim().uppercase(Locale.ROOT)
                val existing = byCode[key]
                val payload = mutableMapOf<String, Any>(
                    "companyId" to companyId,
                    "code" to key.take(40),
                    "previousCode" to row.previousCode.take(40),
                    "category" to row.category.take(80),
                    "description" to row.description.take(160),
                    "model" to row.model.take(80),
                    "quantity" to row.quantity.coerceAtLeast(1.0),
                    "currentLocation" to row.currentLocation.take(120),
                    "status" to row.status.code,
                    "observations" to row.observations.take(300),
                    "updatedAt" to ts
                )
                if (existing != null) {
                    batch.update(col.document(existing.id), payload)
                    updated++
                } else {
                    payload["userId"] = uid
                    payload["createdAt"] = ts
                    batch.set(col.document(), payload)
                    created++
                }
                countInBatch++
                flushIfFull()
            }

            if (countInBatch > 0) chunks.add(batch)
            chunks.forEach { it.commit().await() }
            Result.success(created to updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
