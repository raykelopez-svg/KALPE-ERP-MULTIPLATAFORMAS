package com.kalpe.app.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class WorkspaceSettings(
    @DocumentId val id: String = "global",
    val userId: String = "",
    val bcvRate: Double = 939.3233,
    val bcvLastSyncDate: String = "",
    val bcvSource: String = "Manual",
    val activeCompanyId: String = "",
    val seeded: Boolean = false,
    val dataVersion: String = "",
    val customStockCategories: List<String> = emptyList(),
    val customMachineryCategories: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Company(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val shortName: String = "",
    val rif: String = "",
    val fiscalAddress: String = "",
    val mapsUrl: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val withholdingAgent: Boolean = true,
    val withholdingPercent: Int = 75,
    val warehouseName: String = "Almacén Principal",
    val prefixOc: String = "OC",
    val prefixNe: String = "NE",
    val nextNeNumber: Int = 1,
    val nextOcNumber: Int = 1,
    val customLogoBase64: String = "",
    val pdfHeaderNote: String = "",
    val pdfFooterNote: String = "",
    val pdfDeliveryIntro: String = "",
    val pdfMachineryIntro: String = "",
    val industryProfile: String = "",
    val enabledModules: List<String> = emptyList(),
    val posBusinessSubtype: String = "",
    val posEnableTablesAndKds: Boolean = false,
    val posAutoDeductBom: Boolean = false,
    val posAllowNegativeStockOverride: Boolean = false,
    val posThermalPaperWidthMm: Int = 80,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val sku: String = "",
    val category: String = "General",
    val description: String = "",
    val uom: String = "UND",
    val ivaPercent: Int = 16,
    val averageCostUsd: Double = 0.0,
    val minStock: Double = 5.0,
    val currentStock: Double = 0.0,
    val specs: String = "",
    val itemClass: String = "",
    val baseUom: String = "",
    val purchaseUom: String = "",
    val purchaseToBaseFactor: Double = 1.0,
    val salesUom: String = "",
    val salesToBaseFactor: Double = 1.0,
    val unitWeightKg: Double = 0.0,
    val requiresBatchControl: Boolean = false,
    val requiresColdChain: Boolean = false,
    val msdsUrl: String = "",
    val hazardClass: String = "",
    val sanitaryRegNo: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun belowMinimum(): Boolean = currentStock <= minStock
    fun totalValueUsd(): Double = currentStock * averageCostUsd
    fun effectiveBaseUom(): String = baseUom.ifBlank { uom }.ifBlank { "UND" }
}

enum class LogisticsMode(val code: String, val label: String) {
    DELIVERY_GRATIS("DELIVERY_GRATIS", "Delivery Gratis"),
    RETIRO_PROPIO("RETIRO_PROPIO", "Retiro Propio"),
    FLETE_FIJO("FLETE_FIJO", "Flete Fijo");

    companion object {
        fun fromCode(raw: String): LogisticsMode =
            entries.firstOrNull { it.code == raw } ?: RETIRO_PROPIO
    }
}

@Keep
@IgnoreExtraProperties
data class DirectoryContact(
    val name: String = "",
    val role: String = "",
    val phone: String = "",
    val email: String = "",
    @get:PropertyName("isPrimary") @PropertyName("isPrimary") val isPrimary: Boolean = false
) {
    fun toMap(): Map<String, Any> = mapOf(
        "name" to name.trim().take(120),
        "role" to role.trim().take(80),
        "phone" to phone.trim().take(40),
        "email" to email.trim().lowercase().take(120),
        "isPrimary" to isPrimary
    )

    companion object {
        fun fromRawMap(map: Map<String, Any?>): DirectoryContact = DirectoryContact(
            name = (map["name"] as? String).orEmpty().trim(),
            role = (map["role"] as? String).orEmpty().trim(),
            phone = (map["phone"] as? String).orEmpty().trim(),
            email = (map["email"] as? String).orEmpty().trim(),
            isPrimary = (map["isPrimary"] as? Boolean) ?: false
        )
    }
}

@Keep
@IgnoreExtraProperties
data class Supplier(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val rif: String = "",
    val paymentTerms: String = "Contado",
    val pricesIncludeIva: Boolean = false,
    val minOrderUsd: Double = 0.0,
    val logisticsMode: String = LogisticsMode.DELIVERY_GRATIS.code,
    val fixedFreightUsd: Double = 0.0,
    val corridor: String = "",
    val distanceKm: Double = 0.0,
    val travelMinutes: Int = 0,
    val phone: String = "",
    val emails: List<String> = emptyList(),
    val address: String = "",
    val mapsUrl: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val contactName: String = "",
    val whatsapp: String = "",
    val category: String = "",
    val bankDetails: String = "",
    val notes: String = "",
    val contacts: List<Map<String, Any>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun logisticsEnum(): LogisticsMode = LogisticsMode.fromCode(logisticsMode)
    fun parsedContacts(): List<DirectoryContact> =
        contacts.map { DirectoryContact.fromRawMap(it) }.filter { it.name.isNotBlank() || it.phone.isNotBlank() || it.email.isNotBlank() }
    fun allEmails(): List<String> = (emails + parsedContacts().map { it.email })
        .map { it.trim() }
        .filter { it.contains("@") }
        .distinct()
    fun primaryPhone(): String = whatsapp.ifBlank { phone }.ifBlank {
        val list = parsedContacts()
        list.firstOrNull { it.isPrimary && it.phone.isNotBlank() }?.phone
            ?: list.firstOrNull { it.phone.isNotBlank() }?.phone.orEmpty()
    }
    fun primaryContactName(): String =
        contactName.ifBlank { parsedContacts().firstOrNull { it.isPrimary }?.name ?: parsedContacts().firstOrNull()?.name.orEmpty() }
}

@Keep
@IgnoreExtraProperties
data class ClientSite(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val name: String = "",
    val address: String = "",
    val mapsUrl: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val active: Boolean = true,
    val contactName: String = "",
    val contactPhone: String = "",
    val dotationSummary: String = "",
    val assignedLeaderUid: String = "",
    val assignedLeaderWorkerId: String = "",
    val assignedLeaderName: String = "",
    val operatorCount: Int = 0,
    val utilityCount: Int = 0,
    val vacationerCount: Int = 0,
    val uniformType: String = "Camisa + Pantalón + Botas",
    val eppFrequency: String = "Semestral",
    val eppProfileNotes: String = "",
    val workStartTime: String = "07:00",
    val workEndTime: String = "16:00",
    val workDaysPattern: String = "Lun-Vie",
    @get:PropertyName("isInterdiario") @PropertyName("isInterdiario") val isInterdiario: Boolean = false,
    val visitDurationMinutes: Int = 60,
    val rif: String = "",
    val legalName: String = "",
    val fiscalAddress: String = "",
    val corporateEmails: List<String> = emptyList(),
    val contacts: List<Map<String, Any>> = emptyList(),
    val paymentTerms: String = "",
    val commercialNotes: String = "",
    val salesChannel: String = "",
    val priceListId: String = "",
    val routeZone: String = "",
    val visitDays: List<String> = emptyList(),
    val assignedSellerName: String = "",
    val creditLimitUsd: Double = 0.0,
    val creditDays: Int = 0,
    val currentBalanceUsd: Double = 0.0,
    val creditBlocked: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun totalStaffCount(): Int = operatorCount + utilityCount + vacationerCount
    fun parsedContacts(): List<DirectoryContact> =
        contacts.map { DirectoryContact.fromRawMap(it) }.filter { it.name.isNotBlank() || it.phone.isNotBlank() || it.email.isNotBlank() }
    fun allCorporateEmails(): List<String> = (corporateEmails + parsedContacts().map { it.email })
        .map { it.trim() }
        .filter { it.contains("@") }
        .distinct()
    fun primaryPhone(): String = contactPhone.ifBlank {
        val list = parsedContacts()
        list.firstOrNull { it.isPrimary && it.phone.isNotBlank() }?.phone
            ?: list.firstOrNull { it.phone.isNotBlank() }?.phone.orEmpty()
    }
    fun primaryContactName(): String =
        contactName.ifBlank { parsedContacts().firstOrNull { it.isPrimary }?.name ?: parsedContacts().firstOrNull()?.name.orEmpty() }
}

enum class MovementType(val code: String, val label: String, val inbound: Boolean) {
    ENTRADA_COMPRA("ENTRADA_COMPRA", "Entrada Compra", true),
    SALIDA_ENTREGA("SALIDA_ENTREGA", "Salida Nota Entrega", false),
    AJUSTE_POSITIVO("AJUSTE_POSITIVO", "Ajuste Positivo", true),
    AJUSTE_NEGATIVO("AJUSTE_NEGATIVO", "Ajuste Negativo", false),
    RETORNO("RETORNO", "Retorno Almacén", true),
    REVERSO_ANULACION("REVERSO_ANULACION", "Reverso Anulación", true),
    SALIDA_PRODUCCION("SALIDA_PRODUCCION", "Salida a Producción", false),
    ENTRADA_PRODUCCION("ENTRADA_PRODUCCION", "Entrada de Producción", true),
    TRASLADO_SALIDA("TRASLADO_SALIDA", "Salida por Traslado", false),
    TRASLADO_ENTRADA("TRASLADO_ENTRADA", "Entrada por Traslado", true),
    DESPACHO_RUTA("DESPACHO_RUTA", "Despacho Ruta DSD", false),
    RETORNO_RUTA("RETORNO_RUTA", "Retorno Ruta DSD", true),
    MERMA_CUARENTENA("MERMA_CUARENTENA", "Merma / Cuarentena", false),
    SALIDA_POS("SALIDA_POS", "Salida Venta POS", false),
    SALIDA_RECETA_POS("SALIDA_RECETA_POS", "Consumo Receta POS", false),
    REVERSO_POS("REVERSO_POS", "Reverso Anulación POS", true);

    companion object {
        fun fromCode(raw: String): MovementType =
            entries.firstOrNull { it.code == raw } ?: AJUSTE_POSITIVO
    }
}

@Keep
@IgnoreExtraProperties
data class KardexMovement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val productId: String = "",
    val productSku: String = "",
    val productName: String = "",
    val movementType: String = MovementType.AJUSTE_POSITIVO.code,
    val documentRef: String = "",
    val quantity: Double = 0.0,
    val unitCostUsd: Double = 0.0,
    val resultingStock: Double = 0.0,
    val warehouseId: String = "",
    val batchCode: String = "",
    val notes: String = "",
    val actorName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun movementEnum(): MovementType = MovementType.fromCode(movementType)
}

