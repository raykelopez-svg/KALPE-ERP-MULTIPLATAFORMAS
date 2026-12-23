package com.kalpe.app.data.pos

import com.kalpe.app.data.industrial.BomFormula
import com.kalpe.app.data.industrial.UomConverter
import com.kalpe.app.data.model.MovementType
import com.kalpe.app.data.model.Product
import kotlin.math.floor
import kotlin.math.roundToLong

data class PosOrderTotals(
    val subtotalUsd: Double,
    val discountUsd: Double,
    val ivaUsd: Double,
    val tipUsd: Double,
    val totalUsd: Double,
    val totalBs: Double
)

data class PosPaymentSettlement(
    val normalizedPayments: List<PosPaymentLine>,
    val totalDueUsd: Double,
    val totalDueBs: Double,
    val paidUsd: Double,
    val paidBs: Double,
    val remainingUsd: Double,
    val remainingBs: Double,
    val changeUsd: Double,
    val changeBs: Double,
    val creditAmountUsd: Double,
    val isFullyPaid: Boolean
)

data class PosSplitCheck(
    val label: String,
    val items: List<PosOrderItem>,
    val subtotalUsd: Double,
    val ivaUsd: Double,
    val tipUsd: Double,
    val totalUsd: Double,
    val totalBs: Double
)

data class PosStockDeduction(
    val productId: String,
    val sku: String,
    val description: String,
    val baseQty: Double,
    val movementType: String,
    val sourceBomCode: String = ""
)

data class PosShiftCloseSummary(
    val expectedTotals: Map<String, Double>,
    val declaredTotals: Map<String, Double>,
    val expectedCashUsdDrawer: Double,
    val expectedCashBsDrawer: Double,
    val differenceUsd: Double,
    val differenceBs: Double,
    val grossSalesUsd: Double,
    val ticketsCount: Int,
    val voidedCount: Int
)

object PosCalculator {

    fun round2(value: Double): Double =
        ((value * 100.0).roundToLong()) / 100.0

    fun round4(value: Double): Double =
        ((value * 10000.0).roundToLong()) / 10000.0

    fun computeLineNetUsd(item: PosOrderItem): Double {
        val gross = item.quantity.coerceAtLeast(0.0) * item.unitPriceUsd.coerceAtLeast(0.0)
        val factor = 1.0 - (item.discountPercent.coerceIn(0.0, 100.0) / 100.0)
        return round2(gross * factor)
    }

    fun computeOrderTotals(
        items: List<PosOrderItem>,
        ticketDiscountPercent: Double = 0.0,
        tipPercent: Double = 0.0,
        bcvRate: Double
    ): PosOrderTotals {
        val safeRate = bcvRate.coerceAtLeast(0.01)
        val safeTicketDisc = ticketDiscountPercent.coerceIn(0.0, 100.0) / 100.0
        var rawLineSubTotal = 0.0
        var subtotalAfterTicketDisc = 0.0
        var ivaUsd = 0.0

        for (item in items) {
            if (item.quantity <= 0.0) continue
            val lineNet = computeLineNetUsd(item)
            rawLineSubTotal += lineNet
            val discounted = lineNet * (1.0 - safeTicketDisc)
            subtotalAfterTicketDisc += discounted
            val rate = (item.ivaPercent.coerceIn(0, 100)) / 100.0
            ivaUsd += discounted * rate
        }

        val sub = round2(subtotalAfterTicketDisc)
        val discUsd = round2((rawLineSubTotal - subtotalAfterTicketDisc).coerceAtLeast(0.0))
        val iva = round2(ivaUsd)
        val tip = round2(sub * (tipPercent.coerceAtLeast(0.0) / 100.0))
        val total = round2(sub + iva + tip)
        val totalBs = round2(total * safeRate)
        return PosOrderTotals(
            subtotalUsd = sub,
            discountUsd = discUsd,
            ivaUsd = iva,
            tipUsd = tip,
            totalUsd = total,
            totalBs = totalBs
        )
    }

