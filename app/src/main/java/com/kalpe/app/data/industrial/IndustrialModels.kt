package com.kalpe.app.data.industrial

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.SharedWorkspace
import kotlin.math.abs

/**
 * Modular system capability flags used to activate Industrial & DSD workflows per Company/Workspace
 * while keeping existing Servicios y Mantenimiento workspaces 100% unchanged by default.
 */
enum class KalpeSystemModule(val code: String, val label: String, val description: String) {
    CORE_ERP("CORE_ERP", "ERP Base (Compras, Finanzas, RRHH)", "Catálogos, Kardex, Compras, Cuentas por Pagar, Facturación y RRHH"),
    SERVICIOS_EPP("SERVICIOS_EPP", "Servicios y EPP (LOPCYMAT)", "Control de dotaciones EPP/uniformes, operaciones de campo y limpieza"),
    MAQUINARIA("MAQUINARIA", "Maquinarias y Mantenimiento", "Flota de equipos, traslados TR/RT y cronograma preventivo/correctivo"),
    MULTIALMACEN_FEFO("MULTIALMACEN_FEFO", "Multialmacén, UOM y Lotes FEFO", "Múltiples almacenes, conversiones UOM, traslados y caducidad FEFO"),
    MANUFACTURA_QA("MANUFACTURA_QA", "Manufactura BOM y Calidad QA", "Fórmulas, Órdenes de Producción, costeo real, QA y Recall por lote"),
    DISTRIBUCION_DSD("DISTRIBUCION_DSD", "Distribución y Preventa DSD", "Listas de precios, preventa por ruta, cargas de camión y liquidación"),
    ENVASES_COMODATO("ENVASES_COMODATO", "Envases Retornables y Comodatos", "Kardex de envases por cliente y equipos entregados en comodato"),
    POS_HORECA("POS_HORECA", "POS Mostrador HoReCa / Bimoneda", "Caja rápida bimoneda USD/Bs, mesas/KDS, recetas BOM y Cierre Z"),
    KALPE_MARKET("KALPE_MARKET", "Kálpe Market B2B", "Portal de proveedor y compras mayoristas B2B");

    companion object {
        val LEGACY_DEFAULT_MODULES: Set<String> = setOf(
            CORE_ERP.code,
            SERVICIOS_EPP.code,
            MAQUINARIA.code,
            KALPE_MARKET.code
        )

        fun fromCode(raw: String?): KalpeSystemModule? =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) }
    }
}