@Keep
@IgnoreExtraProperties
data class ErpLineItem(
    val productId: String = "",
    val sku: String = "",
    val description: String = "",
    val uom: String = "UND",
    val quantity: Double = 1.0,
    val unitCostUsd: Double = 0.0,
    val rubro: String = "",
    val operationMode: String = "VENTA",
    val acquisitionValueUsd: Double = 0.0,
    val usefulLifeCycles: Int = 0,
    val rentalDays: Int = 0,
    val depreciationPercent: Double = 0.0,
    val rentalDepreciationUsd: Double = 0.0,
    val inventorySource: String = "MAIN",
    val returnTargetInventory: String = "",
    val itemObservation: String = "",
    val specs: String = "",
    val selectedSupplierId: String = "",
    val selectedSupplierName: String = "",
    val saleUnitUsd: Double = 0.0,
    val manualPriceOverride: Boolean = false,
    val isUncoded: Boolean = false,
    val nonReturnedQty: Double = 0.0,
    val closedWithoutReturn: Boolean = false,
    val nonReturnReason: String = ""
) {
    fun lineTotalUsd(): Double = quantity * unitCostUsd
    fun lineSaleTotalUsd(): Double = quantity * (if (saleUnitUsd > 0.0) saleUnitUsd else unitCostUsd)
    fun lineTotalWithDepreciationUsd(): Double = (quantity * unitCostUsd) + rentalDepreciationUsd
    fun isFromSpecialPool(): Boolean = inventorySource.equals("SPECIAL_POOL", ignoreCase = true)
    fun effectiveReturnTarget(): String = when {
        returnTargetInventory.equals("RETORNABLE", ignoreCase = true) ||
            returnTargetInventory.equals("SPECIAL_POOL", ignoreCase = true) -> "RETORNABLE"
        returnTargetInventory.equals("PRINCIPAL", ignoreCase = true) ||
            returnTargetInventory.equals("MAIN", ignoreCase = true) -> "PRINCIPAL"
        isFromSpecialPool() -> "RETORNABLE"
        else -> "PRINCIPAL"
    }

    fun toMap(): Map<String, Any> = buildMap {
        put("productId", productId)
        put("sku", sku)
        put("description", description)
        put("uom", uom)
        put("quantity", quantity)
        put("unitCostUsd", unitCostUsd)
        if (rubro.isNotBlank()) put("rubro", rubro)
        if (operationMode.isNotBlank() && operationMode != "VENTA") put("operationMode", operationMode)
        if (acquisitionValueUsd > 0.0) put("acquisitionValueUsd", acquisitionValueUsd)
        if (usefulLifeCycles > 0) put("usefulLifeCycles", usefulLifeCycles)
        if (rentalDays > 0) put("rentalDays", rentalDays)
        if (depreciationPercent > 0.0) put("depreciationPercent", depreciationPercent)
        if (rentalDepreciationUsd > 0.0) put("rentalDepreciationUsd", rentalDepreciationUsd)
        if (inventorySource.isNotBlank() && inventorySource != "MAIN") put("inventorySource", inventorySource)
        if (returnTargetInventory.isNotBlank()) put("returnTargetInventory", returnTargetInventory.trim().uppercase(java.util.Locale.ROOT))
        if (itemObservation.isNotBlank()) put("itemObservation", itemObservation.trim().take(240))
        if (specs.isNotBlank()) put("specs", specs.trim().take(300))
        if (selectedSupplierId.isNotBlank()) put("selectedSupplierId", selectedSupplierId.trim().take(128))
        if (selectedSupplierName.isNotBlank()) put("selectedSupplierName", selectedSupplierName.trim().take(120))
        if (saleUnitUsd > 0.0) put("saleUnitUsd", saleUnitUsd)
        if (manualPriceOverride) put("manualPriceOverride", true)
        if (isUncoded) put("isUncoded", true)
        if (nonReturnedQty > 0.0) put("nonReturnedQty", nonReturnedQty)
        if (closedWithoutReturn) put("closedWithoutReturn", true)
        if (nonReturnReason.isNotBlank()) put("nonReturnReason", nonReturnReason.trim().take(240))
    }

    companion object {
        fun calculateRentalDepreciation(
            acquisitionValueUsd: Double,
            usefulLifeCycles: Int,
            rentalDays: Int,
            depreciationPercent: Double,
            quantity: Double
        ): Double {
            if (acquisitionValueUsd <= 0.0 || quantity <= 0.0) return 0.0
            val cycles = usefulLifeCycles.coerceAtLeast(1)
            val days = rentalDays.coerceAtLeast(1)
            val pctFactor = if (depreciationPercent > 0.0) (depreciationPercent / 100.0) else (days.toDouble() / cycles.toDouble())
            return (acquisitionValueUsd * pctFactor * quantity).coerceAtLeast(0.0)
        }

        fun fromRawMap(raw: Map<*, *>): ErpLineItem = ErpLineItem(
            productId = raw["productId"] as? String ?: "",
            sku = raw["sku"] as? String ?: "",
            description = raw["description"] as? String ?: "",
            uom = raw["uom"] as? String ?: "UND",
            quantity = (raw["quantity"] as? Number)?.toDouble() ?: 0.0,
            unitCostUsd = (raw["unitCostUsd"] as? Number)?.toDouble() ?: 0.0,
            rubro = raw["rubro"] as? String ?: "",
            operationMode = raw["operationMode"] as? String ?: "VENTA",
            acquisitionValueUsd = (raw["acquisitionValueUsd"] as? Number)?.toDouble() ?: 0.0,
            usefulLifeCycles = (raw["usefulLifeCycles"] as? Number)?.toInt() ?: 0,
            rentalDays = (raw["rentalDays"] as? Number)?.toInt() ?: 0,
            depreciationPercent = (raw["depreciationPercent"] as? Number)?.toDouble() ?: 0.0,
            rentalDepreciationUsd = (raw["rentalDepreciationUsd"] as? Number)?.toDouble() ?: 0.0,
            inventorySource = raw["inventorySource"] as? String ?: "MAIN",
            returnTargetInventory = raw["returnTargetInventory"] as? String ?: "",
            itemObservation = raw["itemObservation"] as? String ?: "",
            specs = raw["specs"] as? String ?: "",
            selectedSupplierId = raw["selectedSupplierId"] as? String ?: "",
            selectedSupplierName = raw["selectedSupplierName"] as? String ?: "",
            saleUnitUsd = (raw["saleUnitUsd"] as? Number)?.toDouble() ?: 0.0,
            manualPriceOverride = (raw["manualPriceOverride"] as? Boolean) ?: (raw["manualOverride"] as? Boolean) ?: false,
            isUncoded = (raw["isUncoded"] as? Boolean) ?: (raw["uncataloged"] as? Boolean) ?: false,
            nonReturnedQty = (raw["nonReturnedQty"] as? Number)?.toDouble() ?: 0.0,
            closedWithoutReturn = (raw["closedWithoutReturn"] as? Boolean) ?: false,
            nonReturnReason = raw["nonReturnReason"] as? String ?: ""
        )
    }
}

@Keep
data class ReturnLineClosure(
    val nonReturnedQty: Double = 0.0,
    val closedWithoutReturn: Boolean = false,
    val nonReturnReason: String = ""
)

@Keep
@IgnoreExtraProperties
data class AssignedWorkerRef(
    val workerId: String = "",
    val workerName: String = "",
    val workerCedula: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "workerId" to workerId,
        "workerName" to workerName,
        "workerCedula" to workerCedula
    )

    companion object {
        fun fromRawMap(raw: Map<*, *>): AssignedWorkerRef = AssignedWorkerRef(
            workerId = raw["workerId"] as? String ?: "",
            workerName = raw["workerName"] as? String ?: "",
            workerCedula = raw["workerCedula"] as? String ?: ""
        )
    }
}

enum class DeliveryNoteType(val code: String, val label: String) {
    ENTREGA("ENTREGA", "Nota de Entrega"),
    RETORNO("RETORNO", "Nota de Retorno");

    companion object {
        fun fromCode(raw: String?): DeliveryNoteType =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: ENTREGA
    }
}

enum class DeliveryNoteScope(val code: String, val label: String) {
    MATERIALES("MATERIALES", "Productos y Materiales"),
    EPP_UNIFORMES("EPP_UNIFORMES", "EPP y Uniformes"),
    MIXTO("MIXTO", "Mixto (Productos + EPP/Uniformes)");

    companion object {
        fun fromCode(raw: String?): DeliveryNoteScope =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: MATERIALES
    }
}

enum class ServiceModality(val code: String, val label: String) {
    FIJO("FIJO", "Servicio Fijo"),
    SERVICIO_NO_FIJO("SERVICIO_NO_FIJO", "Servicio No Fijo"),
    SERVICIO_ESPECIAL("SERVICIO_ESPECIAL", "Servicio Especial");

    companion object {
        fun fromCode(raw: String?): ServiceModality =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: FIJO
    }
}

@Keep
@IgnoreExtraProperties
data class DeliveryNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val controlNumber: String = "",
    val noteType: String = DeliveryNoteType.ENTREGA.code,
    val noteScope: String = DeliveryNoteScope.MATERIALES.code,
    val serviceType: String = ServiceModality.FIJO.code,
    val specialServiceId: String = "",
    val specialServiceCode: String = "",
    val specialServiceName: String = "",
    val returnReason: String = "",
    val referenceNoteCode: String = "",
    val linkedSourceNoteId: String = "",
    val workerName: String = "",
    val workerCedula: String = "",
    val assignedWorkers: List<Map<String, Any>> = emptyList(),
    val clientId: String = "",
    val clientName: String = "",
    val receiverName: String = "",
    val carrierName: String = "",
    val dispatcherName: String = "",
    val notes: String = "",
    val status: String = "EMITIDA",
    val voidReason: String = "",
    val items: List<Map<String, Any>> = emptyList(),
    val totalUsd: Double = 0.0,
    val bcvRateAtIssue: Double = 52.50,
    val transportTripId: String = "",
    val transportTripCode: String = "",
    val dispatchStatus: String = "SIN_DESPACHO", // SIN_DESPACHO | PROGRAMADA | EN_RUTA | ENTREGADA | REPROGRAMAR
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedItems(): List<ErpLineItem> = items.map { ErpLineItem.fromRawMap(it) }
    fun parsedAssignedWorkers(): List<AssignedWorkerRef> = assignedWorkers.map { AssignedWorkerRef.fromRawMap(it) }
        .ifEmpty {
            if (workerName.isNotBlank()) listOf(AssignedWorkerRef(workerName = workerName, workerCedula = workerCedula)) else emptyList()
        }
    fun formattedWorkersSummary(): String {
        val list = parsedAssignedWorkers()
        if (list.isEmpty()) return ""
        return list.joinToString(", ") { w ->
            if (w.workerCedula.isNotBlank()) "${w.workerName} (${w.workerCedula})" else w.workerName
        }
    }
    fun voided(): Boolean = status == "ANULADA"
    fun noteTypeEnum(): DeliveryNoteType = DeliveryNoteType.fromCode(noteType)
    fun scopeEnum(): DeliveryNoteScope = DeliveryNoteScope.fromCode(noteScope)
    fun serviceModalityEnum(): ServiceModality = ServiceModality.fromCode(serviceType)
    fun isReturnNote(): Boolean = noteTypeEnum() == DeliveryNoteType.RETORNO
    fun isSpecialService(): Boolean = serviceModalityEnum() == ServiceModality.SERVICIO_ESPECIAL
    fun isEppScope(): Boolean = scopeEnum() == DeliveryNoteScope.EPP_UNIFORMES
    fun isMixedScope(): Boolean = scopeEnum() == DeliveryNoteScope.MIXTO
    fun hasActiveDispatch(): Boolean =
        transportTripId.isNotBlank() && (
            dispatchStatus.equals("PROGRAMADA", ignoreCase = true) ||
                dispatchStatus.equals("EN_RUTA", ignoreCase = true)
            )
    fun isQueuedForTransport(): Boolean =
        !voided() && !isReturnNote() && transportTripId.isBlank() && (
            dispatchStatus.equals("PROGRAMADA", ignoreCase = true) ||
                dispatchStatus.equals("EN_RUTA", ignoreCase = true) ||
                dispatchStatus.equals("REPROGRAMAR", ignoreCase = true)
            )
    fun isDispatchLocked(): Boolean =
        hasActiveDispatch() || dispatchStatus.equals("ENTREGADA", ignoreCase = true)
    fun effectiveDispatchLabel(): String = when (dispatchStatus.uppercase(java.util.Locale.ROOT)) {
        "PROGRAMADA" -> if (transportTripId.isBlank()) "En cola de Transporte" else "Programada (${transportTripCode.ifBlank { "Viaje" }})"
        "EN_RUTA" -> if (transportTripId.isBlank()) "En cola de Transporte (Urgente)" else "En Ruta (${transportTripCode.ifBlank { "Viaje" }})"
        "ENTREGADA" -> if (transportTripCode.isNotBlank()) "Entregada ($transportTripCode)" else "Entregada"
        "REPROGRAMAR" -> "Reprogramar (En cola)"
        else -> "Sin despachar"
    }
}

