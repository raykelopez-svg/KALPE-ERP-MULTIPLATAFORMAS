package com.kalpe.app.data.pos

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.kalpe.app.data.industrial.KalpeSystemModule

enum class PosBusinessSubtype(
    val code: String,
    val label: String,
    val summary: String,
    val defaultModules: List<String>,
    val enableTablesAndKds: Boolean,
    val autoDeductBom: Boolean
) {
    LICORERIA_BODEGON(
        code = "LICORERIA_BODEGON",
        label = "Licorería / Bodegón",
        summary = "Caja rápida bimoneda, lotes FEFO, gaveras/envases retornables y compras B2B.",
        defaultModules = listOf(
            KalpeSystemModule.CORE_ERP.code,
            KalpeSystemModule.POS_HORECA.code,
            KalpeSystemModule.MULTIALMACEN_FEFO.code,
            KalpeSystemModule.ENVASES_COMODATO.code,
            KalpeSystemModule.KALPE_MARKET.code
        ),
        enableTablesAndKds = false,
        autoDeductBom = false
    ),
    CAFETERIA_RESTAURANTE(
        code = "CAFETERIA_RESTAURANTE",
        label = "Cafetería / Restaurante",
        summary = "Mapa de mesas, comandas KDS Cocina/Barra y descuento automático de recetas BOM.",
        defaultModules = listOf(
            KalpeSystemModule.CORE_ERP.code,
            KalpeSystemModule.POS_HORECA.code,
            KalpeSystemModule.MULTIALMACEN_FEFO.code,
            KalpeSystemModule.MANUFACTURA_QA.code,
            KalpeSystemModule.KALPE_MARKET.code
        ),
        enableTablesAndKds = true,
        autoDeductBom = true
    ),
    PANADERIA_PASTELERIA(
        code = "PANADERIA_PASTELERIA",
        label = "Panadería / Pastelería",
        summary = "Mostrador ágil, recetas/horneadas con merma, multialmacén FEFO y despacho DSD.",
        defaultModules = listOf(
            KalpeSystemModule.CORE_ERP.code,
            KalpeSystemModule.POS_HORECA.code,
            KalpeSystemModule.MULTIALMACEN_FEFO.code,
            KalpeSystemModule.MANUFACTURA_QA.code,
            KalpeSystemModule.DISTRIBUCION_DSD.code,
            KalpeSystemModule.KALPE_MARKET.code
        ),
        enableTablesAndKds = false,
        autoDeductBom = true
    ),
    COMERCIO_RAPIDO(
        code = "COMERCIO_RAPIDO",
        label = "Comercio Rápido",
        summary = "Venta directa en mostrador bimoneda con control estricto de stock y Cierre Z.",
        defaultModules = listOf(
            KalpeSystemModule.CORE_ERP.code,
            KalpeSystemModule.POS_HORECA.code,
            KalpeSystemModule.MULTIALMACEN_FEFO.code,
            KalpeSystemModule.KALPE_MARKET.code
        ),
        enableTablesAndKds = false,
        autoDeductBom = false
    );

    companion object {
        fun fromCode(raw: String?): PosBusinessSubtype =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: COMERCIO_RAPIDO
    }
}

enum class PosShiftStatus(val code: String, val label: String) {
    ABIERTA("ABIERTA", "Caja Abierta"),
    CERRADA("CERRADA", "Cierre Z Ejecutado");

    companion object {
        fun fromCode(raw: String?): PosShiftStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: ABIERTA
    }
}

enum class PosOrderChannel(val code: String, val label: String) {
    MOSTRADOR("MOSTRADOR", "Mostrador"),
    MESA("MESA", "Mesa"),
    PARA_LLEVAR("PARA_LLEVAR", "Para Llevar"),
    DELIVERY("DELIVERY", "Delivery");

    companion object {
        fun fromCode(raw: String?): PosOrderChannel =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: MOSTRADOR
    }
}

enum class PosOrderStatus(val code: String, val label: String) {
    ABIERTA("ABIERTA", "Abierta"),
    EN_COCINA("EN_COCINA", "En Cocina / Barra"),
    COBRADA("COBRADA", "Cobrada"),
    ANULADA("ANULADA", "Anulada");

    companion object {
        fun fromCode(raw: String?): PosOrderStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: ABIERTA
    }
}

enum class PosKdsStation(val code: String, val label: String) {
    COCINA("COCINA", "Cocina"),
    BARRA("BARRA", "Barra"),
    CAJA("CAJA", "Mostrador / Caja");

    companion object {
        fun fromCode(raw: String?): PosKdsStation =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: CAJA
    }
}

