package com.kalpe.app.data.repository

import android.content.Context
import com.kalpe.app.R
import com.kalpe.app.data.firebase.OperationType
import com.kalpe.app.data.firebase.handleFirestoreError
import com.kalpe.app.data.model.AccountingEntryType
import com.kalpe.app.data.model.AuditLogEntry
import com.kalpe.app.data.model.ClientInvoice
import com.kalpe.app.data.model.ClientInvoiceStatus
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.ErpUserRole
import com.kalpe.app.data.model.InvoiceStatus
import com.kalpe.app.data.model.PaymentInstrument
import com.kalpe.app.data.model.VendorInvoice
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

@OptIn(ExperimentalCoroutinesApi::class)
class FinanceAuditRepository private constructor(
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
            val stream = workspaceSession.resolveRoot(db, uid, wsId).collection(subcollection).snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        runCatching { doc.toObject(clazz) }.getOrNull()
                    }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (error is Exception) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    throw error
                }
            emitAll(stream)
        }
    }.flowOn(Dispatchers.IO)

    fun observeVendorInvoices(): Flow<List<VendorInvoice>> =
        observeSubcollection("vendor_invoices", VendorInvoice::class.java)

    fun observeClientInvoices(): Flow<List<ClientInvoice>> =
        observeSubcollection("client_invoices", ClientInvoice::class.java)

    fun observeAuditLogs(pageSize: Long = 40L): Flow<List<AuditLogEntry>> =
        workspaceSession.activeWorkspaceId.flatMapLatest { wsId ->
            flow {
                val uid = requireUserId()
                val path = "${workspaceSession.resolvePathPrefix(uid, wsId)}/audit_logs"
                val stream = workspaceSession.resolveRoot(db, uid, wsId)
                    .collection("audit_logs")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(pageSize)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.documents.mapNotNull { doc ->
                            runCatching { doc.toObject(AuditLogEntry::class.java) }.getOrNull()
                        }
                    }
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (fsError == null && error is CancellationException) throw error
                        if (error is Exception) {
                            handleFirestoreError(error, OperationType.LIST, path)
                        }
                        throw error
                    }
                emitAll(stream)
            }
        }.flowOn(Dispatchers.IO)

    // Vendor invoices and audit logs are recorded strictly from real operations (no fake sample data).

    suspend fun createVendorInvoice(
        company: Company,
        purchaseRequestId: String,
        purchaseRequestCode: String,
        supplierId: String,
        supplierName: String,
        supplierRif: String,
        invoiceNumber: String,
        controlNumber: String,
        issueDate: String,
        dueDate: String,
        subtotalUsd: Double,
        applyIva: Boolean,
        withholdingPercentOverride: Int?,
        bcvRate: Double,
        notes: String,
        existingInvoiceCount: Int,
        actorName: String,
        actorRole: String,
        editableLineItems: List<com.kalpe.app.data.model.ErpLineItem> = emptyList()
    ): Result<String> = runCatching {
        val uid = requireUserId()
        val cleanInvoice = invoiceNumber.trim().uppercase(Locale.ROOT)
        val cleanSupplier = supplierName.trim()
        require(cleanInvoice.length >= 2) { "Ingresa un N° de Factura válido." }
        require(cleanSupplier.length >= 2) { "Selecciona o ingresa el proveedor." }
        require(subtotalUsd > 0.0) { "La base imponible debe ser mayor a 0." }

        val ivaUsd = if (applyIva) round2(subtotalUsd * 0.16) else 0.0
        val effectiveWithholdingPct = when {
            withholdingPercentOverride != null && withholdingPercentOverride in listOf(0, 75, 100) -> withholdingPercentOverride
            company.withholdingAgent -> company.withholdingPercent.takeIf { it in listOf(0, 75, 100) } ?: 75
            else -> 0
        }
        val withholdingUsd = if (ivaUsd > 0.0 && effectiveWithholdingPct > 0) {
            round2(ivaUsd * (effectiveWithholdingPct / 100.0))
        } else 0.0

        val netPayableUsd = round2((subtotalUsd + ivaUsd - withholdingUsd).coerceAtLeast(0.0))
        val ym = issueDate.replace("-", "").take(6).takeIf { it.length == 6 }
            ?: SimpleDateFormat("yyyyMM", Locale.US).format(Date())
        val voucherNo = if (withholdingUsd > 0.0) {
            String.format(Locale.US, "%s%08d", ym, existingInvoiceCount + 1)
        } else ""

        val root = userRoot(uid)
        val now = FieldValue.serverTimestamp()
        val invRef = root.collection("vendor_invoices").document()
        val auditRef = root.collection("audit_logs").document()

        val payload = mutableMapOf<String, Any>(
            "userId" to uid,
            "companyId" to company.id,
            "purchaseRequestId" to purchaseRequestId.take(128),
            "purchaseRequestCode" to purchaseRequestCode.trim().take(40),
            "supplierId" to supplierId.take(128),
            "supplierName" to cleanSupplier.take(120),
            "supplierRif" to supplierRif.trim().uppercase(Locale.ROOT).take(30),
            "invoiceNumber" to cleanInvoice.take(40),
            "controlNumber" to controlNumber.trim().take(40),
            "issueDate" to issueDate.trim().take(30).ifBlank { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) },
            "dueDate" to dueDate.trim().take(30).ifBlank { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) },
            "subtotalUsd" to round2(subtotalUsd),
            "ivaUsd" to ivaUsd,
            "withholdingPercent" to effectiveWithholdingPct,
            "withholdingUsd" to withholdingUsd,
            "withholdingVoucherNo" to voucherNo.take(40),
            "netPayableUsd" to netPayableUsd,
            "paidUsd" to 0.0,
            "bcvRate" to bcvRate.coerceAtLeast(1.0),
            "status" to InvoiceStatus.PENDIENTE.code,
            "workflowStage" to com.kalpe.app.data.model.InvoiceWorkflowStage.CARGADA_COMPRAS.code,
            "paymentProofRef" to "",
            "paymentBsAmount" to round2(netPayableUsd * bcvRate.coerceAtLeast(1.0)),
            "retencionSentAt" to "",
            "sentToEmails" to emptyList<String>(),
            "editableLineItems" to editableLineItems.take(100).map { it.toMap() },
            "lastPaymentRef" to "",
            "notes" to notes.trim().take(300),
            "createdAt" to now,
            "updatedAt" to now
        )

        val batch = db.batch()
        batch.set(invRef, payload)

        val summary = buildString {
            append("Registrada factura $cleanInvoice de $cleanSupplier por neto $${String.format(Locale.US, "%.2f", netPayableUsd)}")
            if (voucherNo.isNotBlank()) {
                append(" (Comprobante SENIAT $voucherNo: -$${String.format(Locale.US, "%.2f", withholdingUsd)})")
            }
        }
        batch.set(
            auditRef,
            mapOf(
                "userId" to uid,
                "companyId" to company.id,
                "module" to "CXP_FISCAL",
                "action" to "REGISTRO_FACTURA",
                "documentRef" to cleanInvoice.take(60),
                "summary" to summary.take(240),
                "actorName" to actorName.take(100).ifBlank { "Administrador" },
                "actorRole" to sanitizeActorRoleCode(actorRole),
                "createdAt" to now
            )
        )
        batch.commit().await()
        voucherNo.ifBlank { cleanInvoice }
    }

    suspend fun submitPaymentRequestToAdmin(
        invoice: VendorInvoice,
        paymentBsAmount: Double,
        notes: String,
        actorName: String,
        actorRole: String
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        val root = userRoot(uid)
        val now = FieldValue.serverTimestamp()
        val batch = db.batch()
        batch.update(
            root.collection("vendor_invoices").document(invoice.id),
            mapOf(
                "workflowStage" to com.kalpe.app.data.model.InvoiceWorkflowStage.SOLICITUD_PAGO_ADMIN.code,
                "paymentBsAmount" to round2(paymentBsAmount.coerceAtLeast(0.0)),
                "notes" to notes.trim().ifBlank { invoice.notes }.take(300),
                "updatedAt" to now
            )
        )
        batch.set(
            root.collection("audit_logs").document(),
            mapOf(
                "userId" to uid,
                "companyId" to invoice.companyId,
                "module" to "CXP_FISCAL",
                "action" to "SOLICITUD_PAGO_GERENCIA",
                "documentRef" to invoice.invoiceNumber.take(60),
                "summary" to "Admin generó solicitud de pago a Gerencia por ${invoice.invoiceNumber} (${invoice.supplierName}): Bs. ${String.format(Locale.US, "%.2f", paymentBsAmount)}".take(240),
                "actorName" to actorName.take(100).ifBlank { "Administración" },
                "actorRole" to sanitizeActorRoleCode(actorRole),
                "createdAt" to now
            )
        )
        batch.commit().await()
    }

    suspend fun registerInvoicePayment(
        invoice: VendorInvoice,
        amountUsd: Double,
        paymentMethod: String,
        reference: String,
        notes: String,
        actorName: String,
        actorRole: String,
        paymentProofRef: String = reference,
        paymentBsAmount: Double = amountUsd * invoice.bcvRate
    ): Result<InvoiceStatus> = runCatching {
        val uid = requireUserId()
        require(invoice.statusEnum() != InvoiceStatus.ANULADA) { "No se pueden registrar pagos sobre una factura anulada." }
        require(invoice.statusEnum() != InvoiceStatus.PAGADA) { "Esta factura ya está pagada en su totalidad." }
        val remaining = invoice.remainingUsd()
        require(amountUsd > 0.0 && amountUsd <= remaining + 0.01) {
            "El monto debe ser mayor a $0 y no exceder el saldo pendiente ($${String.format(Locale.US, "%.2f", remaining)})."
        }

        val newPaid = round2((invoice.paidUsd + amountUsd).coerceAtMost(invoice.netPayableUsd))
        val newStatus = if (invoice.netPayableUsd - newPaid <= 0.01) {
            InvoiceStatus.PAGADA
        } else {
            InvoiceStatus.ABONADA
        }
        val refSummary = buildString {
            append(paymentMethod.trim().ifBlank { "Pago" })
            if (reference.isNotBlank()) append(" #${reference.trim()}")
            append(" ($${String.format(Locale.US, "%.2f", amountUsd)})")
        }.take(120)

        val root = userRoot(uid)
        val now = FieldValue.serverTimestamp()
        val invRef = root.collection("vendor_invoices").document(invoice.id)
        val auditRef = root.collection("audit_logs").document()

        val batch = db.batch()
        batch.update(
            invRef,
            mapOf(
                "paidUsd" to newPaid,
                "status" to newStatus.code,
                "workflowStage" to if (newStatus == InvoiceStatus.PAGADA) {
                    com.kalpe.app.data.model.InvoiceWorkflowStage.PAGADA_GERENCIA.code
                } else {
                    com.kalpe.app.data.model.InvoiceWorkflowStage.SOLICITUD_PAGO_ADMIN.code
                },
                "paymentProofRef" to paymentProofRef.trim().take(120),
                "paymentBsAmount" to round2(paymentBsAmount.coerceAtLeast(0.0)),
                "lastPaymentRef" to refSummary,
                "notes" to (if (notes.isNotBlank()) notes.trim() else invoice.notes).take(300),
                "updatedAt" to now
            )
        )
        batch.set(
            auditRef,
            mapOf(
                "userId" to uid,
                "companyId" to invoice.companyId,
                "module" to "CXP_FISCAL",
                "action" to if (newStatus == InvoiceStatus.PAGADA) "PAGO_TOTAL_CXP" else "ABONO_CXP",
                "documentRef" to invoice.invoiceNumber.take(60),
                "summary" to "Gerencia registró ${if (newStatus == InvoiceStatus.PAGADA) "pago y comprobante" else "abono"} en ${invoice.invoiceNumber} (${invoice.supplierName}): $refSummary".take(240),
                "actorName" to actorName.take(100).ifBlank { "Gerencia" },
                "actorRole" to sanitizeActorRoleCode(actorRole),
                "createdAt" to now
            )
        )
        val accId = com.kalpe.app.data.util.SafeDeletionPolicy.vendorPaymentAccountingId(
            invoiceId = invoice.id,
            amountUsd = amountUsd,
            paymentRef = reference.ifBlank { paymentProofRef }
        )
        val entryDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val normalizedMethod = normalizeAccountingPaymentMethod(paymentMethod)
        batch.set(
            root.collection("accounting_entries").document(accId),
            mapOf(
                "userId" to uid,
                "companyId" to invoice.companyId,
                "entryDate" to entryDate,
                "entryType" to "EGRESO",
                "category" to "Compras y Proveedores",
                "concept" to "Pago factura ${invoice.invoiceNumber} — ${invoice.supplierName}".take(200),
                "documentRef" to invoice.invoiceNumber.take(60),
                "paymentMethod" to normalizedMethod,
                "amountUsd" to round2(amountUsd),
                "bcvRate" to invoice.bcvRate.coerceAtLeast(1.0),
                "linkedServiceId" to invoice.id.take(128),
                "notes" to "Asiento automático desde Cuentas por Pagar • $refSummary".take(300),
                "createdAt" to now,
                "updatedAt" to now
            )
        )
        batch.commit().await()
        newStatus
    }

    suspend fun markRetencionAndEmailSent(
        invoice: VendorInvoice,
        voucherNo: String,
        sentToEmails: List<String>,
        actorName: String,
        actorRole: String
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        val root = userRoot(uid)
        val now = FieldValue.serverTimestamp()
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val cleanEmails = sentToEmails.map { it.trim() }.filter { it.contains("@") }.distinct().take(10)
        val batch = db.batch()
        batch.update(
            root.collection("vendor_invoices").document(invoice.id),
            mapOf(
                "withholdingVoucherNo" to voucherNo.trim().take(40),
                "workflowStage" to com.kalpe.app.data.model.InvoiceWorkflowStage.RETENCION_ENVIADA.code,
                "retencionSentAt" to stamp,
                "sentToEmails" to cleanEmails,
                "updatedAt" to now
            )
        )
        batch.set(
            root.collection("audit_logs").document(),
            mapOf(
                "userId" to uid,
                "companyId" to invoice.companyId,
                "module" to "CXP_FISCAL",
                "action" to "RETENCION_Y_CORREO_ENVIADO",
                "documentRef" to (voucherNo.ifBlank { invoice.invoiceNumber }).take(60),
                "summary" to "Enviado comprobante de pago${if (voucherNo.isNotBlank()) " y Retención SENIAT $voucherNo" else ""} a ${cleanEmails.joinToString(", ").ifBlank { invoice.supplierName }}".take(240),
                "actorName" to actorName.take(100).ifBlank { "Administración" },
                "actorRole" to sanitizeActorRoleCode(actorRole),
                "createdAt" to now
            )
        )
        batch.commit().await()
    }

    suspend fun registerInvoiceRefund(
        invoice: VendorInvoice,
        refundUsd: Double,
        refundRef: String,
        refundReason: String,
        actorName: String,
        actorRole: String
    ): Result<Double> = runCatching {
        val uid = requireUserId()
        require(refundUsd > 0.0) { "El monto del reintegro debe ser mayor a $0." }
        val cleanReason = refundReason.trim().take(240)
        require(cleanReason.length >= 2) { "Indica el motivo del reintegro." }

        val accumulatedRefund = round2(invoice.refundUsd + refundUsd)
        val cleanRef = refundRef.trim().ifBlank { "REINT-${System.currentTimeMillis() % 10000}" }.take(120)
        val updatedNotes = buildString {
            if (invoice.notes.isNotBlank()) {
                append(invoice.notes.trim())
                append(" • ")
            }
            append("Reintegro $${String.format(Locale.US, "%.2f", refundUsd)} (#$cleanRef): $cleanReason")
        }.take(300)

        val root = userRoot(uid)
        val now = FieldValue.serverTimestamp()
        val invRef = root.collection("vendor_invoices").document(invoice.id)
        val auditRef = root.collection("audit_logs").document()

        val batch = db.batch()
        batch.update(
            invRef,
            mapOf(
                "refundUsd" to accumulatedRefund,
                "refundRef" to cleanRef,
                "refundReason" to cleanReason,
                "notes" to updatedNotes,
                "updatedAt" to now
            )
        )
        batch.set(
            auditRef,
            mapOf(
                "userId" to uid,
                "companyId" to invoice.companyId,
                "module" to "CXP_FISCAL",
                "action" to "REINTEGRO_CXP",
                "documentRef" to invoice.invoiceNumber.take(60),
                "summary" to "Reintegro de $${String.format(Locale.US, "%.2f", refundUsd)} en factura ${invoice.invoiceNumber} (${invoice.supplierName}) Ref: $cleanRef — $cleanReason".take(240),
                "actorName" to actorName.take(100).ifBlank { "Administrador" },
                "actorRole" to sanitizeActorRoleCode(actorRole),
                "createdAt" to now
            )
        )
        val refundAccId = com.kalpe.app.data.util.SafeDeletionPolicy.vendorRefundAccountingId(
            invoiceId = invoice.id,
            refundUsd = refundUsd,
            refundRef = cleanRef
        )
        val refundEntryDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        batch.set(
            root.collection("accounting_entries").document(refundAccId),
            mapOf(
                "userId" to uid,
                "companyId" to invoice.companyId,
                "entryDate" to refundEntryDate,
                "entryType" to "INGRESO",
                "category" to "Reintegro Proveedor",
                "concept" to "Reintegro factura ${invoice.invoiceNumber} — ${invoice.supplierName}".take(200),
                "documentRef" to cleanRef.take(60),
                "paymentMethod" to "TRANSFERENCIA_BS",
                "amountUsd" to round2(refundUsd),
                "bcvRate" to invoice.bcvRate.coerceAtLeast(1.0),
                "linkedServiceId" to invoice.id.take(128),
                "notes" to "Asiento automático de reintegro • $cleanReason".take(300),
                "createdAt" to now,
                "updatedAt" to now
            )
        )
        batch.commit().await()
        accumulatedRefund
    }

    suspend fun voidVendorInvoice(
        invoice: VendorInvoice,
        reason: String,
        actorName: String,
        actorRole: String
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        require(invoice.statusEnum() != InvoiceStatus.ANULADA) { "La factura ${invoice.invoiceNumber} ya está anulada." }
        val cleanReason = reason.trim().take(240)
        require(cleanReason.length >= 3) { "Indica el motivo de la anulación (mínimo 3 caracteres)." }

        val root = userRoot(uid)
        val now = FieldValue.serverTimestamp()
        val updatedNotes = buildString {
            if (invoice.notes.isNotBlank()) append(invoice.notes.trim()).append(" • ")
            append("ANULADA: $cleanReason")
        }.take(300)

        val batch = db.batch()
        batch.update(
            root.collection("vendor_invoices").document(invoice.id),
            mapOf(
                "status" to InvoiceStatus.ANULADA.code,
                "workflowStage" to com.kalpe.app.data.model.InvoiceWorkflowStage.ANULADA.code,
                "voidReason" to cleanReason,
                "notes" to updatedNotes,
                "updatedAt" to now
            )
        )
        batch.set(
            root.collection("audit_logs").document(),
            mapOf(
                "userId" to uid,
                "companyId" to invoice.companyId,
                "module" to "CXP_FISCAL",
                "action" to "ANULACION",
                "documentRef" to invoice.invoiceNumber.take(60),
                "summary" to "Anulada factura ${invoice.invoiceNumber} (${invoice.supplierName}): $cleanReason".take(240),
                "actorName" to actorName.take(100).ifBlank { "Administración" },
                "actorRole" to sanitizeActorRoleCode(actorRole),
                "createdAt" to now
            )
        )
        if (invoice.paidUsd > 0.0) {
            val revId = com.kalpe.app.data.util.SafeDeletionPolicy.vendorVoidReversalAccountingId(invoice.id)
            val revDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            batch.set(
                root.collection("accounting_entries").document(revId),
                mapOf(
                    "userId" to uid,
                    "companyId" to invoice.companyId,
                    "entryDate" to revDate,
                    "entryType" to "INGRESO",
                    "category" to "Reverso Anulación",
                    "concept" to "Reverso por anulación factura ${invoice.invoiceNumber} — ${invoice.supplierName}".take(200),
                    "documentRef" to invoice.invoiceNumber.take(60),
                    "paymentMethod" to "TRANSFERENCIA_BS",
                    "amountUsd" to round2(invoice.paidUsd),
                    "bcvRate" to invoice.bcvRate.coerceAtLeast(1.0),
                    "linkedServiceId" to invoice.id.take(128),
                    "notes" to "Reverso contable automático: $cleanReason".take(300),
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
        }
        batch.commit().await()
    }

    private fun normalizeAccountingPaymentMethod(raw: String): String {
        val up = raw.trim().uppercase(Locale.ROOT)
        return when {
            up.contains("ZELLE") -> "ZELLE"
            up.contains("EFECTIVO") && up.contains("BS") -> "EFECTIVO_BS"
            up.contains("EFECTIVO") || up.contains("CASH") -> "EFECTIVO_USD"
            up.contains("PAGO") && up.contains("MOVIL") -> "PAGO_MOVIL"
            up.contains("BINANCE") || up.contains("USDT") -> "BINANCE_USDT"
            else -> "TRANSFERENCIA_BS"
        }
    }

    suspend fun deleteVendorInvoice(invoice: VendorInvoice): Result<Unit> = runCatching {
        val uid = requireUserId()
        require(invoice.statusEnum() == InvoiceStatus.PENDIENTE && invoice.paidUsd == 0.0) {
            "Solo se pueden eliminar facturas pendientes sin abonos registrados."
        }
        userRoot(uid).collection("vendor_invoices").document(invoice.id).delete().await()
    }

    suspend fun createClientInvoice(
        company: Company,
        salesOpportunityId: String,
        salesProposalCode: String,
        clientName: String,
        clientRif: String,
        issueDate: String,
        dueDate: String,
        items: List<ErpLineItem>,
        subtotalOverrideUsd: Double? = null,
        applyIva: Boolean = true,
        bcvRate: Double,
        notes: String,
        existingInvoiceCount: Int,
        actorName: String,
        actorRole: String
    ): Result<String> = runCatching {
        val uid = requireUserId()
        val cleanClient = clientName.trim().take(120)
        require(cleanClient.length >= 2) { "Indica el nombre o razón social del cliente." }
        val computedSub = when {
            subtotalOverrideUsd != null && subtotalOverrideUsd > 0.0 -> round2(subtotalOverrideUsd)
            items.isNotEmpty() -> round2(items.sumOf { it.lineTotalWithDepreciationUsd() })
            else -> 0.0
        }
        require(computedSub > 0.0) { "La base imponible debe ser mayor a $0." }

        val ivaPercent = if (applyIva) 16 else 0
        val ivaUsd = if (applyIva) round2(computedSub * 0.16) else 0.0
        val totalUsd = round2(computedSub + ivaUsd)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val codePrefix = company.shortName.filter { it.isLetterOrDigit() }.take(3).uppercase(Locale.ROOT).ifBlank { "ERP" }
        val invoiceNumber = String.format(Locale.US, "FACT-%s-%04d", codePrefix, existingInvoiceCount + 1)
        val controlNumber = String.format(Locale.US, "CTRL-%06d", existingInvoiceCount + 1)

        val root = userRoot(uid)
        val now = FieldValue.serverTimestamp()
        val invRef = root.collection("client_invoices").document()
        val auditRef = root.collection("audit_logs").document()

        val payload = mapOf<String, Any>(
            "userId" to uid,
            "companyId" to company.id,
            "invoiceNumber" to invoiceNumber,
            "controlNumber" to controlNumber,
            "salesOpportunityId" to salesOpportunityId.trim().take(128),
            "salesProposalCode" to salesProposalCode.trim().take(40),
            "clientName" to cleanClient,
            "clientRif" to clientRif.trim().uppercase(Locale.ROOT).take(30),
            "issueDate" to issueDate.trim().take(30).ifBlank { today },
            "dueDate" to dueDate.trim().take(30).ifBlank { today },
            "items" to items.take(200).map { it.toMap() },
            "subtotalUsd" to computedSub,
            "ivaPercent" to ivaPercent,
            "ivaUsd" to ivaUsd,
            "totalUsd" to totalUsd,
            "collectedUsd" to 0.0,
            "bcvRate" to bcvRate.coerceAtLeast(1.0),
            "status" to ClientInvoiceStatus.EMITIDA.code,
            "paymentMethod" to "",
            "paymentRef" to "",
            "notes" to notes.trim().take(300),
            "createdAt" to now,
            "updatedAt" to now
        )

        val batch = db.batch()
        batch.set(invRef, payload)
        batch.set(
            auditRef,
            mapOf(
                "userId" to uid,
                "companyId" to company.id,
                "module" to "FACTURACION",
                "action" to "EMISION_FACTURA_CLIENTE",
                "documentRef" to invoiceNumber,
                "summary" to "Emitida $invoiceNumber a $cleanClient por $${String.format(Locale.US, "%.2f", totalUsd)}${if (salesProposalCode.isNotBlank()) " (Prop. $salesProposalCode)" else ""}".take(240),
                "actorName" to actorName.take(100).ifBlank { "Administración" },
                "actorRole" to sanitizeActorRoleCode(actorRole),
                "createdAt" to now
            )
        )
        batch.commit().await()
        invoiceNumber
    }

    suspend fun registerClientInvoiceCollection(
        invoice: ClientInvoice,
        amountUsd: Double,
        paymentMethod: PaymentInstrument,
        paymentRef: String,
        notes: String,
        bcvRate: Double,
        actorName: String,
        actorRole: String
    ): Result<ClientInvoiceStatus> = runCatching {
        val uid = requireUserId()
        require(invoice.statusEnum() != ClientInvoiceStatus.ANULADA) { "Esta factura está anulada." }
        require(invoice.statusEnum() != ClientInvoiceStatus.COBRADA) { "Esta factura ya fue cobrada en su totalidad." }
        val remaining = invoice.remainingUsd()
        require(amountUsd > 0.0 && amountUsd <= remaining + 0.01) {
            "El monto debe ser mayor a $0 y no exceder el saldo ($${String.format(Locale.US, "%.2f", remaining)})."
        }

        val newCollected = round2((invoice.collectedUsd + amountUsd).coerceAtMost(invoice.totalUsd))
        val newStatus = if (invoice.totalUsd - newCollected <= 0.01) {
            ClientInvoiceStatus.COBRADA
        } else {
            ClientInvoiceStatus.ABONADA
        }
        val cleanRef = paymentRef.trim().take(120)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val root = userRoot(uid)
        val now = FieldValue.serverTimestamp()

        val batch = db.batch()
        batch.update(
            root.collection("client_invoices").document(invoice.id),
            mapOf(
                "collectedUsd" to newCollected,
                "status" to newStatus.code,
                "paymentMethod" to paymentMethod.code,
                "paymentRef" to cleanRef,
                "notes" to (if (notes.isNotBlank()) notes.trim() else invoice.notes).take(300),
                "updatedAt" to now
            )
        )
        // Automatically record INGRESO in Accounting Ledger
        batch.set(
            root.collection("accounting_entries").document(),
            mapOf(
                "userId" to uid,
                "companyId" to invoice.companyId,
                "entryDate" to today,
                "entryType" to AccountingEntryType.INGRESO.code,
                "category" to "Facturación a Clientes",
                "concept" to "Cobro ${invoice.invoiceNumber} — ${invoice.clientName}".take(200),
                "documentRef" to invoice.invoiceNumber.take(60),
                "paymentMethod" to paymentMethod.code,
                "amountUsd" to round2(amountUsd),
                "bcvRate" to bcvRate.coerceAtLeast(1.0),
                "linkedServiceId" to invoice.salesOpportunityId.take(128),
                "notes" to cleanRef.ifBlank { notes.trim() }.take(300),
                "createdAt" to now,
                "updatedAt" to now
            )
        )
        batch.set(
            root.collection("audit_logs").document(),
            mapOf(
                "userId" to uid,
                "companyId" to invoice.companyId,
                "module" to "FACTURACION",
                "action" to if (newStatus == ClientInvoiceStatus.COBRADA) "COBRO_TOTAL_FACTURA" else "ABONO_FACTURA_CLIENTE",
                "documentRef" to invoice.invoiceNumber.take(60),
                "summary" to "Registrado cobro de $${String.format(Locale.US, "%.2f", amountUsd)} en ${invoice.invoiceNumber} (${invoice.clientName}) • ${paymentMethod.label}".take(240),
                "actorName" to actorName.take(100).ifBlank { "Administración" },
                "actorRole" to sanitizeActorRoleCode(actorRole),
                "createdAt" to now
            )
        )
        batch.commit().await()
        newStatus
    }

    suspend fun voidClientInvoice(
        invoice: ClientInvoice,
        reason: String,
        actorName: String,
        actorRole: String
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        require(invoice.collectedUsd == 0.0) { "No se puede anular una factura con cobros registrados." }
        val cleanReason = reason.trim().ifBlank { "Anulada por Administración" }.take(180)
        val root = userRoot(uid)
        val now = FieldValue.serverTimestamp()
        val batch = db.batch()
        batch.update(
            root.collection("client_invoices").document(invoice.id),
            mapOf(
                "status" to ClientInvoiceStatus.ANULADA.code,
                "notes" to "ANULADA: $cleanReason".take(300),
                "updatedAt" to now
            )
        )
        batch.set(
            root.collection("audit_logs").document(),
            mapOf(
                "userId" to uid,
                "companyId" to invoice.companyId,
                "module" to "FACTURACION",
                "action" to "ANULACION_FACTURA_CLIENTE",
                "documentRef" to invoice.invoiceNumber.take(60),
                "summary" to "Anulada factura ${invoice.invoiceNumber} (${invoice.clientName}): $cleanReason".take(240),
                "actorName" to actorName.take(100).ifBlank { "Administración" },
                "actorRole" to sanitizeActorRoleCode(actorRole),
                "createdAt" to now
            )
        )
        batch.commit().await()
    }

    suspend fun deleteClientInvoice(invoice: ClientInvoice): Result<Unit> = runCatching {
        val uid = requireUserId()
        require(invoice.statusEnum() == ClientInvoiceStatus.EMITIDA && invoice.collectedUsd == 0.0) {
            "Solo se pueden eliminar facturas emitidas sin cobros registrados."
        }
        userRoot(uid).collection("client_invoices").document(invoice.id).delete().await()
    }

    suspend fun captureDocumentSnapshot(
        collection: String,
        docId: String
    ): Triple<String, String, String>? = runCatching {
        val uid = requireUserId()
        if (collection.isBlank() || docId.isBlank()) return@runCatching null
        val snap = userRoot(uid).collection(collection).document(docId).get().await()
        if (!snap.exists()) return@runCatching null
        val json = com.kalpe.app.data.util.AuditSnapshotHelper.serializeMap(snap.data)
        if (json.isBlank()) return@runCatching null
        val compId = snap.getString("companyId").orEmpty()
        Triple(compId, docId, json)
    }.getOrNull()

    suspend fun recordAuditEvent(
        companyId: String,
        module: String,
        action: String,
        documentRef: String,
        summary: String,
        actorName: String,
        actorRole: String,
        snapshotCollection: String = "",
        snapshotDocId: String = "",
        snapshotJson: String = "",
        restorable: Boolean = false
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        if (companyId.isBlank()) return@runCatching
        val payload = mutableMapOf<String, Any>(
            "userId" to uid,
            "companyId" to companyId,
            "module" to module.trim().take(40).ifBlank { "SISTEMA" },
            "action" to action.trim().take(60).ifBlank { "ACCION" },
            "documentRef" to documentRef.trim().take(60),
            "summary" to summary.trim().take(240).ifBlank { "Evento registrado" },
            "actorName" to actorName.trim().take(100).ifBlank { "Administrador" },
            "actorRole" to sanitizeActorRoleCode(actorRole),
            "createdAt" to FieldValue.serverTimestamp()
        )
        if (snapshotJson.isNotBlank()) {
            payload["snapshotCollection"] = snapshotCollection.trim().take(60)
            payload["snapshotDocId"] = snapshotDocId.trim().take(128)
            payload["snapshotJson"] = snapshotJson.take(24000)
            payload["restorable"] = restorable && snapshotCollection.isNotBlank()
        }
        userRoot(uid).collection("audit_logs").document().set(payload).await()
    }

    suspend fun restoreFromAuditLog(
        entry: AuditLogEntry,
        actorName: String,
        actorRole: String
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        require(entry.canRestore()) {
            "Este registro no contiene un respaldo restaurable o ya fue restaurado previamente."
        }
        val restoredMap = com.kalpe.app.data.util.AuditSnapshotHelper.toRestoreMap(entry.snapshotJson).toMutableMap()
        require(restoredMap.isNotEmpty()) {
            "El respaldo almacenado está vacío o no tiene campos válidos para restaurar."
        }
        val ts = FieldValue.serverTimestamp()
        restoredMap["userId"] = uid
        restoredMap["createdAt"] = ts
        restoredMap["updatedAt"] = ts
        if (entry.companyId.isNotBlank() && !restoredMap.containsKey("companyId")) {
            restoredMap["companyId"] = entry.companyId
        }
        val rootRef = userRoot(uid)
        val col = rootRef.collection(entry.snapshotCollection)
        val preferredId = entry.snapshotDocId.trim().takeIf { it.isNotBlank() }
        val targetRef = if (preferredId != null) {
            val existing = col.document(preferredId).get().await()
            if (!existing.exists()) col.document(preferredId) else col.document()
        } else {
            col.document()
        }
        val restoredAtStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        val batch = db.batch()
        batch.set(targetRef, restoredMap)
        if (entry.id.isNotBlank()) {
            batch.update(
                rootRef.collection("audit_logs").document(entry.id),
                mapOf(
                    "restoredAt" to restoredAtStr,
                    "restoredBy" to actorName.trim().take(100).ifBlank { "Administrador" }
                )
            )
        }
        batch.commit().await()
        recordAuditEvent(
            companyId = entry.companyId.ifBlank { (restoredMap["companyId"] as? String).orEmpty() },
            module = entry.module,
            action = "RESTAURACION",
            documentRef = entry.documentRef,
            summary = "Registro restaurado desde Auditoría (${com.kalpe.app.data.util.AuditSnapshotHelper.collectionLabel(entry.snapshotCollection)}).",
            actorName = actorName,
            actorRole = actorRole
        )
    }

    private fun sanitizeActorRoleCode(raw: String): String =
        raw.trim().uppercase(Locale.ROOT).take(48).ifBlank { ErpUserRole.ALMACEN.code }

    private fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0
}