enum class PurchaseStatus(val code: String, val label: String) {
    PENDIENTE("PENDIENTE", "Pendiente"),
    APROBADA("APROBADA", "Aprobada"),
    RECHAZADA("RECHAZADA", "Rechazada"),
    RECIBIDA("RECIBIDA", "Recibida");

    companion object {
        fun fromCode(raw: String): PurchaseStatus =
            entries.firstOrNull { it.code == raw } ?: PENDIENTE
    }
}

enum class PurchaseUrgency(val code: String, val label: String) {
    BAJA("BAJA", "Baja"),
    MEDIA("MEDIA", "Media"),
    ALTA("ALTA", "Alta"),
    CRITICA("CRITICA", "Crítica");

    companion object {
        fun fromCode(raw: String): PurchaseUrgency =
            entries.firstOrNull { it.code == raw } ?: MEDIA
    }
}

enum class PaymentInstrument(val code: String, val label: String) {
    TRANSFERENCIA("TRANSFERENCIA", "Transferencia"),
    PAGO_MOVIL("PAGO_MOVIL", "Pago Móvil"),
    TARJETA("TARJETA", "Tarjeta Débito/Crédito"),
    ZELLE("ZELLE", "Zelle"),
    EFECTIVO("EFECTIVO", "Efectivo USD/Bs"),
    CREDITO("CREDITO", "Crédito Proveedor");

    companion object {
        fun fromCode(raw: String?): PaymentInstrument =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: TRANSFERENCIA
    }
}

@Keep
@IgnoreExtraProperties
data class PurchaseRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val requestCode: String = "",
    val title: String = "",
    val requesterName: String = "",
    val supplierId: String = "",
    val supplierName: String = "",
    val urgency: String = PurchaseUrgency.MEDIA.code,
    val status: String = PurchaseStatus.PENDIENTE.code,
    val justification: String = "",
    val items: List<Map<String, Any>> = emptyList(),
    val subtotalUsd: Double = 0.0,
    val ivaUsd: Double = 0.0,
    val withholdingUsd: Double = 0.0,
    val totalUsd: Double = 0.0,
    val aiRecommendation: String = "",
    val aiRecommendedSupplier: String = "",
    val aiDecisionScore: Int = 0,
    val approverNotes: String = "",
    val comparisonNotes: String = "",
    val selectedSupplierReason: String = "",
    val paymentMethod: String = "",
    val paymentReference: String = "",
    val paymentBank: String = "",
    val paymentDate: String = "",
    val paidAmountUsd: Double = 0.0,
    val refundAmountUsd: Double = 0.0,
    val refundReference: String = "",
    val refundReason: String = "",
    val refundDate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedItems(): List<ErpLineItem> = items.map { ErpLineItem.fromRawMap(it) }
    fun statusEnum(): PurchaseStatus = PurchaseStatus.fromCode(status)
    fun urgencyEnum(): PurchaseUrgency = PurchaseUrgency.fromCode(urgency)
    fun hasPaymentInfo(): Boolean = paymentReference.isNotBlank() || paymentMethod.isNotBlank() || paidAmountUsd > 0.0
    fun hasRefund(): Boolean = refundAmountUsd > 0.0 || refundReference.isNotBlank()
    fun netPaidAfterRefundUsd(): Double = (paidAmountUsd - refundAmountUsd).coerceAtLeast(0.0)
}

data class AiPurchaseDecision(
    val recommendedAction: String,
    val recommendedSupplierName: String,
    val decisionScore: Int,
    val executiveSummary: String,
    val logisticsNotes: String,
    val riskAlerts: List<String>
)

@Keep
@IgnoreExtraProperties
data class SupplierPriceEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val productSku: String = "",
    val productDescription: String = "",
    val supplierId: String = "",
    val supplierName: String = "",
    val unitPriceUsd: Double = 0.0,
    val includesIva: Boolean = false,
    val presentation: String = "UND",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    /** Net unit cost excluding IVA (16%) for apples-to-apples comparison across suppliers. */
    fun netBasePriceUsd(productIvaPercent: Int = 16): Double =
        if (includesIva && productIvaPercent > 0) unitPriceUsd / (1.0 + productIvaPercent / 100.0) else unitPriceUsd

    /** Gross unit cost including IVA (if product is taxable). */
    fun grossPriceUsd(productIvaPercent: Int = 16): Double =
        if (includesIva || productIvaPercent <= 0) unitPriceUsd else unitPriceUsd * (1.0 + productIvaPercent / 100.0)

    /** Extracts units per pack from presentation labels like "CAJA x4" or "BULTO x100". */
    fun parsedPackUnits(): Double {
        val match = Regex("""[xX]\s*(\d+(?:[.,]\d+)?)""").find(presentation)
        val raw = match?.groupValues?.getOrNull(1)?.replace(',', '.')?.toDoubleOrNull()
        return if (raw != null && raw > 1.0) raw else 1.0
    }
}

enum class DotationFrequency(val code: String, val label: String, val monthlyFactor: Double) {
    MENSUAL("MENSUAL", "Mensual", 1.0),
    BIMESTRAL("BIMESTRAL", "Bimestral", 0.5),
    TRIMESTRAL("TRIMESTRAL", "Trimestral", 1.0 / 3.0),
    CUATRIMESTRAL("CUATRIMESTRAL", "Cuatrimestral", 0.25),
    SEMESTRAL("SEMESTRAL", "Semestral", 1.0 / 6.0),
    ANUAL("ANUAL", "Anual", 1.0 / 12.0);

    companion object {
        fun fromCode(raw: String): DotationFrequency {
            val clean = raw.trim().uppercase()
            if (clean == "BIMENSUAL") return BIMESTRAL
            return entries.firstOrNull {
                it.code == clean || it.label.equals(clean, ignoreCase = true)
            } ?: MENSUAL
        }
    }
}

@Keep
@IgnoreExtraProperties
data class ClientDotationItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val clientId: String = "",
    val clientName: String = "",
    val productSku: String = "",
    val productDescription: String = "",
    val monthlyQuantity: Double = 1.0,
    val frequency: String = DotationFrequency.MENSUAL.code,
    val nextDeliveryDate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun frequencyEnum(): DotationFrequency = DotationFrequency.fromCode(frequency)
    fun effectiveMonthlyRate(): Double = monthlyQuantity * frequencyEnum().monthlyFactor
    fun stepMonths(): Int = when (frequencyEnum()) {
        DotationFrequency.MENSUAL -> 1
        DotationFrequency.BIMESTRAL -> 2
        DotationFrequency.TRIMESTRAL -> 3
        DotationFrequency.CUATRIMESTRAL -> 4
        DotationFrequency.SEMESTRAL -> 6
        DotationFrequency.ANUAL -> 12
    }

    fun isDueInYearMonth(yearMonth: String): Boolean {
        val parts = yearMonth.trim().split("-")
        val targetY = parts.getOrNull(0)?.toIntOrNull() ?: return true
        val targetM = parts.getOrNull(1)?.toIntOrNull() ?: return true
        val step = stepMonths()
        if (step <= 1 && nextDeliveryDate.isBlank()) return true
        val dateParts = nextDeliveryDate.trim().take(7).split("-")
        val startY = dateParts.getOrNull(0)?.toIntOrNull()
        val startM = dateParts.getOrNull(1)?.toIntOrNull()
        if (startY != null && startM != null && startM in 1..12) {
            val diff = (targetY - startY) * 12 + (targetM - startM)
            return diff >= 0 && (diff % step == 0)
        }
        return targetM % step == 0
    }

    fun qtyDueInYearMonth(yearMonth: String): Double =
        if (isDueInYearMonth(yearMonth)) monthlyQuantity else 0.0
}

data class MrpDemandRow(
    val product: Product,
    val monthlyDemand: Double,
    val projectedDemand: Double,
    val targetStock: Double,
    val suggestedBuyQty: Double,
    val clientBreakdown: List<Pair<String, Double>>,
    val bestSupplierPrice: SupplierPriceEntry?
) {
    val estimatedUnitCostUsd: Double
        get() = bestSupplierPrice?.netBasePriceUsd(product.ivaPercent) ?: product.averageCostUsd
    val estimatedLineUsd: Double
        get() = suggestedBuyQty * estimatedUnitCostUsd
}

enum class QuoteBatchMode(val label: String, val shortLabel: String) {
    PUNTUAL("Cotización Puntual por Lote", "Puntual"),
    PROYECCION_MRP("Lote desde Proyección MRP", "Proyección MRP")
}

