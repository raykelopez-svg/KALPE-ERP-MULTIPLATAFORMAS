package com.kalpe.app.viewmodel

import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.LogisticsMode
import com.kalpe.app.data.model.MrpDemandRow
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.QuoteDraftLine
import com.kalpe.app.data.model.Supplier
import com.kalpe.app.data.model.SupplierCorridorPlan
import java.util.Calendar
import java.util.Locale
import kotlin.math.ceil

/**
 * Pure, stateless domain engine for MRP demand projection and multi-supplier
 * logistics corridor consolidation (extracted from ErpViewModel for modularity and JVM testing).
 */
object MrpQuoterCalculator {

    fun projectedYearMonths(startYm: String, horizonMonths: Int): List<String> {
        val cal = Calendar.getInstance()
        val parts = startYm.trim().split("-")
        val parsedY = parts.getOrNull(0)?.toIntOrNull()
        val parsedM = parts.getOrNull(1)?.toIntOrNull()
        if (parsedY != null && parsedM != null && parsedM in 1..12) {
            cal.set(Calendar.YEAR, parsedY)
            cal.set(Calendar.MONTH, parsedM - 1)
        }
        cal.set(Calendar.DAY_OF_MONTH, 1)
        return (0 until horizonMonths.coerceIn(1, 12)).map { idx ->
            val copy = cal.clone() as Calendar
            copy.add(Calendar.MONTH, idx)
            String.format(
                Locale.US,
                "%04d-%02d",
                copy.get(Calendar.YEAR),
                copy.get(Calendar.MONTH) + 1
            )
        }
    }

    fun computeMrpRows(
        snapshot: ErpWorkspaceSnapshot,
        horizonMonths: Int,
        groupWide: Boolean,
        targetStartYearMonth: String = ""
    ): List<MrpDemandRow> {
        val months = horizonMonths.coerceIn(1, 12)
        val projectedYearMonths = projectedYearMonths(targetStartYearMonth, months)
        val firstYm = projectedYearMonths.first()
        val dotations = if (groupWide) snapshot.allClientDotations else snapshot.clientDotations
        val clientsPool = if (groupWide) snapshot.allClients else snapshot.clients
        val productsPool = if (groupWide) snapshot.allProducts else snapshot.products

        val productBySku = linkedMapOf<String, Product>()
        productsPool.forEach { prod ->
            val key = prod.sku.trim().uppercase(Locale.ROOT)
            val prev = productBySku[key]
            if (prev == null) {
                productBySku[key] = prod
            } else if (groupWide) {
                productBySku[key] = prev.copy(
                    currentStock = prev.currentStock + prod.currentStock,
                    minStock = prev.minStock + prod.minStock
                )
            }
        }

        val demandBySku = linkedMapOf<String, MutableList<Triple<String, Double, Double>>>()
        val clientsWithStructuredDotation = dotations.map { it.clientId }.toSet()

        dotations.forEach { dot ->
            val sku = dot.productSku.trim().uppercase(Locale.ROOT)
            if (sku.isEmpty()) return@forEach
            val baseMonthQty = dot.qtyDueInYearMonth(firstYm)
            val totalHorizonQty = projectedYearMonths.sumOf { ym -> dot.qtyDueInYearMonth(ym) }
            if (totalHorizonQty > 0.0) {
                demandBySku.getOrPut(sku) { mutableListOf() }.add(Triple(dot.clientName, baseMonthQty, totalHorizonQty))
            }
        }

        clientsPool.forEach { client ->
            if (client.id !in clientsWithStructuredDotation && client.dotationSummary.contains(":")) {
                client.dotationSummary.split(',').forEach { token ->
                    val parts = token.trim().split(':')
                    if (parts.size == 2) {
                        val sku = parts[0].trim().uppercase(Locale.ROOT)
                        val qty = parts[1].trim().toDoubleOrNull()
                        if (sku.isNotEmpty() && qty != null && qty > 0.0) {
                            demandBySku.getOrPut(sku) { mutableListOf() }.add(Triple(client.name, qty, qty * months))
                        }
                    }
                }
            }
        }

        val pricesBySku = snapshot.supplierPrices.groupBy { it.productSku.trim().uppercase(Locale.ROOT) }
        val activeCompanyId = snapshot.activeCompany?.id.orEmpty()

        val allSkus = (productBySku.keys + demandBySku.keys).distinct().sorted()
        return allSkus.mapNotNull { sku ->
            val prod = productBySku[sku] ?: run {
                val sampleDot = dotations.firstOrNull { it.productSku.equals(sku, ignoreCase = true) }
                Product(
                    id = "virtual_$sku",
                    companyId = activeCompanyId,
                    sku = sku,
                    category = "Por Catalogar",
                    description = sampleDot?.productDescription?.ifBlank { "Artículo $sku" } ?: "Artículo $sku",
                    uom = "UND",
                    ivaPercent = 16,
                    averageCostUsd = 0.0,
                    minStock = 0.0,
                    currentStock = 0.0
                )
            }
            val breakdownRaw = demandBySku[sku].orEmpty()
            val firstMonthDemand = breakdownRaw.sumOf { it.second }
            val projectedDemand = breakdownRaw.sumOf { it.third }
            val breakdown = breakdownRaw.map { it.first to it.third }
            val targetStock = projectedDemand + prod.minStock
            val deficit = (targetStock - prod.currentStock).coerceAtLeast(0.0)
            val suggested = if (deficit > 0.0) ceil(deficit) else 0.0

            if (projectedDemand <= 0.0 && suggested <= 0.0) return@mapNotNull null

            val bestPrice = pricesBySku[sku].orEmpty()
                .minByOrNull { it.netBasePriceUsd(prod.ivaPercent) }

            MrpDemandRow(
                product = prod,
                monthlyDemand = firstMonthDemand,
                projectedDemand = projectedDemand,
                targetStock = targetStock,
                suggestedBuyQty = suggested,
                clientBreakdown = breakdown,
                bestSupplierPrice = bestPrice
            )
        }.sortedWith(compareByDescending<MrpDemandRow> { it.suggestedBuyQty > 0.0 }.thenByDescending { it.estimatedLineUsd })
    }

