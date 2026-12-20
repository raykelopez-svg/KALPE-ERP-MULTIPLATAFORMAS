package com.kalpe.app.ui.screens

import com.kalpe.app.ui.theme.kalpeColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.CleaningActivityType
import com.kalpe.app.data.model.CleaningFrequency
import com.kalpe.app.data.model.CleaningScheduleItem
import com.kalpe.app.data.model.CleaningTaskStatus
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.LeaderVisitTransportMode
import com.kalpe.app.data.model.TransportTrip
import com.kalpe.app.data.model.TransportTripStatus
import com.kalpe.app.data.model.Worker
import com.kalpe.app.data.model.WorkerLoan
import com.kalpe.app.data.util.OperationsScheduleEngine
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.ui.theme.AmberContainer
import com.kalpe.app.ui.theme.AmberTertiary
import com.kalpe.app.ui.theme.CrimsonDanger
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import java.util.Calendar
import java.util.Locale

private val CLEANING_MONTHS = listOf(
    "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
    "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
)

fun cleaningItemMatchesDate(
    item: CleaningScheduleItem,
    year: Int,
    month1To12: Int,
    dayNum: Int,
    dayOfWeekCalendar: Int
): Boolean {
    val monthPrefix = String.format(Locale.US, "%04d-%02d-", year, month1To12)
    if (item.scheduledVisitDate.isNotBlank()) {
        val exactDay = String.format(Locale.US, "%04d-%02d-%02d", year, month1To12, dayNum)
        if (item.scheduledVisitDate.startsWith(monthPrefix)) {
            return item.scheduledVisitDate.startsWith(exactDay)
        }
        if (Regex("^\\d{4}-\\d{2}-\\d{2}.*").matches(item.scheduledVisitDate)) {
            return false
        }
    }
    val isoDow = when (dayOfWeekCalendar) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        Calendar.SUNDAY -> 7
        else -> 1
    }
    val isWeekend = isoDow == 6 || isoDow == 7
    if (isWeekend && !item.workWeekends) return false
    val allowedDays = item.selectedWeekdays.filter { it in 1..7 }
    if (allowedDays.isNotEmpty() && isoDow !in allowedDays && item.frequencyEnum() != CleaningFrequency.DIARIA) {
        return false
    }
    return when (item.frequencyEnum()) {
        CleaningFrequency.DIARIA -> true
        CleaningFrequency.INTERDIARIA ->
            if (allowedDays.isNotEmpty()) (dayNum % 2 == 1) else (isoDow == 1 || isoDow == 3 || isoDow == 5 || (item.workWeekends && isoDow == 6))
        CleaningFrequency.SEMANAL -> if (allowedDays.isNotEmpty()) isoDow in allowedDays else isoDow == 1
        CleaningFrequency.QUINCENAL -> dayNum == 5 || dayNum == 20
        CleaningFrequency.MENSUAL, CleaningFrequency.PROFUNDA -> dayNum == 10
    }
}