data class QuoteDraftLine(
    val product: Product,
    val quantity: Double,
    val selectedSupplierId: String,
    val unitBasePriceUsd: Double,
    val isManualSelection: Boolean = false,
    val observation: String = "",
    val presentation: String = "",
    val packUnits: Double = 1.0,
    val marketAvgUnitBaseUsd: Double = 0.0
) {
    val packsToBuy: Int
        get() = if (packUnits > 1.0) kotlin.math.ceil(quantity / packUnits).toInt().coerceAtLeast(1) else 0
    val realQuantity: Double
        get() = if (packUnits > 1.0) packsToBuy * packUnits else quantity
    val excessUnits: Double
        get() = (realQuantity - quantity).coerceAtLeast(0.0)
    val lineSubtotalUsd: Double get() = realQuantity * unitBasePriceUsd
    val lineIvaUsd: Double get() = lineSubtotalUsd * (product.ivaPercent / 100.0)
    val lineTotalWithIvaUsd: Double get() = lineSubtotalUsd + lineIvaUsd
    val marketEquivWithIvaUsd: Double
        get() = if (marketAvgUnitBaseUsd > 0.0) {
            realQuantity * marketAvgUnitBaseUsd * (1.0 + product.ivaPercent / 100.0)
        } else lineTotalWithIvaUsd
    val marketSavingsUsd: Double
        get() = (marketEquivWithIvaUsd - lineTotalWithIvaUsd).coerceAtLeast(0.0)
}

data class SupplierCorridorPlan(
    val supplier: Supplier,
    val lines: List<QuoteDraftLine>,
    val subtotalUsd: Double,
    val ivaUsd: Double,
    val withholdingUsd: Double,
    val freightUsd: Double,
    val meetsFreeDelivery: Boolean,
    val missingForFreeDeliveryUsd: Double,
    val netPayableUsd: Double,
    val individualTripUsd: Double = freightUsd,
    val logisticsSavingsUsd: Double = 0.0,
    val meetsMinOrder: Boolean = true
) {
    val grossWithIvaUsd: Double get() = subtotalUsd + ivaUsd
    val totalWithTransportUsd: Double get() = subtotalUsd + ivaUsd + freightUsd
}

data class AiQuoteOptimization(
    val executiveSummary: String,
    val estimatedSavingsUsd: Double,
    val consolidationTips: List<String>,
    val logisticsWarnings: List<String>
)

// --- PHASE 3: EPP & UNIFORMS CONTROL ---

enum class WorkerStatus(val code: String, val label: String) {
    ACTIVO("ACTIVO", "Activo"),
    RETIRADO("RETIRADO", "Retirado");