    fun computeMixedPayments(
        totalDueUsd: Double,
        bcvRate: Double,
        payments: List<PosPaymentLine>,
        preferredChangeCurrency: String = "USD"
    ): PosPaymentSettlement {
        val safeDueUsd = round2(totalDueUsd.coerceAtLeast(0.0))
        val safeRate = bcvRate.coerceAtLeast(0.01)
        val safeDueBs = round2(safeDueUsd * safeRate)

        val normalized = payments.mapNotNull { p ->
            val method = p.methodEnum()
            val cleanUsd: Double
            val cleanBs: Double
            if (method.isBolivarMethod) {
                if (p.amountBs > 0.0) {
                    cleanBs = round2(p.amountBs)
                    cleanUsd = round4(cleanBs / safeRate)
                } else if (p.amountUsd > 0.0) {
                    cleanUsd = round4(p.amountUsd)
                    cleanBs = round2(cleanUsd * safeRate)
                } else {
                    return@mapNotNull null
                }
            } else {
                if (p.amountUsd > 0.0) {
                    cleanUsd = round2(p.amountUsd)
                    cleanBs = if (p.amountBs > 0.0) round2(p.amountBs) else 0.0
                } else if (p.amountBs > 0.0) {
                    cleanBs = round2(p.amountBs)
                    cleanUsd = round2(cleanBs / safeRate)
                } else {
                    return@mapNotNull null
                }
            }
            p.copy(amountUsd = cleanUsd, amountBs = cleanBs)
        }

        val paidUsd = round2(normalized.sumOf { it.amountUsd })
        val paidBs = round2(paidUsd * safeRate)
        val creditUsd = round2(
            normalized.filter { it.methodEnum() == PosPaymentMethod.CREDITO }.sumOf { it.amountUsd }
        )

        val remainingUsd = round2((safeDueUsd - paidUsd).coerceAtLeast(0.0))
        val remainingBs = round2(remainingUsd * safeRate)
        val overpayUsd = round2((paidUsd - safeDueUsd).coerceAtLeast(0.0))

        val changeUsd: Double
        val changeBs: Double
        if (overpayUsd <= 0.009) {
            changeUsd = 0.0
            changeBs = 0.0
        } else {
            when (preferredChangeCurrency.trim().uppercase()) {
                "BS", "VES" -> {
                    changeUsd = 0.0
                    changeBs = round2(overpayUsd * safeRate)
                }
                "MIXTO" -> {
                    val wholeDollars = floor(overpayUsd)
                    val fractionalUsd = (overpayUsd - wholeDollars).coerceAtLeast(0.0)
                    changeUsd = round2(wholeDollars)
                    changeBs = round2(fractionalUsd * safeRate)
                }
                else -> {
                    changeUsd = overpayUsd
                    changeBs = 0.0
                }
            }
        }

        val isFullyPaid = paidUsd + 0.009 >= safeDueUsd && normalized.isNotEmpty()
        return PosPaymentSettlement(
            normalizedPayments = normalized,
            totalDueUsd = safeDueUsd,
            totalDueBs = safeDueBs,
            paidUsd = paidUsd,
            paidBs = paidBs,
            remainingUsd = remainingUsd,
            remainingBs = remainingBs,
            changeUsd = changeUsd,
            changeBs = changeBs,
            creditAmountUsd = creditUsd,
            isFullyPaid = isFullyPaid
        )
    }

    fun splitOrderEqual(
        order: PosOrder,
        parts: Int,
        tipPercentOverride: Double? = null
    ): List<PosSplitCheck> {
        val safeParts = parts.coerceIn(1, 20)
        val items = order.parsedItems()
        val totals = if (tipPercentOverride != null) {
            computeOrderTotals(items, 0.0, tipPercentOverride, order.bcvRate)
        } else {
            PosOrderTotals(
                subtotalUsd = order.subtotalUsd,
                discountUsd = 0.0,
                ivaUsd = order.ivaUsd,
                tipUsd = order.tipUsd,
                totalUsd = order.totalUsd,
                totalBs = round2(order.totalUsd * order.bcvRate.coerceAtLeast(0.01))
            )
        }
        val safeRate = order.bcvRate.coerceAtLeast(0.01)
        val baseSub = round2(totals.subtotalUsd / safeParts)
        val baseIva = round2(totals.ivaUsd / safeParts)
        val baseTip = round2(totals.tipUsd / safeParts)

        return (1..safeParts).map { idx ->
            val isLast = idx == safeParts
            val sub = if (isLast) round2(totals.subtotalUsd - baseSub * (safeParts - 1)) else baseSub
            val iva = if (isLast) round2(totals.ivaUsd - baseIva * (safeParts - 1)) else baseIva
            val tip = if (isLast) round2(totals.tipUsd - baseTip * (safeParts - 1)) else baseTip
            val tot = round2(sub + iva + tip)
            PosSplitCheck(
                label = "Parte $idx de $safeParts",
                items = if (idx == 1) items else emptyList(),
                subtotalUsd = sub,
                ivaUsd = iva,
                tipUsd = tip,
                totalUsd = tot,
                totalBs = round2(tot * safeRate)
            )
        }
    }

