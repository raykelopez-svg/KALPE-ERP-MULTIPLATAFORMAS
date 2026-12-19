package com.kalpe.app.data.repository

import android.content.Context
import com.kalpe.app.data.firebase.OperationType
import com.kalpe.app.data.firebase.handleFirestoreError
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.DeliveryNoteScope
import com.kalpe.app.data.model.DeliveryNoteType
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.InterCompanyRequestStatus
import com.kalpe.app.data.model.InterCompanyStockRequest
import com.kalpe.app.data.model.MovementType
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.ReceptionLogDirection
import com.kalpe.app.data.model.ReceptionLogType
import com.kalpe.app.data.model.ReceptionStatus
import com.kalpe.app.data.model.ServiceModality
import com.kalpe.app.data.model.Worker
import com.kalpe.app.data.model.WorkerLoan
import com.kalpe.app.data.model.WorkerLoanDuration
import com.kalpe.app.data.model.WorkerLoanStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class GroupLoansRepository private constructor(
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
            ?: throw IllegalStateException("Debes iniciar sesión con Google para operar préstamos interempresa.")

    private fun root(uid: String) = workspaceSession.resolveRoot(db, uid)

    private fun <T> observeCollection(subcollection: String, clazz: Class<T>): Flow<List<T>> =
        workspaceSession.activeWorkspaceId.flatMapLatest { wsId ->
            flow {
                val uid = requireUserId()
                val path = "${workspaceSession.resolvePathPrefix(uid, wsId)}/$subcollection"
                emitAll(
                    workspaceSession.resolveRoot(db, uid, wsId).collection(subcollection)
                        .snapshots()
                        .map { snap -> snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                        .catch { err ->
                            val fsError = generateSequence(err) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (fsError == null && err is CancellationException) throw err
                            val ex = fsError ?: (err as? Exception)
                            if (ex != null && auth.currentUser?.uid == uid) {
                                handleFirestoreError(ex, OperationType.LIST, path)
                            }
                            throw err
                        }
                )
            }
        }.flowOn(Dispatchers.IO)

    fun observeWorkerLoans(): Flow<List<WorkerLoan>> =
        observeCollection("worker_loans", WorkerLoan::class.java)

    fun observeInterCompanyRequests(): Flow<List<InterCompanyStockRequest>> =
        observeCollection("inter_company_requests", InterCompanyStockRequest::class.java)

    suspend fun saveWorkerLoan(
        existingId: String?,
        worker: Worker,
        hiringCompanyName: String,
        borrowingCompany: Company,
        durationType: WorkerLoanDuration,
        targetClientName: String,
        startDate: String,
        endDate: String,
        notes: String
    ): Result<Unit> {
        var path = "worker_loans"
        return try {
            val uid = requireUserId()
            require(worker.companyId != borrowingCompany.id) {
                "La empresa receptora debe ser distinta a la empresa contratante (${hiringCompanyName})."
            }
            val col = root(uid).collection("worker_loans")
            val ts = FieldValue.serverTimestamp()
            val payload = mutableMapOf<String, Any>(
                "workerId" to worker.id,
                "workerName" to worker.fullName.trim().take(120),
                "workerCedula" to worker.cedula.trim().take(30),
                "workerRole" to worker.role.trim().take(100),
                "hiringCompanyId" to worker.companyId,
                "hiringCompanyName" to hiringCompanyName.trim().take(120),
                "borrowingCompanyId" to borrowingCompany.id,
                "borrowingCompanyName" to borrowingCompany.shortName.ifBlank { borrowingCompany.name }.take(120),
                "durationType" to durationType.code,
                "indefiniteLoan" to (durationType == WorkerLoanDuration.INDEFINIDO),
                "targetClientName" to targetClientName.trim().take(120),
                "startDate" to startDate.trim().ifBlank { todayIso() }.take(30),
                "endDate" to (if (durationType == WorkerLoanDuration.INDEFINIDO) "" else endDate.trim().take(30)),
                "status" to WorkerLoanStatus.PENDIENTE.code,
                "approvedBy" to "",
                "approvedAt" to "",
                "rejectionReason" to "",
                "notes" to notes.trim().take(300),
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

    suspend fun approveWorkerLoan(loanId: String, approverName: String): Result<Unit> {
        var path = "worker_loans/$loanId"
        return try {
            val uid = requireUserId()
            val ref = root(uid).collection("worker_loans").document(loanId)
            path = ref.path
            ref.update(
                mapOf(
                    "status" to WorkerLoanStatus.ACTIVO.code,
                    "approvedBy" to approverName.trim().ifBlank { "Gerencia" }.take(100),
                    "approvedAt" to todayIso(),
                    "rejectionReason" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rejectWorkerLoan(loanId: String, reason: String, actorName: String): Result<Unit> {
        var path = "worker_loans/$loanId"
        return try {
            val uid = requireUserId()
            val cleanReason = reason.trim().take(240)
            require(cleanReason.length >= 3) { "Indica el motivo del rechazo del préstamo (mín. 3 caracteres)." }
            val ref = root(uid).collection("worker_loans").document(loanId)
            path = ref.path
            ref.update(
                mapOf(
                    "status" to WorkerLoanStatus.RECHAZADO.code,
                    "approvedBy" to actorName.trim().ifBlank { "Gerencia" }.take(100),
                    "approvedAt" to todayIso(),
                    "rejectionReason" to cleanReason,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun finishWorkerLoan(loanId: String): Result<Unit> {
        var path = "worker_loans/$loanId"
        return try {
            val uid = requireUserId()
            val ref = root(uid).collection("worker_loans").document(loanId)
            path = ref.path
            ref.update(
                mapOf(
                    "status" to WorkerLoanStatus.FINALIZADO.code,
                    "endDate" to todayIso(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteWorkerLoan(loanId: String): Result<Unit> {
        var path = "worker_loans/$loanId"
        return try {
            val uid = requireUserId()
            val ref = root(uid).collection("worker_loans").document(loanId)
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

    suspend fun createInterCompanyStockRequest(
        requestingCompany: Company,
        sourceCompany: Company,
        requesterName: String,
        items: List<ErpLineItem>,
        notes: String
    ): Result<String> {
        var path = "inter_company_requests"
        return try {
            val uid = requireUserId()
            require(requestingCompany.id != sourceCompany.id) { "Debes seleccionar otra empresa del grupo." }
            require(items.isNotEmpty()) { "Agrega al menos un producto a solicitar." }
            val reqCode = "INT-${requestingCompany.shortName.take(4).uppercase(Locale.ROOT)}-${System.currentTimeMillis() % 10000}"
            val ref = root(uid).collection("inter_company_requests").document()
            path = ref.path
            val ts = FieldValue.serverTimestamp()
            ref.set(
                mapOf(
                    "userId" to uid,
                    "requestCode" to reqCode,
                    "requestingCompanyId" to requestingCompany.id,
                    "requestingCompanyName" to requestingCompany.shortName.ifBlank { requestingCompany.name }.take(120),
                    "sourceCompanyId" to sourceCompany.id,
                    "sourceCompanyName" to sourceCompany.shortName.ifBlank { sourceCompany.name }.take(120),
                    "requesterName" to requesterName.trim().ifBlank { "Almacén" }.take(100),
                    "approverName" to "",
                    "status" to InterCompanyRequestStatus.PENDIENTE.code,
                    "items" to items.take(100).map { it.toMap() },
                    "linkedDeliveryNoteId" to "",
                    "linkedDeliveryNoteCode" to "",
                    "notes" to notes.trim().take(300),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            ).await()
            Result.success(reqCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Source company approves an inter-company request:
     * 1) Deducts stock from source company's matching products
     * 2) Credits stock to requesting company's matching SKU (or creates product if absent)
     * 3) Emits an Internal Delivery Note under source company + bidirectional Kardex entries
     * 4) Logs an exit alert in Reception for physical gate verification
     */
    suspend fun approveAndDispatchStockRequest(
        request: InterCompanyStockRequest,
        sourceCompany: Company,
        sourceProducts: List<Product>,
        targetProducts: List<Product>,
        approverName: String,
        bcvRate: Double
    ): Result<String> {
        var path = "inter_company_requests/${request.id}"
        return try {
            val uid = requireUserId()
            require(request.statusEnum() == InterCompanyRequestStatus.PENDIENTE) {
                "Esta solicitud ya fue procesada."
            }
            val parsed = request.parsedItems()
            require(parsed.isNotEmpty()) { "La solicitud no tiene ítems válidos." }

            val root = root(uid)
            val ts = FieldValue.serverTimestamp()
            val batch = db.batch()

            val controlNumber = String.format(Locale.US, "%s-INT-%04d", sourceCompany.prefixNe, sourceCompany.nextNeNumber)
            val noteRef = root.collection("delivery_notes").document()
            var totalUsd = 0.0
            val finalLines = mutableListOf<Map<String, Any>>()

            parsed.forEach { item ->
                val srcProd = sourceProducts.firstOrNull {
                    it.id == item.productId || it.sku.equals(item.sku, ignoreCase = true)
                } ?: throw IllegalStateException("El SKU ${item.sku} ya no existe en ${sourceCompany.shortName}.")
                require(srcProd.currentStock >= item.quantity) {
                    "Stock insuficiente en ${sourceCompany.shortName} para ${srcProd.sku} (disp: ${srcProd.currentStock})."
                }

                val newSourceStock = (srcProd.currentStock - item.quantity).coerceAtLeast(0.0)
                val unitCost = if (item.unitCostUsd > 0.0) item.unitCostUsd else srcProd.averageCostUsd
                totalUsd += item.quantity * unitCost

                batch.update(
                    root.collection("products").document(srcProd.id),
                    mapOf("currentStock" to newSourceStock, "updatedAt" to ts)
                )

                val outKardexRef = root.collection("kardex").document()
                batch.set(
                    outKardexRef,
                    mapOf(
                        "userId" to uid,
                        "companyId" to sourceCompany.id,
                        "productId" to srcProd.id,
                        "productSku" to srcProd.sku,
                        "productName" to srcProd.description,
                        "movementType" to MovementType.SALIDA_ENTREGA.code,
                        "documentRef" to controlNumber,
                        "quantity" to item.quantity,
                        "unitCostUsd" to unitCost,
                        "resultingStock" to newSourceStock,
                        "notes" to "Préstamo/Transferencia interna a ${request.requestingCompanyName} (${request.requestCode})".take(240),
                        "actorName" to approverName.trim().ifBlank { "Almacén" }.take(100),
                        "createdAt" to ts
                    )
                )

                val existingTarget = targetProducts.firstOrNull {
                    it.sku.equals(srcProd.sku, ignoreCase = true)
                }
                if (existingTarget != null) {
                    val newTargetStock = existingTarget.currentStock + item.quantity
                    batch.update(
                        root.collection("products").document(existingTarget.id),
                        mapOf("currentStock" to newTargetStock, "updatedAt" to ts)
                    )
                    val inKardexRef = root.collection("kardex").document()
                    batch.set(
                        inKardexRef,
                        mapOf(
                            "userId" to uid,
                            "companyId" to request.requestingCompanyId,
                            "productId" to existingTarget.id,
                            "productSku" to existingTarget.sku,
                            "productName" to existingTarget.description,
                            "movementType" to MovementType.AJUSTE_POSITIVO.code,
                            "documentRef" to controlNumber,
                            "quantity" to item.quantity,
                            "unitCostUsd" to unitCost,
                            "resultingStock" to newTargetStock,
                            "notes" to "Recepción interna desde ${sourceCompany.shortName} (${request.requestCode})".take(240),
                            "actorName" to approverName.trim().ifBlank { "Almacén" }.take(100),
                            "createdAt" to ts
                        )
                    )
                } else {
                    val newProdRef = root.collection("products").document()
                    batch.set(
                        newProdRef,
                        mapOf(
                            "userId" to uid,
                            "companyId" to request.requestingCompanyId,
                            "sku" to srcProd.sku,
                            "category" to srcProd.category,
                            "description" to srcProd.description,
                            "uom" to srcProd.uom,
                            "ivaPercent" to srcProd.ivaPercent,
                            "averageCostUsd" to unitCost,
                            "minStock" to srcProd.minStock,
                            "currentStock" to item.quantity,
                            "specs" to srcProd.specs,
                            "createdAt" to ts,
                            "updatedAt" to ts
                        )
                    )
                    val inKardexRef = root.collection("kardex").document()
                    batch.set(
                        inKardexRef,
                        mapOf(
                            "userId" to uid,
                            "companyId" to request.requestingCompanyId,
                            "productId" to newProdRef.id,
                            "productSku" to srcProd.sku,
                            "productName" to srcProd.description,
                            "movementType" to MovementType.AJUSTE_POSITIVO.code,
                            "documentRef" to controlNumber,
                            "quantity" to item.quantity,
                            "unitCostUsd" to unitCost,
                            "resultingStock" to item.quantity,
                            "notes" to "Recepción interna desde ${sourceCompany.shortName} (${request.requestCode})".take(240),
                            "actorName" to approverName.trim().ifBlank { "Almacén" }.take(100),
                            "createdAt" to ts
                        )
                    )
                }

                finalLines.add(
                    ErpLineItem(
                        productId = srcProd.id,
                        sku = srcProd.sku,
                        description = srcProd.description,
                        uom = srcProd.uom,
                        quantity = item.quantity,
                        unitCostUsd = unitCost
                    ).toMap()
                )
            }

            // Internal Delivery Note
            batch.set(
                noteRef,
                mapOf(
                    "userId" to uid,
                    "companyId" to sourceCompany.id,
                    "controlNumber" to controlNumber,
                    "noteType" to DeliveryNoteType.ENTREGA.code,
                    "noteScope" to DeliveryNoteScope.MATERIALES.code,
                    "serviceType" to ServiceModality.FIJO.code,
                    "clientId" to "GRUPO_${request.requestingCompanyId}".take(120),
                    "clientName" to "TRANSFERENCIA INTERNA — ${request.requestingCompanyName}".take(120),
                    "receiverName" to request.requesterName.ifBlank { request.requestingCompanyName }.take(100),
                    "carrierName" to "Logística Interna Grupo".take(100),
                    "dispatcherName" to approverName.trim().ifBlank { "Almacén" }.take(100),
                    "notes" to "Solicitud entre empresas ${request.requestCode}. ${request.notes}".trim().take(300),
                    "status" to "EMITIDA",
                    "voidReason" to "",
                    "items" to finalLines,
                    "totalUsd" to totalUsd,
                    "bcvRateAtIssue" to bcvRate.coerceAtLeast(1.0),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )
            batch.update(
                root.collection("companies").document(sourceCompany.id),
                mapOf("nextNeNumber" to (sourceCompany.nextNeNumber + 1), "updatedAt" to ts)
            )
            batch.update(
                root.collection("inter_company_requests").document(request.id),
                mapOf(
                    "status" to InterCompanyRequestStatus.APROBADA.code,
                    "approverName" to approverName.trim().take(100),
                    "linkedDeliveryNoteId" to noteRef.id,
                    "linkedDeliveryNoteCode" to controlNumber,
                    "updatedAt" to ts
                )
            )

            // Gate verification alert for Receptionist
            val recRef = root.collection("reception_logs").document()
            batch.set(
                recRef,
                mapOf(
                    "userId" to uid,
                    "companyId" to sourceCompany.id,
                    "logDate" to todayIso(),
                    "entryTime" to SimpleDateFormat("HH:mm", Locale.US).format(Date()),
                    "exitTime" to "",
                    "logType" to ReceptionLogType.PAQUETE.code,
                    "direction" to ReceptionLogDirection.SALIDA.code,
                    "linkedModule" to "GRUPO_INTEREMPRESA",
                    "documentRef" to controlNumber,
                    "validated" to false,
                    "personName" to request.requesterName.ifBlank { request.requestingCompanyName }.take(120),
                    "organization" to request.requestingCompanyName.take(120),
                    "phone" to "",
                    "targetPerson" to "Recepción / Vigilancia",
                    "subject" to "Salida Interna $controlNumber (${parsed.size} ítems) hacia ${request.requestingCompanyName}".take(240),
                    "status" to ReceptionStatus.EN_ESPERA.code,
                    "recordedBy" to approverName.ifBlank { "Almacén" }.take(100),
                    "notes" to "Validar salida de transferencia interna ${request.requestCode}".take(300),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )

            batch.commit().await()
            Result.success(controlNumber)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rejectInterCompanyRequest(requestId: String, approverName: String, reason: String): Result<Unit> {
        var path = "inter_company_requests/$requestId"
        return try {
            val uid = requireUserId()
            val ref = root(uid).collection("inter_company_requests").document(requestId)
            path = ref.path
            ref.update(
                mapOf(
                    "status" to InterCompanyRequestStatus.RECHAZADA.code,
                    "approverName" to approverName.trim().take(100),
                    "notes" to reason.trim().take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun todayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
}
