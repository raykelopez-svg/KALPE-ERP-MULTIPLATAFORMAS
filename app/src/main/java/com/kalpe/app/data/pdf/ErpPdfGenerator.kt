package com.kalpe.app.data.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.DeliveryNote
import com.kalpe.app.data.model.EppRecord
import com.kalpe.app.data.model.InvoiceStatus
import com.kalpe.app.data.model.MachineryAsset
import com.kalpe.app.data.model.MachineryMovement
import com.kalpe.app.data.model.MachineryStatus
import com.kalpe.app.data.model.MachineryTechnician
import com.kalpe.app.data.model.MaintenanceStatus
import com.kalpe.app.data.model.MaintenanceTask
import com.kalpe.app.data.model.PaymentInstrument
import com.kalpe.app.data.model.PdfTextOverrides
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.PurchaseRequest
import com.kalpe.app.data.model.PurchaseStatus
import com.kalpe.app.data.model.Supplier
import com.kalpe.app.data.model.VendorInvoice
import com.kalpe.app.data.model.Worker
import com.kalpe.app.data.qr.QrCodeGenerator
import com.kalpe.app.ui.components.CompanyBrandHelper
import com.kalpe.app.ui.components.formatBs
import com.kalpe.app.ui.components.formatQty
import com.kalpe.app.ui.components.formatTimestamp
import com.kalpe.app.ui.components.formatUsd
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

object ErpPdfGenerator {

    private const val PAGE_WIDTH = 612   // US Letter 8.5in @ 72dpi
    private const val PAGE_HEIGHT = 792  // US Letter 11in @ 72dpi
    private const val MARGIN = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN

    private val colorNavy = Color.parseColor("#1B365D")
    private val colorTeal = Color.parseColor("#0D7A72")
    private val colorSlate = Color.parseColor("#475569")
    private val colorLightBg = Color.parseColor("#F1F5F9")
    private val colorBorder = Color.parseColor("#CBD5E1")
    private val colorDanger = Color.parseColor("#C62828")

    const val LOPCYMAT_LEGAL_DECLARATION =
        "Con fundamento en los artículos 53 (numeral 4) y 54 (numeral 3) de la Ley Orgánica de Prevención, Condiciones y Medio Ambiente de Trabajo (LOPCYMAT), en mi condición de trabajador(a) de la empresa mencionada, en pleno uso de mis facultades físicas y mentales, DECLARO BAJO FE DE JURAMENTO que he recibido a satisfacción los Equipos de Protección Personal (EPP) y/o Uniformes que se detallan a continuación, así como la inducción e instrucciones necesarias para su correcto uso y mantenimiento, me comprometo a utilizarlos de forma obligatoria e idónea durante la jornada laboral, mantenerlos en buen estado de conservación y reportar de inmediato cualquier deterioro. Asimismo, asumo la obligación de devolverlos a la empresa al término de la relación de trabajo o al recibir su sustitución. NOTIFICACIÓN AL TRABAJADOR: La Empresa da fe de haber cumplido con las disposiciones legales establecidas en la LOPCYMAT respecto a la notificación de riesgos y descripción de cargos del trabajador."

    const val LOPCYMAT_RETURN_DECLARATION =
        "En cumplimiento del Programa de Seguridad y Salud en el Trabajo (LOPCYMAT), se hace constar la recepción conforme de los Equipos de Protección Personal (EPP) y/o Uniformes retornados por el trabajador(a) detallados a continuación, quedando debidamente actualizado su expediente individual de dotación y control de devoluciones."

    fun buildPurchaseOrderPdf(
        company: Company,
        request: PurchaseRequest,
        supplier: Supplier?,
        bcvRate: Double,
        context: Context? = null,
        overrides: PdfTextOverrides? = null
    ): ByteArray {
        val doc = PdfDocument()
        val items = request.parsedItems()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        var page = doc.startPage(pageInfo)
        var canvas = page.canvas
        var pageNum = 1

        val primaryColor = parseHexColorOr(overrides?.primaryColorHex, CompanyBrandHelper.brandColorInt(company))
        val accentColor = parseHexColorOr(overrides?.accentColorHex, CompanyBrandHelper.secondaryBrandColorInt(company))
        val effectiveTitle = overrides?.title?.takeIf { it.isNotBlank() } ?: "ORDEN DE COMPRA"
        var y = drawHeaderBanner(
            canvas = canvas,
            company = company,
            docTitle = effectiveTitle,
            docCode = request.requestCode,
            statusLabel = overrides?.subtitle?.takeIf { it.isNotBlank() } ?: request.status,
            dateText = formatTimestamp(request.createdAt),
            context = context,
            qrPayload = "KALPE|OC|${request.requestCode}|${company.rif}|${String.format(Locale.US, "%.2f", request.totalUsd)}",
            overrides = overrides
        )

        // Supplier & Fiscal Metadata Box
        y = drawMetadataTwoColumns(
            canvas = canvas,
            startY = y,
            leftTitle = "DATOS DEL PROVEEDOR",
            leftLines = listOf(
                request.supplierName.ifBlank { "Proveedor por definir" },
                "RIF: ${supplier?.rif ?: "No registrado"}  •  Teléfono: ${supplier?.phone?.ifBlank { "-" } ?: "-"}",
                "Pago: ${supplier?.paymentTerms ?: "Contado"}  •  Logística: ${supplier?.logisticsEnum()?.label ?: "-"}",
                "Corredor: ${supplier?.corridor?.ifBlank { "Sin corredor asignado" } ?: "-"}"
            ),
            rightTitle = "CONDICIONES FISCALES Y BCV",
            rightLines = listOf(
                "Almacén destino: ${company.warehouseName}",
                "SENIAT: ${if (company.withholdingAgent) "Agente Retención IVA (${company.withholdingPercent}%)" else "No Agente de Retención"}",
                "Tasa BCV Referencia: Bs. ${String.format(Locale.US, "%.2f", bcvRate)} / USD",
                "Solicitante: ${request.requesterName} (${request.urgency})"
            ),
            primaryColor = primaryColor,
            accentColor = accentColor
        )

        // Concept / Justification
        val labelPaint = textPaint(8.5f, colorSlate, bold = true)
        val bodyPaint = textPaint(9f, Color.BLACK, bold = false)
        canvas.drawText("CONCEPTO: ${request.title}", MARGIN, y + 12f, labelPaint)
        y += 22f
        val effectiveObs = overrides?.observations?.takeIf { it.isNotBlank() } ?: request.justification
        if (effectiveObs.isNotBlank()) {
            canvas.drawText("Observaciones: ${effectiveObs.take(105)}", MARGIN, y + 4f, bodyPaint)
            y += 16f
        }
        val showCodes = overrides?.showCodes != false

        // Line Items Table
        y = drawTableHeader(
            canvas = canvas,
            y = y + 4f,
            headers = listOf(if (showCodes) "CÓDIGO SKU" else "N°", "DESCRIPCIÓN DEL ARTÍCULO", "UNIDAD", "CANTIDAD", "PRECIO USD", "TOTAL USD"),
            colOffsets = floatArrayOf(0f, 88f, 326f, 368f, 418f, 480f),
            primaryColor = primaryColor
        )

        val monoPaint = textPaint(8.5f, primaryColor, bold = true, mono = true)
        val numPaint = textPaint(8.5f, Color.BLACK, bold = false, mono = true)
        val descPaint = textPaint(8.5f, Color.BLACK, bold = false)
        val linePaint = Paint().apply { color = colorBorder; strokeWidth = 0.6f }
        val customFooter = overrides?.footerNote?.takeIf { it.isNotBlank() }

        items.forEachIndexed { idx, item ->
            if (y > PAGE_HEIGHT - 190f) {
                drawFooter(canvas, pageNum, customFooter ?: company.shortName, customFooter != null)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                y = MARGIN + 10f
                y = drawTableHeader(
                    canvas = canvas,
                    y = y,
                    headers = listOf(if (showCodes) "CÓDIGO SKU" else "N°", "DESCRIPCIÓN DEL ARTÍCULO", "UNIDAD", "CANTIDAD", "PRECIO USD", "TOTAL USD"),
                    colOffsets = floatArrayOf(0f, 88f, 326f, 368f, 418f, 480f),
                    primaryColor = primaryColor
                )
            }
            if (idx % 2 == 1) {
                val bg = Paint().apply { color = colorLightBg }
                canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 18f, bg)
            }
            val baseline = y + 12.5f
            canvas.drawText(if (showCodes) item.sku.take(15) else "${idx + 1}", MARGIN + 4f, baseline, monoPaint)
            canvas.drawText(item.description.take(44), MARGIN + 90f, baseline, descPaint)
            canvas.drawText(item.uom.take(6), MARGIN + 328f, baseline, numPaint)
            canvas.drawText(formatQty(item.quantity), MARGIN + 370f, baseline, numPaint)
            canvas.drawText(formatUsd(item.unitCostUsd), MARGIN + 420f, baseline, numPaint)
            canvas.drawText(formatUsd(item.lineTotalUsd()), MARGIN + 482f, baseline, numPaint)
            canvas.drawLine(MARGIN, y + 18f, MARGIN + CONTENT_WIDTH, y + 18f, linePaint)
            y += 18f
        }

        // Fiscal Totals Box
        y += 12f
        val boxLeft = MARGIN + CONTENT_WIDTH - 235f
        val boxWidth = 235f
        val bgBox = Paint().apply { color = colorLightBg }
        val borderBox = Paint().apply { color = primaryColor; style = Paint.Style.STROKE; strokeWidth = 1f }
        canvas.drawRect(boxLeft, y, boxLeft + boxWidth, y + 92f, bgBox)
        canvas.drawRect(boxLeft, y, boxLeft + boxWidth, y + 92f, borderBox)

        val totLabel = textPaint(9f, colorSlate, bold = true)
        val totVal = textPaint(9f, Color.BLACK, bold = true, mono = true)
        val totBig = textPaint(10.5f, primaryColor, bold = true, mono = true)

        drawRightAlignedRow(canvas, boxLeft + 8f, boxLeft + boxWidth - 8f, y + 16f, "Subtotal Base:", formatUsd(request.subtotalUsd), totLabel, totVal)
        drawRightAlignedRow(canvas, boxLeft + 8f, boxLeft + boxWidth - 8f, y + 32f, "IVA (16%):", formatUsd(request.ivaUsd), totLabel, totVal)
        drawRightAlignedRow(canvas, boxLeft + 8f, boxLeft + boxWidth - 8f, y + 48f, "Retención SENIAT:", "-${formatUsd(request.withholdingUsd)}", totLabel, totVal)
        canvas.drawLine(boxLeft + 6f, y + 56f, boxLeft + boxWidth - 6f, y + 56f, linePaint)
        drawRightAlignedRow(canvas, boxLeft + 8f, boxLeft + boxWidth - 8f, y + 71f, "NETO A PAGAR USD:", formatUsd(request.totalUsd), textPaint(9.5f, primaryColor, bold = true), totBig)
        drawRightAlignedRow(canvas, boxLeft + 8f, boxLeft + boxWidth - 8f, y + 85f, "Equivalente Bolívares:", formatBs(request.totalUsd, bcvRate), totLabel, textPaint(8.5f, accentColor, bold = true, mono = true))

        // Optional Payment Reference, Refund & Approver notes on the left of totals box
        val leftNoteWidth = CONTENT_WIDTH - boxWidth - 16f
        val leftLines = buildList {
            if (request.hasPaymentInfo()) {
                val methodLbl = if (request.paymentMethod.isNotBlank()) PaymentInstrument.fromCode(request.paymentMethod).label else "Pago"
                add("PAGO PROVEEDOR: $methodLbl" +
                    (if (request.paymentReference.isNotBlank()) " Referencia #${request.paymentReference}" else "") +
                    (if (request.paymentBank.isNotBlank()) " (${request.paymentBank})" else "") +
                    (if (request.paidAmountUsd > 0.0) " • ${formatUsd(request.paidAmountUsd)}" else ""))
            }
            if (request.hasRefund()) {
                add("REINTEGRO: ${formatUsd(request.refundAmountUsd)}" +
                    (if (request.refundReference.isNotBlank()) " Referencia #${request.refundReference}" else "") +
                    (if (request.refundReason.isNotBlank()) " — ${request.refundReason}" else ""))
            }
            if (request.approverNotes.isNotBlank()) {
                add("Gerencia: ${request.approverNotes}")
            }
            if (request.aiRecommendation.isNotBlank() && size < 2) {
                add(request.aiRecommendation.replace("\n", " "))
            }
        }
        if (leftLines.isNotEmpty()) {
            val noteTitle = textPaint(8.5f, accentColor, bold = true)
            val noteBody = textPaint(8f, colorSlate, bold = false)
            canvas.drawText("CONTROL DE PAGO / REINTEGRO Y APROBACIÓN:", MARGIN, y + 14f, noteTitle)
            drawWrappedText(canvas, leftLines.joinToString(" | ").take(280), MARGIN, y + 26f, leftNoteWidth, 11f, noteBody, maxLines = 6)
        }