    fun splitOrderByItemIndexes(
        order: PosOrder,
        selectedIndexes: Set<Int>,
        tipPercent: Double = 0.0
    ): Pair<PosSplitCheck, PosSplitCheck> {
        val items = order.parsedItems()
        val firstItems = mutableListOf<PosOrderItem>()
        val restItems = mutableListOf<PosOrderItem>()
        items.forEachIndexed { idx, item ->
            if (idx in selectedIndexes) firstItems += item else restItems += item
        }
        val t1 = computeOrderTotals(firstItems, 0.0, tipPercent, order.bcvRate)
        val t2 = computeOrderTotals(restItems, 0.0, tipPercent, order.bcvRate)
        return PosSplitCheck(
            label = "Subcuenta A (${firstItems.size} ítems)",
            items = firstItems,
            subtotalUsd = t1.subtotalUsd,
            ivaUsd = t1.ivaUsd,
            tipUsd = t1.tipUsd,
            totalUsd = t1.totalUsd,
            totalBs = t1.totalBs
        ) to PosSplitCheck(
            label = "Resto Cuenta (${restItems.size} ítems)",
            items = restItems,
            subtotalUsd = t2.subtotalUsd,
            ivaUsd = t2.ivaUsd,
            tipUsd = t2.tipUsd,
            totalUsd = t2.totalUsd,
            totalBs = t2.totalBs
        )
    }

    /**
     * Explodes ticket items into atomic stock deductions:
     * - If autoDeductBom == true and active BOM exists for productId, explodes recipe ingredients (SALIDA_RECETA_POS).
     * - Otherwise deducts the sold product directly in base units (SALIDA_POS).
     */
    fun explodeOrderStockDeductions(
        items: List<PosOrderItem>,
        autoDeductBom: Boolean,
        bomsByProductId: Map<String, BomFormula>,
        productsById: Map<String, Product>
    ): List<PosStockDeduction> {
        val grouped = linkedMapOf<String, PosStockDeduction>()

        fun addDeduction(
            productId: String,
            sku: String,
            description: String,
            qty: Double,
            movementType: String,
            bomCode: String
        ) {
            if (productId.isBlank() || qty <= 0.00001) return
            val prev = grouped[productId]
            grouped[productId] = if (prev == null) {
                PosStockDeduction(
                    productId = productId,
                    sku = sku,
                    description = description,
                    baseQty = round4(qty),
                    movementType = movementType,
                    sourceBomCode = bomCode
                )
            } else {
                val mergedMovementType = if (prev.movementType == MovementType.SALIDA_POS.code) {
                    prev.movementType
                } else {
                    movementType
                }
                val mergedBomCode = listOf(prev.sourceBomCode, bomCode)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(", ")
                    .take(40)
                prev.copy(
                    baseQty = round4(prev.baseQty + qty),
                    movementType = mergedMovementType,
                    sourceBomCode = mergedBomCode
                )
            }
        }

        for (item in items) {
            if (item.quantity <= 0.00001) continue
            val bom = if (autoDeductBom) {
                bomsByProductId[item.productId]?.takeIf { it.active && it.parsedIngredients().isNotEmpty() }
            } else null

            if (bom != null) {
                val soldBaseQty = productsById[item.productId]?.let { prod ->
                    val factor = prod.salesToBaseFactor.takeIf { it > 0.0 } ?: 1.0
                    item.quantity * factor
                } ?: item.quantity
                val yieldDenominator = bom.outputQty.coerceAtLeast(0.0001)
                val ratio = soldBaseQty / yieldDenominator
                for (ing in bom.parsedIngredients()) {
                    val ingProd = productsById[ing.productId]
                    val perBatchBase = if (ing.baseQuantity > 0.0) {
                        ing.baseQuantity
                    } else if (ingProd != null) {
                        UomConverter.toBaseQty(ing.quantity, ing.uom, ingProd)
                    } else {
                        ing.quantity
                    }
                    val scrapFactor = 1.0 + (ing.scrapAllowancePercent.coerceAtLeast(0.0) / 100.0)
                    val totalIngQty = perBatchBase * ratio * scrapFactor
                    addDeduction(
                        productId = ing.productId,
                        sku = ingProd?.sku ?: ing.productSku,
                        description = ingProd?.description ?: ing.productName,
                        qty = totalIngQty,
                        movementType = MovementType.SALIDA_RECETA_POS.code,
                        bomCode = bom.bomCode
                    )
                }
            } else {
                val prod = productsById[item.productId]
                val factor = prod?.salesToBaseFactor?.takeIf { it > 0.0 } ?: 1.0
                addDeduction(
                    productId = item.productId,
                    sku = prod?.sku ?: item.sku,
                    description = prod?.description ?: item.description,
                    qty = item.quantity * factor,
                    movementType = MovementType.SALIDA_POS.code,
                    bomCode = ""
                )
            }
        }
        return grouped.values.toList()
    }

