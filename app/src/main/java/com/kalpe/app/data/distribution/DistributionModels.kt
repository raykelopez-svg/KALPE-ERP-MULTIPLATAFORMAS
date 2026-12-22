package com.kalpe.app.data.distribution

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.kalpe.app.data.industrial.UomConverter
import com.kalpe.app.data.model.ClientInvoice
import com.kalpe.app.data.model.ClientInvoiceStatus
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Product
import kotlin.math.abs
import kotlin.math.roundToLong

enum class SalesChannel(val code: String, val label: String) {
    MAYORISTA("MAYORISTA", "Mayorista / Distribuidor"),
    DETAL("DETAL", "Detal / Bodega"),
    CADENA_SUPERMERCADO("CADENA_SUPERMERCADO", "Cadena / Supermercado"),
    INSTITUCIONAL("INSTITUCIONAL", "Institucional / HORECA");

    companion object {
        fun fromCode(raw: String?): SalesChannel = when (raw?.trim()?.uppercase()) {
            "HORECA" -> INSTITUCIONAL
            "ESPECIAL" -> CADENA_SUPERMERCADO
            else -> entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: MAYORISTA
        }
    }
}

enum class OrderMode(val code: String, val label: String) {
    PREVENTA("PREVENTA", "Preventa Ruta"),
    AUTOVENTA("AUTOVENTA", "Autoventa Camión"),
    MARKET_B2B("MARKET_B2B", "Pedido Kálpe Market B2B");

    companion object {
        fun fromCode(raw: String?): OrderMode =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: PREVENTA
    }
}

enum class SalesOrderStatus(val code: String, val label: String) {
    BORRADOR("BORRADOR", "Borrador"),
    CONFIRMADO("CONFIRMADO", "Confirmado"),
    ASIGNADO_CARGA("ASIGNADO_CARGA", "Asignado a Carga"),
    EN_RUTA("EN_RUTA", "En Ruta"),
    ENTREGADO("ENTREGADO", "Entregado"),
    ENTREGADO_PARCIAL("ENTREGADO_PARCIAL", "Entrega Parcial"),
    RECHAZADO("RECHAZADO", "Rechazado"),
    CANCELADO("CANCELADO", "Cancelado");

    companion object {
        fun fromCode(raw: String?): SalesOrderStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: CONFIRMADO
    }
}

enum class DispatchLoadType(val code: String, val label: String) {
    DESPACHO_PREVENTA("DESPACHO_PREVENTA", "Despacho Preventa Consolidado"),
    AUTOVENTA_LIBRE("AUTOVENTA_LIBRE", "Carga Autoventa Libre");

    companion object {
        fun fromCode(raw: String?): DispatchLoadType =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: DESPACHO_PREVENTA
    }
}

enum class DispatchLoadStatus(val code: String, val label: String) {
    ARMANDO_CARGA("ARMANDO_CARGA", "Armando Carga"),
    EN_RUTA("EN_RUTA", "En Ruta"),
    PENDIENTE_LIQUIDACION("PENDIENTE_LIQUIDACION", "Pendiente Liquidación"),
    LIQUIDADA("LIQUIDADA", "Liquidada (Cerrada)"),
    CANCELADA("CANCELADA", "Cancelada");

    companion object {
        fun fromCode(raw: String?): DispatchLoadStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: ARMANDO_CARGA
    }
}

enum class ContainerMovementType(val code: String, val label: String, val signedFactor: Int) {
    ENTREGA_LLENO("ENTREGA_LLENO", "Entrega Llenos al Cliente (+Saldo)", 1),
    RETORNO_VACIO("RETORNO_VACIO", "Retorno Vacíos del Cliente (-Saldo)", -1),
    AJUSTE_ROTURA("AJUSTE_ROTURA", "Rotura / Extravío (-Saldo)", -1),
    COBRO_DEPOSITO("COBRO_DEPOSITO", "Cobro de Depósito (-Saldo)", -1);

    companion object {
        fun fromCode(raw: String?): ContainerMovementType =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: ENTREGA_LLENO
    }
}

enum class ComodatoStatus(val code: String, val label: String) {
    INSTALADO("INSTALADO", "Instalado en Cliente"),
    MANTENIMIENTO("MANTENIMIENTO", "En Mantenimiento"),
    RETIRADO("RETIRADO", "Retirado");

