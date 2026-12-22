package com.kalpe.app.data.distribution

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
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
        val orderCode = "PED-${today.take(4)}-${(existingOrdersCount + 1).toString().padStart(4, '0')}"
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
        val loadCode = "CARGA-${today.take(4)}-${(existingLoadsCount + 1).toString().padStart(4, '0')}"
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
                        batchCode = alloc.batch.batchCode,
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

            picks.forEach { pick ->
                val bRef = root.collection("inventory_batches").document(pick.batch.id)
                val bSnap = tx.get(bRef)
                val curAvail = (bSnap.getDouble("availableQty") ?: pick.batch.availableQty).coerceAtLeast(0.0)
                val nextAvail = (curAvail - pick.baseQty).coerceAtLeast(0.0)
                tx.update(bRef, mapOf("availableQty" to nextAvail, "updatedAt" to ts))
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
                val curStock = (snap?.getDouble("currentStock") ?: prod.currentStock).coerceAtLeast(0.0)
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
                        "documentRef" to loadCode,
                        "quantity" to qtyOut,
                        "unitCostUsd" to prod.averageCostUsd,
                        "resultingStock" to nextStock,
                        "warehouseId" to sourceWarehouseId,
                        "notes" to "Carga DSD $loadCode (${vehiclePlate.uppercase(Locale.ROOT)})",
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
        val loadRef = root.collection("dispatch_loads").document(load.id)
        val existingAcc = if (returnableClient != null && returnableSku.isNotBlank()) {
            existingAccounts.firstOrNull {
                it.companyId == load.companyId && it.clientId == returnableClient.id &&
                    it.containerSku.equals(returnableSku, ignoreCase = true)
            }
        } else null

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

            // Return good unsold items and quarantine damaged items
            val returnedByProduct = mutableMapOf<String, Double>()
            val damagedByProduct = mutableMapOf<String, Double>()
            settledItems.forEach { item ->
                val prod = productsById[item.productId]
                val goodBase = if (prod != null) UomConverter.toBaseQty(item.returnedGoodQty, item.uom, prod) else item.returnedGoodQty
                val dmgBase = if (prod != null) UomConverter.toBaseQty(item.damagedQty, item.uom, prod) else item.damagedQty
                if (goodBase > 0.0) {
                    returnedByProduct[item.productId] = (returnedByProduct[item.productId] ?: 0.0) + goodBase
                    if (item.batchId.isNotBlank()) {
                        val bRef = root.collection("inventory_batches").document(item.batchId)
                        val bSnap = tx.get(bRef)
                        if (bSnap.exists()) {
                            val avail = (bSnap.getDouble("availableQty") ?: 0.0) + goodBase
                            tx.update(bRef, mapOf("availableQty" to avail, "updatedAt" to ts))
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
                            "warehouseName" to load.sourceWarehouseName,
                            "productId" to item.productId,
                            "productSku" to item.productSku,
                            "productName" to item.productName,
                            "batchCode" to (item.batchCode.ifBlank { load.loadCode } + "-DMG").take(64),
                            "sourceType" to "AJUSTE",
                            "sourceDocRef" to load.loadCode,
                            "manufactureDate" to today,
                            "expirationDate" to "",
                            "initialQty" to dmgBase,
                            "availableQty" to dmgBase,
                            "unitCostUsd" to (prod?.averageCostUsd ?: 0.0),
                            "qaStatus" to "CUARENTENA",
                            "notes" to "Avería / devolución dañada en liquidación ${load.loadCode}",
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
                        "documentRef" to load.loadCode,
                        "quantity" to qtyIn,
                        "unitCostUsd" to prod.averageCostUsd,
                        "resultingStock" to nextStock,
                        "warehouseId" to load.sourceWarehouseId,
                        "notes" to "Retorno bueno de ruta ${load.loadCode}",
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
                        "documentRef" to load.loadCode,
                        "quantity" to qtyDmg,
                        "unitCostUsd" to prod.averageCostUsd,
                        "resultingStock" to curStock,
                        "warehouseId" to load.sourceWarehouseId,
                        "notes" to "Producto averiado en ruta ${load.loadCode} enviado a Cuarentena",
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
                        "concept" to "Liquidación Ruta DSD ${load.loadCode} (${load.driverName})",
                        "documentRef" to load.loadCode,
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
            var invSeq = existingInvoicesCount
            linkedOrders.forEach { ord ->
                val deliveredRatio = if (breakdown.expectedBillableUsd > 0.0) 1.0 else 0.0
                val nextOrderStatus = if (settledItems.any { it.returnedGoodQty > 0.0 || it.damagedQty > 0.0 }) {
                    SalesOrderStatus.ENTREGADO_PARCIAL.code
                } else SalesOrderStatus.ENTREGADO.code

                tx.update(
                    root.collection("sales_orders").document(ord.id),
                    mapOf("status" to nextOrderStatus, "updatedAt" to ts)
                )

                val isCreditOrder = !ord.paymentType.equals("CONTADO", ignoreCase = true)
                if (isCreditOrder && ord.totalUsd > 0.0 && deliveredRatio > 0.0) {
                    val cli = clientsById[ord.clientId]
                    val cliSnap = clientSnaps[ord.clientId]
                    val curBalance = (cliSnap?.getDouble("currentBalanceUsd") ?: cli?.currentBalanceUsd ?: 0.0)
                    tx.update(
                        root.collection("clients").document(ord.clientId),
                        mapOf("currentBalanceUsd" to (curBalance + ord.totalUsd), "updatedAt" to ts)
                    )
                    invSeq++
                    val invNumber = "FAC-DSD-${invSeq.toString().padStart(5, '0')}"
                    tx.set(
                        root.collection("client_invoices").document(),
                        mapOf(
                            "userId" to uid,
                            "companyId" to load.companyId,
                            "invoiceNumber" to invNumber,
                            "controlNumber" to "CTRL-${load.loadCode}",
                            "salesOpportunityId" to ord.id,
                            "salesProposalCode" to ord.orderCode,
                            "clientName" to ord.clientName,
                            "clientRif" to (cli?.rif.orEmpty()),
                            "issueDate" to today,
                            "dueDate" to today,
                            "items" to ord.items,
                            "subtotalUsd" to ord.subtotalUsd,
                            "ivaPercent" to 16,
                            "ivaUsd" to ord.ivaUsd,
                            "totalUsd" to ord.totalUsd,
                            "collectedUsd" to 0.0,
                            "bcvRate" to bcvRate.coerceAtLeast(1.0),
                            "status" to "EMITIDA",
                            "paymentMethod" to "CREDITO_DSD",
                            "paymentRef" to load.loadCode,
                            "notes" to "Facturada al liquidar ${load.loadCode}",
                            "createdAt" to ts,
                            "updatedAt" to ts
                        )
                    )
                }
            }

            // Optional returnable container movements during route settlement
            if (returnableClient != null && returnableSku.isNotBlank() && (returnableDeliveredQty > 0 || returnableCollectedQty > 0)) {
                var runningBal = existingAcc?.balanceQty ?: 0
                if (returnableDeliveredQty > 0) {
                    runningBal += returnableDeliveredQty
                    tx.set(
                        root.collection("container_movements").document(),
                        mapOf(
                            "userId" to uid,
                            "companyId" to load.companyId,
                            "clientId" to returnableClient.id,
                            "clientName" to returnableClient.name,
                            "containerSku" to returnableSku.trim().uppercase(Locale.ROOT),
                            "containerName" to returnableName.ifBlank { returnableSku },
                            "movementType" to ContainerMovementType.ENTREGA_LLENO.code,
                            "quantity" to returnableDeliveredQty,
                            "unitDepositUsd" to returnableDepositUsd.coerceAtLeast(0.0),
                            "totalDepositUsd" to returnableDeliveredQty * returnableDepositUsd.coerceAtLeast(0.0),
                            "documentRef" to load.loadCode,
                            "actorName" to actorName(),
                            "notes" to "Entrega envases en ruta ${load.loadCode}",
                            "createdAt" to ts
                        )
                    )
                }
                if (returnableCollectedQty > 0) {
                    runningBal -= returnableCollectedQty
                    tx.set(
                        root.collection("container_movements").document(),
                        mapOf(
                            "userId" to uid,
                            "companyId" to load.companyId,
                            "clientId" to returnableClient.id,
                            "clientName" to returnableClient.name,
                            "containerSku" to returnableSku.trim().uppercase(Locale.ROOT),
                            "containerName" to returnableName.ifBlank { returnableSku },
                            "movementType" to ContainerMovementType.RETORNO_VACIO.code,
                            "quantity" to returnableCollectedQty,
                            "unitDepositUsd" to returnableDepositUsd.coerceAtLeast(0.0),
                            "totalDepositUsd" to returnableCollectedQty * returnableDepositUsd.coerceAtLeast(0.0),
                            "documentRef" to load.loadCode,
                            "actorName" to actorName(),
                            "notes" to "Retorno vacíos en ruta ${load.loadCode}",
                            "createdAt" to ts
                        )
                    )
                }
                if (existingAcc != null) {
                    tx.update(
                        root.collection("returnable_containers").document(existingAcc.id),
                        mapOf("balanceQty" to runningBal, "updatedAt" to ts)
                    )
                } else {
                    tx.set(
                        root.collection("returnable_containers").document(),
                        mapOf(
                            "userId" to uid,
                            "companyId" to load.companyId,
                            "clientId" to returnableClient.id,
                            "clientName" to returnableClient.name,
                            "containerSku" to returnableSku.trim().uppercase(Locale.ROOT),
                            "containerName" to returnableName.ifBlank { returnableSku },
                            "balanceQty" to runningBal,
                            "unitDepositUsd" to returnableDepositUsd.coerceAtLeast(0.0),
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
