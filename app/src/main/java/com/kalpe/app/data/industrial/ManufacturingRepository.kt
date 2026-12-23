package com.kalpe.app.data.industrial

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.kalpe.app.data.firebase.KalpeCloudFunctionsClient
import com.kalpe.app.data.model.KardexMovement
import com.kalpe.app.data.model.Product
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

data class BatchRecallReport(
    val queryBatchCode: String,
    val matchingBatches: List<InventoryBatch>,
    val matchingOrders: List<ProductionOrder>,
    val matchingQa: List<QaInspection>,
    val matchingKardex: List<KardexMovement>
)

@OptIn(ExperimentalCoroutinesApi::class)
class ManufacturingRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val workspaceSession: WorkspaceSession
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Debes iniciar sesión.")

    private fun actorName(): String =
        (auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.email
            ?: "Planta").take(100)

    private fun requireWorkspaceRoot(): DocumentReference {
        val wsId = workspaceSession.activeWorkspaceId.value?.trim().orEmpty()
        require(wsId.isNotBlank()) {
            "Manufactura y Calidad QA requieren un Espacio Corporativo activo."
        }
        return db.collection("workspaces").document(wsId)
    }

    private fun todayIso(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun fallbackCode(prefix: String, today: String): String {
        val tail = (System.currentTimeMillis() % 1_000_000L).toString().padStart(6, '0')
        return "$prefix-${today.take(4)}-$tail"
    }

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

    fun observeBomFormulas(): Flow<List<BomFormula>> =
        observeWorkspaceCollection("bom_formulas") { it.createdAt?.seconds ?: 0L }

    fun observeProductionOrders(): Flow<List<ProductionOrder>> =
        observeWorkspaceCollection("production_orders") { it.createdAt?.seconds ?: 0L }

    fun observeQaInspections(): Flow<List<QaInspection>> =
        observeWorkspaceCollection("qa_inspections") { it.createdAt?.seconds ?: 0L }

    suspend fun saveBom(
        existingId: String?,
        companyId: String,
        bomCode: String,
        version: Int,
        outputProduct: Product,
        outputQty: Double,
        outputUom: String,
        expectedYieldPercent: Double,
        estimatedLaborCostUsd: Double,
        estimatedOverheadCostUsd: Double,
        ingredients: List<BomIngredient>,
        processSteps: List<String>,
        safetyPpeNotes: String,
        active: Boolean = true
    ): Result<String> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        require(companyId.isNotBlank()) { "Empresa activa requerida." }
        val cleanCode = bomCode.trim().uppercase(Locale.ROOT).take(40)
        require(cleanCode.isNotEmpty()) { "Código de fórmula BOM requerido." }
        require(outputQty > 0.0) { "Cantidad de rendimiento del BOM debe ser > 0." }
        require(ingredients.isNotEmpty()) { "Agrega al menos un ingrediente a la fórmula." }

        val ts = FieldValue.serverTimestamp()
        val payload = mutableMapOf<String, Any>(
            "userId" to uid,
            "companyId" to companyId,
            "bomCode" to cleanCode,
            "version" to version.coerceAtLeast(1),
            "outputProductId" to outputProduct.id,
            "outputSku" to outputProduct.sku.trim().uppercase(Locale.ROOT).take(40),
            "outputName" to outputProduct.description.trim().take(140),
            "outputQty" to outputQty,
            "outputUom" to outputUom.ifBlank { outputProduct.baseUom.ifBlank { outputProduct.uom } }.trim().uppercase(Locale.ROOT).take(16),
            "expectedYieldPercent" to expectedYieldPercent.coerceIn(1.0, 100.0),
            "estimatedLaborCostUsd" to estimatedLaborCostUsd.coerceAtLeast(0.0),
            "estimatedOverheadCostUsd" to estimatedOverheadCostUsd.coerceAtLeast(0.0),
            "ingredients" to ingredients.take(100).map { it.toMap() },
            "processSteps" to processSteps.map { it.trim() }.filter { it.isNotEmpty() }.take(30),
            "safetyPpeNotes" to safetyPpeNotes.trim().take(400),
            "active" to active,
            "updatedAt" to ts
        )
        val col = root.collection("bom_formulas")
        if (existingId.isNullOrBlank()) {
            val ref = col.document()
            payload["createdAt"] = ts
            ref.set(payload).await()
            ref.id
        } else {
            val ref = col.document(existingId)
            payload.remove("userId")
            ref.update(payload).await()
            existingId
        }
    }

    suspend fun createProductionOrder(
        companyId: String,
        bom: BomFormula,
        sourceWarehouseId: String,
        targetWarehouseId: String,
        plannedQty: Double,
        batchCode: String,
        expirationDate: String,
        assignedOperatorName: String,
        notes: String,
        existingOrdersCount: Int,
        productsById: Map<String, Product>
    ): Result<String> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        require(plannedQty > 0.0) { "Cantidad planificada debe ser mayor a cero." }
        val cleanBatch = batchCode.trim().uppercase(Locale.ROOT).take(64)
        require(cleanBatch.isNotEmpty()) { "Código de lote de salida requerido." }
        val today = todayIso()
        val wsId = workspaceSession.activeWorkspaceId.value?.trim()
        val orderCode = KalpeCloudFunctionsClient
            .getNextAtomicCorrelative(wsId, "PRODUCTION_ORDER", "OP")
            .getOrNull()
            ?.take(40)
            ?: fallbackCode("OP", today)
        val ratio = if (bom.outputQty > 0.0) plannedQty / bom.outputQty else 1.0
        val theoreticalTotal = BomCostEngine.calculateTheoreticalBatchCost(bom, productsById) * ratio

        val ts = FieldValue.serverTimestamp()
        val ref = root.collection("production_orders").document()
        val payload = hashMapOf<String, Any>(
            "userId" to uid,
            "companyId" to companyId,
            "orderCode" to orderCode,
            "bomId" to bom.id,
            "bomVersion" to bom.version.coerceAtLeast(1),
            "outputProductId" to bom.outputProductId,
            "outputSku" to bom.outputSku,
            "outputName" to bom.outputName,
            "sourceWarehouseId" to sourceWarehouseId,
            "targetWarehouseId" to targetWarehouseId,
            "plannedQty" to plannedQty,
            "actualProducedQty" to 0.0,
            "scrapQty" to 0.0,
            "deviationReason" to "",
            "outputBatchId" to "",
            "batchCode" to cleanBatch,
            "expirationDate" to expirationDate.trim().take(20),
            "status" to ProductionOrderStatus.PLANIFICADA.code,
            "consumedBatches" to emptyList<Map<String, Any>>(),
            "totalMaterialCostUsd" to theoreticalTotal,
            "laborCostUsd" to (bom.estimatedLaborCostUsd * ratio),
            "overheadCostUsd" to (bom.estimatedOverheadCostUsd * ratio),
            "actualUnitCostUsd" to 0.0,
            "plannedDate" to today,
            "startedAt" to "",
            "completedAt" to "",
            "assignedOperatorName" to assignedOperatorName.ifBlank { actorName() }.trim().take(100),
            "notes" to notes.trim().take(300),
            "createdAt" to ts,
            "updatedAt" to ts
        )
        ref.set(payload).await()
        orderCode
    }

    suspend fun generateShortagePurchaseRequest(
        companyId: String,
        order: ProductionOrder,
        shortages: List<MrpIngredientRequirement>,
        productsById: Map<String, Product>
    ): Result<String> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        val missing = shortages.filter { it.shortageBaseQty > 0.0001 }
        require(missing.isNotEmpty()) { "No hay faltantes de materia prima para solicitar compra." }

        val code = "PR-IND-${(System.currentTimeMillis() % 1_000_000L).toString().padStart(6, '0')}"
        val itemMaps = missing.mapNotNull { req ->
            val p = productsById[req.ingredient.productId] ?: return@mapNotNull null
            mapOf(
                "productId" to p.id,
                "sku" to p.sku,
                "description" to p.description,
                "uom" to p.baseUom.ifBlank { p.uom },
                "quantity" to req.shortageBaseQty,
                "unitCostUsd" to p.averageCostUsd,
                "ivaPercent" to p.ivaPercent
            )
        }
        require(itemMaps.isNotEmpty()) { "Productos de ingredientes no encontrados." }

        var sub = 0.0
        var iva = 0.0
        for (req in missing) {
            val p = productsById[req.ingredient.productId] ?: continue
            val lineSub = req.shortageBaseQty * p.averageCostUsd
            sub += lineSub
            iva += lineSub * (p.ivaPercent / 100.0)
        }

        val ts = FieldValue.serverTimestamp()
        val ref = root.collection("purchase_requests").document()
        ref.set(
            hashMapOf(
                "userId" to uid,
                "companyId" to companyId,
                "requestCode" to code,
                "title" to "Reposición MRP ${order.orderCode} (${order.outputSku})".take(120),
                "requesterName" to actorName(),
                "supplierId" to "",
                "supplierName" to "Por Cotizar (MRP Planta)",
                "urgency" to "ALTA",
                "status" to "PENDIENTE",
                "justification" to "Faltantes detectados para OP ${order.orderCode}".take(240),
                "items" to itemMaps,
                "subtotalUsd" to sub,
                "ivaUsd" to iva,
                "withholdingUsd" to 0.0,
                "totalUsd" to (sub + iva),
                "aiRecommendation" to "",
                "aiRecommendedSupplier" to "",
                "aiDecisionScore" to 0,
                "approverNotes" to "",
                "createdAt" to ts,
                "updatedAt" to ts
            )
        ).await()
        code
    }

    suspend fun startProductionOrder(
        order: ProductionOrder,
        bom: BomFormula,
        productsById: Map<String, Product>,
        allBatches: List<InventoryBatch>
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        require(order.statusEnum() == ProductionOrderStatus.PLANIFICADA) {
            "Solo se pueden iniciar órdenes en estado PLANIFICADA."
        }
        val today = todayIso()
        val ratio = if (bom.outputQty > 0.0) order.plannedQty / bom.outputQty else 1.0
        val consumed = mutableListOf<ProductionConsumedBatch>()

        for (ing in bom.parsedIngredients()) {
            val prod = productsById[ing.productId]
            val perBatchBase = if (ing.baseQuantity > 0.0) ing.baseQuantity
            else if (prod != null) UomConverter.toBaseQty(ing.quantity, ing.uom, prod)
            else ing.quantity
            val reqBase = perBatchBase * ratio * (1.0 + ing.scrapAllowancePercent.coerceAtLeast(0.0) / 100.0)
            val alloc = FefoBatchEngine.allocateFefo(
                batches = allBatches,
                productId = ing.productId,
                requiredBaseQty = reqBase,
                warehouseId = order.sourceWarehouseId.ifBlank { null },
                todayIso = today
            )
            require(alloc.fulfilled) {
                "Stock FEFO aprobado insuficiente de ${ing.productSku} (faltan ${"%.2f".format(alloc.missingBaseQty)} ${ing.uom})."
            }
            for (slice in alloc.allocations) {
                val unitCost = if (slice.batch.unitCostUsd > 0.0) slice.batch.unitCostUsd else (prod?.averageCostUsd ?: 0.0)
                consumed += ProductionConsumedBatch(
                    ingredientProductId = ing.productId,
                    ingredientSku = ing.productSku,
                    ingredientName = ing.productName,
                    batchId = slice.batch.id,
                    batchCode = slice.batch.batchCode,
                    warehouseId = slice.batch.warehouseId,
                    consumedBaseQty = slice.takeBaseQty,
                    unitCostUsd = unitCost,
                    totalCostUsd = slice.takeBaseQty * unitCost
                )
            }
        }

        val totalMatCost = consumed.sumOf { it.totalCostUsd }
        val opRef = root.collection("production_orders").document(order.id)
        val batchesCol = root.collection("inventory_batches")
        val prodsCol = root.collection("products")
        val kdxCol = root.collection("kardex")
        val ts = FieldValue.serverTimestamp()
        val actor = actorName()

        db.runTransaction { tx ->
            val opSnap = tx.get(opRef)
            check(opSnap.getString("status") == ProductionOrderStatus.PLANIFICADA.code) {
                "La orden ya fue iniciada desde otro dispositivo."
            }

            val batchStock = mutableMapOf<String, Double>()
            val prodStock = mutableMapOf<String, Double>()
            for (c in consumed) {
                if (!batchStock.containsKey(c.batchId)) {
                    val bSnap = tx.get(batchesCol.document(c.batchId))
                    check(bSnap.exists()) { "El lote ${c.batchCode} ya no existe." }
                    val qa = bSnap.getString("qaStatus").orEmpty()
                    check(qa == BatchQaStatus.APROBADO.code) {
                        "Bloqueo QA: El lote ${c.batchCode} está en estado ${qa.ifBlank { "NO APROBADO" }}."
                    }
                    val exp = bSnap.getString("expirationDate").orEmpty().trim()
                    check(exp.isBlank() || exp >= today) {
                        "El lote ${c.batchCode} venció el $exp."
                    }
                    batchStock[c.batchId] = (bSnap.getDouble("availableQty") ?: 0.0)
                }
                if (!prodStock.containsKey(c.ingredientProductId)) {
                    val pSnap = tx.get(prodsCol.document(c.ingredientProductId))
                    prodStock[c.ingredientProductId] = (pSnap.getDouble("currentStock") ?: 0.0)
                }
            }

            for (c in consumed) {
                val curB = batchStock[c.batchId] ?: 0.0
                check(curB + 0.0001 >= c.consumedBaseQty) {
                    "Saldo insuficiente en lote ${c.batchCode}."
                }
                val nextB = (curB - c.consumedBaseQty).coerceAtLeast(0.0)
                batchStock[c.batchId] = nextB
                tx.update(
                    batchesCol.document(c.batchId),
                    mapOf("availableQty" to nextB, "updatedAt" to ts)
                )

                val curP = prodStock[c.ingredientProductId] ?: 0.0
                val nextP = (curP - c.consumedBaseQty).coerceAtLeast(0.0)
                prodStock[c.ingredientProductId] = nextP
                tx.update(
                    prodsCol.document(c.ingredientProductId),
                    mapOf("currentStock" to nextP, "updatedAt" to ts)
                )

                tx.set(
                    kdxCol.document(),
                    hashMapOf(
                        "userId" to uid,
                        "companyId" to order.companyId,
                        "productId" to c.ingredientProductId,
                        "productSku" to c.ingredientSku,
                        "productName" to c.ingredientName,
                        "movementType" to "SALIDA_PRODUCCION",
                        "documentRef" to order.orderCode.take(60),
                        "quantity" to c.consumedBaseQty,
                        "unitCostUsd" to c.unitCostUsd,
                        "resultingStock" to nextP,
                        "warehouseId" to c.warehouseId,
                        "batchCode" to c.batchCode.take(64),
                        "notes" to "Consumo OP ${order.orderCode} -> ${order.outputSku}".take(240),
                        "actorName" to actor,
                        "createdAt" to ts
                    )
                )
            }

            tx.update(
                opRef,
                mapOf(
                    "status" to ProductionOrderStatus.EN_PROCESO.code,
                    "startedAt" to today,
                    "consumedBatches" to consumed.map { it.toMap() },
                    "totalMaterialCostUsd" to totalMatCost,
                    "updatedAt" to ts
                )
            )
            Unit
        }.await()
    }

    suspend fun completeProductionOrder(
        order: ProductionOrder,
        bom: BomFormula,
        actualProducedQty: Double,
        scrapQty: Double,
        laborCostUsd: Double,
        overheadCostUsd: Double,
        deviationReason: String,
        sendToQuarantineQa: Boolean,
        targetWarehouseName: String,
        expirationDate: String
    ): Result<String> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        require(order.statusEnum() == ProductionOrderStatus.EN_PROCESO) {
            "Solo se pueden cerrar órdenes EN_PROCESO."
        }
        require(actualProducedQty > 0.0) { "La cantidad real producida debe ser mayor a cero." }
        if (ProductionCostEngine.requiresScrapDeviationReason(order.plannedQty, actualProducedQty, bom.expectedYieldPercent)) {
            require(deviationReason.isNotBlank()) {
                "Debes indicar el motivo de desviación por merma/rendimiento."
            }
        }

        val today = todayIso()
        val actualUnitCost = ProductionCostEngine.calculateActualUnitCost(
            materialsCostUsd = order.totalMaterialCostUsd,
            laborCostUsd = laborCostUsd,
            overheadCostUsd = overheadCostUsd,
            actualYieldQty = actualProducedQty
        )
        val outBatchCode = order.batchCode.ifBlank { "LOT-${order.orderCode}" }.trim().uppercase(Locale.ROOT).take(64)
        val opRef = root.collection("production_orders").document(order.id)
        val prodRef = root.collection("products").document(order.outputProductId)
        val outBatchRef = root.collection("inventory_batches").document()
        val kdxRef = root.collection("kardex").document()
        val ts = FieldValue.serverTimestamp()
        val actor = actorName()

        db.runTransaction { tx ->
            val opSnap = tx.get(opRef)
            check(opSnap.getString("status") == ProductionOrderStatus.EN_PROCESO.code) {
                "La orden de producción ya fue cerrada o no está EN_PROCESO."
            }
            val pSnap = tx.get(prodRef)
            val curStock = pSnap.getDouble("currentStock") ?: 0.0
            val curAvg = pSnap.getDouble("averageCostUsd") ?: 0.0
            val qaStatus = if (sendToQuarantineQa) BatchQaStatus.CUARENTENA.code else BatchQaStatus.APROBADO.code

            tx.set(
                outBatchRef,
                hashMapOf(
                    "userId" to uid,
                    "companyId" to order.companyId,
                    "productId" to order.outputProductId,
                    "productSku" to order.outputSku,
                    "productName" to order.outputName,
                    "warehouseId" to order.targetWarehouseId,
                    "warehouseName" to targetWarehouseName.ifBlank { "Producto Terminado" }.take(100),
                    "batchCode" to outBatchCode,
                    "supplierBatchCode" to "",
                    "sourceType" to BatchSourceType.PRODUCCION.code,
                    "sourceDocRef" to order.orderCode.take(60),
                    "manufactureDate" to today,
                    "expirationDate" to expirationDate.ifBlank { order.expirationDate }.trim().take(20),
                    "initialQty" to actualProducedQty,
                    "availableQty" to actualProducedQty,
                    "reservedQty" to 0.0,
                    "unitCostUsd" to actualUnitCost,
                    "qaStatus" to qaStatus,
                    "coaUrl" to "",
                    "notes" to "OP ${order.orderCode} • Merma: $scrapQty".take(300),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )

            if (!sendToQuarantineQa) {
                val nextStock = curStock + actualProducedQty
                val nextAvg = ProductionCostEngine.calculateWeightedAverageCost(
                    currentStock = curStock,
                    currentAverageCostUsd = curAvg,
                    addedQty = actualProducedQty,
                    addedUnitCostUsd = actualUnitCost
                )
                tx.update(
                    prodRef,
                    mapOf("currentStock" to nextStock, "averageCostUsd" to nextAvg, "updatedAt" to ts)
                )
                tx.set(
                    kdxRef,
                    hashMapOf(
                        "userId" to uid,
                        "companyId" to order.companyId,
                        "productId" to order.outputProductId,
                        "productSku" to order.outputSku,
                        "productName" to order.outputName,
                        "movementType" to "ENTRADA_PRODUCCION",
                        "documentRef" to order.orderCode.take(60),
                        "quantity" to actualProducedQty,
                        "unitCostUsd" to actualUnitCost,
                        "resultingStock" to nextStock,
                        "warehouseId" to order.targetWarehouseId,
                        "batchCode" to outBatchCode,
                        "notes" to "Ingreso producto terminado OP ${order.orderCode}".take(240),
                        "actorName" to actor,
                        "createdAt" to ts
                    )
                )
            }

            tx.update(
                opRef,
                mapOf(
                    "status" to if (sendToQuarantineQa) ProductionOrderStatus.EN_CUARENTENA_QA.code else ProductionOrderStatus.COMPLETADA.code,
                    "actualProducedQty" to actualProducedQty,
                    "scrapQty" to scrapQty.coerceAtLeast(0.0),
                    "deviationReason" to deviationReason.trim().take(240),
                    "laborCostUsd" to laborCostUsd.coerceAtLeast(0.0),
                    "overheadCostUsd" to overheadCostUsd.coerceAtLeast(0.0),
                    "actualUnitCostUsd" to actualUnitCost,
                    "outputBatchId" to outBatchRef.id,
                    "batchCode" to outBatchCode,
                    "completedAt" to today,
                    "updatedAt" to ts
                )
            )
            Unit
        }.await()
        outBatchRef.id
    }

    suspend fun recordQaInspection(
        batch: InventoryBatch,
        inspectionCode: String,
        parameters: List<QaParameterMeasurement>,
        decision: QaDecision,
        coaDocumentUrl: String,
        notes: String,
        linkedOrder: ProductionOrder? = null
    ): Result<String> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        require(parameters.isNotEmpty()) { "Registra al menos un parámetro de control QA." }
        val cleanCode = inspectionCode.trim().uppercase(Locale.ROOT).take(40)
        require(cleanCode.isNotEmpty()) { "Código de inspección QA requerido." }

        val today = todayIso()
        val batchRef = root.collection("inventory_batches").document(batch.id)
        val prodRef = root.collection("products").document(batch.productId)
        val qaRef = root.collection("qa_inspections").document()
        val kdxRef = root.collection("kardex").document()
        val linkedOpRef = linkedOrder?.let { root.collection("production_orders").document(it.id) }
        val cleanBatchCode = batch.batchCode.trim().uppercase(Locale.ROOT).take(64)
        val ts = FieldValue.serverTimestamp()
        val actor = actorName()

        db.runTransaction { tx ->
            val bSnap = tx.get(batchRef)
            val prevQa = bSnap.getString("qaStatus") ?: batch.qaStatus
            val avail = bSnap.getDouble("availableQty") ?: batch.availableQty
            val pSnap = tx.get(prodRef)
            val curStock = pSnap.getDouble("currentStock") ?: 0.0
            val curAvg = pSnap.getDouble("averageCostUsd") ?: 0.0
            val linkedOpSnap = linkedOpRef?.let { tx.get(it) }
            val resolvedUnitCost = (bSnap.getDouble("unitCostUsd") ?: batch.unitCostUsd).let {
                if (it > 0.0) it else curAvg
            }

            val nextBatchQa = when (decision) {
                QaDecision.APROBADO -> BatchQaStatus.APROBADO.code
                QaDecision.RECHAZADO -> BatchQaStatus.RECHAZADO.code
                QaDecision.RETENIDO -> BatchQaStatus.CUARENTENA.code
            }

            val batchUpdate = mutableMapOf<String, Any>(
                "qaStatus" to nextBatchQa,
                "updatedAt" to ts
            )
            if (coaDocumentUrl.isNotBlank()) batchUpdate["coaUrl"] = coaDocumentUrl.trim().take(600)
            if (decision == QaDecision.RECHAZADO) batchUpdate["availableQty"] = 0.0
            tx.update(batchRef, batchUpdate)

            if (decision == QaDecision.APROBADO && prevQa != BatchQaStatus.APROBADO.code && avail > 0.0) {
                val nextStock = curStock + avail
                val unitCost = resolvedUnitCost
                val nextAvg = ProductionCostEngine.calculateWeightedAverageCost(curStock, curAvg, avail, unitCost)
                tx.update(prodRef, mapOf("currentStock" to nextStock, "averageCostUsd" to nextAvg, "updatedAt" to ts))
                tx.set(
                    kdxRef,
                    hashMapOf(
                        "userId" to uid,
                        "companyId" to batch.companyId,
                        "productId" to batch.productId,
                        "productSku" to batch.productSku,
                        "productName" to batch.productName,
                        "movementType" to if (batch.sourceEnum() == BatchSourceType.PRODUCCION) "ENTRADA_PRODUCCION" else "AJUSTE_POSITIVO",
                        "documentRef" to cleanCode.take(60),
                        "quantity" to avail,
                        "unitCostUsd" to unitCost,
                        "resultingStock" to nextStock,
                        "warehouseId" to batch.warehouseId,
                        "batchCode" to cleanBatchCode,
                        "notes" to "Liberación QA $cleanCode lote $cleanBatchCode".take(240),
                        "actorName" to actor,
                        "createdAt" to ts
                    )
                )
            } else if (decision == QaDecision.RECHAZADO && avail > 0.0) {
                val nextStock = if (prevQa == BatchQaStatus.APROBADO.code) (curStock - avail).coerceAtLeast(0.0) else curStock
                if (prevQa == BatchQaStatus.APROBADO.code) {
                    tx.update(prodRef, mapOf("currentStock" to nextStock, "updatedAt" to ts))
                }
                tx.set(
                    kdxRef,
                    hashMapOf(
                        "userId" to uid,
                        "companyId" to batch.companyId,
                        "productId" to batch.productId,
                        "productSku" to batch.productSku,
                        "productName" to batch.productName,
                        "movementType" to "MERMA_CUARENTENA",
                        "documentRef" to cleanCode.take(60),
                        "quantity" to avail,
                        "unitCostUsd" to resolvedUnitCost,
                        "resultingStock" to nextStock,
                        "warehouseId" to batch.warehouseId,
                        "batchCode" to cleanBatchCode,
                        "notes" to "Rechazo QA $cleanCode: ${notes.trim()}".take(240),
                        "actorName" to actor,
                        "createdAt" to ts
                    )
                )
            }

            if (linkedOpRef != null && linkedOpSnap?.exists() == true &&
                linkedOpSnap.getString("status") == ProductionOrderStatus.EN_CUARENTENA_QA.code
            ) {
                val nextOpStatus = when (decision) {
                    QaDecision.APROBADO -> ProductionOrderStatus.COMPLETADA.code
                    QaDecision.RECHAZADO -> ProductionOrderStatus.CANCELADA.code
                    QaDecision.RETENIDO -> ProductionOrderStatus.EN_CUARENTENA_QA.code
                }
                tx.update(
                    linkedOpRef,
                    mapOf("status" to nextOpStatus, "updatedAt" to ts)
                )
            }

            tx.set(
                qaRef,
                hashMapOf(
                    "userId" to uid,
                    "companyId" to batch.companyId,
                    "inspectionCode" to cleanCode,
                    "batchId" to batch.id,
                    "batchCode" to cleanBatchCode,
                    "productId" to batch.productId,
                    "productSku" to batch.productSku,
                    "productName" to batch.productName,
                    "productionOrderId" to (linkedOrder?.id ?: ""),
                    "productionOrderCode" to (linkedOrder?.orderCode ?: ""),
                    "inspectorName" to actor,
                    "inspectionDate" to today,
                    "parameters" to parameters.take(50).map { it.toMap() },
                    "decision" to decision.code,
                    "coaDocumentUrl" to coaDocumentUrl.trim().take(600),
                    "notes" to notes.trim().take(300),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )
            Unit
        }.await()
        qaRef.id
    }

    fun computeBatchRecallReport(
        batchCodeQuery: String,
        batches: List<InventoryBatch>,
        orders: List<ProductionOrder>,
        qaInspections: List<QaInspection>,
        kardex: List<KardexMovement>
    ): BatchRecallReport {
        val q = batchCodeQuery.trim().uppercase(Locale.ROOT)
        if (q.isBlank()) {
            return BatchRecallReport("", emptyList(), emptyList(), emptyList(), emptyList())
        }
        return BatchRecallReport(
            queryBatchCode = q,
            matchingBatches = batches.filter {
                it.batchCode.uppercase(Locale.ROOT).contains(q) ||
                    it.supplierBatchCode.uppercase(Locale.ROOT).contains(q)
            },
            matchingOrders = orders.filter { op ->
                op.batchCode.uppercase(Locale.ROOT).contains(q) ||
                    op.parsedConsumedBatches().any { it.batchCode.uppercase(Locale.ROOT).contains(q) }
            },
            matchingQa = qaInspections.filter { it.batchCode.uppercase(Locale.ROOT).contains(q) },
            matchingKardex = kardex.filter {
                it.batchCode.uppercase(Locale.ROOT).contains(q) ||
                    it.documentRef.uppercase(Locale.ROOT).contains(q) ||
                    it.notes.uppercase(Locale.ROOT).contains(q)
            }
        )
    }
}