    companion object {
        fun fromCode(raw: String): WorkerStatus {
            val clean = raw.trim().uppercase()
            return if (clean.contains("RETIR") || clean.contains("INACT") || clean.contains("EGRES")) {
                RETIRADO
            } else {
                ACTIVO
            }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class Worker(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val companyName: String = "",
    val cedula: String = "",
    val fullName: String = "",
    val role: String = "",
    val workCenter: String = "",
    val status: String = WorkerStatus.ACTIVO.code,
    val hireDate: String = "",
    val exitDate: String = "",
    val shirtSize: String = "M",
    val pantsSize: String = "32",
    val bootSize: String = "40",
    val workStartTime: String = "07:00",
    val workEndTime: String = "16:00",
    val workDaysPattern: String = "Lun-Vie",
    @get:PropertyName("isInterdiario") @PropertyName("isInterdiario") val isInterdiario: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): WorkerStatus = WorkerStatus.fromCode(status)
    fun isActive(): Boolean = statusEnum() == WorkerStatus.ACTIVO
    fun formattedShift(): String = "${workStartTime.ifBlank { "07:00" }} - ${workEndTime.ifBlank { "16:00" }}"

    fun isLeaderOrSupervisor(): Boolean {
        val norm = java.text.Normalizer.normalize(role.trim(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .uppercase(java.util.Locale.ROOT)
        if (norm.isBlank()) return false
        val isExplicitOperator = norm.contains("OPERARIO") ||
            norm.contains("UTILITY") ||
            norm.contains("VACACIONISTA") ||
            norm.contains("LIMPIADOR") ||
            norm.contains("ASEADOR")
        if (isExplicitOperator && !norm.contains("LIDER") && !norm.contains("SUPERVISOR") && !norm.contains("COORDINADOR")) {
            return false
        }
        return norm.contains("LIDER") ||
            norm.contains("SUPERVISOR") ||
            norm.contains("JEFE") ||
            norm.contains("COORDINADOR") ||
            norm.contains("GERENTE") ||
            norm.contains("ENCARGADO")
    }
}

enum class EppRecordType(val code: String, val label: String) {
    ENTREGA("ENTREGA", "Entrega"),
    RETORNO("RETORNO", "Retorno");

    companion object {
        fun fromCode(raw: String): EppRecordType =
            entries.firstOrNull { it.code.equals(raw.trim(), ignoreCase = true) } ?: ENTREGA
    }
}

@Keep
@IgnoreExtraProperties
data class EppRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val controlNumber: String = "",
    val recordType: String = EppRecordType.ENTREGA.code,
    val workerId: String = "",
    val workerCedula: String = "",
    val workerName: String = "",
    val workerRole: String = "",
    val workCenter: String = "",
    val productId: String = "",
    val itemCode: String = "",
    val itemDescription: String = "",
    val size: String = "U",
    val quantity: Double = 1.0,
    val reason: String = "",
    val notes: String = "",
    val deliveredBy: String = "",
    val recordDate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun typeEnum(): EppRecordType = EppRecordType.fromCode(recordType)
    fun isDelivery(): Boolean = typeEnum() == EppRecordType.ENTREGA

    fun effectiveDateIso(): String {
        if (recordDate.length >= 10) return recordDate.take(10)
        val ts = createdAt ?: return ""
        return java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(ts.toDate())
    }

    fun sortEpochSeconds(): Long {
        if (recordDate.length >= 10 && recordDate[4] == '-' && recordDate[7] == '-') {
            val y = parseDigits4(recordDate, 0)
            val m = parseDigits2(recordDate, 5)
            val d = parseDigits2(recordDate, 8)
            if (y in 1970..2200 && m in 1..12 && d in 1..31) {
                return civilDaysFromEpoch(y, m, d) * 86400L
            }
        }
        return createdAt?.seconds ?: Long.MAX_VALUE
    }

    private fun parseDigits2(s: String, offset: Int): Int {
        val d0 = s[offset] - '0'
        val d1 = s[offset + 1] - '0'
        return if (d0 in 0..9 && d1 in 0..9) d0 * 10 + d1 else -1
    }

    private fun parseDigits4(s: String, offset: Int): Int {
        val hi = parseDigits2(s, offset)
        val lo = parseDigits2(s, offset + 2)
        return if (hi >= 0 && lo >= 0) hi * 100 + lo else -1
    }

    /** Howard Hinnant's exact civil-to-days algorithm (zero allocations, exact UTC epoch days). */
    private fun civilDaysFromEpoch(year: Int, month: Int, day: Int): Long {
        val y = (year - if (month <= 2) 1 else 0).toLong()
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val doy = (153L * (month + if (month > 2) -3 else 9) + 2L) / 5L + day - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era * 146097L + doe - 719468L
    }
}

data class EppWorkCenterCatalog(
    val name: String,
    val frequency: String = "Semestral"
)

data class EppCatalogData(
    val nextControlNumber: Int = 2643,
    val equipment: List<String> = emptyList(),
    val sizes: List<String> = listOf("28", "30", "32", "34", "35", "36", "37", "38", "39", "40", "41", "42", "43", "44", "45", "46", "S", "M", "L", "XL", "XXL", "XXXL", "U", "S/N"),
    val deliveryReasons: List<String> = listOf(
        "Nuevo Ingreso - Dotación Inicial",
        "Complemento de Dotación Inicial",
        "Sustitución por Desgaste/Deterioro",
        "Cambio de Talla",
        "Dotacion Mensual",
        "Dotacion Bimestral",
        "Dotacion Semestral",
        "Dotacion Anual",
        "Cambio de Servicio"
    ),
    val returnReasons: List<String> = listOf(
        "Sustitución por Desgaste/Deterioro",
        "Renovación Trimestral",
        "Renovación Bimestral",
        "Renovación Semestral",
        "Renovación Anual",
        "Retiro de Personal",
        "Cambio de Talla",
        "Renovación Mensual",
        "Cambio de Servicio",
        "Cambio de Empresa",
        "Devolucion"
    ),
    val workCenters: List<EppWorkCenterCatalog> = emptyList()
)

data class EppBatchLineInput(
    val linkedProduct: Product? = null,
    val itemCode: String = "NUEVO",
    val itemDescription: String = "",
    val size: String = "U",
    val quantity: Double = 1.0,
    val reason: String = "Dotacion Semestral",
    val referenceControlNumber: String = ""
)

enum class EppRenewalStatus(val label: String) {
    VIGENTE("Vigente"),
    PROXIMO("Próximo"),
    VENCIDO("Vencido")
}

data class WorkerActiveEquipment(
    val controlNumber: String,
    val deliveryDateIso: String,
    val itemCode: String,
    val itemDescription: String,
    val size: String,
    val netQuantity: Double,
    val reason: String,
    val notes: String,
    val daysElapsed: Int,
    val renewalCycleDays: Int,
    val renewalStatus: EppRenewalStatus
)

// --- PHASE 4: MACHINERY FLEET, TR/RT TRANSFERS & MAINTENANCE ---

enum class MachineryStatus(val code: String, val label: String) {
    OPERATIVA("OPERATIVA", "Operativa"),
    POR_REPARAR("POR_REPARAR", "Por Reparar"),
    SIN_REPARACION("SIN_REPARACION", "Sin Reparación");

    companion object {
        fun fromCode(raw: String): MachineryStatus {
            val clean = raw.trim().uppercase()
            return when {
                clean.contains("SIN") && clean.contains("REPAR") -> SIN_REPARACION
                clean.contains("BAJA") || clean.contains("INOPER") || clean.contains("DESINCORP") -> SIN_REPARACION
                clean.contains("REPAR") || clean.contains("FALLA") || clean.contains("TALLER") || clean.contains("DAÑ") -> POR_REPARAR
                else -> OPERATIVA
            }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class MachineryAsset(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val code: String = "",
    val previousCode: String = "",
    val category: String = "ASPIRADORA",
    val description: String = "",
    val model: String = "",
    val quantity: Double = 1.0,
    val currentLocation: String = "ALMACEN PRINCIPAL",
    val status: String = MachineryStatus.OPERATIVA.code,
    val observations: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): MachineryStatus = MachineryStatus.fromCode(status)
}

enum class MachineryMoveType(val code: String, val prefix: String, val label: String) {
    TRASLADO("TRASLADO", "TR", "Traslado"),
    RETIRO("RETIRO", "RT", "Retiro");

    companion object {
        fun fromCode(raw: String): MachineryMoveType =
            entries.firstOrNull { it.code.equals(raw.trim(), ignoreCase = true) } ?: TRASLADO
    }
}

@Keep
@IgnoreExtraProperties
data class MachineryMovement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val controlNumber: String = "",
    val movementType: String = MachineryMoveType.TRASLADO.code,
    val assetId: String = "",
    val assetCode: String = "",
    val assetDescription: String = "",
    val originLocation: String = "",
    val destinationLocation: String = "",
    val resultingStatus: String = MachineryStatus.OPERATIVA.code,
    val transportName: String = "",
    val receiverName: String = "",
    val dispatcherName: String = "",
    val reason: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun moveTypeEnum(): MachineryMoveType = MachineryMoveType.fromCode(movementType)
    fun statusEnum(): MachineryStatus = MachineryStatus.fromCode(resultingStatus)
}

enum class MaintenanceFrequency(val code: String, val label: String) {
    MENSUAL("MENSUAL", "Mensual"),
    QUINCENAL("QUINCENAL", "Quincenal"),
    CORRECTIVO("CORRECTIVO", "Correctivo");

    companion object {
        fun fromCode(raw: String): MaintenanceFrequency =
            entries.firstOrNull { it.code.equals(raw.trim(), ignoreCase = true) } ?: MENSUAL
    }
}

enum class MaintenanceShift(val code: String, val label: String) {
    MANANA("MAÑANA", "Mañana"),
    TARDE("TARDE", "Tarde");

    companion object {
        fun fromCode(raw: String): MaintenanceShift =
            if (raw.trim().uppercase().contains("TARD")) TARDE else MANANA
    }
}

enum class MaintenanceStatus(val code: String, val label: String) {
    PENDIENTE("PENDIENTE", "Pendiente"),
    EJECUTADA("EJECUTADA", "Ejecutada"),
    REPROGRAMADA("REPROGRAMADA", "Reprogramada"),
    NO_EJECUTADA("NO_EJECUTADA", "No Ejecutada");

    companion object {
        fun fromCode(raw: String): MaintenanceStatus =
            entries.firstOrNull { it.code.equals(raw.trim(), ignoreCase = true) } ?: PENDIENTE
    }
}

@Keep
@IgnoreExtraProperties
data class MaintenanceTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val assetId: String = "",
    val assetCode: String = "",
    val assetDescription: String = "",
    val location: String = "",
    val technicianName: String = "",
    val frequency: String = MaintenanceFrequency.MENSUAL.code,
    val shift: String = MaintenanceShift.MANANA.code,
    val scheduledDate: String = "",
    val status: String = MaintenanceStatus.PENDIENTE.code,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun frequencyEnum(): MaintenanceFrequency = MaintenanceFrequency.fromCode(frequency)
    fun shiftEnum(): MaintenanceShift = MaintenanceShift.fromCode(shift)
    fun statusEnum(): MaintenanceStatus = MaintenanceStatus.fromCode(status)
}

data class MachineryServiceConfig(
    val location: String = "",
    val included: Boolean = true,
    val frequency: String = MaintenanceFrequency.MENSUAL.code,
    val shiftV1: String = MaintenanceShift.MANANA.code,
    val techV1: String = "",
    val dayV1: Int = 10,
    val shiftV2: String = "",
    val techV2: String = "",
    val dayV2: Int = 0
)

data class MachineryCatalogData(
    val activePeriod: String = "DICIEMBRE 2026",
    val nextTransferNumber: Int = 4,
    val nextReturnNumber: Int = 4,
    val technicians: List<String> = emptyList(),
    val categories: List<String> = listOf(
        "ASPIRADORA",
        "PULIDORA LENTA",
        "PULIDORA RAPIDA",
        "HIDROJET A GASOLINA",
        "HIDROJET ELECTRICO",
        "ACCESORIO PARA HIDROJET",
        "TRATAMIENTO DE PISOS",
        "ACCESORIOS ELÉCTRICOS",
        "OTROS"
    ),
    val locations: List<String> = emptyList(),
    val outcomeOptions: List<String> = listOf(
        "PENDIENTE",
        "EJECUTADO - EQUIPO OPERATIVO SIN NOVEDAD",
        "EJECUTADO - LIMPIEZA, LUBRICACIÓN Y AJUSTE GENERAL",
        "EJECUTADO - CON CAMBIO DE REPUESTOS / AJUSTES",
        "EJECUTADO - REQUIERE REPUESTO / RETIRO A TALLER",
        "NO EJECUTADO - CLIENTE NO AUTORIZÓ ACCESO",
        "NO EJECUTADO - EQUIPO EN USO OPERATIVO CONTINUO",
        "REPROGRAMADO - A SOLICITUD DEL CLIENTE"
    ),
    val serviceConfigs: List<MachineryServiceConfig> = emptyList()
)

// --- PHASE 5: ACCOUNTS PAYABLE (CxP), SENIAT WITHHOLDINGS, RBAC ROLES & AUDIT LOGS ---

enum class InvoiceStatus(val code: String, val label: String) {
    PENDIENTE("PENDIENTE", "Pendiente"),
    ABONADA("ABONADA", "Abonada"),
    PAGADA("PAGADA", "Pagada"),
    ANULADA("ANULADA", "Anulada");

    companion object {
        fun fromCode(raw: String): InvoiceStatus =
            entries.firstOrNull { it.code.equals(raw.trim(), ignoreCase = true) } ?: PENDIENTE
    }
}

enum class InvoiceWorkflowStage(val code: String, val label: String) {
    CARGADA_COMPRAS("CARGADA_COMPRAS", "1. Cargada por Compras"),
    SOLICITUD_PAGO_ADMIN("SOLICITUD_PAGO_ADMIN", "2. Solicitud de Pago (Administración)"),
    PAGADA_GERENCIA("PAGADA_GERENCIA", "3. Pagada con Comprobante (Gerencia)"),
    RETENCION_ENVIADA("RETENCION_ENVIADA", "4. Retención y Correo Enviado"),
    ANULADA("ANULADA", "Anulada");

    companion object {
        fun fromCode(raw: String?): InvoiceWorkflowStage =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: CARGADA_COMPRAS
    }
}

@Keep
@IgnoreExtraProperties
data class VendorInvoice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val purchaseRequestId: String = "",
    val purchaseRequestCode: String = "",
    val supplierId: String = "",
    val supplierName: String = "",
    val supplierRif: String = "",
    val invoiceNumber: String = "",
    val controlNumber: String = "",
    val issueDate: String = "",
    val dueDate: String = "",
    val subtotalUsd: Double = 0.0,
    val ivaUsd: Double = 0.0,
    val withholdingPercent: Int = 75,
    val withholdingUsd: Double = 0.0,
    val withholdingVoucherNo: String = "",
    val netPayableUsd: Double = 0.0,
    val paidUsd: Double = 0.0,
    val bcvRate: Double = 52.50,
    val status: String = InvoiceStatus.PENDIENTE.code,
    val workflowStage: String = InvoiceWorkflowStage.CARGADA_COMPRAS.code,
    val paymentProofRef: String = "",
    val paymentBsAmount: Double = 0.0,
    val retencionSentAt: String = "",
    val sentToEmails: List<String> = emptyList(),
    val editableLineItems: List<Map<String, Any>> = emptyList(),
    val lastPaymentRef: String = "",
    val refundUsd: Double = 0.0,
    val refundRef: String = "",
    val refundReason: String = "",
    val voidReason: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): InvoiceStatus = InvoiceStatus.fromCode(status)
    fun workflowStageEnum(): InvoiceWorkflowStage = InvoiceWorkflowStage.fromCode(workflowStage)
    fun parsedEditableLines(): List<ErpLineItem> = editableLineItems.map { ErpLineItem.fromRawMap(it) }
    fun remainingUsd(): Double = (netPayableUsd - paidUsd).coerceAtLeast(0.0)
    fun grossInvoiceUsd(): Double = subtotalUsd + ivaUsd
    fun hasSeniatWithholding(): Boolean = withholdingPercent > 0 && withholdingUsd > 0.0
    fun hasRefund(): Boolean = refundUsd > 0.0 || refundRef.isNotBlank()
    fun netDisbursedUsd(): Double = (paidUsd - refundUsd).coerceAtLeast(0.0)
}

enum class ErpActionPermission(
    val key: String,
    val label: String,
    val description: String
) {
    APPROVE_PURCHASES(
        key = "canApprovePurchases",
        label = "Aprobar o Rechazar Compras y Cotizaciones",
        description = "Autoriza órdenes de compra y aprueba o rechaza cotizaciones en revisión."
    ),
    RECEIVE_PURCHASES(
        key = "canReceivePurchases",
        label = "Recibir Mercancía de Compras (Kardex)",
        description = "Autoriza recibir órdenes aprobadas, actualizar stock e ingresar asientos al Kardex."
    ),
    PAY_INVOICES(
        key = "canPayInvoices",
        label = "Registrar Pagos y Reintegros",
        description = "Registra pagos en Cuentas por Pagar y habilita pagos/reintegros en Órdenes de Compra."
    ),
    VOID_NOTES(
        key = "canVoidNotes",
        label = "Anular Notas de Entrega y Retorno",
        description = "Permite anular notas emitidas y revertir movimientos de inventario."
    ),
    MANAGE_CATALOGS(
        key = "canManageCatalogs",
        label = "Editar Catálogos, Precios y Activos",
        description = "Crea y actualiza productos, proveedores, clientes, precios y mobiliario."
    ),
    MANAGE_MAINTENANCE(
        key = "canManageMaintenance",
        label = "Gestionar Maquinarias y Mantenimiento",
        description = "Programa traslados, retiros y ejecución técnica de maquinarias."
    ),
    MANAGE_QUOTES(
        key = "canManageQuotes",
        label = "Crear y Enviar Cotizaciones",
        description = "Arma cotizaciones de compra, carga stock bajo y envía a aprobación."
    ),
    MANAGE_SALES(
        key = "canManageSales",
        label = "Gestionar Ventas y Propuestas",
        description = "Administra propuestas comerciales, licitaciones y cotizaciones a clientes."
    ),
    EXPORT_DATA(
        key = "canExportData",
        label = "Exportar Documentos PDF y Reportes",
        description = "Genera reportes en formato PDF y hojas de cálculo."
    )
}

data class RoleOption(
    val code: String,
    val label: String,
    val description: String,
    val isCustom: Boolean
)

@Keep
@IgnoreExtraProperties
data class CustomRoleDefinition(
    val code: String = "",
    val label: String = "",
    val description: String = "",
    val allowedModules: List<String> = emptyList(),
    val canApprovePurchases: Boolean = false,
    val canReceivePurchases: Boolean = false,
    val canPayInvoices: Boolean = false,
    val canVoidNotes: Boolean = false,
    val canManageCatalogs: Boolean = false,
    val canManageMaintenance: Boolean = false,
    val canManageQuotes: Boolean = false,
    val canManageSales: Boolean = false,
    val canExportData: Boolean = true
) {
    fun hasAction(action: ErpActionPermission): Boolean = when (action) {
        ErpActionPermission.APPROVE_PURCHASES -> canApprovePurchases
        ErpActionPermission.RECEIVE_PURCHASES -> canReceivePurchases
        ErpActionPermission.PAY_INVOICES -> canPayInvoices
        ErpActionPermission.VOID_NOTES -> canVoidNotes
        ErpActionPermission.MANAGE_CATALOGS -> canManageCatalogs
        ErpActionPermission.MANAGE_MAINTENANCE -> canManageMaintenance
        ErpActionPermission.MANAGE_QUOTES -> canManageQuotes
        ErpActionPermission.MANAGE_SALES -> canManageSales
        ErpActionPermission.EXPORT_DATA -> canExportData
    }

    fun grantedActions(): Set<ErpActionPermission> =
        ErpActionPermission.entries.filter { hasAction(it) }.toSet()

    fun toMap(): Map<String, Any> = mapOf(
        "code" to code,
        "label" to label,
        "description" to description,
        "allowedModules" to (allowedModules + ErpModuleKey.DASHBOARD.code).distinct(),
        "canApprovePurchases" to canApprovePurchases,
        "canReceivePurchases" to canReceivePurchases,
        "canPayInvoices" to canPayInvoices,
        "canVoidNotes" to canVoidNotes,
        "canManageCatalogs" to canManageCatalogs,
        "canManageMaintenance" to canManageMaintenance,
        "canManageQuotes" to canManageQuotes,
        "canManageSales" to canManageSales,
        "canExportData" to canExportData
    )
}

enum class ErpUserRole(
    val code: String,
    val label: String,
    val shortLabel: String,
    val description: String,
    val canApprovePurchases: Boolean,
    val canPayInvoices: Boolean,
    val canVoidNotes: Boolean,
    val canManageCatalogs: Boolean,
    val canManageMaintenance: Boolean,
    val canReceivePurchases: Boolean = false
) {
    GERENCIA(
        code = "GERENCIA",
        label = "Gerencia General",
        shortLabel = "Gerencia",
        description = "Control total: aprobación exclusiva de compras, pagos de Cuentas por Pagar, anulaciones y auditoría.",
        canApprovePurchases = true,
        canPayInvoices = true,
        canVoidNotes = true,
        canManageCatalogs = true,
        canManageMaintenance = true,
        canReceivePurchases = true
    ),
    ADMINISTRACION(
        code = "ADMINISTRACION",
        label = "Administración y Finanzas",
        shortLabel = "Administración",
        description = "Gestión de Cuentas por Pagar, solicitudes de pago, recepción de compras, retenciones, facturación y contabilidad.",
        canApprovePurchases = false,
        canPayInvoices = true,
        canVoidNotes = true,
        canManageCatalogs = true,
        canManageMaintenance = false,
        canReceivePurchases = true
    ),
    COMPRAS(
        code = "COMPRAS",
        label = "Analista de Compras",
        shortLabel = "Compras",
        description = "Proyección de demanda, cotizador multi-proveedor, órdenes de compra, pagos de OC y registro de facturas.",
        canApprovePurchases = false,
        canPayInvoices = false,
        canVoidNotes = false,
        canManageCatalogs = true,
        canManageMaintenance = false,
        canReceivePurchases = false
    ),
    ALMACEN(
        code = "ALMACEN",
        label = "Jefe de Almacén y Seguridad",
        shortLabel = "Almacén",
        description = "Kardex, notas de entrega, recepciones de Órdenes de Compra, dotaciones EPP y traslados.",
        canApprovePurchases = false,
        canPayInvoices = false,
        canVoidNotes = false,
        canManageCatalogs = true,
        canManageMaintenance = false,
        canReceivePurchases = true
    ),
    MANTENIMIENTO(
        code = "MANTENIMIENTO",
        label = "Coordinación de Mantenimiento",
        shortLabel = "Mantenimiento",
        description = "Flota de maquinarias, notas de traslado o retiro y ejecución del cronograma técnico.",
        canApprovePurchases = false,
        canPayInvoices = false,
        canVoidNotes = false,
        canManageCatalogs = false,
        canManageMaintenance = true
    ),
    OPERACIONES(
        code = "OPERACIONES",
        label = "Líder y Coordinación de Operaciones",
        shortLabel = "Operaciones",
        description = "Supervisión de líderes de proyecto, reportes de servicio, asistencia e incidencias.",
        canApprovePurchases = false,
        canPayInvoices = false,
        canVoidNotes = false,
        canManageCatalogs = false,
        canManageMaintenance = false
    ),
    VENTAS(
        code = "VENTAS",
        label = "Ventas y Comercialización",
        shortLabel = "Ventas",
        description = "Embudo comercial, licitaciones, propuestas de servicio y ventas directas.",
        canApprovePurchases = false,
        canPayInvoices = false,
        canVoidNotes = false,
        canManageCatalogs = false,
        canManageMaintenance = false
    ),
    RRHH(
        code = "RRHH",
        label = "Nómina y Talento Humano",
        shortLabel = "Talento Humano",
        description = "Gestión de nómina por cliente, reclutamiento y dotaciones EPP.",
        canApprovePurchases = false,
        canPayInvoices = false,
        canVoidNotes = false,
        canManageCatalogs = false,
        canManageMaintenance = false
    ),
    TRANSPORTE(
        code = "TRANSPORTE",
        label = "Chofer y Transporte",
        shortLabel = "Transporte",
        description = "Control de rutas, vehículos, salidas y llegadas con mapa y entregas.",
        canApprovePurchases = false,
        canPayInvoices = false,
        canVoidNotes = false,
        canManageCatalogs = false,
        canManageMaintenance = false
    ),
    PRODUCCION(
        code = "PRODUCCION",
        label = "Jefe y Operador de Planta",
        shortLabel = "Producción",
        description = "Fórmulas BOM, Órdenes de Producción, consumo FEFO y control de mermas.",
        canApprovePurchases = false,
        canPayInvoices = false,
        canVoidNotes = false,
        canManageCatalogs = true,
        canManageMaintenance = false
    ),
    CALIDAD(
        code = "CALIDAD",
        label = "Inspector de Calidad QA",
        shortLabel = "Calidad QA",
        description = "Inspecciones de lotes, liberación o cuarentena QA, COA y trazabilidad Recall.",
        canApprovePurchases = false,
        canPayInvoices = false,
        canVoidNotes = false,
        canManageCatalogs = false,
        canManageMaintenance = false
    ),
    CAJERO(
        code = "CAJERO",
        label = "Cajero / Mostrador POS",
        shortLabel = "Cajero",
        description = "Apertura y Cierre Z de caja bimoneda, facturación rápida y envases retornables.",
        canApprovePurchases = false,
        canPayInvoices = false,
        canVoidNotes = false,
        canManageCatalogs = false,
        canManageMaintenance = false
    ),
    MESERO(
        code = "MESERO",
        label = "Mesero / Comandas Salón",
        shortLabel = "Mesero",
        description = "Toma de pedidos en mesas, envío de comandas KDS y cierre de cuenta sin acceso financiero.",
        canApprovePurchases = false,
        canPayInvoices = false,
        canVoidNotes = false,
        canManageCatalogs = false,
        canManageMaintenance = false
    );

    fun hasAction(action: ErpActionPermission): Boolean = when (action) {
        ErpActionPermission.APPROVE_PURCHASES -> canApprovePurchases
        ErpActionPermission.RECEIVE_PURCHASES -> canReceivePurchases
        ErpActionPermission.PAY_INVOICES -> canPayInvoices
        ErpActionPermission.VOID_NOTES -> canVoidNotes
        ErpActionPermission.MANAGE_CATALOGS -> canManageCatalogs
        ErpActionPermission.MANAGE_MAINTENANCE -> canManageMaintenance
        ErpActionPermission.MANAGE_QUOTES -> this == GERENCIA || this == ADMINISTRACION || this == COMPRAS || this == VENTAS
        ErpActionPermission.MANAGE_SALES -> this == GERENCIA || this == ADMINISTRACION || this == VENTAS
        ErpActionPermission.EXPORT_DATA -> true
    }

    fun defaultModuleCodes(): List<String> = when (this) {
        GERENCIA -> ErpModuleKey.entries.map { it.code }
        ADMINISTRACION -> listOf(
            ErpModuleKey.DASHBOARD, ErpModuleKey.PURCHASES, ErpModuleKey.FINANCE,
            ErpModuleKey.CATALOGS, ErpModuleKey.NOTES, ErpModuleKey.NOTE_EDITOR,
            ErpModuleKey.HR_PAYROLL, ErpModuleKey.RECEPTION, ErpModuleKey.SALES,
            ErpModuleKey.GROUP_LOANS, ErpModuleKey.TEAM_AUDIT,
            ErpModuleKey.DISTRIBUTION_DSD, ErpModuleKey.RETURNABLES_ASSETS, ErpModuleKey.POS_HORECA
        ).map { it.code }
        COMPRAS -> listOf(
            ErpModuleKey.DASHBOARD, ErpModuleKey.PURCHASES, ErpModuleKey.CATALOGS,
            ErpModuleKey.INVENTORY, ErpModuleKey.NOTE_EDITOR, ErpModuleKey.TRANSPORT,
            ErpModuleKey.WAREHOUSES_BATCHES
        ).map { it.code }
        ALMACEN -> listOf(
            ErpModuleKey.DASHBOARD, ErpModuleKey.INVENTORY, ErpModuleKey.NOTES,
            ErpModuleKey.NOTE_EDITOR, ErpModuleKey.EPP, ErpModuleKey.CATALOGS,
            ErpModuleKey.GROUP_LOANS, ErpModuleKey.TRANSPORT, ErpModuleKey.RECEPTION,
            ErpModuleKey.WAREHOUSES_BATCHES, ErpModuleKey.DISTRIBUTION_DSD, ErpModuleKey.RETURNABLES_ASSETS
        ).map { it.code }
        MANTENIMIENTO -> listOf(
            ErpModuleKey.DASHBOARD, ErpModuleKey.MACHINERY, ErpModuleKey.OPERATIONS,
            ErpModuleKey.NOTE_EDITOR, ErpModuleKey.RETURNABLES_ASSETS
        ).map { it.code }
        OPERACIONES -> listOf(
            ErpModuleKey.DASHBOARD, ErpModuleKey.OPERATIONS, ErpModuleKey.NOTES,
            ErpModuleKey.EPP, ErpModuleKey.MACHINERY, ErpModuleKey.GROUP_LOANS, ErpModuleKey.TRANSPORT, ErpModuleKey.RECEPTION
        ).map { it.code }
        VENTAS -> listOf(
            ErpModuleKey.DASHBOARD, ErpModuleKey.SALES, ErpModuleKey.CATALOGS,
            ErpModuleKey.NOTE_EDITOR, ErpModuleKey.DISTRIBUTION_DSD, ErpModuleKey.RETURNABLES_ASSETS,
            ErpModuleKey.POS_HORECA
        ).map { it.code }
        RRHH -> listOf(
            ErpModuleKey.DASHBOARD, ErpModuleKey.HR_PAYROLL, ErpModuleKey.RECEPTION, ErpModuleKey.EPP,
            ErpModuleKey.OPERATIONS, ErpModuleKey.GROUP_LOANS
        ).map { it.code }
        TRANSPORTE -> listOf(
            ErpModuleKey.DASHBOARD, ErpModuleKey.TRANSPORT, ErpModuleKey.RECEPTION,
            ErpModuleKey.NOTES, ErpModuleKey.GROUP_LOANS,
            ErpModuleKey.DISTRIBUTION_DSD, ErpModuleKey.RETURNABLES_ASSETS
        ).map { it.code }
        PRODUCCION -> listOf(
            ErpModuleKey.DASHBOARD, ErpModuleKey.INVENTORY, ErpModuleKey.CATALOGS,
            ErpModuleKey.WAREHOUSES_BATCHES, ErpModuleKey.MANUFACTURING, ErpModuleKey.MACHINERY
        ).map { it.code }
        CALIDAD -> listOf(
            ErpModuleKey.DASHBOARD, ErpModuleKey.INVENTORY, ErpModuleKey.CATALOGS,
            ErpModuleKey.WAREHOUSES_BATCHES, ErpModuleKey.MANUFACTURING
        ).map { it.code }
        CAJERO -> listOf(
            ErpModuleKey.DASHBOARD, ErpModuleKey.POS_HORECA
        ).map { it.code }
        MESERO -> listOf(
            ErpModuleKey.DASHBOARD, ErpModuleKey.POS_HORECA
        ).map { it.code }
    }

    companion object {
        fun fromCode(raw: String?): ErpUserRole =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: GERENCIA
    }
}

@Keep
@IgnoreExtraProperties
data class AuditLogEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val module: String = "",
    val action: String = "",
    val documentRef: String = "",
    val summary: String = "",
    val actorName: String = "",
    val actorRole: String = ErpUserRole.GERENCIA.code,
    val snapshotCollection: String = "",
    val snapshotDocId: String = "",
    val snapshotJson: String = "",
    val restorable: Boolean = false,
    val restoredAt: String = "",
    val restoredBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun roleEnum(): ErpUserRole = ErpUserRole.fromCode(actorRole)
    fun hasSnapshot(): Boolean = snapshotJson.isNotBlank()
    fun isRestored(): Boolean = restoredAt.isNotBlank()
    fun canRestore(): Boolean = restorable && snapshotCollection.isNotBlank() && snapshotJson.isNotBlank() && !isRestored()
}

