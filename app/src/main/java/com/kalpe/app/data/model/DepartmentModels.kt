package com.kalpe.app.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ErpModuleKey(val code: String, val label: String, val departmentGroup: String) {
    DASHBOARD("DASHBOARD", "Panel Principal", "General"),
    INVENTORY("INVENTORY", "Inventario y Kardex", "Almacén y Logística"),
    NOTES("NOTES", "Notas de Entrega y Retorno", "Almacén y Logística"),
    NOTE_EDITOR("NOTE_EDITOR", "Centro de Notas y PDFs", "Almacén y Logística"),
    PURCHASES("PURCHASES", "Compras y Cotizador", "Compras y Finanzas"),
    EPP("EPP", "Control EPP y Uniformes", "Almacén y Logística"),
    MACHINERY("MACHINERY", "Maquinarias y Cronograma", "Operaciones y Flota"),
    TRANSPORT("TRANSPORT", "Transporte y Choferes", "Operaciones y Flota"),
    GROUP_LOANS("GROUP_LOANS", "Préstamos y Grupo", "Grupo Empresarial"),
    FINANCE("FINANCE", "Administración, Cuentas por Pagar y Contabilidad", "Compras y Finanzas"),
    CATALOGS("CATALOGS", "Catálogos y Estructuras", "General"),
    HR_PAYROLL("HR_PAYROLL", "Nómina y Selección", "Talento Humano"),
    RECEPTION("RECEPTION", "Recepción y Vigilancia", "Seguridad y Control"),
    OPERATIONS("OPERATIONS", "Operaciones y Líderes", "Operaciones y Flota"),
    SALES("SALES", "Ventas y Licitaciones", "Comercial"),
    TEAM_AUDIT("TEAM_AUDIT", "Equipo, Roles y Auditoría", "Seguridad"),
    WAREHOUSES_BATCHES("WAREHOUSES_BATCHES", "Almacenes, UOM y Lotes FEFO", "Almacén y Logística"),
    MANUFACTURING("MANUFACTURING", "Manufactura BOM y Calidad QA", "Planta y Calidad"),
    DISTRIBUTION_DSD("DISTRIBUTION_DSD", "Distribución, Preventa y Rutas DSD", "Comercial y Flota"),
    RETURNABLES_ASSETS("RETURNABLES_ASSETS", "Envases Retornables y Comodatos", "Comercial y Flota"),
    POS_HORECA("POS_HORECA", "POS Mostrador HoReCa / Bimoneda", "Comercial y Punto de Venta")
}

enum class ProductRubro(
    val code: String,
    val label: String,
    val allowsRental: Boolean
) {
    UNIFORMES_EPP("UNIFORMES_EPP", "Uniformes y EPP", true),
    PRODUCTOS_LIMPIEZA("PRODUCTOS_LIMPIEZA", "Productos de Limpieza", false),
    MATERIALES_LIMPIEZA("MATERIALES_LIMPIEZA", "Materiales de Limpieza", true),
    MAQUINARIA("MAQUINARIA", "Maquinaria", true);

    companion object {
        fun fromCode(raw: String?): ProductRubro =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: MATERIALES_LIMPIEZA

        fun classifyProduct(product: Product): ProductRubro {
            val hay = "${product.category} ${product.sku} ${product.description} ${product.specs}".uppercase()
            return when {
                hay.contains("MAQUIN") || hay.contains("PULIDORA") || hay.contains("ASPIRADORA") ||
                    hay.contains("HIDROJET") || hay.contains("ABRILLANT") || hay.contains("ROTOMOLDE") ||
                    hay.contains("MAQ-") -> MAQUINARIA
                hay.contains("UNIF") || hay.contains("EPP") || hay.contains("BOTA") ||
                    hay.contains("CAMISA") || hay.contains("PANTALON") || hay.contains("PANTALÓN") ||
                    hay.contains("GUANTE") || hay.contains("CASCO") || hay.contains("LENTE") ||
                    hay.contains("MASCARI") || hay.contains("CHALECO") || hay.contains("UN24") ||
                    hay.contains("UM24") || hay.contains("SEGURIDAD") -> UNIFORMES_EPP
                hay.contains("QUIM") || hay.contains("QUÍM") || hay.contains("CLORO") ||
                    hay.contains("DESINFEC") || hay.contains("DETERG") || hay.contains("JABON") ||
                    hay.contains("JABÓN") || hay.contains("CERA") || hay.contains("AMBIENT") ||
                    hay.contains("DESENGR") || hay.contains("LIMPIADOR") || hay.contains("PRODUCTO") ||
                    hay.contains("QUI-") -> PRODUCTOS_LIMPIEZA
                else -> MATERIALES_LIMPIEZA
            }
        }
    }
}