enum class IndustryProfile(
    val code: String,
    val label: String,
    val summary: String,
    val defaultModules: List<String>
) {
    SERVICIOS_MANTENIMIENTO(
        code = "SERVICIOS_MANTENIMIENTO",
        label = "Servicios y Mantenimiento",
        summary = "Contratos de limpieza/servicios, EPP LOPCYMAT, flota de maquinarias y ERP completo.",
        defaultModules = listOf(
            KalpeSystemModule.CORE_ERP.code,
            KalpeSystemModule.SERVICIOS_EPP.code,
            KalpeSystemModule.MAQUINARIA.code,
            KalpeSystemModule.KALPE_MARKET.code
        )
    ),
    MANUFACTURA_QUIMICA(
        code = "MANUFACTURA_QUIMICA",
        label = "Manufactura Química",
        summary = "Fórmulas BOM, compatibilidad química, UOMs, control de lotes, MSDS y QA/Recall.",
        defaultModules = listOf(
            KalpeSystemModule.CORE_ERP.code,
            KalpeSystemModule.MULTIALMACEN_FEFO.code,
            KalpeSystemModule.MANUFACTURA_QA.code,
            KalpeSystemModule.MAQUINARIA.code,
            KalpeSystemModule.KALPE_MARKET.code
        )
    ),
    ALIMENTOS_BEBIDAS(
        code = "ALIMENTOS_BEBIDAS",
        label = "Alimentos y Bebidas",
        summary = "Trazabilidad FEFO, cadena de frío, producción, preventa DSD y envases retornables.",
        defaultModules = listOf(
            KalpeSystemModule.CORE_ERP.code,
            KalpeSystemModule.MULTIALMACEN_FEFO.code,
            KalpeSystemModule.MANUFACTURA_QA.code,
            KalpeSystemModule.DISTRIBUCION_DSD.code,
            KalpeSystemModule.ENVASES_COMODATO.code,
            KalpeSystemModule.KALPE_MARKET.code
        )
    ),
    DISTRIBUIDORA_DSD(
        code = "DISTRIBUIDORA_DSD",
        label = "Distribuidora DSD",
        summary = "Listas de precios por canal, rutas de preventa, consolidación en camión y liquidación.",
        defaultModules = listOf(
            KalpeSystemModule.CORE_ERP.code,
            KalpeSystemModule.MULTIALMACEN_FEFO.code,
            KalpeSystemModule.DISTRIBUCION_DSD.code,
            KalpeSystemModule.ENVASES_COMODATO.code,
            KalpeSystemModule.KALPE_MARKET.code
        )
    ),
    COMERCIO_HORECA(
        code = "COMERCIO_HORECA",
        label = "Comercio y HoReCa",
        summary = "Panaderías, cafeterías, licorerías, bodegones y restaurantes: POS bimoneda, mesas/KDS y Cierre Z.",
        defaultModules = listOf(
            KalpeSystemModule.CORE_ERP.code,
            KalpeSystemModule.POS_HORECA.code,
            KalpeSystemModule.MULTIALMACEN_FEFO.code,
            KalpeSystemModule.MANUFACTURA_QA.code,
            KalpeSystemModule.ENVASES_COMODATO.code,
            KalpeSystemModule.KALPE_MARKET.code
        )
    ),
    MULTIGIRO(
        code = "MULTIGIRO",
        label = "Multigiro Integral",
        summary = "Todos los módulos operativos activos simultáneamente (Servicios + Planta + DSD + POS).",
        defaultModules = KalpeSystemModule.entries.map { it.code }
    );

    companion object {
        fun fromCode(raw: String?): IndustryProfile =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: SERVICIOS_MANTENIMIENTO
    }
}

object IndustryProfileResolver {
    fun resolveProfile(company: Company?, workspace: SharedWorkspace?): IndustryProfile {
        val raw = company?.industryProfile?.takeIf { it.isNotBlank() }
            ?: workspace?.industryProfile?.takeIf { it.isNotBlank() }
        return IndustryProfile.fromCode(raw)
    }

    fun resolveEnabledModules(company: Company?, workspace: SharedWorkspace?): Set<String> {
        val compMods = company?.enabledModules?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()
        if (compMods.isNotEmpty()) return compMods.toSet()
        val wsMods = workspace?.enabledModules?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()
        if (wsMods.isNotEmpty()) return wsMods.toSet()
        val rawProfile = company?.industryProfile?.takeIf { it.isNotBlank() }
            ?: workspace?.industryProfile?.takeIf { it.isNotBlank() }
        if (rawProfile != null) {
            return IndustryProfile.fromCode(rawProfile).defaultModules.toSet()
        }
        // Retrocompatibility: legacy companies without profile keep Servicios & Mantenimiento intact
        return KalpeSystemModule.LEGACY_DEFAULT_MODULES
    }

    fun isDestinationAllowedByIndustryProfile(moduleKeyCode: String, enabledModules: Set<String>): Boolean =
        when (moduleKeyCode) {
            "WAREHOUSES_BATCHES" -> KalpeSystemModule.MULTIALMACEN_FEFO.code in enabledModules
            "MANUFACTURING" -> KalpeSystemModule.MANUFACTURA_QA.code in enabledModules
            "DISTRIBUTION_DSD" -> KalpeSystemModule.DISTRIBUCION_DSD.code in enabledModules
            "RETURNABLES_ASSETS" -> KalpeSystemModule.ENVASES_COMODATO.code in enabledModules
            "POS_HORECA" -> KalpeSystemModule.POS_HORECA.code in enabledModules
            else -> true
        }
}

data class ProductIndustrialExtra(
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
    val sanitaryRegNo: String = ""
)

