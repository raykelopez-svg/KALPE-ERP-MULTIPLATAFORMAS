package com.kalpe.app.data.pdf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.kalpe.app.data.model.ClientInvoice
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.MachineryTechnician
import com.kalpe.app.data.model.MaintenanceStatus
import com.kalpe.app.data.model.MaintenanceTask
import com.kalpe.app.data.model.PayrollRecord
import com.kalpe.app.data.model.PdfTextOverrides
import com.kalpe.app.data.model.SalesOpportunity
import com.kalpe.app.ui.components.CompanyBrandHelper
import com.kalpe.app.ui.components.formatBs
import com.kalpe.app.ui.components.formatUsd
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DepartmentPdfGenerator {

    private const val PORTRAIT_W = 612
    private const val PORTRAIT_H = 792
    private const val LANDSCAPE_W = 792
    private const val LANDSCAPE_H = 612
    private const val MARGIN = 32f

    private val colorNavy = Color.parseColor("#1B365D")
    private val colorTeal = Color.parseColor("#0D7A72")
    private val colorSlate = Color.parseColor("#475569")
    private val colorLightBg = Color.parseColor("#F1F5F9")
    private val colorBorder = Color.parseColor("#CBD5E1")
    private val colorGreen = Color.parseColor("#15803D")
    private val colorAmber = Color.parseColor("#B45309")
    private val colorDanger = Color.parseColor("#B91C1C")

    private fun paint(size: Float, color: Int, bold: Boolean = false, mono: Boolean = false): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = Typeface.create(
                if (mono) Typeface.MONOSPACE else Typeface.SANS_SERIF,
                if (bold) Typeface.BOLD else Typeface.NORMAL
            )
        }

    private fun parseHexColorOr(hex: String?, fallback: Int): Int {
        val clean = hex?.trim().orEmpty()
        if (!Regex("^#[0-9A-Fa-f]{6}$").matches(clean)) return fallback
        return runCatching { Color.parseColor(clean) }.getOrDefault(fallback)
    }

    /**
     * Generates a clean tabular PDF report (landscape if > 5 columns) for any catalog or EPP export.
     */
    fun buildGenericTablePdf(
        title: String,
        subtitle: String,
        company: Company?,
        headers: List<String>,
        rows: List<List<String>>,
        context: Context? = null,
        overrides: PdfTextOverrides? = null
    ): ByteArray {
        val landscape = headers.size >= 6
        val pageW = if (landscape) LANDSCAPE_W else PORTRAIT_W
        val pageH = if (landscape) LANDSCAPE_H else PORTRAIT_H
        val contentW = pageW - MARGIN * 2f

        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var canvas = page.canvas

        val effectiveTitle = overrides?.title?.takeIf { it.isNotBlank() } ?: title
        val effectiveSubtitle = overrides?.subtitle?.takeIf { it.isNotBlank() } ?: subtitle
        val effectiveFooter = overrides?.footerNote?.takeIf { it.isNotBlank() }
            ?: company?.pdfFooterNote?.takeIf { it.isNotBlank() }
            ?: "Documento generado por Kálpe"

        val primaryColor = parseHexColorOr(overrides?.primaryColorHex, CompanyBrandHelper.brandColorInt(company))
        val accentColor = parseHexColorOr(overrides?.accentColorHex, CompanyBrandHelper.secondaryBrandColorInt(company))
        val fontMul = (overrides?.fontScale ?: 1.0f).coerceIn(0.8f, 1.25f)
        val logoScale = (overrides?.logoScale ?: 1.0f).coerceIn(0.6f, 1.4f)
        val logoPos = overrides?.logoPosition?.uppercase(Locale.ROOT) ?: "LEFT"

        fun drawPageHeader(): Float {
            val bannerH = 56f
            canvas.drawRoundRect(RectF(MARGIN, MARGIN, pageW - MARGIN, MARGIN + bannerH), 6f, 6f, Paint().apply { color = primaryColor })
            canvas.drawRect(MARGIN, MARGIN + bannerH - 4f, pageW - MARGIN, MARGIN + bannerH, Paint().apply { color = accentColor })
            var textX = MARGIN + 10f
            if (company != null) {
                val lSize = (38f * logoScale).coerceIn(26f, 46f)
                val lTop = MARGIN + (bannerH - lSize) / 2f
                val lRect = when (logoPos) {
                    "RIGHT" -> RectF(pageW - MARGIN - lSize - 10f, lTop, pageW - MARGIN - 10f, lTop + lSize)
                    "CENTER" -> RectF(MARGIN + (contentW - lSize) / 2f, lTop, MARGIN + (contentW + lSize) / 2f, lTop + lSize)
                    else -> RectF(MARGIN + 8f, lTop, MARGIN + 8f + lSize, lTop + lSize)
                }
                val drawn = CompanyBrandHelper.drawLogoOrInitialsInSquare(
                    canvas = canvas,
                    context = context,
                    company = company,
                    containerBox = lRect,
                    maxDimPx = 180
                )
                if (logoPos == "LEFT") textX = drawn.right + 10f
            }
            canvas.drawText(effectiveTitle.take(62), textX, MARGIN + 24f, paint(12.5f * fontMul, Color.WHITE, bold = true))
            val subLine = buildString {
                if (company != null) append("${company.name} (${company.rif})  •  ")
                append(effectiveSubtitle)
            }
            canvas.drawText(subLine.take(94), textX, MARGIN + 41f, paint(8.2f * fontMul, Color.parseColor("#E2E8F0")))

            var y = MARGIN + bannerH + 10f
            val headerNote = overrides?.headerNote?.takeIf { it.isNotBlank() } ?: company?.pdfHeaderNote.orEmpty()
            if (headerNote.isNotBlank()) {
                canvas.drawText(headerNote.take(115), MARGIN, y + 6f, paint(8.2f * fontMul, colorSlate))
                y += 16f
            }
            val intro = overrides?.introText?.takeIf { it.isNotBlank() }
            if (!intro.isNullOrBlank()) {
                canvas.drawText(intro.take(115), MARGIN, y + 4f, paint(8.0f * fontMul, colorSlate))
                y += 14f
            }
            // Table header
            val colCount = headers.size.coerceAtLeast(1)
            val colW = contentW / colCount
            canvas.drawRoundRect(RectF(MARGIN, y, pageW - MARGIN, y + 21f), 4f, 4f, Paint().apply { color = primaryColor })
            headers.forEachIndexed { idx, h ->
                val maxChars = (colW / 5.2f).toInt().coerceAtLeast(8)
                canvas.drawText(h.take(maxChars), MARGIN + idx * colW + 4f, y + 14f, paint(7.8f * fontMul, Color.WHITE, bold = true))
            }
            return y + 21f
        }

        var y = drawPageHeader()
        val colCount = headers.size.coerceAtLeast(1)
        val colW = contentW / colCount
        val borderPaint = Paint().apply { color = colorBorder; strokeWidth = 0.5f }
        val rowH = (17.5f * fontMul).coerceIn(15f, 22f)
        val rowPaint = paint(7.5f * fontMul, Color.BLACK)

        rows.forEachIndexed { idx, row ->
            if (y > pageH - 58f) {
                canvas.drawText("$effectiveFooter  •  Página $pageNum", MARGIN, pageH - 18f, paint(7.5f, colorSlate))
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                canvas = page.canvas
                y = drawPageHeader()
            }
            if (idx % 2 == 1) {
                canvas.drawRect(MARGIN, y, pageW - MARGIN, y + rowH, Paint().apply { color = colorLightBg })
            }
            val maxChars = (colW / 4.7f).toInt().coerceAtLeast(8)
            for (c in 0 until colCount) {
                val cell = row.getOrNull(c).orEmpty().replace("\n", " ").trim().take(maxChars)
                canvas.drawText(cell, MARGIN + c * colW + 4f, y + rowH * 0.7f, rowPaint)
            }
            canvas.drawLine(MARGIN, y + rowH, pageW - MARGIN, y + rowH, borderPaint)
            y += rowH
        }

        if (!overrides?.observations.isNullOrBlank() && y < pageH - 54f) {
            y += 10f
            canvas.drawText("Observaciones: ${overrides!!.observations.take(120)}", MARGIN, y + 8f, paint(8f * fontMul, colorSlate))
            y += 16f
        }

        if (overrides?.showSignatures == true && y < pageH - 68f) {
            val sigY = maxOf(y + 24f, pageH - 52f)
            val leftSig = overrides.signatureLeftLabel.ifBlank { "ELABORADO / RESPONSABLE" }
            val rightSig = overrides.signatureRightLabel.ifBlank { "REVISADO / CONFORME" }
            val halfW = (contentW - 40f) / 2f
            canvas.drawLine(MARGIN + 10f, sigY, MARGIN + halfW, sigY, Paint().apply { color = primaryColor; strokeWidth = 0.8f })
            canvas.drawText(leftSig, MARGIN + 10f, sigY + 11f, paint(7.2f, primaryColor, bold = true))
            canvas.drawLine(MARGIN + halfW + 30f, sigY, pageW - MARGIN - 10f, sigY, Paint().apply { color = primaryColor; strokeWidth = 0.8f })
            canvas.drawText(rightSig, MARGIN + halfW + 30f, sigY + 11f, paint(7.2f, primaryColor, bold = true))
        }

        val stamp = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        canvas.drawText("$effectiveFooter  •  $stamp  •  Página $pageNum", MARGIN, pageH - 18f, paint(7.5f, colorSlate))
        doc.finishPage(page)

        return ByteArrayOutputStream().use { out ->
            doc.writeTo(out)
            doc.close()
            out.toByteArray()
        }
    }

    /**
     * Generates a faithful Landscape Presentation Calendar PDF matching 01_PRESENTACION_CRONOGRAMA:
     * Page 1 (842 x 595pt): Left 68% 6-column Lunes-Sábado calendar grouping visits by Client
     * (`CLIENTE · X/Y ✓/◷` + `▪ CODE ✓/◷`) + Right 30% `Tablero de Ejecución` sidebar with
     * `% Cumplimiento Global`, `Resultado de Revisiones`, `Carga por Técnico`, and Legend.
     * Page 2+: Wide legible detail table of all scheduled visits with zero text overlap.
     */
    fun buildMaintenanceCalendarPdf(
        company: Company,
        year: Int,
        month1To12: Int,
        tasks: List<MaintenanceTask>,
        context: Context? = null,
        overrides: PdfTextOverrides? = null,
        technicians: List<MachineryTechnician> = emptyList()
    ): ByteArray {
        val pageW = 842
        val pageH = 595
        val margin = 24f
        val contentW = pageW - margin * 2f

        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var canvas = page.canvas

        val monthNames = listOf(
            "ENERO", "FEBRERO", "MARZO", "ABRIL", "MAYO", "JUNIO",
            "JULIO", "AGOSTO", "SEPTIEMBRE", "OCTUBRE", "NOVIEMBRE", "DICIEMBRE"
        )
        val monthLabel = monthNames.getOrElse(month1To12 - 1) { "MES" }
        val prefix = String.format(Locale.US, "%04d-%02d-", year, month1To12)
        val monthTasks = tasks.filter { it.scheduledDate.startsWith(prefix) }.ifEmpty { tasks }
            .sortedWith(compareBy<MaintenanceTask> { it.scheduledDate }.thenBy { it.location }.thenBy { it.assetCode })

        val totalVisits = monthTasks.size
        val executedCount = monthTasks.count { it.statusEnum() == MaintenanceStatus.EJECUTADA }
        val pendingCount = monthTasks.count { it.statusEnum() == MaintenanceStatus.PENDIENTE }
        val reprogCount = monthTasks.count { it.statusEnum() == MaintenanceStatus.REPROGRAMADA }
        val failedCount = monthTasks.count { it.statusEnum() == MaintenanceStatus.NO_EJECUTADA }
        val compliancePct = if (totalVisits > 0) (executedCount * 100.0 / totalVisits) else 0.0

        // Deterministic color + B&W-distinct stroke/symbol styles per technician
        data class TechPrintBadge(
            val name: String,
            val symbol: String,
            val colorInt: Int,
            val fillTintInt: Int,
            val strokeStyleIdx: Int, // 0=solid, 1=dashed, 2=double-left, 3=dotted, 4=thick, 5=dash-dot
            val daysLabel: String
        )

        val techPalette = listOf(
            Color.parseColor("#1B365D") to Color.parseColor("#EFF6FF"),
            Color.parseColor("#0D7A72") to Color.parseColor("#ECFDF5"),
            Color.parseColor("#B45309") to Color.parseColor("#FFFBEB"),
            Color.parseColor("#6D28D9") to Color.parseColor("#F5F3FF"),
            Color.parseColor("#B91C1C") to Color.parseColor("#FEF2F2"),
            Color.parseColor("#047857") to Color.parseColor("#F0FDF4")
        )
        val techBadgeMap = linkedMapOf<String, TechPrintBadge>()
        val orderedTechNames = (
            technicians.map { it.fullName.trim() } +
                monthTasks.map { it.technicianName.trim().ifBlank { "Sin asignar" } }
            ).filter { it.isNotBlank() }.distinctBy { it.uppercase(Locale.ROOT) }

        orderedTechNames.forEachIndexed { idx, name ->
            val key = name.uppercase(Locale.ROOT)
            val profile = technicians.firstOrNull { it.fullName.trim().equals(name, ignoreCase = true) }
            val sym = profile?.printSymbol?.takeIf { it.isNotBlank() }
                ?: MachineryTechnician.PRINT_SYMBOLS[idx % MachineryTechnician.PRINT_SYMBOLS.size]
            val (fg, bg) = techPalette[idx % techPalette.size]
            val daysDesc = profile?.formattedWeekdays() ?: "Lun–Vie"
            techBadgeMap[key] = TechPrintBadge(
                name = name,
                symbol = sym,
                colorInt = fg,
                fillTintInt = bg,
                strokeStyleIdx = idx % 6,
                daysLabel = daysDesc
            )
        }

        fun badgeFor(techName: String): TechPrintBadge {
            val clean = techName.trim().ifBlank { "Sin asignar" }
            return techBadgeMap[clean.uppercase(Locale.ROOT)] ?: TechPrintBadge(
                name = clean,
                symbol = "●",
                colorInt = colorNavy,
                fillTintInt = colorLightBg,
                strokeStyleIdx = 0,
                daysLabel = "Lun–Vie"
            )
        }

        fun strokePaintFor(badge: TechPrintBadge): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = badge.colorInt
            style = Paint.Style.STROKE
            when (badge.strokeStyleIdx) {
                1 -> {
                    strokeWidth = 0.9f
                    pathEffect = DashPathEffect(floatArrayOf(3.5f, 2f), 0f)
                }
                2 -> {
                    strokeWidth = 1.2f
                }
                3 -> {
                    strokeWidth = 0.9f
                    pathEffect = DashPathEffect(floatArrayOf(1.4f, 1.8f), 0f)
                }
                4 -> {
                    strokeWidth = 1.45f
                }
                5 -> {
                    strokeWidth = 0.95f
                    pathEffect = DashPathEffect(floatArrayOf(5f, 2f, 1.4f, 2f), 0f)
                }
                else -> {
                    strokeWidth = 0.85f
                }
            }
        }

        fun drawBadgeFrame(rect: RectF, badge: TechPrintBadge) {
            canvas.drawRoundRect(rect, 2f, 2f, Paint().apply { color = badge.fillTintInt })
            canvas.drawRoundRect(rect, 2f, 2f, strokePaintFor(badge))
            if (badge.strokeStyleIdx == 2 || badge.strokeStyleIdx == 4) {
                canvas.drawRect(rect.left, rect.top, rect.left + 2.4f, rect.bottom, Paint().apply { color = badge.colorInt })
            }
        }

        val title = overrides?.title?.takeIf { it.isNotBlank() }
            ?: "CRONOGRAMA DE MANTENIMIENTO PREVENTIVO — $monthLabel $year"
        val subtitle = overrides?.subtitle?.takeIf { it.isNotBlank() }
            ?: "${company.name} (${company.rif})  •  ${company.warehouseName}  •  $totalVisits visitas"

        val brand = parseHexColorOr(overrides?.primaryColorHex, CompanyBrandHelper.brandColorInt(company))
        canvas.drawRect(margin, margin, pageW - margin, margin + 46f, Paint().apply { color = brand })
        val drawnLogo = CompanyBrandHelper.drawLogoOrInitialsInSquare(
            canvas = canvas,
            context = context,
            company = company,
            containerBox = RectF(margin + 8f, margin + 5f, margin + 44f, margin + 41f),
            maxDimPx = 180
        )
        val textX = drawnLogo.right + 10f
        canvas.drawText(title.take(72), textX, margin + 20f, paint(12.5f, Color.WHITE, bold = true))
        canvas.drawText(subtitle.take(108), textX, margin + 36f, paint(8.2f, Color.parseColor("#E2E8F0")))

        var topY = margin + 54f
        val intro = overrides?.introText?.takeIf { it.isNotBlank() } ?: company.pdfMachineryIntro
        if (intro.isNotBlank()) {
            canvas.drawText(intro.take(130), margin, topY + 6f, paint(7.6f, colorSlate))
            topY += 13f
        }

        // Split Layout: Left 68.5% = 7-Column Lunes..Domingo Calendar, Right 29.5% = Tablero de Ejecución + Leyenda B/N
        val gap = 12f
        val leftW = contentW * 0.685f
        val rightX = margin + leftW + gap
        val rightW = contentW - leftW - gap
        val gridBottomY = pageH - 28f

        val dayHeaders = listOf("LUNES", "MARTES", "MIÉRCOLES", "JUEVES", "VIERNES", "SÁBADO", "DOMINGO")
        val colW = leftW / 7f
        canvas.drawRect(margin, topY, margin + leftW, topY + 17f, Paint().apply { color = colorNavy })
        dayHeaders.forEachIndexed { idx, lbl ->
            canvas.drawText(lbl.take(8), margin + idx * colW + 4f, topY + 12f, paint(7.0f, Color.WHITE, bold = true))
        }
        val calGridTop = topY + 17f

        // Compute Monday-Sunday calendar matrix for the month
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1To12 - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val weekRows = mutableListOf<IntArray>()
        var currentWeek = IntArray(7) { 0 }
        var hasAnyInRow = false
        for (day in 1..daysInMonth) {
            cal.set(Calendar.DAY_OF_MONTH, day)
            val dow = cal.get(Calendar.DAY_OF_WEEK) // Sun=1, Mon=2 .. Sat=7
            val colIdx = if (dow == Calendar.SUNDAY) 6 else dow - Calendar.MONDAY // 0..6
            if (colIdx == 0 && hasAnyInRow) {
                weekRows += currentWeek
                currentWeek = IntArray(7) { 0 }
            }
            currentWeek[colIdx] = day
            hasAnyInRow = true
        }
        if (hasAnyInRow) weekRows += currentWeek
        val numWeeks = weekRows.size.coerceAtLeast(4)
        val rowH = (gridBottomY - calGridTop) / numWeeks

        val tasksByDay = monthTasks.groupBy { t ->
            if (t.scheduledDate.startsWith(prefix) && t.scheduledDate.length >= 10) {
                t.scheduledDate.substring(8, 10).toIntOrNull() ?: -1
            } else -1
        }

        val cellBorder = Paint().apply { color = colorBorder; style = Paint.Style.STROKE; strokeWidth = 0.65f }
        val weekendBg = Paint().apply { color = Color.parseColor("#F1F5F9") }
        val dayNumPaint = paint(8.0f, colorNavy, bold = true)
        val clientHeaderPaint = paint(5.9f, colorNavy, bold = true)

        weekRows.forEachIndexed { wIdx, weekDays ->
            for (cIdx in 0 until 7) {
                val left = margin + cIdx * colW
                val top = calGridTop + wIdx * rowH
                if (cIdx >= 5) canvas.drawRect(left, top, left + colW, top + rowH, weekendBg)
                canvas.drawRect(left, top, left + colW, top + rowH, cellBorder)

                val dayNum = weekDays[cIdx]
                if (dayNum in 1..daysInMonth) {
                    canvas.drawText(String.format(Locale.US, "%02d", dayNum), left + 3.5f, top + 10f, dayNumPaint)
                    val dayTasks = tasksByDay[dayNum].orEmpty()
                    if (dayTasks.isNotEmpty()) {
                        val bySite = dayTasks.groupBy { it.location.ifBlank { "SIN SEDE" } }
                        var curY = top + 18f
                        val maxY = top + rowH - 3f
                        for ((site, siteTasks) in bySite) {
                            if (curY > maxY) break
                            val done = siteTasks.count { it.statusEnum() == MaintenanceStatus.EJECUTADA }
                            val mark = if (done == siteTasks.size) "✓" else "◷"
                            val hdr = "${site.take(12)} $done/${siteTasks.size}$mark"
                            canvas.drawText(hdr, left + 3f, curY, clientHeaderPaint)
                            curY += 7.4f
                            for (task in siteTasks) {
                                if (curY + 8f > maxY) break
                                val badge = badgeFor(task.technicianName)
                                val statusSym = when (task.statusEnum()) {
                                    MaintenanceStatus.EJECUTADA -> "✓"
                                    MaintenanceStatus.REPROGRAMADA -> "↻"
                                    MaintenanceStatus.NO_EJECUTADA -> "✕"
                                    MaintenanceStatus.PENDIENTE -> "◷"
                                }
                                val chipRect = RectF(left + 3f, curY - 6.3f, left + colW - 3f, curY + 1.8f)
                                drawBadgeFrame(chipRect, badge)
                                val rowPaint = paint(5.5f, badge.colorInt, bold = true, mono = true)
                                val lineText = "${badge.symbol} ${task.assetCode.take(8)} $statusSym"
                                canvas.drawText(lineText, left + 6.5f, curY, rowPaint)
                                curY += 9.0f
                            }
                            curY += 1.5f
                        }
                    }
                }
            }
        }

        // Right Sidebar: TABLERO DE EJECUCIÓN + LEYENDA DE TÉCNICOS (Color y B/N)
        val panelBg = Paint().apply { color = Color.parseColor("#F8FAFC") }
        val panelStroke = Paint().apply { color = colorBorder; style = Paint.Style.STROKE; strokeWidth = 0.8f }
        canvas.drawRoundRect(rightX, topY, rightX + rightW, gridBottomY, 6f, 6f, panelBg)
        canvas.drawRoundRect(rightX, topY, rightX + rightW, gridBottomY, 6f, 6f, panelStroke)

        canvas.drawRect(rightX, topY, rightX + rightW, topY + 21f, Paint().apply { color = colorNavy })
        canvas.drawText("TABLERO DE EJECUCIÓN", rightX + 10f, topY + 14f, paint(8.4f, Color.WHITE, bold = true))

        var ry = topY + 34f
        canvas.drawText("Avance — $monthLabel $year", rightX + 10f, ry, paint(8.2f, colorSlate, bold = true))
        ry += 10f

        // % Cumplimiento box
        canvas.drawRoundRect(rightX + 8f, ry, rightX + rightW - 8f, ry + 48f, 6f, 6f, Paint().apply { color = Color.WHITE })
        canvas.drawRoundRect(rightX + 8f, ry, rightX + rightW - 8f, ry + 48f, 6f, 6f, panelStroke)
        canvas.drawText("CUMPLIMIENTO GLOBAL DEL MES", rightX + 14f, ry + 13f, paint(7.0f, colorSlate, bold = true))
        canvas.drawText(
            String.format(Locale.US, "%.1f%%", compliancePct),
            rightX + 14f,
            ry + 33f,
            paint(17f, if (compliancePct >= 75.0) colorGreen else colorTeal, bold = true, mono = true)
        )
        canvas.drawText("$executedCount de $totalVisits visitas ejecutadas", rightX + 14f, ry + 44f, paint(7.2f, colorSlate))
        ry += 58f

        // Resultado de Revisiones
        canvas.drawText("RESULTADO DE REVISIONES", rightX + 10f, ry, paint(7.6f, colorNavy, bold = true))
        ry += 11f
        val results = listOf(
            Triple("✓ Ejecutadas / Operativas", executedCount, colorGreen),
            Triple("◷ Pendientes por Ejecutar", pendingCount, colorTeal),
            Triple("↻ Reprogramadas", reprogCount, colorAmber),
            Triple("✕ No Ejecutadas / Fallo", failedCount, colorDanger)
        )
        results.forEach { (lbl, cnt, col) ->
            canvas.drawText(lbl, rightX + 12f, ry, paint(7.1f, col, bold = true))
            val cntPaint = paint(7.5f, col, bold = true, mono = true).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText(cnt.toString(), rightX + rightW - 12f, ry, cntPaint)
            ry += 11.5f
        }
        ry += 5f

        // Carga por Técnico (SÍMBOLO + TÉCNICO | PLAN | EJEC | %)
        canvas.drawText("CARGA POR TÉCNICO", rightX + 10f, ry, paint(7.6f, colorNavy, bold = true))
        ry += 7f
        canvas.drawRect(rightX + 8f, ry, rightX + rightW - 8f, ry + 14f, Paint().apply { color = colorNavy })
        canvas.drawText("SÍMB. / TÉCNICO", rightX + 12f, ry + 10f, paint(6.6f, Color.WHITE, bold = true))
        canvas.drawText("PLAN", rightX + rightW - 76f, ry + 10f, paint(6.6f, Color.WHITE, bold = true))
        canvas.drawText("EJEC", rightX + rightW - 48f, ry + 10f, paint(6.6f, Color.WHITE, bold = true))
        canvas.drawText("%", rightX + rightW - 21f, ry + 10f, paint(6.6f, Color.WHITE, bold = true))
        ry += 14f

        val byTech = monthTasks.groupBy { it.technicianName.ifBlank { "Sin asignar" } }
            .entries.sortedByDescending { it.value.size }
        byTech.take(6).forEachIndexed { idx, (tech, list) ->
            val badge = badgeFor(tech)
            val done = list.count { it.statusEnum() == MaintenanceStatus.EJECUTADA }
            val tPct = if (list.isNotEmpty()) (done * 100 / list.size) else 0
            if (idx % 2 == 1) {
                canvas.drawRect(rightX + 8f, ry, rightX + rightW - 8f, ry + 13f, Paint().apply { color = colorLightBg })
            }
            canvas.drawText("${badge.symbol} ${tech.take(16)}", rightX + 12f, ry + 9.5f, paint(6.8f, badge.colorInt, bold = true))
            canvas.drawText(list.size.toString(), rightX + rightW - 70f, ry + 9.5f, paint(6.8f, colorNavy, bold = true, mono = true))
            canvas.drawText(done.toString(), rightX + rightW - 42f, ry + 9.5f, paint(6.8f, colorGreen, bold = true, mono = true))
            canvas.drawText("$tPct%", rightX + rightW - 23f, ry + 9.5f, paint(6.8f, colorTeal, bold = true, mono = true))
            ry += 13f
        }
        ry += 7f

        // Leyenda de Técnicos (Apta Color y Blanco/Negro)
        val legendBadges = techBadgeMap.values.take(6)
        if (legendBadges.isNotEmpty() && ry + 34f < gridBottomY - 38f) {
            canvas.drawLine(rightX + 10f, ry - 2f, rightX + rightW - 10f, ry - 2f, cellBorder)
            canvas.drawText("LEYENDA DE TÉCNICOS (COLOR Y B/N)", rightX + 10f, ry + 8f, paint(7.1f, colorNavy, bold = true))
            ry += 13f
            legendBadges.forEach { badge ->
                if (ry + 12f < gridBottomY - 36f) {
                    val sampleRect = RectF(rightX + 10f, ry - 7.5f, rightX + 36f, ry + 2.5f)
                    drawBadgeFrame(sampleRect, badge)
                    canvas.drawText(badge.symbol, rightX + 19f, ry + 0.5f, paint(7.2f, badge.colorInt, bold = true))
                    canvas.drawText(
                        "${badge.name.take(15)} (${badge.daysLabel.take(14)})",
                        rightX + 41f,
                        ry + 0.2f,
                        paint(6.5f, Color.BLACK)
                    )
                    ry += 12.5f
                }
            }
        }

        // Clave de Ejecución at bottom of sidebar
        val keyY = (gridBottomY - 36f).coerceAtLeast(ry + 6f)
        if (keyY < gridBottomY - 14f) {
            canvas.drawLine(rightX + 10f, keyY - 5f, rightX + rightW - 10f, keyY - 5f, cellBorder)
            canvas.drawText("CLAVE: ✓ Ejecutada  ◷ Pendiente  ↻ Reprog.  ✕ No Ejec.", rightX + 10f, keyY + 5f, paint(6.4f, colorSlate, bold = true))
            canvas.drawText("Recuadros con trama/símbolo distinguen técnico en B/N.", rightX + 10f, keyY + 15f, paint(6.1f, colorSlate))
        }

        val footer = overrides?.footerNote?.takeIf { it.isNotBlank() }
            ?: company.pdfFooterNote.ifBlank { "${company.shortName} • Cronograma Visual de Mantenimiento" }
        canvas.drawText("$footer  •  Página $pageNum", margin, pageH - 12f, paint(7.2f, colorSlate))
        doc.finishPage(page)

        // Page 2+: Full Wide Landscape Detail Table of all visits (zero cramped text!)
        if (monthTasks.isNotEmpty()) {
            val detailHeaders = listOf("FECHA", "TURNO", "SEDE / CLIENTE", "CÓDIGO", "EQUIPO / DESCRIPCIÓN", "TÉCNICO", "ESTATUS", "OBSERVACIONES")
            val colX = floatArrayOf(0f, 64f, 108f, 242f, 326f, 502f, 616f, 686f)
            val colWidths = floatArrayOf(60f, 40f, 130f, 80f, 172f, 110f, 66f, contentW - 690f)

            fun startDetailPage(): Float {
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                canvas = page.canvas
                canvas.drawRect(margin, margin, pageW - margin, margin + 32f, Paint().apply { color = brand })
                canvas.drawText(
                    "DETALLE COMPLETO DE VISITAS — $monthLabel $year (${company.shortName})",
                    margin + 10f,
                    margin + 20f,
                    paint(10.5f, Color.WHITE, bold = true)
                )
                val hdrY = margin + 40f
                canvas.drawRect(margin, hdrY, pageW - margin, hdrY + 19f, Paint().apply { color = colorNavy })
                detailHeaders.forEachIndexed { idx, h ->
                    canvas.drawText(h, margin + colX[idx] + 4f, hdrY + 13f, paint(7.4f, Color.WHITE, bold = true))
                }
                return hdrY + 19f
            }

            var dy = startDetailPage()
            val monoP = paint(7.4f, colorNavy, bold = true, mono = true)
            val txtP = paint(7.3f, Color.BLACK)
            val borderP = Paint().apply { color = colorBorder; strokeWidth = 0.5f }
            val zebraP = Paint().apply { color = colorLightBg }

            monthTasks.forEachIndexed { idx, t ->
                if (dy > pageH - 42f) {
                    canvas.drawText("$footer  •  Página $pageNum", margin, pageH - 12f, paint(7.2f, colorSlate))
                    doc.finishPage(page)
                    dy = startDetailPage()
                }
                val rowHeight = 20f
                if (idx % 2 == 1) canvas.drawRect(margin, dy, pageW - margin, dy + rowHeight, zebraP)
                val st = t.statusEnum()
                val stCol = when (st) {
                    MaintenanceStatus.EJECUTADA -> colorGreen
                    MaintenanceStatus.PENDIENTE -> colorTeal
                    MaintenanceStatus.REPROGRAMADA -> colorAmber
                    MaintenanceStatus.NO_EJECUTADA -> colorDanger
                }
                val badge = badgeFor(t.technicianName)
                val turno = if (t.shift.contains("TARD", ignoreCase = true)) "PM" else "AM"
                canvas.drawText(t.scheduledDate.take(10), margin + colX[0] + 3f, dy + 13f, monoP)
                canvas.drawText("$turno/${t.frequency.take(1)}", margin + colX[1] + 3f, dy + 13f, txtP)
                canvas.drawText(fitText(t.location, txtP, colWidths[2]), margin + colX[2] + 3f, dy + 13f, txtP)
                canvas.drawText(t.assetCode.take(12), margin + colX[3] + 3f, dy + 13f, monoP)
                canvas.drawText(fitText(t.assetDescription, txtP, colWidths[4]), margin + colX[4] + 3f, dy + 13f, txtP)
                canvas.drawText(fitText("${badge.symbol} ${t.technicianName}", txtP, colWidths[5]), margin + colX[5] + 3f, dy + 13f, paint(7.3f, badge.colorInt, bold = true))
                canvas.drawText(st.label.take(11), margin + colX[6] + 3f, dy + 13f, paint(7.2f, stCol, bold = true))
                canvas.drawText(fitText(t.notes.ifBlank { "-" }, txtP, colWidths[7]), margin + colX[7] + 3f, dy + 13f, txtP)
                canvas.drawLine(margin, dy + rowHeight, pageW - margin, dy + rowHeight, borderP)
                dy += rowHeight
            }
            canvas.drawText("$footer  •  Página $pageNum", margin, pageH - 12f, paint(7.2f, colorSlate))
            doc.finishPage(page)
        }

        return ByteArrayOutputStream().use { out ->
            doc.writeTo(out)
            doc.close()
            out.toByteArray()
        }
    }

    private fun fitText(raw: String, p: Paint, maxW: Float): String {
        val clean = raw.replace("\n", " ").trim()
        if (p.measureText(clean) <= maxW) return clean
        val count = p.breakText(clean, true, (maxW - 8f).coerceAtLeast(16f), null)
        return if (count > 1) clean.take(count - 1) + "…" else clean.take(1)
    }

    /**
     * Generates a per-client Cleaning Schedule PDF (Cronograma de Limpieza por Estructura).
     */
    fun buildCleaningSchedulePdf(
        company: Company,
        clientLabel: String,
        items: List<com.kalpe.app.data.model.CleaningScheduleItem>,
        context: Context? = null,
        overrides: PdfTextOverrides? = null
    ): ByteArray {
        val headers = listOf("CLIENTE / SEDE", "ÁREA", "ACTIVIDAD DE LIMPIEZA", "FRECUENCIA", "DÍAS / TURNO", "OPERARIOS", "ESTADO")
        val rows = items.map { item ->
            listOf(
                item.clientName,
                item.areaName,
                item.taskDescription,
                item.frequencyEnum().label,
                "${item.dayOfWeek} (${item.shift})",
                item.assignedOperatorNames.ifBlank { item.leaderName.ifBlank { "Equipo asignado" } },
                item.statusEnum().label
            )
        }
        return buildGenericTablePdf(
            title = overrides?.title?.takeIf { it.isNotBlank() } ?: "CRONOGRAMA DE LIMPIEZA — $clientLabel",
            subtitle = overrides?.subtitle?.takeIf { it.isNotBlank() } ?: "${items.size} tareas programadas",
            company = company,
            headers = headers,
            rows = rows,
            context = context,
            overrides = overrides
        )
    }

    /**
     * Generates a formal Payroll Pay Slip PDF (Recibo de Pago) in USD & Bs (BCV).
     */
    fun buildPayrollReceiptPdf(
        company: Company,
        record: PayrollRecord,
        context: Context? = null,
        overrides: PdfTextOverrides? = null
    ): ByteArray {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PORTRAIT_W, PORTRAIT_H, 1).create())
        val canvas = page.canvas
        val contentW = PORTRAIT_W - MARGIN * 2f

        val title = overrides?.title?.takeIf { it.isNotBlank() } ?: "RECIBO DE PAGO DE NÓMINA"
        val primaryColor = parseHexColorOr(overrides?.primaryColorHex, CompanyBrandHelper.brandColorInt(company))
        val accentColor = parseHexColorOr(overrides?.accentColorHex, CompanyBrandHelper.secondaryBrandColorInt(company))
        val fontMul = (overrides?.fontScale ?: 1.0f).coerceIn(0.8f, 1.25f)
        val logoScale = (overrides?.logoScale ?: 1.0f).coerceIn(0.6f, 1.4f)
        val logoPos = overrides?.logoPosition?.uppercase(Locale.ROOT) ?: "LEFT"

        canvas.drawRect(MARGIN, MARGIN, PORTRAIT_W - MARGIN, MARGIN + 60f, Paint().apply { color = primaryColor })
        canvas.drawRect(MARGIN, MARGIN + 56f, PORTRAIT_W - MARGIN, MARGIN + 60f, Paint().apply { color = accentColor })
        val lSize = (42f * logoScale).coerceIn(28f, 48f)
        val lTop = MARGIN + (60f - lSize) / 2f
        val lRect = when (logoPos) {
            "RIGHT" -> RectF(PORTRAIT_W - MARGIN - lSize - 10f, lTop, PORTRAIT_W - MARGIN - 10f, lTop + lSize)
            "CENTER" -> RectF(MARGIN + (contentW - lSize) / 2f, lTop, MARGIN + (contentW + lSize) / 2f, lTop + lSize)
            else -> RectF(MARGIN + 10f, lTop, MARGIN + 10f + lSize, lTop + lSize)
        }
        val drawnLogo = CompanyBrandHelper.drawLogoOrInitialsInSquare(
            canvas = canvas,
            context = context,
            company = company,
            containerBox = lRect,
            maxDimPx = 180
        )
        val textX = if (logoPos == "LEFT") drawnLogo.right + 10f else MARGIN + 10f
        canvas.drawText(title.take(44), textX, MARGIN + 26f, paint(14f * fontMul, Color.WHITE, bold = true))
        val bannerSub = overrides?.subtitle?.takeIf { it.isNotBlank() } ?: "${company.name} • RIF: ${company.rif}"
        canvas.drawText(bannerSub, textX, MARGIN + 44f, paint(9f * fontMul, Color.parseColor("#E2E8F0")))

        var y = MARGIN + 82f
        canvas.drawText("Concepto / Tipo: ${record.reasonEnum().label}   •   PERÍODO: ${record.periodLabel}   •   ESTADO: ${record.statusEnum().label}", MARGIN, y, paint(9.5f * fontMul, primaryColor, bold = true))
        y += 20f
        canvas.drawRect(MARGIN, y, PORTRAIT_W - MARGIN, y + 66f, Paint().apply { color = colorLightBg })
        canvas.drawText("Trabajador: ${record.workerName}", MARGIN + 10f, y + 18f, paint(9.5f, Color.BLACK, bold = true))
        canvas.drawText("Cédula: ${record.workerCedula.ifBlank { "-" }}   •   Cargo: ${record.role.ifBlank { "-" }}", MARGIN + 10f, y + 36f, paint(9f, colorSlate))
        canvas.drawText("Centro: ${record.workCenter.ifBlank { "-" }} • Tasa BCV: Bs. ${String.format(Locale.US, "%.2f", record.bcvRate)} • Fines de Semana/Feriados: ${record.weekendDaysWorked}/${record.holidaysWorked} días", MARGIN + 10f, y + 54f, paint(8.6f, colorSlate))
        y += 84f

        val lines = buildList {
            add("Salario Base / Asignación" to formatUsd(record.baseSalaryUsd))
            if (record.cestaticketUsd > 0.0) add("Ticket de Alimentación (Cestaticket)" to "+ ${formatUsd(record.cestaticketUsd)}")
            if (record.bonusesUsd > 0.0) add("Bonificaciones Salariales / Primas" to "+ ${formatUsd(record.bonusesUsd)}")
            if (record.nonSalaryBonusesUsd > 0.0) add("Bonos No Salariales / Estímulo" to "+ ${formatUsd(record.nonSalaryBonusesUsd)}")
            if (record.weekendHolidayBonusUsd > 0.0) add("Recargo Fines de Semana y Feriados" to "+ ${formatUsd(record.weekendHolidayBonusUsd)}")
            if (record.vacationPayUsd > 0.0) add("Vacaciones y Bono Vacacional" to "+ ${formatUsd(record.vacationPayUsd)}")
            if (record.prestacionesUsd > 0.0) add("Prestaciones Sociales" to "+ ${formatUsd(record.prestacionesUsd)}")
            if (record.liquidationUsd > 0.0) add("Liquidación (${record.reasonEnum().label})" to "+ ${formatUsd(record.liquidationUsd)}")
            add("Deducciones / Retenciones / Préstamos" to "- ${formatUsd(record.deductionsUsd)}")
        }
        canvas.drawRect(MARGIN, y, PORTRAIT_W - MARGIN, y + 22f, Paint().apply { color = primaryColor })
        canvas.drawText("CONCEPTO", MARGIN + 10f, y + 15f, paint(9f, Color.WHITE, bold = true))
        canvas.drawText("MONTO USD", PORTRAIT_W - MARGIN - 90f, y + 15f, paint(9f, Color.WHITE, bold = true))
        y += 22f

        val border = Paint().apply { color = colorBorder; strokeWidth = 0.7f }
        lines.forEach { (label, value) ->
            canvas.drawText(label, MARGIN + 10f, y + 16f, paint(9.2f, Color.BLACK))
            canvas.drawText(value, PORTRAIT_W - MARGIN - 90f, y + 16f, paint(9.2f, Color.BLACK, bold = true, mono = true))
            canvas.drawLine(MARGIN, y + 23f, PORTRAIT_W - MARGIN, y + 23f, border)
            y += 23f
        }

        y += 14f
        canvas.drawRect(MARGIN, y, PORTRAIT_W - MARGIN, y + 54f, Paint().apply { color = colorLightBg })
        canvas.drawText("NETO A RECIBIR USD:", MARGIN + 12f, y + 22f, paint(11f, primaryColor, bold = true))
        canvas.drawText(formatUsd(record.netPayUsd), PORTRAIT_W - MARGIN - 110f, y + 22f, paint(12f, accentColor, bold = true, mono = true))
        canvas.drawText("Equivalente en Bolívares (BCV):", MARGIN + 12f, y + 42f, paint(9.5f, colorSlate))
        canvas.drawText(formatBs(record.netPayUsd, record.bcvRate), PORTRAIT_W - MARGIN - 130f, y + 42f, paint(10f, primaryColor, bold = true, mono = true))
        y += 72f

        if (record.paymentRef.isNotBlank()) {
            canvas.drawText("Referencia de Pago: ${record.paymentRef}", MARGIN, y, paint(9f, Color.BLACK, bold = true))
            y += 18f
        }
        val obs = overrides?.observations?.takeIf { it.isNotBlank() } ?: record.notes
        if (obs.isNotBlank()) {
            canvas.drawText("Observaciones: ${obs.take(100)}", MARGIN, y, paint(8.5f, colorSlate))
        }

        if (overrides?.showSignatures != false) {
            val sigY = PORTRAIT_H - 110f
            val leftSig = overrides?.signatureLeftLabel?.takeIf { it.isNotBlank() } ?: "FIRMA DEL TRABAJADOR"
            val rightSig = overrides?.signatureRightLabel?.takeIf { it.isNotBlank() } ?: "ADMINISTRACIÓN Y RECURSOS HUMANOS"
            canvas.drawLine(MARGIN + 20f, sigY, MARGIN + 220f, sigY, Paint().apply { color = primaryColor; strokeWidth = 1f })
            canvas.drawText(leftSig, MARGIN + 45f, sigY + 14f, paint(8.2f, colorSlate, bold = true))
            canvas.drawLine(PORTRAIT_W - MARGIN - 220f, sigY, PORTRAIT_W - MARGIN - 20f, sigY, Paint().apply { color = primaryColor; strokeWidth = 1f })
            canvas.drawText(rightSig, PORTRAIT_W - MARGIN - 210f, sigY + 14f, paint(8.2f, colorSlate, bold = true))
        }

        val footer = overrides?.footerNote?.takeIf { it.isNotBlank() } ?: company.pdfFooterNote.ifBlank { "Kálpe • Gestión de Nómina" }
        canvas.drawText("$footer • ${company.shortName}", MARGIN, PORTRAIT_H - 22f, paint(8f, colorSlate))
        doc.finishPage(page)

        return ByteArrayOutputStream().use { out ->
            doc.writeTo(out)
            doc.close()
            out.toByteArray()
        }
    }

    /**
     * Generates a formal Commercial Proposal / Bid PDF (Propuesta Comercial / Licitación).
     */
    fun buildSalesProposalPdf(
        company: Company,
        opportunity: SalesOpportunity,
        bcvRate: Double,
        context: Context? = null,
        overrides: PdfTextOverrides? = null
    ): ByteArray {
        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PORTRAIT_W, PORTRAIT_H, pageNum).create())
        var canvas = page.canvas

        val title = overrides?.title?.takeIf { it.isNotBlank() } ?: "PROPUESTA COMERCIAL Y DE SERVICIOS"
        val primaryColor = parseHexColorOr(overrides?.primaryColorHex, CompanyBrandHelper.brandColorInt(company))
        val accentColor = parseHexColorOr(overrides?.accentColorHex, CompanyBrandHelper.secondaryBrandColorInt(company))
        val fontMul = (overrides?.fontScale ?: 1.0f).coerceIn(0.8f, 1.25f)
        val logoScale = (overrides?.logoScale ?: 1.0f).coerceIn(0.6f, 1.4f)
        val logoPos = overrides?.logoPosition?.uppercase(Locale.ROOT) ?: "LEFT"
        val contentW = PORTRAIT_W - MARGIN * 2f

        canvas.drawRect(MARGIN, MARGIN, PORTRAIT_W - MARGIN, MARGIN + 64f, Paint().apply { color = primaryColor })
        canvas.drawRect(MARGIN, MARGIN + 60f, PORTRAIT_W - MARGIN, MARGIN + 64f, Paint().apply { color = accentColor })
        val lSize = (44f * logoScale).coerceIn(28f, 52f)
        val lTop = MARGIN + (60f - lSize) / 2f
        val lRect = when (logoPos) {
            "RIGHT" -> RectF(PORTRAIT_W - MARGIN - lSize - 10f, lTop, PORTRAIT_W - MARGIN - 10f, lTop + lSize)
            "CENTER" -> RectF(MARGIN + (contentW - lSize) / 2f, lTop, MARGIN + (contentW + lSize) / 2f, lTop + lSize)
            else -> RectF(MARGIN + 10f, lTop, MARGIN + 10f + lSize, lTop + lSize)
        }
        val drawnLogo = CompanyBrandHelper.drawLogoOrInitialsInSquare(
            canvas = canvas,
            context = context,
            company = company,
            containerBox = lRect,
            maxDimPx = 180
        )
        val textX = if (logoPos == "LEFT") drawnLogo.right + 10f else MARGIN + 10f
        canvas.drawText(title.take(44), textX, MARGIN + 26f, paint(14f * fontMul, Color.WHITE, bold = true))
        val bannerSub = overrides?.subtitle?.takeIf { it.isNotBlank() } ?: "${company.name} • RIF: ${company.rif} • Referencia: ${opportunity.proposalCode}"
        canvas.drawText(bannerSub, textX, MARGIN + 46f, paint(8.5f * fontMul, Color.parseColor("#E2E8F0")))

        var y = MARGIN + 84f
        canvas.drawText("CLIENTE: ${opportunity.clientName}", MARGIN, y, paint(11f, primaryColor, bold = true))
        y += 16f
        canvas.drawText("Atención: ${opportunity.contactName.ifBlank { "Gerencia de Contratación" }}  •  Teléfono: ${opportunity.contactPhone.ifBlank { "-" }}", MARGIN, y, paint(9f, colorSlate))
        y += 15f
        canvas.drawText("Modalidad: ${opportunity.typeEnum().label}  •  Etapa: ${opportunity.stageEnum().label}  •  Cierre estimado: ${opportunity.expectedCloseDate.ifBlank { "Por definir" }}", MARGIN, y, paint(9f, accentColor, bold = true))
        y += 20f

        val intro = overrides?.introText?.takeIf { it.isNotBlank() }
            ?: "Por medio de la presente sometemos a su distinguida consideración nuestra propuesta técnica y económica para el servicio solicitado:"
        canvas.drawText(intro.take(96), MARGIN, y, paint(8.8f, Color.BLACK))
        y += 18f

        canvas.drawRect(MARGIN, y, PORTRAIT_W - MARGIN, y + 82f, Paint().apply { color = colorLightBg })
        canvas.drawText("ALCANCE Y ESPECIFICACIONES DEL SERVICIO:", MARGIN + 10f, y + 16f, paint(8.8f, primaryColor, bold = true))
        val scope = opportunity.scopeDescription.ifBlank { "Servicio integral conforme a requerimientos técnicos del cliente." }
        val chunked = scope.chunked(84).take(4)
        var sy = y + 32f
        chunked.forEach { line ->
            canvas.drawText(line, MARGIN + 10f, sy, paint(8.4f, Color.BLACK))
            sy += 12f
        }
        y += 92f

        val quoteItems = opportunity.parsedItems()
        val borderPaint = Paint().apply { color = colorBorder; strokeWidth = 0.7f }
        if (quoteItems.isNotEmpty()) {
            fun drawItemsHeader() {
                canvas.drawRect(MARGIN, y, PORTRAIT_W - MARGIN, y + 20f, Paint().apply { color = primaryColor })
                canvas.drawText("DESCRIPCIÓN / ÍTEM", MARGIN + 6f, y + 14f, paint(7.8f, Color.WHITE, bold = true))
                canvas.drawText("MODALIDAD", MARGIN + 216f, y + 14f, paint(7.8f, Color.WHITE, bold = true))
                canvas.drawText("CANTIDAD", MARGIN + 272f, y + 14f, paint(7.8f, Color.WHITE, bold = true))
                canvas.drawText("UNITARIO", MARGIN + 332f, y + 14f, paint(7.8f, Color.WHITE, bold = true))
                canvas.drawText("DEPRECIACIÓN", MARGIN + 390f, y + 14f, paint(7.5f, Color.WHITE, bold = true))
                canvas.drawText("TOTAL", PORTRAIT_W - MARGIN - 54f, y + 14f, paint(7.8f, Color.WHITE, bold = true))
                y += 22f
            }

            drawItemsHeader()
            quoteItems.forEach { item ->
                if (y > PORTRAIT_H - 180f) {
                    doc.finishPage(page)
                    pageNum += 1
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PORTRAIT_W, PORTRAIT_H, pageNum).create())
                    canvas = page.canvas
                    y = MARGIN + 20f
                    canvas.drawText("Propuesta ${opportunity.proposalCode} (Continuación) — ${opportunity.clientName}", MARGIN, y, paint(9f, primaryColor, bold = true))
                    y += 14f
                    drawItemsHeader()
                }
                val modeShort = if (item.operationMode.equals("ALQUILER", ignoreCase = true)) "ALQUILER" else "VENTA"
                val cleanSku = if (item.isUncoded || item.sku.equals("SIN_CODIFICAR", ignoreCase = true)) "" else item.sku
                val descWithSpecs = buildString {
                    append(item.description.ifBlank { cleanSku.ifBlank { "Ítem" } })
                    if (item.specs.isNotBlank()) append(" (${item.specs.take(22)})")
                }.take(34)
                val qtyStr = "${String.format(Locale.US, "%.1f", item.quantity)} ${item.uom}".take(10)
                val marginFactor = if (opportunity.pricingMode == "AUTO_MARGIN" && opportunity.marginPercent > 0.0) {
                    1.0 + (opportunity.marginPercent / 100.0)
                } else 1.0
                val clientUnitUsd = when {
                    item.saleUnitUsd > 0.0 -> item.saleUnitUsd
                    item.unitCostUsd > 0.0 -> item.unitCostUsd * marginFactor
                    else -> 0.0
                }
                val clientLineTotalUsd = (clientUnitUsd * item.quantity) + item.rentalDepreciationUsd
                canvas.drawText(descWithSpecs, MARGIN + 6f, y + 13f, paint(8f, Color.BLACK))
                canvas.drawText(modeShort, MARGIN + 216f, y + 13f, paint(7.6f, colorSlate))
                canvas.drawText(qtyStr, MARGIN + 272f, y + 13f, paint(7.8f, Color.BLACK, mono = true))
                canvas.drawText(formatUsd(clientUnitUsd), MARGIN + 332f, y + 13f, paint(7.8f, Color.BLACK, mono = true))
                canvas.drawText(
                    if (item.rentalDepreciationUsd > 0.0) formatUsd(item.rentalDepreciationUsd) else "-",
                    MARGIN + 395f,
                    y + 13f,
                    paint(7.8f, if (item.rentalDepreciationUsd > 0.0) accentColor else colorSlate, mono = true)
                )
                canvas.drawText(
                    formatUsd(clientLineTotalUsd),
                    PORTRAIT_W - MARGIN - 58f,
                    y + 13f,
                    paint(8f, Color.BLACK, bold = true, mono = true)
                )
                canvas.drawLine(MARGIN, y + 18f, PORTRAIT_W - MARGIN, y + 18f, borderPaint)
                y += 19f
            }
            val marginFactor = if (opportunity.pricingMode == "AUTO_MARGIN" && opportunity.marginPercent > 0.0) {
                1.0 + (opportunity.marginPercent / 100.0)
            } else 1.0
            val materialSubtotal = quoteItems.sumOf { item ->
                val u = if (item.saleUnitUsd > 0.0) item.saleUnitUsd else item.unitCostUsd * marginFactor
                u * item.quantity
            }
            val depreciationTotal = quoteItems.sumOf { it.rentalDepreciationUsd }
            y += 6f
            canvas.drawText(
                "Subtotal Productos y Servicios: ${formatUsd(materialSubtotal)}   •   Depreciación Maquinaria Alquiler: ${formatUsd(depreciationTotal)}",
                MARGIN,
                y + 10f,
                paint(8.5f, primaryColor, bold = true)
            )
            y += 22f
        }

        if (y > PORTRAIT_H - 190f) {
            doc.finishPage(page)
            pageNum += 1
            page = doc.startPage(PdfDocument.PageInfo.Builder(PORTRAIT_W, PORTRAIT_H, pageNum).create())
            canvas = page.canvas
            y = MARGIN + 24f
        }

        canvas.drawRect(MARGIN, y, PORTRAIT_W - MARGIN, y + 66f, Paint().apply { color = colorLightBg })
        canvas.drawText("INVERSIÓN ESTIMADA (USD):", MARGIN + 12f, y + 22f, paint(10f, primaryColor, bold = true))
        canvas.drawText(formatUsd(opportunity.estimatedAmountUsd), PORTRAIT_W - MARGIN - 115f, y + 22f, paint(12f, accentColor, bold = true, mono = true))
        canvas.drawText("Equivalente Referencial en Bolívares (BCV ${String.format(Locale.US, "%.2f", bcvRate)}):", MARGIN + 12f, y + 40f, paint(8.5f, colorSlate))
        canvas.drawText(formatBs(opportunity.estimatedAmountUsd, bcvRate), PORTRAIT_W - MARGIN - 135f, y + 40f, paint(9.5f, primaryColor, bold = true, mono = true))
        if (opportunity.monthlyRecurringUsd > 0.0) {
            canvas.drawText("Canon Mensual Recurrente: ${formatUsd(opportunity.monthlyRecurringUsd)} por mes", MARGIN + 12f, y + 57f, paint(8.5f, accentColor, bold = true))
        }
        y += 80f

        val obs = overrides?.observations?.takeIf { it.isNotBlank() } ?: opportunity.notes
        if (obs.isNotBlank()) {
            canvas.drawText("Condiciones y Observaciones:", MARGIN, y, paint(9f, primaryColor, bold = true))
            y += 14f
            obs.chunked(86).take(4).forEach { line ->
                canvas.drawText(line, MARGIN, y, paint(8.5f, colorSlate))
                y += 13f
            }
        }

        if (overrides?.showSignatures != false) {
            val sigY = PORTRAIT_H - 95f
            val leftSig = overrides?.signatureLeftLabel?.takeIf { it.isNotBlank() } ?: "GERENCIA COMERCIAL — ${company.shortName}"
            val rightSig = overrides?.signatureRightLabel?.takeIf { it.isNotBlank() } ?: "APROBACIÓN DEL CLIENTE"
            canvas.drawLine(MARGIN + 20f, sigY, MARGIN + 230f, sigY, Paint().apply { color = primaryColor; strokeWidth = 1f })
            canvas.drawText(leftSig, MARGIN + 30f, sigY + 14f, paint(8.5f, colorSlate, bold = true))
            canvas.drawLine(PORTRAIT_W - MARGIN - 230f, sigY, PORTRAIT_W - MARGIN - 20f, sigY, Paint().apply { color = primaryColor; strokeWidth = 1f })
            canvas.drawText(rightSig, PORTRAIT_W - MARGIN - 185f, sigY + 14f, paint(8.5f, colorSlate, bold = true))
        }

        val footer = overrides?.footerNote?.takeIf { it.isNotBlank() } ?: company.pdfFooterNote.ifBlank { "${company.name} • Propuesta Comercial" }
        canvas.drawText(footer.take(100), MARGIN, PORTRAIT_H - 22f, paint(8f, colorSlate))
        doc.finishPage(page)

        return ByteArrayOutputStream().use { out ->
            doc.writeTo(out)
            doc.close()
            out.toByteArray()
        }
    }

    /**
     * Generates a formal Client Invoice PDF (Factura a Cliente - Administración).
     */
    fun buildClientInvoicePdf(
        company: Company,
        invoice: ClientInvoice,
        bcvRate: Double,
        context: Context? = null,
        overrides: PdfTextOverrides? = null
    ): ByteArray {
        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PORTRAIT_W, PORTRAIT_H, pageNum).create())
        var canvas = page.canvas

        val title = overrides?.title?.takeIf { it.isNotBlank() } ?: "FACTURA COMERCIAL — ${invoice.invoiceNumber}"
        val primaryColor = parseHexColorOr(overrides?.primaryColorHex, CompanyBrandHelper.brandColorInt(company))
        val accentColor = parseHexColorOr(overrides?.accentColorHex, CompanyBrandHelper.secondaryBrandColorInt(company))
        canvas.drawRect(MARGIN, MARGIN, PORTRAIT_W - MARGIN, MARGIN + 62f, Paint().apply { color = primaryColor })
        canvas.drawRect(MARGIN, MARGIN + 58f, PORTRAIT_W - MARGIN, MARGIN + 62f, Paint().apply { color = accentColor })
        val drawnLogo = CompanyBrandHelper.drawLogoOrInitialsInSquare(
            canvas = canvas,
            context = context,
            company = company,
            containerBox = RectF(MARGIN + 10f, MARGIN + 9f, MARGIN + 52f, MARGIN + 51f),
            maxDimPx = 180
        )
        val textX = drawnLogo.right + 10f
        canvas.drawText(title.take(46), textX, MARGIN + 26f, paint(13.5f, Color.WHITE, bold = true))
        val subBanner = overrides?.subtitle?.takeIf { it.isNotBlank() } ?: "${company.name} • RIF ${company.rif} • Control ${invoice.controlNumber}"
        canvas.drawText(subBanner, textX, MARGIN + 45f, paint(8.5f, Color.parseColor("#E2E8F0")))

        var y = MARGIN + 80f
        canvas.drawText("CLIENTE: ${invoice.clientName}", MARGIN, y, paint(11f, primaryColor, bold = true))
        y += 15f
        canvas.drawText(
            "RIF / Cédula: ${invoice.clientRif.ifBlank { "No indicado" }}   •   Emisión: ${invoice.issueDate}   •   Vence: ${invoice.dueDate}",
            MARGIN,
            y,
            paint(8.8f, colorSlate)
        )
        y += 14f
        val propTag = if (invoice.salesProposalCode.isNotBlank()) "Propuesta Ventas: ${invoice.salesProposalCode}   •   " else ""
        canvas.drawText(
            "${propTag}Estado: ${invoice.statusEnum().label}   •   Tasa BCV: Bs. ${String.format(Locale.US, "%.2f", bcvRate)}",
            MARGIN,
            y,
            paint(8.8f, accentColor, bold = true)
        )
        y += 20f

        val items = invoice.parsedItems()
        val borderPaint = Paint().apply { color = colorBorder; strokeWidth = 0.7f }
        if (items.isNotEmpty()) {
            fun drawHdr() {
                canvas.drawRect(MARGIN, y, PORTRAIT_W - MARGIN, y + 20f, Paint().apply { color = primaryColor })
                canvas.drawText("DESCRIPCIÓN", MARGIN + 6f, y + 14f, paint(7.8f, Color.WHITE, bold = true))
                canvas.drawText("CANTIDAD", MARGIN + 275f, y + 14f, paint(7.8f, Color.WHITE, bold = true))
                canvas.drawText("PRECIO", MARGIN + 345f, y + 14f, paint(7.8f, Color.WHITE, bold = true))
                canvas.drawText("DEPRECIACIÓN", MARGIN + 404f, y + 14f, paint(7.4f, Color.WHITE, bold = true))
                canvas.drawText("TOTAL", PORTRAIT_W - MARGIN - 54f, y + 14f, paint(7.8f, Color.WHITE, bold = true))
                y += 21f
            }
            drawHdr()
            items.forEach { item ->
                if (y > PORTRAIT_H - 190f) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PORTRAIT_W, PORTRAIT_H, pageNum).create())
                    canvas = page.canvas
                    y = MARGIN + 20f
                    drawHdr()
                }
                canvas.drawText(item.description.ifBlank { item.sku }.take(44), MARGIN + 6f, y + 13f, paint(8f, Color.BLACK))
                canvas.drawText("${String.format(Locale.US, "%.1f", item.quantity)} ${item.uom}".take(10), MARGIN + 275f, y + 13f, paint(8f, Color.BLACK, mono = true))
                canvas.drawText(formatUsd(item.unitCostUsd), MARGIN + 345f, y + 13f, paint(8f, Color.BLACK, mono = true))
                canvas.drawText(if (item.rentalDepreciationUsd > 0.0) formatUsd(item.rentalDepreciationUsd) else "-", MARGIN + 410f, y + 13f, paint(8f, colorSlate, mono = true))
                canvas.drawText(formatUsd(item.lineTotalWithDepreciationUsd()), PORTRAIT_W - MARGIN - 58f, y + 13f, paint(8f, Color.BLACK, bold = true, mono = true))
                canvas.drawLine(MARGIN, y + 18f, PORTRAIT_W - MARGIN, y + 18f, borderPaint)
                y += 19f
            }
            y += 12f
        }

        val effRate = invoice.bcvRate.takeIf { it > 0.0 } ?: bcvRate
        canvas.drawRect(MARGIN, y, PORTRAIT_W - MARGIN, y + 86f, Paint().apply { color = colorLightBg })
        canvas.drawText("Base Imponible (Subtotal):", MARGIN + 12f, y + 20f, paint(9f, colorSlate))
        canvas.drawText(formatUsd(invoice.subtotalUsd), PORTRAIT_W - MARGIN - 110f, y + 20f, paint(9.5f, primaryColor, bold = true, mono = true))
        canvas.drawText("IVA (${invoice.ivaPercent}%):", MARGIN + 12f, y + 38f, paint(9f, colorSlate))
        canvas.drawText(formatUsd(invoice.ivaUsd), PORTRAIT_W - MARGIN - 110f, y + 38f, paint(9.5f, primaryColor, bold = true, mono = true))
        canvas.drawText("TOTAL FACTURA USD:", MARGIN + 12f, y + 58f, paint(10.5f, primaryColor, bold = true))
        canvas.drawText(formatUsd(invoice.totalUsd), PORTRAIT_W - MARGIN - 110f, y + 58f, paint(11.5f, accentColor, bold = true, mono = true))
        canvas.drawText("Equivalente en Bolívares (BCV) • Saldo Pendiente: ${formatUsd(invoice.remainingUsd())}", MARGIN + 12f, y + 76f, paint(8.5f, colorSlate))
        canvas.drawText(formatBs(invoice.totalUsd, effRate), PORTRAIT_W - MARGIN - 135f, y + 76f, paint(9f, primaryColor, bold = true, mono = true))
        y += 102f

        val obs = overrides?.observations?.takeIf { it.isNotBlank() } ?: invoice.notes
        if (obs.isNotBlank()) {
            canvas.drawText("Observaciones: ${obs.take(100)}", MARGIN, y, paint(8.5f, colorSlate))
        }

        val footer = overrides?.footerNote?.takeIf { it.isNotBlank() } ?: company.pdfFooterNote.ifBlank { "${company.name} • Facturación Administración" }
        canvas.drawText(footer.take(100), MARGIN, PORTRAIT_H - 22f, paint(8f, colorSlate))
        doc.finishPage(page)

        return ByteArrayOutputStream().use { out ->
            doc.writeTo(out)
            doc.close()
            out.toByteArray()
        }
    }
}