data class PdfTextOverrides(
    val title: String = "",
    val subtitle: String = "",
    val headerNote: String = "",
    val introText: String = "",
    val observations: String = "",
    val footerNote: String = "",
    val signatureLeftLabel: String = "",
    val signatureCenterLabel: String = "",
    val signatureRightLabel: String = "",
    val logoPosition: String = "LEFT",
    val logoScale: Float = 1.0f,
    val fontScale: Float = 1.0f,
    val primaryColorHex: String = "",
    val accentColorHex: String = "",
    val showPrices: Boolean = true,
    val showCodes: Boolean = true,
    val showSignatures: Boolean = true
) {
    fun mergedWith(
        fallbackTitle: String = "",
        fallbackSubtitle: String = "",
        fallbackHeaderNote: String = "",
        fallbackIntroText: String = "",
        fallbackObservations: String = "",
        fallbackFooterNote: String = ""
    ): PdfTextOverrides = copy(
        title = title.ifBlank { fallbackTitle },
        subtitle = subtitle.ifBlank { fallbackSubtitle },
        headerNote = headerNote.ifBlank { fallbackHeaderNote },
        introText = introText.ifBlank { fallbackIntroText },
        observations = observations.ifBlank { fallbackObservations },
        footerNote = footerNote.ifBlank { fallbackFooterNote }
    )
}

// --- DEPARTMENT 1: NOMINA, RECLUTAMIENTO Y SELECCION (RRHH) ---

enum class PayrollStatus(val code: String, val label: String) {
    BORRADOR("BORRADOR", "Borrador"),
    APROBADA("APROBADA", "Aprobada"),
    PAGADA("PAGADA", "Pagada"),
    ANULADA("ANULADA", "Anulada");

    companion object {
        fun fromCode(raw: String?): PayrollStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: BORRADOR
    }
}

enum class PayrollSettlementReason(val code: String, val label: String) {
    REGULAR("REGULAR", "Nómina Regular"),
    VACACIONES("VACACIONES", "Vacaciones / Bono Vacacional"),
    PRESTACIONES("PRESTACIONES", "Prestaciones Sociales"),
    LIQUIDACION("LIQUIDACION", "Liquidación"),
    RENUNCIA("RENUNCIA", "Renuncia Voluntaria"),
    REENGANCHE("REENGANCHE", "Reenganche / Reincorporación");

    companion object {
        fun fromCode(raw: String?): PayrollSettlementReason =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: REGULAR
    }
}

@Keep
@IgnoreExtraProperties
data class PayrollRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val workerId: String = "",
    val workerCedula: String = "",
    val workerName: String = "",
    val role: String = "",
    val workCenter: String = "",
    val periodLabel: String = "",
    val periodMonth: String = "",
    val baseSalaryUsd: Double = 0.0,
    val cestaticketUsd: Double = 0.0,
    val nonSalaryBonusesUsd: Double = 0.0,
    val weekendHolidayBonusUsd: Double = 0.0,
    val vacationPayUsd: Double = 0.0,
    val prestacionesUsd: Double = 0.0,
    val liquidationUsd: Double = 0.0,
    val bonusesUsd: Double = 0.0,
    val deductionsUsd: Double = 0.0,
    val netPayUsd: Double = 0.0,
    val bcvRate: Double = 1.0,
    val settlementReason: String = PayrollSettlementReason.REGULAR.code,
    val weekendDaysWorked: Int = 0,
    val holidaysWorked: Int = 0,
    val paymentRef: String = "",
    val status: String = PayrollStatus.BORRADOR.code,
    val voidReason: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): PayrollStatus = PayrollStatus.fromCode(status)
    fun reasonEnum(): PayrollSettlementReason = PayrollSettlementReason.fromCode(settlementReason)
    fun netPayBs(): Double = netPayUsd * bcvRate
}

