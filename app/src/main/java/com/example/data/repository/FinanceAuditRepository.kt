package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AuditLogEntry
import com.example.data.model.Company
import com.example.data.model.ErpUserRole
import com.example.data.model.InvoiceStatus
import com.example.data.model.VendorInvoice
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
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
        lazy { com.example.data.firebase.FirestoreProvider.get(context) },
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

    fun observeAuditLogs(): Flow<List<AuditLogEntry>> =
        observeSubcollection("audit_logs", AuditLogEntry::class.java)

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
        actorRole: ErpUserRole,
        editableLineItems: List<com.example.data.model.ErpLineItem> = emptyList()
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
            "workflowStage" to com.example.data.model.InvoiceWorkflowStage.CARGADA_COMPRAS.code,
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
                "actorRole" to actorRole.code,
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
        actorRole: ErpUserRole
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        val root = userRoot(uid)
        val now = FieldValue.serverTimestamp()
        val batch = db.batch()
        batch.update(
            root.collection("vendor_invoices").document(invoice.id),
            mapOf(
                "workflowStage" to com.example.data.model.InvoiceWorkflowStage.SOLICITUD_PAGO_ADMIN.code,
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
                "actorRole" to actorRole.code,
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
        actorRole: ErpUserRole,
        paymentProofRef: String = reference,
        paymentBsAmount: Double = amountUsd * invoice.bcvRate
    ): Result<InvoiceStatus> = runCatching {
        val uid = requireUserId()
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
                    com.example.data.model.InvoiceWorkflowStage.PAGADA_GERENCIA.code
                } else {
                    com.example.data.model.InvoiceWorkflowStage.SOLICITUD_PAGO_ADMIN.code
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
                "actorRole" to actorRole.code,
                "createdAt" to now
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
        actorRole: ErpUserRole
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
                "workflowStage" to com.example.data.model.InvoiceWorkflowStage.RETENCION_ENVIADA.code,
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
                "actorRole" to actorRole.code,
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
        actorRole: ErpUserRole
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
                "actorRole" to actorRole.code,
                "createdAt" to now
            )
        )
        batch.commit().await()
        accumulatedRefund
    }

    suspend fun deleteVendorInvoice(invoice: VendorInvoice): Result<Unit> = runCatching {
        val uid = requireUserId()
        require(invoice.statusEnum() == InvoiceStatus.PENDIENTE && invoice.paidUsd == 0.0) {
            "Solo se pueden eliminar facturas pendientes sin abonos registrados."
        }
        userRoot(uid).collection("vendor_invoices").document(invoice.id).delete().await()
    }

    suspend fun recordAuditEvent(
        companyId: String,
        module: String,
        action: String,
        documentRef: String,
        summary: String,
        actorName: String,
        actorRole: ErpUserRole
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        if (companyId.isBlank()) return@runCatching
        userRoot(uid).collection("audit_logs").document().set(
            mapOf(
                "userId" to uid,
                "companyId" to companyId,
                "module" to module.trim().take(40).ifBlank { "SISTEMA" },
                "action" to action.trim().take(60).ifBlank { "ACCION" },
                "documentRef" to documentRef.trim().take(60),
                "summary" to summary.trim().take(240).ifBlank { "Evento registrado" },
                "actorName" to actorName.trim().take(100).ifBlank { "Administrador" },
                "actorRole" to actorRole.code,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    private fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0
}
