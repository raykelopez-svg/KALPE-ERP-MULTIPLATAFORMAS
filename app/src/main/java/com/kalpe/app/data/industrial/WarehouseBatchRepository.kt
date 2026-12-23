package com.kalpe.app.data.industrial

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.kalpe.app.data.firebase.KalpeCloudFunctionsClient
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

@OptIn(ExperimentalCoroutinesApi::class)
class WarehouseBatchRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val workspaceSession: WorkspaceSession
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Debes iniciar sesión.")

    private fun requireWorkspaceRoot(): DocumentReference {
        val wsId = workspaceSession.activeWorkspaceId.value?.trim().orEmpty()
        require(wsId.isNotBlank()) {
            "Las funciones de Multialmacén y Lotes FEFO requieren un Espacio Corporativo activo."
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

    fun observeWarehouses(): Flow<List<Warehouse>> =
        observeWorkspaceCollection("warehouses") { it.createdAt?.seconds ?: 0L }

    fun observeTransfers(): Flow<List<WarehouseTransfer>> =
        observeWorkspaceCollection("warehouse_transfers") { it.createdAt?.seconds ?: 0L }

    fun observeBatches(): Flow<List<InventoryBatch>> =
        observeWorkspaceCollection("inventory_batches") { it.createdAt?.seconds ?: 0L }

    suspend fun saveWarehouse(
        existingId: String?,
        companyId: String,
        code: String,
        name: String,
        warehouseType: WarehouseType,
        hazardCompatibility: HazardCompatibility,
        temperatureControl: Boolean,
        minTempC: Double?,
        maxTempC: Double?,
        address: String,
        active: Boolean = true
    ): Result<String> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        require(companyId.isNotBlank()) { "Empresa activa requerida." }
        val cleanCode = code.trim().uppercase(Locale.ROOT).take(32)
        val cleanName = name.trim().take(100)
        require(cleanCode.isNotEmpty()) { "Código de almacén requerido." }
        require(cleanName.length >= 2) { "Nombre de almacén requerido." }

        val col = root.collection("warehouses")
        val ts = FieldValue.serverTimestamp()
        val payload = mutableMapOf<String, Any>(
            "userId" to uid,
            "companyId" to companyId,
            "code" to cleanCode,
            "name" to cleanName,
            "warehouseType" to warehouseType.code,
            "hazardCompatibility" to hazardCompatibility.code,
            "temperatureControl" to temperatureControl,
            "address" to address.trim().take(250),
            "active" to active,
            "updatedAt" to ts
        )
        if (minTempC != null && minTempC in -60.0..100.0) payload["minTempC"] = minTempC
        if (maxTempC != null && maxTempC in -60.0..100.0) payload["maxTempC"] = maxTempC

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

    suspend fun registerBatch(
        companyId: String,
        warehouseId: String,
        warehouseName: String,
        product: Product,
        batchCode: String,
        sourceType: BatchSourceType,
        sourceDocRef: String,
        manufactureDate: String,
        expirationDate: String,
        quantityInInputUom: Double,
        inputUom: String,
        unitCostPerInputUomUsd: Double,
        qaStatus: BatchQaStatus,
        storageTempC: Double? = null,
        notes: String = "",
        actorName: String = "Almacén",
        updateProductStock: Boolean = true
    ): Result<String> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        require(companyId.isNotBlank() && warehouseId.isNotBlank()) { "Empresa y almacén requeridos." }
        val cleanBatch = batchCode.trim().uppercase(Locale.ROOT).take(64)
        require(cleanBatch.isNotEmpty()) { "Código de lote requerido." }
        require(quantityInInputUom > 0.0) { "La cantidad debe ser mayor a 0." }

        val baseQty = UomConverter.toBaseQty(quantityInInputUom, inputUom, product)
        val factor = UomConverter.factorToBase(inputUom, product).coerceAtLeast(0.0001)
        val baseUnitCost = if (unitCostPerInputUomUsd > 0.0) unitCostPerInputUomUsd / factor else product.averageCostUsd
        val safeSourceType = if (sourceType.code in setOf("COMPRA", "PRODUCCION", "AJUSTE")) sourceType.code else "AJUSTE"
        val safeQaStatus = if (qaStatus.code in setOf("CUARENTENA", "APROBADO", "RECHAZADO", "VENCIDO")) qaStatus.code else "APROBADO"

        val batchRef = root.collection("inventory_batches").document()
        val prodRef = root.collection("products").document(product.id)
        val kardexRef = root.collection("kardex").document()

        db.runTransaction { tx ->
            val ts = FieldValue.serverTimestamp()
            val prodSnap = tx.get(prodRef)
            val currentStock = (prodSnap.getDouble("currentStock") ?: product.currentStock).coerceAtLeast(0.0)
            val currentAvg = (prodSnap.getDouble("averageCostUsd") ?: product.averageCostUsd).coerceAtLeast(0.0)
            val newStock = if (updateProductStock && safeQaStatus == "APROBADO") currentStock + baseQty else currentStock
            val newAvg = if (updateProductStock && safeQaStatus == "APROBADO" && baseUnitCost > 0.0) {
                ProductionCostEngine.calculateWeightedAverageCost(currentStock, currentAvg, baseQty, baseUnitCost)
            } else currentAvg

            val batchMap = mutableMapOf<String, Any>(
                "userId" to uid,
                "companyId" to companyId,
                "warehouseId" to warehouseId,
                "warehouseName" to warehouseName.take(100),
                "productId" to product.id,
                "productSku" to product.sku.take(40),
                "productName" to product.description.take(160),
                "batchCode" to cleanBatch,
                "sourceType" to safeSourceType,
                "sourceDocRef" to sourceDocRef.trim().take(80),
                "manufactureDate" to manufactureDate.trim().take(24),
                "expirationDate" to expirationDate.trim().take(24),
                "initialQty" to baseQty,
                "availableQty" to baseQty,
                "reservedQty" to 0.0,
                "unitCostUsd" to baseUnitCost.coerceAtLeast(0.0),
                "qaStatus" to safeQaStatus,
                "coaUrl" to "",
                "notes" to notes.trim().take(300),
                "createdAt" to ts,
                "updatedAt" to ts
            )
            if (storageTempC != null && storageTempC in -60.0..100.0) {
                batchMap["storageTempC"] = storageTempC
            }
            tx.set(batchRef, batchMap)

            if (updateProductStock && safeQaStatus == "APROBADO") {
                tx.update(
                    prodRef,
                    mapOf(
                        "currentStock" to newStock,
                        "averageCostUsd" to newAvg,
                        "updatedAt" to ts
                    )
                )
                val movType = when (safeSourceType) {
                    "COMPRA" -> "ENTRADA_COMPRA"
                    "PRODUCCION" -> "ENTRADA_PRODUCCION"
                    else -> "AJUSTE_POSITIVO"
                }
                tx.set(
                    kardexRef,
                    mapOf(
                        "userId" to uid,
                        "companyId" to companyId,
                        "productId" to product.id,
                        "productSku" to product.sku.take(40),
                        "productName" to product.description.take(160),
                        "movementType" to movType,
                        "documentRef" to (sourceDocRef.ifBlank { cleanBatch }).take(60),
                        "quantity" to baseQty,
                        "unitCostUsd" to baseUnitCost.coerceAtLeast(0.0),
                        "resultingStock" to newStock,
                        "notes" to "Lote $cleanBatch en $warehouseName".take(240),
                        "actorName" to actorName.ifBlank { "Almacén" }.take(100),
                        "warehouseId" to warehouseId,
                        "batchCode" to cleanBatch.take(80),
                        "createdAt" to ts
                    )
                )
            }
        }.await()

        batchRef.id
    }

    suspend fun createTransfer(
        companyId: String,
        fromWarehouse: Warehouse,
        toWarehouse: Warehouse,
        requestedItems: List<WarehouseTransferItem>,
        productsById: Map<String, Product>,
        batches: List<InventoryBatch>,
        actorName: String,
        notes: String
    ): Result<String> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        require(fromWarehouse.id != toWarehouse.id) { "El almacén origen y destino deben ser distintos." }
        require(requestedItems.isNotEmpty()) { "Agrega al menos un artículo para trasladar." }
        val today = todayIso()

        // Expand requested items using specific batch or FEFO allocation
        val resolvedItems = mutableListOf<WarehouseTransferItem>()
        for (req in requestedItems) {
            val product = productsById[req.productId]
                ?: throw IllegalArgumentException("Producto no encontrado: ${req.productSku}")
            val baseQty = if (req.baseQuantity > 0.0) req.baseQuantity else UomConverter.toBaseQty(req.quantity, req.uom, product)
            require(baseQty > 0.0) { "Cantidad inválida para ${product.description}." }

            if (req.batchId.isNotBlank()) {
                val chosen = batches.firstOrNull { it.id == req.batchId }
                    ?: throw IllegalArgumentException("Lote ${req.batchCode} no encontrado.")
                require(chosen.warehouseId == fromWarehouse.id) { "El lote ${chosen.batchCode} no pertenece al almacén origen." }
                require(chosen.qaEnum() == BatchQaStatus.APROBADO) {
                    "Bloqueo QA: El lote ${chosen.batchCode} está en estado ${chosen.qaEnum().label}."
                }
                require(chosen.expirationDate.isBlank() || chosen.expirationDate >= today) {
                    "Lote vencido: ${chosen.batchCode} expiró el ${chosen.expirationDate}."
                }
                require(chosen.availableQty + 0.0001 >= baseQty) {
                    "Stock insuficiente en lote ${chosen.batchCode}."
                }
                resolvedItems += req.copy(
                    productSku = product.sku,
                    productName = product.description,
                    batchCode = chosen.batchCode,
                    baseQuantity = baseQty,
                    unitCostUsd = chosen.unitCostUsd
                )
            } else {
                val fefo = FefoBatchEngine.allocateFefo(
                    batches = batches,
                    productId = product.id,
                    requiredBaseQty = baseQty,
                    warehouseId = fromWarehouse.id,
                    todayIso = today
                )
                require(fefo.fulfilled) {
                    "Stock FEFO disponible insuficiente en ${fromWarehouse.name} para ${product.description} (faltan ${String.format(Locale.US, "%.2f", fefo.missingBaseQty)} ${product.effectiveBaseUom()})."
                }
                fefo.allocations.forEach { slice ->
                    resolvedItems += WarehouseTransferItem(
                        productId = product.id,
                        productSku = product.sku,
                        productName = product.description,
                        batchId = slice.batch.id,
                        batchCode = slice.batch.batchCode,
                        uom = product.effectiveBaseUom(),
                        quantity = slice.takeBaseQty,
                        baseQuantity = slice.takeBaseQty,
                        unitCostUsd = slice.batch.unitCostUsd
                    )
                }
            }
        }

        val wsId = workspaceSession.activeWorkspaceId.value?.trim()
        val transferCode = KalpeCloudFunctionsClient
            .getNextAtomicCorrelative(wsId, "WAREHOUSE_TRANSFER", "TRS")
            .getOrNull()
            ?.take(40)
            ?: "TRS-${today.take(4)}-${System.currentTimeMillis().toString().takeLast(6)}"
        val transferRef = root.collection("warehouse_transfers").document()

        db.runTransaction { tx ->
            val ts = FieldValue.serverTimestamp()
            val batchRefs = resolvedItems.map { root.collection("inventory_batches").document(it.batchId) }
            val batchSnaps = batchRefs.map { tx.get(it) }
            val prodRefs = resolvedItems.map { it.productId }.distinct().associateWith { pid ->
                root.collection("products").document(pid)
            }
            val prodSnaps = prodRefs.mapValues { (_, ref) -> tx.get(ref) }

            resolvedItems.forEachIndexed { idx, item ->
                val bSnap = batchSnaps[idx]
                require(bSnap.exists()) { "Lote ${item.batchCode} ya no existe." }
                val qa = bSnap.getString("qaStatus") ?: "APROBADO"
                require(qa == "APROBADO") { "Lote ${item.batchCode} no está APROBADO ($qa)." }
                val exp = bSnap.getString("expirationDate").orEmpty()
                require(exp.isBlank() || exp >= today) { "Lote ${item.batchCode} vencido ($exp)." }
                val avail = bSnap.getDouble("availableQty") ?: 0.0
                require(avail + 0.0001 >= item.baseQuantity) { "Stock insuficiente en lote ${item.batchCode}." }

                tx.update(
                    batchRefs[idx],
                    mapOf(
                        "availableQty" to (avail - item.baseQuantity).coerceAtLeast(0.0),
                        "updatedAt" to ts
                    )
                )

                val pSnap = prodSnaps[item.productId]
                val currentProdStock = (pSnap?.getDouble("currentStock") ?: 0.0)
                val kardexRef = root.collection("kardex").document()
                tx.set(
                    kardexRef,
                    mapOf(
                        "userId" to uid,
                        "companyId" to companyId,
                        "productId" to item.productId,
                        "productSku" to item.productSku.take(40),
                        "productName" to item.productName.take(160),
                        "movementType" to "TRASLADO_SALIDA",
                        "documentRef" to transferCode.take(60),
                        "quantity" to item.baseQuantity,
                        "unitCostUsd" to item.unitCostUsd.coerceAtLeast(0.0),
                        "resultingStock" to currentProdStock.coerceAtLeast(0.0),
                        "notes" to "Salida de ${fromWarehouse.name} hacia ${toWarehouse.name}".take(240),
                        "actorName" to actorName.ifBlank { "Almacén" }.take(100),
                        "warehouseId" to fromWarehouse.id,
                        "batchCode" to item.batchCode.take(80),
                        "createdAt" to ts
                    )
                )
            }

            tx.set(
                transferRef,
                mapOf(
                    "userId" to uid,
                    "companyId" to companyId,
                    "transferCode" to transferCode,
                    "fromWarehouseId" to fromWarehouse.id,
                    "fromWarehouseName" to fromWarehouse.name.take(100),
                    "toWarehouseId" to toWarehouse.id,
                    "toWarehouseName" to toWarehouse.name.take(100),
                    "status" to WarehouseTransferStatus.EN_TRANSITO.code,
                    "items" to resolvedItems.map { it.toMap() },
                    "actorName" to actorName.ifBlank { "Almacén" }.take(100),
                    "notes" to notes.trim().take(400),
                    "transferDate" to today,
                    "receivedAt" to "",
                    "receivedByName" to "",
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )
        }.await()

        transferRef.id
    }

    suspend fun completeTransfer(
        transfer: WarehouseTransfer,
        actorName: String
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        require(transfer.statusEnum() == WarehouseTransferStatus.EN_TRANSITO) {
            "Solo se pueden recibir traslados EN_TRANSITO."
        }
        val items = transfer.parsedItems()
        val transferRef = root.collection("warehouse_transfers").document(transfer.id)

        db.runTransaction { tx ->
            val ts = FieldValue.serverTimestamp()
            val tSnap = tx.get(transferRef)
            require(tSnap.getString("status") == WarehouseTransferStatus.EN_TRANSITO.code) {
                "El traslado ya fue procesado."
            }
            val originBatchRefs = items.map { root.collection("inventory_batches").document(it.batchId) }
            val originSnaps = originBatchRefs.map { tx.get(it) }
            val toWhSnap = tx.get(root.collection("warehouses").document(transfer.toWarehouseId))
            val prodRefs = items.map { it.productId }.distinct().associateWith { pid ->
                root.collection("products").document(pid)
            }
            val prodSnaps = prodRefs.mapValues { (_, ref) -> tx.get(ref) }

            val toWhType = toWhSnap.getString("warehouseType").orEmpty()
            val isDestQuarantine = toWhType == WarehouseType.CUARENTENA.code ||
                transfer.toWarehouseName.uppercase(Locale.ROOT).contains("CUARENTENA")

            items.forEachIndexed { idx, item ->
                val oSnap = originSnaps[idx]
                val rawSrc = oSnap.getString("sourceType").orEmpty()
                val safeSrc = if (rawSrc in setOf("COMPRA", "PRODUCCION", "AJUSTE")) rawSrc else "AJUSTE"
                val rawQa = oSnap.getString("qaStatus").orEmpty()
                val resolvedQa = when {
                    isDestQuarantine -> BatchQaStatus.CUARENTENA.code
                    rawQa in setOf("CUARENTENA", "APROBADO", "RECHAZADO", "VENCIDO") -> rawQa
                    else -> BatchQaStatus.APROBADO.code
                }
                val cleanBatchCode = item.batchCode.trim().uppercase(Locale.ROOT).take(64)
                val destBatchRef = root.collection("inventory_batches").document()
                tx.set(
                    destBatchRef,
                    mapOf(
                        "userId" to uid,
                        "companyId" to transfer.companyId,
                        "warehouseId" to transfer.toWarehouseId,
                        "warehouseName" to transfer.toWarehouseName.take(100),
                        "productId" to item.productId,
                        "productSku" to item.productSku.take(40),
                        "productName" to item.productName.take(160),
                        "batchCode" to cleanBatchCode,
                        "sourceType" to safeSrc,
                        "sourceDocRef" to transfer.transferCode.take(80),
                        "manufactureDate" to oSnap.getString("manufactureDate").orEmpty().take(24),
                        "expirationDate" to oSnap.getString("expirationDate").orEmpty().take(24),
                        "initialQty" to item.baseQuantity,
                        "availableQty" to item.baseQuantity,
                        "reservedQty" to 0.0,
                        "unitCostUsd" to item.unitCostUsd.coerceAtLeast(0.0),
                        "qaStatus" to resolvedQa,
                        "coaUrl" to oSnap.getString("coaUrl").orEmpty().take(600),
                        "notes" to "Recibido de ${transfer.fromWarehouseName} (${transfer.transferCode})".take(300),
                        "createdAt" to ts,
                        "updatedAt" to ts
                    )
                )

                val pSnap = prodSnaps[item.productId]
                val currentProdStock = (pSnap?.getDouble("currentStock") ?: 0.0)
                val kardexRef = root.collection("kardex").document()
                tx.set(
                    kardexRef,
                    mapOf(
                        "userId" to uid,
                        "companyId" to transfer.companyId,
                        "productId" to item.productId,
                        "productSku" to item.productSku.take(40),
                        "productName" to item.productName.take(160),
                        "movementType" to "TRASLADO_ENTRADA",
                        "documentRef" to transfer.transferCode.take(60),
                        "quantity" to item.baseQuantity,
                        "unitCostUsd" to item.unitCostUsd.coerceAtLeast(0.0),
                        "resultingStock" to currentProdStock.coerceAtLeast(0.0),
                        "notes" to "Recepción en ${transfer.toWarehouseName} desde ${transfer.fromWarehouseName}".take(240),
                        "actorName" to actorName.ifBlank { "Almacén" }.take(100),
                        "warehouseId" to transfer.toWarehouseId,
                        "batchCode" to cleanBatchCode,
                        "createdAt" to ts
                    )
                )
            }

            tx.update(
                transferRef,
                mapOf(
                    "status" to WarehouseTransferStatus.RECIBIDO.code,
                    "receivedAt" to todayIso(),
                    "receivedByName" to actorName.ifBlank { "Almacén" }.take(100),
                    "updatedAt" to ts
                )
            )
        }.await()
    }

    suspend fun cancelTransfer(
        transfer: WarehouseTransfer,
        actorName: String
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        require(transfer.statusEnum() == WarehouseTransferStatus.EN_TRANSITO) {
            "Solo se pueden cancelar traslados EN_TRANSITO."
        }
        val items = transfer.parsedItems()
        val transferRef = root.collection("warehouse_transfers").document(transfer.id)

        db.runTransaction { tx ->
            val ts = FieldValue.serverTimestamp()
            val tSnap = tx.get(transferRef)
            require(tSnap.getString("status") == WarehouseTransferStatus.EN_TRANSITO.code) {
                "El traslado ya fue procesado."
            }
            val originRefs = items.map { root.collection("inventory_batches").document(it.batchId) }
            val originSnaps = originRefs.map { tx.get(it) }
            val prodRefs = items.map { it.productId }.distinct().associateWith { pid ->
                root.collection("products").document(pid)
            }
            val prodSnaps = prodRefs.mapValues { (_, ref) -> tx.get(ref) }

            items.forEachIndexed { idx, item ->
                val oSnap = originSnaps[idx]
                if (oSnap.exists()) {
                    val cur = oSnap.getDouble("availableQty") ?: 0.0
                    tx.update(
                        originRefs[idx],
                        mapOf("availableQty" to cur + item.baseQuantity, "updatedAt" to ts)
                    )
                }
                val pSnap = prodSnaps[item.productId]
                val currentProdStock = (pSnap?.getDouble("currentStock") ?: 0.0)
                tx.set(
                    root.collection("kardex").document(),
                    mapOf(
                        "userId" to uid,
                        "companyId" to transfer.companyId,
                        "productId" to item.productId,
                        "productSku" to item.productSku.take(40),
                        "productName" to item.productName.take(160),
                        "movementType" to "REVERSO_ANULACION",
                        "documentRef" to transfer.transferCode.take(60),
                        "quantity" to item.baseQuantity,
                        "unitCostUsd" to item.unitCostUsd.coerceAtLeast(0.0),
                        "resultingStock" to currentProdStock.coerceAtLeast(0.0),
                        "notes" to "Cancelación de traslado ${transfer.transferCode}".take(240),
                        "actorName" to actorName.ifBlank { "Almacén" }.take(100),
                        "warehouseId" to transfer.fromWarehouseId,
                        "batchCode" to item.batchCode.take(80),
                        "createdAt" to ts
                    )
                )
            }

            tx.update(
                transferRef,
                mapOf(
                    "status" to WarehouseTransferStatus.CANCELADO.code,
                    "updatedAt" to ts
                )
            )
        }.await()
    }
}