enum class CandidateStage(val code: String, val label: String) {
    POSTULADO("POSTULADO", "Postulado"),
    ENTREVISTA("ENTREVISTA", "Entrevista"),
    PRUEBA_TECNICA("PRUEBA_TECNICA", "Prueba / Evaluación"),
    EN_ESPERA("EN_ESPERA", "En Espera"),
    POTENCIAL("POTENCIAL", "Potencial Trabajador"),
    SELECCIONADO("SELECCIONADO", "Seleccionado"),
    CONTRATADO("CONTRATADO", "Contratado"),
    NO_CALIFICO("NO_CALIFICO", "No Calificó"),
    DESCARTADO("DESCARTADO", "Descartado");

    companion object {
        fun fromCode(raw: String?): CandidateStage =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: POSTULADO
    }
}

@Keep
@IgnoreExtraProperties
data class RecruitmentCandidate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val fullName: String = "",
    val cedula: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val targetRole: String = "",
    val targetWorkCenter: String = "",
    val stage: String = CandidateStage.POSTULADO.code,
    val decisionReason: String = "",
    val interviewDate: String = "",
    val interviewNotes: String = "",
    val salaryExpectationUsd: Double = 0.0,
    val technicalTestScore: Int = 0,
    val technicalTestNotes: String = "",
    val medicalExamStatus: String = "PENDIENTE",
    val medicalExamNotes: String = "",
    val declaredShirtSize: String = "M",
    val declaredPantsSize: String = "32",
    val declaredBootSize: String = "40",
    val fittedShirtSize: String = "",
    val fittedPantsSize: String = "",
    val fittedBootSize: String = "",
    val uniformCondition: String = "NUEVO",
    val uniformRequestedToWarehouse: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun stageEnum(): CandidateStage = CandidateStage.fromCode(stage)
    fun effectiveShirtSize(): String = fittedShirtSize.ifBlank { declaredShirtSize.ifBlank { "M" } }
    fun effectivePantsSize(): String = fittedPantsSize.ifBlank { declaredPantsSize.ifBlank { "32" } }
    fun effectiveBootSize(): String = fittedBootSize.ifBlank { declaredBootSize.ifBlank { "40" } }
}

// --- DEPARTMENT 2: OPERACIONES Y LIDERES DE PROYECTO ---

enum class SupervisionStatus(val code: String, val label: String) {
    CONFORME("CONFORME", "Conforme"),
    OBSERVACION("OBSERVACION", "Con Observación"),
    NOVEDAD_CRITICA("NOVEDAD_CRITICA", "Novedad Crítica");

    companion object {
        fun fromCode(raw: String?): SupervisionStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: CONFORME
    }
}

@Keep
@IgnoreExtraProperties
data class OperationSupervision(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val leaderName: String = "",
    val leaderPhone: String = "",
    val clientId: String = "",
    val clientName: String = "",
    val assignedLeaderUid: String = "",
    val reportDate: String = "",
    val shift: String = "Diurno",
    val assignedOperators: Int = 0,
    val presentOperators: Int = 0,
    val serviceStatus: String = SupervisionStatus.CONFORME.code,
    val checklistSummary: String = "",
    val incidents: String = "",
    val actionsTaken: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): SupervisionStatus = SupervisionStatus.fromCode(serviceStatus)
    fun attendancePercent(): Int =
        if (assignedOperators > 0) ((presentOperators * 100.0) / assignedOperators).toInt().coerceIn(0, 100) else 100
}

// --- DEPARTMENT 3: VENTAS, PROPUESTAS Y LICITACIONES ---

enum class SalesOpportunityType(val code: String, val label: String) {
    SERVICIO_FIJO("SERVICIO_FIJO", "Servicio Fijo"),
    SERVICIO_ESPECIAL("SERVICIO_ESPECIAL", "Servicio Especial"),
    LICITACION("LICITACION", "Licitación"),
    VENTA_PRODUCTOS("VENTA_PRODUCTOS", "Venta Directa / Productos");