// ---------- PHASE I1: WAREHOUSES, TRANSFERS, UOM & FEFO BATCHES ----------

enum class WarehouseType(val code: String, val label: String) {
    PLANTA("PLANTA", "Planta de Manufactura"),
    CEDI("CEDI", "CEDI / Almacén Central"),
    MATERIA_PRIMA("MATERIA_PRIMA", "Materia Prima"),
    PRODUCTO_TERMINADO("PRODUCTO_TERMINADO", "Producto Terminado"),
    CUARENTENA("CUARENTENA", "Cuarentena / QA"),
    CAMION_MOVIL("CAMION_MOVIL", "Camión / Ruta Móvil"),
    RETORNO("RETORNO", "Almacén de Retornos");

    companion object {
        fun fromCode(raw: String?): WarehouseType = when (raw?.trim()?.uppercase()) {
            "CAMION_RUTA" -> CAMION_MOVIL
            else -> entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: CEDI
        }
    }
}

enum class HazardCompatibility(val code: String, val label: String) {
    GENERAL("GENERAL", "General / Neutro"),
    ACIDOS("ACIDOS", "Ácidos / Corrosivos"),
    ALCALINOS_CLORADOS("ALCALINOS_CLORADOS", "Alcalinos / Clorados"),
    INFLAMABLES("INFLAMABLES", "Inflamables / Solventes"),
    ALIMENTOS("ALIMENTOS", "Alimentos / Inocuo");

    companion object {
        fun fromCode(raw: String?): HazardCompatibility = when (raw?.trim()?.uppercase()) {
            "ALIMENTOS_SECO", "REFRIGERADO" -> ALIMENTOS
            else -> entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: GENERAL
        }
    }
}

@Keep
@IgnoreExtraProperties
data class Warehouse(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val code: String = "",
    val name: String = "",
    val warehouseType: String = WarehouseType.CEDI.code,
    val hazardCompatibility: String = HazardCompatibility.GENERAL.code,
    val temperatureControl: Boolean = false,
    val minTempC: Double? = null,
    val maxTempC: Double? = null,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val vehicleAssetId: String = "",
    val address: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun typeEnum(): WarehouseType = WarehouseType.fromCode(warehouseType)
    fun compatibilityEnum(): HazardCompatibility = HazardCompatibility.fromCode(hazardCompatibility)
}

enum class WarehouseTransferStatus(val code: String, val label: String) {
    EN_TRANSITO("EN_TRANSITO", "En Tránsito"),
    RECIBIDO("RECIBIDO", "Recibido"),
    CANCELADO("CANCELADO", "Cancelado");

    companion object {
        fun fromCode(raw: String?): WarehouseTransferStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: EN_TRANSITO
    }
}

@Keep
@IgnoreExtraProperties
data class WarehouseTransferItem(
    val productId: String = "",
    val productSku: String = "",
    val productName: String = "",
    val batchId: String = "",
    val batchCode: String = "",
    val uom: String = "UND",
    val quantity: Double = 0.0,
    val baseQuantity: Double = 0.0,
    val unitCostUsd: Double = 0.0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "productId" to productId,
        "productSku" to productSku,
        "productName" to productName,
        "batchId" to batchId,
        "batchCode" to batchCode,
        "uom" to uom,
        "quantity" to quantity,
        "baseQuantity" to baseQuantity,
        "unitCostUsd" to unitCostUsd
    )

    companion object {
        fun fromRawMap(raw: Map<*, *>): WarehouseTransferItem = WarehouseTransferItem(
            productId = raw["productId"] as? String ?: "",
            productSku = raw["productSku"] as? String ?: "",
            productName = raw["productName"] as? String ?: "",
            batchId = raw["batchId"] as? String ?: "",
            batchCode = raw["batchCode"] as? String ?: "",
            uom = raw["uom"] as? String ?: "UND",
            quantity = (raw["quantity"] as? Number)?.toDouble() ?: 0.0,
            baseQuantity = (raw["baseQuantity"] as? Number)?.toDouble() ?: 0.0,
            unitCostUsd = (raw["unitCostUsd"] as? Number)?.toDouble() ?: 0.0
        )
    }
}

