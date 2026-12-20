package com.kalpe.app.data.util

import com.kalpe.app.data.model.ClientInvoice
import com.kalpe.app.data.model.ClientInvoiceStatus
import com.kalpe.app.data.model.InvoiceStatus
import com.kalpe.app.data.model.MachineryTechnician
import com.kalpe.app.data.model.MaintenanceStatus
import com.kalpe.app.data.model.MaintenanceTask
import com.kalpe.app.data.model.PayrollRecord
import com.kalpe.app.data.model.PayrollStatus
import com.kalpe.app.data.model.VendorInvoice
import com.kalpe.app.data.model.WorkerLoan
import com.kalpe.app.data.model.WorkerLoanStatus
import java.util.Locale
import kotlin.math.roundToLong

data class DeletionCheckResult(
    val allowed: Boolean,
    val message: String = ""
)

/**
 * Central enterprise safety policy for deletions, fiscal voiding, and
 * idempotent accounting document references across Kálpe modules.
 */
object SafeDeletionPolicy {

    fun checkVendorInvoiceDeletion(invoice: VendorInvoice): DeletionCheckResult {
        if (invoice.statusEnum() == InvoiceStatus.ANULADA) {
            return DeletionCheckResult(
                allowed = false,
                message = "No se puede eliminar la factura ${invoice.invoiceNumber}.\n" +
                    "Causa: Ya se encuentra anulada y conserva trazabilidad fiscal.\n" +
                    "Solución: Mantenla en el historial para respaldo contable."
            )
        }
        if (invoice.statusEnum() != InvoiceStatus.PENDIENTE || invoice.paidUsd > 0.0) {
            return DeletionCheckResult(
                allowed = false,
                message = "No se puede eliminar la factura ${invoice.invoiceNumber}.\n" +
                    "Causa: Tiene pagos o abonos registrados ($${String.format(Locale.US, "%.2f", invoice.paidUsd)}).\n" +
                    "Solución: Usa Anular con motivo obligatorio para conservar la trazabilidad y revertir el asiento contable."
            )
        }
        return DeletionCheckResult(allowed = true)
    }

    fun checkClientInvoiceDeletion(invoice: ClientInvoice): DeletionCheckResult {
        if (invoice.statusEnum() != ClientInvoiceStatus.EMITIDA || invoice.collectedUsd > 0.0) {
            return DeletionCheckResult(
                allowed = false,
                message = "No se puede eliminar la factura ${invoice.invoiceNumber}.\n" +
                    "Causa: Ya tiene cobros registrados o fue anulada.\n" +
                    "Solución: Usa Anular con motivo obligatorio para preservar la correlatividad fiscal."
            )
        }
        return DeletionCheckResult(allowed = true)
    }

    fun checkPayrollDeletion(record: PayrollRecord): DeletionCheckResult {
        if (record.status.equals("PAGADA", ignoreCase = true) ||
            record.status.equals("ANULADA", ignoreCase = true)
        ) {
            val statusLabel = if (record.status.equals("PAGADA", ignoreCase = true)) "pagado" else "anulado"
            return DeletionCheckResult(
                allowed = false,
                message = "No se puede eliminar el recibo de nómina de ${record.workerName}.\n" +
                    "Causa: El recibo ya está $statusLabel y respalda un movimiento contable.\n" +
                    "Solución: Usa Anular con motivo obligatorio para generar el reverso correspondiente en Contabilidad."
            )
        }
        return DeletionCheckResult(allowed = true)
    }

    fun checkMachineryTechnicianDeletion(
        technicianId: String,
        technicianName: String,
        maintenanceTasks: List<MaintenanceTask>
    ): DeletionCheckResult {
        val activeTasks = maintenanceTasks.filter { task ->
            val matchesName = technicianName.isNotBlank() &&
                task.technicianName.equals(technicianName.trim(), ignoreCase = true)
            val status = task.statusEnum()
            matchesName && status != MaintenanceStatus.EJECUTADA && status != MaintenanceStatus.NO_EJECUTADA
        }
        if (activeTasks.isNotEmpty()) {
            return DeletionCheckResult(
                allowed = false,
                message = "No se puede eliminar al técnico $technicianName.\n" +
                    "Causa: Tiene ${activeTasks.size} mantenimiento(s) pendiente(s) o programado(s).\n" +
                    "Solución: Reasigna o completa esas tareas en Maquinarias antes de eliminar al técnico."
            )
        }
        return DeletionCheckResult(allowed = true)
    }

    fun checkWorkerLoanDeletion(loan: WorkerLoan): DeletionCheckResult {
        if (loan.statusEnum() == WorkerLoanStatus.ACTIVO) {
            return DeletionCheckResult(
                allowed = false,
                message = "No se puede eliminar el préstamo de ${loan.workerName}.\n" +
                    "Causa: El préstamo está actualmente activo entre empresas.\n" +
                    "Solución: Finaliza el préstamo primero en Préstamos Inter-Empresas para liberar al trabajador y conservar el historial."
            )
        }
        return DeletionCheckResult(allowed = true)
    }

    // --- Idempotent deterministic Firestore document IDs for automatic accounting entries ---

    private fun safeToken(raw: String, maxLen: Int = 40): String {
        val cleaned = raw.trim()
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
        return cleaned.ifBlank { "ref" }.take(maxLen)
    }

    fun vendorPaymentAccountingId(invoiceId: String, amountUsd: Double, paymentRef: String): String {
        val cents = (amountUsd.coerceAtLeast(0.0) * 100.0).roundToLong()
        return "auto_cxp_${safeToken(invoiceId, 28)}_${cents}_${safeToken(paymentRef, 20)}".take(120)
    }

    fun vendorRefundAccountingId(invoiceId: String, refundUsd: Double, refundRef: String): String {
        val cents = (refundUsd.coerceAtLeast(0.0) * 100.0).roundToLong()
        return "auto_cxp_ref_${safeToken(invoiceId, 24)}_${cents}_${safeToken(refundRef, 20)}".take(120)
    }

    fun vendorVoidReversalAccountingId(invoiceId: String): String =
        "auto_cxp_rev_${safeToken(invoiceId, 48)}".take(120)

    fun payrollPaymentAccountingId(payrollId: String): String =
        "auto_nom_${safeToken(payrollId, 48)}".take(120)

    fun payrollVoidReversalAccountingId(payrollId: String): String =
        "auto_nom_rev_${safeToken(payrollId, 48)}".take(120)
}
