package com.kalpe.app.data.pdf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.kalpe.app.data.model.AiQuoteOptimization
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.LogisticsMode
import com.kalpe.app.data.model.PdfTextOverrides
import com.kalpe.app.data.model.QuoteBatchMode
import com.kalpe.app.data.model.QuoteDraftLine
import com.kalpe.app.data.model.Supplier
import com.kalpe.app.data.model.SupplierCorridorPlan
import com.kalpe.app.data.model.SupplierPriceEntry
import com.kalpe.app.ui.components.CompanyBrandHelper
import com.kalpe.app.ui.components.formatBs
import com.kalpe.app.ui.components.formatQty
import com.kalpe.app.ui.components.formatUsd
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates the official Executive General Quotation Analysis PDF for Management ("Cotización General para Gerencia"),
 * consolidating multi-item batch quotations, supplier awards, SENIAT IVA withholdings, consolidated corridor transport
 * plans (Hoja de Ruta Chofer), market-average savings, optional AI recommendations, and management approval signatures.
 */
object QuoteExecutivePdfGenerator {

    private const val PAGE_WIDTH = 612   // US Letter 8.5in @ 72dpi
    private const val PAGE_HEIGHT = 792  // US Letter 11in @ 72dpi
    private const val MARGIN = 32f
    private const val CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN

    private val colorNavy = Color.parseColor("#1B365D")
    private val colorTeal = Color.parseColor("#0D7A72")
    private val colorEmerald = Color.parseColor("#047857")
    private val colorAmber = Color.parseColor("#B45309")
    private val colorSlate = Color.parseColor("#475569")
    private val colorLightBg = Color.parseColor("#F1F5F9")
    private val colorSoftTeal = Color.parseColor("#ECFEFF")
    private val colorSoftGreen = Color.parseColor("#ECFDF5")
    private val colorBorder = Color.parseColor("#CBD5E1")