@Keep
@IgnoreExtraProperties
data class WarehouseTransfer(
    @DocumentId val id: String = "",
    val companyId: String = "",
    val transferCode: String = "",
    val fromWarehouseId: String = "",
    val fromWarehouseName: String = "",
    val toWarehouseId: String = "",
    val toWarehouseName: String = "",
    val status: String = WarehouseTransferStatus.EN_TRANSITO.code,
    val items: List<Map<String, Any>> = emptyList(),
    val actorName: String = "",
    val notes: String = "",
    val transferDate: String = "",
    val receivedAt: String = "",
    val receivedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): WarehouseTransferStatus = WarehouseTransferStatus.fromCode(status)
    fun parsedItems(): List<WarehouseTransferItem> = items.map { WarehouseTransferItem.fromRawMap(it) }
}

enum class BatchSourceType(val code: String, val label: String) {
    COMPRA("COMPRA", "Compra a Proveedor"),
    PRODUCCION("PRODUCCION", "Producción Interna"),
    AJUSTE("AJUSTE", "Ajuste / Traslado / Inicial");

    companion object {
        fun fromCode(raw: String?): BatchSourceType = when (raw?.trim()?.uppercase()) {
            "TRASLADO" -> AJUSTE
            else -> entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: COMPRA
        }
    }
}

enum class BatchQaStatus(val code: String, val label: String) {
    CUARENTENA("CUARENTENA", "En Cuarentena / QA"),
    APROBADO("APROBADO", "Aprobado / Liberado"),
    RECHAZADO("RECHAZADO", "Rechazado"),
    VENCIDO("VENCIDO", "Vencido");

    companion object {
        fun fromCode(raw: String?): BatchQaStatus = when (raw?.trim()?.uppercase()) {
            "PENDIENTE_QA", "RETENIDO" -> CUARENTENA
            else -> entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: APROBADO
        }
    }
}

enum class BatchExpirySemaphore(val label: String) {
    VENCIDO("Vencido"),
    CRITICO_30D("Por Vencer <=30d"),
    PREVENTIVO_90D("Por Vencer <=90d"),
    VIGENTE("Vigente / >90d")
}

@Keep
@IgnoreExtraProperties
data class InventoryBatch(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val productId: String = "",
    val productSku: String = "",
    val productName: String = "",
    val warehouseId: String = "",
    val warehouseName: String = "",
    val batchCode: String = "",
    val supplierBatchCode: String = "",
    val sourceType: String = BatchSourceType.COMPRA.code,
    val sourceDocRef: String = "",
    val manufactureDate: String = "",
    val expirationDate: String = "",
    val initialQty: Double = 0.0,
    val availableQty: Double = 0.0,
    val reservedQty: Double = 0.0,
    val unitCostUsd: Double = 0.0,
    val qaStatus: String = BatchQaStatus.APROBADO.code,
    val coaUrl: String = "",
    val storageTempC: Double? = null,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun sourceEnum(): BatchSourceType = BatchSourceType.fromCode(sourceType)
    fun qaEnum(): BatchQaStatus = BatchQaStatus.fromCode(qaStatus)
    fun isDispatchable(todayIso: String): Boolean =
        qaEnum() == BatchQaStatus.APROBADO &&
            availableQty > 0.0 &&
            (expirationDate.isBlank() || expirationDate >= todayIso)
}

// ---------- PHASE I2: BOM FORMULAS, PRODUCTION ORDERS & QA / RECALL ----------