    companion object {
        fun fromCode(raw: String?): ComodatoStatus =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: INSTALADO
    }
}

data class PromoRule(
    val minQty: Double = 1.0,
    val unitPriceUsd: Double = 0.0,
    val bonusQty: Double = 0.0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "minQty" to minQty,
        "unitPriceUsd" to unitPriceUsd,
        "bonusQty" to bonusQty
    )

    companion object {
        fun fromRawMap(raw: Map<*, *>): PromoRule = PromoRule(
            minQty = (raw["minQty"] as? Number)?.toDouble() ?: 1.0,
            unitPriceUsd = (raw["unitPriceUsd"] as? Number)?.toDouble() ?: 0.0,
            bonusQty = (raw["bonusQty"] as? Number)?.toDouble() ?: 0.0
        )
    }
}

data class PriceListItem(
    val productId: String = "",
    val productSku: String = "",
    val productName: String = "",
    val salesUom: String = "UND",
    val basePriceUsd: Double = 0.0,
    val promoRules: List<PromoRule> = emptyList()
) {
    fun toMap(): Map<String, Any> = mapOf(
        "productId" to productId,
        "productSku" to productSku,
        "productName" to productName,
        "salesUom" to salesUom,
        "basePriceUsd" to basePriceUsd,
        "promoRules" to promoRules.map { it.toMap() }
    )

    companion object {
        fun fromRawMap(raw: Map<*, *>): PriceListItem {
            val rawRules = (raw["promoRules"] as? List<*>)?.mapNotNull { it as? Map<*, *> }.orEmpty()
            return PriceListItem(
                productId = raw["productId"] as? String ?: "",
                productSku = raw["productSku"] as? String ?: "",
                productName = raw["productName"] as? String ?: "",
                salesUom = raw["salesUom"] as? String ?: "UND",
                basePriceUsd = (raw["basePriceUsd"] as? Number)?.toDouble() ?: 0.0,
                promoRules = rawRules.map { PromoRule.fromRawMap(it) }
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class PriceList(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val name: String = "",
    val channel: String = SalesChannel.MAYORISTA.code,
    val currency: String = "USD",
    val items: List<Map<String, Any>> = emptyList(),
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun channelEnum(): SalesChannel = SalesChannel.fromCode(channel)
    fun parsedItems(): List<PriceListItem> = items.map { PriceListItem.fromRawMap(it) }
}

data class SalesOrderItem(
    val productId: String = "",
    val productSku: String = "",
    val productName: String = "",
    val uom: String = "UND",
    val quantity: Double = 0.0,
    val bonusQty: Double = 0.0,
    val unitPriceUsd: Double = 0.0,
    val ivaPercent: Int = 16,
    val lineTotalUsd: Double = 0.0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "productId" to productId,
        "productSku" to productSku,
        "productName" to productName,
        "uom" to uom,
        "quantity" to quantity,
        "bonusQty" to bonusQty,
        "unitPriceUsd" to unitPriceUsd,
        "ivaPercent" to ivaPercent,
        "lineTotalUsd" to lineTotalUsd
    )

    companion object {
        fun fromRawMap(raw: Map<*, *>): SalesOrderItem = SalesOrderItem(
            productId = raw["productId"] as? String ?: "",
            productSku = raw["productSku"] as? String ?: "",
            productName = raw["productName"] as? String ?: "",
            uom = raw["uom"] as? String ?: "UND",
            quantity = (raw["quantity"] as? Number)?.toDouble() ?: 0.0,
            bonusQty = (raw["bonusQty"] as? Number)?.toDouble() ?: 0.0,
            unitPriceUsd = (raw["unitPriceUsd"] as? Number)?.toDouble() ?: 0.0,
            ivaPercent = (raw["ivaPercent"] as? Number)?.toInt() ?: 16,
            lineTotalUsd = (raw["lineTotalUsd"] as? Number)?.toDouble() ?: 0.0
        )
    }
}

@Keep
@IgnoreExtraProperties
data class SalesOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val orderCode: String = "",
    val clientId: String = "",
    val clientName: String = "",
    val sellerName: String = "",
    val routeZone: String = "",
    val priceListId: String = "",
    val orderMode: String = OrderMode.PREVENTA.code,
    val items: List<Map<String, Any>> = emptyList(),
    val subtotalUsd: Double = 0.0,
    val ivaUsd: Double = 0.0,
    val totalUsd: Double = 0.0,
    val paymentType: String = "CREDITO",
    val creditOverrideApproved: Boolean = false,
    val creditOverrideBy: String = "",
    val dispatchLoadId: String = "",
    val deliveryDate: String = "",
    val status: String = SalesOrderStatus.CONFIRMADO.code,
    val sourceMarketOrderId: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun modeEnum(): OrderMode = OrderMode.fromCode(orderMode)
    fun statusEnum(): SalesOrderStatus = SalesOrderStatus.fromCode(status)
    fun parsedItems(): List<SalesOrderItem> = items.map { SalesOrderItem.fromRawMap(it) }
}

data class DispatchLoadItem(
    val productId: String = "",
    val productSku: String = "",
    val productName: String = "",
    val batchId: String = "",
    val batchCode: String = "",
    val uom: String = "UND",
    val loadedQty: Double = 0.0,
    val returnedGoodQty: Double = 0.0,
    val damagedQty: Double = 0.0,
    val deliveredQty: Double = 0.0,
    val unitWeightKg: Double = 0.0,
    val unitPriceUsd: Double = 0.0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "productId" to productId,
        "productSku" to productSku,
        "productName" to productName,
        "batchId" to batchId,
        "batchCode" to batchCode,
        "uom" to uom,
        "loadedQty" to loadedQty,
        "returnedGoodQty" to returnedGoodQty,
        "damagedQty" to damagedQty,
        "deliveredQty" to deliveredQty,
        "unitWeightKg" to unitWeightKg,
        "unitPriceUsd" to unitPriceUsd
    )

    companion object {
        fun fromRawMap(raw: Map<*, *>): DispatchLoadItem = DispatchLoadItem(
            productId = raw["productId"] as? String ?: "",
            productSku = raw["productSku"] as? String ?: "",
            productName = raw["productName"] as? String ?: "",
            batchId = raw["batchId"] as? String ?: "",
            batchCode = raw["batchCode"] as? String ?: "",
            uom = raw["uom"] as? String ?: "UND",
            loadedQty = (raw["loadedQty"] as? Number)?.toDouble() ?: 0.0,
            returnedGoodQty = (raw["returnedGoodQty"] as? Number)?.toDouble() ?: 0.0,
            damagedQty = (raw["damagedQty"] as? Number)?.toDouble() ?: 0.0,
            deliveredQty = (raw["deliveredQty"] as? Number)?.toDouble() ?: 0.0,
            unitWeightKg = (raw["unitWeightKg"] as? Number)?.toDouble() ?: 0.0,
            unitPriceUsd = (raw["unitPriceUsd"] as? Number)?.toDouble() ?: 0.0
        )
    }
}

@Keep
@IgnoreExtraProperties
data class DispatchLoad(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val loadCode: String = "",
    val sourceWarehouseId: String = "",
    val sourceWarehouseName: String = "",
    val loadType: String = DispatchLoadType.DESPACHO_PREVENTA.code,
    val driverName: String = "",
    val sellerName: String = "",
    val vehiclePlate: String = "",
    val vehicleName: String = "",
    val maxCapacityKg: Double = 0.0,
    val totalLoadedKg: Double = 0.0,
    val salesOrderIds: List<String> = emptyList(),
    val items: List<Map<String, Any>> = emptyList(),
    val cashCollectedUsd: Double = 0.0,
    val transferCollectedUsd: Double = 0.0,
    val posCollectedUsd: Double = 0.0,
    val creditAssignedUsd: Double = 0.0,
    val differenceUsd: Double = 0.0,
    val settlementDate: String = "",
    val settledByName: String = "",
    val status: String = DispatchLoadStatus.ARMANDO_CARGA.code,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun loadTypeEnum(): DispatchLoadType = DispatchLoadType.fromCode(loadType)
    fun statusEnum(): DispatchLoadStatus = DispatchLoadStatus.fromCode(status)
    fun parsedItems(): List<DispatchLoadItem> = items.map { DispatchLoadItem.fromRawMap(it) }
    fun isLocked(): Boolean = statusEnum() == DispatchLoadStatus.LIQUIDADA
}

@Keep
@IgnoreExtraProperties
data class ReturnableContainerAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val clientId: String = "",
    val clientName: String = "",
    val containerSku: String = "",
    val containerName: String = "",
    val balanceQty: Int = 0,
    val unitDepositUsd: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun depositLiabilityUsd(): Double = (balanceQty.coerceAtLeast(0)) * unitDepositUsd
}

