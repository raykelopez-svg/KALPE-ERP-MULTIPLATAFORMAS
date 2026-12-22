package com.kalpe.app.data.pdf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.kalpe.app.data.industrial.BomFormula
import com.kalpe.app.data.industrial.FefoBatchEngine
import com.kalpe.app.data.industrial.InventoryBatch
import com.kalpe.app.data.industrial.ProductionOrder
import com.kalpe.app.data.industrial.QaInspection
import com.kalpe.app.data.industrial.Warehouse
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.KardexMovement
import com.kalpe.app.data.qr.QrCodeGenerator
import com.kalpe.app.ui.components.CompanyBrandHelper
import com.kalpe.app.ui.components.formatQty
import com.kalpe.app.ui.components.formatUsd
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object IndustrialPdfGenerator {

    private const val PAGE_WIDTH = 612
    private const val PAGE_HEIGHT = 792
    private const val MARGIN = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN

    private val colorSlate = Color.parseColor("#475569")
    private val colorLightBg = Color.parseColor("#F1F5F9")
    private val colorBorder = Color.parseColor("#CBD5E1")
    private val colorDanger = Color.parseColor("#B91C1C")
    private val colorAmber = Color.parseColor("#B45309")
    private val colorGreen = Color.parseColor("#047857")

    fun buildFefoPickingPdf(
        company: Company,
        warehouses: List<Warehouse>,
        batches: List<InventoryBatch>,
        selectedWarehouseId: String?,
        context: Context? = null
    ): ByteArray {
        val doc = PdfDocument()
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val primary = CompanyBrandHelper.brandColorInt(company)
        val secondary = CompanyBrandHelper.secondaryBrandColorInt(company)
        val whName = warehouses.firstOrNull { it.id == selectedWarehouseId }?.name ?: "Todos los Almacenes"

        val filtered = batches
            .filter { selectedWarehouseId.isNullOrBlank() || it.warehouseId == selectedWarehouseId }
            .filter { it.availableQty > 0.0 }
            .sortedWith(compareBy<InventoryBatch>({ it.expirationDate.ifBlank { "9999-12-31" } }, { it.productSku }, { it.batchCode }))

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas

        var y = drawBanner(
            canvas = canvas,
            company = company,
            title = "HOJA DE PICKING FEFO / LOTES",
            code = "FEFO-${today.replace("-", "")}",
            subtitle = "$whName • ${filtered.size} lotes activos",
            qrPayload = "KALPE|FEFO|${company.rif}|$today",
            context = context,
            primary = primary,
            secondary = secondary
        )

        y = drawTableHeader(
            canvas = canvas,
            y = y,
            headers = listOf("LOTE", "SKU / ARTÍCULO", "ALMACÉN", "VENCE", "QA", "DISP.", "COSTO"),
            offsets = floatArrayOf(0f, 82f, 258f, 342f, 408f, 464f, 504f),
            primary = primary
        )

        val mono = textPaint(7.6f, primary, bold = true, mono = true)
        val body = textPaint(7.8f, Color.BLACK, bold = false)
        val num = textPaint(7.8f, Color.BLACK, bold = false, mono = true)
        val borderPaint = Paint().apply { color = colorBorder; strokeWidth = 0.6f }

        filtered.forEachIndexed { idx, b ->
            if (y > PAGE_HEIGHT - 70f) {
                drawFooter(canvas, pageNum, company.shortName)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                y = MARGIN + 10f
                y = drawTableHeader(
                    canvas = canvas,
                    y = y,
                    headers = listOf("LOTE", "SKU / ARTÍCULO", "ALMACÉN", "VENCE", "QA", "DISP.", "COSTO"),
                    offsets = floatArrayOf(0f, 82f, 258f, 342f, 408f, 464f, 504f),
                    primary = primary
                )
            }
            if (idx % 2 == 1) {
                canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 18f, Paint().apply { color = colorLightBg })
            }
            val sem = FefoBatchEngine.evaluateSemaphore(b.expirationDate, today)
            val expPaint = when (sem.name) {
                "VENCIDO", "CRITICO_30D" -> textPaint(7.6f, colorDanger, bold = true, mono = true)
                "PREVENTIVO_90D" -> textPaint(7.6f, colorAmber, bold = true, mono = true)
                else -> textPaint(7.6f, colorGreen, bold = false, mono = true)
            }
            val baseY = y + 12.5f
            canvas.drawText(b.batchCode.take(13), MARGIN + 3f, baseY, mono)
            canvas.drawText("${b.productSku.take(10)} ${b.productName}".take(31), MARGIN + 84f, baseY, body)
            canvas.drawText(b.warehouseName.ifBlank { "-" }.take(14), MARGIN + 260f, baseY, body)
            canvas.drawText(b.expirationDate.ifBlank { "S/V" }.take(10), MARGIN + 344f, baseY, expPaint)
            canvas.drawText(b.qaStatus.take(9), MARGIN + 410f, baseY, body)
            canvas.drawText(formatQty(b.availableQty), MARGIN + 466f, baseY, num)
            canvas.drawText(formatUsd(b.unitCostUsd), MARGIN + 506f, baseY, num)
            canvas.drawLine(MARGIN, y + 18f, MARGIN + CONTENT_WIDTH, y + 18f, borderPaint)
            y += 18f
        }

        drawFooter(canvas, pageNum, company.shortName)
        doc.finishPage(page)
        return ByteArrayOutputStream().use { doc.writeTo(it); doc.close(); it.toByteArray() }
    }

    fun buildManufacturingOrderPdf(
        company: Company,
        order: ProductionOrder,
        bom: BomFormula?,
        context: Context? = null
    ): ByteArray {
        val doc = PdfDocument()
        val primary = CompanyBrandHelper.brandColorInt(company)
        val secondary = CompanyBrandHelper.secondaryBrandColorInt(company)
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val canvas = page.canvas

        var y = drawBanner(
            canvas = canvas,
            company = company,
            title = "ORDEN DE PRODUCCIÓN",
            code = order.orderCode,
            subtitle = "${order.statusEnum().label} • Lote ${order.batchCode.ifBlank { "Pendiente" }}",
            qrPayload = "KALPE|OP|${order.orderCode}|${order.outputSku}|${order.batchCode}",
            context = context,
            primary = primary,
            secondary = secondary
        )

        val infoPaint = textPaint(8.5f, Color.BLACK, bold = false)
        val labelPaint = textPaint(8.5f, primary, bold = true)
        canvas.drawText("Producto Terminado: ${order.outputSku} — ${order.outputName}", MARGIN, y + 12f, labelPaint)
        y += 16f
        canvas.drawText("Planificado: ${formatQty(order.plannedQty)} • Producido Real: ${formatQty(order.actualProducedQty)} • Merma: ${formatQty(order.scrapQty)}", MARGIN, y + 12f, infoPaint)
        y += 16f
        canvas.drawText("Costo MP: ${formatUsd(order.totalMaterialCostUsd)} • MO: ${formatUsd(order.laborCostUsd)} • CIF: ${formatUsd(order.overheadCostUsd)} • Costo Unitario Real: ${formatUsd(order.actualUnitCostUsd)}", MARGIN, y + 12f, infoPaint)
        y += 16f
        if (order.deviationReason.isNotBlank()) {
            canvas.drawText("Motivo de Desviación / Merma: ${order.deviationReason.take(90)}", MARGIN, y + 12f, textPaint(8.5f, colorDanger, bold = true))
            y += 16f
        }
        if (bom != null && bom.safetyPpeNotes.isNotBlank()) {
            canvas.drawText("EPP / Seguridad Planta: ${bom.safetyPpeNotes.take(90)}", MARGIN, y + 12f, infoPaint)
            y += 16f
        }

        y += 6f
        y = drawTableHeader(
            canvas = canvas,
            y = y,
            headers = listOf("MATERIA PRIMA", "LOTE CONSUMIDO", "CANT. BASE", "COSTO UNIT.", "TOTAL USD"),
            offsets = floatArrayOf(0f, 185f, 320f, 402f, 476f),
            primary = primary
        )
        val consumed = order.parsedConsumedBatches()
        val mono = textPaint(8f, primary, bold = true, mono = true)
        val num = textPaint(8f, Color.BLACK, bold = false, mono = true)
        consumed.forEachIndexed { idx, c ->
            if (y > PAGE_HEIGHT - 80f) return@forEachIndexed
            if (idx % 2 == 1) {
                canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 18f, Paint().apply { color = colorLightBg })
            }
            val baseY = y + 12.5f
            canvas.drawText("${c.ingredientSku} ${c.ingredientName}".take(34), MARGIN + 4f, baseY, infoPaint)
            canvas.drawText(c.batchCode.take(18), MARGIN + 187f, baseY, mono)
            canvas.drawText(formatQty(c.consumedBaseQty), MARGIN + 322f, baseY, num)
            canvas.drawText(formatUsd(c.unitCostUsd), MARGIN + 404f, baseY, num)
            canvas.drawText(formatUsd(c.totalCostUsd), MARGIN + 478f, baseY, num)
            y += 18f
        }

        drawFooter(canvas, 1, company.shortName)
        doc.finishPage(page)
        return ByteArrayOutputStream().use { doc.writeTo(it); doc.close(); it.toByteArray() }
    }

    fun buildRecallTraceabilityPdf(
        company: Company,
        batchCode: String,
        matchingBatches: List<InventoryBatch>,
        relatedOrders: List<ProductionOrder>,
        relatedInspections: List<QaInspection>,
        relatedKardex: List<KardexMovement>,
        context: Context? = null
    ): ByteArray {
        val doc = PdfDocument()
        val primary = CompanyBrandHelper.brandColorInt(company)
        val secondary = CompanyBrandHelper.secondaryBrandColorInt(company)
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val canvas = page.canvas

        var y = drawBanner(
            canvas = canvas,
            company = company,
            title = "REPORTE DE RECALL Y TRAZABILIDAD",
            code = batchCode.uppercase(Locale.ROOT),
            subtitle = "Auditoría 360° • Origen, Planta, QA y Despachos",
            qrPayload = "KALPE|RECALL|${company.rif}|$batchCode",
            context = context,
            primary = primary,
            secondary = secondary
        )

        val secPaint = textPaint(9f, primary, bold = true)
        val rowPaint = textPaint(8f, Color.BLACK, bold = false)

        canvas.drawText("1. EXISTENCIAS DEL LOTE (${matchingBatches.size})", MARGIN, y + 12f, secPaint)
        y += 18f
        matchingBatches.take(6).forEach { b ->
            canvas.drawText("• ${b.warehouseName}: ${b.productSku} ${b.productName} | Disp: ${formatQty(b.availableQty)} | QA: ${b.qaStatus} | Vence: ${b.expirationDate.ifBlank { "S/V" }}".take(98), MARGIN + 6f, y, rowPaint)
            y += 13f
        }
        if (matchingBatches.isEmpty()) {
            canvas.drawText("• Sin stock remanente en almacenes.", MARGIN + 6f, y, rowPaint); y += 13f
        }

        y += 8f
        canvas.drawText("2. ÓRDENES DE PRODUCCIÓN ASOCIADAS (${relatedOrders.size})", MARGIN, y + 12f, secPaint)
        y += 18f
        relatedOrders.take(8).forEach { op ->
            canvas.drawText("• ${op.orderCode} (${op.status}): ${op.outputName} | Lote salida: ${op.batchCode.ifBlank { "-" }} | Producido: ${formatQty(op.actualProducedQty)}".take(98), MARGIN + 6f, y, rowPaint)
            y += 13f
        }
        if (relatedOrders.isEmpty()) {
            canvas.drawText("• Sin OPs vinculadas.", MARGIN + 6f, y, rowPaint); y += 13f
        }

        y += 8f
        canvas.drawText("3. INSPECCIONES QA Y COA (${relatedInspections.size})", MARGIN, y + 12f, secPaint)
        y += 18f
        relatedInspections.take(6).forEach { qa ->
            canvas.drawText("• ${qa.inspectionCode.ifBlank { qa.id.take(8) }} (${qa.decision}): Inspector ${qa.inspectorName} | Fecha: ${qa.inspectionDate.ifBlank { "-" }}".take(98), MARGIN + 6f, y, rowPaint)
            y += 13f
        }
        if (relatedInspections.isEmpty()) {
            canvas.drawText("• Sin inspecciones QA registradas.", MARGIN + 6f, y, rowPaint); y += 13f
        }

        y += 8f
        canvas.drawText("4. TRAZABILIDAD KARDEX Y DESPACHOS (${relatedKardex.size})", MARGIN, y + 12f, secPaint)
        y += 18f
        relatedKardex.take(12).forEach { k ->
            if (y < PAGE_HEIGHT - 55f) {
                canvas.drawText("• [${k.movementType}] Doc ${k.documentRef} | Cant ${formatQty(k.quantity)} | ${k.notes}".take(98), MARGIN + 6f, y, rowPaint)
                y += 13f
            }
        }
        if (relatedKardex.isEmpty()) {
            canvas.drawText("• Sin movimientos Kardex registrados para este lote.", MARGIN + 6f, y, rowPaint)
        }

        drawFooter(canvas, 1, company.shortName)
        doc.finishPage(page)
        return ByteArrayOutputStream().use { doc.writeTo(it); doc.close(); it.toByteArray() }
    }

    private fun drawBanner(
        canvas: Canvas,
        company: Company,
        title: String,
        code: String,
        subtitle: String,
        qrPayload: String,
        context: Context?,
        primary: Int,
        secondary: Int
    ): Float {
        val headerH = 78f
        val rect = RectF(MARGIN, MARGIN, MARGIN + CONTENT_WIDTH, MARGIN + headerH)
        canvas.drawRoundRect(rect, 6f, 6f, Paint().apply { color = Color.WHITE })
        canvas.drawRoundRect(rect, 6f, 6f, Paint().apply { color = colorBorder; style = Paint.Style.STROKE; strokeWidth = 0.9f })
        canvas.drawRect(MARGIN, MARGIN, MARGIN + CONTENT_WIDTH * 0.68f, MARGIN + 5f, Paint().apply { color = primary })
        canvas.drawRect(MARGIN + CONTENT_WIDTH * 0.68f, MARGIN, MARGIN + CONTENT_WIDTH, MARGIN + 5f, Paint().apply { color = secondary })

        val logoBox = RectF(MARGIN + 10f, MARGIN + 14f, MARGIN + 62f, MARGIN + 66f)
        val drawnLogo = CompanyBrandHelper.drawLogoOrInitialsInSquare(canvas, context, company, logoBox, maxDimPx = 250)

        val qrSize = 52f
        val qrBitmap = QrCodeGenerator.generateBitmap(qrPayload, sizePx = 160, darkColor = primary)
        val docRight = MARGIN + CONTENT_WIDTH - 8f - (if (qrBitmap != null) qrSize + 8f else 0f)
        val docLeft = docRight - 178f
        canvas.drawRoundRect(RectF(docLeft, MARGIN + 12f, docRight, MARGIN + headerH - 8f), 5f, 5f, Paint().apply { color = primary })

        val rAlign = Paint.Align.RIGHT
        canvas.drawText(title.take(28), docRight - 8f, MARGIN + 26f, textPaint(7.8f, Color.parseColor("#E0F2FE"), bold = true).apply { textAlign = rAlign })
        canvas.drawText(code.take(18), docRight - 8f, MARGIN + 44f, textPaint(10.8f, Color.WHITE, bold = true, mono = true).apply { textAlign = rAlign })
        canvas.drawText(subtitle.take(30), docRight - 8f, MARGIN + 60f, textPaint(7.2f, Color.parseColor("#F1F5F9"), bold = false).apply { textAlign = rAlign })

        if (qrBitmap != null) {
            canvas.drawBitmap(qrBitmap, null, RectF(docRight + 6f, MARGIN + 14f, docRight + 6f + qrSize, MARGIN + 14f + qrSize), null)
        }

        val textX = drawnLogo.right + 10f
        canvas.drawText(company.name.take(34), textX, MARGIN + 26f, textPaint(10f, primary, bold = true))
        canvas.drawText("RIF: ${company.rif} • ${company.shortName}".take(38), textX, MARGIN + 42f, textPaint(7.8f, colorSlate, bold = false))
        canvas.drawText(company.fiscalAddress.ifBlank { company.warehouseName }.take(42), textX, MARGIN + 56f, textPaint(7.5f, colorSlate, bold = false))
        return MARGIN + headerH + 10f
    }

    private fun drawTableHeader(
        canvas: Canvas,
        y: Float,
        headers: List<String>,
        offsets: FloatArray,
        primary: Int
    ): Float {
        canvas.drawRoundRect(RectF(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 20f), 4f, 4f, Paint().apply { color = primary })
        val p = textPaint(7.6f, Color.WHITE, bold = true)
        headers.forEachIndexed { idx, h ->
            canvas.drawText(h, MARGIN + offsets[idx] + 3f, y + 13.5f, p)
        }
        return y + 20f
    }

    private fun drawFooter(canvas: Canvas, pageNum: Int, companyShort: String) {
        canvas.drawText("Generado por Kálpe • $companyShort • Documento Industrial", MARGIN, PAGE_HEIGHT - 22f, textPaint(7.5f, colorSlate, bold = false))
        canvas.drawText("Página $pageNum", MARGIN + CONTENT_WIDTH, PAGE_HEIGHT - 22f, textPaint(7.5f, colorSlate, bold = false).apply { textAlign = Paint.Align.RIGHT })
    }

    private fun textPaint(size: Float, color: Int, bold: Boolean, mono: Boolean = false): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = Typeface.create(
                if (mono) Typeface.MONOSPACE else Typeface.SANS_SERIF,
                if (bold) Typeface.BOLD else Typeface.NORMAL
            )
        }
}