// --- PHASE 6: MULTI-USER SHARED WORKSPACES & CUSTOM INVITE CODES / QR ---

@Keep
@IgnoreExtraProperties
data class SharedWorkspace(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val description: String = "",
    val ownerName: String = "",
    val memberUids: List<String> = emptyList(),
    val memberRoles: Map<String, String> = emptyMap(),
    val memberNames: Map<String, String> = emptyMap(),
    val memberEmails: Map<String, String> = emptyMap(),
    val memberCompanyIds: Map<String, String> = emptyMap(),
    val blockedUids: List<String> = emptyList(),
    val blockedEmails: List<String> = emptyList(),
    val rolePermissions: Map<String, List<String>> = emptyMap(),
    val customRoles: Map<String, CustomRoleDefinition> = emptyMap(),
    val securityPinHash: String = "",
    val hasSecurityPin: Boolean = false,
    val lastJoinCode: String = "",
    val active: Boolean = true,
    val industryProfile: String = "",
    val enabledModules: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun roleForUser(uid: String): ErpUserRole =
        ErpUserRole.fromCode(memberRoles[uid])

    fun roleCodeForUser(uid: String): String =
        memberRoles[uid]?.trim()?.uppercase(java.util.Locale.ROOT)?.ifBlank { null }
            ?: if (isOwner(uid)) ErpUserRole.GERENCIA.code else ErpUserRole.ALMACEN.code

    fun companyIdForUser(uid: String): String = memberCompanyIds[uid]?.trim().orEmpty()

    fun isOwner(uid: String): Boolean = ownerUid == uid

    fun hasConfiguredPin(): Boolean = hasSecurityPin || securityPinHash.isNotBlank()

    fun verifyPin(rawPin: String): Boolean {
        if (securityPinHash.isBlank()) return false
        return ProjectSecurityHelper.hashPin(id, rawPin) == securityPinHash
    }

    fun isUserBlocked(uid: String, email: String): Boolean {
        val cleanEmail = email.trim().lowercase()
        return uid in blockedUids || (cleanEmail.isNotBlank() && blockedEmails.any { it.equals(cleanEmail, ignoreCase = true) })
    }

    fun isCustomRoleCode(code: String): Boolean =
        code.trim().uppercase(java.util.Locale.ROOT).startsWith("CUSTOM_")

    fun customRoleForCode(code: String): CustomRoleDefinition? {
        val clean = code.trim().uppercase(java.util.Locale.ROOT)
        return customRoles[clean] ?: customRoles.values.firstOrNull { it.code.equals(clean, ignoreCase = true) }
    }

    fun roleLabelForCode(code: String): String {
        val custom = customRoleForCode(code)
        if (custom != null && custom.label.isNotBlank()) return custom.label
        val clean = code.trim()
        return ErpUserRole.entries.firstOrNull { it.code.equals(clean, ignoreCase = true) }?.label
            ?: clean.ifBlank { ErpUserRole.ALMACEN.label }
    }

    fun roleShortLabelForCode(code: String): String {
        val custom = customRoleForCode(code)
        if (custom != null && custom.label.isNotBlank()) return custom.label
        val clean = code.trim()
        return ErpUserRole.entries.firstOrNull { it.code.equals(clean, ignoreCase = true) }?.shortLabel
            ?: clean.ifBlank { ErpUserRole.ALMACEN.shortLabel }
    }

    fun allRoleOptions(): List<RoleOption> {
        val builtIn = ErpUserRole.entries.map {
            RoleOption(code = it.code, label = it.label, description = it.description, isCustom = false)
        }
        val custom = customRoles.values
            .filter { it.code.isNotBlank() && it.label.isNotBlank() }
            .sortedBy { it.label.lowercase(java.util.Locale.ROOT) }
            .map {
                RoleOption(
                    code = it.code.uppercase(java.util.Locale.ROOT),
                    label = it.label,
                    description = it.description.ifBlank { "Rol personalizado con permisos configurados." },
                    isCustom = true
                )
            }
        return builtIn + custom
    }

    fun allowedModuleCodesForRoleCode(roleCode: String): Set<String> {
        val clean = roleCode.trim().uppercase(java.util.Locale.ROOT)
        if (clean == ErpUserRole.GERENCIA.code) return ErpModuleKey.entries.map { it.code }.toSet()
        val custom = customRoleForCode(clean)
        if (custom != null) {
            return (custom.allowedModules + ErpModuleKey.DASHBOARD.code).toSet()
        }
        val configured = rolePermissions[clean]
        if (!configured.isNullOrEmpty()) {
            return (configured + ErpModuleKey.DASHBOARD.code).toSet()
        }
        val builtIn = ErpUserRole.entries.firstOrNull { it.code.equals(clean, ignoreCase = true) }
        return builtIn?.defaultModuleCodes()?.toSet() ?: setOf(ErpModuleKey.DASHBOARD.code)
    }

    fun allowedModuleCodesForRole(role: ErpUserRole): Set<String> =
        allowedModuleCodesForRoleCode(role.code)

    fun allowedModuleCodesForUser(uid: String): Set<String> {
        if (isOwner(uid)) return ErpModuleKey.entries.map { it.code }.toSet()
        return allowedModuleCodesForRoleCode(roleCodeForUser(uid))
    }

    fun hasActionPermission(roleCode: String, isOwnerUser: Boolean, action: ErpActionPermission): Boolean {
        if (isOwnerUser) return true
        val clean = roleCode.trim().uppercase(java.util.Locale.ROOT)
        if (clean == ErpUserRole.GERENCIA.code) return true
        val custom = customRoleForCode(clean)
        if (custom != null) return custom.hasAction(action)
        val builtIn = ErpUserRole.entries.firstOrNull { it.code.equals(clean, ignoreCase = true) } ?: return false
        return builtIn.hasAction(action)
    }

    fun canPayPurchaseOrders(roleCode: String, isOwnerUser: Boolean): Boolean {
        if (isOwnerUser) return true
        val clean = roleCode.trim().uppercase(java.util.Locale.ROOT)
        if (clean == ErpUserRole.GERENCIA.code ||
            clean == ErpUserRole.ADMINISTRACION.code ||
            clean == ErpUserRole.COMPRAS.code
        ) return true
        return customRoleForCode(clean)?.canPayInvoices == true
    }

    fun parsedMembers(): List<WorkspaceMember> {
        val allUids = (listOf(ownerUid) + memberUids + memberNames.keys + memberRoles.keys)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        return allUids.map { uid ->
            val roleCode = roleCodeForUser(uid)
            WorkspaceMember(
                uid = uid,
                displayName = memberNames[uid]?.trim()?.ifBlank { null }
                    ?: if (uid == ownerUid) ownerName.ifBlank { "Gerencia" } else memberEmails[uid]?.substringBefore('@').orEmpty(),
                email = memberEmails[uid]?.trim().orEmpty(),
                roleCode = roleCode,
                roleLabel = roleLabelForCode(roleCode)
            )
        }
    }
}

