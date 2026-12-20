package com.kalpe.app.data.market

import android.content.Context
import android.util.Log
import com.kalpe.app.data.firebase.FirestoreProvider
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.InvoiceStatus
import com.kalpe.app.data.model.InvoiceWorkflowStage
import com.kalpe.app.data.model.MovementType
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.PurchaseRequest
import com.kalpe.app.data.model.PurchaseStatus
import com.kalpe.app.data.model.PurchaseUrgency
import com.kalpe.app.data.model.Supplier
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val TRADE_REPO_TAG = "MarketTradeRepository"

class MarketTradeRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db: FirebaseFirestore by lazy { FirestoreProvider.get(appContext) }

    private fun requireUid(): String =
        Firebase.auth.currentUser?.uid ?: throw IllegalStateException("Debes iniciar sesión con Google.")

    private fun buyerErpRoot(buyerWorkspaceId: String, isPersonalWorkspace: Boolean, uid: String): DocumentReference =
        if (isPersonalWorkspace || buyerWorkspaceId == uid) {
            db.collection("users").document(uid)
        } else {
            db.collection("workspaces").document(buyerWorkspaceId)
        }

    // -------------------------------------------------------------------------
    // M2: VIP CONNECTIONS (VENDOR SIDE + BUYER REQUEST)
    // -------------------------------------------------------------------------

    fun observeVendorConnections(vendorOwnerUid: String): Flow<List<MarketConnection>> = callbackFlow {
        if (vendorOwnerUid.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("market_connections")
            .whereEqualTo("vendorOwnerUid", vendorOwnerUid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.e(TRADE_REPO_TAG, "observeVendorConnections failed", err)
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.map { MarketConnection.fromDoc(it) }
                    ?.sortedByDescending { it.updatedAtMillis }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun requestVipConnection(connectionId: String): Result<Unit> = runCatchingSafe {
        requireUid()
        db.collection("market_connections").document(connectionId)
            .update(
                mapOf(
                    "status" to MarketConnectionStatus.SOLICITUD_VIP.code,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
    }

    suspend fun updateConnectionByVendor(
        connectionId: String,
        vendorName: String,
        status: MarketConnectionStatus,
        vipDiscountPercent: Double,
        customPrices: Map<String, Double>,
        approvedCreditDays: Int
    ): Result<Unit> = runCatchingSafe {
        requireUid()
        val sanitizedCustom = customPrices.filter { (k, v) -> k.isNotBlank() && v >= 0.0 }
        db.collection("market_connections").document(connectionId)
            .update(
                mapOf(
                    "vendorName" to vendorName.trim().take(120),
                    "status" to status.code,
                    "vipDiscountPercent" to vipDiscountPercent.coerceIn(0.0, 90.0),
                    "customPrices" to sanitizedCustom,
                    "approvedCreditDays" to approvedCreditDays.coerceIn(0, 180),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
    }

    // -------------------------------------------------------------------------
    // M2: BLIND COMPETITIVE RFQs & QUOTES
    // -------------------------------------------------------------------------

    fun observeBuyerRfqs(buyerWorkspaceId: String): Flow<List<MarketRfq>> = callbackFlow {
        if (buyerWorkspaceId.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("market_rfqs")
            .whereEqualTo("buyerWorkspaceId", buyerWorkspaceId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.e(TRADE_REPO_TAG, "observeBuyerRfqs failed", err)
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.map { MarketRfq.fromDoc(it) }
                    ?.sortedByDescending { it.updatedAtMillis }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeVendorInvitedRfqs(vendorOwnerUid: String): Flow<List<MarketRfq>> = callbackFlow {
        if (vendorOwnerUid.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("market_rfqs")
            .whereArrayContains("invitedVendorOwnerUids", vendorOwnerUid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.e(TRADE_REPO_TAG, "observeVendorInvitedRfqs failed", err)
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.map { MarketRfq.fromDoc(it) }
                    ?.sortedByDescending { it.updatedAtMillis }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeOpenMarketRfqs(): Flow<List<MarketRfq>> = callbackFlow {
        val reg = db.collection("market_rfqs")
            .whereEqualTo("isOpenMarket", true)
            .whereEqualTo("status", MarketRfqStatus.ABIERTA.code)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.e(TRADE_REPO_TAG, "observeOpenMarketRfqs failed", err)
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.map { MarketRfq.fromDoc(it) }
                    ?.sortedByDescending { it.updatedAtMillis }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeRfqQuotesForBuyer(rfqId: String): Flow<List<MarketQuote>> = callbackFlow {
        if (rfqId.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("market_rfqs").document(rfqId)
            .collection("quotes")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.e(TRADE_REPO_TAG, "observeRfqQuotesForBuyer failed", err)
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.map { MarketQuote.fromDoc(it) }
                    ?.sortedBy { it.totalUsd }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun fetchMyVendorQuoteForRfq(rfqId: String, vendorId: String): Result<MarketQuote?> = runCatchingSafe {
        requireUid()
        if (rfqId.isBlank() || vendorId.isBlank()) return@runCatchingSafe null
        val snap = db.collection("market_rfqs").document(rfqId)
            .collection("quotes").document(vendorId)
            .get()
            .await()
        if (snap.exists()) MarketQuote.fromDoc(snap) else null
    }

    suspend fun createRfq(
        buyerWorkspaceId: String,
        buyerName: String,
        sourceModule: String,
        linkedSalesOpportunityId: String,
        title: String,
        category: String,
        deliveryZone: String,
        requiredDate: String,
        notes: String,
        items: List<MarketRfqItem>,
        invitedConnections: List<MarketConnection>,
        isOpenMarket: Boolean
    ): Result<String> = runCatchingSafe {
        val uid = requireUid()
        val cleanTitle = title.trim().take(140)
        require(cleanTitle.length >= 2) { "Indica un título para la licitación RFQ." }
        require(items.isNotEmpty()) { "Agrega al menos un ítem a la licitación." }
        require(isOpenMarket || invitedConnections.isNotEmpty()) {
            "Selecciona al menos un proveedor conectado o activa 'Licitación Abierta al Market'."
        }

        val year = SimpleDateFormat("yyyy", Locale.US).format(Date())
        val codeSuffix = (System.currentTimeMillis() % 10000L).toString().padStart(4, '0')
        val rfqCode = "RFQ-$year-$codeSuffix"
        val ts = FieldValue.serverTimestamp()
        val ref = db.collection("market_rfqs").document()
        val payload = hashMapOf<String, Any>(
            "rfqCode" to rfqCode,
            "buyerWorkspaceId" to buyerWorkspaceId,
            "buyerOwnerUid" to uid,
            "buyerName" to buyerName.trim().ifBlank { "Mi Empresa" }.take(120),
            "sourceModule" to if (sourceModule == "VENTAS") "VENTAS" else "COMPRAS",
            "linkedSalesOpportunityId" to linkedSalesOpportunityId.trim().take(128),
            "title" to cleanTitle,
            "category" to category.trim().ifBlank { "Materiales e Insumos" }.take(60),
            "deliveryZone" to deliveryZone.trim().take(120),
            "requiredDate" to requiredDate.trim().take(30),
            "notes" to notes.trim().take(500),
            "items" to items.take(100).map { it.toMap() },
            "invitedVendorIds" to invitedConnections.map { it.vendorId }.distinct().take(30),
            "invitedVendorOwnerUids" to invitedConnections.map { it.vendorOwnerUid }.distinct().take(30),
            "isOpenMarket" to isOpenMarket,
            "status" to MarketRfqStatus.ABIERTA.code,
            "awardedVendorId" to "",
            "createdAt" to ts,
            "updatedAt" to ts
        )
        ref.set(payload).await()
        rfqCode
    }

    suspend fun cancelRfq(rfqId: String): Result<Unit> = runCatchingSafe {
        requireUid()
        db.collection("market_rfqs").document(rfqId)
            .update(
                mapOf(
                    "status" to MarketRfqStatus.CANCELADA.code,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
    }

    suspend fun submitVendorQuote(
        rfq: MarketRfq,
        vendor: MarketVendor,
        items: List<MarketQuoteItem>,
        freightUsd: Double,
        deliveryDays: Int,
        paymentTerms: String,
        validUntil: String,
        notes: String
    ): Result<Unit> = runCatchingSafe {
        val uid = requireUid()
        require(rfq.statusEnum() == MarketRfqStatus.ABIERTA) { "Esta licitación ya no acepta cotizaciones." }
        require(items.isNotEmpty() && items.any { it.unitPriceUsd > 0.0 }) {
            "Ingresa el precio unitario en USD para al menos un ítem."
        }

        var subtotal = 0.0
        var iva = 0.0
        val normalizedItems = items.take(100).map { item ->
            val unit = item.unitPriceUsd.coerceAtLeast(0.0)
            val qty = item.quantity.coerceAtLeast(0.01)
            val netUnit = if (item.includesIva) unit / 1.16 else unit
            val lineSub = round2(netUnit * qty)
            val lineIva = round2(lineSub * 0.16)
            subtotal += lineSub
            iva += lineIva
            item.copy(unitPriceUsd = round2(unit), subtotalUsd = lineSub)
        }
        val cleanFreight = round2(freightUsd.coerceAtLeast(0.0))
        val cleanSub = round2(subtotal)
        val cleanIva = round2(iva)
        val total = round2(cleanSub + cleanIva + cleanFreight)

        val quoteRef = db.collection("market_rfqs").document(rfq.id)
            .collection("quotes").document(vendor.id)
        val existingSnap = quoteRef.get().await()
        val ts = FieldValue.serverTimestamp()
        if (existingSnap.exists()) {
            quoteRef.update(
                mapOf(
                    "vendorName" to vendor.companyName.take(120),
                    "items" to normalizedItems.map { it.toMap() },
                    "subtotalUsd" to cleanSub,
                    "ivaUsd" to cleanIva,
                    "freightUsd" to cleanFreight,
                    "totalUsd" to total,
                    "deliveryDays" to deliveryDays.coerceIn(0, 365),
                    "paymentTerms" to paymentTerms.trim().ifBlank { vendor.paymentTerms }.take(60),
                    "validUntil" to validUntil.trim().take(30),
                    "notes" to notes.trim().take(400),
                    "status" to MarketQuoteStatus.ENVIADA.code,
                    "updatedAt" to ts
                )
            ).await()
        } else {
            quoteRef.set(
                hashMapOf<String, Any>(
                    "rfqId" to rfq.id,
                    "vendorId" to vendor.id,
                    "vendorOwnerUid" to uid,
                    "vendorName" to vendor.companyName.take(120),
                    "items" to normalizedItems.map { it.toMap() },
                    "subtotalUsd" to cleanSub,
                    "ivaUsd" to cleanIva,
                    "freightUsd" to cleanFreight,
                    "totalUsd" to total,
                    "deliveryDays" to deliveryDays.coerceIn(0, 365),
                    "paymentTerms" to paymentTerms.trim().ifBlank { vendor.paymentTerms }.take(60),
                    "validUntil" to validUntil.trim().take(30),
                    "notes" to notes.trim().take(400),
                    "status" to MarketQuoteStatus.ENVIADA.code,
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            ).await()
        }
    }

    /**
     * Awards a winning blind quote on an RFQ, marks competing quotes as NO_SELECCIONADA,
     * optionally creates a local ERP PurchaseRequest for Gerencia approval, and dispatches
     * a federated MarketOrder directly to the winning vendor.
     */
    suspend fun awardRfqAndCreateOrder(
        buyerWorkspaceId: String,
        isPersonalWorkspace: Boolean,
        company: Company?,
        requesterName: String,
        rfq: MarketRfq,
        winningQuote: MarketQuote,
        allQuotes: List<MarketQuote>,
        sendDirectMarketOrder: Boolean
    ): Result<String> = runCatchingSafe {
        val uid = requireUid()
        val ts = FieldValue.serverTimestamp()
        val erpRoot = buyerErpRoot(buyerWorkspaceId, isPersonalWorkspace, uid)

        val batch = db.batch()
        allQuotes.forEach { q ->
            val qRef = db.collection("market_rfqs").document(rfq.id)
                .collection("quotes").document(q.vendorId)
            val nextStatus = if (q.vendorId == winningQuote.vendorId) {
                MarketQuoteStatus.SELECCIONADA.code
            } else {
                MarketQuoteStatus.NO_SELECCIONADA.code
            }
            batch.update(qRef, mapOf("status" to nextStatus, "updatedAt" to ts))
        }

        batch.update(
            db.collection("market_rfqs").document(rfq.id),
            mapOf(
                "status" to MarketRfqStatus.ADJUDICADA.code,
                "awardedVendorId" to winningQuote.vendorId,
                "updatedAt" to ts
            )
        )

        val year = SimpleDateFormat("yyyy", Locale.US).format(Date())
        val suffix = (System.currentTimeMillis() % 10000L).toString().padStart(4, '0')
        var createdPrId = ""
        if (company != null) {
            val prRef = erpRoot.collection("purchase_requests").document()
            createdPrId = prRef.id
            val prCode = "${company.prefixOc.ifBlank { "OC" }}-$year-$suffix"
            val withholdingUsd = if (company.withholdingAgent) {
                round2(winningQuote.ivaUsd * (company.withholdingPercent / 100.0))
            } else 0.0
            val netTotal = round2((winningQuote.subtotalUsd + winningQuote.ivaUsd + winningQuote.freightUsd - withholdingUsd).coerceAtLeast(0.0))
            val erpLines = winningQuote.items.map { qi ->
                ErpLineItem(
                    productId = "",
                    sku = qi.sku,
                    description = qi.description.ifBlank { qi.sku },
                    uom = qi.uom,
                    quantity = qi.quantity,
                    unitCostUsd = qi.unitPriceUsd
                ).toMap()
            }
            val compSummary = allQuotes.joinToString(" | ") { q ->
                "${q.vendorName}: $${String.format(Locale.US, "%.2f", q.totalUsd)} (${q.deliveryDays}d)"
            }.take(480)
            batch.set(
                prRef,
                mapOf(
                    "userId" to uid,
                    "companyId" to company.id,
                    "requestCode" to prCode,
                    "title" to "Adjudicación ${rfq.rfqCode}: ${rfq.title}".take(140),
                    "requesterName" to requesterName.ifBlank { "Compras" }.take(80),
                    "supplierId" to "",
                    "supplierName" to winningQuote.vendorName.take(120),
                    "urgency" to PurchaseUrgency.MEDIA.code,
                    "status" to PurchaseStatus.PENDIENTE.code,
                    "justification" to "Adjudicada en Kálpe Market (${rfq.rfqCode}) • Entrega ${winningQuote.deliveryDays} día(s) • ${winningQuote.paymentTerms}".take(300),
                    "items" to erpLines,
                    "subtotalUsd" to winningQuote.subtotalUsd,
                    "ivaUsd" to winningQuote.ivaUsd,
                    "withholdingUsd" to withholdingUsd,
                    "totalUsd" to netTotal,
                    "aiRecommendation" to "",
                    "aiRecommendedSupplier" to winningQuote.vendorName.take(120),
                    "aiDecisionScore" to 0,
                    "approverNotes" to "",
                    "comparisonNotes" to compSummary,
                    "selectedSupplierReason" to "Ganador RFQ Kálpe Market (${rfq.rfqCode})",
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )
        }

        var createdOrderCode = ""
        if (sendDirectMarketOrder) {
            val orderRef = db.collection("market_orders").document()
            createdOrderCode = "MKT-$year-$suffix"
            val vendorDoc = db.collection("market_vendors").document(winningQuote.vendorId).get().await()
            val vendorWsId = vendorDoc.getString("linkedWorkspaceId").orEmpty()
            batch.set(
                orderRef,
                hashMapOf<String, Any>(
                    "orderCode" to createdOrderCode,
                    "buyerWorkspaceId" to buyerWorkspaceId,
                    "buyerName" to (company?.name ?: rfq.buyerName).ifBlank { "Mi Empresa" }.take(120),
                    "buyerRif" to (company?.rif ?: "").take(30),
                    "buyerPurchaseRequestId" to createdPrId,
                    "vendorId" to winningQuote.vendorId,
                    "vendorOwnerUid" to winningQuote.vendorOwnerUid,
                    "vendorWorkspaceId" to vendorWsId.take(128),
                    "vendorName" to winningQuote.vendorName.take(120),
                    "sourceRfqId" to rfq.id,
                    "items" to winningQuote.items.map { qi ->
                        MarketOrderItem(
                            sku = qi.sku,
                            description = qi.description.ifBlank { qi.sku },
                            uom = qi.uom,
                            qty = qi.quantity,
                            unitPriceUsd = qi.unitPriceUsd,
                            subtotalUsd = qi.subtotalUsd
                        ).toMap()
                    },
                    "subtotalUsd" to winningQuote.subtotalUsd,
                    "ivaUsd" to winningQuote.ivaUsd,
                    "freightUsd" to winningQuote.freightUsd,
                    "totalUsd" to winningQuote.totalUsd,
                    "deliveryAddress" to (company?.fiscalAddress ?: rfq.deliveryZone).take(250),
                    "deliveryMapsUrl" to (company?.mapsUrl ?: "").take(350),
                    "paymentTerms" to winningQuote.paymentTerms.ifBlank { "Contado" }.take(60),
                    "status" to MarketOrderStatus.ENVIADA.code,
                    "vendorInvoiceNumber" to "",
                    "vendorControlNumber" to "",
                    "notes" to "Orden adjudicada desde ${rfq.rfqCode}: ${rfq.title}".take(400),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )
        }

        batch.commit().await()
        if (createdOrderCode.isNotBlank()) {
            "RFQ ${rfq.rfqCode} adjudicada a ${winningQuote.vendorName} • Orden $createdOrderCode enviada."
        } else {
            "RFQ ${rfq.rfqCode} adjudicada a ${winningQuote.vendorName} y enviada a Compras para aprobación."
        }
    }

    // -------------------------------------------------------------------------
    // M3: ERP-TO-ERP ORDERS, FULFILLMENT, KARDEX & CxP BRIDGES
    // -------------------------------------------------------------------------

    fun observeBuyerOrders(buyerWorkspaceId: String): Flow<List<MarketOrder>> = callbackFlow {
        if (buyerWorkspaceId.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("market_orders")
            .whereEqualTo("buyerWorkspaceId", buyerWorkspaceId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.e(TRADE_REPO_TAG, "observeBuyerOrders failed", err)
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.map { MarketOrder.fromDoc(it) }
                    ?.sortedByDescending { it.updatedAtMillis }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeVendorOrders(vendorOwnerUid: String): Flow<List<MarketOrder>> = callbackFlow {
        if (vendorOwnerUid.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("market_orders")
            .whereEqualTo("vendorOwnerUid", vendorOwnerUid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.e(TRADE_REPO_TAG, "observeVendorOrders failed", err)
                    close(err)
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.map { MarketOrder.fromDoc(it) }
                    ?.sortedByDescending { it.updatedAtMillis }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createMarketOrderFromPurchaseRequest(
        buyerWorkspaceId: String,
        company: Company,
        request: PurchaseRequest,
        connection: MarketConnection
    ): Result<String> = runCatchingSafe {
        requireUid()
        val parsed = request.parsedItems()
        require(parsed.isNotEmpty()) { "La orden de compra no contiene ítems." }

        val vendorDoc = db.collection("market_vendors").document(connection.vendorId).get().await()
        val vendorWsId = vendorDoc.getString("linkedWorkspaceId").orEmpty()
        val paymentTerms = vendorDoc.getString("paymentTerms").orEmpty().ifBlank { "Contado" }

        val year = SimpleDateFormat("yyyy", Locale.US).format(Date())
        val suffix = (System.currentTimeMillis() % 10000L).toString().padStart(4, '0')
        val orderCode = "MKT-$year-$suffix"
        val ts = FieldValue.serverTimestamp()
        val ref = db.collection("market_orders").document()
        val payload = hashMapOf<String, Any>(
            "orderCode" to orderCode,
            "buyerWorkspaceId" to buyerWorkspaceId,
            "buyerName" to company.name.ifBlank { company.shortName }.take(120),
            "buyerRif" to company.rif.take(30),
            "buyerPurchaseRequestId" to request.id,
            "vendorId" to connection.vendorId,
            "vendorOwnerUid" to connection.vendorOwnerUid,
            "vendorWorkspaceId" to vendorWsId.take(128),
            "vendorName" to connection.vendorName.ifBlank { request.supplierName }.take(120),
            "sourceRfqId" to "",
            "items" to parsed.take(150).map { line ->
                MarketOrderItem(
                    sku = line.sku.ifBlank { "ITEM" },
                    description = line.description.ifBlank { line.sku },
                    uom = line.uom,
                    qty = line.quantity,
                    unitPriceUsd = line.unitCostUsd,
                    subtotalUsd = round2(line.quantity * line.unitCostUsd)
                ).toMap()
            },
            "subtotalUsd" to round2(request.subtotalUsd),
            "ivaUsd" to round2(request.ivaUsd),
            "freightUsd" to 0.0,
            "totalUsd" to round2(request.subtotalUsd + request.ivaUsd),
            "deliveryAddress" to company.fiscalAddress.take(250),
            "deliveryMapsUrl" to company.mapsUrl.take(350),
            "paymentTerms" to paymentTerms.take(60),
            "status" to MarketOrderStatus.ENVIADA.code,
            "vendorInvoiceNumber" to "",
            "vendorControlNumber" to "",
            "notes" to "Emitida desde ${request.requestCode}: ${request.title}".take(400),
            "createdAt" to ts,
            "updatedAt" to ts
        )
        ref.set(payload).await()
        orderCode
    }

    suspend fun vendorTransitionOrderStatus(
        orderId: String,
        newStatus: MarketOrderStatus,
        vendorInvoiceNumber: String = "",
        vendorControlNumber: String = "",
        notes: String? = null
    ): Result<Unit> = runCatchingSafe {
        requireUid()
        val updates = hashMapOf<String, Any>(
            "status" to newStatus.code,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (vendorInvoiceNumber.isNotBlank()) {
            updates["vendorInvoiceNumber"] = vendorInvoiceNumber.trim().take(40)
        }
        if (vendorControlNumber.isNotBlank()) {
            updates["vendorControlNumber"] = vendorControlNumber.trim().take(40)
        }
        if (notes != null) {
            updates["notes"] = notes.trim().take(400)
        }
        db.collection("market_orders").document(orderId).update(updates).await()
    }

    suspend fun vendorRateBuyerPayment(orderId: String, paidOnTime: Boolean): Result<Unit> = runCatchingSafe {
        requireUid()
        db.collection("market_orders").document(orderId)
            .update(
                mapOf(
                    "vendorRatingPaidOnTime" to paidOnTime,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
    }

    suspend fun buyerCancelOrder(orderId: String, reason: String): Result<Unit> = runCatchingSafe {
        requireUid()
        val updates = hashMapOf<String, Any>(
            "status" to MarketOrderStatus.CANCELADA.code,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (reason.isNotBlank()) {
            updates["notes"] = "Cancelada por comprador: ${reason.trim()}".take(400)
        }
        db.collection("market_orders").document(orderId).update(updates).await()
    }

    /**
     * Buyer confirms physical receipt of a MarketOrder, marks ENTREGADA with delivery rating,
     * posts matching SKUs into ERP Inventory + Kardex (ENTRADA_COMPRA), and optionally creates
     * a VendorInvoice in CxP when the vendor has already issued an invoice number.
     */
    suspend fun buyerConfirmDeliveryAndPostToErp(
        buyerWorkspaceId: String,
        isPersonalWorkspace: Boolean,
        company: Company?,
        actorName: String,
        actorRoleCode: String,
        order: MarketOrder,
        deliveredOnTime: Boolean,
        existingProducts: List<Product>,
        existingSuppliers: List<Supplier>,
        bcvRate: Double,
        postToInventory: Boolean,
        postToCxP: Boolean
    ): Result<String> = runCatchingSafe {
        val uid = requireUid()
        val ts = FieldValue.serverTimestamp()
        val erpRoot = buyerErpRoot(buyerWorkspaceId, isPersonalWorkspace, uid)

        val batch = db.batch()
        batch.update(
            db.collection("market_orders").document(order.id),
            mapOf(
                "status" to MarketOrderStatus.ENTREGADA.code,
                "buyerConfirmedAt" to ts,
                "buyerRatingDeliveredOnTime" to deliveredOnTime,
                "updatedAt" to ts
            )
        )

        var postedKardexCount = 0
        if (postToInventory && company != null) {
            val productsBySku = existingProducts.associateBy { it.sku.trim().uppercase(Locale.ROOT) }
            order.items.forEach { item ->
                val prod = productsBySku[item.sku.trim().uppercase(Locale.ROOT)] ?: return@forEach
                val newStock = round2(prod.currentStock + item.qty)
                batch.update(
                    erpRoot.collection("products").document(prod.id),
                    mapOf("currentStock" to newStock, "updatedAt" to ts)
                )
                val kardexRef = erpRoot.collection("kardex").document()
                batch.set(
                    kardexRef,
                    mapOf(
                        "userId" to uid,
                        "companyId" to company.id,
                        "productId" to prod.id,
                        "productSku" to prod.sku,
                        "productName" to prod.description,
                        "movementType" to MovementType.ENTRADA_COMPRA.code,
                        "documentRef" to order.orderCode,
                        "quantity" to item.qty,
                        "unitCostUsd" to item.unitPriceUsd,
                        "resultingStock" to newStock,
                        "notes" to "Recepción Kálpe Market de ${order.vendorName}".take(200),
                        "actorName" to actorName.ifBlank { "Almacén" }.take(80),
                        "createdAt" to ts
                    )
                )
                postedKardexCount++
            }
        }

        var createdInvoice = false
        if (postToCxP && company != null) {
            val invRef = erpRoot.collection("vendor_invoices").document()
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val matchedSup = existingSuppliers.firstOrNull {
                it.name.equals(order.vendorName, ignoreCase = true)
            }
            val withholdingPct = if (company.withholdingAgent && company.withholdingPercent in setOf(0, 75, 100)) {
                company.withholdingPercent
            } else 0
            val withholdingUsd = round2(order.ivaUsd * (withholdingPct / 100.0))
            val netPayable = round2((order.subtotalUsd + order.ivaUsd + order.freightUsd - withholdingUsd).coerceAtLeast(0.01))
            batch.set(
                invRef,
                mapOf(
                    "userId" to uid,
                    "companyId" to company.id,
                    "purchaseRequestId" to order.buyerPurchaseRequestId,
                    "purchaseRequestCode" to order.orderCode,
                    "supplierId" to (matchedSup?.id ?: ""),
                    "supplierName" to order.vendorName.take(120),
                    "supplierRif" to (matchedSup?.rif ?: "J-000000000").take(30),
                    "invoiceNumber" to order.vendorInvoiceNumber.ifBlank { "PEND-${order.orderCode}" }.take(40),
                    "controlNumber" to order.vendorControlNumber.ifBlank { "00-PEND" }.take(40),
                    "issueDate" to today,
                    "dueDate" to today,
                    "subtotalUsd" to round2(order.subtotalUsd + order.freightUsd),
                    "ivaUsd" to round2(order.ivaUsd),
                    "withholdingPercent" to withholdingPct,
                    "withholdingUsd" to withholdingUsd,
                    "withholdingVoucherNo" to "",
                    "netPayableUsd" to netPayable,
                    "paidUsd" to 0.0,
                    "bcvRate" to bcvRate.coerceAtLeast(1.0),
                    "status" to InvoiceStatus.PENDIENTE.code,
                    "workflowStage" to InvoiceWorkflowStage.CARGADA_COMPRAS.code,
                    "lastPaymentRef" to "",
                    "notes" to "Generada automáticamente desde Orden Kálpe Market ${order.orderCode}".take(250),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )
            createdInvoice = true
        }

        if (company != null) {
            val auditRef = erpRoot.collection("audit_logs").document()
            val safeRole = actorRoleCode.takeIf {
                it in setOf("GERENCIA", "ADMINISTRACION", "COMPRAS", "ALMACEN", "OPERACIONES", "RRHH", "VENTAS", "RECEPCION")
            } ?: "GERENCIA"
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "companyId" to company.id,
                    "module" to "KALPE_MARKET",
                    "action" to "RECEPCION_ORDEN_B2B",
                    "documentRef" to order.orderCode,
                    "summary" to "Recepción confirmada de ${order.orderCode} (${order.vendorName}) • Kardex: $postedKardexCount SKU(s)".take(235),
                    "actorName" to actorName.ifBlank { "Usuario" }.take(80),
                    "actorRole" to safeRole,
                    "createdAt" to ts
                )
            )
        }

        batch.commit().await()
        buildString {
            append("Orden ${order.orderCode} confirmada como ENTREGADA.")
            if (postedKardexCount > 0) append(" Ingresados $postedKardexCount SKU(s) a Inventario/Kardex.")
            if (createdInvoice) append(" Factura cargada en Cuentas por Pagar.")
        }
    }

    suspend fun buyerCreateCxPInvoiceFromOrder(
        buyerWorkspaceId: String,
        isPersonalWorkspace: Boolean,
        company: Company,
        order: MarketOrder,
        existingSuppliers: List<Supplier>,
        bcvRate: Double
    ): Result<String> = runCatchingSafe {
        val uid = requireUid()
        val erpRoot = buyerErpRoot(buyerWorkspaceId, isPersonalWorkspace, uid)
        val ts = FieldValue.serverTimestamp()
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val matchedSup = existingSuppliers.firstOrNull {
            it.name.equals(order.vendorName, ignoreCase = true)
        }
        val withholdingPct = if (company.withholdingAgent && company.withholdingPercent in setOf(0, 75, 100)) {
            company.withholdingPercent
        } else 0
        val withholdingUsd = round2(order.ivaUsd * (withholdingPct / 100.0))
        val netPayable = round2((order.subtotalUsd + order.ivaUsd + order.freightUsd - withholdingUsd).coerceAtLeast(0.01))
        val invNum = order.vendorInvoiceNumber.ifBlank { "FAC-${order.orderCode}" }.take(40)
        erpRoot.collection("vendor_invoices").document().set(
            mapOf(
                "userId" to uid,
                "companyId" to company.id,
                "purchaseRequestId" to order.buyerPurchaseRequestId,
                "purchaseRequestCode" to order.orderCode,
                "supplierId" to (matchedSup?.id ?: ""),
                "supplierName" to order.vendorName.take(120),
                "supplierRif" to (matchedSup?.rif ?: "J-000000000").take(30),
                "invoiceNumber" to invNum,
                "controlNumber" to order.vendorControlNumber.ifBlank { "00-MKT" }.take(40),
                "issueDate" to today,
                "dueDate" to today,
                "subtotalUsd" to round2(order.subtotalUsd + order.freightUsd),
                "ivaUsd" to round2(order.ivaUsd),
                "withholdingPercent" to withholdingPct,
                "withholdingUsd" to withholdingUsd,
                "withholdingVoucherNo" to "",
                "netPayableUsd" to netPayable,
                "paidUsd" to 0.0,
                "bcvRate" to bcvRate.coerceAtLeast(1.0),
                "status" to InvoiceStatus.PENDIENTE.code,
                "workflowStage" to InvoiceWorkflowStage.CARGADA_COMPRAS.code,
                "lastPaymentRef" to "",
                "notes" to "Factura B2B Kálpe Market ${order.orderCode}".take(250),
                "createdAt" to ts,
                "updatedAt" to ts
            )
        ).await()
        "Factura $invNum registrada en Cuentas por Pagar."
    }

    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0

    private suspend inline fun <T> runCatchingSafe(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseFirestoreException) {
        Log.e(TRADE_REPO_TAG, "Firestore error: ${e.code} - ${e.message}", e)
        Result.failure(IllegalStateException(e.localizedMessage ?: "Error de permisos o red en Kálpe Market."))
    } catch (e: Exception) {
        Log.e(TRADE_REPO_TAG, "Unexpected error: ${e.message}", e)
        Result.failure(e)
    }
}