enum class PosKdsItemStatus(val code: String, val label: String) {
    PENDIENTE("PENDIENTE", "Pendiente"),
    PREPARANDO("PREPARANDO", "Preparando"),
    LISTO("LISTO", "Listo"),
    ENTREGADO("ENTREGADO", "Entregado");

    fun nextStatus(): PosKdsItemStatus = when (this) {
        PENDIENTE -> PREPARANDO
        PREPARANDO -> LISTO
        LISTO -> ENTREGADO
        ENTREGADO -> ENTREGADO
    }

    companion object {
        fun fromCode(raw: String?): PosKdsItemStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: PENDIENTE
    }
}

enum class PosPaymentMethod(
    val code: String,
    val label: String,
    val isBolivarMethod: Boolean,
    val requiresReference: Boolean
) {
    EFECTIVO_USD("EFECTIVO_USD", "Efectivo USD", false, false),
    EFECTIVO_BS("EFECTIVO_BS", "Efectivo Bs.", true, false),
    PAGO_MOVIL("PAGO_MOVIL", "Pago Móvil", true, true),
    PUNTO_BS("PUNTO_BS", "Punto de Venta Bs.", true, true),
    ZELLE("ZELLE", "Zelle USD", false, true),
    BIOPAGO("BIOPAGO", "Biopago Bs.", true, true),
    CREDITO("CREDITO", "Crédito Cliente", false, false);

    companion object {
        fun fromCode(raw: String?): PosPaymentMethod =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: EFECTIVO_USD
    }
}

enum class PosTableZone(val code: String, val label: String) {
    SALON("SALON", "Salón"),
    TERRAZA("TERRAZA", "Terraza"),
    BARRA("BARRA", "Barra"),
    VIP("VIP", "VIP");

    companion object {
        fun fromCode(raw: String?): PosTableZone =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: SALON
    }
}

enum class PosTableStatus(val code: String, val label: String) {
    LIBRE("LIBRE", "Libre"),
    OCUPADA("OCUPADA", "Ocupada"),
    POR_COBRAR("POR_COBRAR", "Por Cobrar"),
    RESERVADA("RESERVADA", "Reservada");

    companion object {
        fun fromCode(raw: String?): PosTableStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: LIBRE
    }
}