@Keep
data class WorkspaceMember(
    val uid: String = "",
    val displayName: String = "",
    val email: String = "",
    val roleCode: String = ErpUserRole.ALMACEN.code,
    val roleLabel: String = ErpUserRole.ALMACEN.label
)

@Keep
@IgnoreExtraProperties
data class WorkspaceInviteCode(
    @DocumentId val id: String = "",
    val code: String = "",
    val workspaceId: String = "",
    val workspaceName: String = "",
    val companyId: String = "",
    val companyName: String = "",
    val ownerUid: String = "",
    val assignedRole: String = ErpUserRole.ALMACEN.code,
    val label: String = "",
    val areaPosition: String = "",
    val active: Boolean = true,
    val maxUses: Int = 25,
    val usedCount: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun roleEnum(): ErpUserRole = ErpUserRole.fromCode(assignedRole)
    fun roleLabel(workspace: SharedWorkspace? = null): String =
        workspace?.roleLabelForCode(assignedRole)
            ?: ErpUserRole.entries.firstOrNull { it.code.equals(assignedRole.trim(), ignoreCase = true) }?.label
            ?: assignedRole.ifBlank { ErpUserRole.ALMACEN.label }
    fun remainingUses(): Int = (maxUses - usedCount).coerceAtLeast(0)
    fun qrPayload(): String = "KALPE:JOIN:$code"
}

