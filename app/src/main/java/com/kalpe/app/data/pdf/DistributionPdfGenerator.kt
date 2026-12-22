package com.kalpe.app.data.pdf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.kalpe.app.data.distribution.ComodatoAsset
import com.kalpe.app.data.distribution.ContainerMovement
import com.kalpe.app.data.distribution.DispatchLoad
import com.kalpe.app.data.distribution.DistributionCalculator
import com.kalpe.app.data.distribution.ReturnableContainerAccount
import com.kalpe.app.data.distribution.SalesOrder
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.qr.QrCodeGenerator
import com.kalpe.app.ui.components.CompanyBrandHelper
import com.kalpe.app.ui.components.formatQty
import com.kalpe.app.ui.components.formatUsd
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DistributionPdfGenerator {

    private const val PAGE_WIDTH = 612
    private const val PAGE_HEIGHT = 792
    private const val MARGIN = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN

    private val colorSlate = Color.parseColor("#475569")
    private val colorLightBg = Color.parseColor("#F1F5F9")
    private val colorBorder = Color.parseColor("#CBD5E1")
    private val colorDanger = Color.parseColor("#B91C1C")
    private val colorGreen = Color.parseColor("#047857")

    fun buildConsolidatedLoadPickingPdf(
        company: Company,
        load: DispatchLoad,
        orders: List<SalesOrder>,
        context: Context? = null
    ): ByteArray {
        val doc = PdfDocument()
        val primary = CompanyBrandHelper.brandColorInt(company)
        val secondary = CompanyBrandHelper.secondaryBrandColorInt(company)
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas

        var y = drawBanner(
            canvas = canvas,
            company = company,
            title = "PICKING CONSOLIDADO DE CARGA DSD",
            code = load.loadCode,
            subtitle = "${load.vehicleName.ifBlank { "Vehículo" }} (${load.vehiclePlate}) • Chofer: ${load.driverName}",
            qrPayload = "KALPE|CARGA|${load.loadCode}|${load.vehiclePlate}|${load.driverName}",
            context = context,
            primary = primary,
            secondary = secondary
        )

        val infoPaint = textPaint(8.5f, Color.BLACK, bold = false)
        val labelPaint = textPaint(8.5f, primary, bold = true)
        canvas.drawText("Almacén Origen: ${load.sourceWarehouseName.ifBlank { company.warehouseName }} • Tipo: ${load.loadTypeEnum().label}", MARGIN, y + 12f, labelPaint)
        y += 15f
        canvas.drawText(
            "Peso Cargado: ${String.format(Locale.US, "%.1f", load.totalLoadedKg)} kg / Cap. Máx: ${String.format(Locale.US, "%.1f", load.maxCapacityKg)} kg • Pedidos: ${orders.size}",
            MARGIN, y + 12f, infoPaint
        )
        y += 18f

        y = drawTableHeader(
            canvas = canvas,
            y = y,
            headers = listOf("SKU", "PRODUCTO", "LOTE FEFO", "UOM", "CARGADO", "PESO KG", "PRECIO USD"),
            offsets = floatArrayOf(0f, 68f, 240f, 326f, 372f, 434f, 492f),
            primary = primary
        )

        val mono = textPaint(7.6f, primary, bold = true, mono = true)
        val body = textPaint(7.8f, Color.BLACK, bold = false)
        val num = textPaint(7.8f, Color.BLACK, bold = false, mono = true)
        val border = Paint().apply { color = colorBorder; strokeWidth = 0.6f }

        load.parsedItems().forEachIndexed { idx, item ->
            if (y > PAGE_HEIGHT - 90f) {
                drawFooter(canvas, pageNum, company.shortName)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                y = MARGIN + 10f
                y = drawTableHeader(
                    canvas = canvas,
                    y = y,
                    headers = listOf("SKU", "PRODUCTO", "LOTE FEFO", "UOM", "CARGADO", "PESO KG", "PRECIO USD"),
                    offsets = floatArrayOf(0f, 68f, 240f, 326f, 372f, 434f, 492f),
                    primary = primary
                )
            }
            if (idx % 2 == 1) {
                canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 18f, Paint().apply { color = colorLightBg })
            }
            val baseY = y + 12.5f
            canvas.drawText(item.productSku.take(10), MARGIN + 3f, baseY, mono)
            canvas.drawText(item.productName.take(28), MARGIN + 70f, baseY, body)
            canvas.drawText(item.batchCode.ifBlank { "GENERAL" }.take(13), MARGIN + 242f, baseY, mono)
            canvas.drawText(item.uom.take(6), MARGIN + 328f, baseY, body)
            canvas.drawText(formatQty(item.loadedQty), MARGIN + 374f, baseY, num)
            canvas.drawText(String.format(Locale.US, "%.1f", item.loadedQty * item.unitWeightKg), MARGIN + 436f, baseY, num)
            canvas.drawText(formatUsd(item.unitPriceUsd), MARGIN + 494f, baseY, num)
            canvas.drawLine(MARGIN, y + 18f, MARGIN + CONTENT_WIDTH, y + 18f, border)
            y += 18f
        }

        if (orders.isNotEmpty() && y < PAGE_HEIGHT - 120f) {
            y += 14f
            canvas.drawText("PARADAS / CLIENTES ASIGNADOS EN RUTA", MARGIN, y + 10f, labelPaint)
            y += 16f
            orders.forEachIndexed { i, ord ->
                if (y < PAGE_HEIGHT - 70f) {
                    canvas.drawText(
                        "${i + 1}. ${ord.orderCode} • ${ord.clientName} • ${ord.paymentType} • ${formatUsd(ord.totalUsd)}",
                        MARGIN + 4f, y + 10f, infoPaint
                    )
                    y += 14f
                }
            }
        }

        drawSignatureBlock(canvas, PAGE_HEIGHT - 76f, listOf("Despachado por Almacén", "Chofer / Unidad ${load.vehiclePlate}", "Vigilancia Garita"))
        drawFooter(canvas, pageNum, company.shortName)
        doc.finishPage(page)
        return ByteArrayOutputStream().use { doc.writeTo(it); doc.close(); it.toByteArray() }
    }

    fun buildDsdSettlementActaPdf(
        company: Company,
        load: DispatchLoad,
        orders: List<SalesOrder>,
        context: Context? = null
    ): ByteArray {
        val doc = PdfDocument()
        val primary = CompanyBrandHelper.brandColorInt(company)
        val secondary = CompanyBrandHelper.secondaryBrandColorInt(company)
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val canvas = page.canvas
        val items = load.parsedItems()
        val breakdown = DistributionCalculator.calculateSettlement(
            items = items,
            cashCollectedUsd = load.cashCollectedUsd,
            transferCollectedUsd = load.transferCollectedUsd,
            posCollectedUsd = load.posCollectedUsd,
            creditAssignedUsd = load.creditAssignedUsd
        )

        var y = drawBanner(
            canvas = canvas,
            company = company,
            title = "ACTA DE LIQUIDACIÓN DE RUTA DSD",
            code = load.loadCode,
            subtitle = "Chofer: ${load.driverName} (${load.vehiclePlate}) • Estado: ${load.statusEnum().label}",
            qrPayload = "KALPE|LIQ|${load.loadCode}|${load.settlementDate}|${formatUsd(breakdown.expectedBillableUsd)}",
            context = context,
            primary = primary,
            secondary = secondary
        )

        val labelPaint = textPaint(8.5f, primary, bold = true)
        val infoPaint = textPaint(8.5f, Color.BLACK, bold = false)
        canvas.drawText("Fecha Liquidación: ${load.settlementDate.ifBlank { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }} • Liquidado por: ${load.settledByName.ifBlank { "-" }}", MARGIN, y + 12f, labelPaint)
        y += 16f
        canvas.drawText(
            "Facturable Neto: ${formatUsd(breakdown.expectedBillableUsd)} • Recaudado + Crédito: ${formatUsd(breakdown.totalCollectedAndCreditUsd)} • Diferencia: ${formatUsd(load.differenceUsd)}",
            MARGIN, y + 12f, if (breakdown.balanced) textPaint(8.5f, colorGreen, bold = true) else textPaint(8.5f, colorDanger, bold = true)
        )
        y += 16f
        canvas.drawText(
            "Desglose: Efectivo ${formatUsd(load.cashCollectedUsd)} | Transf. ${formatUsd(load.transferCollectedUsd)} | POS ${formatUsd(load.posCollectedUsd)} | Crédito ${formatUsd(load.creditAssignedUsd)}",
            MARGIN, y + 12f, infoPaint
        )
        y += 20f

        y = drawTableHeader(
            canvas = canvas,
            y = y,
            headers = listOf("SKU / PRODUCTO", "CARGADO", "RET. BUENO", "DAÑADO", "ENTREGADO", "TOTAL USD"),
            offsets = floatArrayOf(0f, 224f, 286f, 354f, 412f, 480f),
            primary = primary
        )
        val body = textPaint(7.8f, Color.BLACK, bold = false)
        val num = textPaint(7.8f, Color.BLACK, bold = false, mono = true)
        val border = Paint().apply { color = colorBorder; strokeWidth = 0.6f }

        items.take(22).forEachIndexed { idx, item ->
            if (idx % 2 == 1) {
                canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 18f, Paint().apply { color = colorLightBg })
            }
            val sold = (item.loadedQty - item.returnedGoodQty - item.damagedQty).coerceAtLeast(0.0)
            val baseY = y + 12.5f
            canvas.drawText("${item.productSku.take(8)} ${item.productName}".take(34), MARGIN + 3f, baseY, body)
            canvas.drawText(formatQty(item.loadedQty), MARGIN + 226f, baseY, num)
            canvas.drawText(formatQty(item.returnedGoodQty), MARGIN + 288f, baseY, num)
            canvas.drawText(formatQty(item.damagedQty), MARGIN + 356f, baseY, num)
            canvas.drawText(formatQty(sold), MARGIN + 414f, baseY, num)
            canvas.drawText(formatUsd(sold * item.unitPriceUsd), MARGIN + 482f, baseY, num)
            canvas.drawLine(MARGIN, y + 18f, MARGIN + CONTENT_WIDTH, y + 18f, border)
            y += 18f
        }

        if (orders.isNotEmpty() && y < PAGE_HEIGHT - 130f) {
            y += 14f
            canvas.drawText("PEDIDOS LIQUIDADOS (${orders.size}): ${orders.joinToString(", ") { it.orderCode }}", MARGIN, y + 10f, infoPaint)
        }

        drawSignatureBlock(canvas, PAGE_HEIGHT - 76f, listOf("Chofer / Vendedor Ruta", "Caja / Tesorería", "Almacén Retornos"))
        drawFooter(canvas, 1, company.shortName)
        doc.finishPage(page)
        return ByteArrayOutputStream().use { doc.writeTo(it); doc.close(); it.toByteArray() }
    }

    fun buildReturnablesStatementPdf(
        company: Company,
        client: ClientSite,
        accounts: List<ReturnableContainerAccount>,
        movements: List<ContainerMovement>,
        comodatos: List<ComodatoAsset>,
        context: Context? = null
    ): ByteArray {
        val doc = PdfDocument()
        val primary = CompanyBrandHelper.brandColorInt(company)
        val secondary = CompanyBrandHelper.secondaryBrandColorInt(company)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val canvas = page.canvas

        var y = drawBanner(
            canvas = canvas,
            company = company,
            title = "ESTADO DE CUENTA: ENVASES Y COMODATOS",
            code = "ENV-${today.replace("-", "")}",
            subtitle = "Cliente: ${client.name} • RIF: ${client.rif.ifBlank { "-" }}",
            qrPayload = "KALPE|ENVASES|${client.id}|${client.name}|$today",
            context = context,
            primary = primary,
            secondary = secondary
        )

        val labelPaint = textPaint(8.8f, primary, bold = true)
        val body = textPaint(8f, Color.BLACK, bold = false)
        val num = textPaint(8f, Color.BLACK, bold = false, mono = true)
        val totalLiability = accounts.sumOf { it.depositLiabilityUsd() }
        canvas.drawText("Saldos Actuales de Envases Retornables (Responsabilidad Total: ${formatUsd(totalLiability)})", MARGIN, y + 12f, labelPaint)
        y += 18f

        y = drawTableHeader(
            canvas = canvas,
            y = y,
            headers = listOf("SKU ENVASE", "DESCRIPCIÓN", "SALDO CLIENTE", "DEPÓSITO UNIT.", "GARANTÍA USD"),
            offsets = floatArrayOf(0f, 92f, 300f, 392f, 474f),
            primary = primary
        )
        accounts.take(8).forEach { acc ->
            val baseY = y + 12.5f
            canvas.drawText(acc.containerSku.take(14), MARGIN + 3f, baseY, num)
            canvas.drawText(acc.containerName.take(32), MARGIN + 94f, baseY, body)
            canvas.drawText("${acc.balanceQty} und", MARGIN + 302f, baseY, num)
            canvas.drawText(formatUsd(acc.unitDepositUsd), MARGIN + 394f, baseY, num)
            canvas.drawText(formatUsd(acc.depositLiabilityUsd()), MARGIN + 476f, baseY, num)
            y += 18f
        }

        y += 14f
        canvas.drawText("Equipos Instalados en Comodato (${comodatos.size})", MARGIN, y + 10f, labelPaint)
        y += 16f
        comodatos.take(6).forEach { eq ->
            canvas.drawText(
                "• ${eq.assetCode} — ${eq.assetName} | Meta compra/mes: ${formatUsd(eq.minMonthlyPurchaseUsd)} | Estado: ${eq.statusEnum().label}",
                MARGIN + 4f, y + 10f, body
            )
            y += 14f
        }

        y += 10f
        canvas.drawText("Últimos Movimientos Inmutables de Envases (${movements.size})", MARGIN, y + 10f, labelPaint)
        y += 16f
        movements.take(10).forEach { m ->
            canvas.drawText(
                "• ${m.typeEnum().label} | ${m.containerSku} x ${m.quantity} | Ref: ${m.documentRef.ifBlank { "-" }} | ${m.actorName}",
                MARGIN + 4f, y + 10f, body
            )
            y += 13f
        }

        drawSignatureBlock(canvas, PAGE_HEIGHT - 76f, listOf("Empresa (${company.shortName})", "Cliente (${client.name.take(24)})"))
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
        var y = MARGIN
        val bannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primary }
        canvas.drawRoundRect(RectF(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 72f), 10f, 10f, bannerPaint)
        CompanyBrandHelper.drawLogoOrInitialsInSquare(
            canvas,
            context,
            company,
            RectF(MARGIN + 10f, y + 10f, MARGIN + 58f, y + 62f),
            maxDimPx = 220
        )
        val textX = MARGIN + 68f
        canvas.drawText(company.name.take(44), textX, y + 22f, textPaint(11f, Color.WHITE, bold = true))
        canvas.drawText("RIF: ${company.rif} • ${company.fiscalAddress.take(54)}", textX, y + 36f, textPaint(7.8f, Color.parseColor("#E2E8F0"), bold = false))
        canvas.drawText(title, textX, y + 52f, textPaint(9.5f, secondary, bold = true))
        canvas.drawText("$code • $subtitle".take(64), textX, y + 64f, textPaint(7.6f, Color.WHITE, bold = false))

        QrCodeGenerator.generateBitmap(qrPayload, sizePx = 160, darkColor = primary)?.let { qr ->
            canvas.drawBitmap(qr, null, RectF(MARGIN + CONTENT_WIDTH - 64f, y + 6f, MARGIN + CONTENT_WIDTH - 6f, y + 64f), Paint())
        }
        y += 84f
        return y
    }

    private fun drawTableHeader(
        canvas: Canvas,
        y: Float,
        headers: List<String>,
        offsets: FloatArray,
        primary: Int
    ): Float {
        canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 20f, Paint().apply { color = primary })
        val p = textPaint(7.6f, Color.WHITE, bold = true)
        headers.forEachIndexed { i, h ->
            canvas.drawText(h, MARGIN + offsets[i] + 3f, y + 13.5f, p)
        }
        return y + 20f
    }

    private fun drawSignatureBlock(canvas: Canvas, y: Float, labels: List<String>) {
        val linePaint = Paint().apply { color = colorSlate; strokeWidth = 0.8f }
        val textP = textPaint(7.5f, colorSlate, bold = true)
        val colW = CONTENT_WIDTH / labels.size.coerceAtLeast(1)
        labels.forEachIndexed { idx, lbl ->
            val x1 = MARGIN + idx * colW + 12f
            val x2 = MARGIN + (idx + 1) * colW - 12f
            canvas.drawLine(x1, y, x2, y, linePaint)
            canvas.drawText(lbl.take(30), x1, y + 12f, textP)
        }
    }

    private fun drawFooter(canvas: Canvas, pageNum: Int, companyShort: String) {
        val p = textPaint(7.2f, colorSlate, bold = false)
        canvas.drawText("$companyShort — Distribución DSD & Activos Kálpe • Página $pageNum", MARGIN, PAGE_HEIGHT - 16f, p)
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