        // Signatures
        if (overrides?.showSignatures != false) {
            drawThreeSignatures(
                canvas = canvas,
                y = PAGE_HEIGHT - 96f,
                labels = applySignatureOverrides(
                    listOf(
                        "ELABORADO POR (COMPRAS)" to request.requesterName,
                        "REVISADO (ADMINISTRACIÓN)" to "",
                        "APROBADO (GERENCIA / SELLO)" to ""
                    ),
                    overrides
                ),
                primaryColor = primaryColor
            )
        }

        drawFooter(canvas, pageNum, customFooter ?: company.shortName, customFooter != null)
        doc.finishPage(page)

        return ByteArrayOutputStream().use { baos ->
            doc.writeTo(baos)
            doc.close()
            baos.toByteArray()
        }
    }

    fun buildDeliveryNotePdf(
        company: Company,
        note: DeliveryNote,
        context: Context? = null,
        overrides: PdfTextOverrides? = null,
        showPrices: Boolean = false
    ): ByteArray {
        val doc = PdfDocument()
        val items = note.parsedItems()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas

        val primaryColor = parseHexColorOr(overrides?.primaryColorHex, CompanyBrandHelper.brandColorInt(company))
        val accentColor = parseHexColorOr(overrides?.accentColorHex, CompanyBrandHelper.secondaryBrandColorInt(company))
        val isReturn = note.isReturnNote()
        val isEpp = note.isEppScope() || note.isMixedScope()
        val isSpecial = note.isSpecialService()
        val defaultTitle = when {
            isReturn && note.isMixedScope() -> "NOTA DE RETORNO MIXTA (PRODUCTOS + EPP)"
            isReturn && note.isEppScope() -> "NOTA DE RETORNO — EPP Y UNIFORMES"
            isReturn -> "NOTA DE RETORNO DE PRODUCTOS Y MATERIALES"
            isSpecial && note.isMixedScope() -> "NOTA SERVICIO ESPECIAL — MIXTA (PRODUCTOS + EPP)"
            isSpecial -> "NOTA DE ENTREGA — SERVICIO ESPECIAL"
            note.isEppScope() -> "NOTA DE ENTREGA — EPP Y UNIFORMES"
            else -> "NOTA DE ENTREGA"
        }
        val docTitle = overrides?.title?.takeIf { it.isNotBlank() } ?: defaultTitle
        val qrKind = if (isReturn) "NR" else "NE"
        val customFooter = overrides?.footerNote?.takeIf { it.isNotBlank() }

        var y = drawHeaderBanner(
            canvas = canvas,
            company = company,
            docTitle = docTitle,
            docCode = note.controlNumber,
            statusLabel = overrides?.subtitle?.takeIf { it.isNotBlank() } ?: note.status,
            dateText = formatTimestamp(note.createdAt),
            context = context,
            qrPayload = "KALPE|$qrKind|${note.controlNumber}|${company.rif}|${note.clientName.take(24)}",
            overrides = overrides
        )

        if (note.voided()) {
            drawVoidWatermark(canvas)
        }

        val workersDisplay = note.formattedWorkersSummary().ifBlank {
            if (note.workerName.isNotBlank()) {
                "${note.workerName}${if (note.workerCedula.isNotBlank()) " (Cédula ${note.workerCedula})" else ""}"
            } else ""
        }

        val leftTitle = when {
            isReturn && isEpp -> "ORIGEN DEL RETORNO (TRABAJADOR / SEDE)"
            isReturn -> "ORIGEN DEL RETORNO (CLIENTE / SEDE)"
            isSpecial -> "CLIENTE / SERVICIO ESPECIAL (NO FIJO)"
            else -> "DESTINATARIO (CLIENTE / SEDE)"
        }
        val leftLines = buildList {
            add(note.clientName)
            if (isSpecial && note.specialServiceName.isNotBlank()) {
                add("Servicio Especial: ${note.specialServiceName.take(54)}")
            }
            if (workersDisplay.isNotBlank()) {
                add("Trabajador(es): ${workersDisplay.take(72)}")
            }
            add((if (isReturn) "Devuelto por: " else "Receptor designado: ") + note.receiverName)
            add("Transporte / Chofer: ${note.carrierName.ifBlank { "Transporte Propio" }}")
            val customObs = overrides?.observations?.takeIf { it.isNotBlank() }
            if (isReturn && note.returnReason.isNotBlank()) {
                add("Motivo retorno: ${(customObs ?: note.returnReason).take(56)}")
            } else {
                add("Observaciones: ${(customObs ?: note.notes.ifBlank { "Sin observaciones adicionales" }).take(56)}")
            }
        }
        val rightLines = buildList {
            add((if (isReturn) "Almacén receptor: " else "Almacén emisor: ") + company.warehouseName)
            add((if (isReturn) "Recibido en almacén: " else "Despachado por: ") + note.dispatcherName)
            add("Categoría: ${note.scopeEnum().label} • ${note.serviceModalityEnum().label}")
            val refTag = if (note.referenceNoteCode.isNotBlank()) " • Referencia: ${note.referenceNoteCode}" else ""
            val ratePart = if (showPrices) "BCV: Bs. ${String.format(Locale.US, "%.2f", note.bcvRateAtIssue)} • " else ""
            add("$ratePart${note.status}$refTag")
        }

        y = drawMetadataTwoColumns(
            canvas = canvas,
            startY = y,
            leftTitle = leftTitle,
            leftLines = leftLines,
            rightTitle = if (isReturn) "REINGRESO A ALMACÉN Y KARDEX" else "ORIGEN Y CONTROL DE ALMACÉN",
            rightLines = rightLines,
            primaryColor = primaryColor,
            accentColor = accentColor
        )

        val introText = overrides?.introText?.takeIf { it.isNotBlank() } ?: company.pdfDeliveryIntro
        if (introText.isNotBlank()) {
            drawWrappedText(canvas, introText.take(260), MARGIN, y + 10f, CONTENT_WIDTH, 10.5f, textPaint(8.2f, colorSlate, bold = false), maxLines = 3)
            y += 28f
        }

        val showCodes = overrides?.showCodes != false
        val headers = if (showPrices) {
            listOf(if (showCodes) "CÓDIGO SKU" else "N°", "DESCRIPCIÓN DEL ARTÍCULO", "UNIDAD", "CANTIDAD", "PRECIO REF.", "SUBTOTAL USD")
        } else {
            listOf(if (showCodes) "CÓDIGO SKU" else "N°", "DESCRIPCIÓN DEL ARTÍCULO", "UNIDAD", "CANTIDAD")
        }
        val colOffsets = if (showPrices) {
            floatArrayOf(0f, 88f, 326f, 368f, 418f, 480f)
        } else {
            floatArrayOf(0f, 96f, 430f, 488f)
        }

        y = drawTableHeader(
            canvas = canvas,
            y = y + 8f,
            headers = headers,
            colOffsets = colOffsets,
            primaryColor = primaryColor
        )

        val monoPaint = textPaint(8.5f, primaryColor, bold = true, mono = true)
        val numPaint = textPaint(8.5f, Color.BLACK, bold = false, mono = true)
        val descPaint = textPaint(8.5f, Color.BLACK, bold = false)
        val closurePaint = textPaint(7.2f, colorSlate, bold = true)
        val linePaint = Paint().apply { color = colorBorder; strokeWidth = 0.6f }

        items.forEachIndexed { idx, item ->
            val hasClosureNote = item.closedWithoutReturn && (item.nonReturnedQty > 0.0001 || item.nonReturnReason.isNotBlank())
            val rowH = if (hasClosureNote) 28f else 18f
            if (y > PAGE_HEIGHT - 175f) {
                drawFooter(canvas, pageNum, customFooter ?: company.shortName, customFooter != null)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                if (note.voided()) drawVoidWatermark(canvas)
                y = drawTableHeader(
                    canvas = canvas,
                    y = MARGIN + 10f,
                    headers = headers,
                    colOffsets = colOffsets,
                    primaryColor = primaryColor
                )
            }
            if (idx % 2 == 1) {
                val bg = Paint().apply { color = colorLightBg }
                canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + rowH, bg)
            }
            val baseline = y + 12.5f
            val qtyDisplay = if (item.quantity <= 0.0001 && item.closedWithoutReturn) "0 (Cierre)" else formatQty(item.quantity)
            if (showPrices) {
                canvas.drawText(if (showCodes) item.sku.take(15) else "${idx + 1}", MARGIN + 4f, baseline, monoPaint)
                canvas.drawText(item.description.take(44), MARGIN + 90f, baseline, descPaint)
                canvas.drawText(item.uom.take(6), MARGIN + 328f, baseline, numPaint)
                canvas.drawText(qtyDisplay, MARGIN + 370f, baseline, numPaint)
                canvas.drawText(formatUsd(item.unitCostUsd), MARGIN + 420f, baseline, numPaint)
                canvas.drawText(formatUsd(item.lineTotalUsd()), MARGIN + 482f, baseline, numPaint)
            } else {
                canvas.drawText(if (showCodes) item.sku.take(16) else "${idx + 1}", MARGIN + 4f, baseline, monoPaint)
                canvas.drawText(item.description.take(64), MARGIN + 98f, baseline, descPaint)
                canvas.drawText(item.uom.take(7), MARGIN + 432f, baseline, numPaint)
                canvas.drawText(qtyDisplay, MARGIN + 490f, baseline, numPaint)
            }
            if (hasClosureNote) {
                val noteX = if (showPrices) MARGIN + 90f else MARGIN + 98f
                val closureText = "NO RETORNÓ (${formatQty(item.nonReturnedQty)} ${item.uom} cerradas) — Motivo: ${item.nonReturnReason.ifBlank { "Cierre definitivo" }}".take(88)
                canvas.drawText(closureText, noteX, y + 23.5f, closurePaint)
            }
            canvas.drawLine(MARGIN, y + rowH, MARGIN + CONTENT_WIDTH, y + rowH, linePaint)
            y += rowH
        }

        // Totals Bar
        y += 14f
        val barBg = Paint().apply { color = colorLightBg }
        val barBorder = Paint().apply { color = primaryColor; style = Paint.Style.STROKE; strokeWidth = 1f }
        canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 36f, barBg)
        canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 36f, barBorder)

        val totalUnits = items.sumOf { it.quantity }
        val totalClosedNoReturn = items.filter { it.closedWithoutReturn }.sumOf { it.nonReturnedQty }
        val unitsLabel = if (isReturn) "UNIDADES RETORNADAS" else "UNIDADES DESPACHADAS"
        val closedSummary = if (isReturn && totalClosedNoReturn > 0.0001) "   •   CERRADAS SIN RETORNO: ${formatQty(totalClosedNoReturn)}" else ""
        canvas.drawText(
            "TOTAL ÍTEMS: ${items.size}   •   $unitsLabel: ${formatQty(totalUnits)}$closedSummary",
            MARGIN + 10f,
            y + 22f,
            textPaint(8.5f, colorSlate, bold = true)
        )
        if (showPrices) {
            val rightEdge = MARGIN + CONTENT_WIDTH - 10f
            val usdText = "VALOR REFERENCIA: ${formatUsd(note.totalUsd)}"
            val bsText = formatBs(note.totalUsd, note.bcvRateAtIssue)
            val pUsd = textPaint(10f, primaryColor, bold = true, mono = true).apply { textAlign = Paint.Align.RIGHT }
            val pBs = textPaint(8.5f, accentColor, bold = true, mono = true).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText(usdText, rightEdge, y + 16f, pUsd)
            canvas.drawText(bsText, rightEdge, y + 30f, pBs)
        }

        if (note.voided() && note.voidReason.isNotBlank()) {
            canvas.drawText(
                "DOCUMENTO ANULADO — MOTIVO: ${note.voidReason.take(80)}",
                MARGIN,
                y + 52f,
                textPaint(9f, colorDanger, bold = true)
            )
            y += 60f
        } else {
            y += 46f
        }

        // Mandatory verbatim LOPCYMAT Legal Declaration when Delivery Note is EPP / Uniformes
        if (isEpp) {
            if (y > PAGE_HEIGHT - 245f) {
                drawFooter(canvas, pageNum, company.shortName)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                if (note.voided()) drawVoidWatermark(canvas)
                y = MARGIN + 12f
            }
            val clauseBg = Paint().apply { color = colorLightBg }
            val clauseBorder = Paint().apply { color = colorNavy; style = Paint.Style.STROKE; strokeWidth = 0.8f }
            val legalBody = if (isReturn) LOPCYMAT_RETURN_DECLARATION else LOPCYMAT_LEGAL_DECLARATION
            val boxH = if (isReturn) 58f else 112f
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + boxH, clauseBg)
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + boxH, clauseBorder)
            canvas.drawText(
                "DECLARACIÓN LOPCYMAT (ART. 53 NUM. 4 Y ART. 54 NUM. 3):",
                MARGIN + 8f,
                y + 13f,
                textPaint(8f, colorNavy, bold = true)
            )
            drawWrappedText(
                canvas = canvas,
                text = legalBody,
                x = MARGIN + 8f,
                startY = y + 25f,
                maxWidth = CONTENT_WIDTH - 16f,
                lineHeight = 9.5f,
                paint = textPaint(7.2f, Color.BLACK, bold = false),
                maxLines = 10
            )
            // Huella Dactilar box above right signature
            val thumbLeft = MARGIN + CONTENT_WIDTH - 68f
            val thumbTop = PAGE_HEIGHT - 168f
            canvas.drawRect(thumbLeft, thumbTop, thumbLeft + 62f, thumbTop + 56f, clauseBorder)
            canvas.drawText(
                "HUELLA",
                thumbLeft + 31f,
                thumbTop + 26f,
                textPaint(7f, colorSlate, bold = true).apply { textAlign = Paint.Align.CENTER }
            )
            canvas.drawText(
                "DACTILAR",
                thumbLeft + 31f,
                thumbTop + 36f,
                textPaint(6.5f, colorSlate, bold = false).apply { textAlign = Paint.Align.CENTER }
            )
        }

        // Official 3-Signature Block
        val workerSigFallback = workersDisplay.ifBlank { note.receiverName }
        if (overrides?.showSignatures != false) {
            drawThreeSignatures(
                canvas = canvas,
                y = PAGE_HEIGHT - 92f,
                labels = applySignatureOverrides(
                    if (isReturn) {
                        listOf(
                            "DEVUELTO POR" to workerSigFallback,
                            "TRANSPORTADO POR" to note.carrierName.ifBlank { "Transporte" },
                            "RECIBIDO EN ALMACÉN / SELLO" to note.dispatcherName
                        )
                    } else {
                        listOf(
                            "DESPACHADO POR (ALMACÉN)" to note.dispatcherName,
                            "TRANSPORTADO POR" to note.carrierName.ifBlank { "Transporte" },
                            "RECIBIDO CONFORME / FIRMA" to workerSigFallback
                        )
                    },
                    overrides
                ),
                primaryColor = primaryColor
            )
        }

        drawFooter(canvas, pageNum, customFooter ?: company.shortName, customFooter != null)
        doc.finishPage(page)

        return ByteArrayOutputStream().use { baos ->
            doc.writeTo(baos)
            doc.close()
            baos.toByteArray()
        }
    }

    fun buildEppDeliveryPdf(
        company: Company,
        record: EppRecord,
        context: Context? = null,
        overrides: PdfTextOverrides? = null
    ): ByteArray = buildEppDeliveryPdf(company, listOf(record), context, overrides)

    fun buildEppDeliveryPdf(
        company: Company,
        records: List<EppRecord>,
        context: Context? = null,
        overrides: PdfTextOverrides? = null
    ): ByteArray {
        val safeRecords = records.ifEmpty { return ByteArray(0) }
        val head = safeRecords.first()
        val isDelivery = head.isDelivery()
        val dateDisplay = head.effectiveDateIso().ifBlank { formatTimestamp(head.createdAt) }

        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas

        val primaryColor = parseHexColorOr(overrides?.primaryColorHex, CompanyBrandHelper.brandColorInt(company))
        val accentColor = parseHexColorOr(overrides?.accentColorHex, CompanyBrandHelper.secondaryBrandColorInt(company))
        val customFooter = overrides?.footerNote?.takeIf { it.isNotBlank() }

        val defaultTitle = if (isDelivery) {
            "EQUIPOS DE PROTECCIÓN PERSONAL — NOTA DE ENTREGA"
        } else {
            "EQUIPOS DE PROTECCIÓN PERSONAL — REGISTRO DE RETORNO"
        }
        val title = overrides?.title?.takeIf { it.isNotBlank() } ?: defaultTitle
        val modeLabel = overrides?.subtitle?.takeIf { it.isNotBlank() } ?: if (isDelivery) "NUEVA ENTREGA" else "RETORNO"

        var y = drawHeaderBanner(
            canvas = canvas,
            company = company,
            docTitle = title,
            docCode = "Número ${head.controlNumber}",
            statusLabel = modeLabel,
            dateText = dateDisplay,
            context = context,
            qrPayload = "KALPE|EPP|${head.controlNumber}|${head.workerCedula}|${safeRecords.size}",
            overrides = overrides
        )

        val subHeaderPaint = textPaint(8.5f, accentColor, bold = true)
        canvas.drawText(
            "PROGRAMA DE SEGURIDAD Y SALUD EN EL TRABAJO — EQUIPOS DE PROTECCIÓN PERSONAL",
            MARGIN,
            y + 6f,
            subHeaderPaint
        )
        y += 15f

        y = drawMetadataTwoColumns(
            canvas = canvas,
            startY = y,
            leftTitle = "DATOS DEL TRABAJADOR",
            leftLines = listOf(
                "Nombre Completo: ${head.workerName}",
                "Cédula: ${head.workerCedula}",
                "Cargo: ${head.workerRole.ifBlank { "Operario" }}",
                "Centro de Trabajo: ${head.workCenter.ifBlank { "Sede Central" }}"
            ),
            rightTitle = "DATOS DE LA EMPRESA Y CONTROL",
            rightLines = listOf(
                "Empresa: ${company.name}",
                "RIF: ${company.rif}",
                "Número Control: ${head.controlNumber}  •  Fecha: $dateDisplay",
                "Modo: ${if (isDelivery) "Nueva Entrega" else "Registro de Retorno"}  •  Ítems: ${safeRecords.size}"
            ),
            primaryColor = primaryColor,
            accentColor = accentColor
        )

        // MANDATORY VERBATIM LOPCYMAT LEGAL DECLARATION BOX (exact text from Archivo 3)
        val clauseBg = Paint().apply { color = colorLightBg }
        val clauseBorder = Paint().apply { color = colorNavy; style = Paint.Style.STROKE; strokeWidth = 0.85f }
        val legalText = if (isDelivery) LOPCYMAT_LEGAL_DECLARATION else LOPCYMAT_RETURN_DECLARATION
        val legalBoxHeight = if (isDelivery) 114f else 56f
        canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + legalBoxHeight, clauseBg)
        canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + legalBoxHeight, clauseBorder)
        canvas.drawText(
            "DECLARACIÓN LOPCYMAT",
            MARGIN + 8f,
            y + 13f,
            textPaint(8.2f, colorNavy, bold = true)
        )
        drawWrappedText(
            canvas = canvas,
            text = legalText,
            x = MARGIN + 8f,
            startY = y + 25f,
            maxWidth = CONTENT_WIDTH - 16f,
            lineHeight = 9.5f,
            paint = textPaint(7.25f, Color.BLACK, bold = false),
            maxLines = 10
        )
        y += legalBoxHeight + 10f

        // Table Section Title
        canvas.drawText(
            if (isDelivery) "DETALLE DE EQUIPOS ENTREGADOS" else "DETALLE DE EQUIPOS RETORNADOS",
            MARGIN,
            y + 6f,
            textPaint(8.5f, colorNavy, bold = true)
        )
        y += 12f

        val headers = if (isDelivery) {
            listOf("N°", "DESCRIPCIÓN DEL EQUIPO / EPP", "CÓDIGO", "CANT.", "TALLA", "MOTIVO DE ENTREGA")
        } else {
            listOf("N°", "DESCRIPCIÓN DEL EQUIPO / EPP", "CÓDIGO", "CANT.", "TALLA", "MOTIVO DE RETORNO")
        }
        val colOffsets = floatArrayOf(0f, 24f, 252f, 304f, 344f, 386f)
        y = drawTableHeader(canvas = canvas, y = y, headers = headers, colOffsets = colOffsets)

        val idxPaint = textPaint(8f, colorSlate, bold = true, mono = true)
        val descPaint = textPaint(8f, Color.BLACK, bold = false)
        val codePaint = textPaint(8f, colorNavy, bold = true, mono = true)
        val numPaint = textPaint(8f, Color.BLACK, bold = true, mono = true)
        val reasonPaint = textPaint(7.5f, colorSlate, bold = false)
        val linePaint = Paint().apply { color = colorBorder; strokeWidth = 0.6f }

        safeRecords.forEachIndexed { idx, rec ->
            if (y > PAGE_HEIGHT - 195f) {
                drawFooter(canvas, pageNum, company.shortName)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                y = drawTableHeader(canvas = canvas, y = MARGIN + 10f, headers = headers, colOffsets = colOffsets)
            }
            if (idx % 2 == 1) {
                canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 20f, Paint().apply { color = colorLightBg })
            }
            val baseline = y + 13.5f
            canvas.drawText("${idx + 1}", MARGIN + 4f, baseline, idxPaint)
            canvas.drawText(rec.itemDescription.take(40), MARGIN + 26f, baseline, descPaint)
            // Strictly raw code (UN24 / UM24) — NEVER display condition text
            canvas.drawText(rec.itemCode.take(10), MARGIN + 254f, baseline, codePaint)
            canvas.drawText(formatQty(rec.quantity), MARGIN + 306f, baseline, numPaint)
            canvas.drawText(rec.size.take(6), MARGIN + 346f, baseline, numPaint)
            canvas.drawText(rec.reason.take(30), MARGIN + 388f, baseline, reasonPaint)
            canvas.drawLine(MARGIN, y + 20f, MARGIN + CONTENT_WIDTH, y + 20f, linePaint)
            y += 20f
        }

        // Totals strip
        val totalQty = safeRecords.sumOf { it.quantity }
        y += 8f
        canvas.drawText(
            "TOTAL ÍTEMS: ${safeRecords.size}   •   TOTAL UNIDADES: ${formatQty(totalQty)}",
            MARGIN + 4f,
            y + 10f,
            textPaint(8.5f, colorNavy, bold = true)
        )
        y += 20f

        // Observations Box
        val combinedNotes = overrides?.observations?.takeIf { it.isNotBlank() }
            ?: safeRecords.mapNotNull { it.notes.trim().takeIf { n -> n.isNotBlank() } }
                .distinct()
                .joinToString(" | ")
        canvas.drawText("OBSERVACIONES:", MARGIN, y + 8f, textPaint(8f, primaryColor, bold = true))
        val obsTop = y + 13f
        val obsBottom = (obsTop + 34f).coerceAtMost(PAGE_HEIGHT - 178f)
        if (obsBottom > obsTop + 14f) {
            canvas.drawRect(MARGIN, obsTop, MARGIN + CONTENT_WIDTH, obsBottom, Paint().apply {
                color = colorBorder; style = Paint.Style.STROKE; strokeWidth = 0.7f
            })
            if (combinedNotes.isNotBlank()) {
                drawWrappedText(
                    canvas = canvas,
                    text = combinedNotes.take(260),
                    x = MARGIN + 6f,
                    startY = obsTop + 12f,
                    maxWidth = CONTENT_WIDTH - 12f,
                    lineHeight = 10.5f,
                    paint = textPaint(7.8f, Color.BLACK, bold = false),
                    maxLines = 2
                )
            }
        }

        // Dedicated Huella Dactilar Box (top-right above worker signature)
        val thumbLeft = MARGIN + CONTENT_WIDTH - 76f
        val thumbTop = PAGE_HEIGHT - 168f
        canvas.drawRect(thumbLeft, thumbTop, thumbLeft + 70f, thumbTop + 60f, clauseBorder)
        canvas.drawText(
            "HUELLA",
            thumbLeft + 35f,
            thumbTop + 28f,
            textPaint(7.2f, colorSlate, bold = true).apply { textAlign = Paint.Align.CENTER }
        )
        canvas.drawText(
            "DACTILAR",
            thumbLeft + 35f,
            thumbTop + 39f,
            textPaint(6.8f, colorSlate, bold = false).apply { textAlign = Paint.Align.CENTER }
        )

        if (overrides?.showSignatures != false) {
            drawThreeSignatures(
                canvas = canvas,
                y = PAGE_HEIGHT - 88f,
                labels = applySignatureOverrides(
                    listOf(
                        "ENTREGADO POR" to head.deliveredBy.ifBlank { "Seguridad y Salud" },
                        "SEGURIDAD Y SALUD" to "Visto Bueno Coordinación",
                        "RECIBIDO POR (FIRMA Y CÉDULA)" to "${head.workerName.take(22)} (${head.workerCedula})"
                    ),
                    overrides
                ),
                primaryColor = primaryColor
            )
        }

        drawFooter(canvas, pageNum, customFooter ?: company.shortName, customFooter != null)
        doc.finishPage(page)

        return ByteArrayOutputStream().use { baos ->
            doc.writeTo(baos)
            doc.close()
            baos.toByteArray()
        }
    }

    fun buildMachineryTransferPdf(
        company: Company,
        movement: MachineryMovement,
        asset: MachineryAsset?,
        context: Context? = null,
        overrides: PdfTextOverrides? = null
    ): ByteArray {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val canvas = page.canvas

        val primaryColor = parseHexColorOr(overrides?.primaryColorHex, CompanyBrandHelper.brandColorInt(company))
        val accentColor = parseHexColorOr(overrides?.accentColorHex, CompanyBrandHelper.secondaryBrandColorInt(company))
        val customFooter = overrides?.footerNote?.takeIf { it.isNotBlank() }

        val defaultTitle = if (movement.moveTypeEnum().code == "TRASLADO") {
            "NOTA DE TRASLADO DE MAQUINARIA"
        } else {
            "NOTA DE RETIRO DE MAQUINARIA"
        }
        val docTitle = overrides?.title?.takeIf { it.isNotBlank() } ?: defaultTitle

        var y = drawHeaderBanner(
            canvas = canvas,
            company = company,
            docTitle = docTitle,
            docCode = movement.controlNumber,
            statusLabel = overrides?.subtitle?.takeIf { it.isNotBlank() } ?: movement.moveTypeEnum().label.uppercase(Locale.ROOT),
            dateText = formatTimestamp(movement.createdAt),
            context = context,
            qrPayload = movement.assetCode,
            overrides = overrides
        )

        y = drawMetadataTwoColumns(
            canvas = canvas,
            startY = y,
            leftTitle = "RUTA DE MOVIMIENTO",
            leftLines = listOf(
                "Origen: ${movement.originLocation}",
                "Destino: ${movement.destinationLocation}",
                "Motivo: ${movement.reason}",
                "Estado físico: ${movement.statusEnum().label}"
            ),
            rightTitle = "RESPONSABLES Y TRANSPORTE",
            rightLines = listOf(
                "Despachado por: ${movement.dispatcherName}",
                "Transporte / Chofer: ${movement.transportName.ifBlank { "Transporte Propio" }}",
                "Recibido por: ${movement.receiverName}",
                "Empresa: ${company.shortName} (${company.warehouseName})"
            ),
            primaryColor = primaryColor,
            accentColor = accentColor
        )

        val isTransfer = movement.moveTypeEnum().code == "TRASLADO"
        val moveVerb = if (isTransfer) "traslado" else "retiro"
        val moveLabel = if (isTransfer) "TRASLADO" else "RETIRO"
        val serviceTarget = if (isTransfer) movement.destinationLocation else movement.originLocation
        val defaultCoverLetter = "Me dirijo a ustedes, en representación de la empresa ${company.name}, RIF: ${company.rif}, " +
            "a fin de dar conocimiento que el día de hoy se hace el $moveVerb de la(s) siguiente(s) maquinaria(s), " +
            "para el uso en el servicio: $serviceTarget, se le hace entrega para su $moveLabel a ${movement.receiverName}."
        val coverLetter = overrides?.introText?.takeIf { it.isNotBlank() }
            ?: company.pdfMachineryIntro.takeIf { it.isNotBlank() }
            ?: defaultCoverLetter

        val coverBoxBg = Paint().apply { color = Color.parseColor("#F8FAFC") }
        val coverBoxStroke = Paint().apply {
            color = colorBorder
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        canvas.drawRoundRect(MARGIN, y + 6f, MARGIN + CONTENT_WIDTH, y + 54f, 6f, 6f, coverBoxBg)
        canvas.drawRoundRect(MARGIN, y + 6f, MARGIN + CONTENT_WIDTH, y + 54f, 6f, 6f, coverBoxStroke)
        drawWrappedText(
            canvas = canvas,
            text = coverLetter,
            x = MARGIN + 8f,
            startY = y + 18f,
            maxWidth = CONTENT_WIDTH - 16f,
            lineHeight = 11f,
            paint = textPaint(8.2f, Color.parseColor("#1E293B"), bold = false),
            maxLines = 4
        )
        y += 60f

        y = drawTableHeader(
            canvas = canvas,
            y = y + 6f,
            headers = listOf("CANT.", "CÓDIGO", "NOMBRE / DESCRIPCIÓN Y MODELO", "ESTADO"),
            colOffsets = floatArrayOf(0f, 52f, 146f, 444f)
        )

        val monoPaint = textPaint(9f, colorNavy, bold = true, mono = true)
        val descPaint = textPaint(8.6f, Color.BLACK, bold = false)
        val numPaint = textPaint(9f, Color.BLACK, bold = true, mono = true)
        val linePaint = Paint().apply { color = colorBorder; strokeWidth = 0.8f }
        val rowBg = Paint().apply { color = colorLightBg }

        val descAndModel = buildString {
            append(movement.assetDescription)
            if (!asset?.category.isNullOrBlank()) append(" — ${asset?.category}")
            if (!asset?.model.isNullOrBlank()) append(" (${asset?.model})")
        }
        canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 36f, rowBg)
        canvas.drawText(formatQty(asset?.quantity ?: 1.0), MARGIN + 10f, y + 21f, numPaint)
        canvas.drawText(movement.assetCode.take(14), MARGIN + 54f, y + 21f, monoPaint)
        drawWrappedText(canvas, descAndModel, MARGIN + 148f, y + 14f, 290f, 11f, descPaint, maxLines = 2)
        canvas.drawText(movement.statusEnum().label, MARGIN + 446f, y + 21f, textPaint(8.5f, colorTeal, bold = true))
        canvas.drawLine(MARGIN, y + 36f, MARGIN + CONTENT_WIDTH, y + 36f, linePaint)
        y += 48f

        if (!asset?.previousCode.isNullOrBlank()) {
            canvas.drawText("Código anterior de referencia: ${asset?.previousCode}", MARGIN, y, textPaint(8.5f, colorSlate, bold = true))
            y += 16f
        }

        val effectiveObs = overrides?.observations?.takeIf { it.isNotBlank() } ?: movement.notes
        if (effectiveObs.isNotBlank()) {
            canvas.drawText("OBSERVACIONES / ACCESORIOS INCLUIDOS:", MARGIN, y, textPaint(8.5f, colorNavy, bold = true))
            drawWrappedText(canvas, effectiveObs, MARGIN, y + 13f, CONTENT_WIDTH, 11.5f, textPaint(8.5f, Color.BLACK, bold = false), maxLines = 4)
            y += 58f
        }

        val declText = "DECLARACIÓN: Las maquinarias y equipos detallados en la presente nota se entregan en las condiciones físicas y " +
            "operativas verificadas para su uso exclusivo en las instalaciones indicadas. El receptor asume la custodia y correcto resguardo."
        val declY = (PAGE_HEIGHT - 154f).coerceAtLeast(y + 8f)
        drawWrappedText(
            canvas = canvas,
            text = declText,
            x = MARGIN,
            startY = declY,
            maxWidth = CONTENT_WIDTH,
            lineHeight = 10.5f,
            paint = textPaint(7.8f, colorSlate, bold = false),
            maxLines = 3
        )

        if (overrides?.showSignatures != false) {
            drawThreeSignatures(
                canvas = canvas,
                y = PAGE_HEIGHT - 96f,
                labels = applySignatureOverrides(
                    listOf(
                        "ENTREGADO POR / ANALISTA ALMACÉN" to movement.dispatcherName,
                        "TRANSPORTADO POR / LÍDER PROYECTO" to movement.transportName.ifBlank { "Transporte Propio" },
                        "RECIBIDO POR / CLIENTE (FIRMA Y SELLO)" to movement.receiverName
                    ),
                    overrides
                ),
                primaryColor = primaryColor
            )
        }

        drawFooter(canvas, 1, customFooter ?: company.shortName, customFooter != null)
        doc.finishPage(page)

        return ByteArrayOutputStream().use { baos ->
            doc.writeTo(baos)
            doc.close()
            baos.toByteArray()
        }
    }

    fun buildMaintenanceSchedulePdf(
        company: Company,
        periodLabel: String,
        tasks: List<MaintenanceTask>,
        modeLabel: String = "PLANIFICACIÓN Y SEGUIMIENTO",
        context: Context? = null,
        overrides: PdfTextOverrides? = null,
        allAssets: List<MachineryAsset> = emptyList(),
        technicians: List<MachineryTechnician> = emptyList()
    ): ByteArray {
        val pageW = 842
        val pageH = 595
        val m = 28f
        val contentW = pageW - m * 2f
        val doc = PdfDocument()

        val sortedTasks = tasks.sortedWith(compareBy<MaintenanceTask> { it.scheduledDate }.thenBy { it.location }.thenBy { it.assetCode })
        val totalVisits = sortedTasks.size
        val executedCount = sortedTasks.count { it.statusEnum() == MaintenanceStatus.EJECUTADA }
        val pendingCount = sortedTasks.count { it.statusEnum() == MaintenanceStatus.PENDIENTE }
        val otherCount = totalVisits - executedCount - pendingCount
        val totalFleetUnits = if (allAssets.isNotEmpty()) allAssets.sumOf { it.quantity }.toInt() else sortedTasks.map { it.assetCode }.distinct().size
        val compliancePct = if (totalVisits > 0) (executedCount * 100.0 / totalVisits) else 0.0

        val techSummary = sortedTasks
            .groupBy { it.technicianName.ifBlank { "Sin asignar" } }
            .entries
            .sortedByDescending { it.value.size }
        val techSymbolMap = buildMap {
            technicians.forEachIndexed { idx, t ->
                put(t.fullName.trim().uppercase(Locale.ROOT), t.printSymbol.ifBlank { MachineryTechnician.PRINT_SYMBOLS[idx % MachineryTechnician.PRINT_SYMBOLS.size] })
            }
            var extra = technicians.size
            sortedTasks.map { it.technicianName.trim().ifBlank { "Sin asignar" } }.distinct().forEach { name ->
                val key = name.uppercase(Locale.ROOT)
                if (key !in this) {
                    put(key, MachineryTechnician.PRINT_SYMBOLS[extra % MachineryTechnician.PRINT_SYMBOLS.size])
                    extra++
                }
            }
        }

        val brand = parseHexColorOr(overrides?.primaryColorHex, CompanyBrandHelper.brandColorInt(company))
        val footerText = overrides?.footerNote?.takeIf { it.isNotBlank() }
            ?: company.pdfFooterNote.ifBlank { "${company.shortName} • Control de Flota y Mantenimiento" }

        fun fit(raw: String, paint: Paint, maxW: Float): String {
            val s = raw.replace("\n", " ").trim()
            if (paint.measureText(s) <= maxW) return s
            val n = paint.breakText(s, true, (maxW - 8f).coerceAtLeast(14f), null)
            return if (n > 1) s.take(n - 1) + "…" else s.take(1)
        }

        fun drawLandscapeBanner(c: Canvas, title: String, badge: String): Float {
            c.drawRect(m, m, pageW - m, m + 46f, Paint().apply { color = brand })
            val drawnLogo = CompanyBrandHelper.drawLogoOrInitialsInSquare(
                canvas = c,
                context = context,
                company = company,
                containerBox = RectF(m + 8f, m + 5f, m + 44f, m + 41f),
                maxDimPx = 180
            )
            val tx = drawnLogo.right + 10f
            c.drawText(title.take(70), tx, m + 20f, textPaint(12.5f, Color.WHITE, bold = true))
            c.drawText("${company.name} • RIF: ${company.rif} • ${company.warehouseName}", tx, m + 36f, textPaint(8.2f, Color.parseColor("#E2E8F0"), bold = false))
            val rightP = textPaint(9f, Color.WHITE, bold = true, mono = true).apply { textAlign = Paint.Align.RIGHT }
            c.drawText(badge.take(28), pageW - m - 10f, m + 27f, rightP)
            return m + 54f
        }

        fun drawLandscapeFooter(c: Canvas, pNum: Int) {
            c.drawText("$footerText  •  Emitido ${formatTimestamp(null)}", m, pageH - 14f, textPaint(7.4f, colorSlate, bold = false))
            val rp = textPaint(7.4f, colorSlate, bold = false).apply { textAlign = Paint.Align.RIGHT }
            c.drawText("Página $pNum", pageW - m, pageH - 14f, rp)
        }

        var pageNumber = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNumber).create())
        var canvas = page.canvas

        var y = drawLandscapeBanner(
            canvas,
            overrides?.title?.takeIf { it.isNotBlank() } ?: "INFORME DE CRONOGRAMA DE MANTENIMIENTO PREVENTIVO",
            "${periodLabel.uppercase(Locale.ROOT)} • ${(overrides?.subtitle?.takeIf { it.isNotBlank() } ?: modeLabel).take(18)}"
        )

        // Executive KPI Strip
        val boxW = (contentW - 24f) / 4f
        val kpis = listOf(
            Triple("FLOTA EMPRESA (${company.shortName})", "$totalFleetUnits equipos", colorNavy),
            Triple("VISITAS PROGRAMADAS", "$totalVisits visitas", colorTeal),
            Triple("EJECUTADAS", "$executedCount (${String.format(Locale.US, "%.1f%%", compliancePct)})", Color.parseColor("#047857")),
            Triple("PEND. / REPROG. / NO EJEC.", "$pendingCount / $otherCount", Color.parseColor("#B45309"))
        )
        kpis.forEachIndexed { idx, (label, value, accent) ->
            val bx = m + idx * (boxW + 8f)
            canvas.drawRoundRect(bx, y, bx + boxW, y + 38f, 6f, 6f, Paint().apply { color = Color.parseColor("#F8FAFC") })
            canvas.drawRoundRect(bx, y, bx + boxW, y + 38f, 6f, 6f, Paint().apply {
                color = colorBorder; style = Paint.Style.STROKE; strokeWidth = 0.8f
            })
            canvas.drawText(label, bx + 8f, y + 14f, textPaint(7f, colorSlate, bold = true))
            canvas.drawText(value, bx + 8f, y + 30f, textPaint(11f, accent, bold = true, mono = true))
        }
        y += 46f

        if (techSummary.isNotEmpty()) {
            val techLine = "CARGA POR TÉCNICO: " + techSummary.joinToString("   |   ") { (tech, list) ->
                val done = list.count { it.statusEnum() == MaintenanceStatus.EJECUTADA }
                val pct = if (list.isNotEmpty()) (done * 100 / list.size) else 0
                val sym = techSymbolMap[tech.trim().uppercase(Locale.ROOT)] ?: "●"
                "$sym $tech: $done/${list.size} ($pct%)"
            }
            canvas.drawText(fit(techLine, textPaint(8f, colorNavy, bold = true), contentW), m, y + 8f, textPaint(8f, colorNavy, bold = true))
            y += 18f
        }

        val headers = listOf("FECHA", "TURNO", "SEDE / CLIENTE", "CÓDIGO", "EQUIPO / MODELO", "TÉCNICO ASIGNADO", "ESTATUS", "OBSERVACIONES")
        val colX = floatArrayOf(0f, 64f, 108f, 240f, 322f, 496f, 614f, 686f)
        val colW = floatArrayOf(60f, 40f, 128f, 78f, 170f, 114f, 68f, contentW - 690f)

        fun drawWideHeader(c: Canvas, startY: Float): Float {
            c.drawRect(m, startY, pageW - m, startY + 20f, Paint().apply { color = colorNavy })
            val hp = textPaint(7.6f, Color.WHITE, bold = true)
            headers.forEachIndexed { idx, h ->
                c.drawText(h, m + colX[idx] + 4f, startY + 13.5f, hp)
            }
            return startY + 20f
        }

        y = drawWideHeader(canvas, y)
        val monoPaint = textPaint(7.6f, colorNavy, bold = true, mono = true)
        val cellPaint = textPaint(7.6f, Color.BLACK, bold = false)
        val linePaint = Paint().apply { color = colorBorder; strokeWidth = 0.55f }
        val zebraPaint = Paint().apply { color = colorLightBg }

        sortedTasks.forEachIndexed { idx, task ->
            if (y > pageH - 40f) {
                drawLandscapeFooter(canvas, pageNumber)
                doc.finishPage(page)
                pageNumber++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNumber).create())
                canvas = page.canvas
                y = drawLandscapeBanner(canvas, "CRONOGRAMA DE MANTENIMIENTO (CONT.)", "PÁGINA $pageNumber")
                y = drawWideHeader(canvas, y)
            }
            val rowH = 20f
            if (idx % 2 == 1) canvas.drawRect(m, y, pageW - m, y + rowH, zebraPaint)
            val stEnum = task.statusEnum()
            val stColor = when (stEnum) {
                MaintenanceStatus.EJECUTADA -> Color.parseColor("#047857")
                MaintenanceStatus.PENDIENTE -> Color.parseColor("#0D7A72")
                MaintenanceStatus.REPROGRAMADA -> Color.parseColor("#B45309")
                MaintenanceStatus.NO_EJECUTADA -> Color.parseColor("#B91C1C")
            }
            val turnoShort = if (task.shift.contains("TARD", ignoreCase = true)) "PM" else "AM"
            canvas.drawText(task.scheduledDate.take(10), m + colX[0] + 3f, y + 13.5f, monoPaint)
            canvas.drawText("$turnoShort/${task.frequency.take(1)}", m + colX[1] + 3f, y + 13.5f, cellPaint)
            canvas.drawText(fit(task.location, cellPaint, colW[2]), m + colX[2] + 3f, y + 13.5f, cellPaint)
            canvas.drawText(task.assetCode.take(12), m + colX[3] + 3f, y + 13.5f, monoPaint)
            canvas.drawText(fit(task.assetDescription, cellPaint, colW[4]), m + colX[4] + 3f, y + 13.5f, cellPaint)
            val techSym = techSymbolMap[task.technicianName.trim().ifBlank { "Sin asignar" }.uppercase(Locale.ROOT)] ?: "●"
            canvas.drawText(fit("$techSym ${task.technicianName}", cellPaint, colW[5]), m + colX[5] + 3f, y + 13.5f, cellPaint)
            canvas.drawText(stEnum.label.take(11), m + colX[6] + 3f, y + 13.5f, textPaint(7.4f, stColor, bold = true))
            canvas.drawText(fit(task.notes.ifBlank { "-" }, cellPaint, colW[7]), m + colX[7] + 3f, y + 13.5f, cellPaint)
            canvas.drawLine(m, y + rowH, pageW - m, y + rowH, linePaint)
            y += rowH
        }

        drawLandscapeFooter(canvas, pageNumber)
        doc.finishPage(page)

        // Append Complete Fleet Inventory Appendix (so all company fleet machines are included & clearly readable!)
        if (allAssets.isNotEmpty()) {
            val fleetHeaders = listOf("CÓDIGO", "CATEGORÍA", "DESCRIPCIÓN DEL EQUIPO", "MARCA / MODELO", "CANT.", "UBICACIÓN ACTUAL", "ESTADO", "OBSERVACIONES")
            val fColX = floatArrayOf(0f, 76f, 186f, 368f, 476f, 514f, 646f, 718f)
            val fColW = floatArrayOf(72f, 106f, 178f, 104f, 34f, 128f, 68f, contentW - 722f)
            val sortedFleet = allAssets.sortedWith(compareBy<MachineryAsset> { it.currentLocation }.thenBy { it.code })

            fun startFleetPage(): Float {
                pageNumber++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNumber).create())
                canvas = page.canvas
                val startY = drawLandscapeBanner(
                    canvas,
                    "INVENTARIO COMPLETO DE FLOTA — ${company.shortName} (${sortedFleet.size} REGISTROS / $totalFleetUnits UNID.)",
                    "FLOTA • PÁG. $pageNumber"
                )
                canvas.drawRect(m, startY, pageW - m, startY + 20f, Paint().apply { color = colorNavy })
                val hp = textPaint(7.4f, Color.WHITE, bold = true)
                fleetHeaders.forEachIndexed { idx, h ->
                    canvas.drawText(h, m + fColX[idx] + 3f, startY + 13.5f, hp)
                }
                return startY + 20f
            }

            var fy = startFleetPage()
            sortedFleet.forEachIndexed { idx, a ->
                if (fy > pageH - 38f) {
                    drawLandscapeFooter(canvas, pageNumber)
                    doc.finishPage(page)
                    fy = startFleetPage()
                }
                val rowH = 18.5f
                if (idx % 2 == 1) canvas.drawRect(m, fy, pageW - m, fy + rowH, zebraPaint)
                val st = a.statusEnum()
                val stCol = when (st) {
                    MachineryStatus.OPERATIVA -> Color.parseColor("#047857")
                    MachineryStatus.POR_REPARAR -> Color.parseColor("#B45309")
                    MachineryStatus.SIN_REPARACION -> Color.parseColor("#B91C1C")
                }
                canvas.drawText(a.code.take(12), m + fColX[0] + 3f, fy + 12.5f, monoPaint)
                canvas.drawText(fit(a.category, cellPaint, fColW[1]), m + fColX[1] + 3f, fy + 12.5f, cellPaint)
                canvas.drawText(fit(a.description, cellPaint, fColW[2]), m + fColX[2] + 3f, fy + 12.5f, cellPaint)
                canvas.drawText(fit(a.model.ifBlank { "-" }, cellPaint, fColW[3]), m + fColX[3] + 3f, fy + 12.5f, cellPaint)
                canvas.drawText(formatQty(a.quantity), m + fColX[4] + 3f, fy + 12.5f, monoPaint)
                canvas.drawText(fit(a.currentLocation, cellPaint, fColW[5]), m + fColX[5] + 3f, fy + 12.5f, cellPaint)
                canvas.drawText(st.label.take(11), m + fColX[6] + 3f, fy + 12.5f, textPaint(7.2f, stCol, bold = true))
                canvas.drawText(fit(a.observations.ifBlank { "-" }, cellPaint, fColW[7]), m + fColX[7] + 3f, fy + 12.5f, cellPaint)
                canvas.drawLine(m, fy + rowH, pageW - m, fy + rowH, linePaint)
                fy += rowH
            }
            drawLandscapeFooter(canvas, pageNumber)
            doc.finishPage(page)
        }

        return ByteArrayOutputStream().use { baos ->
            doc.writeTo(baos)
            doc.close()
            baos.toByteArray()
        }
    }

    fun buildSeniatWithholdingPdf(
        company: Company,
        invoice: VendorInvoice,
        context: Context? = null
    ): ByteArray {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val canvas = page.canvas

        val voucherCode = invoice.withholdingVoucherNo.ifBlank { "SIN-COMPROBANTE" }
        var y = drawHeaderBanner(
            canvas = canvas,
            company = company,
            docTitle = "COMPROBANTE DE RETENCIÓN IVA",
            docCode = voucherCode,
            statusLabel = "SENIAT ${invoice.withholdingPercent}%",
            dateText = invoice.issueDate,
            context = context,
            qrPayload = "SENIAT|${company.rif}|$voucherCode|${invoice.invoiceNumber}|${String.format(Locale.US, "%.2f", invoice.withholdingUsd)}"
        )

        val legalPaint = textPaint(7.8f, colorSlate, bold = true)
        canvas.drawText(
            "DECRETO CON RANGO, VALOR Y FUERZA DE LEY DE IVA — PROVIDENCIA ADMINISTRATIVA SNAT/2015/0049 (ART. 16)",
            MARGIN,
            y + 6f,
            legalPaint
        )
        y += 16f

        val fiscalPeriod = invoice.issueDate.take(7).ifBlank { "2026-12" }
        y = drawMetadataTwoColumns(
            canvas = canvas,
            startY = y,
            leftTitle = "AGENTE DE RETENCIÓN (CONTRIBUYENTE ESPECIAL)",
            leftLines = listOf(
                company.name,
                "RIF: ${company.rif}",
                "Dirección: ${company.fiscalAddress.ifBlank { "Caracas, Venezuela" }}",
                "Período Fiscal: $fiscalPeriod  •  Porcentaje Retenido: ${invoice.withholdingPercent}%"
            ),
            rightTitle = "SUJETO RETENIDO (PROVEEDOR)",
            rightLines = listOf(
                invoice.supplierName,
                "RIF Proveedor: ${invoice.supplierRif.ifBlank { "No registrado" }}",
                "Factura N°: ${invoice.invoiceNumber}  •  N° Control: ${invoice.controlNumber.ifBlank { "-" }}",
                "Ref. OC: ${invoice.purchaseRequestCode.ifBlank { "Directa" }}  •  Tasa BCV: Bs. ${String.format(Locale.US, "%.2f", invoice.bcvRate)}"
            )
        )

        y = drawTableHeader(
            canvas = canvas,
            y = y + 8f,
            headers = listOf("FECHA FAC.", "N° FACTURA", "N° CONTROL", "TOTAL + IVA", "BASE IMP.", "%", "IVA 16%", "RETENIDO"),
            colOffsets = floatArrayOf(0f, 66f, 144f, 222f, 296f, 366f, 396f, 466f)
        )

        val monoPaint = textPaint(8f, colorNavy, bold = true, mono = true)
        val numPaint = textPaint(8f, Color.BLACK, bold = false, mono = true)
        val boldValPaint = textPaint(8.5f, colorTeal, bold = true, mono = true)
        val linePaint = Paint().apply { color = colorBorder; strokeWidth = 0.8f }
        val rowBg = Paint().apply { color = colorLightBg }

        // Row 1: USD Values
        canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 24f, rowBg)
        canvas.drawText(invoice.issueDate.take(10), MARGIN + 4f, y + 15f, numPaint)
        canvas.drawText(invoice.invoiceNumber.take(13), MARGIN + 68f, y + 15f, monoPaint)
        canvas.drawText(invoice.controlNumber.ifBlank { "-" }.take(13), MARGIN + 146f, y + 15f, numPaint)
        canvas.drawText(formatUsd(invoice.grossInvoiceUsd()), MARGIN + 224f, y + 15f, numPaint)
        canvas.drawText(formatUsd(invoice.subtotalUsd), MARGIN + 298f, y + 15f, numPaint)
        canvas.drawText("${invoice.withholdingPercent}%", MARGIN + 368f, y + 15f, monoPaint)
        canvas.drawText(formatUsd(invoice.ivaUsd), MARGIN + 398f, y + 15f, numPaint)
        canvas.drawText(formatUsd(invoice.withholdingUsd), MARGIN + 468f, y + 15f, boldValPaint)
        canvas.drawLine(MARGIN, y + 24f, MARGIN + CONTENT_WIDTH, y + 24f, linePaint)
        y += 24f

        // Row 2: Bs. Equivalent (Official Fiscal Currency in Venezuela)
        canvas.drawText("EQUIV. BS.", MARGIN + 4f, y + 15f, textPaint(7.5f, colorSlate, bold = true))
        canvas.drawText("Tasa BCV ${String.format(Locale.US, "%.2f", invoice.bcvRate)}", MARGIN + 68f, y + 15f, textPaint(7.5f, colorSlate, bold = false))
        canvas.drawText(formatBs(invoice.grossInvoiceUsd(), invoice.bcvRate).removePrefix("Bs. "), MARGIN + 224f, y + 15f, numPaint)
        canvas.drawText(formatBs(invoice.subtotalUsd, invoice.bcvRate).removePrefix("Bs. "), MARGIN + 298f, y + 15f, numPaint)
        canvas.drawText("16%", MARGIN + 368f, y + 15f, numPaint)
        canvas.drawText(formatBs(invoice.ivaUsd, invoice.bcvRate).removePrefix("Bs. "), MARGIN + 398f, y + 15f, numPaint)
        canvas.drawText(formatBs(invoice.withholdingUsd, invoice.bcvRate).removePrefix("Bs. "), MARGIN + 468f, y + 15f, boldValPaint)
        canvas.drawLine(MARGIN, y + 24f, MARGIN + CONTENT_WIDTH, y + 24f, linePaint)
        y += 38f

        // Summary Fiscal Box
        val boxLeft = MARGIN + CONTENT_WIDTH - 265f
        val boxWidth = 265f
        val bgBox = Paint().apply { color = colorLightBg }
        val borderBox = Paint().apply { color = colorNavy; style = Paint.Style.STROKE; strokeWidth = 1f }
        canvas.drawRect(boxLeft, y, boxLeft + boxWidth, y + 102f, bgBox)
        canvas.drawRect(boxLeft, y, boxLeft + boxWidth, y + 102f, borderBox)

        val lbl = textPaint(8.5f, colorSlate, bold = true)
        val valMono = textPaint(8.5f, Color.BLACK, bold = true, mono = true)
        val bigTeal = textPaint(10f, colorTeal, bold = true, mono = true)
        val bigNavy = textPaint(9.5f, colorNavy, bold = true, mono = true)

        drawRightAlignedRow(canvas, boxLeft + 8f, boxLeft + boxWidth - 8f, y + 17f, "Total Factura (Base + IVA):", formatUsd(invoice.grossInvoiceUsd()), lbl, valMono)
        drawRightAlignedRow(canvas, boxLeft + 8f, boxLeft + boxWidth - 8f, y + 34f, "IVA Causado (16%):", formatUsd(invoice.ivaUsd), lbl, valMono)
        drawRightAlignedRow(canvas, boxLeft + 8f, boxLeft + boxWidth - 8f, y + 51f, "IVA RETENIDO (${invoice.withholdingPercent}%) USD:", formatUsd(invoice.withholdingUsd), textPaint(8.5f, colorTeal, bold = true), bigTeal)
        drawRightAlignedRow(canvas, boxLeft + 8f, boxLeft + boxWidth - 8f, y + 67f, "IVA RETENIDO (Bs. BCV):", formatBs(invoice.withholdingUsd, invoice.bcvRate), lbl, boldValPaint)
        canvas.drawLine(boxLeft + 6f, y + 76f, boxLeft + boxWidth - 6f, y + 76f, linePaint)
        drawRightAlignedRow(canvas, boxLeft + 8f, boxLeft + boxWidth - 8f, y + 92f, "NETO A PAGAR AL PROVEEDOR:", formatUsd(invoice.netPayableUsd), textPaint(8.5f, colorNavy, bold = true), bigNavy)

        // Notes on left
        canvas.drawText("OBSERVACIONES FISCALES Y PAGO:", MARGIN, y + 14f, textPaint(8.5f, colorNavy, bold = true))
        val notesText = buildString {
            append("Estado CxP: ${invoice.statusEnum().label}. ")
            append("Abonado: ${formatUsd(invoice.paidUsd)} / Saldo: ${formatUsd(invoice.remainingUsd())}. ")
            if (invoice.lastPaymentRef.isNotBlank()) append("Últ. Ref.: ${invoice.lastPaymentRef}. ")
            if (invoice.notes.isNotBlank()) append(invoice.notes)
        }
        drawWrappedText(canvas, notesText, MARGIN, y + 28f, CONTENT_WIDTH - boxWidth - 16f, 12f, textPaint(8f, colorSlate, bold = false), maxLines = 6)

        drawThreeSignatures(
            canvas = canvas,
            y = PAGE_HEIGHT - 96f,
            labels = listOf(
                "AGENTE DE RETENCIÓN (SELLO Y FIRMA)" to company.shortName,
                "DEPARTAMENTO DE ADMINISTRACIÓN" to "Control Fiscal SENIAT",
                "RECIBIDO POR PROVEEDOR (FECHA Y FIRMA)" to invoice.supplierName.take(24)
            )
        )

        drawFooter(canvas, 1, company.shortName)
        doc.finishPage(page)

        return ByteArrayOutputStream().use { baos ->
            doc.writeTo(baos)
            doc.close()
            baos.toByteArray()
        }
    }

    fun buildExecutiveDossierPdf(
        company: Company,
        bcvRate: Double,
        products: List<Product>,
        purchaseRequests: List<PurchaseRequest>,
        vendorInvoices: List<VendorInvoice>,
        workers: List<Worker>,
        machineryAssets: List<MachineryAsset>,
        maintenanceTasks: List<MaintenanceTask>,
        aiBriefingText: String,
        context: Context? = null
    ): ByteArray {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val canvas = page.canvas

        val todayStr = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
        var y = drawHeaderBanner(
            canvas = canvas,
            company = company,
            docTitle = "DOSSIER GERENCIAL INTEGRAL",
            docCode = "DIR-$todayStr",
            statusLabel = "BCV ${String.format(Locale.US, "%.2f", bcvRate)}",
            dateText = todayStr,
            context = context,
            qrPayload = "KALPE|DOSSIER|${company.rif}|$todayStr"
        )

        // Compute Executive KPIs across all 5 modules
        val invUsd = products.sumOf { it.totalValueUsd() }
        val criticalProducts = products.filter { it.belowMinimum() }
        val pendingOc = purchaseRequests.filter { it.status == PurchaseStatus.PENDIENTE.code }
        val pendingOcUsd = pendingOc.sumOf { it.totalUsd }
        val openInvoices = vendorInvoices.filter { it.status != InvoiceStatus.PAGADA.code }
        val cxpPendingUsd = openInvoices.sumOf { it.remainingUsd() }
        val seniatRetainedUsd = vendorInvoices.sumOf { it.withholdingUsd }
        val activeWorkers = workers.count { it.isActive() }
        val operationalMachines = machineryAssets.count { it.statusEnum() == MachineryStatus.OPERATIVA }
        val repairMachines = machineryAssets.count { it.statusEnum() == MachineryStatus.POR_REPARAR }
        val fleetPct = if (machineryAssets.isEmpty()) 100 else (operationalMachines * 100) / machineryAssets.size
        val executedTasks = maintenanceTasks.count { it.statusEnum() == MaintenanceStatus.EJECUTADA }
        val maintPct = if (maintenanceTasks.isEmpty()) 100 else (executedTasks * 100) / maintenanceTasks.size

        // Section 1: 2x2 KPI Summary Boxes
        y = drawMetadataTwoColumns(
            canvas = canvas,
            startY = y,
            leftTitle = "1. INVENTARIO Y ABASTECIMIENTO",
            leftLines = listOf(
                "Valorización Stock: ${formatUsd(invUsd)} (${formatBs(invUsd, bcvRate)})",
                "Productos activos: ${products.size}  •  Críticos bajo mínimo: ${criticalProducts.size}",
                "Órdenes de Compra pendientes: ${pendingOc.size} (${formatUsd(pendingOcUsd)})",
                "Almacén activo: ${company.warehouseName}"
            ),
            rightTitle = "2. CUENTAS POR PAGAR (CxP) Y SENIAT",
            rightLines = listOf(
                "Saldo CxP Pendiente: ${formatUsd(cxpPendingUsd)} (${formatBs(cxpPendingUsd, bcvRate)})",
                "Facturas abiertas: ${openInvoices.size} de ${vendorInvoices.size} registradas",
                "Retenciones IVA SENIAT acumuladas: ${formatUsd(seniatRetainedUsd)}",
                "Régimen: ${if (company.withholdingAgent) "Agente Ret. ${company.withholdingPercent}%" else "Contribuyente Ordinario"}"
            )
        )

        y = drawMetadataTwoColumns(
            canvas = canvas,
            startY = y,
            leftTitle = "3. CAPITAL HUMANO Y DOTACIÓN EPP",
            leftLines = listOf(
                "Personal Activo en nómina EPP: $activeWorkers de ${workers.size} trabajadores",
                "Cumplimiento LOPCYMAT: Registro digital con actas PDF y huella",
                "Tallas principales monitoreadas: Camisa, Pantalón y Botas de Seguridad",
                "Integración Kardex: Descuento automático de uniformes en almacén"
            ),
            rightTitle = "4. FLOTA DE MAQUINARIAS Y MANTENIMIENTO",
            rightLines = listOf(
                "Disponibilidad de Flota: $fleetPct% ($operationalMachines/${machineryAssets.size} operativas)",
                "Equipos en taller / por reparar: $repairMachines unidades",
                "Cumplimiento Mantenimiento Preventivo: $maintPct% ($executedTasks/${maintenanceTasks.size})",
                "Trazabilidad TR/RT activa en sedes y almacén principal"
            )
        )

        // Section 2: Critical Stock Table (Top 6)
        canvas.drawText("ALERTAS DE STOCK CRÍTICO (TOP PRIORIDAD DE REPOSICIÓN)", MARGIN, y + 10f, textPaint(9f, colorNavy, bold = true))
        y += 16f
        y = drawTableHeader(
            canvas = canvas,
            y = y,
            headers = listOf("CÓD. SKU", "DESCRIPCIÓN", "STOCK", "MÍNIMO", "COSTO REF."),
            colOffsets = floatArrayOf(0f, 92f, 344f, 404f, 464f)
        )
        val monoPaint = textPaint(8f, colorNavy, bold = true, mono = true)
        val descPaint = textPaint(8f, Color.BLACK, bold = false)
        val numPaint = textPaint(8f, Color.BLACK, bold = false, mono = true)
        val linePaint = Paint().apply { color = colorBorder; strokeWidth = 0.6f }

        if (criticalProducts.isEmpty()) {
            canvas.drawText("Sin alertas críticas: todo el inventario se encuentra sobre el stock mínimo.", MARGIN + 6f, y + 13f, textPaint(8f, colorTeal, bold = true))
            y += 22f
        } else {
            criticalProducts.take(6).forEachIndexed { idx, prod ->
                if (idx % 2 == 1) {
                    canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 17f, Paint().apply { color = colorLightBg })
                }
                canvas.drawText(prod.sku.take(15), MARGIN + 4f, y + 12f, monoPaint)
                canvas.drawText(prod.description.take(44), MARGIN + 94f, y + 12f, descPaint)
                canvas.drawText("${formatQty(prod.currentStock)} ${prod.uom}", MARGIN + 346f, y + 12f, textPaint(8f, colorDanger, bold = true, mono = true))
                canvas.drawText(formatQty(prod.minStock), MARGIN + 406f, y + 12f, numPaint)
                canvas.drawText(formatUsd(prod.averageCostUsd), MARGIN + 466f, y + 12f, numPaint)
                canvas.drawLine(MARGIN, y + 17f, MARGIN + CONTENT_WIDTH, y + 17f, linePaint)
                y += 17f
            }
            y += 8f
        }

        // Section 3: Pending CxP Table (Top 5)
        canvas.drawText("CUENTAS POR PAGAR ABIERTAS Y COMPROBANTES SENIAT", MARGIN, y + 10f, textPaint(9f, colorNavy, bold = true))
        y += 16f
        y = drawTableHeader(
            canvas = canvas,
            y = y,
            headers = listOf("FACTURA", "PROVEEDOR", "VENCIMIENTO", "RET. IVA", "SALDO USD"),
            colOffsets = floatArrayOf(0f, 84f, 306f, 392f, 466f)
        )
        if (openInvoices.isEmpty()) {
            canvas.drawText("Todas las facturas de proveedores registradas se encuentran solventes.", MARGIN + 6f, y + 13f, textPaint(8f, colorTeal, bold = true))
            y += 22f
        } else {
            openInvoices.take(5).forEachIndexed { idx, inv ->
                if (idx % 2 == 1) {
                    canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 17f, Paint().apply { color = colorLightBg })
                }
                canvas.drawText(inv.invoiceNumber.take(13), MARGIN + 4f, y + 12f, monoPaint)
                canvas.drawText(inv.supplierName.take(36), MARGIN + 86f, y + 12f, descPaint)
                canvas.drawText(inv.dueDate.take(12), MARGIN + 308f, y + 12f, numPaint)
                canvas.drawText(formatUsd(inv.withholdingUsd), MARGIN + 394f, y + 12f, numPaint)
                canvas.drawText(formatUsd(inv.remainingUsd()), MARGIN + 468f, y + 12f, textPaint(8f, colorNavy, bold = true, mono = true))
                canvas.drawLine(MARGIN, y + 17f, MARGIN + CONTENT_WIDTH, y + 17f, linePaint)
                y += 17f
            }
            y += 10f
        }

        // Section 4: Gemini Executive Diagnosis Box
        val aiTop = y + 2f
        val aiHeight = (PAGE_HEIGHT - 64f - aiTop).coerceAtLeast(88f).coerceAtMost(155f)
        val boxBg = Paint().apply { color = colorLightBg }
        val boxBorder = Paint().apply { color = colorTeal; style = Paint.Style.STROKE; strokeWidth = 1f }
        canvas.drawRect(MARGIN, aiTop, MARGIN + CONTENT_WIDTH, aiTop + aiHeight, boxBg)
        canvas.drawRect(MARGIN, aiTop, MARGIN + CONTENT_WIDTH, aiTop + aiHeight, boxBorder)
        canvas.drawText("DIAGNÓSTICO EJECUTIVO IA (ANÁLISIS INTEGRAL 360°)", MARGIN + 10f, aiTop + 15f, textPaint(8.5f, colorTeal, bold = true))
        val cleanAi = aiBriefingText.replace("**", "").replace("*", "•").ifBlank {
            "Ejecute el botón 'Generar Briefing IA' en el Panel Ejecutivo antes de exportar si desea incluir las recomendaciones en tiempo real del asesor estratégico."
        }
        drawWrappedText(
            canvas = canvas,
            text = cleanAi.take(820),
            x = MARGIN + 10f,
            startY = aiTop + 29f,
            maxWidth = CONTENT_WIDTH - 20f,
            lineHeight = 11.5f,
            paint = textPaint(8f, Color.BLACK, bold = false),
            maxLines = ((aiHeight - 36f) / 11.5f).toInt().coerceAtLeast(4)
        )

        drawFooter(canvas, 1, company.shortName)
        doc.finishPage(page)

        return ByteArrayOutputStream().use { baos ->
            doc.writeTo(baos)
            doc.close()
            baos.toByteArray()
        }
    }

    /**
     * Generates a comprehensive Special Service PDF (Servicio Especial) including site,
     * workers, machinery, dispatched vs returned items, per-item return destination & observation,
     * and optional pricing toggle (defaults to Sin Precios).
     */
    fun buildSpecialServicePdf(
        company: Company,
        service: com.kalpe.app.data.model.SpecialService,
        bcvRate: Double,
        showPrices: Boolean = false,
        context: Context? = null,
        overrides: PdfTextOverrides? = null
    ): ByteArray {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val primaryColor = parseHexColorOr(overrides?.primaryColorHex, CompanyBrandHelper.brandColorInt(company))
        val accentColor = parseHexColorOr(overrides?.accentColorHex, CompanyBrandHelper.secondaryBrandColorInt(company))
        val customFooter = overrides?.footerNote?.takeIf { it.isNotBlank() }

        val title = overrides?.title?.takeIf { it.isNotBlank() } ?: "ACTA DE SERVICIO ESPECIAL"
        val subtitle = overrides?.subtitle?.takeIf { it.isNotBlank() } ?: "${service.serviceCode} • ${service.statusEnum().label}"
        var y = drawHeaderBanner(
            canvas = canvas,
            company = company,
            docTitle = title,
            docCode = service.serviceCode,
            statusLabel = service.statusEnum().label,
            dateText = service.scheduledDate.ifBlank { "Sin fecha" },
            context = context,
            overrides = overrides
        )

        val metaPaint = textPaint(8.5f, Color.BLACK, bold = false)
        val boldPaint = textPaint(8.5f, primaryColor, bold = true)
        canvas.drawText(subtitle, MARGIN, y, boldPaint)
        y += 14f
        canvas.drawText("Cliente: ${service.clientName}", MARGIN, y, metaPaint)
        y += 12f
        if (service.siteLocation.isNotBlank()) {
            canvas.drawText("Sitio / Dirección: ${service.siteLocation.take(90)}", MARGIN, y, metaPaint)
            y += 12f
        }
        canvas.drawText("Vigencia: ${service.scheduledDate.ifBlank { "Sin fecha" }} a ${service.endDate.ifBlank { "Sin fecha" }} (${service.durationDays.coerceAtLeast(1)} día(s)) • Supervisor: ${service.supervisorName.ifBlank { "No asignado" }}", MARGIN, y, metaPaint)
        y += 12f
        val workersTxt = service.parsedWorkers().joinToString(", ") {
            if (it.workerCedula.isNotBlank()) "${it.workerName} (${it.workerCedula})" else it.workerName
        }
        if (workersTxt.isNotBlank()) {
            val wFull = "Trabajadores: $workersTxt"
            drawWrappedText(canvas, wFull, MARGIN, y, CONTENT_WIDTH, 11f, metaPaint, maxLines = 3)
            y += ((wFull.length / 82).coerceIn(0, 2) + 1) * 11f + 4f
        }
        if (service.assignedMachinerySummary.isNotBlank()) {
            val mFull = "Maquinaria: ${service.assignedMachinerySummary}"
            drawWrappedText(canvas, mFull, MARGIN, y, CONTENT_WIDTH, 11f, metaPaint, maxLines = 2)
            y += ((mFull.length / 82).coerceIn(0, 1) + 1) * 11f + 4f
        }
        val introTxt = overrides?.introText?.takeIf { it.isNotBlank() }
        if (introTxt != null) {
            drawWrappedText(canvas, introTxt, MARGIN, y, CONTENT_WIDTH, 11f, textPaint(8.2f, colorSlate, bold = false), maxLines = 2)
            y += 24f
        }
        val dFull = "Alcance: ${service.serviceDescription}"
        drawWrappedText(canvas, dFull, MARGIN, y, CONTENT_WIDTH, 11f, metaPaint, maxLines = 3)
        y += ((dFull.length / 82).coerceIn(0, 2) + 1) * 11f + 8f

        // Table header
        val headerBg = Paint().apply { color = primaryColor }
        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 18f, headerBg)
        val hPaint = textPaint(7.5f, Color.WHITE, bold = true)
        canvas.drawText("ÍTEM / PRODUCTO Y MATERIAL", MARGIN + 4f, y + 12f, hPaint)
        canvas.drawText("DESPACHADO", MARGIN + 226f, y + 12f, hPaint)
        canvas.drawText("RETORNADO", MARGIN + 280f, y + 12f, hPaint)
        canvas.drawText("DESTINO", MARGIN + 332f, y + 12f, hPaint)
        canvas.drawText(if (showPrices) "SUBTOTAL" else "OBSERVACIÓN", MARGIN + 392f, y + 12f, hPaint)
        y += 22f

        val dispatched = service.parsedDispatchedItems()
        val returned = service.parsedReturnedItems()
        val rowPaint = textPaint(7.3f, Color.BLACK, bold = false)
        var totalCost = 0.0
        dispatched.take(26).forEach { d ->
            val r = returned.firstOrNull {
                (d.productId.isNotBlank() && it.productId == d.productId) ||
                    it.sku.equals(d.sku, ignoreCase = true)
            }
            val retQty = r?.quantity ?: 0.0
            val targetLbl = when (r?.effectiveReturnTarget()) {
                "SPECIAL_POOL", "RETORNABLE" -> "Retornable"
                "MAIN", "PRINCIPAL" -> "Principal"
                else -> if (d.isFromSpecialPool()) "Retornable" else "Principal"
            }
            val lineTotal = d.lineTotalUsd()
            totalCost += lineTotal
            val obsCol = if (showPrices) {
                "$${String.format(Locale.US, "%.2f", lineTotal)}"
            } else {
                r?.itemObservation.orEmpty().ifBlank { if (retQty + 0.01 < d.quantity) "Pendiente / Consumo" else "Conforme" }.take(28)
            }
            val itemLabel = if (overrides?.showCodes != false) "${d.sku} ${d.description}" else d.description.ifBlank { d.sku }
            canvas.drawText(itemLabel.take(40), MARGIN + 4f, y + 8f, rowPaint)
            canvas.drawText(String.format(Locale.US, "%.1f", d.quantity), MARGIN + 232f, y + 8f, rowPaint)
            canvas.drawText(String.format(Locale.US, "%.1f", retQty), MARGIN + 286f, y + 8f, rowPaint)
            canvas.drawText(targetLbl, MARGIN + 332f, y + 8f, rowPaint)
            canvas.drawText(obsCol, MARGIN + 392f, y + 8f, rowPaint)
            y += 14f
            if (!showPrices && !r?.itemObservation.isNullOrBlank()) {
                canvas.drawText("  └ Observación: ${r!!.itemObservation.take(90)}", MARGIN + 6f, y + 5f, textPaint(6.8f, Color.DKGRAY, false))
                y += 10f
            }
        }
        if (dispatched.isEmpty()) {
            canvas.drawText("Sin productos ni materiales registrados aún.", MARGIN + 4f, y + 8f, rowPaint)
            y += 14f
        }

        val effectiveMissingObs = overrides?.observations?.takeIf { it.isNotBlank() } ?: service.missingObservation
        if (effectiveMissingObs.isNotBlank()) {
            y += 8f
            val obsFull = "Observación general: $effectiveMissingObs"
            drawWrappedText(canvas, obsFull, MARGIN, y, CONTENT_WIDTH, 11f, textPaint(8f, Color.rgb(185, 28, 28), true), maxLines = 3)
            y += ((obsFull.length / 82).coerceIn(0, 2) + 1) * 11f
        }
        if (showPrices) {
            y += 12f
            val refBilled = if (service.billedAmountUsd > 0) service.billedAmountUsd else totalCost
            val bs = refBilled * bcvRate
            canvas.drawText(
                "Total Materiales: $${String.format(Locale.US, "%.2f", totalCost)} • Monto Referencial: $${String.format(Locale.US, "%.2f", refBilled)} (Bs. ${String.format(Locale.US, "%.2f", bs)})",
                MARGIN,
                y,
                boldPaint
            )
        }
        if (overrides?.showSignatures == true) {
            drawThreeSignatures(
                canvas = canvas,
                y = PAGE_HEIGHT - 88f,
                labels = applySignatureOverrides(
                    listOf(
                        "SUPERVISOR RESPONSABLE" to service.supervisorName,
                        "TRANSPORTADO POR" to "",
                        "RECIBIDO CONFORME (CLIENTE)" to service.clientName
                    ),
                    overrides
                ),
                primaryColor = primaryColor
            )
        }

        drawFooter(canvas, 1, customFooter ?: company.shortName, customFooter != null)
        doc.finishPage(page)
        return ByteArrayOutputStream().use { baos ->
            doc.writeTo(baos)
            doc.close()
            baos.toByteArray()
        }
    }

    fun sharePdf(context: Context, fileName: String, pdfBytes: ByteArray, subject: String) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val file = File(dir, safeName)
        file.writeBytes(pdfBytes)

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, subject).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun writeBytesToUri(context: Context, uri: Uri, bytes: ByteArray): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(bytes)
            out.flush()
        } ?: throw IllegalStateException("No se pudo abrir la ubicación para guardar el archivo.")
    }

    // --- Drawing Helpers ---

    private fun parseHexColorOr(hex: String?, fallback: Int): Int {
        val clean = hex?.trim().orEmpty()
        if (!Regex("^#[0-9A-Fa-f]{6}$").matches(clean)) return fallback
        return runCatching { Color.parseColor(clean) }.getOrDefault(fallback)
    }

    private fun applySignatureOverrides(
        defaults: List<Pair<String, String>>,
        overrides: PdfTextOverrides?
    ): List<Pair<String, String>> {
        if (overrides == null) return defaults
        val customTitles = listOf(overrides.signatureLeftLabel, overrides.signatureCenterLabel, overrides.signatureRightLabel)
        return defaults.mapIndexed { idx, (defTitle, person) ->
            val custom = customTitles.getOrNull(idx)?.trim().orEmpty()
            (if (custom.isNotBlank()) custom.uppercase(Locale.ROOT) else defTitle) to person
        }
    }

    private fun drawHeaderBanner(
        canvas: Canvas,
        company: Company,
        docTitle: String,
        docCode: String,
        statusLabel: String,
        dateText: String,
        context: Context? = null,
        qrPayload: String = "",
        overrides: PdfTextOverrides? = null
    ): Float {
        val brandPrimary = parseHexColorOr(overrides?.primaryColorHex, CompanyBrandHelper.brandColorInt(company))
        val brandSecondary = parseHexColorOr(overrides?.accentColorHex, CompanyBrandHelper.secondaryBrandColorInt(company))
        val fontMul = (overrides?.fontScale ?: 1.0f).coerceIn(0.8f, 1.25f)
        val logoScale = (overrides?.logoScale ?: 1.0f).coerceIn(0.6f, 1.4f)
        val logoPos = overrides?.logoPosition?.uppercase(Locale.ROOT) ?: "LEFT"

        // Executive white corporate letterhead with rounded corners & dual-tone brand accent stripe
        val cardBg = Paint().apply { color = Color.WHITE }
        val cardBorder = Paint().apply { color = colorBorder; style = Paint.Style.STROKE; strokeWidth = 0.9f }
        val headerHeight = 80f
        val outerRect = RectF(MARGIN, MARGIN, MARGIN + CONTENT_WIDTH, MARGIN + headerHeight)
        canvas.drawRoundRect(outerRect, 6f, 6f, cardBg)
        canvas.drawRoundRect(outerRect, 6f, 6f, cardBorder)

        // Top dual-tone corporate accent stripe
        val primaryBar = Paint().apply { color = brandPrimary }
        val secondaryBar = Paint().apply { color = brandSecondary }
        canvas.drawRect(MARGIN, MARGIN, MARGIN + CONTENT_WIDTH * 0.68f, MARGIN + 5f, primaryBar)
        canvas.drawRect(MARGIN + CONTENT_WIDTH * 0.68f, MARGIN, MARGIN + CONTENT_WIDTH, MARGIN + 5f, secondaryBar)

        // QR Verification Code (if provided) + Corporate Document Card
        val qrSize = 54f
        val qrBitmap = if (qrPayload.isNotBlank()) {
            QrCodeGenerator.generateBitmap(qrPayload, sizePx = 180, darkColor = brandPrimary)
        } else null
        val docBoxWidth = 176f
        val qrReserve = if (qrBitmap != null) qrSize + 8f else 0f
        val docBoxRight = MARGIN + CONTENT_WIDTH - 8f - qrReserve
        val docBoxLeft = docBoxRight - docBoxWidth

        // Logo placement honoring overrides.logoPosition & logoScale
        val logoSize = (56f * logoScale).coerceIn(36f, 64f)
        val logoTop = MARGIN + 8f + ((headerHeight - 14f) - logoSize) / 2f
        val logoRect = when (logoPos) {
            "RIGHT" -> RectF(docBoxLeft - logoSize - 8f, logoTop, docBoxLeft - 8f, logoTop + logoSize)
            "CENTER" -> {
                val availW = (docBoxLeft - MARGIN - 16f).coerceAtLeast(100f)
                val cx = MARGIN + 8f + availW / 2f
                RectF(cx - logoSize / 2f, logoTop, cx + logoSize / 2f, logoTop + logoSize)
            }
            else -> RectF(MARGIN + 10f, logoTop, MARGIN + 10f + logoSize, logoTop + logoSize)
        }
        val drawnLogo = CompanyBrandHelper.drawLogoOrInitialsInSquare(
            canvas = canvas,
            context = context,
            company = company,
            containerBox = logoRect,
            maxDimPx = 300
        )

        val docCardRect = RectF(docBoxLeft, MARGIN + 11f, docBoxRight, MARGIN + headerHeight - 8f)
        canvas.drawRoundRect(docCardRect, 5f, 5f, primaryBar)
        val rightX = docBoxRight - 8f
        val docPaint = textPaint(8.2f * fontMul, Color.parseColor("#E0F2FE"), bold = true).apply { textAlign = Paint.Align.RIGHT }
        val codePaint = textPaint(11.2f * fontMul, Color.WHITE, bold = true, mono = true).apply { textAlign = Paint.Align.RIGHT }
        val datePaint = textPaint(7.2f * fontMul, Color.parseColor("#F1F5F9"), bold = false).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText(docTitle.take(30), rightX, MARGIN + 26f, docPaint)
        canvas.drawText(docCode.take(18), rightX, MARGIN + 44f, codePaint)
        canvas.drawText("$statusLabel • $dateText".take(30), rightX, MARGIN + 60f, datePaint)

        if (qrBitmap != null) {
            val qrLeft = docBoxRight + 6f
            val qrTop = MARGIN + 14f
            canvas.drawBitmap(qrBitmap, null, RectF(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize), null)
        }

        // Company Legal Metadata positioned cleanly around logo
        val textStartX = if (logoPos == "LEFT") drawnLogo.right + 10f else MARGIN + 10f
        val textMaxW = when (logoPos) {
            "RIGHT" -> (logoRect.left - textStartX - 8f).coerceAtLeast(100f)
            "CENTER" -> (logoRect.left - textStartX - 6f).coerceAtLeast(110f)
            else -> (docBoxLeft - textStartX - 8f).coerceAtLeast(110f)
        }
        val companyPaint = textPaint(10.2f * fontMul, brandPrimary, bold = true)
        val subPaint = textPaint(7.6f * fontMul, colorSlate, bold = false)
        drawWrappedText(canvas, company.name, textStartX, MARGIN + 25f, textMaxW, 12f, companyPaint, maxLines = 2)
        canvas.drawText("RIF: ${company.rif}  •  ${company.warehouseName}".take(38), textStartX, MARGIN + 53f, subPaint)
        val headerNoteOrAddr = overrides?.headerNote?.takeIf { it.isNotBlank() } ?: company.fiscalAddress
        canvas.drawText(headerNoteOrAddr.take(44), textStartX, MARGIN + 65f, subPaint)

        return MARGIN + headerHeight + 10f
    }

    private fun drawMetadataTwoColumns(
        canvas: Canvas,
        startY: Float,
        leftTitle: String,
        leftLines: List<String>,
        rightTitle: String,
        rightLines: List<String>,
        primaryColor: Int = colorNavy,
        accentColor: Int = colorTeal
    ): Float {
        val boxHeight = 72f
        val half = (CONTENT_WIDTH - 10f) / 2f
        val bg = Paint().apply { color = colorLightBg }
        val border = Paint().apply { color = colorBorder; style = Paint.Style.STROKE; strokeWidth = 0.8f }
        val accent = Paint().apply { color = accentColor }

        val leftRect = RectF(MARGIN, startY, MARGIN + half, startY + boxHeight)
        canvas.drawRoundRect(leftRect, 5f, 5f, bg)
        canvas.drawRoundRect(leftRect, 5f, 5f, border)
        canvas.drawRect(MARGIN, startY + 4f, MARGIN + 2.8f, startY + boxHeight - 4f, accent)

        val rightLeft = MARGIN + half + 10f
        val rightRect = RectF(rightLeft, startY, rightLeft + half, startY + boxHeight)
        canvas.drawRoundRect(rightRect, 5f, 5f, bg)
        canvas.drawRoundRect(rightRect, 5f, 5f, border)
        canvas.drawRect(rightLeft, startY + 4f, rightLeft + 2.8f, startY + boxHeight - 4f, Paint().apply { color = primaryColor })

        val titlePaint = textPaint(8f, primaryColor, bold = true)
        val linePaint = textPaint(8f, Color.BLACK, bold = false)

        canvas.drawText(leftTitle, MARGIN + 9f, startY + 13f, titlePaint)
        leftLines.take(4).forEachIndexed { idx, txt ->
            canvas.drawText(txt.take(46), MARGIN + 9f, startY + 26f + idx * 12f, linePaint)
        }

        canvas.drawText(rightTitle, rightLeft + 9f, startY + 13f, titlePaint)
        rightLines.take(4).forEachIndexed { idx, txt ->
            canvas.drawText(txt.take(46), rightLeft + 9f, startY + 26f + idx * 12f, linePaint)
        }

        return startY + boxHeight + 10f
    }

    private fun drawTableHeader(
        canvas: Canvas,
        y: Float,
        headers: List<String>,
        colOffsets: FloatArray,
        primaryColor: Int = colorNavy
    ): Float {
        val headerBg = Paint().apply { color = primaryColor }
        canvas.drawRoundRect(RectF(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 21f), 4f, 4f, headerBg)
        val p = textPaint(8f, Color.WHITE, bold = true)
        headers.forEachIndexed { idx, title ->
            canvas.drawText(title, MARGIN + colOffsets[idx] + 4f, y + 14f, p)
        }
        return y + 21f
    }

    private fun drawThreeSignatures(
        canvas: Canvas,
        y: Float,
        labels: List<Pair<String, String>>,
        primaryColor: Int = colorNavy
    ) {
        val colWidth = (CONTENT_WIDTH - 24f) / 3f
        val linePaint = Paint().apply { color = colorSlate; strokeWidth = 0.9f }
        val titlePaint = textPaint(7.5f, primaryColor, bold = true).apply { textAlign = Paint.Align.CENTER }
        val namePaint = textPaint(8f, colorSlate, bold = false).apply { textAlign = Paint.Align.CENTER }

        labels.forEachIndexed { idx, (role, person) ->
            val left = MARGIN + idx * (colWidth + 12f)
            val center = left + colWidth / 2f
            canvas.drawLine(left + 6f, y, left + colWidth - 6f, y, linePaint)
            canvas.drawText(role, center, y + 12f, titlePaint)
            if (person.isNotBlank()) {
                canvas.drawText(person.take(26), center, y + 23f, namePaint)
            }
        }
    }

    private fun drawVoidWatermark(canvas: Canvas) {
        canvas.save()
        canvas.rotate(-32f, PAGE_WIDTH / 2f, PAGE_HEIGHT / 2f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(42, 198, 40, 40)
            textSize = 96f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("ANULADA", PAGE_WIDTH / 2f, PAGE_HEIGHT / 2f, paint)
        canvas.restore()
    }

    private fun drawFooter(canvas: Canvas, pageNum: Int, companyAlias: String, isCustomFooter: Boolean = false) {
        val p = textPaint(7.5f, colorSlate, bold = false)
        val text = if (isCustomFooter) companyAlias else "Generado por Kálpe • $companyAlias • Documento oficial sincronizado en la nube"
        canvas.drawText(
            text.take(96),
            MARGIN,
            PAGE_HEIGHT - 22f,
            p
        )
        val right = textPaint(7.5f, colorSlate, bold = false).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("Página $pageNum", MARGIN + CONTENT_WIDTH, PAGE_HEIGHT - 22f, right)
    }

    private fun drawRightAlignedRow(
        canvas: Canvas,
        leftX: Float,
        rightX: Float,
        y: Float,
        label: String,
        value: String,
        labelPaint: Paint,
        valuePaint: Paint
    ) {
        canvas.drawText(label, leftX, y, labelPaint)
        val rp = Paint(valuePaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText(value, rightX, y, rp)
    }

    private fun drawWrappedText(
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
        var currentY = startY
        var count = 0
        for (word in words) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (paint.measureText(candidate) <= maxWidth) {
                line = StringBuilder(candidate)
            } else {
                canvas.drawText(line.toString(), x, currentY, paint)
                currentY += lineHeight
                count++
                if (count >= maxLines) return
                line = StringBuilder(word)
            }
        }
        if (line.isNotEmpty() && count < maxLines) {
            canvas.drawText(line.toString(), x, currentY, paint)
        }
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