@Keep
@IgnoreExtraProperties
data class BomIngredient(
    val productId: String = "",
    val productSku: String = "",
    val productName: String = "",
    val quantity: Double = 0.0,
    val uom: String = "KG",
    val baseQuantity: Double = 0.0,
    val scrapAllowancePercent: Double = 0.0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "productId" to productId,
        "productSku" to productSku,
        "productName" to productName,
        "quantity" to quantity,
        "uom" to uom,
        "baseQuantity" to baseQuantity,
        "scrapAllowancePercent" to scrapAllowancePercent
    )

    companion object {
        fun fromRawMap(raw: Map<*, *>): BomIngredient = BomIngredient(
            productId = raw["productId"] as? String ?: "",
            productSku = raw["productSku"] as? String ?: "",
            productName = raw["productName"] as? String ?: "",
            quantity = (raw["quantity"] as? Number)?.toDouble() ?: 0.0,
            uom = raw["uom"] as? String ?: "KG",
            baseQuantity = (raw["baseQuantity"] as? Number)?.toDouble() ?: 0.0,
            scrapAllowancePercent = (raw["scrapAllowancePercent"] as? Number)?.toDouble() ?: 0.0
        )
    }
}

@Keep
@IgnoreExtraProperties
data class BomFormula(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val bomCode: String = "",
    val version: Int = 1,
    val outputProductId: String = "",
    val outputSku: String = "",
    val outputName: String = "",
    val outputQty: Double = 100.0,
    val outputUom: String = "L",
    val expectedYieldPercent: Double = 98.0,
    val estimatedLaborCostUsd: Double = 0.0,
    val estimatedOverheadCostUsd: Double = 0.0,
    val ingredients: List<Map<String, Any>> = emptyList(),
    val processSteps: List<String> = emptyList(),
    val safetyPpeNotes: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedIngredients(): List<BomIngredient> = ingredients.map { BomIngredient.fromRawMap(it) }
}

enum class ProductionOrderStatus(val code: String, val label: String) {
    PLANIFICADA("PLANIFICADA", "Planificada"),
    EN_PROCESO("EN_PROCESO", "En Proceso"),
    EN_CUARENTENA_QA("EN_CUARENTENA_QA", "En Cuarentena QA"),
    COMPLETADA("COMPLETADA", "Completada"),
    CANCELADA("CANCELADA", "Cancelada");

    companion object {
        fun fromCode(raw: String?): ProductionOrderStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: PLANIFICADA
    }
}

@Keep
@IgnoreExtraProperties
data class ProductionConsumedBatch(
    val ingredientProductId: String = "",
    val ingredientSku: String = "",
    val ingredientName: String = "",
    val batchId: String = "",
    val batchCode: String = "",
    val warehouseId: String = "",
    val consumedBaseQty: Double = 0.0,
    val unitCostUsd: Double = 0.0,
    val totalCostUsd: Double = 0.0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "ingredientProductId" to ingredientProductId,
        "ingredientSku" to ingredientSku,
        "ingredientName" to ingredientName,
        "batchId" to batchId,
        "batchCode" to batchCode,
        "warehouseId" to warehouseId,
        "consumedBaseQty" to consumedBaseQty,
        "unitCostUsd" to unitCostUsd,
        "totalCostUsd" to totalCostUsd
    )

    companion object {
        fun fromRawMap(raw: Map<*, *>): ProductionConsumedBatch = ProductionConsumedBatch(
            ingredientProductId = raw["ingredientProductId"] as? String ?: "",
            ingredientSku = raw["ingredientSku"] as? String ?: "",
            ingredientName = raw["ingredientName"] as? String ?: "",
            batchId = raw["batchId"] as? String ?: "",
            batchCode = raw["batchCode"] as? String ?: "",
            warehouseId = raw["warehouseId"] as? String ?: "",
            consumedBaseQty = (raw["consumedBaseQty"] as? Number)?.toDouble() ?: 0.0,
            unitCostUsd = (raw["unitCostUsd"] as? Number)?.toDouble() ?: 0.0,
            totalCostUsd = (raw["totalCostUsd"] as? Number)?.toDouble() ?: 0.0
        )
    }
}