    fun buildManagementQuotationPdf(
        context: Context,
        company: Company,
        batchTitle: String,
        requesterName: String,
        mode: QuoteBatchMode,
        lines: List<QuoteDraftLine>,
        plans: List<SupplierCorridorPlan>,
        allSuppliers: List<Supplier>,
        allPrices: List<SupplierPriceEntry>,
        bcvRate: Double,
        aiOptimization: AiQuoteOptimization? = null,
        overrides: PdfTextOverrides? = null
    ): ByteArray {
        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas

        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        val suppliersById = allSuppliers.associateBy { it.id }
        val pricesBySku = allPrices.groupBy { it.productSku.trim().uppercase(Locale.ROOT) }

        val subtotalProducts = plans.sumOf { it.subtotalUsd }
        val ivaProducts = plans.sumOf { it.ivaUsd }
        val withholdingTotal = plans.sumOf { it.withholdingUsd }
        val productsWithIva = subtotalProducts + ivaProducts
        val transportReal = plans.sumOf { it.freightUsd }
        val transportIndividual = plans.sumOf { it.individualTripUsd }
        val logisticsSavings = plans.sumOf { it.logisticsSavingsUsd }
        val grandTotalWithLogistics = productsWithIva + transportReal
        val netPayableToSuppliers = plans.sumOf { it.netPayableUsd }
        val marketSavingsTotal = lines.sumOf { it.marketSavingsUsd }

        fun nextPage(sectionContinuation: String = ""): Float {
            drawFooter(canvas, pageNum, company.shortName, dateStr)
            doc.finishPage(page)
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            canvas = page.canvas
            var ny = MARGIN + 6f
            if (sectionContinuation.isNotBlank()) {
                canvas.drawText(
                    "${company.shortName} • ANÁLISIS GENERAL DE COTIZACIÓN — $sectionContinuation",
                    MARGIN,
                    ny + 8f,
                    paint(8f, colorSlate, bold = true)
                )
                canvas.drawLine(MARGIN, ny + 14f, MARGIN + CONTENT_WIDTH, ny + 14f, linePaint())
                ny += 22f
            }
            return ny
        }

        // --- HEADER BANNER WITH REAL COMPANY LOGO ---
        var y = drawHeader(canvas, context, company, batchTitle, requesterName, mode, dateStr, bcvRate, overrides)

        // --- 5-SECOND EXECUTIVE KPI STRIP ---
        y = drawExecutiveKpiStrip(
            canvas = canvas,
            startY = y,
            itemCount = lines.size,
            supplierCount = plans.size,
            productsWithIva = productsWithIva,
            transportReal = transportReal,
            logisticsSavings = logisticsSavings,
            grandTotal = grandTotalWithLogistics,
            netPayable = netPayableToSuppliers,
            withholding = withholdingTotal,
            marketSavings = marketSavingsTotal,
            bcvRate = bcvRate,
            company = company
        )

        // --- SECTION 1: SUPPLIER AWARD SUMMARY TABLE ---
        y = drawSectionTitle(canvas, y + 6f, "1. RESUMEN DE ADJUDICACIÓN POR PROVEEDOR (USD / Bs. BCV)")
        val s1Cols = floatArrayOf(0f, 118f, 146f, 250f, 306f, 354f, 404f, 466f, 504f)
        val s1Headers = listOf("PROVEEDOR", "ÍTEMS", "CORREDOR / ZONA", "BASE $", "IVA $", "TRANSP.", "TOTAL $", "Bs.", "MÍN.")
        y = drawTableHeader(canvas, y, s1Headers, s1Cols)

        plans.forEachIndexed { idx, plan ->
            if (y > PAGE_HEIGHT - 110f) {
                y = nextPage("Resumen por Proveedor (cont.)")
                y = drawTableHeader(canvas, y, s1Headers, s1Cols)
            }
            if (idx % 2 == 1) {
                canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 17f, Paint().apply { color = colorLightBg })
            }
            val baseY = y + 12f
            val sup = plan.supplier
            val modeTxt = when {
                plan.meetsFreeDelivery -> "DELIV. GRATIS"
                sup.corridor.isNotBlank() -> sup.corridor.take(19)
                else -> "Retiro propio"
            }
            canvas.drawText(sup.name.take(20), MARGIN + 3f, baseY, paint(7.5f, colorNavy, bold = true))
            canvas.drawText("${plan.lines.size}", MARGIN + s1Cols[1] + 4f, baseY, paint(7.5f, Color.BLACK, mono = true))
            canvas.drawText(modeTxt, MARGIN + s1Cols[2] + 2f, baseY, paint(7f, colorSlate))
            canvas.drawText(fmtNum(plan.subtotalUsd), MARGIN + s1Cols[3] + 2f, baseY, paint(7.5f, Color.BLACK, mono = true))
            canvas.drawText(fmtNum(plan.ivaUsd), MARGIN + s1Cols[4] + 2f, baseY, paint(7.5f, Color.BLACK, mono = true))
            canvas.drawText(fmtNum(plan.freightUsd), MARGIN + s1Cols[5] + 2f, baseY, paint(7.5f, if (plan.freightUsd == 0.0) colorEmerald else colorAmber, mono = true))
            canvas.drawText(fmtNum(plan.totalWithTransportUsd), MARGIN + s1Cols[6] + 2f, baseY, paint(7.5f, colorNavy, bold = true, mono = true))
            canvas.drawText(compactBs(plan.totalWithTransportUsd * bcvRate), MARGIN + s1Cols[7] + 2f, baseY, paint(6.8f, colorSlate, mono = true))
            val minLbl = if (plan.meetsMinOrder) "OK" else "BAJO"
            canvas.drawText(minLbl, MARGIN + s1Cols[8] + 4f, baseY, paint(7f, if (plan.meetsMinOrder) colorEmerald else colorAmber, bold = true))
            canvas.drawLine(MARGIN, y + 17f, MARGIN + CONTENT_WIDTH, y + 17f, linePaint())
            y += 17f
        }

