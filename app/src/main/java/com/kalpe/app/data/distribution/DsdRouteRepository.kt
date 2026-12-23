package com.kalpe.app.data.distribution

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.kalpe.app.data.firebase.KalpeCloudFunctionsClient
import com.kalpe.app.data.industrial.BatchQaStatus
import com.kalpe.app.data.industrial.FefoBatchEngine
import com.kalpe.app.data.industrial.InventoryBatch
import com.kalpe.app.data.industrial.UomConverter
import com.kalpe.app.data.model.ClientInvoice
import com.kalpe.app.data.model.ClientSite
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
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class DsdRouteRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val workspaceSession: WorkspaceSession
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Debes iniciar sesión.")

    private fun actorName(): String =
        (auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.email
            ?: "Distribución").take(100)

    private fun requireWorkspaceRoot(): DocumentReference {
        val wsId = workspaceSession.activeWorkspaceId.value?.trim().orEmpty()
        require(wsId.isNotBlank()) {
            "Distribución DSD requiere un Espacio Corporativo activo."
        }
        return db.collection("workspaces").document(wsId)
    }

    private fun todayIso(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun fallbackCode(prefix: String, today: String): String {
        val tail = (System.currentTimeMillis() % 1_000_000L).toString().padStart(6, '0')
        return "$prefix-${today.take(4)}-$tail"
    }

    private fun addDaysIso(isoDate: String, days: Int): String {
        val safeDays = days.coerceAtLeast(0)
        if (safeDays == 0) return isoDate
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val parsed = fmt.parse(isoDate) ?: return isoDate
            val cal = Calendar.getInstance().apply {
                time = parsed
                add(Calendar.DAY_OF_YEAR, safeDays)
            }
            fmt.format(cal.time)
        } catch (_: Exception) {
            isoDate
        }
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

    fun observePriceLists(): Flow<List<PriceList>> =
        observeWorkspaceCollection("price_lists") { it.createdAt?.seconds ?: 0L }

    fun observeSalesOrders(): Flow<List<SalesOrder>> =
        observeWorkspaceCollection("sales_orders") { it.createdAt?.seconds ?: 0L }

    fun observeDispatchLoads(): Flow<List<DispatchLoad>> =
        observeWorkspaceCollection("dispatch_loads") { it.createdAt?.seconds ?: 0L }

    suspend fun savePriceList(
        existingId: String?,
        companyId: String,
        name: String,
        channel: SalesChannel,
        currency: String,
        items: List<PriceListItem>,
        active: Boolean
    ): Result<String> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        val cleanName = name.trim().take(100)
        require(companyId.isNotBlank()) { "Empresa activa requerida." }
        require(cleanName.length >= 2) { "Nombre de lista de precios requerido." }

        val ts = FieldValue.serverTimestamp()
        val payload = mutableMapOf<String, Any>(
            "userId" to uid,
            "companyId" to companyId,
            "name" to cleanName,
            "channel" to channel.code,
            "currency" to if (currency == "VES") "VES" else "USD",
            "items" to items.take(500).map { it.toMap() },
            "active" to active,
            "updatedAt" to ts
        )
        val col = root.collection("price_lists")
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

    suspend fun createSalesOrder(
        companyId: String,
        client: ClientSite,
        clientInvoices: List<ClientInvoice>,
        priceListId: String,
        orderMode: OrderMode,
        items: List<SalesOrderItem>,
        paymentType: String,
        deliveryDate: String,
        notes: String,
        existingOrdersCount: Int,
        activeRoleCode: String,
        creditOverrideApproved: Boolean,
        sourceMarketOrderId: String = ""
    ): Result<String> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        require(companyId.isNotBlank()) { "Empresa activa requerida." }
        require(items.isNotEmpty()) { "Agrega al menos un producto al pedido." }

        val isCash = paymentType.equals("CONTADO", ignoreCase = true)
        val canOverride = activeRoleCode.uppercase(Locale.ROOT) in setOf("GERENCIA", "ADMINISTRACION")
        val effectiveOverride = creditOverrideApproved && canOverride

        val subtotal = items.sumOf { it.quantity * it.unitPriceUsd }
        val iva = items.sumOf { (it.quantity * it.unitPriceUsd) * (it.ivaPercent / 100.0) }
        val total = subtotal + iva

        val creditCheck = DistributionCalculator.checkClientCredit(
            client = client,
            clientInvoices = clientInvoices,
            newOrderTotalUsd = total,
            todayIso = todayIso(),
            isCashOrder = isCash,
            creditOverrideApproved = effectiveOverride
        )
        require(creditCheck.allowed) { creditCheck.blockedReason }

        val today = todayIso()
        val wsId = workspaceSession.activeWorkspaceId.value?.trim()
        val orderCode = KalpeCloudFunctionsClient
            .getNextAtomicCorrelative(wsId, "SALES_ORDER", "PED")
            .getOrNull()
            ?.take(40)
            ?: fallbackCode("PED", today)
        val ts = FieldValue.serverTimestamp()
        val ref = root.collection("sales_orders").document()
        val payload = mutableMapOf<String, Any>(
            "userId" to uid,
            "companyId" to companyId,
            "orderCode" to orderCode,
            "clientId" to client.id,
            "clientName" to client.name.trim().take(120),
            "sellerName" to client.assignedSellerName.ifBlank { actorName() }.take(100),
            "routeZone" to client.routeZone.trim().take(80),
            "priceListId" to priceListId,
            "orderMode" to orderMode.code,
            "items" to items.take(200).map { it.toMap() },
            "subtotalUsd" to subtotal,
            "ivaUsd" to iva,
            "totalUsd" to total,
            "paymentType" to if (isCash) "CONTADO" else "CREDITO",
            "creditOverrideApproved" to effectiveOverride,
            "creditOverrideBy" to if (effectiveOverride) actorName() else "",
            "dispatchLoadId" to "",
            "deliveryDate" to deliveryDate.ifBlank { today },
            "status" to SalesOrderStatus.CONFIRMADO.code,
            "sourceMarketOrderId" to sourceMarketOrderId,
            "notes" to notes.trim().take(400),
            "createdAt" to ts,
            "updatedAt" to ts
        )
        ref.set(payload).await()
        orderCode
    }

    suspend fun updateSalesOrderStatus(orderId: String, status: SalesOrderStatus): Result<Unit> = runCatching {
        requireUid()
        val root = requireWorkspaceRoot()
        root.collection("sales_orders").document(orderId).update(
            mapOf(
                "status" to status.code,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun createDispatchLoadAtomic(
        companyId: String,
        sourceWarehouseId: String,
        sourceWarehouseName: String,
        loadType: DispatchLoadType,
        driverName: String,
        sellerName: String,
        vehiclePlate: String,
        vehicleName: String,
        maxCapacityKg: Double,
        selectedOrders: List<SalesOrder>,
        requestedLines: List<DispatchLoadItem>,
        productsById: Map<String, Product>,
        availableBatches: List<InventoryBatch>,
        existingLoadsCount: Int,
        notes: String
    ): Result<String> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        require(companyId.isNotBlank() && sourceWarehouseId.isNotBlank()) { "Almacén de origen requerido." }
        require(driverName.isNotBlank() && vehiclePlate.isNotBlank()) { "Chofer y placa del vehículo son requeridos." }
        require(requestedLines.isNotEmpty()) { "La carga no contiene productos." }

        val totalKg = DistributionCalculator.calculateLoadWeightKg(requestedLines, productsById)
        if (maxCapacityKg > 0.0 && totalKg > maxCapacityKg + 0.05) {
            throw IllegalStateException("Exceso de peso: ${String.format(Locale.US, "%.1f", totalKg)} kg supera capacidad de ${String.format(Locale.US, "%.1f", maxCapacityKg)} kg.")
        }

        val today = todayIso()
        val wsId = workspaceSession.activeWorkspaceId.value?.trim()
        val loadCode = KalpeCloudFunctionsClient
            .getNextAtomicCorrelative(wsId, "DISPATCH_LOAD", "CARGA")
            .getOrNull()
            ?.take(40)
            ?: fallbackCode("CARGA", today)
        val loadRef = root.collection("dispatch_loads").document()

        // Pre-compute FEFO batch allocations from source warehouse
        data class BatchPickOp(
            val batch: InventoryBatch,
            val baseQty: Double,
            val inputQty: Double,
            val item: DispatchLoadItem
        )

        val picks = mutableListOf<BatchPickOp>()
        val finalLoadItems = mutableListOf<DispatchLoadItem>()
        requestedLines.forEach { req ->
            val prod = productsById[req.productId]
            val baseNeeded = if (prod != null) UomConverter.toBaseQty(req.loadedQty, req.uom, prod) else req.loadedQty
            val whBatches = availableBatches.filter {
                it.companyId == companyId && it.warehouseId == sourceWarehouseId && it.productId == req.productId &&
                    it.qaEnum() == BatchQaStatus.APROBADO
            }
            if (whBatches.sumOf { it.availableQty } >= baseNeeded - 0.001) {
                val fefoRes = FefoBatchEngine.allocateFefo(
                    batches = whBatches,
                    productId = req.productId,
                    requiredBaseQty = baseNeeded,
                    warehouseId = sourceWarehouseId,
                    todayIso = today
                )
                fefoRes.allocations.forEach { alloc ->
                    val factor = if (prod != null) UomConverter.factorToBase(req.uom, prod).coerceAtLeast(0.0001) else 1.0
                    val uomQty = alloc.takeBaseQty / factor
                    val resolvedItem = req.copy(
                        batchId = alloc.batch.id,
                        batchCode = alloc.batch.batchCode.trim().take(64),
                        loadedQty = uomQty
                    )
                    picks += BatchPickOp(alloc.batch, alloc.takeBaseQty, uomQty, resolvedItem)
                    finalLoadItems += resolvedItem
                }
            } else {
                // Allow dispatching against general product stock if batches haven't been registered yet
                finalLoadItems += req
            }
        }

        db.runTransaction { tx ->
            val ts = FieldValue.serverTimestamp()
            val prodReads = finalLoadItems.map { it.productId }.distinct().mapNotNull { pid ->
                productsById[pid]?.let { p -> p to tx.get(root.collection("products").document(pid)) }
            }.toMap()
            val batchReads = picks.map { it.batch.id }.distinct().associateWith { bid ->
                tx.get(root.collection("inventory_batches").document(bid))
            }

            val mutableBatchAvail = mutableMapOf<String, Double>()
            picks.forEach { pick ->
                val bSnap = batchReads[pick.batch.id]
                if (bSnap == null || !bSnap.exists()) {
                    throw IllegalStateException("El lote ${pick.batch.batchCode} ya no existe.")
                }
                val qa = bSnap.getString("qaStatus").orEmpty()
                if (qa != BatchQaStatus.APROBADO.code) {
                    throw IllegalStateException("Bloqueo QA: El lote ${pick.batch.batchCode} está en estado ${qa.ifBlank { "NO APROBADO" }}.")
                }
                val exp = bSnap.getString("expirationDate").orEmpty().trim()
                if (exp.isNotBlank() && exp < today) {
                    throw IllegalStateException("El lote ${pick.batch.batchCode} venció el $exp.")
                }
                val curAvail = mutableBatchAvail[pick.batch.id] ?: (bSnap.getDouble("availableQty") ?: 0.0)
                if (curAvail + 0.0001 < pick.baseQty) {
                    throw IllegalStateException("Stock insuficiente en lote ${pick.batch.batchCode} (disponible ${String.format(Locale.US, "%.2f", curAvail)}, requerido ${String.format(Locale.US, "%.2f", pick.baseQty)}).")
                }
                val nextAvail = (curAvail - pick.baseQty).coerceAtLeast(0.0)
                mutableBatchAvail[pick.batch.id] = nextAvail
                tx.update(bSnap.reference, mapOf("availableQty" to nextAvail, "updatedAt" to ts))
            }

            // Deduct product stock and write Kardex per product
            val baseByProduct = mutableMapOf<String, Double>()
            finalLoadItems.forEach { item ->
                val prod = productsById[item.productId]
                val baseQty = if (prod != null) UomConverter.toBaseQty(item.loadedQty, item.uom, prod) else item.loadedQty
                baseByProduct[item.productId] = (baseByProduct[item.productId] ?: 0.0) + baseQty
            }

            baseByProduct.forEach { (pid, qtyOut) ->
                val prod = productsById[pid] ?: return@forEach
                val snap = prodReads[prod]
                val curStock = (snap?.getDouble("currentStock") ?: prod.currentStock)
                if (curStock + 0.0001 < qtyOut) {
                    throw IllegalStateException("Stock insuficiente para ${prod.sku} (${prod.description}): disponible ${String.format(Locale.US, "%.2f", curStock)}, requerido ${String.format(Locale.US, "%.2f", qtyOut)}.")
                }
                val nextStock = (curStock - qtyOut).coerceAtLeast(0.0)
                tx.update(
                    root.collection("products").document(pid),
                    mapOf("currentStock" to nextStock, "updatedAt" to ts)
                )
                val kRef = root.collection("kardex").document()
                tx.set(
                    kRef,
                    mapOf(
                        "userId" to uid,
                        "companyId" to companyId,
                        "productId" to prod.id,
                        "productSku" to prod.sku,
                        "productName" to prod.description,
                        "movementType" to "DESPACHO_RUTA",
                        "documentRef" to loadCode.take(60),
                        "quantity" to qtyOut,
                        "unitCostUsd" to prod.averageCostUsd,
                        "resultingStock" to nextStock,
                        "warehouseId" to sourceWarehouseId,
                        "notes" to "Carga DSD $loadCode (${vehiclePlate.uppercase(Locale.ROOT)})".take(240),
                        "actorName" to actorName(),
                        "createdAt" to ts
                    )
                )
            }

            selectedOrders.forEach { ord ->
                tx.update(
                    root.collection("sales_orders").document(ord.id),
                    mapOf(
                        "status" to SalesOrderStatus.EN_RUTA.code,
                        "dispatchLoadId" to loadRef.id,
                        "updatedAt" to ts
                    )
                )
            }

            tx.set(
                loadRef,
                mapOf(
                    "userId" to uid,
                    "companyId" to companyId,
                    "loadCode" to loadCode,
                    "sourceWarehouseId" to sourceWarehouseId,
                    "sourceWarehouseName" to sourceWarehouseName.trim().take(100),
                    "loadType" to loadType.code,
                    "driverName" to driverName.trim().take(120),
                    "sellerName" to sellerName.ifBlank { driverName }.trim().take(120),
                    "vehiclePlate" to vehiclePlate.trim().uppercase(Locale.ROOT).take(32),
                    "vehicleName" to vehicleName.trim().take(100),
                    "maxCapacityKg" to maxCapacityKg.coerceAtLeast(0.0),
                    "totalLoadedKg" to totalKg,
                    "salesOrderIds" to selectedOrders.map { it.id },
                    "items" to finalLoadItems.take(300).map { it.toMap() },
                    "cashCollectedUsd" to 0.0,
                    "transferCollectedUsd" to 0.0,
                    "posCollectedUsd" to 0.0,
                    "creditAssignedUsd" to 0.0,
                    "differenceUsd" to 0.0,
                    "settlementDate" to "",
                    "settledByName" to "",
                    "status" to DispatchLoadStatus.EN_RUTA.code,
                    "notes" to notes.trim().take(400),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )
            null
        }.await()

        loadCode
    }

    suspend fun markLoadPendingSettlement(load: DispatchLoad): Result<Unit> = runCatching {
        requireUid()
        require(!load.isLocked()) { "La carga ya fue liquidada y está cerrada." }
        val root = requireWorkspaceRoot()
        root.collection("dispatch_loads").document(load.id).update(
            mapOf(
                "status" to DispatchLoadStatus.PENDIENTE_LIQUIDACION.code,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun settleDispatchLoadAtomic(
        load: DispatchLoad,
        settledItems: List<DispatchLoadItem>,
        linkedOrders: List<SalesOrder>,
        clientsById: Map<String, ClientSite>,
        productsById: Map<String, Product>,
        bcvRate: Double,
        cashCollectedUsd: Double,
        transferCollectedUsd: Double,
        posCollectedUsd: Double,
        creditAssignedUsd: Double,
        returnableClient: ClientSite? = null,
        returnableSku: String = "",
        returnableName: String = "",
        returnableDeliveredQty: Int = 0,
        returnableCollectedQty: Int = 0,
        returnableDepositUsd: Double = 0.0,
        existingAccounts: List<ReturnableContainerAccount> = emptyList(),
        existingInvoicesCount: Int = 0,
        orderStatusOverrides: Map<String, SalesOrderStatus> = emptyMap(),
        notes: String = ""
    ): Result<DsdSettlementBreakdown> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        require(!load.isLocked()) { "Esta carga ya fue liquidada y es inmutable." }

        val breakdown = DistributionCalculator.calculateSettlement(
            items = settledItems,
            cashCollectedUsd = cashCollectedUsd,
            transferCollectedUsd = transferCollectedUsd,
            posCollectedUsd = posCollectedUsd,
            creditAssignedUsd = creditAssignedUsd
        )
        val today = todayIso()
        val wsId = workspaceSession.activeWorkspaceId.value?.trim()
        val loadRef = root.collection("dispatch_loads").document(load.id)
        val cleanRetSku = returnableSku.trim().uppercase(Locale.ROOT).take(40)
        val existingAcc = if (returnableClient != null && cleanRetSku.isNotBlank()) {
            existingAccounts.firstOrNull {
                it.companyId == load.companyId && it.clientId == returnableClient.id &&
                    it.containerSku.equals(cleanRetSku, ignoreCase = true)
            }
        } else null
        val safeRetSkuId = cleanRetSku.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "ENV" }
        val retAccRef = if (returnableClient != null && cleanRetSku.isNotBlank() && (returnableDeliveredQty > 0 || returnableCollectedQty > 0)) {
            val docId = existingAcc?.id ?: "${returnableClient.id}_$safeRetSkuId"
            root.collection("returnable_containers").document(docId)
        } else null

        val returnedProductIds = settledItems
            .filter { it.returnedGoodQty > 0.0 || it.damagedQty > 0.0 }
            .map { it.productId }
            .toSet()

        val invoiceCodesByOrderId = mutableMapOf<String, String>()
        for (ord in linkedOrders) {
            val ordHasReturns = ord.parsedItems().any { it.productId in returnedProductIds }
            val nextStatus = orderStatusOverrides[ord.id]?.code
                ?: if (ordHasReturns) SalesOrderStatus.ENTREGADO_PARCIAL.code else SalesOrderStatus.ENTREGADO.code
            val isCredit = !ord.paymentType.equals("CONTADO", ignoreCase = true)
            if (isCredit && nextStatus != SalesOrderStatus.RECHAZADO.code && ord.totalUsd > 0.0 && breakdown.expectedBillableUsd > 0.0) {
                invoiceCodesByOrderId[ord.id] = KalpeCloudFunctionsClient
                    .getNextAtomicCorrelative(wsId, "CLIENT_INVOICE", "FACDSD")
                    .getOrNull()
                    ?.take(40)
                    ?: fallbackCode("FACDSD", today)
            }
        }

        db.runTransaction { tx ->
            val currentLoadSnap = tx.get(loadRef)
            val remoteStatus = currentLoadSnap.getString("status").orEmpty()
            if (remoteStatus == DispatchLoadStatus.LIQUIDADA.code) {
                throw IllegalStateException("La carga ya fue liquidada por otro usuario.")
            }

            val ts = FieldValue.serverTimestamp()
            val prodSnaps = settledItems.map { it.productId }.distinct().associateWith { pid ->
                tx.get(root.collection("products").document(pid))
            }
            val clientSnaps = linkedOrders.map { it.clientId }.distinct().associateWith { cid ->
                tx.get(root.collection("clients").document(cid))
            }
            val batchSnaps = settledItems.map { it.batchId }.filter { it.isNotBlank() }.distinct().associateWith { bid ->
                tx.get(root.collection("inventory_batches").document(bid))
            }
            val retAccSnap = retAccRef?.let { tx.get(it) }

            // Return good unsold items and quarantine damaged items
            val returnedByProduct = mutableMapOf<String, Double>()
            val damagedByProduct = mutableMapOf<String, Double>()
            val updatedBatchAvail = mutableMapOf<String, Double>()
            settledItems.forEach { item ->
                val prod = productsById[item.productId]
                val goodBase = if (prod != null) UomConverter.toBaseQty(item.returnedGoodQty, item.uom, prod) else item.returnedGoodQty
                val dmgBase = if (prod != null) UomConverter.toBaseQty(item.damagedQty, item.uom, prod) else item.damagedQty
                if (goodBase > 0.0) {
                    returnedByProduct[item.productId] = (returnedByProduct[item.productId] ?: 0.0) + goodBase
                    if (item.batchId.isNotBlank()) {
                        val bSnap = batchSnaps[item.batchId]
                        if (bSnap != null && bSnap.exists()) {
                            val curAvail = updatedBatchAvail[item.batchId] ?: (bSnap.getDouble("availableQty") ?: 0.0)
                            val nextAvail = curAvail + goodBase
                            updatedBatchAvail[item.batchId] = nextAvail
                            tx.update(bSnap.reference, mapOf("availableQty" to nextAvail, "updatedAt" to ts))
                        }
                    }
                }
                if (dmgBase > 0.0) {
                    damagedByProduct[item.productId] = (damagedByProduct[item.productId] ?: 0.0) + dmgBase
                    val dmgBatchRef = root.collection("inventory_batches").document()
                    tx.set(
                        dmgBatchRef,
                        mapOf(
                            "userId" to uid,
                            "companyId" to load.companyId,
                            "warehouseId" to load.sourceWarehouseId,
                            "warehouseName" to load.sourceWarehouseName.take(100),
                            "productId" to item.productId,
                            "productSku" to item.productSku,
                            "productName" to item.productName,
                            "batchCode" to (item.batchCode.ifBlank { load.loadCode } + "-DMG").take(64),
                            "sourceType" to "AJUSTE",
                            "sourceDocRef" to load.loadCode.take(60),
                            "manufactureDate" to today,
                            "expirationDate" to "",
                            "initialQty" to dmgBase,
                            "availableQty" to dmgBase,
                            "unitCostUsd" to (prod?.averageCostUsd ?: 0.0),
                            "qaStatus" to "CUARENTENA",
                            "notes" to "Avería / devolución dañada en liquidación ${load.loadCode}".take(300),
                            "createdAt" to ts,
                            "updatedAt" to ts
                        )
                    )
                }
            }

            returnedByProduct.forEach { (pid, qtyIn) ->
                val prod = productsById[pid] ?: return@forEach
                val snap = prodSnaps[pid]
                val curStock = (snap?.getDouble("currentStock") ?: prod.currentStock).coerceAtLeast(0.0)
                val nextStock = curStock + qtyIn
                tx.update(root.collection("products").document(pid), mapOf("currentStock" to nextStock, "updatedAt" to ts))
                tx.set(
                    root.collection("kardex").document(),
                    mapOf(
                        "userId" to uid,
                        "companyId" to load.companyId,
                        "productId" to pid,
                        "productSku" to prod.sku,
                        "productName" to prod.description,
                        "movementType" to "RETORNO_RUTA",
                        "documentRef" to load.loadCode.take(60),
                        "quantity" to qtyIn,
                        "unitCostUsd" to prod.averageCostUsd,
                        "resultingStock" to nextStock,
                        "warehouseId" to load.sourceWarehouseId,
                        "notes" to "Retorno bueno de ruta ${load.loadCode}".take(240),
                        "actorName" to actorName(),
                        "createdAt" to ts
                    )
                )
            }

            damagedByProduct.forEach { (pid, qtyDmg) ->
                val prod = productsById[pid] ?: return@forEach
                val snap = prodSnaps[pid]
                val curStock = (snap?.getDouble("currentStock") ?: prod.currentStock).coerceAtLeast(0.0)
                tx.set(
                    root.collection("kardex").document(),
                    mapOf(
                        "userId" to uid,
                        "companyId" to load.companyId,
                        "productId" to pid,
                        "productSku" to prod.sku,
                        "productName" to prod.description,
                        "movementType" to "MERMA_CUARENTENA",
                        "documentRef" to load.loadCode.take(60),
                        "quantity" to qtyDmg,
                        "unitCostUsd" to prod.averageCostUsd,
                        "resultingStock" to curStock,
                        "warehouseId" to load.sourceWarehouseId,
                        "notes" to "Producto averiado en ruta ${load.loadCode} enviado a Cuarentena".take(240),
                        "actorName" to actorName(),
                        "createdAt" to ts
                    )
                )
            }

            // Record accounting income for collected cash/transfer/POS
            val cashIn = cashCollectedUsd.coerceAtLeast(0.0) +
                transferCollectedUsd.coerceAtLeast(0.0) +
                posCollectedUsd.coerceAtLeast(0.0)
            if (cashIn > 0.0) {
                tx.set(
                    root.collection("accounting_entries").document(),
                    mapOf(
                        "userId" to uid,
                        "companyId" to load.companyId,
                        "entryDate" to today,
                        "entryType" to "INGRESO",
                        "category" to "VENTA_DSD",
                        "concept" to "Liquidación Ruta DSD ${load.loadCode} (${load.driverName})".take(200),
                        "documentRef" to load.loadCode.take(60),
                        "paymentMethod" to buildString {
                            if (cashCollectedUsd > 0) append("Efec ")
                            if (transferCollectedUsd > 0) append("Transf ")
                            if (posCollectedUsd > 0) append("POS")
                        }.trim().ifBlank { "MIXTO" },
                        "amountUsd" to cashIn,
                        "bcvRate" to bcvRate.coerceAtLeast(1.0),
                        "linkedServiceId" to load.id,
                        "notes" to notes.trim().take(300),
                        "createdAt" to ts,
                        "updatedAt" to ts
                    )
                )
            }

            // Update linked sales orders and client credit balances + invoices
            linkedOrders.forEach { ord ->
                val deliveredRatio = if (breakdown.expectedBillableUsd > 0.0) 1.0 else 0.0
                val ordHasReturns = ord.parsedItems().any { it.productId in returnedProductIds }
                val nextOrderStatus = orderStatusOverrides[ord.id]?.code
                    ?: if (ordHasReturns) SalesOrderStatus.ENTREGADO_PARCIAL.code else SalesOrderStatus.ENTREGADO.code

                tx.update(
                    root.collection("sales_orders").document(ord.id),
                    mapOf("status" to nextOrderStatus, "updatedAt" to ts)
                )

                val isCreditOrder = !ord.paymentType.equals("CONTADO", ignoreCase = true)
                if (isCreditOrder && nextOrderStatus != SalesOrderStatus.RECHAZADO.code && ord.totalUsd > 0.0 && deliveredRatio > 0.0) {
                    val cli = clientsById[ord.clientId]
                    val cliSnap = clientSnaps[ord.clientId]
                    val curBalance = (cliSnap?.getDouble("currentBalanceUsd") ?: cli?.currentBalanceUsd ?: 0.0)
                    tx.update(
                        root.collection("clients").document(ord.clientId),
                        mapOf("currentBalanceUsd" to (curBalance + ord.totalUsd), "updatedAt" to ts)
                    )
                    val invNumber = invoiceCodesByOrderId[ord.id] ?: fallbackCode("FACDSD", today)
                    tx.set(
                        root.collection("client_invoices").document(),
                        mapOf(
                            "userId" to uid,
                            "companyId" to load.companyId,
                            "invoiceNumber" to invNumber,
                            "controlNumber" to "CTRL-${load.loadCode}".take(40),
                            "salesOpportunityId" to ord.id,
                            "salesProposalCode" to ord.orderCode,
                            "clientName" to ord.clientName,
                            "clientRif" to (cli?.rif.orEmpty()),
                            "issueDate" to today,
                            "dueDate" to addDaysIso(today, cli?.creditDays ?: 0),
                            "items" to ord.items,
                            "subtotalUsd" to ord.subtotalUsd,
                            "ivaPercent" to 16,
                            "ivaUsd" to ord.ivaUsd,
                            "totalUsd" to ord.totalUsd,
                            "collectedUsd" to 0.0,
                            "bcvRate" to bcvRate.coerceAtLeast(1.0),
                            "status" to "EMITIDA",
                            "paymentMethod" to "CREDITO_DSD",
                            "paymentRef" to load.loadCode.take(60),
                            "notes" to "Facturada al liquidar ${load.loadCode}".take(300),
                            "createdAt" to ts,
                            "updatedAt" to ts
                        )
                    )
                }
            }

            // Optional returnable container movements during route settlement
            if (returnableClient != null && cleanRetSku.isNotBlank() && retAccRef != null && retAccSnap != null && (returnableDeliveredQty > 0 || returnableCollectedQty > 0)) {
                var runningBal = if (retAccSnap.exists()) (retAccSnap.getLong("balanceQty")?.toInt() ?: 0) else 0
                val safeDep = returnableDepositUsd.coerceAtLeast(0.0)
                if (returnableDeliveredQty > 0) {
                    runningBal = DistributionCalculator.applyIntegerContainerDelta(runningBal, ContainerMovementType.ENTREGA_LLENO, returnableDeliveredQty)
                    tx.set(
                        root.collection("container_movements").document(),
                        mapOf(
                            "userId" to uid,
                            "companyId" to load.companyId,
                            "clientId" to returnableClient.id,
                            "clientName" to returnableClient.name.trim().take(120),
                            "containerSku" to cleanRetSku,
                            "containerName" to returnableName.ifBlank { cleanRetSku }.trim().take(120),
                            "movementType" to ContainerMovementType.ENTREGA_LLENO.code,
                            "quantity" to returnableDeliveredQty,
                            "unitDepositUsd" to safeDep,
                            "totalDepositUsd" to returnableDeliveredQty * safeDep,
                            "documentRef" to load.loadCode.take(60),
                            "actorName" to actorName(),
                            "notes" to "Entrega envases en ruta ${load.loadCode}".take(300),
                            "createdAt" to ts
                        )
                    )
                }
                if (returnableCollectedQty > 0) {
                    runningBal = DistributionCalculator.applyIntegerContainerDelta(runningBal, ContainerMovementType.RETORNO_VACIO, returnableCollectedQty)
                    tx.set(
                        root.collection("container_movements").document(),
                        mapOf(
                            "userId" to uid,
                            "companyId" to load.companyId,
                            "clientId" to returnableClient.id,
                            "clientName" to returnableClient.name.trim().take(120),
                            "containerSku" to cleanRetSku,
                            "containerName" to returnableName.ifBlank { cleanRetSku }.trim().take(120),
                            "movementType" to ContainerMovementType.RETORNO_VACIO.code,
                            "quantity" to returnableCollectedQty,
                            "unitDepositUsd" to safeDep,
                            "totalDepositUsd" to returnableCollectedQty * safeDep,
                            "documentRef" to load.loadCode.take(60),
                            "actorName" to actorName(),
                            "notes" to "Retorno vacíos en ruta ${load.loadCode}".take(300),
                            "createdAt" to ts
                        )
                    )
                }
                require(runningBal in -100000..100000) { "Saldo de envases fuera de rango permitido." }
                if (retAccSnap.exists()) {
                    val accUpdates = mutableMapOf<String, Any>(
                        "balanceQty" to runningBal,
                        "updatedAt" to ts
                    )
                    if (safeDep > 0.0) accUpdates["unitDepositUsd"] = safeDep
                    tx.update(retAccRef, accUpdates)
                } else {
                    tx.set(
                        retAccRef,
                        mapOf(
                            "userId" to uid,
                            "companyId" to load.companyId,
                            "clientId" to returnableClient.id,
                            "clientName" to returnableClient.name.trim().take(120),
                            "containerSku" to cleanRetSku,
                            "containerName" to returnableName.ifBlank { cleanRetSku }.trim().take(120),
                            "balanceQty" to runningBal,
                            "unitDepositUsd" to safeDep,
                            "createdAt" to ts,
                            "updatedAt" to ts
                        )
                    )
                }
            }

            tx.update(
                loadRef,
                mapOf(
                    "items" to settledItems.map { item ->
                        val sold = (item.loadedQty - item.returnedGoodQty - item.damagedQty).coerceAtLeast(0.0)
                        item.copy(deliveredQty = sold).toMap()
                    },
                    "cashCollectedUsd" to cashCollectedUsd.coerceAtLeast(0.0),
                    "transferCollectedUsd" to transferCollectedUsd.coerceAtLeast(0.0),
                    "posCollectedUsd" to posCollectedUsd.coerceAtLeast(0.0),
                    "creditAssignedUsd" to creditAssignedUsd.coerceAtLeast(0.0),
                    "differenceUsd" to breakdown.cashDifferenceUsd,
                    "settlementDate" to today,
                    "settledByName" to actorName(),
                    "status" to DispatchLoadStatus.LIQUIDADA.code,
                    "notes" to notes.trim().take(400),
                    "updatedAt" to ts
                )
            )
            null
        }.await()

        breakdown
    }
}