@Keep
@IgnoreExtraProperties
data class ProductionOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val orderCode: String = "",
    val bomId: String = "",
    val bomVersion: Int = 1,
    val outputProductId: String = "",
    val outputSku: String = "",
    val outputName: String = "",
    val sourceWarehouseId: String = "",
    val targetWarehouseId: String = "",
    val plannedQty: Double = 0.0,
    val actualProducedQty: Double = 0.0,
    val scrapQty: Double = 0.0,
    val deviationReason: String = "",
    val outputBatchId: String = "",
    val batchCode: String = "",
    val expirationDate: String = "",
    val status: String = ProductionOrderStatus.PLANIFICADA.code,
    val consumedBatches: List<Map<String, Any>> = emptyList(),
    val totalMaterialCostUsd: Double = 0.0,
    val laborCostUsd: Double = 0.0,
    val overheadCostUsd: Double = 0.0,
    val actualUnitCostUsd: Double = 0.0,
    val plannedDate: String = "",
    val startedAt: String = "",
    val completedAt: String = "",
    val assignedOperatorName: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): ProductionOrderStatus = ProductionOrderStatus.fromCode(status)
    fun parsedConsumedBatches(): List<ProductionConsumedBatch> = consumedBatches.map { ProductionConsumedBatch.fromRawMap(it) }
}

enum class QaDecision(val code: String, val label: String) {
    APROBADO("APROBADO", "Aprobado / Liberar Lote"),
    RETENIDO("RETENIDO", "Retenido / Cuarentena"),
    RECHAZADO("RECHAZADO", "Rechazado / Merma");

    companion object {
        fun fromCode(raw: String?): QaDecision =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: RETENIDO
    }
}

@Keep
@IgnoreExtraProperties
data class QaParameterMeasurement(
    val parameterName: String = "",
    val expectedSpec: String = "",
    val measuredValue: String = "",
    val passed: Boolean = true
) {
    fun toMap(): Map<String, Any> = mapOf(
        "parameterName" to parameterName,
        "expectedSpec" to expectedSpec,
        "measuredValue" to measuredValue,
        "passed" to passed
    )

    companion object {
        fun fromRawMap(raw: Map<*, *>): QaParameterMeasurement = QaParameterMeasurement(
            parameterName = raw["parameterName"] as? String ?: "",
            expectedSpec = raw["expectedSpec"] as? String ?: "",
            measuredValue = raw["measuredValue"] as? String ?: "",
            passed = raw["passed"] as? Boolean ?: true
        )
    }
}

@Keep
@IgnoreExtraProperties
data class QaInspection(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val inspectionCode: String = "",
    val batchId: String = "",
    val batchCode: String = "",
    val productId: String = "",
    val productSku: String = "",
    val productName: String = "",
    val productionOrderId: String = "",
    val productionOrderCode: String = "",
    val inspectorName: String = "",
    val inspectionDate: String = "",
    val parameters: List<Map<String, Any>> = emptyList(),
    val decision: String = QaDecision.APROBADO.code,
    val coaDocumentUrl: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun decisionEnum(): QaDecision = QaDecision.fromCode(decision)
    fun parsedParameters(): List<QaParameterMeasurement> = parameters.map { QaParameterMeasurement.fromRawMap(it) }
}

// ---------- PURE DOMAIN CALCULATION ENGINES (JVM TESTABLE) ----------

object UomConverter {
    fun factorToBase(uom: String, product: Product): Double {
        val clean = uom.trim().uppercase()
        val base = product.baseUom.ifBlank { product.uom }.trim().uppercase()
        if (clean.isBlank() || clean == base) return 1.0
        if (product.purchaseUom.isNotBlank() && clean == product.purchaseUom.trim().uppercase()) {
            return product.purchaseToBaseFactor.coerceAtLeast(0.0001)
        }
        if (product.salesUom.isNotBlank() && clean == product.salesUom.trim().uppercase()) {
            return product.salesToBaseFactor.coerceAtLeast(0.0001)
        }
        return when {
            (clean == "KG" && base == "G") || (clean == "L" && base == "ML") -> 1000.0
            (clean == "G" && base == "KG") || (clean == "ML" && base == "L") -> 0.001
            else -> 1.0
        }
    }

    fun toBaseQty(qty: Double, uom: String, product: Product): Double =
        (qty.coerceAtLeast(0.0) * factorToBase(uom, product))