@Keep
@IgnoreExtraProperties
data class PosOrderItem(
    val productId: String = "",
    val sku: String = "",
    val description: String = "",
    val quantity: Double = 1.0,
    val unitPriceUsd: Double = 0.0,
    val ivaPercent: Int = 16,
    val discountPercent: Double = 0.0,
    val modifiers: List<String> = emptyList(),
    val station: String = PosKdsStation.CAJA.code,
    val kdsStatus: String = PosKdsItemStatus.PENDIENTE.code,
    val bomId: String = "",
    val lineTotalUsd: Double = 0.0,
    val returnableQty: Int = 0,
    val returnableSku: String = ""
) {
    fun toMap(): Map<String, Any> = buildMap {
        put("productId", productId)
        put("sku", sku)
        put("description", description.take(160))
        put("quantity", quantity)
        put("unitPriceUsd", unitPriceUsd)
        put("ivaPercent", ivaPercent)
        put("discountPercent", discountPercent)
        put("modifiers", modifiers.map { it.trim().take(80) }.filter { it.isNotEmpty() }.take(15))
        put("station", station)
        put("kdsStatus", kdsStatus)
        put("bomId", bomId)
        put("lineTotalUsd", lineTotalUsd)
        if (returnableQty > 0 && returnableSku.isNotBlank()) {
            put("returnableQty", returnableQty)
            put("returnableSku", returnableSku.take(40))
        }
    }

    companion object {
        fun fromRawMap(raw: Map<String, Any>): PosOrderItem {
            val qty = (raw["quantity"] as? Number)?.toDouble() ?: 0.0
            val price = (raw["unitPriceUsd"] as? Number)?.toDouble() ?: 0.0
            val disc = (raw["discountPercent"] as? Number)?.toDouble() ?: 0.0
            val computed = qty * price * (1.0 - disc.coerceIn(0.0, 100.0) / 100.0)
            val mods = (raw["modifiers"] as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
            return PosOrderItem(
                productId = raw["productId"]?.toString().orEmpty(),
                sku = raw["sku"]?.toString().orEmpty(),
                description = raw["description"]?.toString().orEmpty(),
                quantity = qty,
                unitPriceUsd = price,
                ivaPercent = (raw["ivaPercent"] as? Number)?.toInt() ?: 16,
                discountPercent = disc,
                modifiers = mods,
                station = raw["station"]?.toString().orEmpty().ifBlank { PosKdsStation.CAJA.code },
                kdsStatus = raw["kdsStatus"]?.toString().orEmpty().ifBlank { PosKdsItemStatus.PENDIENTE.code },
                bomId = raw["bomId"]?.toString().orEmpty(),
                lineTotalUsd = (raw["lineTotalUsd"] as? Number)?.toDouble() ?: computed,
                returnableQty = (raw["returnableQty"] as? Number)?.toInt() ?: 0,
                returnableSku = raw["returnableSku"]?.toString().orEmpty()
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class PosPaymentLine(
    val method: String = PosPaymentMethod.EFECTIVO_USD.code,
    val amountUsd: Double = 0.0,
    val amountBs: Double = 0.0,
    val reference: String = ""
) {
    fun methodEnum(): PosPaymentMethod = PosPaymentMethod.fromCode(method)

    fun toMap(): Map<String, Any> = mapOf(
        "method" to method,
        "amountUsd" to amountUsd,
        "amountBs" to amountBs,
        "reference" to reference.trim().take(60)
    )

    companion object {
        fun fromRawMap(raw: Map<String, Any>): PosPaymentLine = PosPaymentLine(
            method = raw["method"]?.toString().orEmpty().ifBlank { PosPaymentMethod.EFECTIVO_USD.code },
            amountUsd = (raw["amountUsd"] as? Number)?.toDouble() ?: 0.0,
            amountBs = (raw["amountBs"] as? Number)?.toDouble() ?: 0.0,
            reference = raw["reference"]?.toString().orEmpty()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class PosShift(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val shiftCode: String = "",
    val registerName: String = "Caja 1",
    val cashierUid: String = "",
    val cashierName: String = "",
    val bcvRateAtOpen: Double = 1.0,
    val openingCashUsd: Double = 0.0,
    val openingCashBs: Double = 0.0,
    val status: String = PosShiftStatus.ABIERTA.code,
    val expectedTotals: Map<String, Double> = emptyMap(),
    val declaredTotals: Map<String, Double> = emptyMap(),
    val differenceUsd: Double = 0.0,
    val differenceBs: Double = 0.0,
    val ticketsCount: Int = 0,
    val voidedCount: Int = 0,
    val openedAt: String = "",
    val closedAt: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): PosShiftStatus = PosShiftStatus.fromCode(status)
}

@Keep
@IgnoreExtraProperties
data class PosOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val shiftId: String = "",
    val ticketCode: String = "",
    val orderChannel: String = PosOrderChannel.MOSTRADOR.code,
    val tableId: String = "",
    val tableName: String = "",
    val cashierName: String = "",
    val waiterName: String = "",
    val customerName: String = "Cliente Contado",
    val customerRif: String = "",
    val creditClientId: String = "",
    val items: List<Map<String, Any>> = emptyList(),
    val subtotalUsd: Double = 0.0,
    val ivaUsd: Double = 0.0,
    val tipUsd: Double = 0.0,
    val totalUsd: Double = 0.0,
    val bcvRate: Double = 1.0,
    val payments: List<Map<String, Any>> = emptyList(),
    val changeUsd: Double = 0.0,
    val changeBs: Double = 0.0,
    val status: String = PosOrderStatus.ABIERTA.code,
    val voidReason: String = "",
    val isNonFiscalNotice: Boolean = true,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun channelEnum(): PosOrderChannel = PosOrderChannel.fromCode(orderChannel)
    fun statusEnum(): PosOrderStatus = PosOrderStatus.fromCode(status)
    fun parsedItems(): List<PosOrderItem> = items.map { PosOrderItem.fromRawMap(it) }
    fun parsedPayments(): List<PosPaymentLine> = payments.map { PosPaymentLine.fromRawMap(it) }

    companion object {
        const val NON_FISCAL_LEGEND = "DOCUMENTO NO FISCAL — NOTA DE CONSUMO / CONTROL INTERNO"
    }
}

@Keep
@IgnoreExtraProperties
data class PosTable(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val tableCode: String = "",
    val name: String = "",
    val zone: String = PosTableZone.SALON.code,
    val capacity: Int = 4,
    val status: String = PosTableStatus.LIBRE.code,
    val activeOrderId: String = "",
    val activeOrderTotalUsd: Double = 0.0,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun zoneEnum(): PosTableZone = PosTableZone.fromCode(zone)
    fun statusEnum(): PosTableStatus = PosTableStatus.fromCode(status)
}