    companion object {
        fun fromCode(raw: String?): SalesOpportunityType =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: SERVICIO_FIJO
    }
}

enum class SalesStage(val code: String, val label: String) {
    PROSPECTO("PROSPECTO", "Prospecto"),
    COTIZADO("COTIZADO", "Cotizado"),
    NEGOCIACION("NEGOCIACION", "Negociación"),
    GANADO("GANADO", "Ganado"),
    PERDIDO("PERDIDO", "Perdido");

    companion object {
        fun fromCode(raw: String?): SalesStage =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: PROSPECTO
    }
}

@Keep
@IgnoreExtraProperties
data class SalesOpportunity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val proposalCode: String = "",
    val clientName: String = "",
    val contactName: String = "",
    val contactPhone: String = "",
    val opportunityType: String = SalesOpportunityType.SERVICIO_FIJO.code,
    val stage: String = SalesStage.PROSPECTO.code,
    val estimatedAmountUsd: Double = 0.0,
    val monthlyRecurringUsd: Double = 0.0,
    val probabilityPercent: Int = 50,
    val expectedCloseDate: String = "",
    val scopeDescription: String = "",
    val items: List<Map<String, Any>> = emptyList(),
    val linkedRfqId: String = "",
    val linkedRfqCode: String = "",
    val costBaseUsd: Double = 0.0,
    val marginPercent: Double = 30.0,
    val pricingMode: String = "AUTO_MARGIN",
    val linkedQuoteTitle: String = "",
    val selectedSupplierId: String = "",
    val selectedSupplierName: String = "",
    val linkedQuoteRequestId: String = "",
    val linkedQuoteRequestCode: String = "",
    val clientId: String = "",
    val clientRif: String = "",
    val clientLegalName: String = "",
    val clientAddress: String = "",
    val clientMapsUrl: String = "",
    val corporateEmails: List<String> = emptyList(),
    val contacts: List<Map<String, Any>> = emptyList(),
    val paymentTerms: String = "",
    val billingNotified: Boolean = false,
    val warehouseNotified: Boolean = false,
    val transportNotified: Boolean = false,
    val recruitmentNotified: Boolean = false,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun typeEnum(): SalesOpportunityType = SalesOpportunityType.fromCode(opportunityType)
    fun stageEnum(): SalesStage = SalesStage.fromCode(stage)
    fun weightedUsd(): Double = estimatedAmountUsd * (probabilityPercent.coerceIn(0, 100) / 100.0)
    fun parsedItems(): List<ErpLineItem> = items.map { ErpLineItem.fromRawMap(it) }
    fun parsedContacts(): List<DirectoryContact> =
        contacts.map { DirectoryContact.fromRawMap(it) }.filter { it.name.isNotBlank() || it.phone.isNotBlank() || it.email.isNotBlank() }
    fun allCorporateEmails(): List<String> = (corporateEmails + parsedContacts().map { it.email })
        .map { it.trim() }
        .filter { it.contains("@") }
        .distinct()
    fun effectiveCostUsd(): Double = if (costBaseUsd > 0.0) costBaseUsd else parsedItems().sumOf { it.lineTotalWithDepreciationUsd() }
    fun profitUsd(): Double = estimatedAmountUsd - effectiveCostUsd()
    fun effectiveMarginPercent(): Double {
        val cost = effectiveCostUsd()
        return if (cost > 0.0) ((estimatedAmountUsd - cost) / cost) * 100.0 else marginPercent
    }
}

// --- DEPARTMENT 4: ADMINISTRACION Y CONTABILIDAD (LIBRO CONTABLE / FLUJO DE CAJA) ---

enum class AccountingEntryType(val code: String, val label: String) {
    INGRESO("INGRESO", "Ingreso"),
    EGRESO("EGRESO", "Egreso");

    companion object {
        fun fromCode(raw: String?): AccountingEntryType =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: EGRESO
    }
}