@Composable
fun CleaningMonthlyCalendarCard(
    year: Int,
    month1To12: Int,
    itemsList: List<CleaningScheduleItem>,
    selectedDay: Int?,
    onChangeMonth: (newYear: Int, newMonth: Int) -> Unit,
    onSelectDay: (Int?) -> Unit
) {
    val monthName = CLEANING_MONTHS.getOrElse(month1To12 - 1) { "Mes" }
    val (leadingEmpty, daysInMonth, weeks) = remember(year, month1To12) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1To12 - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val dim = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val lead = if (dow == Calendar.SUNDAY) 6 else dow - 2
        val wks = ((lead + dim + 6) / 7).coerceIn(4, 6)
        Triple(lead, dim, wks)
    }

    val itemsByDay = remember(itemsList, year, month1To12, daysInMonth) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1To12 - 1)
        }
        (1..daysInMonth).associateWith { d ->
            cal.set(Calendar.DAY_OF_MONTH, d)
            val dow = cal.get(Calendar.DAY_OF_WEEK)
            itemsList.filter { cleaningItemMatchesDate(it, year, month1To12, d, dow) }
        }
    }

    val scheduledVisitsThisMonth = remember(itemsList, year, month1To12) {
        val prefix = String.format(Locale.US, "%04d-%02d-", year, month1To12)
        itemsList.count { it.scheduledVisitDate.startsWith(prefix) }
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth().testTag("cleaning_monthly_calendar")) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                    modifier = Modifier.testTag("cleaning_calendar_prev_month")
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Mes anterior")
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$monthName $year",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$scheduledVisitsThisMonth visitas mensuales programadas",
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
                    modifier = Modifier.testTag("cleaning_calendar_next_month")
                ) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Mes siguiente")
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("L", "M", "X", "J", "V", "S", "D").forEach { d ->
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

            for (w in 0 until weeks) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (col in 0 until 7) {
                        val dayNum = w * 7 + col - leadingEmpty + 1
                        if (dayNum !in 1..daysInMonth) {
                            Spacer(modifier = Modifier.weight(1f).height(48.dp))
                        } else {
                            val dayTasks = itemsByDay[dayNum].orEmpty()
                            val isSelected = selectedDay == dayNum
                            val hasDone = dayTasks.any { it.statusEnum() == CleaningTaskStatus.EJECUTADO }
                            val hasInProgress = dayTasks.any { it.statusEnum() == CleaningTaskStatus.EN_PROCESO }
                            val hasPending = dayTasks.any { it.statusEnum() == CleaningTaskStatus.PENDIENTE }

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
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            if (hasDone) Box(Modifier.size(6.dp).clip(CircleShape).background(EmeraldSuccess))
                                            if (hasInProgress) Box(Modifier.size(6.dp).clip(CircleShape).background(CyanSecondary))
                                            if (hasPending) Box(Modifier.size(6.dp).clip(CircleShape).background(AmberTertiary))
                                        }
                                        Text(
                                            text = "${dayTasks.size}",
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CleaningLegendDot("Ejecutado", EmeraldSuccess)
                CleaningLegendDot("En Proceso", CyanSecondary)
                CleaningLegendDot("Pendiente", AmberTertiary)
            }
        }
    }
}