    fun fromBaseQty(baseQty: Double, targetUom: String, product: Product): Double {
        val factor = factorToBase(targetUom, product)
        return if (factor > 0.0) baseQty.coerceAtLeast(0.0) / factor else baseQty
    }
}

data class FefoAllocationSlice(
    val batch: InventoryBatch,
    val takeBaseQty: Double
)

data class FefoAllocationResult(
    val allocations: List<FefoAllocationSlice>,
    val missingBaseQty: Double
) {
    val fulfilled: Boolean get() = missingBaseQty <= 0.0001
}

object FefoBatchEngine {
    fun evaluateSemaphore(expirationDate: String, todayIso: String): BatchExpirySemaphore {
        if (expirationDate.length < 10 || todayIso.length < 10) return BatchExpirySemaphore.VIGENTE
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val exp = runCatching { sdf.parse(expirationDate.take(10))?.time }.getOrNull() ?: return BatchExpirySemaphore.VIGENTE
        val tod = runCatching { sdf.parse(todayIso.take(10))?.time }.getOrNull() ?: return BatchExpirySemaphore.VIGENTE
        val days = ((exp - tod) / 86_400_000L).toInt()
        return when {
            days < 0 -> BatchExpirySemaphore.VENCIDO
            days <= 30 -> BatchExpirySemaphore.CRITICO_30D
            days <= 90 -> BatchExpirySemaphore.PREVENTIVO_90D
            else -> BatchExpirySemaphore.VIGENTE
        }
    }

    fun sortAvailableFefo(
        batches: List<InventoryBatch>,
        productId: String,
        warehouseId: String? = null,
        todayIso: String
    ): List<InventoryBatch> {
        return batches
            .filter { batch ->
                batch.productId == productId &&
                    (warehouseId.isNullOrBlank() || batch.warehouseId == warehouseId) &&
                    batch.isDispatchable(todayIso)
            }
            .sortedWith(
                compareBy<InventoryBatch>(
                    { it.expirationDate.ifBlank { "9999-12-31" } },
                    { it.createdAt?.seconds ?: 0L },
                    { it.batchCode }
                )
            )
    }

    fun allocateFefo(
        batches: List<InventoryBatch>,
        productId: String,
        requiredBaseQty: Double,
        warehouseId: String? = null,
        todayIso: String
    ): FefoAllocationResult {
        var remaining = requiredBaseQty.coerceAtLeast(0.0)
        if (remaining <= 0.0001) return FefoAllocationResult(emptyList(), 0.0)
        val sorted = sortAvailableFefo(batches, productId, warehouseId, todayIso)
        val slices = mutableListOf<FefoAllocationSlice>()
        for (batch in sorted) {
            if (remaining <= 0.0001) break
            val take = minOf(batch.availableQty, remaining)
            if (take > 0.0001) {
                slices += FefoAllocationSlice(batch = batch, takeBaseQty = take)
                remaining -= take
            }
        }
        return FefoAllocationResult(
            allocations = slices,
            missingBaseQty = if (remaining > 0.0001) remaining else 0.0
        )
    }
}

data class MrpIngredientRequirement(
    val ingredient: BomIngredient,
    val requiredBaseQty: Double,
    val availableBaseQty: Double,
    val shortageBaseQty: Double
)

object BomCostEngine {
    fun calculateTheoreticalBatchCost(
        bom: BomFormula,
        productsById: Map<String, Product>
    ): Double {
        val matCost = bom.parsedIngredients().sumOf { ing ->
            val p = productsById[ing.productId]
            val unitCost = p?.averageCostUsd ?: 0.0
            val baseQty = if (ing.baseQuantity > 0.0) ing.baseQuantity
            else if (p != null) UomConverter.toBaseQty(ing.quantity, ing.uom, p)
            else ing.quantity
            val scrapMultiplier = 1.0 + (ing.scrapAllowancePercent.coerceAtLeast(0.0) / 100.0)
            baseQty * scrapMultiplier * unitCost
        }
        return matCost + bom.estimatedLaborCostUsd.coerceAtLeast(0.0) + bom.estimatedOverheadCostUsd.coerceAtLeast(0.0)
    }