@Keep
@IgnoreExtraProperties
data class AccountingEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val entryDate: String = "",
    val entryType: String = AccountingEntryType.INGRESO.code,
    val category: String = "Servicios",
    val concept: String = "",
    val documentRef: String = "",
    val paymentMethod: String = PaymentInstrument.TRANSFERENCIA.code,
    val amountUsd: Double = 0.0,
    val bcvRate: Double = 1.0,
    val linkedServiceId: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun typeEnum(): AccountingEntryType = AccountingEntryType.fromCode(entryType)
    fun isIncome(): Boolean = typeEnum() == AccountingEntryType.INGRESO
    fun amountBs(): Double = amountUsd * bcvRate
}

enum class ClientInvoiceStatus(val code: String, val label: String) {
    EMITIDA("EMITIDA", "Emitida"),
    ABONADA("ABONADA", "Abonada"),
    COBRADA("COBRADA", "Cobrada"),
    ANULADA("ANULADA", "Anulada");

    companion object {
        fun fromCode(raw: String?): ClientInvoiceStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: EMITIDA
    }
}

@Keep
@IgnoreExtraProperties
data class ClientInvoice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val invoiceNumber: String = "",
    val controlNumber: String = "",
    val salesOpportunityId: String = "",
    val salesProposalCode: String = "",
    val clientName: String = "",
    val clientRif: String = "",
    val issueDate: String = "",
    val dueDate: String = "",
    val items: List<Map<String, Any>> = emptyList(),
    val subtotalUsd: Double = 0.0,
    val ivaPercent: Int = 16,
    val ivaUsd: Double = 0.0,
    val totalUsd: Double = 0.0,
    val collectedUsd: Double = 0.0,
    val bcvRate: Double = 1.0,
    val status: String = ClientInvoiceStatus.EMITIDA.code,
    val paymentMethod: String = "",
    val paymentRef: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): ClientInvoiceStatus = ClientInvoiceStatus.fromCode(status)
    fun parsedItems(): List<ErpLineItem> = items.map { ErpLineItem.fromRawMap(it) }
    fun remainingUsd(): Double = (totalUsd - collectedUsd).coerceAtLeast(0.0)
    fun totalBs(): Double = totalUsd * bcvRate
}

enum class FixedAssetStatus(val code: String, val label: String) {
    OPERATIVO("OPERATIVO", "Operativo"),
    EN_MANTENIMIENTO("EN_MANTENIMIENTO", "En Mantenimiento"),
    EN_RESGUARDO("EN_RESGUARDO", "En Resguardo"),
    DESINCORPORADO("DESINCORPORADO", "Desincorporado");

    companion object {
        fun fromCode(raw: String?): FixedAssetStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: OPERATIVO
    }
}

@Keep
@IgnoreExtraProperties
data class CompanyFixedAsset(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val assetCode: String = "",
    val name: String = "",
    val category: String = "Mobiliario de Oficina",
    val locationArea: String = "Oficina Principal",
    val assignedResponsible: String = "",
    val brandModelSerial: String = "",
    val acquisitionDate: String = "",
    val acquisitionCostUsd: Double = 0.0,
    val status: String = FixedAssetStatus.OPERATIVO.code,
    val notes: String = "",
    val vehiclePlate: String = "",
    val vehicleType: String = "",
    val vehicleBrand: String = "",
    val vehicleModel: String = "",
    val vehicleYear: Int = 0,
    val vehicleColor: String = "",
    val defaultDriverName: String = "",
    val currentOdometerKm: Double = 0.0,
    val insuranceExpiryDate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): FixedAssetStatus = FixedAssetStatus.fromCode(status)
    fun costBs(bcvRate: Double): Double = acquisitionCostUsd * bcvRate.coerceAtLeast(1.0)
    fun isVehicle(): Boolean =
        vehiclePlate.isNotBlank() ||
            category.contains("vehic", ignoreCase = true) ||
            category.contains("vehíc", ignoreCase = true) ||
            category.contains("flota", ignoreCase = true)
    fun vehicleDisplayTitle(): String = listOf(vehicleBrand, vehicleModel, if (vehicleYear > 0) vehicleYear.toString() else "")
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .ifBlank { name }
}

