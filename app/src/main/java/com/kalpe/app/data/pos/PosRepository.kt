package com.kalpe.app.data.pos

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.kalpe.app.data.firebase.KalpeCloudFunctionsClient
import com.kalpe.app.data.industrial.BomFormula
import com.kalpe.app.data.industrial.FefoBatchEngine
import com.kalpe.app.data.industrial.InventoryBatch
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.MovementType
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
class PosRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val workspaceSession: WorkspaceSession
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Debes iniciar sesión.")

    private fun actorName(): String =
        (auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.email
            ?: "Caja POS").take(100)

    private fun requireWorkspaceRoot(): DocumentReference {
        val wsId = workspaceSession.activeWorkspaceId.value?.trim().orEmpty()
        require(wsId.isNotBlank()) {
            "POS HoReCa requiere un Espacio Corporativo activo."
        }
        return db.collection("workspaces").document(wsId)
    }

    private fun todayIso(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun addDaysIso(isoDate: String, days: Int): String {
        val safeDays = days.coerceAtLeast(0)
        if (safeDays == 0) return isoDate
        return runCatching {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val cal = Calendar.getInstance()
            cal.time = fmt.parse(isoDate) ?: Date()
            cal.add(Calendar.DAY_OF_YEAR, safeDays)
            fmt.format(cal.time)
        }.getOrDefault(isoDate)
    }

    private fun nowIso(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())

    private fun fallbackPosCode(prefix: String): String {
        val stamp = java.lang.Long.toString(System.currentTimeMillis(), 36)
            .uppercase(Locale.ROOT)
            .takeLast(5)
        val rand = ((System.nanoTime() and 0xFFFF).toString(36))
            .uppercase(Locale.ROOT)
            .padStart(2, '0')
            .take(2)
        return "$prefix-${todayIso().take(4)}-$stamp$rand".take(40)
    }

    private fun sanitizeReturnableSkuId(sku: String): String =
        sku.trim().uppercase(Locale.ROOT).replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "ENV" }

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

    fun observeShifts(): Flow<List<PosShift>> =
        observeWorkspaceCollection("pos_shifts") { it.createdAt?.seconds ?: 0L }

    fun observeOrders(): Flow<List<PosOrder>> =
        observeWorkspaceCollection("pos_orders") { it.createdAt?.seconds ?: 0L }

    fun observeTables(): Flow<List<PosTable>> =
        observeWorkspaceCollection<PosTable>("pos_tables") { -(it.tableCode.hashCode().toLong()) }
            .map { list -> list.sortedWith(compareBy({ it.zone }, { it.tableCode })) }

    suspend fun openShift(
        companyId: String,
        registerName: String,
        bcvRate: Double,
        openingCashUsd: Double,
        openingCashBs: Double,
        existingShiftsCount: Int,
        notes: String = ""
    ): Result<PosShift> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        require(companyId.isNotBlank()) { "Empresa activa requerida." }
        require(bcvRate > 0.0) { "Tasa BCV debe ser mayor a cero." }
        require(openingCashUsd >= 0.0 && openingCashBs >= 0.0) { "Fondo inicial no puede ser negativo." }

        val wsId = workspaceSession.activeWorkspaceId.value?.trim()
        val shiftCode = KalpeCloudFunctionsClient
            .getNextAtomicCorrelative(wsId, "POS_SHIFT", "CAJA")
            .getOrNull()
            ?.take(40)
            ?: fallbackPosCode("CAJA")
        val ref = root.collection("pos_shifts").document()
        val openedAt = nowIso()
        val ts = FieldValue.serverTimestamp()
        val cashier = actorName()
        val cleanRegister = registerName.trim().ifBlank { "Caja 1" }.take(60)

        val payload = hashMapOf<String, Any>(
            "userId" to uid,
            "companyId" to companyId,
            "shiftCode" to shiftCode,
            "registerName" to cleanRegister,
            "cashierUid" to uid,
            "cashierName" to cashier,
            "bcvRateAtOpen" to bcvRate,
            "openingCashUsd" to PosCalculator.round2(openingCashUsd),
            "openingCashBs" to PosCalculator.round2(openingCashBs),
            "status" to PosShiftStatus.ABIERTA.code,
            "expectedTotals" to emptyMap<String, Double>(),
            "declaredTotals" to emptyMap<String, Double>(),
            "differenceUsd" to 0.0,
            "differenceBs" to 0.0,
            "ticketsCount" to 0,
            "voidedCount" to 0,
            "openedAt" to openedAt,
            "closedAt" to "",
            "notes" to notes.trim().take(300),
            "createdAt" to ts,
            "updatedAt" to ts
        )
        ref.set(payload).await()
        PosShift(
            id = ref.id,
            userId = uid,
            companyId = companyId,
            shiftCode = shiftCode,
            registerName = cleanRegister,
            cashierUid = uid,
            cashierName = cashier,
            bcvRateAtOpen = bcvRate,
            openingCashUsd = PosCalculator.round2(openingCashUsd),
            openingCashBs = PosCalculator.round2(openingCashBs),
            status = PosShiftStatus.ABIERTA.code,
            openedAt = openedAt,
            notes = notes.trim().take(300)
        )
    }

    suspend fun closeShiftZ(
        shift: PosShift,
        shiftOrders: List<PosOrder>,
        declaredTotals: Map<String, Double>,
        bcvRate: Double,
        notes: String = ""
    ): Result<PosShiftCloseSummary> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        require(shift.statusEnum() == PosShiftStatus.ABIERTA) {
            "Este turno de caja ya fue cerrado."
        }
        val openOrdersCount = shiftOrders.count {
            (it.shiftId == shift.id || it.shiftId.isBlank()) &&
                (it.statusEnum() == PosOrderStatus.ABIERTA || it.statusEnum() == PosOrderStatus.EN_COCINA)
        }
        require(openOrdersCount == 0) {
            "No puedes cerrar la caja: quedan $openOrdersCount ticket(s)/mesa(s) abierta(s) o en cocina por cobrar o cancelar."
        }
        val summary = PosCalculator.computeShiftCloseSummary(shift, shiftOrders, declaredTotals)
        val creditSalesUsd = PosCalculator.round2(summary.expectedTotals[PosPaymentMethod.CREDITO.code] ?: 0.0)
        val cashAndBankSalesUsd = PosCalculator.round2((summary.grossSalesUsd - creditSalesUsd).coerceAtLeast(0.0))
        val closedAt = nowIso()
        val ts = FieldValue.serverTimestamp()
        val batch = db.batch()

        val shiftRef = root.collection("pos_shifts").document(shift.id)
        batch.update(
            shiftRef,
            mapOf(
                "status" to PosShiftStatus.CERRADA.code,
                "expectedTotals" to summary.expectedTotals,
                "declaredTotals" to summary.declaredTotals,
                "differenceUsd" to summary.differenceUsd,
                "differenceBs" to summary.differenceBs,
                "ticketsCount" to summary.ticketsCount,
                "voidedCount" to summary.voidedCount,
                "closedAt" to closedAt,
                "notes" to notes.trim().ifBlank { shift.notes }.take(300),
                "updatedAt" to ts
            )
        )

        if (cashAndBankSalesUsd > 0.009) {
            val accRef = root.collection("accounting_entries").document()
            batch.set(
                accRef,
                hashMapOf(
                    "userId" to uid,
                    "companyId" to shift.companyId,
                    "entryDate" to todayIso(),
                    "entryType" to "INGRESO",
                    "category" to "VENTA_POS",
                    "concept" to "Cierre Z ${shift.shiftCode} (${summary.ticketsCount} tickets contado)".take(200),
                    "documentRef" to shift.shiftCode,
                    "paymentMethod" to "MIXTO",
                    "amountUsd" to cashAndBankSalesUsd,
                    "bcvRate" to bcvRate.coerceAtLeast(0.01),
                    "linkedServiceId" to shift.id,
                    "notes" to "Dif. USD ${summary.differenceUsd} / Dif. Bs ${summary.differenceBs}".take(300),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )
        }

        batch.commit().await()
        summary
    }

    suspend fun saveTable(
        existingId: String?,
        companyId: String,
        tableCode: String,
        name: String,
        zone: PosTableZone,
        capacity: Int,
        notes: String = ""
    ): Result<String> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        val cleanCode = tableCode.trim().uppercase(Locale.ROOT).take(30)
        val cleanName = name.trim().take(60)
        require(cleanCode.isNotEmpty() && cleanName.isNotEmpty()) { "Código y nombre de mesa requeridos." }
        val ts = FieldValue.serverTimestamp()
        val ref = if (existingId.isNullOrBlank()) {
            root.collection("pos_tables").document()
        } else {
            root.collection("pos_tables").document(existingId)
        }

        if (existingId.isNullOrBlank()) {
            ref.set(
                hashMapOf(
                    "userId" to uid,
                    "companyId" to companyId,
                    "tableCode" to cleanCode,
                    "name" to cleanName,
                    "zone" to zone.code,
                    "capacity" to capacity.coerceIn(1, 50),
                    "status" to PosTableStatus.LIBRE.code,
                    "activeOrderId" to "",
                    "activeOrderTotalUsd" to 0.0,
                    "notes" to notes.trim().take(240),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            ).await()
        } else {
            ref.update(
                mapOf(
                    "tableCode" to cleanCode,
                    "name" to cleanName,
                    "zone" to zone.code,
                    "capacity" to capacity.coerceIn(1, 50),
                    "notes" to notes.trim().take(240),
                    "updatedAt" to ts
                )
            ).await()
        }
        ref.id
    }

    suspend fun deleteTable(table: PosTable): Result<Unit> = runCatching {
        requireUid()
        val root = requireWorkspaceRoot()
        require(table.statusEnum() == PosTableStatus.LIBRE && table.activeOrderId.isBlank()) {
            "No puedes eliminar una mesa con cuenta activa."
        }
        root.collection("pos_tables").document(table.id).delete().await()
    }

    suspend fun sendOrUpdateTableOrder(
        existingOrder: PosOrder?,
        companyId: String,
        shiftId: String,
        table: PosTable?,
        orderChannel: PosOrderChannel,
        customerName: String,
        customerRif: String,
        items: List<PosOrderItem>,
        ticketDiscountPercent: Double,
        tipPercent: Double,
        bcvRate: Double,
        existingOrdersCount: Int,
        sendToKitchen: Boolean,
        notes: String = ""
    ): Result<PosOrder> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        require(shiftId.isNotBlank()) { "Debes tener un Turno de Caja abierto antes de crear comandas." }
        require(items.isNotEmpty()) { "Agrega al menos un producto a la orden." }

        val preparedItems = items.map { item ->
            val lineNet = PosCalculator.computeLineNetUsd(item)
            item.copy(
                lineTotalUsd = lineNet,
                kdsStatus = if (sendToKitchen && item.kdsStatus.isBlank()) PosKdsItemStatus.PENDIENTE.code else item.kdsStatus.ifBlank { PosKdsItemStatus.PENDIENTE.code }
            )
        }
        val totals = PosCalculator.computeOrderTotals(preparedItems, ticketDiscountPercent, tipPercent, bcvRate)
        val newStatus = if (sendToKitchen) PosOrderStatus.EN_COCINA.code else PosOrderStatus.ABIERTA.code
        val wsId = workspaceSession.activeWorkspaceId.value?.trim()
        val ticketCode = existingOrder?.ticketCode?.takeIf { it.isNotBlank() }
            ?: KalpeCloudFunctionsClient
                .getNextAtomicCorrelative(wsId, "POS_ORDER", "TK")
                .getOrNull()
                ?.take(40)
            ?: fallbackPosCode("TK")

        val ts = FieldValue.serverTimestamp()
        val orderRef = if (existingOrder != null && existingOrder.id.isNotBlank()) {
            root.collection("pos_orders").document(existingOrder.id)
        } else {
            root.collection("pos_orders").document()
        }

        val batch = db.batch()
        val actor = actorName()
        val itemMaps = preparedItems.map { it.toMap() }
        val cleanCust = customerName.trim().ifBlank { "Cliente Contado" }.take(120)

        if (existingOrder == null || existingOrder.id.isBlank()) {
            batch.set(
                orderRef,
                hashMapOf(
                    "userId" to uid,
                    "companyId" to companyId,
                    "shiftId" to shiftId,
                    "ticketCode" to ticketCode,
                    "orderChannel" to orderChannel.code,
                    "tableId" to (table?.id ?: ""),
                    "tableName" to (table?.name ?: ""),
                    "cashierName" to actor,
                    "waiterName" to actor,
                    "customerName" to cleanCust,
                    "customerRif" to customerRif.trim().take(30),
                    "creditClientId" to "",
                    "items" to itemMaps,
                    "subtotalUsd" to totals.subtotalUsd,
                    "ivaUsd" to totals.ivaUsd,
                    "tipUsd" to totals.tipUsd,
                    "totalUsd" to totals.totalUsd,
                    "bcvRate" to bcvRate.coerceAtLeast(0.01),
                    "payments" to emptyList<Map<String, Any>>(),
                    "changeUsd" to 0.0,
                    "changeBs" to 0.0,
                    "status" to newStatus,
                    "voidReason" to "",
                    "isNonFiscalNotice" to true,
                    "notes" to notes.trim().take(300),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )
        } else {
            batch.update(
                orderRef,
                mapOf(
                    "items" to itemMaps,
                    "subtotalUsd" to totals.subtotalUsd,
                    "ivaUsd" to totals.ivaUsd,
                    "tipUsd" to totals.tipUsd,
                    "totalUsd" to totals.totalUsd,
                    "bcvRate" to bcvRate.coerceAtLeast(0.01),
                    "customerName" to cleanCust,
                    "customerRif" to customerRif.trim().take(30),
                    "status" to newStatus,
                    "notes" to notes.trim().take(300),
                    "updatedAt" to ts
                )
            )
        }

        if (table != null && table.id.isNotBlank()) {
            val tableRef = root.collection("pos_tables").document(table.id)
            batch.update(
                tableRef,
                mapOf(
                    "status" to PosTableStatus.OCUPADA.code,
                    "activeOrderId" to orderRef.id,
                    "activeOrderTotalUsd" to totals.totalUsd,
                    "updatedAt" to ts
                )
            )
        }

        batch.commit().await()
        PosOrder(
            id = orderRef.id,
            userId = existingOrder?.userId ?: uid,
            companyId = companyId,
            shiftId = shiftId,
            ticketCode = ticketCode,
            orderChannel = orderChannel.code,
            tableId = table?.id ?: "",
            tableName = table?.name ?: "",
            cashierName = existingOrder?.cashierName ?: actor,
            waiterName = existingOrder?.waiterName ?: actor,
            customerName = cleanCust,
            customerRif = customerRif.trim().take(30),
            items = itemMaps,
            subtotalUsd = totals.subtotalUsd,
            ivaUsd = totals.ivaUsd,
            tipUsd = totals.tipUsd,
            totalUsd = totals.totalUsd,
            bcvRate = bcvRate.coerceAtLeast(0.01),
            status = newStatus,
            isNonFiscalNotice = true,
            notes = notes.trim().take(300)
        )
    }

    suspend fun advanceKdsItemStatus(
        order: PosOrder,
        itemIndex: Int,
        newItemStatus: PosKdsItemStatus
    ): Result<Unit> = runCatching {
        requireUid()
        val root = requireWorkspaceRoot()
        val items = order.parsedItems().toMutableList()
        require(itemIndex in items.indices) { "Ítem de comanda no encontrado." }
        items[itemIndex] = items[itemIndex].copy(kdsStatus = newItemStatus.code)
        root.collection("pos_orders").document(order.id).update(
            mapOf(
                "items" to items.map { it.toMap() },
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun markTablePorCobrar(table: PosTable): Result<Unit> = runCatching {
        requireUid()
        val root = requireWorkspaceRoot()
        root.collection("pos_tables").document(table.id).update(
            mapOf(
                "status" to PosTableStatus.POR_COBRAR.code,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun checkoutOrderAtomic(
        company: Company,
        shift: PosShift,
        existingOrder: PosOrder?,
        table: PosTable?,
        orderChannel: PosOrderChannel,
        customerName: String,
        customerRif: String,
        creditClient: ClientSite?,
        items: List<PosOrderItem>,
        ticketDiscountPercent: Double,
        tipPercent: Double,
        bcvRate: Double,
        payments: List<PosPaymentLine>,
        preferredChangeCurrency: String,
        productsById: Map<String, Product>,
        bomsByProductId: Map<String, BomFormula>,
        allBatches: List<InventoryBatch>,
        returnableActive: Boolean,
        existingOrdersCount: Int,
        notes: String = ""
    ): Result<PosOrder> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        require(shift.statusEnum() == PosShiftStatus.ABIERTA) {
            "Debes abrir un Turno de Caja antes de cobrar."
        }
        require(items.isNotEmpty()) { "El carrito está vacío." }

        val cleanItems = items.map { it.copy(lineTotalUsd = PosCalculator.computeLineNetUsd(it)) }
        val totals = PosCalculator.computeOrderTotals(cleanItems, ticketDiscountPercent, tipPercent, bcvRate)
        val settlement = PosCalculator.computeMixedPayments(
            totalDueUsd = totals.totalUsd,
            bcvRate = bcvRate,
            payments = payments,
            preferredChangeCurrency = preferredChangeCurrency
        )
        require(settlement.isFullyPaid) {
            "El monto abonado ($${"%.2f".format(settlement.paidUsd)}) no cubre el total ($${"%.2f".format(totals.totalUsd)})."
        }

        if (settlement.creditAmountUsd > 0.009) {
            require(creditClient != null && creditClient.id.isNotBlank()) {
                "Selecciona un cliente registrado para pagos a Crédito."
            }
            require(!creditClient.creditBlocked) {
                "El cliente ${creditClient.name} tiene el crédito bloqueado."
            }
            if (creditClient.creditLimitUsd > 0.0) {
                require(creditClient.currentBalanceUsd + settlement.creditAmountUsd <= creditClient.creditLimitUsd + 0.01) {
                    "Límite de crédito excedido para ${creditClient.name}."
                }
            }
        }

        val deductions = PosCalculator.explodeOrderStockDeductions(
            items = cleanItems,
            autoDeductBom = company.posAutoDeductBom,
            bomsByProductId = bomsByProductId,
            productsById = productsById
        )

        val today = todayIso()
        // Pre-compute FEFO batch allocations per deducted product
        val batchAllocations = mutableMapOf<String, List<Pair<InventoryBatch, Double>>>()
        for (ded in deductions) {
            val prod = productsById[ded.productId]
            if (prod?.requiresBatchControl == true && allBatches.any { it.productId == ded.productId }) {
                val alloc = FefoBatchEngine.allocateFefo(
                    batches = allBatches,
                    productId = ded.productId,
                    requiredBaseQty = ded.baseQty,
                    warehouseId = null,
                    todayIso = today
                )
                if (!company.posAllowNegativeStockOverride && !alloc.fulfilled) {
                    error("Lote FEFO aprobado insuficiente para ${ded.sku} (faltan ${"%.2f".format(alloc.missingBaseQty)}).")
                }
                batchAllocations[ded.productId] = alloc.allocations.map { it.batch to it.takeBaseQty }
            }
        }

        val wsId = workspaceSession.activeWorkspaceId.value?.trim()
        val ticketCode = existingOrder?.ticketCode?.takeIf { it.isNotBlank() }
            ?: KalpeCloudFunctionsClient
                .getNextAtomicCorrelative(wsId, "POS_ORDER", "TK")
                .getOrNull()
                ?.take(40)
            ?: fallbackPosCode("TK")
        val orderRef = if (existingOrder != null && existingOrder.id.isNotBlank()) {
            root.collection("pos_orders").document(existingOrder.id)
        } else {
            root.collection("pos_orders").document()
        }
        val actor = actorName()
        val itemMaps = cleanItems.map { it.toMap() }
        val payMaps = settlement.normalizedPayments.map { it.toMap() }
        val cleanCust = (creditClient?.name ?: customerName).trim().ifBlank { "Cliente Contado" }.take(120)
        val cleanRif = (creditClient?.rif ?: customerRif).trim().take(30)

        val batchTakeById = linkedMapOf<String, Double>()
        batchAllocations.values.flatten().forEach { (b, takeQty) ->
            batchTakeById[b.id] = (batchTakeById[b.id] ?: 0.0) + takeQty
        }

        val groupedReturnables = linkedMapOf<String, Int>()
        if (returnableActive && creditClient != null && creditClient.id.isNotBlank()) {
            cleanItems.forEach { rItem ->
                val cleanSku = rItem.returnableSku.trim().uppercase(Locale.ROOT).take(40)
                if (rItem.returnableQty > 0 && cleanSku.isNotEmpty()) {
                    groupedReturnables[cleanSku] = (groupedReturnables[cleanSku] ?: 0) + rItem.returnableQty
                }
            }
        }

        db.runTransaction { tx ->
            val ts = FieldValue.serverTimestamp()
            val productSnapshots = deductions.map { ded ->
                ded to tx.get(root.collection("products").document(ded.productId))
            }

            val batchSnapshots = batchTakeById.entries.map { (batchId, takeQty) ->
                val bRef = root.collection("inventory_batches").document(batchId)
                Triple(bRef, takeQty, tx.get(bRef))
            }

            val containerSnapshots = groupedReturnables.entries.map { (cleanSku, totalRetQty) ->
                val docId = "${creditClient!!.id}_${sanitizeReturnableSkuId(cleanSku)}"
                val accRef = root.collection("returnable_containers").document(docId)
                Triple(cleanSku to totalRetQty, accRef, tx.get(accRef))
            }

            val existingOrderSnap = if (existingOrder != null && existingOrder.id.isNotBlank()) {
                tx.get(orderRef)
            } else null

            val creditClientSnap = if (settlement.creditAmountUsd > 0.009 && creditClient != null && creditClient.id.isNotBlank()) {
                tx.get(root.collection("clients").document(creditClient.id))
            } else null

            if (existingOrderSnap != null) {
                if (!existingOrderSnap.exists()) {
                    throw IllegalStateException("La orden POS ya no existe.")
                }
                val liveOrderStatus = existingOrderSnap.getString("status").orEmpty()
                if (liveOrderStatus == PosOrderStatus.COBRADA.code || liveOrderStatus == PosOrderStatus.ANULADA.code) {
                    throw IllegalStateException("Esta orden POS ya fue procesada ($liveOrderStatus).")
                }
            }

            if (creditClientSnap != null && creditClient != null) {
                val blocked = creditClientSnap.getBoolean("creditBlocked") ?: creditClient.creditBlocked
                if (blocked) {
                    throw IllegalStateException("El cliente ${creditClient.name} tiene el crédito bloqueado.")
                }
                val curBal = creditClientSnap.getDouble("currentBalanceUsd") ?: creditClient.currentBalanceUsd
                val limit = creditClientSnap.getDouble("creditLimitUsd") ?: creditClient.creditLimitUsd
                if (limit > 0.0 && curBal + settlement.creditAmountUsd > limit + 0.01) {
                    throw IllegalStateException("Límite de crédito excedido para ${creditClient.name}.")
                }
            }

            // Validate stock rule ("para dar, tengo que tener")
            for ((ded, snap) in productSnapshots) {
                val curr = (snap.getDouble("currentStock") ?: 0.0)
                if (!company.posAllowNegativeStockOverride && curr + 0.0001 < ded.baseQty) {
                    throw IllegalStateException("Stock insuficiente para ${ded.sku} (${ded.description}): disponible ${"%.2f".format(curr)}, requerido ${"%.2f".format(ded.baseQty)}.")
                }
            }

            // Validate live batch QA, expiration, and availability
            val resolvedBatches = batchSnapshots.map { (bRef, takeQty, bSnap) ->
                require(bSnap.exists()) { "Lote ${bRef.id} ya no existe." }
                val batchCode = bSnap.getString("batchCode") ?: bRef.id
                val qa = bSnap.getString("qaStatus") ?: "APROBADO"
                require(qa == "APROBADO") { "Lote $batchCode no está APROBADO ($qa)." }
                val exp = bSnap.getString("expirationDate").orEmpty()
                require(exp.isBlank() || exp >= today) { "Lote $batchCode vencido ($exp)." }
                val avail = bSnap.getDouble("availableQty") ?: 0.0
                if (!company.posAllowNegativeStockOverride && avail + 0.0001 < takeQty) {
                    throw IllegalStateException("Stock insuficiente en lote $batchCode.")
                }
                Triple(bRef, takeQty, avail)
            }

            // Execute product deductions + Kardex logs
            for ((ded, snap) in productSnapshots) {
                val curr = snap.getDouble("currentStock") ?: 0.0
                val unitCost = snap.getDouble("averageCostUsd") ?: 0.0
                val newStock = (curr - ded.baseQty).coerceAtLeast(0.0)
                tx.update(
                    snap.reference,
                    mapOf("currentStock" to newStock, "updatedAt" to ts)
                )

                val allocs = batchAllocations[ded.productId].orEmpty()
                val kdxRef = root.collection("kardex").document()
                val batchCodes = allocs.joinToString(", ") { it.first.batchCode }.take(80)
                val kdxMap = hashMapOf<String, Any>(
                    "userId" to uid,
                    "companyId" to company.id,
                    "productId" to ded.productId,
                    "productSku" to ded.sku,
                    "productName" to ded.description.take(160),
                    "movementType" to ded.movementType,
                    "documentRef" to ticketCode,
                    "quantity" to ded.baseQty,
                    "unitCostUsd" to unitCost,
                    "resultingStock" to newStock,
                    "notes" to (if (ded.sourceBomCode.isNotBlank()) "POS receta ${ded.sourceBomCode}" else "Venta POS").take(240),
                    "actorName" to actor,
                    "createdAt" to ts
                )
                if (batchCodes.isNotBlank()) kdxMap["batchCode"] = batchCodes
                tx.set(kdxRef, kdxMap)
            }

            // Execute grouped FEFO batch updates using live availableQty
            for ((bRef, takeQty, liveAvail) in resolvedBatches) {
                tx.update(
                    bRef,
                    mapOf(
                        "availableQty" to (liveAvail - takeQty).coerceAtLeast(0.0),
                        "updatedAt" to ts
                    )
                )
            }

            // Update returnable container balances (grouped by SKU)
            for ((skuQty, accRef, accSnap) in containerSnapshots) {
                val (cleanSku, totalRetQty) = skuQty
                val client = creditClient!!
                val prevBal = if (accSnap.exists()) (accSnap.getLong("balanceQty")?.toInt() ?: 0) else 0
                val nextBal = prevBal + totalRetQty
                if (!accSnap.exists()) {
                    tx.set(
                        accRef,
                        hashMapOf(
                            "userId" to uid,
                            "companyId" to company.id,
                            "clientId" to client.id,
                            "clientName" to client.name.take(120),
                            "containerSku" to cleanSku,
                            "containerName" to "Envase $cleanSku".take(120),
                            "balanceQty" to nextBal,
                            "unitDepositUsd" to 0.0,
                            "createdAt" to ts,
                            "updatedAt" to ts
                        )
                    )
                } else {
                    tx.update(accRef, mapOf("balanceQty" to nextBal, "updatedAt" to ts))
                }
                val movRef = root.collection("container_movements").document()
                tx.set(
                    movRef,
                    hashMapOf(
                        "userId" to uid,
                        "companyId" to company.id,
                        "clientId" to client.id,
                        "containerSku" to cleanSku,
                        "movementType" to "ENTREGA_LLENO",
                        "quantity" to totalRetQty,
                        "createdAt" to ts
                    )
                )
            }

            // Update client credit balance & create client_invoices for POS credit
            if (settlement.creditAmountUsd > 0.009 && creditClient != null && creditClient.id.isNotBlank() && creditClientSnap != null) {
                val curBal = creditClientSnap.getDouble("currentBalanceUsd") ?: creditClient.currentBalanceUsd
                val creditUsd = PosCalculator.round2(settlement.creditAmountUsd)
                val nextBal = PosCalculator.round2(curBal + creditUsd)
                tx.update(
                    creditClientSnap.reference,
                    mapOf("currentBalanceUsd" to nextBal, "updatedAt" to ts)
                )

                val invRef = root.collection("client_invoices").document()
                val invClientName = creditClient.name.ifBlank { cleanCust }.trim().take(120).let {
                    if (it.length >= 2) it else "Cliente POS"
                }
                tx.set(
                    invRef,
                    hashMapOf(
                        "userId" to uid,
                        "companyId" to company.id,
                        "invoiceNumber" to "FAC-POS-$ticketCode".take(40),
                        "controlNumber" to "CTRL-$ticketCode".take(40),
                        "salesOpportunityId" to orderRef.id,
                        "salesProposalCode" to ticketCode.take(40),
                        "clientName" to invClientName,
                        "clientRif" to creditClient.rif.ifBlank { cleanRif }.trim().take(30),
                        "issueDate" to today,
                        "dueDate" to addDaysIso(today, creditClient.creditDays),
                        "items" to itemMaps.take(200),
                        "subtotalUsd" to creditUsd,
                        "ivaPercent" to 0,
                        "ivaUsd" to 0.0,
                        "totalUsd" to creditUsd,
                        "collectedUsd" to 0.0,
                        "bcvRate" to bcvRate.coerceAtLeast(0.01),
                        "status" to "EMITIDA",
                        "paymentMethod" to "CREDITO_POS",
                        "paymentRef" to ticketCode.take(120),
                        "notes" to "Crédito POS $ticketCode".take(300),
                        "createdAt" to ts,
                        "updatedAt" to ts
                    )
                )
            }

            val creditClientIdToSave = if (settlement.creditAmountUsd > 0.009 && creditClient != null && creditClient.id.isNotBlank()) {
                creditClient.id
            } else ""

            // Write or update pos_order
            if (existingOrder == null || existingOrder.id.isBlank()) {
                tx.set(
                    orderRef,
                    hashMapOf(
                        "userId" to uid,
                        "companyId" to company.id,
                        "shiftId" to shift.id,
                        "ticketCode" to ticketCode,
                        "orderChannel" to orderChannel.code,
                        "tableId" to (table?.id ?: ""),
                        "tableName" to (table?.name ?: ""),
                        "cashierName" to actor,
                        "waiterName" to actor,
                        "customerName" to cleanCust,
                        "customerRif" to cleanRif,
                        "creditClientId" to creditClientIdToSave,
                        "items" to itemMaps,
                        "subtotalUsd" to totals.subtotalUsd,
                        "ivaUsd" to totals.ivaUsd,
                        "tipUsd" to totals.tipUsd,
                        "totalUsd" to totals.totalUsd,
                        "bcvRate" to bcvRate.coerceAtLeast(0.01),
                        "payments" to payMaps,
                        "changeUsd" to settlement.changeUsd,
                        "changeBs" to settlement.changeBs,
                        "status" to PosOrderStatus.COBRADA.code,
                        "voidReason" to "",
                        "isNonFiscalNotice" to true,
                        "notes" to notes.trim().take(300),
                        "createdAt" to ts,
                        "updatedAt" to ts
                    )
                )
            } else {
                tx.update(
                    orderRef,
                    mapOf(
                        "items" to itemMaps,
                        "subtotalUsd" to totals.subtotalUsd,
                        "ivaUsd" to totals.ivaUsd,
                        "tipUsd" to totals.tipUsd,
                        "totalUsd" to totals.totalUsd,
                        "bcvRate" to bcvRate.coerceAtLeast(0.01),
                        "customerName" to cleanCust,
                        "customerRif" to cleanRif,
                        "creditClientId" to creditClientIdToSave,
                        "payments" to payMaps,
                        "changeUsd" to settlement.changeUsd,
                        "changeBs" to settlement.changeBs,
                        "status" to PosOrderStatus.COBRADA.code,
                        "isNonFiscalNotice" to true,
                        "notes" to notes.trim().take(300),
                        "updatedAt" to ts
                    )
                )
            }

            if (table != null && table.id.isNotBlank()) {
                tx.update(
                    root.collection("pos_tables").document(table.id),
                    mapOf(
                        "status" to PosTableStatus.LIBRE.code,
                        "activeOrderId" to "",
                        "activeOrderTotalUsd" to 0.0,
                        "updatedAt" to ts
                    )
                )
            }
            null
        }.await()

        PosOrder(
            id = orderRef.id,
            userId = existingOrder?.userId ?: uid,
            companyId = company.id,
            shiftId = shift.id,
            ticketCode = ticketCode,
            orderChannel = orderChannel.code,
            tableId = table?.id ?: "",
            tableName = table?.name ?: "",
            cashierName = actor,
            waiterName = existingOrder?.waiterName ?: actor,
            customerName = cleanCust,
            customerRif = cleanRif,
            creditClientId = if (settlement.creditAmountUsd > 0.009 && creditClient != null && creditClient.id.isNotBlank()) creditClient.id else "",
            items = itemMaps,
            subtotalUsd = totals.subtotalUsd,
            ivaUsd = totals.ivaUsd,
            tipUsd = totals.tipUsd,
            totalUsd = totals.totalUsd,
            bcvRate = bcvRate.coerceAtLeast(0.01),
            payments = payMaps,
            changeUsd = settlement.changeUsd,
            changeBs = settlement.changeBs,
            status = PosOrderStatus.COBRADA.code,
            isNonFiscalNotice = true,
            notes = notes.trim().take(300)
        )
    }

    suspend fun voidPaidOrderAtomic(
        company: Company,
        order: PosOrder,
        voidReason: String,
        productsById: Map<String, Product>,
        bomsByProductId: Map<String, BomFormula>
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val root = requireWorkspaceRoot()
        val cleanReason = voidReason.trim().take(240)
        require(cleanReason.length >= 3) { "Indica el motivo de anulación (mínimo 3 caracteres)." }
        require(order.statusEnum() == PosOrderStatus.COBRADA) {
            "Solo se pueden anular tickets en estado COBRADA."
        }

        val deductions = PosCalculator.explodeOrderStockDeductions(
            items = order.parsedItems(),
            autoDeductBom = company.posAutoDeductBom,
            bomsByProductId = bomsByProductId,
            productsById = productsById
        )
        val creditPaidUsd = PosCalculator.round2(
            order.parsedPayments()
                .filter { it.methodEnum() == PosPaymentMethod.CREDITO }
                .sumOf { it.amountUsd }
        )
        var targetClientId = order.creditClientId.trim()
        val invoiceIdsToVoid = mutableListOf<String>()

        if (creditPaidUsd > 0.009) {
            if (targetClientId.isBlank()) {
                val clientsSnap = root.collection("clients")
                    .whereEqualTo("companyId", order.companyId)
                    .get()
                    .await()
                val rifLower = order.customerRif.trim().lowercase(Locale.ROOT)
                val nameLower = order.customerName.trim().lowercase(Locale.ROOT)
                val matched = clientsSnap.documents.firstOrNull { d ->
                    val dRif = (d.getString("rif") ?: "").trim().lowercase(Locale.ROOT)
                    val dName = (d.getString("name") ?: "").trim().lowercase(Locale.ROOT)
                    (rifLower.isNotBlank() && dRif == rifLower) ||
                        (nameLower.isNotBlank() && nameLower != "cliente contado" && dName == nameLower)
                }
                if (matched != null) targetClientId = matched.id
            }

            val invSnap = root.collection("client_invoices")
                .whereEqualTo("paymentRef", order.ticketCode)
                .get()
                .await()
            invSnap.documents.forEach { d ->
                if (d.getString("companyId") == order.companyId &&
                    d.getString("paymentMethod") == "CREDITO_POS" &&
                    d.getString("paymentRef") == order.ticketCode
                ) {
                    val invStatus = d.getString("status").orEmpty()
                    val collected = d.getDouble("collectedUsd") ?: 0.0
                    if (invStatus != "EMITIDA" || collected > 0.0001) {
                        throw IllegalStateException(
                            "No puedes anular el ticket ${order.ticketCode}: la factura a crédito POS asociada ya tiene abonos o cambió de estado ($invStatus)."
                        )
                    }
                    invoiceIdsToVoid += d.id
                }
            }
        }

        val actor = actorName()

        db.runTransaction { tx ->
            val ts = FieldValue.serverTimestamp()
            val orderRef = root.collection("pos_orders").document(order.id)
            val orderSnap = tx.get(orderRef)
            val productSnapshots = deductions.map { ded ->
                ded to tx.get(root.collection("products").document(ded.productId))
            }
            val invoiceSnaps = invoiceIdsToVoid.map { invId ->
                invId to tx.get(root.collection("client_invoices").document(invId))
            }
            val clientSnap = if (creditPaidUsd > 0.009 && targetClientId.isNotBlank()) {
                tx.get(root.collection("clients").document(targetClientId))
            } else null

            if (!orderSnap.exists()) {
                throw IllegalStateException("La orden POS ya no existe.")
            }
            val liveOrderStatus = orderSnap.getString("status").orEmpty()
            if (liveOrderStatus != PosOrderStatus.COBRADA.code) {
                throw IllegalStateException(
                    "Solo se pueden anular tickets en estado COBRADA (estado actual: $liveOrderStatus)."
                )
            }

            for ((_, invDoc) in invoiceSnaps) {
                if (invDoc.exists()) {
                    val invStatus = invDoc.getString("status").orEmpty()
                    val collected = invDoc.getDouble("collectedUsd") ?: 0.0
                    if (invStatus != "EMITIDA" || collected > 0.0001) {
                        throw IllegalStateException(
                            "No puedes anular el ticket ${order.ticketCode}: la factura a crédito POS asociada ya tiene abonos o cambió de estado ($invStatus)."
                        )
                    }
                }
            }

            tx.update(
                orderRef,
                mapOf(
                    "status" to PosOrderStatus.ANULADA.code,
                    "voidReason" to cleanReason,
                    "notes" to "Anulado por $actor: $cleanReason".take(300),
                    "updatedAt" to ts
                )
            )

            if (clientSnap != null && clientSnap.exists()) {
                val curBal = clientSnap.getDouble("currentBalanceUsd") ?: 0.0
                val nextBal = PosCalculator.round2((curBal - creditPaidUsd).coerceAtLeast(0.0))
                tx.update(
                    clientSnap.reference,
                    mapOf("currentBalanceUsd" to nextBal, "updatedAt" to ts)
                )
            }

            for ((invId, _) in invoiceSnaps) {
                tx.update(
                    root.collection("client_invoices").document(invId),
                    mapOf(
                        "status" to "ANULADA",
                        "notes" to "Anulada por reverso de ticket POS ${order.ticketCode}".take(300),
                        "updatedAt" to ts
                    )
                )
            }

            for ((ded, snap) in productSnapshots) {
                if (!snap.exists()) continue
                val curr = snap.getDouble("currentStock") ?: 0.0
                val unitCost = snap.getDouble("averageCostUsd") ?: 0.0
                val newStock = curr + ded.baseQty
                tx.update(
                    snap.reference,
                    mapOf("currentStock" to newStock, "updatedAt" to ts)
                )
                val kdxRef = root.collection("kardex").document()
                tx.set(
                    kdxRef,
                    hashMapOf(
                        "userId" to uid,
                        "companyId" to order.companyId,
                        "productId" to ded.productId,
                        "productSku" to ded.sku,
                        "productName" to ded.description.take(160),
                        "movementType" to MovementType.REVERSO_POS.code,
                        "documentRef" to order.ticketCode,
                        "quantity" to ded.baseQty,
                        "unitCostUsd" to unitCost,
                        "resultingStock" to newStock,
                        "notes" to "Anulación POS: $cleanReason".take(240),
                        "actorName" to actor,
                        "createdAt" to ts
                    )
                )
            }
            null
        }.await()
    }
}