    fun detectChemicalIncompatibilities(
        ingredients: List<BomIngredient>,
        productsById: Map<String, Product>
    ): List<String> {
        val classes = ingredients.mapNotNull { ing ->
            productsById[ing.productId]?.hazardClass?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        }.toSet()
        val warnings = mutableListOf<String>()
        if ("ACIDOS" in classes && "ALCALINOS_CLORADOS" in classes) {
            warnings += "INCOMPATIBILIDAD QUÍMICA CRÍTICA: Mezcla de ÁCIDOS con ALCALINOS/CLORADOS (riesgo de liberación de gas cloro tóxico)."
        }
        if ("INFLAMABLES" in classes && ("ACIDOS" in classes || "OXIDANTES" in classes)) {
            warnings += "ADVERTENCIA DE SEGURIDAD: Presencia de INFLAMABLES junto a reactivos corrosivos/oxidantes."
        }
        return warnings
    }

    fun computeOrderRequirements(
        bom: BomFormula,
        targetOrderQty: Double,
        productsById: Map<String, Product>,
        batches: List<InventoryBatch>,
        sourceWarehouseId: String?,
        todayIso: String
    ): List<MrpIngredientRequirement> {
        val ratio = if (bom.outputQty > 0.0) targetOrderQty / bom.outputQty else 1.0
        return bom.parsedIngredients().map { ing ->
            val prod = productsById[ing.productId]
            val perBatchBase = if (ing.baseQuantity > 0.0) ing.baseQuantity
            else if (prod != null) UomConverter.toBaseQty(ing.quantity, ing.uom, prod)
            else ing.quantity
            val reqBase = perBatchBase * ratio * (1.0 + ing.scrapAllowancePercent.coerceAtLeast(0.0) / 100.0)
            val batchAvail = FefoBatchEngine.sortAvailableFefo(batches, ing.productId, sourceWarehouseId, todayIso)
                .sumOf { it.availableQty }
            val avail = if (batches.any { it.productId == ing.productId }) batchAvail
            else (prod?.currentStock ?: 0.0).coerceAtLeast(0.0)
            MrpIngredientRequirement(
                ingredient = ing,
                requiredBaseQty = reqBase,
                availableBaseQty = avail,
                shortageBaseQty = (reqBase - avail).coerceAtLeast(0.0)
            )
        }
    }
}

object ProductionCostEngine {
    fun calculateActualUnitCost(
        materialsCostUsd: Double,
        laborCostUsd: Double,
        overheadCostUsd: Double,
        actualYieldQty: Double
    ): Double {
        if (actualYieldQty <= 0.0001) return 0.0
        val total = materialsCostUsd.coerceAtLeast(0.0) +
            laborCostUsd.coerceAtLeast(0.0) +
            overheadCostUsd.coerceAtLeast(0.0)
        return total / actualYieldQty
    }

    fun requiresScrapDeviationReason(
        plannedQty: Double,
        actualProducedQty: Double,
        expectedYieldPercent: Double
    ): Boolean {
        if (plannedQty <= 0.0) return false
        val expectedMinQty = plannedQty * (expectedYieldPercent.coerceIn(1.0, 100.0) / 100.0)
        return abs(actualProducedQty - expectedMinQty) > (plannedQty * 0.02) && actualProducedQty < expectedMinQty
    }

    fun calculateWeightedAverageCost(
        currentStock: Double,
        currentAverageCostUsd: Double,
        addedQty: Double,
        addedUnitCostUsd: Double
    ): Double {
        val safeStock = currentStock.coerceAtLeast(0.0)
        val safeAdded = addedQty.coerceAtLeast(0.0)
        val totalQty = safeStock + safeAdded
        if (totalQty <= 0.0001) return addedUnitCostUsd.coerceAtLeast(0.0)
        val totalVal = (safeStock * currentAverageCostUsd.coerceAtLeast(0.0)) +
            (safeAdded * addedUnitCostUsd.coerceAtLeast(0.0))
        return totalVal / totalQty
    }
}
