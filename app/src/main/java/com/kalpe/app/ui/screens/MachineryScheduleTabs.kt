package com.kalpe.app.ui.screens

import com.kalpe.app.ui.theme.kalpeColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.MachineryAsset
import com.kalpe.app.data.model.MachineryServiceConfig
import com.kalpe.app.data.model.MachineryStatus
import com.kalpe.app.data.model.MachineryTechnician
import com.kalpe.app.data.model.MaintenanceFrequency
import com.kalpe.app.data.model.MaintenanceStatus
import com.kalpe.app.data.model.MaintenanceTask
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.theme.AmberContainer
import com.kalpe.app.ui.theme.AmberTertiary
import com.kalpe.app.ui.theme.CrimsonContainer
import com.kalpe.app.ui.theme.CrimsonDanger
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import java.util.Calendar
import java.util.Locale

private val SPANISH_MONTHS = listOf(
    "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
    "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
)

/**
 * Executive Fleet Control Board (units by equipment category x Operativa / Por Reparar / Sin Reparación).
 */
@Composable
fun FleetCategoryControlBoard(assets: List<MachineryAsset>) {
    val grouped = assets
        .groupBy { it.category.ifBlank { "OTROS" } }
        .entries
        .sortedByDescending { entry -> entry.value.sumOf { it.quantity } }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Tablero de Control por Categoría / Servicio",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text("CATEGORÍA", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(2.2f))
                Text("OP.", style = MaterialTheme.typography.labelSmall, color = kalpeColors.success, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                Text("REP.", style = MaterialTheme.typography.labelSmall, color = kalpeColors.warning, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                Text("BAJA", style = MaterialTheme.typography.labelSmall, color = kalpeColors.danger, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                Text("TOT.", style = MaterialTheme.typography.labelSmall, color = kalpeColors.navy, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
            }
            HorizontalDivider()
            grouped.forEach { (cat, list) ->
                val op = list.filter { it.statusEnum() == MachineryStatus.OPERATIVA }.sumOf { it.quantity }.toInt()
                val rep = list.filter { it.statusEnum() == MachineryStatus.POR_REPARAR }.sumOf { it.quantity }.toInt()
                val baja = list.filter { it.statusEnum() == MachineryStatus.SIN_REPARACION }.sumOf { it.quantity }.toInt()
                val tot = op + rep + baja
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = cat,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(2.2f)
                    )
                    Text("$op", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = kalpeColors.success, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                    Text("$rep", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = if (rep > 0) AmberTertiary else MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                    Text("$baja", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = if (baja > 0) CrimsonDanger else MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                    Text("$tot", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                }
            }
        }
    }
}

/**
 * Interactive 7-column Monthly Visual Calendar Card for the Machinery Preventive Maintenance Schedule.
 */
@Composable
fun MaintenanceMonthlyCalendarCard(
    year: Int,
    month1To12: Int,
    tasks: List<MaintenanceTask>,
    selectedDay: Int?,
    technicians: List<MachineryTechnician> = emptyList(),
    onChangeMonth: (newYear: Int, newMonth: Int) -> Unit,
    onSelectDay: (Int?) -> Unit
) {
    val monthName = SPANISH_MONTHS.getOrElse(month1To12 - 1) { "Mes" }
    val prefix = remember(year, month1To12) { String.format(Locale.US, "%04d-%02d-", year, month1To12) }
    val tasksByDay = remember(tasks, prefix) {
        tasks.groupBy { t ->
            if (t.scheduledDate.startsWith(prefix) && t.scheduledDate.length >= 10) {
                t.scheduledDate.substring(8, 10).toIntOrNull() ?: -1
            } else -1
        }
    }
    val techSymbols = remember(technicians, tasks) {
        val map = mutableMapOf<String, String>()
        technicians.forEachIndexed { idx, t ->
            val key = t.fullName.trim().uppercase(Locale.ROOT)
            if (key.isNotBlank()) {
                map[key] = t.printSymbol.ifBlank {
                    MachineryTechnician.PRINT_SYMBOLS[idx % MachineryTechnician.PRINT_SYMBOLS.size]
                }
            }
        }
        var extraIdx = technicians.size
        tasks.map { it.technicianName.trim() }.filter { it.isNotBlank() }.distinct().forEach { name ->
            val key = name.uppercase(Locale.ROOT)
            if (key !in map) {
                map[key] = MachineryTechnician.PRINT_SYMBOLS[extraIdx % MachineryTechnician.PRINT_SYMBOLS.size]
                extraIdx++
            }
        }
        map
    }

    val (leadingEmpty, daysInMonth, weeks) = remember(year, month1To12) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1To12 - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val dim = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val dow = cal.get(Calendar.DAY_OF_WEEK) // Sun=1..Sat=7
        val lead = if (dow == Calendar.SUNDAY) 6 else dow - 2
        val wks = ((lead + dim + 6) / 7).coerceIn(4, 6)
        Triple(lead, dim, wks)
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth().testTag("machinery_monthly_calendar")) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Month Navigator Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        val (ny, nm) = if (month1To12 <= 1) (year - 1) to 12 else year to (month1To12 - 1)
                        onSelectDay(null)
                        onChangeMonth(ny, nm)
                    },
                    modifier = Modifier.testTag("calendar_prev_month")
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Mes anterior")
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$monthName $year",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val monthTotal = tasksByDay.filterKeys { it in 1..daysInMonth }.values.sumOf { it.size }
                    Text(
                        text = "$monthTotal visitas en este mes",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = {
                        val (ny, nm) = if (month1To12 >= 12) (year + 1) to 1 else year to (month1To12 + 1)
                        onSelectDay(null)
                        onChangeMonth(ny, nm)
                    },
                    modifier = Modifier.testTag("calendar_next_month")
                ) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Mes siguiente")
                }
            }

            // Weekday Header Row
            val dayHeaders = listOf("L", "M", "X", "J", "V", "S", "D")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                dayHeaders.forEach { d ->
                    Text(
                        text = d,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = kalpeColors.navy,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 7-Column Calendar Grid
            for (w in 0 until weeks) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (col in 0 until 7) {
                        val dayNum = w * 7 + col - leadingEmpty + 1
                        if (dayNum !in 1..daysInMonth) {
                            Spacer(modifier = Modifier.weight(1f).height(48.dp))
                        } else {
                            val dayTasks = tasksByDay[dayNum].orEmpty()
                            val isSelected = selectedDay == dayNum
                            val hasExecuted = dayTasks.any { it.statusEnum() == MaintenanceStatus.EJECUTADA }
                            val hasPending = dayTasks.any { it.statusEnum() == MaintenanceStatus.PENDIENTE }
                            val hasReprog = dayTasks.any { it.statusEnum() == MaintenanceStatus.REPROGRAMADA }
                            val hasFailed = dayTasks.any { it.statusEnum() == MaintenanceStatus.NO_EJECUTADA }

                            Surface(
                                onClick = { onSelectDay(if (isSelected) null else dayNum) },
                                shape = RoundedCornerShape(10.dp),
                                color = when {
                                    isSelected -> NavyContainer
                                    dayTasks.isNotEmpty() -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                    else -> MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 0.7.dp,
                                    color = if (isSelected) NavyPrimary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "$dayNum",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (dayTasks.isNotEmpty() || isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) NavyPrimary else MaterialTheme.colorScheme.onSurface
                                    )
                                    if (dayTasks.isNotEmpty()) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (hasExecuted) Box(Modifier.size(6.dp).clip(CircleShape).background(EmeraldSuccess))
                                            if (hasPending) Box(Modifier.size(6.dp).clip(CircleShape).background(CyanSecondary))
                                            if (hasReprog) Box(Modifier.size(6.dp).clip(CircleShape).background(AmberTertiary))
                                            if (hasFailed) Box(Modifier.size(6.dp).clip(CircleShape).background(CrimsonDanger))
                                        }
                                        val syms = dayTasks
                                            .mapNotNull { t -> techSymbols[t.technicianName.trim().uppercase(Locale.ROOT)] }
                                            .distinct()
                                            .take(3)
                                            .joinToString("")
                                        Text(
                                            text = if (syms.isNotBlank()) "${dayTasks.size} $syms" else "${dayTasks.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = kalpeColors.navy,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalendarLegendDot("Ejecutada", EmeraldSuccess)
                CalendarLegendDot("Pendiente", CyanSecondary)
                CalendarLegendDot("Reprog.", AmberTertiary)
                CalendarLegendDot("No Ejec.", CrimsonDanger)
            }
        }
    }
}

@Composable
private fun CalendarLegendDot(label: String, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Maintenance Compliance Dashboard & Technician Workload Board with both PDF Informe and PDF Calendario exports.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MaintenanceComplianceHeaderCard(
    periodLabel: String,
    tasks: List<MaintenanceTask>,
    selectedTech: String?,
    technicians: List<MachineryTechnician> = emptyList(),
    canClearMonth: Boolean = false,
    onSelectTech: (String?) -> Unit,
    onGenerateMonth: () -> Unit,
    onClearMonth: () -> Unit = {},
    onOpenSchedulePdfEditor: () -> Unit,
    onOpenCalendarPdfEditor: () -> Unit
) {
    val total = tasks.size
    val executed = tasks.count { it.statusEnum() == MaintenanceStatus.EJECUTADA }
    val pending = tasks.count { it.statusEnum() == MaintenanceStatus.PENDIENTE }
    val reprogOrNo = total - executed - pending
    val pct = if (total > 0) (executed.toFloat() / total.toFloat()) else 0f
    val pctText = String.format(Locale.US, "%.1f%%", pct * 100f)

    val byTech = tasks
        .groupBy { it.technicianName.ifBlank { "Sin asignar" } }
        .entries
        .sortedByDescending { it.value.size }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tablero de Cumplimiento • $periodLabel",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$executed ejecutadas • $pending pendientes • $reprogOrNo reprog./no ejec. de $total visitas",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    label = pctText,
                    containerColor = if (pct >= 0.75f) EmeraldContainer else if (pct >= 0.35f) AmberContainer else CyanContainer,
                    contentColor = if (pct >= 0.75f) EmeraldSuccess else if (pct >= 0.35f) AmberTertiary else CyanSecondary
                )
            }

            LinearProgressIndicator(
                progress = { pct.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp),
                color = kalpeColors.success,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            if (byTech.isNotEmpty()) {
                Text(
                    text = "Desempeño y Carga por Técnico (toca para filtrar)",
                    style = MaterialTheme.typography.labelMedium,
                    color = kalpeColors.navy,
                    fontWeight = FontWeight.SemiBold
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    byTech.forEach { (tech, list) ->
                        val done = list.count { it.statusEnum() == MaintenanceStatus.EJECUTADA }
                        val pend = list.count { it.statusEnum() == MaintenanceStatus.PENDIENTE }
                        val techPct = if (list.isNotEmpty()) done.toFloat() / list.size else 0f
                        val isSelected = selectedTech.equals(tech, ignoreCase = true)
                        Surface(
                            onClick = { onSelectTech(if (isSelected) null else tech) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) NavyContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = if (isSelected) BorderStroke(1.dp, NavyPrimary) else null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val prof = technicians.firstOrNull { it.fullName.equals(tech, ignoreCase = true) }
                                    val sym = prof?.printSymbol?.ifBlank { null } ?: "•"
                                    val daysHint = prof?.let { " (${it.formattedWeekdays()})" } ?: ""
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = sym,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = kalpeColors.navy
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "$tech$daysHint",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "$done/${list.size} (${(techPct * 100).toInt()}%) • $pend pend.",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { techPct.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(5.dp),
                                    color = if (techPct >= 0.5f) kalpeColors.success else kalpeColors.slate,
                                    trackColor = MaterialTheme.colorScheme.surface
                                )
                            }
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onGenerateMonth,
                    modifier = Modifier.testTag("generate_schedule_month_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Generar Mes")
                }
                FilledTonalButton(
                    onClick = onOpenSchedulePdfEditor,
                    enabled = tasks.isNotEmpty(),
                    modifier = Modifier.testTag("save_schedule_pdf_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("PDF Informe")
                }
                OutlinedButton(
                    onClick = onOpenCalendarPdfEditor,
                    enabled = tasks.isNotEmpty(),
                    modifier = Modifier.testTag("save_calendar_pdf_button")
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("PDF Calendario")
                }
                if (canClearMonth) {
                    OutlinedButton(
                        onClick = onClearMonth,
                        modifier = Modifier.testTag("clear_schedule_month_button")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = kalpeColors.danger)
                        Spacer(Modifier.width(6.dp))
                        Text("Borrar Mes", color = kalpeColors.danger)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MaintenanceTaskCardEnhanced(
    task: MaintenanceTask,
    availableTechnicians: List<String> = emptyList(),
    technicians: List<MachineryTechnician> = emptyList(),
    onQuickChangeTechnician: ((String) -> Unit)? = null,
    onEdit: () -> Unit,
    onMarkOutcome: (MaintenanceStatus) -> Unit
) {
    val st = task.statusEnum()
    var techMenuOpen by remember { mutableStateOf(false) }
    val (bg, fg) = when (st) {
        MaintenanceStatus.EJECUTADA -> kalpeColors.successContainer to kalpeColors.success
        MaintenanceStatus.PENDIENTE -> kalpeColors.warningContainer to kalpeColors.warning
        MaintenanceStatus.REPROGRAMADA -> kalpeColors.slateContainer to kalpeColors.slate
        MaintenanceStatus.NO_EJECUTADA -> kalpeColors.dangerContainer to kalpeColors.danger
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StatusPill(label = task.assetCode, containerColor = kalpeColors.navyContainer, contentColor = kalpeColors.navy)
                        StatusPill(label = "${task.frequencyEnum().label} • ${task.shiftEnum().label}", containerColor = kalpeColors.slateContainer, contentColor = kalpeColors.slate)
                    }
                    Text(
                        text = task.assetDescription,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        softWrap = true
                    )
                    val techSym = technicians.firstOrNull {
                        it.fullName.equals(task.technicianName.trim(), ignoreCase = true)
                    }?.printSymbol?.takeIf { it.isNotBlank() }?.let { "$it " } ?: ""
                    Text(
                        text = "${task.location} • Técnico: $techSym${task.technicianName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        softWrap = true
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    StatusPill(label = st.label, containerColor = bg, contentColor = fg)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = task.scheduledDate,
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (task.notes.isNotBlank()) {
                Text(
                    text = task.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    softWrap = true
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (st != MaintenanceStatus.EJECUTADA) {
                    FilledTonalButton(onClick = { onMarkOutcome(MaintenanceStatus.EJECUTADA) }) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ejecutar")
                    }
                }
                if (st == MaintenanceStatus.PENDIENTE) {
                    OutlinedButton(onClick = { onMarkOutcome(MaintenanceStatus.REPROGRAMADA) }) {
                        Icon(Icons.Rounded.EventRepeat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reprogramar")
                    }
                    OutlinedButton(onClick = { onMarkOutcome(MaintenanceStatus.NO_EJECUTADA) }) {
                        Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("No Ejecut.")
                    }
                }
                if (onQuickChangeTechnician != null && availableTechnicians.isNotEmpty()) {
                    Box {
                        OutlinedButton(onClick = { techMenuOpen = true }) {
                            Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Técnico")
                        }
                        DropdownMenu(expanded = techMenuOpen, onDismissRequest = { techMenuOpen = false }) {
                            availableTechnicians.forEach { techName ->
                                DropdownMenuItem(
                                    text = { Text(techName) },
                                    onClick = {
                                        techMenuOpen = false
                                        onQuickChangeTechnician(techName)
                                    }
                                )
                            }
                        }
                    }
                }
                OutlinedButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Editar")
                }
            }
        }
    }
}

/**
 * Site Schedule Configuration Card.
 */
@Composable
fun ServiceScheduleConfigCard(
    config: MachineryServiceConfig,
    operationalCount: Int,
    repairCount: Int,
    onToggleIncluded: (Boolean) -> Unit,
    onEdit: () -> Unit
) {
    val freqEnum = MaintenanceFrequency.fromCode(config.frequency)
    val visitsPerMonth = if (!config.included) 0 else if (freqEnum == MaintenanceFrequency.QUINCENAL) operationalCount * 2 else operationalCount

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = if (config.included) NavyPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = config.location,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            softWrap = true
                        )
                        Text(
                            text = "$operationalCount operativas • $repairCount por reparar • $visitsPerMonth visitas/mes",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            softWrap = true
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = config.included,
                    onCheckedChange = onToggleIncluded
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (config.included) {
                        val v1Desc = "V1: Día ${config.dayV1} (${config.shiftV1}) • ${config.techV1.ifBlank { "Sin asignar" }}"
                        Text(v1Desc, style = MaterialTheme.typography.labelMedium, color = kalpeColors.navy, softWrap = true)
                        if (freqEnum == MaintenanceFrequency.QUINCENAL) {
                            val v2Desc = "V2: Día ${config.dayV2} (${config.shiftV2.ifBlank { config.shiftV1 }}) • ${config.techV2.ifBlank { config.techV1 }}"
                            Text(v2Desc, style = MaterialTheme.typography.labelSmall, color = kalpeColors.slate, softWrap = true)
                        }
                    } else {
                        Text(
                            text = "Excluido del cronograma preventivo",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(
                        label = if (config.included) freqEnum.label else "Excluido",
                        containerColor = if (config.included) EmeraldContainer else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (config.included) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Configurar sede ${config.location}", tint = kalpeColors.navy)
                    }
                }
            }
        }
    }
}