        // Totals row for Section 1
        canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 19f, Paint().apply { color = colorSoftTeal })
        val totBaseY = y + 13f
        canvas.drawText("TOTAL CONSOLIDADO", MARGIN + 3f, totBaseY, paint(7.5f, colorNavy, bold = true))
        canvas.drawText("${lines.size}", MARGIN + s1Cols[1] + 4f, totBaseY, paint(7.5f, colorNavy, bold = true, mono = true))
        canvas.drawText("${plans.size} prov. activos", MARGIN + s1Cols[2] + 2f, totBaseY, paint(7.2f, colorTeal, bold = true))
        canvas.drawText(fmtNum(subtotalProducts), MARGIN + s1Cols[3] + 2f, totBaseY, paint(7.5f, colorNavy, bold = true, mono = true))
        canvas.drawText(fmtNum(ivaProducts), MARGIN + s1Cols[4] + 2f, totBaseY, paint(7.5f, colorNavy, bold = true, mono = true))
        canvas.drawText(fmtNum(transportReal), MARGIN + s1Cols[5] + 2f, totBaseY, paint(7.5f, colorNavy, bold = true, mono = true))
        canvas.drawText(fmtNum(grandTotalWithLogistics), MARGIN + s1Cols[6] + 2f, totBaseY, paint(7.8f, colorNavy, bold = true, mono = true))
        canvas.drawText(compactBs(grandTotalWithLogistics * bcvRate), MARGIN + s1Cols[7] + 2f, totBaseY, paint(6.8f, colorTeal, bold = true, mono = true))
        canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 19f, strokePaint(colorTeal, 0.8f))
        y += 24f

        // --- SECTION 2: CONSOLIDATED TRANSPORT PLAN (HOJA DE RUTA CHOFER) ---
        if (y > PAGE_HEIGHT - 160f) y = nextPage("Plan de Transporte")
        y = drawSectionTitle(canvas, y + 2f, "2. PLAN DE TRANSPORTE Y HOJA DE RUTA CONSOLIDADA")

        val freePlans = plans.filter { it.meetsFreeDelivery }
        val pickupPlans = plans.filter { !it.meetsFreeDelivery }

        // A) Delivery Gratis summary line
        canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 20f, Paint().apply { color = colorSoftGreen })
        val freeText = if (freePlans.isEmpty()) {
            "A) DELIVERY GRATIS: Ningún proveedor con Delivery Gratis activo en este lote."
        } else {
            val names = freePlans.joinToString(", ") { "${it.supplier.name} (${it.lines.size} ítems, ahorro viaje ${formatUsd(it.logisticsSavingsUsd)})" }
            "A) DELIVERY GRATIS (sin salida de vehículo): $names"
        }
        canvas.drawText(freeText.take(112), MARGIN + 6f, y + 13f, paint(7.5f, colorEmerald, bold = true))
        y += 24f

        // B) Retiro Propio grouped by Corridor
        if (pickupPlans.isNotEmpty()) {
            val byCorridor = pickupPlans.groupBy { it.supplier.corridor.ifBlank { "SIN CORREDOR ASIGNADO" } }
            byCorridor.forEach { (corridorName, corridorStops) ->
                if (y > PAGE_HEIGHT - 80f) y = nextPage("Plan de Transporte (cont.)")
                val corrIndiv = corridorStops.sumOf { it.individualTripUsd }
                val corrReal = corridorStops.sumOf { it.freightUsd }
                val corrSaved = corridorStops.sumOf { it.logisticsSavingsUsd }

                canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 15f, Paint().apply { color = colorNavy })
                canvas.drawText(
                    "B) CIRCUITO $corridorName — ${corridorStops.size} parada(s) • Viajes indiv: ${formatUsd(corrIndiv)} -> Consolidado: ${formatUsd(corrReal)} (Ahorro: ${formatUsd(corrSaved)})",
                    MARGIN + 5f,
                    y + 10.5f,
                    paint(7.2f, Color.WHITE, bold = true)
                )
                y += 16f

                corridorStops.forEachIndexed { sIdx, stop ->
                    if (y > PAGE_HEIGHT - 65f) y = nextPage("Plan de Transporte (cont.)")
                    if (sIdx % 2 == 1) {
                        canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 15f, Paint().apply { color = colorLightBg })
                    }
                    val sup = stop.supplier
                    val stopDesc = "Parada ${sIdx + 1}: ${sup.name} (${stop.lines.size} ítems • ${formatQty(sup.distanceKm)} km / ${sup.travelMinutes} min • Tel: ${sup.phone.ifBlank { "-" }})"
                    canvas.drawText(stopDesc.take(78), MARGIN + 6f, y + 10.5f, paint(7.2f, Color.BLACK))
                    val costTxt = "Indiv ${formatUsd(stop.individualTripUsd)} | Ruta ${formatUsd(stop.freightUsd)}"
                    canvas.drawText(costTxt, MARGIN + CONTENT_WIDTH - 142f, y + 10.5f, paint(7.2f, colorNavy, bold = true, mono = true))
                    canvas.drawLine(MARGIN, y + 15f, MARGIN + CONTENT_WIDTH, y + 15f, linePaint())
                    y += 15f
                }
                y += 4f
            }
        }
        canvas.drawText(
            "Resumen Logístico: Viajes individuales ${formatUsd(transportIndividual)}  |  Transporte consolidado real ${formatUsd(transportReal)}  |  Ahorro logístico total ${formatUsd(logisticsSavings)}",
            MARGIN + 2f,
            y + 10f,
            paint(7.5f, colorTeal, bold = true)
        )
        y += 18f

        // --- SECTION 3: ITEM-BY-ITEM COMPARATIVE QUOTATION ANALYSIS ---
        if (y > PAGE_HEIGHT - 130f) y = nextPage("Detalle Comparativo por Ítem")
        y = drawSectionTitle(canvas, y + 2f, "3. ANÁLISIS COMPARATIVO ÍTEM POR ÍTEM (QUÉ COMPRAMOS Y POR QUÉ)")

        val s3Cols = floatArrayOf(0f, 52f, 200f, 260f, 344f, 404f, 452f, 502f)
        val s3Headers = listOf("CÓDIGO", "DESCRIPCIÓN DEL ARTÍCULO", "CANT./EMP.", "PROVEEDOR", "CRITERIO", "P.U. BASE", "TOTAL c/IVA", "AHORRO")
        y = drawTableHeader(canvas, y, s3Headers, s3Cols)

        lines.forEachIndexed { idx, line ->
            val skuKey = line.product.sku.trim().uppercase(Locale.ROOT)
            val skuOffers = pricesBySku[skuKey].orEmpty().sortedBy { it.netBasePriceUsd(line.product.ivaPercent) }
            val hasCompRow = skuOffers.size > 1
            val rowH = if (hasCompRow) 28f else 19f
            if (y > PAGE_HEIGHT - 105f) {
                y = nextPage("Análisis Comparativo (cont.)")
                y = drawTableHeader(canvas, y, s3Headers, s3Cols)
            }
            if (idx % 2 == 1) {
                canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + rowH, Paint().apply { color = colorLightBg })
            }
            val sup = suppliersById[line.selectedSupplierId]
            val offersCount = skuOffers.size
            val qtyStr = if (line.packUnits > 1.0) {
                "${formatQty(line.realQuantity)} ${line.product.uom} (${line.packsToBuy}e)"
            } else {
                "${formatQty(line.realQuantity)} ${line.product.uom}"
            }
            val reasonStr = buildString {
                append(if (line.isManualSelection) "MANUAL" else "ÓPTIMO")
                if (offersCount > 0) append(" (${offersCount}p)")
            }
            val baseY = y + 12f
            canvas.drawText(line.product.sku.take(10), MARGIN + 2f, baseY, paint(7f, colorNavy, bold = true, mono = true))
            canvas.drawText(line.product.description.take(32), MARGIN + s3Cols[1] + 2f, baseY, paint(7.2f, Color.BLACK))
            canvas.drawText(qtyStr.take(13), MARGIN + s3Cols[2] + 2f, baseY, paint(7f, Color.BLACK, mono = true))
            canvas.drawText((sup?.name ?: "Sin asignar").take(15), MARGIN + s3Cols[3] + 2f, baseY, paint(7.2f, colorNavy, bold = true))
            canvas.drawText(reasonStr.take(13), MARGIN + s3Cols[4] + 2f, baseY, paint(6.8f, if (line.isManualSelection) colorAmber else colorEmerald, bold = true))
            canvas.drawText(fmtNum(line.unitBasePriceUsd), MARGIN + s3Cols[5] + 2f, baseY, paint(7.2f, Color.BLACK, mono = true))
            canvas.drawText(fmtNum(line.lineTotalWithIvaUsd), MARGIN + s3Cols[6] + 2f, baseY, paint(7.2f, colorNavy, bold = true, mono = true))
            canvas.drawText(
                if (line.marketSavingsUsd > 0.01) "+${fmtNum(line.marketSavingsUsd)}" else "-",
                MARGIN + s3Cols[7] + 2f,
                baseY,
                paint(7f, if (line.marketSavingsUsd > 0.01) colorEmerald else colorSlate, mono = true)
            )
            if (hasCompRow) {
                val compSummary = skuOffers.take(4).joinToString("  |  ") { off ->
                    val net = off.netBasePriceUsd(line.product.ivaPercent)
                    val mark = if (off.supplierId == line.selectedSupplierId) "✓ " else ""
                    "$mark${off.supplierName.take(15)}: $${String.format(Locale.US, "%.2f", net)}"
                }
                canvas.drawText(
                    "Comparativo: ${compSummary.take(102)}",
                    MARGIN + 6f,
                    y + 23.5f,
                    paint(6.4f, colorTeal)
                )
            }
            canvas.drawLine(MARGIN, y + rowH, MARGIN + CONTENT_WIDTH, y + rowH, linePaint())
            y += rowH
        }

        // --- SECTION 3B: CUADRO COMPARATIVO GERENCIAL LADO A LADO ---
        val topMatrixSuppliers = rememberMatrixSuppliers(lines, pricesBySku, suppliersById)
        if (topMatrixSuppliers.size >= 2) {
            if (y > PAGE_HEIGHT - 160f) y = nextPage("Cuadro Comparativo Lado a Lado")
            y = drawSectionTitle(canvas, y + 6f, "3B. CUADRO COMPARATIVO GERENCIAL (PROVEEDORES LADO A LADO)")
            val supCount = topMatrixSuppliers.size.coerceAtMost(4)
            val matrixSups = topMatrixSuppliers.take(supCount)
            val itemColW = 172f
            val qtyColW = 46f
            val supColW = (CONTENT_WIDTH - itemColW - qtyColW) / supCount.toFloat()
            val mCols = FloatArray(2 + supCount)
            mCols[0] = 0f
            mCols[1] = itemColW
            for (i in 0 until supCount) {
                mCols[2 + i] = itemColW + qtyColW + i * supColW
            }
            val mHeaders = buildList {
                add("ARTÍCULO / SKU")
                add("CANT.")
                matrixSups.forEach { add(it.name.take(15).uppercase(Locale.ROOT)) }
            }
            y = drawTableHeader(canvas, y, mHeaders, mCols)

            val supTotals = DoubleArray(supCount)
            val supWonCount = IntArray(supCount)
            lines.forEachIndexed { idx, line ->
                if (y > PAGE_HEIGHT - 95f) {
                    y = nextPage("Cuadro Comparativo (cont.)")
                    y = drawTableHeader(canvas, y, mHeaders, mCols)
                }
                if (idx % 2 == 1) {
                    canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 18f, Paint().apply { color = colorLightBg })
                }
                val skuKey = line.product.sku.trim().uppercase(Locale.ROOT)
                val offersBySup = pricesBySku[skuKey].orEmpty().associateBy { it.supplierId }
                val baseY = y + 12f
                val label = if (overrides?.showCodes == false) line.product.description.take(30) else "${line.product.sku.take(8)} ${line.product.description.take(22)}"
                canvas.drawText(label, MARGIN + 2f, baseY, paint(6.8f, Color.BLACK, bold = true))
                canvas.drawText(formatQty(line.realQuantity), MARGIN + mCols[1] + 2f, baseY, paint(6.8f, colorSlate, mono = true))
                matrixSups.forEachIndexed { sIdx, sup ->
                    val off = offersBySup[sup.id]
                    val isWinner = sup.id == line.selectedSupplierId
                    if (isWinner) {
                        supWonCount[sIdx]++
                        canvas.drawRect(
                            MARGIN + mCols[2 + sIdx],
                            y + 1f,
                            MARGIN + mCols[2 + sIdx] + supColW - 1f,
                            y + 17f,
                            Paint().apply { color = colorSoftGreen }
                        )
                    }
                    val cellTxt = if (off != null) {
                        val net = off.netBasePriceUsd(line.product.ivaPercent)
                        val lineSub = net * line.realQuantity
                        supTotals[sIdx] += lineSub
                        val mark = if (isWinner) "★ " else ""
                        "$mark${fmtNum(net)} (${fmtNum(lineSub)})"
                    } else if (isWinner) {
                        val lineSub = line.unitBasePriceUsd * line.realQuantity
                        supTotals[sIdx] += lineSub
                        "★ ${fmtNum(line.unitBasePriceUsd)}"
                    } else {
                        "—"
                    }
                    canvas.drawText(
                        cellTxt.take(18),
                        MARGIN + mCols[2 + sIdx] + 2f,
                        baseY,
                        paint(6.5f, if (isWinner) colorEmerald else Color.BLACK, bold = isWinner, mono = true)
                    )
                }
                canvas.drawLine(MARGIN, y + 18f, MARGIN + CONTENT_WIDTH, y + 18f, linePaint())
                y += 18f
            }

            // Matrix totals footer
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 20f, Paint().apply { color = colorSoftTeal })
            canvas.drawText("TOTAL BASE / ADJUDICADOS", MARGIN + 3f, y + 13f, paint(7f, colorNavy, bold = true))
            matrixSups.forEachIndexed { sIdx, sup ->
                val totStr = "${fmtNum(supTotals[sIdx])} (${supWonCount[sIdx]}★)"
                canvas.drawText(totStr.take(18), MARGIN + mCols[2 + sIdx] + 2f, y + 13f, paint(6.8f, colorNavy, bold = true, mono = true))
            }
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 20f, strokePaint(colorTeal, 0.8f))
            y += 24f
        }

        // --- SECTION 4: OPTIONAL AI SUMMARY + FISCAL TOTALS & MANAGEMENT SIGNATURES ---
        if (aiOptimization != null) {
            if (y > PAGE_HEIGHT - 160f) y = nextPage("Dictamen IA y Aprobación")
            y += 8f
            val aiBoxTop = y
            val summaryText = buildString {
                append(aiOptimization.executiveSummary)
                if (aiOptimization.consolidationTips.isNotEmpty()) {
                    append(" • ")
                    append(aiOptimization.consolidationTips.take(2).joinToString(" • "))
                }
            }
            canvas.drawRect(MARGIN, aiBoxTop, MARGIN + CONTENT_WIDTH, aiBoxTop + 56f, Paint().apply { color = colorSoftTeal })
            canvas.drawRect(MARGIN, aiBoxTop, MARGIN + CONTENT_WIDTH, aiBoxTop + 56f, strokePaint(colorTeal, 0.8f))
            canvas.drawText("RECOMENDACIÓN DE OPTIMIZACIÓN IA:", MARGIN + 8f, aiBoxTop + 13f, paint(7.8f, colorTeal, bold = true))
            drawWrapped(canvas, summaryText, MARGIN + 8f, aiBoxTop + 25f, CONTENT_WIDTH - 16f, 10f, paint(7.5f, Color.BLACK), maxLines = 3)
            y = aiBoxTop + 62f
        }

        // Signatures block at bottom (ensure room)
        if (overrides?.showSignatures != false) {
            if (y > PAGE_HEIGHT - 105f) y = nextPage("Aprobación Gerencial")
            val sigY = maxOf(y + 18f, PAGE_HEIGHT - 96f)
            val colW = CONTENT_WIDTH / 3f
            val labels = listOf(
                "ELABORADO POR" to "Compras / Operaciones",
                "REVISADO POR" to "Administración / Tesorería",
                "APROBADO POR" to "Gerencia / Dirección General"
            )
            labels.forEachIndexed { idx, (topLbl, subLbl) ->
                val sx = MARGIN + idx * colW + 10f
                val ex = MARGIN + (idx + 1) * colW - 10f
                canvas.drawLine(sx, sigY + 26f, ex, sigY + 26f, Paint().apply { color = colorNavy; strokeWidth = 0.9f })
                canvas.drawText(topLbl, sx, sigY + 38f, paint(7.5f, colorNavy, bold = true))
                canvas.drawText(subLbl, sx, sigY + 49f, paint(7f, colorSlate))
            }
        }

        drawFooter(canvas, pageNum, overrides?.footerNote?.ifBlank { company.shortName } ?: company.shortName, dateStr)
        doc.finishPage(page)

        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }

    private fun rememberMatrixSuppliers(
        lines: List<QuoteDraftLine>,
        pricesBySku: Map<String, List<SupplierPriceEntry>>,
        suppliersById: Map<String, Supplier>
    ): List<Supplier> {
        val scoreMap = linkedMapOf<String, Int>()
        lines.forEach { line ->
            if (line.selectedSupplierId.isNotBlank()) {
                scoreMap[line.selectedSupplierId] = (scoreMap[line.selectedSupplierId] ?: 0) + 3
            }
            val skuKey = line.product.sku.trim().uppercase(Locale.ROOT)
            pricesBySku[skuKey].orEmpty().forEach { off ->
                scoreMap[off.supplierId] = (scoreMap[off.supplierId] ?: 0) + 1
            }
        }
        return scoreMap.entries
            .sortedByDescending { it.value }
            .mapNotNull { suppliersById[it.key] }
    }

    private fun drawHeader(
        canvas: Canvas,
        context: Context,
        company: Company,
        batchTitle: String,
        requesterName: String,
        mode: QuoteBatchMode,
        dateStr: String,
        bcvRate: Double,
        overrides: PdfTextOverrides? = null
    ): Float {
        val top = MARGIN
        val bannerH = 74f
        canvas.drawRoundRect(RectF(MARGIN, top, MARGIN + CONTENT_WIDTH, top + bannerH), 6f, 6f, Paint().apply { color = colorNavy })

        val logoScale = (overrides?.logoScale ?: 1.0f).coerceIn(0.6f, 1.4f)
        val logoSize = (54f * logoScale).coerceIn(34f, 62f)
        val logoTop = top + (bannerH - logoSize) / 2f
        val logoPos = overrides?.logoPosition?.uppercase(Locale.ROOT) ?: "LEFT"
        val logoRect = when (logoPos) {
            "RIGHT" -> RectF(MARGIN + CONTENT_WIDTH - logoSize - 10f, logoTop, MARGIN + CONTENT_WIDTH - 10f, logoTop + logoSize)
            "CENTER" -> RectF(MARGIN + (CONTENT_WIDTH - logoSize) / 2f, logoTop, MARGIN + (CONTENT_WIDTH + logoSize) / 2f, logoTop + logoSize)
            else -> RectF(MARGIN + 10f, logoTop, MARGIN + 10f + logoSize, logoTop + logoSize)
        }
        val drawnLogo = CompanyBrandHelper.drawLogoOrInitialsInSquare(
            canvas = canvas,
            context = context,
            company = company,
            containerBox = logoRect,
            maxDimPx = 180
        )
        val textStartX = if (logoPos == "LEFT") drawnLogo.right + 10f else MARGIN + 10f
        val headerTitle = overrides?.title?.ifBlank { "COTIZACIÓN GENERAL DE COMPRAS — GERENCIA" } ?: "COTIZACIÓN GENERAL DE COMPRAS — GERENCIA"

        canvas.drawText(headerTitle.take(44), textStartX, top + 21f, paint(11f, Color.WHITE, bold = true))
        canvas.drawText(company.name.take(54), textStartX, top + 35f, paint(8.5f, Color.parseColor("#E2E8F0"), bold = true))
        val seniatStr = if (company.withholdingAgent) {
            "RIF ${company.rif} • Agente Ret. IVA ${company.withholdingPercent}%"
        } else {
            "RIF ${company.rif} • Contribuyente Ordinario (NO Agente Ret. IVA)"
        }
        canvas.drawText(seniatStr, textStartX, top + 48f, paint(7.5f, Color.parseColor("#CBD5E1")))
        canvas.drawText(
            "Lote: ${batchTitle.take(44)} • ${mode.shortLabel}",
            textStartX,
            top + 61f,
            paint(7.5f, Color.parseColor("#99F6E4"), bold = true)
        )

        // Right metadata box inside banner
        val metaX = if (logoPos == "RIGHT") logoRect.left - 138f else MARGIN + CONTENT_WIDTH - 135f
        canvas.drawText("Fecha: $dateStr", metaX, top + 21f, paint(7.5f, Color.WHITE, bold = true))
        canvas.drawText("BCV: Bs. ${String.format(Locale.US, "%.4f", bcvRate)}/$", metaX, top + 35f, paint(7.5f, Color.parseColor("#99F6E4"), bold = true, mono = true))
        canvas.drawText("Solicita: ${requesterName.take(18)}", metaX, top + 48f, paint(7.2f, Color.parseColor("#E2E8F0")))
        canvas.drawText("Base: ${company.warehouseName.take(18)}", metaX, top + 61f, paint(7.2f, Color.parseColor("#CBD5E1")))

        return top + bannerH + 10f
    }

    private fun drawExecutiveKpiStrip(
        canvas: Canvas,
        startY: Float,
        itemCount: Int,
        supplierCount: Int,
        productsWithIva: Double,
        transportReal: Double,
        logisticsSavings: Double,
        grandTotal: Double,
        netPayable: Double,
        withholding: Double,
        marketSavings: Double,
        bcvRate: Double,
        company: Company
    ): Float {
        val boxH = 44f
        val gap = 6f
        val boxW = (CONTENT_WIDTH - gap * 3) / 4f

        data class KpiCard(val title: String, val value: String, val sub: String, val bg: Int, val accent: Int)
        val cards = listOf(
            KpiCard(
                "TOTAL GENERAL (c/LOG.)",
                formatUsd(grandTotal),
                formatBs(grandTotal, bcvRate),
                colorSoftTeal,
                colorNavy
            ),
            KpiCard(
                "NETO A PAGAR PROV.",
                formatUsd(netPayable),
                if (company.withholdingAgent) "Ret. SENIAT -${formatUsd(withholding)}" else "Sin Retención IVA (0%)",
                colorLightBg,
                colorTeal
            ),
            KpiCard(
                "LOGÍSTICA CONSOLIDADA",
                formatUsd(transportReal),
                "Ahorro ruta: ${formatUsd(logisticsSavings)} • $supplierCount prov.",
                colorLightBg,
                colorAmber
            ),
            KpiCard(
                "AHORRO vs MERCADO",
                formatUsd(marketSavings),
                "$itemCount ítems • Prod: ${formatUsd(productsWithIva)}",
                colorSoftGreen,
                colorEmerald
            )
        )

        cards.forEachIndexed { idx, c ->
            val left = MARGIN + idx * (boxW + gap)
            val rect = RectF(left, startY, left + boxW, startY + boxH)
            canvas.drawRoundRect(rect, 5f, 5f, Paint().apply { color = c.bg })
            canvas.drawRoundRect(rect, 5f, 5f, strokePaint(colorBorder, 0.7f))
            canvas.drawText(c.title, left + 6f, startY + 12f, paint(6.6f, colorSlate, bold = true))
            canvas.drawText(c.value, left + 6f, startY + 26f, paint(10.5f, c.accent, bold = true, mono = true))
            canvas.drawText(c.sub.take(26), left + 6f, startY + 38f, paint(6.6f, colorSlate))
        }
        return startY + boxH + 6f
    }

    private fun drawSectionTitle(canvas: Canvas, y: Float, title: String): Float {
        canvas.drawText(title, MARGIN, y + 10f, paint(8.5f, colorNavy, bold = true))
        canvas.drawLine(MARGIN, y + 14f, MARGIN + CONTENT_WIDTH, y + 14f, Paint().apply { color = colorTeal; strokeWidth = 1.2f })
        return y + 18f
    }

    private fun drawTableHeader(canvas: Canvas, y: Float, headers: List<String>, cols: FloatArray): Float {
        canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 16f, Paint().apply { color = colorNavy })
        val p = paint(6.8f, Color.WHITE, bold = true)
        headers.forEachIndexed { i, h ->
            canvas.drawText(h, MARGIN + cols[i] + 2f, y + 11f, p)
        }
        return y + 16f
    }

    private fun drawFooter(canvas: Canvas, pageNum: Int, shortName: String, dateStr: String) {
        val y = PAGE_HEIGHT - 20f
        canvas.drawLine(MARGIN, y - 8f, MARGIN + CONTENT_WIDTH, y - 8f, linePaint())
        canvas.drawText(
            "Kálpe • $shortName • Cotización General para Gerencia • $dateStr",
            MARGIN,
            y,
            paint(7f, colorSlate)
        )
        canvas.drawText("Página $pageNum", MARGIN + CONTENT_WIDTH - 42f, y, paint(7f, colorSlate, bold = true))
    }

    private fun drawWrapped(
        canvas: Canvas,
        text: String,
        x: Float,
        startY: Float,
        maxWidth: Float,
        lineHeight: Float,
        paint: Paint,
        maxLines: Int
    ) {
        val words = text.split(Regex("\\s+"))
        var line = StringBuilder()
        var cy = startY
        var count = 0
        for (w in words) {
            val candidate = if (line.isEmpty()) w else "$line $w"
            if (paint.measureText(candidate) <= maxWidth) {
                line = StringBuilder(candidate)
            } else {
                canvas.drawText(line.toString(), x, cy, paint)
                cy += lineHeight
                count++
                if (count >= maxLines) return
                line = StringBuilder(w)
            }
        }
        if (line.isNotEmpty() && count < maxLines) {
            canvas.drawText(line.toString(), x, cy, paint)
        }
    }

    private fun paint(size: Float, color: Int, bold: Boolean = false, mono: Boolean = false): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = when {
                mono && bold -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                mono -> Typeface.MONOSPACE
                bold -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                else -> Typeface.SANS_SERIF
            }
        }

    private fun linePaint(): Paint = Paint().apply { color = colorBorder; strokeWidth = 0.55f }

    private fun strokePaint(color: Int, width: Float): Paint = Paint().apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width
    }

    private fun fmtNum(v: Double): String = "$" + String.format(Locale.US, "%.2f", v)

    private fun compactBs(bs: Double): String = when {
        bs >= 1_000_000.0 -> String.format(Locale.US, "%.2fM", bs / 1_000_000.0)
        bs >= 1_000.0 -> String.format(Locale.US, "%.1fk", bs / 1_000.0)
        else -> String.format(Locale.US, "%.0f", bs)
    }
}