@Keep
@IgnoreExtraProperties
data class ContainerMovement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val clientId: String = "",
    val clientName: String = "",
    val containerSku: String = "",
    val containerName: String = "",
    val movementType: String = ContainerMovementType.ENTREGA_LLENO.code,
    val quantity: Int = 0,
    val unitDepositUsd: Double = 0.0,
    val totalDepositUsd: Double = 0.0,
    val documentRef: String = "",
    val actorName: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun typeEnum(): ContainerMovementType = ContainerMovementType.fromCode(movementType)
}

@Keep
@IgnoreExtraProperties
data class ComodatoAsset(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyId: String = "",
    val assetCode: String = "",
    val assetName: String = "",
    val serialNumber: String = "",
    val clientId: String = "",
    val clientName: String = "",
    val installedDate: String = "",
    val minMonthlyPurchaseUsd: Double = 0.0,
    val status: String = ComodatoStatus.INSTALADO.code,
    val lastAuditDate: String = "",
    val photoAuditUrl: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): ComodatoStatus = ComodatoStatus.fromCode(status)
}

// ---------- PURE DOMAIN CALCULATORS (JVM-TESTABLE) ----------

data class ResolvedPriceResult(
    val unitPriceUsd: Double,
    val bonusQty: Double,
    val appliedPromoLabel: String
)

