package com.kalpe.app.data.pdf

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.pos.PosCalculator
import com.kalpe.app.data.pos.PosKdsStation
import com.kalpe.app.data.pos.PosOrder
import com.kalpe.app.data.pos.PosPaymentMethod
import com.kalpe.app.data.pos.PosShift
import com.kalpe.app.data.pos.PosShiftCloseSummary
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Thermal 58 mm (164 pt) / 80 mm (226 pt) PDF generator for POS HoReCa.
 * Complies with SENIAT rules by printing "DOCUMENTO NO FISCAL — NOTA DE CONSUMO / CONTROL INTERNO"
 * prominently on every customer-facing receipt and closing report.
 */
object PosThermalPdfGenerator {

    private fun widthPts(paperWidthMm: Int): Int = if (paperWidthMm == 58) 164 else 226
    private fun margin(paperWidthMm: Int): Float = if (paperWidthMm == 58) 8f else 10f

    private fun paint(
        size: Float,
        bold: Boolean = false,
        mono: Boolean = false,
        align: Paint.Align = Paint.Align.LEFT,
        color: Int = Color.BLACK
    ): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        textAlign = align
        typeface = when {
            mono && bold -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            mono -> Typeface.MONOSPACE
            bold -> Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            else -> Typeface.DEFAULT
        }
    }

    private fun nowStamp(): String =
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())

    private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)

    private fun wrapText(text: String, p: Paint, maxWidth: Float): List<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()
        val words = clean.split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var current = ""
        for (w in words) {
            val candidate = if (current.isEmpty()) w else "$current $w"
            if (p.measureText(candidate) <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) lines += current
                current = w
            }
        }
        if (current.isNotEmpty()) lines += current
        return lines
    }

    private fun drawCenteredLines(
        canvas: Canvas,
        text: String,
        p: Paint,
        width: Int,
        maxWidth: Float,
        startY: Float,
        lineStep: Float
    ): Float {
        var y = startY
        val centered = Paint(p).apply { textAlign = Paint.Align.CENTER }
        for (line in wrapText(text, centered, maxWidth)) {
            canvas.drawText(line, width / 2f, y, centered)
            y += lineStep
        }
        return y
    }

    private fun drawDivider(canvas: Canvas, xStart: Float, xEnd: Float, y: Float): Float {
        val p = Paint().apply {
            color = Color.BLACK
            strokeWidth = 0.8f
        }
        canvas.drawLine(xStart, y, xEnd, y, p)
        return y + 9f
    }

    fun buildCustomerTicketPdf(
        company: Company,
        order: PosOrder,
        isPrecheck: Boolean = false
    ): ByteArray {
        val mm = company.posThermalPaperWidthMm.takeIf { it == 58 || it == 80 } ?: 80
        val w = widthPts(mm)
        val m = margin(mm)
        val cw = w - 2 * m
        val scale = if (mm == 58) 0.85f else 1f
        val items = order.parsedItems()
        val payments = order.parsedPayments()
        val estHeight = (360 + items.size * 34 + payments.size * 18).coerceAtLeast(420)

        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(w, estHeight, 1).create())
        val c = page.canvas
        var y = 16f

        val hBold = paint(9.5f * scale, bold = true)
        val hSub = paint(7.2f * scale)
        val body = paint(7.5f * scale)
        val bodyBold = paint(7.8f * scale, bold = true)
        val mono = paint(7.5f * scale, mono = true)
        val monoBold = paint(8.4f * scale, bold = true, mono = true)
        val warnBold = paint(7.2f * scale, bold = true)

        // SENIAT non-fiscal compliance header
        y = drawCenteredLines(c, PosOrder.NON_FISCAL_LEGEND, warnBold, w, cw, y, 9.5f * scale)
        y += 2f
        y = drawCenteredLines(c, company.name.ifBlank { "Kálpe Comercio" }, hBold, w, cw, y, 10.5f * scale)
        if (company.rif.isNotBlank()) {
            y = drawCenteredLines(c, "RIF: ${company.rif}", hSub, w, cw, y, 8.5f * scale)
        }
        if (company.fiscalAddress.isNotBlank()) {
            y = drawCenteredLines(c, company.fiscalAddress, hSub, w, cw, y, 8.5f * scale)
        }
        y = drawDivider(c, m, w - m, y)

        val docLabel = if (isPrecheck) "PRECUENTA DE MESA" else "NOTA DE CONSUMO: ${order.ticketCode}"
        c.drawText(docLabel, m, y, bodyBold); y += 10f * scale
        c.drawText("Fecha: ${nowStamp()}  |  Tasa BCV: ${fmt2(order.bcvRate)}", m, y, body); y += 9.5f * scale
        val channelInfo = if (order.tableName.isNotBlank()) "Canal: ${order.channelEnum().label} (${order.tableName})" else "Canal: ${order.channelEnum().label}"
        c.drawText(channelInfo, m, y, body); y += 9.5f * scale
        c.drawText("Cliente: ${order.customerName.take(28)}", m, y, body); y += 9.5f * scale
        if (order.customerRif.isNotBlank()) {
            c.drawText("CI/RIF: ${order.customerRif}", m, y, body); y += 9.5f * scale
        }
        c.drawText("Cajero: ${order.cashierName.take(24)}", m, y, body); y += 6f
        y = drawDivider(c, m, w - m, y)

        for (item in items) {
            val qtyStr = if (item.quantity % 1.0 == 0.0) item.quantity.toInt().toString() else fmt2(item.quantity)
            val titleLines = wrapText("${qtyStr}x ${item.description}", bodyBold, cw - 46f * scale)
            titleLines.forEachIndexed { idx, line ->
                c.drawText(line, m, y, if (idx == 0) bodyBold else body)
                if (idx == 0) {
                    val rightPaint = Paint(monoBold).apply { textAlign = Paint.Align.RIGHT }
                    c.drawText("$${fmt2(item.lineTotalUsd)}", w - m, y, rightPaint)
                }
                y += 9.5f * scale
            }
            if (item.modifiers.isNotEmpty()) {
                for (modLine in wrapText("  + ${item.modifiers.joinToString(", ")}", hSub, cw)) {
                    c.drawText(modLine, m, y, hSub)
                    y += 8.2f * scale
                }
            }
        }
        y = drawDivider(c, m, w - m, y)

        val rightMono = Paint(mono).apply { textAlign = Paint.Align.RIGHT }
        val rightMonoBold = Paint(monoBold).apply { textAlign = Paint.Align.RIGHT }

        c.drawText("Subtotal:", m, y, body); c.drawText("$${fmt2(order.subtotalUsd)}", w - m, y, rightMono); y += 10f * scale
        c.drawText("IVA:", m, y, body); c.drawText("$${fmt2(order.ivaUsd)}", w - m, y, rightMono); y += 10f * scale
        if (order.tipUsd > 0.005) {
            c.drawText("Propina/Servicio:", m, y, body); c.drawText("$${fmt2(order.tipUsd)}", w - m, y, rightMono); y += 10f * scale
        }
        val totalBs = PosCalculator.round2(order.totalUsd * order.bcvRate.coerceAtLeast(0.01))
        c.drawText("TOTAL USD:", m, y, bodyBold); c.drawText("$${fmt2(order.totalUsd)}", w - m, y, rightMonoBold); y += 11f * scale
        c.drawText("TOTAL Bs. (BCV):", m, y, bodyBold); c.drawText("Bs. ${fmt2(totalBs)}", w - m, y, rightMonoBold); y += 8f

        if (!isPrecheck && payments.isNotEmpty()) {
            y = drawDivider(c, m, w - m, y)
            c.drawText("PAGOS RECIBIDOS:", m, y, bodyBold); y += 10f * scale
            for (pay in payments) {
                val label = pay.methodEnum().label + (if (pay.reference.isNotBlank()) " #${pay.reference}" else "")
                val amtStr = if (pay.methodEnum().isBolivarMethod) "Bs.${fmt2(pay.amountBs)}" else "$${fmt2(pay.amountUsd)}"
                c.drawText(label.take(22), m, y, hSub)
                c.drawText(amtStr, w - m, y, rightMono)
                y += 9f * scale
            }
            if (order.changeUsd > 0.005 || order.changeBs > 0.005) {
                val vueltoTxt = buildString {
                    if (order.changeUsd > 0.005) append("$${fmt2(order.changeUsd)} ")
                    if (order.changeBs > 0.005) append("Bs.${fmt2(order.changeBs)}")
                }.trim()
                c.drawText("Vuelto entregado:", m, y, bodyBold)
                c.drawText(vueltoTxt, w - m, y, rightMonoBold)
                y += 10f * scale
            }
        }

        y = drawDivider(c, m, w - m, y)
        y = drawCenteredLines(c, PosOrder.NON_FISCAL_LEGEND, warnBold, w, cw, y, 9f * scale)
        drawCenteredLines(c, "Gracias por su preferencia", hSub, w, cw, y + 2f, 8.5f * scale)

        doc.finishPage(page)
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }

    fun buildKitchenCommandPdf(
        company: Company,
        order: PosOrder,
        stationFilter: PosKdsStation? = null
    ): ByteArray {
        val mm = company.posThermalPaperWidthMm.takeIf { it == 58 || it == 80 } ?: 80
        val w = widthPts(mm)
        val m = margin(mm)
        val cw = w - 2 * m
        val scale = if (mm == 58) 0.85f else 1f
        val items = order.parsedItems().filter { stationFilter == null || it.station == stationFilter.code }
        val estHeight = (240 + items.size * 44).coerceAtLeast(320)

        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(w, estHeight, 1).create())
        val c = page.canvas
        var y = 18f

        val bigTitle = paint(12f * scale, bold = true)
        val itemPaint = paint(10.5f * scale, bold = true)
        val modPaint = paint(9.5f * scale, bold = true)
        val infoPaint = paint(8f * scale)

        val stationLabel = stationFilter?.label ?: "COMANDA GENERAL"
        y = drawCenteredLines(c, "COMANDA: $stationLabel", bigTitle, w, cw, y, 13f * scale)
        y = drawCenteredLines(c, "${order.ticketCode} • ${order.tableName.ifBlank { order.channelEnum().label }}", itemPaint, w, cw, y, 11.5f * scale)
        c.drawText("Hora: ${nowStamp()}  |  Atiende: ${order.waiterName.ifBlank { order.cashierName }}", m, y, infoPaint); y += 8f
        y = drawDivider(c, m, w - m, y)

        for (item in items) {
            val qtyStr = if (item.quantity % 1.0 == 0.0) item.quantity.toInt().toString() else fmt2(item.quantity)
            for (line in wrapText("[ $qtyStr ] ${item.description}", itemPaint, cw)) {
                c.drawText(line, m, y, itemPaint)
                y += 12f * scale
            }
            if (item.modifiers.isNotEmpty()) {
                for (mod in wrapText("  >> ${item.modifiers.joinToString(" | ")}", modPaint, cw)) {
                    c.drawText(mod, m, y, modPaint)
                    y += 11f * scale
                }
            }
            y += 4f
        }
        drawDivider(c, m, w - m, y)

        doc.finishPage(page)
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }

    fun buildShiftCloseZPdf(
        company: Company,
        shift: PosShift,
        summary: PosShiftCloseSummary
    ): ByteArray {
        val mm = company.posThermalPaperWidthMm.takeIf { it == 58 || it == 80 } ?: 80
        val w = widthPts(mm)
        val m = margin(mm)
        val cw = w - 2 * m
        val scale = if (mm == 58) 0.85f else 1f
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(w, 560, 1).create())
        val c = page.canvas
        var y = 18f

        val bold = paint(9f * scale, bold = true)
        val body = paint(7.6f * scale)
        val bodyBold = paint(7.8f * scale, bold = true)
        val rightMono = paint(7.5f * scale, mono = true, align = Paint.Align.RIGHT)

        y = drawCenteredLines(c, "REPORTE DE CIERRE Z", bold, w, cw, y, 10f * scale)
        y = drawCenteredLines(c, PosOrder.NON_FISCAL_LEGEND, bodyBold, w, cw, y, 9f * scale)
        y = drawDivider(c, m, w - m, y)

        c.drawText("${company.name.take(28)} (${company.rif})", m, y, body); y += 10f * scale
        c.drawText("Turno: ${shift.shiftCode} • ${shift.registerName}", m, y, bodyBold); y += 10f * scale
        c.drawText("Cajero: ${shift.cashierName.take(26)}", m, y, body); y += 10f * scale
        c.drawText("Apertura: ${shift.openedAt.take(16)}", m, y, body); y += 10f * scale
        c.drawText("Cierre: ${nowStamp()}", m, y, body); y += 10f * scale
        c.drawText("Tickets cobrados: ${summary.ticketsCount} | Anulados: ${summary.voidedCount}", m, y, body); y += 8f
        y = drawDivider(c, m, w - m, y)

        c.drawText("METODO", m, y, bodyBold)
        c.drawText("ESP / DEC", w - m, y, Paint(bodyBold).apply { textAlign = Paint.Align.RIGHT })
        y += 10f * scale

        for (method in PosPaymentMethod.entries) {
            val exp = summary.expectedTotals[method.code] ?: 0.0
            val decl = summary.declaredTotals[method.code] ?: 0.0
            val prefix = if (method.isBolivarMethod) "Bs." else "$"
            c.drawText(method.label.take(15), m, y, body)
            c.drawText("$prefix${fmt2(exp)} / $prefix${fmt2(decl)}", w - m, y, rightMono)
            y += 10f * scale
        }

        y = drawDivider(c, m, w - m, y)
        c.drawText("Ventas Brutas Turno:", m, y, bodyBold); c.drawText("$${fmt2(summary.grossSalesUsd)}", w - m, y, rightMono); y += 10f * scale
        c.drawText("Diferencia USD:", m, y, bodyBold); c.drawText("$${fmt2(summary.differenceUsd)}", w - m, y, rightMono); y += 10f * scale
        c.drawText("Diferencia Bs.:", m, y, bodyBold); c.drawText("Bs.${fmt2(summary.differenceBs)}", w - m, y, rightMono); y += 12f * scale
        drawCenteredLines(c, PosOrder.NON_FISCAL_LEGEND, body, w, cw, y, 9f * scale)

        doc.finishPage(page)
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }
}