    fun computeCorridorPlans(
        company: Company?,
        lines: List<QuoteDraftLine>,
        suppliers: List<Supplier>
    ): List<SupplierCorridorPlan> {
        val extraStopUsd = 1.88
        val suppliersById = suppliers.associateBy { it.id }
        val grouped = lines.filter { it.selectedSupplierId.isNotBlank() && it.quantity > 0.0 }
            .groupBy { it.selectedSupplierId }

        data class RawStop(
            val supplier: Supplier,
            val supLines: List<QuoteDraftLine>,
            val subtotal: Double,
            val iva: Double,
            val withholding: Double,
            val meetsFree: Boolean,
            val missingFree: Double,
            val meetsMinOrder: Boolean,
            val individualTripUsd: Double
        )

        val rawStops = grouped.mapNotNull { (supId, supLines) ->
            val supplier = suppliersById[supId] ?: return@mapNotNull null
            val subtotal = supLines.sumOf { it.lineSubtotalUsd }
            val iva = supLines.sumOf { it.lineIvaUsd }
            val withholding = if (company?.withholdingAgent == true) {
                iva * (company.withholdingPercent / 100.0)
            } else 0.0

            val mode = supplier.logisticsEnum()
            val meetsMin = supplier.minOrderUsd <= 0.0 || subtotal >= supplier.minOrderUsd - 0.01
            val meetsFree = mode == LogisticsMode.DELIVERY_GRATIS && meetsMin
            val missingFree = if (mode == LogisticsMode.DELIVERY_GRATIS && !meetsFree) {
                (supplier.minOrderUsd - subtotal).coerceAtLeast(0.0)
            } else 0.0

            RawStop(
                supplier = supplier,
                supLines = supLines,
                subtotal = subtotal,
                iva = iva,
                withholding = withholding,
                meetsFree = meetsFree,
                missingFree = missingFree,
                meetsMinOrder = meetsMin,
                individualTripUsd = supplier.fixedFreightUsd.coerceAtLeast(0.0)
            )
        }

        val pickupStops = rawStops.filter { !it.meetsFree && it.individualTripUsd > 0.0 }
        val consolidatedCostBySupId = mutableMapOf<String, Double>()
        pickupStops
            .groupBy { stop ->
                val clean = stop.supplier.corridor.trim().uppercase(Locale.ROOT)
                if (clean.isBlank()) "SOLO_${stop.supplier.id}" else clean
            }
            .values
            .forEach { corridorGroup ->
                val sorted = corridorGroup.sortedByDescending { it.individualTripUsd }
                sorted.forEachIndexed { idx, stop ->
                    consolidatedCostBySupId[stop.supplier.id] = if (idx == 0) {
                        stop.individualTripUsd
                    } else {
                        minOf(stop.individualTripUsd, extraStopUsd)
                    }
                }
            }

        return rawStops.map { stop ->
            val freight = when {
                stop.meetsFree -> 0.0
                else -> consolidatedCostBySupId[stop.supplier.id] ?: stop.individualTripUsd
            }
            val savings = (stop.individualTripUsd - freight).coerceAtLeast(0.0)
            val netPayable = (stop.subtotal + stop.iva - stop.withholding + freight).coerceAtLeast(0.0)

            SupplierCorridorPlan(
                supplier = stop.supplier,
                lines = stop.supLines,
                subtotalUsd = stop.subtotal,
                ivaUsd = stop.iva,
                withholdingUsd = stop.withholding,
                freightUsd = freight,
                meetsFreeDelivery = stop.meetsFree,
                missingForFreeDeliveryUsd = stop.missingFree,
                netPayableUsd = netPayable,
                individualTripUsd = stop.individualTripUsd,
                logisticsSavingsUsd = savings,
                meetsMinOrder = stop.meetsMinOrder
            )
        }.sortedByDescending { it.subtotalUsd }
    }
}
