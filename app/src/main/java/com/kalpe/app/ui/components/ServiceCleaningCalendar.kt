package com.kalpe.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.PdfTextOverrides
import com.kalpe.app.data.model.ServiceCleaningPlan
import com.kalpe.app.data.network.BcvRateService
import com.kalpe.app.data.pdf.DepartmentPdfGenerator
import com.kalpe.app.ui.theme.AmberContainer
import com.kalpe.app.ui.theme.AmberTertiary
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import com.kalpe.app.ui.theme.kalpeColors
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale

enum class ServiceCalendarMode(val label: String) {
    MONTH("Mensual"),
    WEEK("Semanal"),
    LIST("Lista")
}

private val CAL_WEEKDAY_HEADERS = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")
private val CAL_MONTH_NAMES = listOf(
    "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
    "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
)

private fun formatIso(cal: Calendar): String = String.format(
    Locale.US,
    "%04d-%02d-%02d",
    cal.get(Calendar.YEAR),
    cal.get(Calendar.MONTH) + 1,
    cal.get(Calendar.DAY_OF_MONTH)
)

private fun parseIsoToCalendar(iso: String): Calendar {
    val parts = iso.split("-")
    val cal = Calendar.getInstance()
    val y = parts.getOrNull(0)?.toIntOrNull() ?: cal.get(Calendar.YEAR)
    val m = (parts.getOrNull(1)?.toIntOrNull() ?: (cal.get(Calendar.MONTH) + 1)) - 1
    val d = parts.getOrNull(2)?.toIntOrNull() ?: cal.get(Calendar.DAY_OF_MONTH)
    cal.set(y, m, d, 0, 0, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal
}

/** ISO weekday: 1=Mon ... 7=Sun */
private fun isoWeekdayOf(cal: Calendar): Int = when (cal.get(Calendar.DAY_OF_WEEK)) {
    Calendar.MONDAY -> 1
    Calendar.TUESDAY -> 2
    Calendar.WEDNESDAY -> 3
    Calendar.THURSDAY -> 4
    Calendar.FRIDAY -> 5
    Calendar.SATURDAY -> 6
    else -> 7
}

private fun parseAllowedWeekdays(daysOfWeek: String, frequency: String): Set<Int> {
    val raw = Normalizer.normalize(daysOfWeek, Normalizer.Form.NFD)
        .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        .uppercase(Locale.ROOT)
        .trim()
    if (raw.isBlank()) {
        return when (frequency.uppercase(Locale.ROOT)) {
            "SEMANAL" -> setOf(1)
            "PROFUNDA", "ESPECIAL" -> setOf(6)
            else -> setOf(1, 2, 3, 4, 5)
        }
    }
    if (raw.contains("TODOS") || raw.contains("DIARIO") || raw.contains("LUN-DOM") || raw.contains("LUN A DOM") || raw.contains("L-D")) {
        return setOf(1, 2, 3, 4, 5, 6, 7)
    }
    if (raw.contains("LUN-SAB") || raw.contains("LUN A SAB") || raw.contains("L-S")) {
        return setOf(1, 2, 3, 4, 5, 6)
    }
    if (raw.contains("LUN-VIE") || raw.contains("LUN A VIE") || raw.contains("L-V") || raw.contains("HABIL")) {
        return setOf(1, 2, 3, 4, 5)
    }
    if (raw.contains("FIN DE SEMANA") || raw.contains("SAB-DOM")) {
        return setOf(6, 7)
    }
    val out = mutableSetOf<Int>()
    if (raw.contains("LUN")) out.add(1)
    if (raw.contains("MAR")) out.add(2)
    if (raw.contains("MIE")) out.add(3)
    if (raw.contains("JUE")) out.add(4)
    if (raw.contains("VIE")) out.add(5)
    if (raw.contains("SAB")) out.add(6)
    if (raw.contains("DOM")) out.add(7)
    return if (out.isNotEmpty()) out else setOf(1, 2, 3, 4, 5)
}

fun servicePlanAppliesOnIsoDate(plan: ServiceCleaningPlan, isoDate: String): Boolean {
    val cal = parseIsoToCalendar(isoDate)
    val wd = isoWeekdayOf(cal)
    val dom = cal.get(Calendar.DAY_OF_MONTH)
    val freq = plan.frequency.ifBlank { "DIARIA" }.uppercase(Locale.ROOT)
    val allowed = parseAllowedWeekdays(plan.daysOfWeek, freq)
    if (wd !in allowed) return false
    return when (freq) {
        "INTERDIARIA" -> if (allowed.size <= 3) true else dom % 2 == 1
        "QUINCENAL" -> (dom in 1..7) || (dom in 15..21)
        "MENSUAL" -> dom <= 7
        "PROFUNDA", "ESPECIAL" -> (dom in 1..7) || (dom in 15..21)
        else -> true
    }
}

fun isServicePlanDoneForDate(plan: ServiceCleaningPlan, isoDate: String): Boolean {
    val st = plan.status.uppercase(Locale.ROOT)
    if (st != "CUMPLIDO" && st != "CUMPLIDA") return false
    if (plan.lastVerifiedDate.isBlank()) return true
    return plan.lastVerifiedDate == isoDate || plan.lastVerifiedDate >= isoDate
}

private fun mondayOfIsoWeek(isoDate: String): Calendar {
    val cal = parseIsoToCalendar(isoDate)
    val diff = isoWeekdayOf(cal) - 1
    cal.add(Calendar.DAY_OF_MONTH, -diff)
    return cal
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServiceCleaningCalendarPanel(
    plans: List<ServiceCleaningPlan>,
    company: Company?,
    mode: ServiceCalendarMode,
    onSelectMode: (ServiceCalendarMode) -> Unit,
    onMarkCompleted: (ServiceCleaningPlan, String) -> Unit,
    onEditPlan: (ServiceCleaningPlan) -> Unit,
    onDeletePlan: (String) -> Unit,
    onNotify: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val today = remember { BcvRateService.todayIso() }
    val todayCal = remember(today) { parseIsoToCalendar(today) }

    var calYear by remember { mutableIntStateOf(todayCal.get(Calendar.YEAR)) }
    var calMonth by remember { mutableIntStateOf(todayCal.get(Calendar.MONTH)) }
    var selectedDate by remember { mutableStateOf(today) }
    var weekStartIso by remember { mutableStateOf(formatIso(mondayOfIsoWeek(today))) }
    var showPdfPreview by remember { mutableStateOf(false) }

    val weekDates = remember(weekStartIso) {
        val mon = parseIsoToCalendar(weekStartIso)
        (0..6).map { offset ->
            val c = mon.clone() as Calendar
            c.add(Calendar.DAY_OF_MONTH, offset)
            formatIso(c)
        }
    }

    val monthCells = remember(calYear, calMonth) {
        val first = Calendar.getInstance().apply {
            set(calYear, calMonth, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val leading = isoWeekdayOf(first) - 1
        val maxDay = first.getActualMaximum(Calendar.DAY_OF_MONTH)
        val cells = mutableListOf<Pair<String?, Int?>>()
        repeat(leading) { cells.add(null to null) }
        for (day in 1..maxDay) {
            val iso = String.format(Locale.US, "%04d-%02d-%02d", calYear, calMonth + 1, day)
            cells.add(iso to day)
        }
        while (cells.size % 7 != 0) cells.add(null to null)
        cells
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // View Switcher + PDF Button
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            ServiceCalendarMode.entries.forEach { m ->
                FilterChip(
                    selected = mode == m,
                    onClick = { onSelectMode(m) },
                    leadingIcon = {
                        Icon(
                            imageVector = when (m) {
                                ServiceCalendarMode.MONTH -> Icons.Rounded.CalendarMonth
                                ServiceCalendarMode.WEEK -> Icons.Rounded.ViewWeek
                                ServiceCalendarMode.LIST -> Icons.Rounded.ViewList
                            },
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(m.label) },
                    modifier = Modifier.testTag("service_cleaning_mode_${m.name.lowercase(Locale.ROOT)}")
                )
            }
            OutlinedButton(
                onClick = { showPdfPreview = true },
                modifier = Modifier.testTag("service_cleaning_calendar_pdf_btn")
            ) {
                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (mode == ServiceCalendarMode.WEEK) "PDF Semanal" else "PDF Calendario")
            }
        }

        if (mode != ServiceCalendarMode.LIST) {
            // Period Navigator
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = {
                        if (mode == ServiceCalendarMode.MONTH) {
                            val c = Calendar.getInstance().apply { set(calYear, calMonth, 1); add(Calendar.MONTH, -1) }
                            calYear = c.get(Calendar.YEAR)
                            calMonth = c.get(Calendar.MONTH)
                        } else {
                            val c = parseIsoToCalendar(weekStartIso).apply { add(Calendar.DAY_OF_MONTH, -7) }
                            weekStartIso = formatIso(c)
                        }
                    }) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Anterior")
                    }

                    Text(
                        text = if (mode == ServiceCalendarMode.MONTH) {
                            "${CAL_MONTH_NAMES[calMonth]} $calYear"
                        } else {
                            "${weekDates.first()} → ${weekDates.last()}"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            selectedDate = today
                            calYear = todayCal.get(Calendar.YEAR)
                            calMonth = todayCal.get(Calendar.MONTH)
                            weekStartIso = formatIso(mondayOfIsoWeek(today))
                        }) {
                            Text("Hoy")
                        }
                        IconButton(onClick = {
                            if (mode == ServiceCalendarMode.MONTH) {
                                val c = Calendar.getInstance().apply { set(calYear, calMonth, 1); add(Calendar.MONTH, 1) }
                                calYear = c.get(Calendar.YEAR)
                                calMonth = c.get(Calendar.MONTH)
                            } else {
                                val c = parseIsoToCalendar(weekStartIso).apply { add(Calendar.DAY_OF_MONTH, 7) }
                                weekStartIso = formatIso(c)
                            }
                        }) {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "Siguiente")
                        }
                    }
                }
            }
        }

        if (mode == ServiceCalendarMode.MONTH) {
            // 7-Column Interactive Month Grid
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        CAL_WEEKDAY_HEADERS.forEach { header ->
                            Text(
                                text = header,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    monthCells.chunked(7).forEach { weekRow ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            weekRow.forEach { (iso, dayNum) ->
                                if (iso == null || dayNum == null) {
                                    Box(modifier = Modifier.weight(1f).height(48.dp))
                                } else {
                                    val dayPlans = plans.filter { servicePlanAppliesOnIsoDate(it, iso) }
                                    val done = dayPlans.count { isServicePlanDoneForDate(it, iso) }
                                    val hasObs = dayPlans.any { it.status.equals("OBSERVACION", ignoreCase = true) }
                                    val isSelected = iso == selectedDate
                                    val isToday = iso == today
                                    val badgeColor = when {
                                        dayPlans.isEmpty() -> null
                                        hasObs -> kalpeColors.danger
                                        done == dayPlans.size -> EmeraldSuccess
                                        else -> AmberTertiary
                                    }
                                    Surface(
                                        onClick = { selectedDate = iso },
                                        shape = RoundedCornerShape(10.dp),
                                        color = when {
                                            isSelected -> NavyContainer
                                            isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                        },
                                        border = BorderStroke(
                                            width = if (isSelected || isToday) 1.5.dp else 0.5.dp,
                                            color = if (isSelected) NavyPrimary else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(2.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = "$dayNum",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (isToday || isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                color = if (isSelected) NavyPrimary else MaterialTheme.colorScheme.onSurface
                                            )
                                            if (badgeColor != null) {
                                                Text(
                                                    text = "$done/${dayPlans.size}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = badgeColor,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Selected Day Task Cards
            val dayPlans = remember(plans, selectedDate) {
                plans.filter { servicePlanAppliesOnIsoDate(it, selectedDate) }
            }
            Text(
                text = "Rutinas programadas para el $selectedDate (${dayPlans.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (dayPlans.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Sin rutinas de limpieza programadas para esta fecha. Toca otro día en el calendario o agrega una tarea con +.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                dayPlans.forEach { plan ->
                    CalendarDayPlanCard(
                        plan = plan,
                        isoDate = selectedDate,
                        onMarkCompleted = { onMarkCompleted(plan, selectedDate) },
                        onEdit = { onEditPlan(plan) },
                        onDelete = { onDeletePlan(plan.id) }
                    )
                }
            }
        }

        if (mode == ServiceCalendarMode.WEEK) {
            // 7-Day Weekly Strip Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                weekDates.forEachIndexed { idx, iso ->
                    val count = plans.count { servicePlanAppliesOnIsoDate(it, iso) }
                    val isSelected = iso == selectedDate
                    Surface(
                        onClick = { selectedDate = iso },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) NavyContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (isSelected) NavyPrimary else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.weight(1f).height(52.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(2.dp)
                        ) {
                            Text(CAL_WEEKDAY_HEADERS[idx], style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text(iso.takeLast(2), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold)
                            if (count > 0) {
                                Text("$count", style = MaterialTheme.typography.labelSmall, color = EmeraldSuccess, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Show all 7 days of the week stacked cleanly
            weekDates.forEachIndexed { idx, iso ->
                val dayPlans = plans.filter { servicePlanAppliesOnIsoDate(it, iso) }
                val done = dayPlans.count { isServicePlanDoneForDate(it, iso) }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (iso == today) NavyPrimary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${CAL_WEEKDAY_HEADERS[idx]} $iso",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (iso == today) NavyPrimary else MaterialTheme.colorScheme.onSurface
                            )
                            StatusPill(
                                label = if (dayPlans.isEmpty()) "Libre" else "$done/${dayPlans.size} cumplidas",
                                containerColor = if (dayPlans.isEmpty()) MaterialTheme.colorScheme.surfaceVariant else if (done == dayPlans.size) EmeraldContainer else AmberContainer,
                                contentColor = if (dayPlans.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else if (done == dayPlans.size) EmeraldSuccess else AmberTertiary
                            )
                        }
                        dayPlans.forEach { plan ->
                            CalendarDayPlanCard(
                                plan = plan,
                                isoDate = iso,
                                onMarkCompleted = { onMarkCompleted(plan, iso) },
                                onEdit = { onEditPlan(plan) },
                                onDelete = { onDeletePlan(plan.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPdfPreview) {
        val periodDates = if (mode == ServiceCalendarMode.WEEK) {
            weekDates
        } else {
            monthCells.mapNotNull { it.first }
        }
        val periodLabel = if (mode == ServiceCalendarMode.WEEK) {
            "Semana ${weekDates.first()} al ${weekDates.last()}"
        } else {
            "${CAL_MONTH_NAMES[calMonth]} $calYear"
        }
        val docTitle = "Calendario Limpieza por Servicio — $periodLabel"
        val headers = listOf("Fecha", "Día", "Prog.", "Cumpl.", "Rutinas / Sedes / Operarios")
        val rows = periodDates.map { iso ->
            val dCal = parseIsoToCalendar(iso)
            val dayName = CAL_WEEKDAY_HEADERS[isoWeekdayOf(dCal) - 1]
            val dayPlans = plans.filter { servicePlanAppliesOnIsoDate(it, iso) }
            val done = dayPlans.count { isServicePlanDoneForDate(it, iso) }
            val detail = if (dayPlans.isEmpty()) {
                "Sin rutinas"
            } else {
                dayPlans.joinToString(" | ") { p ->
                    val ok = if (isServicePlanDoneForDate(p, iso)) "OK" else p.status.ifBlank { "PEND" }
                    "[$ok] ${p.clientName} (${p.effectiveArea()}): ${p.taskTitle}"
                }
            }
            listOf(iso, dayName, "${dayPlans.size}", "$done/${dayPlans.size}", detail)
        }
        PdfPreviewDialog(
            documentTitle = docTitle,
            fileName = "Calendario_Limpieza_${periodLabel.replace(" ", "_")}.pdf",
            shareSubject = docTitle,
            initialOverrides = PdfTextOverrides(
                title = docTitle,
                subtitle = "${company?.name ?: "Kálpe"} • ${plans.size} rutinas activas",
                headerNote = company?.pdfHeaderNote.orEmpty(),
                footerNote = company?.pdfFooterNote.orEmpty()
            ),
            buildPdf = { ov ->
                DepartmentPdfGenerator.buildGenericTablePdf(
                    title = ov?.title?.ifBlank { docTitle } ?: docTitle,
                    subtitle = ov?.subtitle?.ifBlank { "${plans.size} rutinas activas" } ?: "${plans.size} rutinas activas",
                    company = company,
                    headers = headers,
                    rows = rows,
                    context = context,
                    overrides = ov
                )
            },
            onNotify = onNotify,
            onDismiss = { showPdfPreview = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarDayPlanCard(
    plan: ServiceCleaningPlan,
    isoDate: String,
    onMarkCompleted: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isDone = isServicePlanDoneForDate(plan, isoDate)
    val (stBg, stFg) = when {
        isDone -> EmeraldContainer to EmeraldSuccess
        plan.status.equals("OBSERVACION", ignoreCase = true) -> kalpeColors.dangerContainer to kalpeColors.danger
        else -> AmberContainer to AmberTertiary
    }
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${plan.clientName} — ${plan.effectiveArea()}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(plan.taskTitle, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                }
                StatusPill(if (isDone) "CUMPLIDO" else plan.status.ifBlank { "PENDIENTE" }, stBg, stFg)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusPill(plan.frequency.ifBlank { "DIARIA" }, NavyContainer, NavyPrimary)
                StatusPill("Turno ${plan.shift.ifBlank { "MAÑANA" }}", CyanContainer, CyanSecondary)
                if (plan.effectiveOperators().isNotBlank()) {
                    StatusPill(plan.effectiveOperators(), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isDone) {
                    Button(onClick = onMarkCompleted) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cumplida")
                    }
                }
                OutlinedButton(onClick = onEdit) { Text("Editar") }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar plan de limpieza", tint = kalpeColors.danger)
                }
            }
        }
    }
}