data class CreditCheckResult(
    val allowed: Boolean,
    val blockedReason: String,
    val overdueInvoicesCount: Int,
    val projectedBalanceUsd: Double
)

data class DsdSettlementBreakdown(
    val expectedBillableUsd: Double,
    val totalReturnedValueUsd: Double,
    val totalDamagedValueUsd: Double,
    val totalCollectedAndCreditUsd: Double,
    val cashDifferenceUsd: Double,
    val balanced: Boolean
)

object DistributionCalculator {

    private fun round2(v: Double): Double = (v * 100.0).roundToLong() / 100.0

    fun resolvePriceForQty(
        item: PriceListItem?,
        qty: Double,
        fallbackUnitPriceUsd: Double
    ): ResolvedPriceResult {
        val safeQty = qty.coerceAtLeast(0.0)
        if (item == null) {
            return ResolvedPriceResult(round2(fallbackUnitPriceUsd.coerceAtLeast(0.0)), 0.0, "")
        }
        val bestPromo = item.promoRules
            .filter { it.minQty > 0.0 && safeQty >= it.minQty }
            .maxByOrNull { it.minQty }

        if (bestPromo == null) {
            return ResolvedPriceResult(round2(item.basePriceUsd), 0.0, "Tarifa base")
        }

        val unitPrice = if (bestPromo.unitPriceUsd > 0.0) bestPromo.unitPriceUsd else item.basePriceUsd
        val timesApplied = if (bestPromo.bonusQty > 0.0 && bestPromo.minQty > 0.0) {
            kotlin.math.floor(safeQty / bestPromo.minQty)
        } else 0.0
        val bonusQty = round2(timesApplied * bestPromo.bonusQty)
        val label = buildString {
            append("Escala >= ${bestPromo.minQty.toInt()}")
            if (bonusQty > 0.0) append(" (+${bonusQty.toInt()} bonif.)")
        }
        return ResolvedPriceResult(round2(unitPrice), bonusQty, label)
    }