// --- SPECIAL / NON-FIXED SERVICES ---

enum class SpecialServiceStatus(val code: String, val label: String) {
    COTIZADO("COTIZADO", "Cotizado"),
    PROGRAMADO("PROGRAMADO", "Programado"),
    EN_EJECUCION("EN_EJECUCION", "En Ejecución"),
    COMPLETADO("COMPLETADO", "Completado"),
    FACTURADO("FACTURADO", "Facturado"),
    CANCELADO("CANCELADO", "Cancelado");

    companion object {
        fun fromCode(raw: String?): SpecialServiceStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: PROGRAMADO
    }
}

@Keep
@IgnoreExtraProperties
data class SpecialService(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val serviceCode: String = "",
    val clientName: String = "",
    val siteLocation: String = "",
    val siteMapsUrl: String = "",
    val siteLatitude: Double = 0.0,
    val siteLongitude: Double = 0.0,
    val serviceDescription: String = "",
    val scheduledDate: String = "",
    val durationDays: Int = 1,
    val endDate: String = "",
    val supervisorName: String = "",
    val linkedSalesId: String = "",
    val linkedSalesCode: String = "",
    val transportModality: String = "",
    val assignedWorkers: List<Map<String, Any>> = emptyList(),
    val assignedMachineryIds: List<String> = emptyList(),
    val assignedMachinerySummary: String = "",
    val dispatchedItems: List<Map<String, Any>> = emptyList(),
    val returnedItems: List<Map<String, Any>> = emptyList(),
    val missingObservation: String = "",
    val dispatchedNoteId: String = "",
    val returnClosed: Boolean = false,
    val estimatedCostUsd: Double = 0.0,
    val billedAmountUsd: Double = 0.0,
    val status: String = SpecialServiceStatus.PROGRAMADO.code,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): SpecialServiceStatus = SpecialServiceStatus.fromCode(status)
    fun estimatedMarginUsd(): Double = billedAmountUsd - estimatedCostUsd
    fun parsedWorkers(): List<AssignedWorkerRef> = assignedWorkers.map { AssignedWorkerRef.fromRawMap(it) }
    fun parsedDispatchedItems(): List<ErpLineItem> = dispatchedItems.map { ErpLineItem.fromRawMap(it) }
    fun parsedReturnedItems(): List<ErpLineItem> = returnedItems.map { ErpLineItem.fromRawMap(it) }

    fun remainingDaysFrom(todayIso: String): Int? {
        if (endDate.length < 10 || todayIso.length < 10) return null
        return runCatching {
            val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            val end = sdf.parse(endDate.take(10))?.time ?: return null
            val today = sdf.parse(todayIso.take(10))?.time ?: return null
            ((end - today) / 86_400_000L).toInt()
        }.getOrNull()
    }

    fun countdownLabel(todayIso: String): String {
        if (statusEnum() == SpecialServiceStatus.COMPLETADO || statusEnum() == SpecialServiceStatus.FACTURADO) {
            return "Finalizado"
        }
        if (statusEnum() == SpecialServiceStatus.CANCELADO) return "Cancelado"
        val rem = remainingDaysFrom(todayIso) ?: return "${durationDays.coerceAtLeast(1)} día(s)"
        return when {
            rem > 1 -> "Faltan $rem días"
            rem == 1 -> "Falta 1 día"
            rem == 0 -> "Vence hoy"
            else -> "Vencido hace ${-rem} día(s)"
        }
    }
}

enum class SpecialInventoryStatus(val code: String, val label: String) {
    DISPONIBLE("DISPONIBLE", "Disponible"),
    EN_SERVICIO("EN_SERVICIO", "En servicio"),
    EN_REVISION("EN_REVISION", "En revisión");

    companion object {
        fun fromCode(raw: String?): SpecialInventoryStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: DISPONIBLE
    }
}

/**
 * Reusable and returnable pool of materials, tools, and operational equipment
 * dedicated to Special Services and Delivery/Return notes.
 */
@Keep
@IgnoreExtraProperties
data class SpecialServiceInventoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val code: String = "",
    val name: String = "",
    val category: String = "Equipos y Materiales",
    val uom: String = "UND",
    val totalQuantity: Double = 0.0,
    val availableQuantity: Double = 0.0,
    val unitValueUsd: Double = 0.0,
    val conditionStatus: String = SpecialInventoryStatus.DISPONIBLE.code,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): SpecialInventoryStatus = SpecialInventoryStatus.fromCode(conditionStatus)
    fun inServiceQuantity(): Double = (totalQuantity - availableQuantity).coerceAtLeast(0.0)
}

enum class AccessRequestStatus(val code: String, val label: String) {
    PENDIENTE("PENDIENTE", "Pendiente de Aprobación"),
    APROBADA("APROBADA", "Aprobada"),
    RECHAZADA("RECHAZADA", "Rechazada");

    companion object {
        fun fromCode(raw: String?): AccessRequestStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: PENDIENTE
    }
}

@Keep
@IgnoreExtraProperties
data class WorkspaceAccessRequest(
    @DocumentId val id: String = "",
    val workspaceId: String = "",
    val workspaceName: String = "",
    val companyId: String = "",
    val companyName: String = "",
    val ownerUid: String = "",
    val applicantUid: String = "",
    val applicantEmail: String = "",
    val applicantName: String = "",
    val inviteCode: String = "",
    val requestedRole: String = ErpUserRole.ALMACEN.code,
    val status: String = AccessRequestStatus.PENDIENTE.code,
    val assignedUsername: String = "",
    val rejectionReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): AccessRequestStatus = AccessRequestStatus.fromCode(status)
    fun roleEnum(): ErpUserRole = ErpUserRole.fromCode(requestedRole)
    fun roleLabel(workspace: SharedWorkspace? = null): String =
        workspace?.roleLabelForCode(requestedRole)
            ?: ErpUserRole.entries.firstOrNull { it.code.equals(requestedRole.trim(), ignoreCase = true) }?.label
            ?: requestedRole.ifBlank { ErpUserRole.ALMACEN.label }
}

@Keep
@IgnoreExtraProperties
data class WorkspaceMemberCredential(
    @DocumentId val id: String = "",
    val workspaceId: String = "",
    val companyId: String = "",
    val companyName: String = "",
    val memberUid: String = "",
    val memberEmail: String = "",
    val memberName: String = "",
    val username: String = "",
    val passwordSalt: String = "",
    val passwordHash: String = "",
    val assignedRole: String = ErpUserRole.ALMACEN.code,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun roleEnum(): ErpUserRole = ErpUserRole.fromCode(assignedRole)
    fun roleLabel(workspace: SharedWorkspace? = null): String =
        workspace?.roleLabelForCode(assignedRole)
            ?: ErpUserRole.entries.firstOrNull { it.code.equals(assignedRole.trim(), ignoreCase = true) }?.label
            ?: assignedRole.ifBlank { ErpUserRole.ALMACEN.label }
}

enum class QuoteDraftStatus(val code: String, val label: String) {
    EN_PROCESO("EN_PROCESO", "En Proceso"),
    POR_APROBACION("POR_APROBACION", "Por Aprobación"),
    APROBADA("APROBADA", "Aprobada"),
    RECHAZADA("RECHAZADA", "Rechazada"),
    CANCELADA("CANCELADA", "Cancelada");

    companion object {
        fun fromCode(raw: String?): QuoteDraftStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: EN_PROCESO
    }
}

data class QuoteDraftItemPayload(
    val productId: String = "",
    val sku: String = "",
    val description: String = "",
    val uom: String = "UND",
    val quantity: Double = 1.0,
    val selectedSupplierId: String = "",
    val selectedSupplierName: String = "",
    val unitBasePriceUsd: Double = 0.0,
    val manualSelection: Boolean = false,
    val observation: String = "",
    val presentation: String = "",
    val packUnits: Double = 1.0,
    val ivaPercent: Int = 16
) {
    fun toMap(): Map<String, Any> = buildMap {
        put("productId", productId)
        put("sku", sku)
        put("description", description)
        put("uom", uom)
        put("quantity", quantity)
        put("selectedSupplierId", selectedSupplierId)
        if (selectedSupplierName.isNotBlank()) put("selectedSupplierName", selectedSupplierName)
        put("unitBasePriceUsd", unitBasePriceUsd)
        put("manualSelection", manualSelection)
        if (observation.isNotBlank()) put("observation", observation.trim().take(240))
        if (presentation.isNotBlank()) put("presentation", presentation.trim().take(80))
        if (packUnits > 1.0) put("packUnits", packUnits)
        put("ivaPercent", ivaPercent)
    }

    companion object {
        fun fromRawMap(raw: Map<*, *>): QuoteDraftItemPayload = QuoteDraftItemPayload(
            productId = raw["productId"] as? String ?: "",
            sku = raw["sku"] as? String ?: "",
            description = raw["description"] as? String ?: "",
            uom = raw["uom"] as? String ?: "UND",
            quantity = (raw["quantity"] as? Number)?.toDouble() ?: 0.0,
            selectedSupplierId = raw["selectedSupplierId"] as? String ?: "",
            selectedSupplierName = raw["selectedSupplierName"] as? String ?: "",
            unitBasePriceUsd = (raw["unitBasePriceUsd"] as? Number)?.toDouble() ?: 0.0,
            manualSelection = raw["manualSelection"] as? Boolean ?: false,
            observation = raw["observation"] as? String ?: "",
            presentation = raw["presentation"] as? String ?: "",
            packUnits = (raw["packUnits"] as? Number)?.toDouble() ?: 1.0,
            ivaPercent = (raw["ivaPercent"] as? Number)?.toInt() ?: 16
        )
    }
}

@Keep
@IgnoreExtraProperties
data class QuoteDraftDocument(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val quoteCode: String = "",
    val title: String = "",
    val status: String = QuoteDraftStatus.EN_PROCESO.code,
    val batchMode: String = QuoteBatchMode.PUNTUAL.name,
    val requesterName: String = "",
    val observation: String = "",
    val items: List<Map<String, Any>> = emptyList(),
    val subtotalUsd: Double = 0.0,
    val ivaUsd: Double = 0.0,
    val withholdingUsd: Double = 0.0,
    val totalUsd: Double = 0.0,
    val respectMinOrder: Boolean = true,
    val proximityWeight: Double = 0.30,
    val approverNotes: String = "",
    val rejectionReason: String = "",
    val cancelReason: String = "",
    val linkedPurchaseCodes: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): QuoteDraftStatus = QuoteDraftStatus.fromCode(status)

    fun batchModeEnum(): QuoteBatchMode =
        QuoteBatchMode.entries.firstOrNull { it.name.equals(batchMode.trim(), ignoreCase = true) }
            ?: QuoteBatchMode.PUNTUAL

    fun parsedItems(): List<QuoteDraftItemPayload> =
        items.map { QuoteDraftItemPayload.fromRawMap(it) }
}