@Composable
private fun CleaningLegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GenerateCleaningLeaderScheduleDialog(
    company: Company? = null,
    activeCompanyId: String,
    initialYearMonth: String,
    clients: List<ClientSite>,
    workers: List<Worker>,
    workerLoans: List<WorkerLoan>,
    allTransportTrips: List<TransportTrip>,
    existingSchedules: List<CleaningScheduleItem>,
    onDismiss: () -> Unit,
    onGenerate: (
        leaderName: String,
        yearMonth: String,
        selectedSites: List<ClientSite>,
        includeInspection: Boolean,
        includeFollowUp: Boolean,
        includeProductDelivery: Boolean,
        includeAdministrative: Boolean,
        selectedWeekdays: List<Int>,
        frequency: CleaningFrequency,
        visitsPerWeek: Int,
        visitsPerMonth: Int,
        adminWeekdays: List<Int>,
        workWeekends: Boolean,
        leaderWorker: Worker?,
        transportMode: LeaderVisitTransportMode,
        driverName: String,
        overwriteExisting: Boolean
    ) -> Unit,
    onClearMonth: (yearMonth: String, leaderName: String) -> Unit
) {
    val activeSites = remember(clients) { clients.filter { it.active } }
    val strictLeaderWorkers = remember(workers) {
        workers.filter { it.isActive() && it.isLeaderOrSupervisor() }.sortedBy { it.fullName }
    }
    val leaderOptions = remember(activeSites, strictLeaderWorkers) {
        val siteLeaders = activeSites.map { it.assignedLeaderName.trim() }.filter { it.isNotBlank() }
        val workerLeaders = strictLeaderWorkers.map { it.fullName.trim() }.filter { it.isNotBlank() }
        (workerLeaders + siteLeaders).distinct().sorted()
    }

    var leaderName by remember {
        mutableStateOf(
            strictLeaderWorkers.firstOrNull()?.fullName
                ?: activeSites.firstOrNull { it.assignedLeaderName.isNotBlank() }?.assignedLeaderName
                ?: leaderOptions.firstOrNull().orEmpty()
        )
    }
    var leaderMenuOpen by remember { mutableStateOf(false) }
    var leaderSearch by remember { mutableStateOf("") }
    var yearMonth by remember { mutableStateOf(initialYearMonth) }
    var includeInspection by remember { mutableStateOf(true) }
    var includeFollowUp by remember { mutableStateOf(true) }
    var includeProductDelivery by remember { mutableStateOf(true) }
    var includeAdministrative by remember { mutableStateOf(true) }
    var frequency by remember { mutableStateOf(CleaningFrequency.SEMANAL) }
    var selectedWeekdays by remember { mutableStateOf(listOf(1, 2, 3, 4)) }
    var adminWeekdays by remember { mutableStateOf(listOf(5)) }
    var visitsPerWeekText by remember { mutableStateOf("2") }
    var visitsPerMonthText by remember { mutableStateOf("4") }
    var workWeekends by remember { mutableStateOf(false) }
    var siteSearch by remember { mutableStateOf("") }
    var transportMode by remember { mutableStateOf(LeaderVisitTransportMode.TRANSPORTE_PUBLICO) }
    var driverName by remember { mutableStateOf("") }
    var driverMenuOpen by remember { mutableStateOf(false) }
    var driverSearch by remember { mutableStateOf("") }

    var selectedSiteIds by remember {
        mutableStateOf(
            activeSites
                .filter { leaderName.isNotBlank() && it.assignedLeaderName.equals(leaderName.trim(), ignoreCase = true) }
                .ifEmpty { activeSites }
                .map { it.id }
                .toSet()
        )
    }

    LaunchedEffect(leaderName) {
        val matching = activeSites.filter {
            leaderName.isNotBlank() && it.assignedLeaderName.equals(leaderName.trim(), ignoreCase = true)
        }
        if (matching.isNotEmpty()) {
            selectedSiteIds = matching.map { it.id }.toSet()
        }
    }

    val selectedLeaderWorker = remember(leaderName, strictLeaderWorkers, workers) {
        strictLeaderWorkers.firstOrNull { it.fullName.equals(leaderName.trim(), ignoreCase = true) }
            ?: workers.firstOrNull { it.isActive() && it.fullName.equals(leaderName.trim(), ignoreCase = true) }
    }

    val busyDrivers = remember(allTransportTrips) {
        allTransportTrips
            .filter { it.statusEnum().occupiesResources() }
            .map { it.driverName.trim().uppercase() }
            .filter { it.isNotBlank() }
            .toSet()
    }
    val choferesPool = remember(workers, workerLoans, activeCompanyId, busyDrivers) {
        val loanedIds = workerLoans.filter { it.isCurrentlyActive() && it.borrowingCompanyId == activeCompanyId }.map { it.workerId }.toSet()
        workers.filter { it.isActive() && (it.companyId == activeCompanyId || it.id in loanedIds) }
            .filter { it.role.contains("CHOFER", true) || it.role.contains("CONDUCTOR", true) || it.role.contains("TRASNPORTE", true) || it.role.contains("TRANSPORTE", true) }
            .map { it.fullName.trim() }
            .filter { it.isNotBlank() && it.uppercase() !in busyDrivers }
            .distinct()
            .sorted()
    }

    val cleanYm = yearMonth.trim()
    val validYm = Regex("^\\d{4}-\\d{2}$").matches(cleanYm)
    val cleanLeader = leaderName.trim()
    val existingInMonthCount = remember(existingSchedules, cleanYm, cleanLeader, validYm) {
        if (!validYm || cleanLeader.isBlank()) 0
        else existingSchedules.count {
            it.scheduledVisitDate.startsWith("$cleanYm-") && it.leaderName.equals(cleanLeader, ignoreCase = true)
        }
    }
    val chosenSites = remember(activeSites, selectedSiteIds) {
        activeSites.filter { it.id in selectedSiteIds }
    }
    val filteredLeaders = remember(leaderOptions, strictLeaderWorkers, leaderSearch) {
        val byName = strictLeaderWorkers.associateBy { it.fullName.trim().lowercase(Locale.ROOT) }
        leaderOptions.filter { opt ->
            val w = byName[opt.lowercase(Locale.ROOT)]
            SearchUtils.matchesNormalized(leaderSearch, opt, w?.role.orEmpty(), w?.workCenter.orEmpty(), w?.formattedShift().orEmpty())
        }
    }
    val filteredSites = remember(activeSites, siteSearch) {
        activeSites.filter { SearchUtils.matchesNormalized(siteSearch, it.name, it.address, it.assignedLeaderName, it.workDaysPattern) }
    }
    val filteredDrivers = remember(choferesPool, driverSearch) {
        choferesPool.filter { SearchUtils.matchesNormalized(driverSearch, it) }
    }

    val visitsPerWeek = visitsPerWeekText.toIntOrNull()?.coerceIn(1, 7) ?: 2
    val visitsPerMonth = visitsPerMonthText.toIntOrNull()?.coerceIn(1, 31) ?: 4
    val weekdayLabels = remember { listOf(1 to "Lun", 2 to "Mar", 3 to "Mié", 4 to "Jue", 5 to "Vie", 6 to "Sáb", 7 to "Dom") }

    val planPreview = remember(
        company, cleanYm, validYm, selectedLeaderWorker, cleanLeader, chosenSites,
        includeInspection, includeFollowUp, includeProductDelivery, includeAdministrative,
        selectedWeekdays, frequency, visitsPerWeek, visitsPerMonth, adminWeekdays,
        transportMode, driverName, workWeekends
    ) {
        if (!validYm || cleanLeader.length < 2 || (chosenSites.isEmpty() && !includeAdministrative)) null
        else OperationsScheduleEngine.generateMonthlyPlan(
            company = company,
            yearMonth = cleanYm,
            leader = selectedLeaderWorker,
            leaderNameFallback = cleanLeader,
            assignedClients = chosenSites,
            selectedActivities = buildSet {
                if (includeInspection) add(CleaningActivityType.INSPECCION)
                if (includeFollowUp) add(CleaningActivityType.SEGUIMIENTO)
                if (includeProductDelivery) add(CleaningActivityType.ENTREGA_PRODUCTOS)
                if (includeAdministrative) add(CleaningActivityType.ADMINISTRATIVO)
            },
            selectedWeekdays = selectedWeekdays,
            frequency = frequency,
            visitsPerWeek = visitsPerWeek,
            visitsPerMonth = visitsPerMonth,
            includeAdminDays = includeAdministrative,
            adminWeekdays = adminWeekdays,
            transportMode = transportMode,
            driverName = driverName,
            workWeekends = workWeekends
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Generar Cronograma del Líder") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Planifica visitas de campo (inspección, seguimiento, entrega) y días administrativos según turno del Líder, horario de cada cliente y tiempo de traslado Maps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text("Líder / Jefe de Operaciones (solo cargos de mando):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                if (leaderOptions.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { leaderMenuOpen = true },
                        modifier = Modifier.fillMaxWidth().testTag("cleaning_gen_leader_picker")
                    ) {
                        Text(
                            text = selectedLeaderWorker?.let { "${it.fullName} (${it.formattedShift()})" }
                                ?: leaderName.ifBlank { "Seleccionar Líder..." },
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                    }
                    DropdownMenu(expanded = leaderMenuOpen, onDismissRequest = { leaderMenuOpen = false }) {
                        OutlinedTextField(
                            value = leaderSearch,
                            onValueChange = { leaderSearch = it },
                            placeholder = { Text("Buscar líder o supervisor...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        filteredLeaders.take(40).forEach { opt ->
                            val w = strictLeaderWorkers.firstOrNull { it.fullName.equals(opt, ignoreCase = true) }
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(opt)
                                        if (w != null) {
                                            Text("${w.role} • Turno ${w.formattedShift()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                },
                                onClick = { leaderName = opt; leaderMenuOpen = false }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = leaderName,
                    onValueChange = { leaderName = it },
                    label = { Text("Nombre del Líder / Jefe *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                selectedLeaderWorker?.let { w ->
                    Surface(shape = RoundedCornerShape(8.dp), color = kalpeColors.navyContainer.copy(alpha = 0.65f), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Horario del Líder: ${w.formattedShift()} • Patrón: ${w.workDaysPattern}${if (w.isInterdiario) " (Interdiario)" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.navy,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = yearMonth,
                    onValueChange = { yearMonth = it.take(7) },
                    label = { Text("Mes a Planificar (AAAA-MM) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("cleaning_gen_ym_input")
                )

                if (existingInMonthCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = kalpeColors.warningContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, AmberTertiary.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "$cleanLeader ya tiene $existingInMonthCount visitas en $cleanYm.",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = kalpeColors.warning
                            )
                            Text("Puedes borrar ese mes planificado o sobrescribirlo.", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(
                                onClick = { onClearMonth(cleanYm, cleanLeader) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = kalpeColors.danger)
                                Spacer(Modifier.width(6.dp))
                                Text("Borrar Mes ($cleanYm)", color = kalpeColors.danger)
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text("Actividades Incluidas en la Agenda:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { includeInspection = !includeInspection }) {
                    Checkbox(checked = includeInspection, onCheckedChange = { includeInspection = it })
                    Text("Inspección / Supervisión de Estructura", style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { includeFollowUp = !includeFollowUp }) {
                    Checkbox(checked = includeFollowUp, onCheckedChange = { includeFollowUp = it })
                    Text("Seguimiento de Calidad y Personal", style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { includeProductDelivery = !includeProductDelivery }) {
                    Checkbox(checked = includeProductDelivery, onCheckedChange = { includeProductDelivery = it })
                    Text("Entrega de Productos / Insumos", style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { includeAdministrative = !includeAdministrative }) {
                    Checkbox(checked = includeAdministrative, onCheckedChange = { includeAdministrative = it })
                    Text("Administrativo en Oficina (Documentación y Papeleo)", style = MaterialTheme.typography.bodySmall)
                }

                if (includeAdministrative) {
                    Text("Días Administrativos en Oficina (Lun–Dom):", style = MaterialTheme.typography.labelSmall, color = kalpeColors.navy)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        weekdayLabels.forEach { (iso, lbl) ->
                            val selected = iso in adminWeekdays
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    adminWeekdays = if (selected) (adminWeekdays - iso).ifEmpty { listOf(iso) } else (adminWeekdays + iso).sorted()
                                },
                                label = { Text(lbl) }
                            )
                        }
                    }
                    if (!workWeekends && (6 in adminWeekdays || 7 in adminWeekdays)) {
                        Text(
                            text = "Aviso: Marcaste sábado o domingo en días administrativos, activa 'Incluir Sábados / Domingos' para incluirlos en el mes.",
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.warning
                        )
                    }
                }

                HorizontalDivider()
                Text("Frecuencia y Días de Recorrido en Campo:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        CleaningFrequency.SEMANAL,
                        CleaningFrequency.INTERDIARIA,
                        CleaningFrequency.QUINCENAL,
                        CleaningFrequency.MENSUAL,
                        CleaningFrequency.DIARIA
                    ).forEach { freq ->
                        FilterChip(selected = frequency == freq, onClick = { frequency = freq }, label = { Text(freq.label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = visitsPerWeekText,
                        onValueChange = { visitsPerWeekText = it.filter(Char::isDigit).take(1) },
                        label = { Text("Veces/Sem x Cliente") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = visitsPerMonthText,
                        onValueChange = { visitsPerMonthText = it.filter(Char::isDigit).take(2) },
                        label = { Text("Veces/Mes x Cliente") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    weekdayLabels.forEach { (iso, lbl) ->
                        val active = iso in selectedWeekdays
                        FilterChip(
                            selected = active,
                            onClick = {
                                selectedWeekdays = if (active) (selectedWeekdays - iso).ifEmpty { listOf(iso) } else (selectedWeekdays + iso).sorted()
                            },
                            label = { Text(lbl) }
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Incluir Sábados y Domingos (Lun–Dom)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = workWeekends, onCheckedChange = { workWeekends = it })
                }
                if (!workWeekends && (6 in selectedWeekdays || 7 in selectedWeekdays)) {
                    Surface(shape = RoundedCornerShape(8.dp), color = kalpeColors.warningContainer.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = kalpeColors.warning, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Sáb/Dom seleccionados en días de recorrido pero el switch de fines de semana está apagado.",
                                style = MaterialTheme.typography.labelSmall,
                                color = kalpeColors.warning
                            )
                        }
                    }
                }

                HorizontalDivider()
                Text("Modalidad de Ruta:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LeaderVisitTransportMode.entries.forEach { tm ->
                        FilterChip(selected = transportMode == tm, onClick = { transportMode = tm }, label = { Text(tm.label) })
                    }
                }
                if (transportMode == LeaderVisitTransportMode.CHOFER_ASIGNADO) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = driverName,
                            onValueChange = { driverName = it },
                            label = { Text("Chofer disponible") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Box {
                            OutlinedButton(onClick = { driverMenuOpen = true }) {
                                Text("Chofer (${choferesPool.size})")
                            }
                            DropdownMenu(expanded = driverMenuOpen, onDismissRequest = { driverMenuOpen = false }) {
                                OutlinedTextField(
                                    value = driverSearch,
                                    onValueChange = { driverSearch = it },
                                    placeholder = { Text("Buscar chofer...") },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                                if (filteredDrivers.isEmpty()) {
                                    DropdownMenuItem(text = { Text("Sin choferes disponibles") }, onClick = { driverMenuOpen = false })
                                } else {
                                    filteredDrivers.forEach { ch ->
                                        DropdownMenuItem(text = { Text(ch) }, onClick = { driverName = ch; driverMenuOpen = false })
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text("Sedes / Clientes Incluidos (${chosenSites.size}/${activeSites.size}):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                if (activeSites.size > 4) {
                    OutlinedTextField(
                        value = siteSearch,
                        onValueChange = { siteSearch = it },
                        placeholder = { Text("Filtrar sedes por nombre o líder...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (activeSites.isEmpty()) {
                    Text("No hay estructuras de clientes activas.", style = MaterialTheme.typography.bodySmall, color = kalpeColors.warning)
                } else {
                    val assignedSites = filteredSites.filter {
                        cleanLeader.isNotBlank() && it.assignedLeaderName.equals(cleanLeader, ignoreCase = true)
                    }
                    val otherSites = filteredSites.filter { it !in assignedSites }

                    if (assignedSites.isNotEmpty()) {
                        Surface(shape = RoundedCornerShape(8.dp), color = kalpeColors.successContainer.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Sedes Asignadas a este Líder (${assignedSites.size})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = kalpeColors.success,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        assignedSites.forEach { site ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedSiteIds = if (site.id in selectedSiteIds) selectedSiteIds - site.id else selectedSiteIds + site.id
                                    }
                            ) {
                                Checkbox(
                                    checked = site.id in selectedSiteIds,
                                    onCheckedChange = { checked ->
                                        selectedSiteIds = if (checked) selectedSiteIds + site.id else selectedSiteIds - site.id
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(site.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    val sub = buildString {
                                        append("${site.workStartTime}-${site.workEndTime} (${site.visitDurationMinutes}m)")
                                        if (site.isInterdiario) append(" • Interdiario")
                                        append(" • Asignada ✓")
                                    }
                                    Text(sub, style = MaterialTheme.typography.labelSmall, color = kalpeColors.success)
                                }
                            }
                        }
                    }

                    if (otherSites.isNotEmpty()) {
                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Otras Sedes Disponibles (${otherSites.size})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        otherSites.forEach { site ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedSiteIds = if (site.id in selectedSiteIds) selectedSiteIds - site.id else selectedSiteIds + site.id
                                    }
                            ) {
                                Checkbox(
                                    checked = site.id in selectedSiteIds,
                                    onCheckedChange = { checked ->
                                        selectedSiteIds = if (checked) selectedSiteIds + site.id else selectedSiteIds - site.id
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(site.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    val sub = buildString {
                                        append("${site.workStartTime}-${site.workEndTime} (${site.visitDurationMinutes}m)")
                                        if (site.isInterdiario) append(" • Interdiario")
                                        if (site.assignedLeaderName.isNotBlank()) append(" • Líder: ${site.assignedLeaderName}")
                                    }
                                    Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                // Daily shift load meter (visitDuration + transit vs leader workStartTime..workEndTime)
                if (chosenSites.isNotEmpty()) {
                    val sMin = com.kalpe.app.data.util.OperationsScheduleEngine.parseMinutesFromHhMm(selectedLeaderWorker?.workStartTime ?: "07:00", 420)
                    val eMin = com.kalpe.app.data.util.OperationsScheduleEngine.parseMinutesFromHhMm(selectedLeaderWorker?.workEndTime ?: "16:00", 960)
                    val shiftCapacity = (eMin - sMin - 45).coerceAtLeast(180)
                    val avgPerDayMinutes = remember(planPreview, shiftCapacity) {
                        val items = planPreview?.items.orEmpty()
                        if (items.isEmpty()) 0 else {
                            val byDay = items.groupBy { it.scheduledVisitDate }
                            val peakDay = byDay.values.maxOfOrNull { list ->
                                list.sumOf { it.estimatedTransitMinutes + 60 }
                            } ?: 0
                            peakDay
                        }
                    }
                    val loadRatio = (avgPerDayMinutes.toFloat() / shiftCapacity.toFloat()).coerceIn(0f, 1.5f)
                    val loadColor = when {
                        loadRatio > 1.0f -> CrimsonDanger
                        loadRatio > 0.8f -> AmberTertiary
                        else -> EmeraldSuccess
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = loadColor.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, loadColor.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Carga Máxima Diaria del Turno", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = loadColor)
                                Text("${(loadRatio * 100).toInt()}% (${avgPerDayMinutes}m / ${shiftCapacity}m)", style = MaterialTheme.typography.labelSmall, color = loadColor)
                            }
                            androidx.compose.material3.LinearProgressIndicator(
                                progress = { loadRatio.coerceIn(0f, 1f) },
                                color = loadColor,
                                trackColor = loadColor.copy(alpha = 0.2f),
                                modifier = Modifier.fillMaxWidth().height(6.dp)
                            )
                        }
                    }
                }

                if (planPreview != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (planPreview.capacityWarnings.isEmpty()) EmeraldContainer.copy(alpha = 0.55f) else AmberContainer.copy(alpha = 0.65f),
                        border = BorderStroke(
                            1.dp,
                            if (planPreview.capacityWarnings.isEmpty()) EmeraldSuccess.copy(alpha = 0.45f) else AmberTertiary.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Simulación de Ruta y Horarios: ${planPreview.items.size} actividades caben en el turno",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (planPreview.capacityWarnings.isEmpty()) EmeraldSuccess else AmberTertiary
                            )
                            if (planPreview.capacityWarnings.isEmpty()) {
                                Text(
                                    "Todas las visitas programadas respetan la jornada laboral, tiempos de traslado y cierre de los clientes.",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            } else {
                                planPreview.capacityWarnings.take(4).forEach { w ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = kalpeColors.warning, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(w, style = MaterialTheme.typography.labelSmall, color = kalpeColors.warning)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onGenerate(
                        cleanLeader,
                        cleanYm,
                        chosenSites,
                        includeInspection,
                        includeFollowUp,
                        includeProductDelivery,
                        includeAdministrative,
                        selectedWeekdays,
                        frequency,
                        visitsPerWeek,
                        visitsPerMonth,
                        adminWeekdays,
                        workWeekends,
                        selectedLeaderWorker,
                        transportMode,
                        driverName,
                        existingInMonthCount > 0
                    )
                },
                enabled = cleanLeader.length >= 2 && validYm && (chosenSites.isNotEmpty() || includeAdministrative) &&
                    (includeInspection || includeFollowUp || includeProductDelivery || includeAdministrative),
                modifier = Modifier.testTag("confirm_generate_cleaning_schedule_button")
            ) {
                Text(if (existingInMonthCount > 0) "Sobrescribir Mes" else "Generar Cronograma")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
