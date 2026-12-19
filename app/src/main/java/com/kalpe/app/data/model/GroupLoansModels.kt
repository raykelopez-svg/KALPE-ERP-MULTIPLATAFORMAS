package com.kalpe.app.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class WorkerLoanDuration(val code: String, val label: String) {
    TEMPORAL("TEMPORAL", "Temporal (Por Días / Fechas)"),
    POR_SERVICIO("POR_SERVICIO", "Por Servicio / Cliente Específico"),
    INDEFINIDO("INDEFINIDO", "Indefinido (Multiempresa)");

    companion object {
        fun fromCode(raw: String?): WorkerLoanDuration =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: TEMPORAL
    }
}

enum class WorkerLoanStatus(val code: String, val label: String) {
    PENDIENTE("PENDIENTE", "Pendiente de Aprobación"),
    ACTIVO("ACTIVO", "Activo"),
    RECHAZADO("RECHAZADO", "Rechazado"),
    FINALIZADO("FINALIZADO", "Finalizado");

    companion object {
        fun fromCode(raw: String?): WorkerLoanStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: ACTIVO
    }
}

@Keep
@IgnoreExtraProperties
data class WorkerLoan(
    @DocumentId val id: String = "",
    val userId: String = "",
    val workerId: String = "",
    val workerName: String = "",
    val workerCedula: String = "",
    val workerRole: String = "",
    val hiringCompanyId: String = "",
    val hiringCompanyName: String = "",
    val borrowingCompanyId: String = "",
    val borrowingCompanyName: String = "",
    val durationType: String = WorkerLoanDuration.TEMPORAL.code,
    val indefiniteLoan: Boolean = false,
    val targetClientName: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val status: String = WorkerLoanStatus.PENDIENTE.code,
    val approvedBy: String = "",
    val approvedAt: String = "",
    val rejectionReason: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun durationEnum(): WorkerLoanDuration = WorkerLoanDuration.fromCode(durationType)
    fun statusEnum(): WorkerLoanStatus = WorkerLoanStatus.fromCode(status)
    fun isCurrentlyActive(): Boolean = statusEnum() == WorkerLoanStatus.ACTIVO
    fun isPendingApproval(): Boolean = statusEnum() == WorkerLoanStatus.PENDIENTE
}

enum class InterCompanyRequestStatus(val code: String, val label: String) {
    PENDIENTE("PENDIENTE", "Pendiente"),
    APROBADA("APROBADA", "Aprobada y Despachada"),
    RECHAZADA("RECHAZADA", "Rechazada"),
    DESPACHADA("DESPACHADA", "Despachada");

    companion object {
        fun fromCode(raw: String?): InterCompanyRequestStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: PENDIENTE
    }
}

@Keep
@IgnoreExtraProperties
data class InterCompanyStockRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val requestCode: String = "",
    val requestingCompanyId: String = "",
    val requestingCompanyName: String = "",
    val sourceCompanyId: String = "",
    val sourceCompanyName: String = "",
    val requesterName: String = "",
    val approverName: String = "",
    val status: String = InterCompanyRequestStatus.PENDIENTE.code,
    val items: List<Map<String, Any>> = emptyList(),
    val linkedDeliveryNoteId: String = "",
    val linkedDeliveryNoteCode: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): InterCompanyRequestStatus = InterCompanyRequestStatus.fromCode(status)
    fun parsedItems(): List<ErpLineItem> = items.map { ErpLineItem.fromRawMap(it) }
}