    fun checkClientCredit(
        client: ClientSite,
        clientInvoices: List<ClientInvoice>,
        newOrderTotalUsd: Double,
        todayIso: String,
        isCashOrder: Boolean,
        creditOverrideApproved: Boolean
    ): CreditCheckResult {
        val matchingInvoices = clientInvoices.filter {
            it.statusEnum() != ClientInvoiceStatus.ANULADA &&
                it.statusEnum() != ClientInvoiceStatus.COBRADA &&
                it.clientName.equals(client.name, ignoreCase = true)
        }
        val overdueCount = matchingInvoices.count {
            it.dueDate.isNotBlank() && it.dueDate < todayIso && it.remainingUsd() > 0.01
        }
        val pendingInvoiceDebt = matchingInvoices.sumOf { it.remainingUsd() }
        val baseBalance = maxOf(client.currentBalanceUsd, pendingInvoiceDebt)
        val projected = round2(baseBalance + if (isCashOrder) 0.0 else newOrderTotalUsd)

        if (isCashOrder) {
            return CreditCheckResult(
                allowed = true,
                blockedReason = "",
                overdueInvoicesCount = overdueCount,
                projectedBalanceUsd = baseBalance
            )
        }

        if (client.creditBlocked && !creditOverrideApproved) {
            return CreditCheckResult(
                allowed = false,
                blockedReason = "Cliente bloqueado por crédito. Requiere autorización de Gerencia.",
                overdueInvoicesCount = overdueCount,
                projectedBalanceUsd = projected
            )
        }

        if (overdueCount > 0 && !creditOverrideApproved) {
            return CreditCheckResult(
                allowed = false,
                blockedReason = "Tiene $overdueCount factura(s) vencida(s). Requiere pago o desbloqueo Gerencial.",
                overdueInvoicesCount = overdueCount,
                projectedBalanceUsd = projected
            )
        }

        if (client.creditLimitUsd > 0.0 && projected > client.creditLimitUsd + 0.01 && !creditOverrideApproved) {
            return CreditCheckResult(
                allowed = false,
                blockedReason = "Supera límite de crédito ($${round2(client.creditLimitUsd)} vs saldo proy. $$projected).",
                overdueInvoicesCount = overdueCount,
                projectedBalanceUsd = projected
            )
        }

        return CreditCheckResult(
            allowed = true,
            blockedReason = "",
            overdueInvoicesCount = overdueCount,
            projectedBalanceUsd = projected
        )
    }

    fun calculateLoadWeightKg(
        items: List<DispatchLoadItem>,
        productsById: Map<String, Product>
    ): Double = round2(items.sumOf { item ->
        val prod = productsById[item.productId]
        val itemWeight = if (item.unitWeightKg > 0.0) item.unitWeightKg else (prod?.unitWeightKg ?: 0.0)
        val baseQty = if (prod != null) UomConverter.toBaseQty(item.loadedQty, item.uom, prod) else item.loadedQty
        baseQty * itemWeight
    })

    fun calculateSettlement(
        items: List<DispatchLoadItem>,
        cashCollectedUsd: Double,
        transferCollectedUsd: Double,
        posCollectedUsd: Double,
        creditAssignedUsd: Double
    ): DsdSettlementBreakdown {
        val billable = round2(items.sumOf { item ->
            val soldQty = (item.loadedQty - item.returnedGoodQty - item.damagedQty).coerceAtLeast(0.0)
            val effectiveQty = if (item.deliveredQty > 0.0) item.deliveredQty else soldQty
            effectiveQty * item.unitPriceUsd
        })
        val returnedVal = round2(items.sumOf { it.returnedGoodQty.coerceAtLeast(0.0) * it.unitPriceUsd })
        val damagedVal = round2(items.sumOf { it.damagedQty.coerceAtLeast(0.0) * it.unitPriceUsd })
        val collectedAndCredit = round2(
            cashCollectedUsd.coerceAtLeast(0.0) +
                transferCollectedUsd.coerceAtLeast(0.0) +
                posCollectedUsd.coerceAtLeast(0.0) +
                creditAssignedUsd.coerceAtLeast(0.0)
        )
        val diff = round2(collectedAndCredit - billable)
        return DsdSettlementBreakdown(
            expectedBillableUsd = billable,
            totalReturnedValueUsd = returnedVal,
            totalDamagedValueUsd = damagedVal,
            totalCollectedAndCreditUsd = collectedAndCredit,
            cashDifferenceUsd = diff,
            balanced = abs(diff) <= 0.05
        )
    }

    fun applyIntegerContainerDelta(currentBalance: Int, movementType: ContainerMovementType, quantity: Int): Int {
        require(quantity > 0) { "La cantidad de envases debe ser entero positivo > 0." }
        return currentBalance + (movementType.signedFactor * quantity)
    }
}