    fun computeShiftCloseSummary(
        shift: PosShift,
        shiftOrders: List<PosOrder>,
        declaredTotals: Map<String, Double>
    ): PosShiftCloseSummary {
        val paidOrders = shiftOrders.filter { it.statusEnum() == PosOrderStatus.COBRADA }
        val voidedCount = shiftOrders.count { it.statusEnum() == PosOrderStatus.ANULADA }

        val methodUsdTotals = linkedMapOf<String, Double>()
        val methodBsTotals = linkedMapOf<String, Double>()
        for (m in PosPaymentMethod.entries) {
            methodUsdTotals[m.code] = 0.0
            methodBsTotals[m.code] = 0.0
        }

        var changeGivenUsd = 0.0
        var changeGivenBs = 0.0
        var grossSalesUsd = 0.0

        for (order in paidOrders) {
            grossSalesUsd += order.totalUsd
            changeGivenUsd += order.changeUsd
            changeGivenBs += order.changeBs
            for (pay in order.parsedPayments()) {
                val m = pay.methodEnum().code
                methodUsdTotals[m] = round2((methodUsdTotals[m] ?: 0.0) + pay.amountUsd)
                if (pay.methodEnum().isBolivarMethod) {
                    val bsVal = if (pay.amountBs > 0.0) pay.amountBs else pay.amountUsd * order.bcvRate.coerceAtLeast(0.01)
                    methodBsTotals[m] = round2((methodBsTotals[m] ?: 0.0) + bsVal)
                }
            }
        }

        // Expected Cash Drawer = Opening Cash + Cash Collected - Change Given
        val expectedCashUsdDrawer = round2(
            (shift.openingCashUsd + (methodUsdTotals[PosPaymentMethod.EFECTIVO_USD.code] ?: 0.0) - changeGivenUsd)
                .coerceAtLeast(0.0)
        )
        val expectedCashBsDrawer = round2(
            (shift.openingCashBs + (methodBsTotals[PosPaymentMethod.EFECTIVO_BS.code] ?: 0.0) - changeGivenBs)
                .coerceAtLeast(0.0)
        )

        val expectedMap = linkedMapOf<String, Double>()
        expectedMap[PosPaymentMethod.EFECTIVO_USD.code] = expectedCashUsdDrawer
        expectedMap[PosPaymentMethod.EFECTIVO_BS.code] = expectedCashBsDrawer
        expectedMap[PosPaymentMethod.PAGO_MOVIL.code] = round2(methodBsTotals[PosPaymentMethod.PAGO_MOVIL.code] ?: 0.0)
        expectedMap[PosPaymentMethod.PUNTO_BS.code] = round2(methodBsTotals[PosPaymentMethod.PUNTO_BS.code] ?: 0.0)
        expectedMap[PosPaymentMethod.BIOPAGO.code] = round2(methodBsTotals[PosPaymentMethod.BIOPAGO.code] ?: 0.0)
        expectedMap[PosPaymentMethod.ZELLE.code] = round2(methodUsdTotals[PosPaymentMethod.ZELLE.code] ?: 0.0)
        expectedMap[PosPaymentMethod.CREDITO.code] = round2(methodUsdTotals[PosPaymentMethod.CREDITO.code] ?: 0.0)

        var diffUsd = 0.0
        var diffBs = 0.0
        for (m in PosPaymentMethod.entries) {
            val exp = expectedMap[m.code] ?: 0.0
            val decl = declaredTotals[m.code] ?: 0.0
            if (m.isBolivarMethod) {
                diffBs += (decl - exp)
            } else {
                diffUsd += (decl - exp)
            }
        }

        return PosShiftCloseSummary(
            expectedTotals = expectedMap,
            declaredTotals = declaredTotals.mapValues { round2(it.value.coerceAtLeast(0.0)) },
            expectedCashUsdDrawer = expectedCashUsdDrawer,
            expectedCashBsDrawer = expectedCashBsDrawer,
            differenceUsd = round2(diffUsd),
            differenceBs = round2(diffBs),
            grossSalesUsd = round2(grossSalesUsd),
            ticketsCount = paidOrders.size,
            voidedCount = voidedCount
        )
    }
}
