package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AttendanceStatus
import com.example.data.model.CleaningCoverageStatus
import com.example.data.model.CleaningScheduleItem
import com.example.data.model.CleaningTaskStatus
import com.example.data.model.ClientSite
import com.example.data.model.Company
import com.example.data.model.LeaderVisitTransportMode
import com.example.data.model.OperationSupervision
import com.example.data.model.SupervisionStatus
import com.example.data.model.WorkerAttendanceEntry
import com.example.data.network.BcvRateService
import com.example.data.util.GeoDistanceHelper
import com.example.ui.components.ErpEmptyState
import com.example.ui.components.KpiCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.viewmodel.ErpWorkspaceSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun OperationsScreen(
    snapshot: ErpWorkspaceSnapshot,
    onSaveSupervision: (
        existingId: String?,
        companyId: String,
        leaderName: String,
        leaderPhone: String,
        clientId: String,
        clientName: String,
        reportDate: String,
        shift: String,
        assignedOperators: Int,
        presentOperators: Int,
        serviceStatus: SupervisionStatus,
        checklistSummary: String,
        incidents: String,
        actionsTaken: String
    ) -> Unit,
    onDeleteSupervision: (String) -> Unit,
    onSaveAttendance: (
        existingId: String?,
        companyId: String,
        workerId: String,
        workerCedula: String,
        workerName: String,
        hiringCompanyName: String,
        isBackup: Boolean,
        clientId: String,
        clientName: String,
        leaderName: String,
        attendanceDate: String,
        checkInTime: String,
        checkOutTime: String,
        status: AttendanceStatus,
        notes: String
    ) -> Unit,
    onDeleteAttendance: (String) -> Unit,
    onSaveCleaningSchedule: (String, CleaningScheduleDialogInput) -> Unit,
    onDeleteCleaningSchedule: (String) -> Unit
) {
    val context = LocalContext.current
    val company = snapshot.activeCompany
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Supervisión, 1=Entradas/Salidas, 2=Limpieza y Recorridos

    var statusFilter by remember { mutableStateOf<SupervisionStatus?>(null) }
    var editingReport by remember { mutableStateOf<OperationSupervision?>(null) }
    var showSupervisionDialog by remember { mutableStateOf(false) }

    var editingAttendance by remember { mutableStateOf<WorkerAttendanceEntry?>(null) }
    var showAttendanceDialog by remember { mutableStateOf(false) }
    var attendanceClientFilter by remember { mutableStateOf<String?>(null) }

    var editingCleaning by remember { mutableStateOf<CleaningScheduleItem?>(null) }
    var showCleaningDialog by remember { mutableStateOf(false) }
    var cleaningClientFilter by remember { mutableStateOf<String?>(null) }
    var cleaningLeaderFilter by remember { mutableStateOf<String?>(null) }

    val reports = snapshot.operationSupervisions
    val filteredReports = remember(reports, statusFilter) {
        reports.filter { statusFilter == null || it.statusEnum() == statusFilter }
    }
    val avgAttendance = remember(reports) {
        if (reports.isEmpty()) 100 else reports.map { it.attendancePercent() }.average().toInt()
    }
    val criticalCount = reports.count { it.statusEnum() == SupervisionStatus.NOVEDAD_CRITICA }

    val hiredLeadersPool = remember(snapshot.workers, snapshot.allWorkers, snapshot.workerLoans, company?.id) {
        val loanedIds = snapshot.workerLoans
            .filter { it.isCurrentlyActive() && it.borrowingCompanyId == company?.id }
            .map { it.workerId }
            .toSet()
        val combined = (snapshot.workers.filter { it.isActive() } + snapshot.allWorkers.filter { it.isActive() && it.id in loanedIds })
            .distinctBy { it.id }
        if (combined.isNotEmpty()) combined.sortedBy { it.fullName }
        else snapshot.allWorkers.filter { it.isActive() }.sortedBy { it.fullName }
    }

    Scaffold(
        floatingActionButton = {
            if (company != null) {
                FloatingActionButton(
                    onClick = {
                        when (selectedTab) {
                            0 -> { editingReport = null; showSupervisionDialog = true }
                            1 -> { editingAttendance = null; showAttendanceDialog = true }
                            else -> { editingCleaning = null; showCleaningDialog = true }
                        }
                    },
                    containerColor = NavyPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("ops_add_supervision_fab")
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = when (selectedTab) {
                            0 -> "Nuevo reporte de supervisión"
                            1 -> "Registrar entrada o salida"
                            else -> "Nueva actividad de limpieza"
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("operations_screen")
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Supervisión (${reports.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("ops_tab_supervision")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Entradas (${snapshot.workerAttendance.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("ops_tab_attendance")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Limpieza (${snapshot.cleaningSchedules.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("ops_tab_cleaning")
                )
            }

            when (selectedTab) {
                0 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Column {
                                Text("Operaciones y Líderes de Proyecto", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("${company?.shortName ?: "Empresa"} • Líderes (propios y prestados), supervisión y novedades", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiCard("Asistencia Prom.", "$avgAttendance%", "${reports.size} visitas supervisadas", Icons.Rounded.Groups, EmeraldSuccess, Modifier.weight(1f))
                                KpiCard("Novedades Críticas", "$criticalCount", "${reports.map { it.leaderName }.distinct().size} líderes activos", Icons.Rounded.WarningAmber, if (criticalCount > 0) CrimsonDanger else CyanSecondary, Modifier.weight(1f))
                            }
                        }
                        item {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(selected = statusFilter == null, onClick = { statusFilter = null }, label = { Text("Todos (${reports.size})") })
                                SupervisionStatus.entries.forEach { st ->
                                    FilterChip(selected = statusFilter == st, onClick = { statusFilter = if (statusFilter == st) null else st }, label = { Text(st.label) })
                                }
                            }
                        }
                        if (filteredReports.isEmpty()) {
                            item {
                                ErpEmptyState(Icons.Rounded.Engineering, "Sin reportes de supervisión", "Pulsa + para registrar recorridos de Líderes de Proyecto y Estructura.")
                            }
                        } else {
                            items(filteredReports, key = { it.id }) { report ->
                                SupervisionReportCard(report, onEdit = { editingReport = report; showSupervisionDialog = true }, onDelete = { onDeleteSupervision(report.id) })
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                1 -> {
                    val entries = snapshot.workerAttendance
                    val filteredEntries = remember(entries, attendanceClientFilter) {
                        entries.filter { attendanceClientFilter == null || it.clientName == attendanceClientFilter }
                    }
                    val backupCount = entries.count { it.isBackup }
                    val todayCount = entries.count { it.attendanceDate == BcvRateService.todayIso() }
                    val distinctClients = remember(entries) { entries.map { it.clientName }.filter { it.isNotBlank() }.distinct().sorted() }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Column {
                                Text("Control de Entradas y Salidas", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("Los Backups y prestados conservan su empresa contratante para Nómina.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiCard("Registros Hoy", "$todayCount", "${entries.size} acumulados", Icons.Rounded.Schedule, NavyPrimary, Modifier.weight(1f))
                                KpiCard("Coberturas Backup", "$backupCount", "Empresa contratante intacta", Icons.Rounded.HowToReg, CyanSecondary, Modifier.weight(1f))
                            }
                        }
                        if (distinctClients.isNotEmpty()) {
                            item {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FilterChip(selected = attendanceClientFilter == null, onClick = { attendanceClientFilter = null }, label = { Text("Todas las estructuras") })
                                    distinctClients.forEach { cName ->
                                        FilterChip(selected = attendanceClientFilter == cName, onClick = { attendanceClientFilter = if (attendanceClientFilter == cName) null else cName }, label = { Text(cName, maxLines = 1, overflow = TextOverflow.Ellipsis) })
                                    }
                                }
                            }
                        }
                        if (filteredEntries.isEmpty()) {
                            item { ErpEmptyState(Icons.Rounded.Schedule, "Sin registros de entradas y salidas", "Pulsa + para marcar entradas/salidas y coberturas de Backup.") }
                        } else {
                            items(filteredEntries, key = { it.id }) { entry ->
                                AttendanceEntryCard(
                                    entry = entry,
                                    onQuickCheckOut = {
                                        if (company != null) {
                                            val nowTime = SimpleDateFormat("HH:mm", Locale.US).format(Date())
                                            onSaveAttendance(
                                                entry.id, company.id, entry.workerId, entry.workerCedula, entry.workerName,
                                                entry.workerCompanyName, entry.isBackup, entry.clientId, entry.clientName,
                                                entry.leaderName, entry.attendanceDate, entry.checkInTime, nowTime,
                                                entry.statusEnum(), entry.notes
                                            )
                                        }
                                    },
                                    onEdit = { editingAttendance = entry; showAttendanceDialog = true },
                                    onDelete = { onDeleteAttendance(entry.id) }
                                )
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                else -> {
                    val itemsList = snapshot.cleaningSchedules
                    val filteredItems = remember(itemsList, cleaningClientFilter, cleaningLeaderFilter) {
                        itemsList.filter {
                            (cleaningClientFilter == null || it.clientName == cleaningClientFilter) &&
                                (cleaningLeaderFilter == null || it.leaderName == cleaningLeaderFilter)
                        }
                    }
                    val uncoveredCount = itemsList.count {
                        it.coverageEnum() == CleaningCoverageStatus.FALTA_NO_CUBIERTA ||
                            it.coverageEnum() == CleaningCoverageStatus.VACANTE_NO_CUBIERTA
                    }
                    val weekendHolidayCount = itemsList.count { it.workWeekends || it.workHolidays }
                    val distinctClients = remember(itemsList) { itemsList.map { it.clientName }.filter { it.isNotBlank() }.distinct().sorted() }
                    val distinctLeaders = remember(itemsList) { itemsList.map { it.leaderName }.filter { it.isNotBlank() }.distinct().sorted() }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Column {
                                Text("Cronograma de Limpieza, Cobertura y Rutas", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("Estructura de cliente, faltas/vacantes con Backup, turnos fin de semana/feriados y recorrido mensual del Líder.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiCard(
                                    title = "Faltas / Vacantes",
                                    value = "$uncoveredCount",
                                    subtitle = "${itemsList.count { it.backupWorkerName.isNotBlank() }} cubiertas c/ Backup",
                                    icon = Icons.Rounded.WarningAmber,
                                    accentColor = if (uncoveredCount > 0) CrimsonDanger else EmeraldSuccess,
                                    modifier = Modifier.weight(1f)
                                )
                                KpiCard(
                                    title = "Fin Sem. / Feriados",
                                    value = "$weekendHolidayCount",
                                    subtitle = "Sincronizado a Nómina",
                                    icon = Icons.Rounded.CleaningServices,
                                    accentColor = NavyPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        if (distinctLeaders.isNotEmpty()) {
                            item {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FilterChip(selected = cleaningLeaderFilter == null, onClick = { cleaningLeaderFilter = null }, label = { Text("Todos los líderes") })
                                    distinctLeaders.forEach { lName ->
                                        FilterChip(selected = cleaningLeaderFilter == lName, onClick = { cleaningLeaderFilter = if (cleaningLeaderFilter == lName) null else lName }, label = { Text("Líder: $lName", maxLines = 1, overflow = TextOverflow.Ellipsis) })
                                    }
                                }
                            }
                        }
                        if (distinctClients.isNotEmpty()) {
                            item {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FilterChip(selected = cleaningClientFilter == null, onClick = { cleaningClientFilter = null }, label = { Text("Todos los clientes") })
                                    distinctClients.forEach { cName ->
                                        FilterChip(selected = cleaningClientFilter == cName, onClick = { cleaningClientFilter = if (cleaningClientFilter == cName) null else cName }, label = { Text(cName, maxLines = 1, overflow = TextOverflow.Ellipsis) })
                                    }
                                }
                            }
                        }
                        if (filteredItems.isEmpty()) {
                            item { ErpEmptyState(Icons.Rounded.CleaningServices, "Sin actividades de limpieza programadas", "Pulsa + para crear el cronograma de un cliente con cobertura de personal, fines de semana y ruta de visita del Líder.") }
                        } else {
                            items(filteredItems, key = { it.id }) { task ->
                                val clientSite = remember(task.clientId, task.clientName, snapshot.clients) {
                                    snapshot.clients.firstOrNull { it.id == task.clientId || it.name.equals(task.clientName, ignoreCase = true) }
                                }
                                CleaningTaskCard(
                                    item = task,
                                    clientSite = clientSite,
                                    company = company,
                                    onToggleDone = {
                                        if (company != null) {
                                            val nextStatus = if (task.statusEnum() == CleaningTaskStatus.EJECUTADO) CleaningTaskStatus.PENDIENTE else CleaningTaskStatus.EJECUTADO
                                            onSaveCleaningSchedule(
                                                company.id,
                                                CleaningScheduleDialogInput(
                                                    existingId = task.id,
                                                    clientId = task.clientId,
                                                    clientName = task.clientName,
                                                    leaderName = task.leaderName,
                                                    areaZone = task.areaName,
                                                    taskDescription = task.taskDescription,
                                                    frequency = task.frequencyEnum(),
                                                    scheduledDays = task.dayOfWeek,
                                                    shift = task.shift,
                                                    assignedWorkers = task.assignedOperatorNames,
                                                    status = nextStatus,
                                                    notes = task.notes,
                                                    coverageStatus = task.coverageEnum(),
                                                    backupWorkerName = task.backupWorkerName,
                                                    workWeekends = task.workWeekends,
                                                    workHolidays = task.workHolidays,
                                                    leaderVisitMode = task.leaderTransportEnum(),
                                                    leaderDriverName = task.leaderDriverName,
                                                    scheduledVisitDate = task.scheduledVisitDate
                                                )
                                            )
                                        }
                                    },
                                    onOpenLeaderRoute = {
                                        val mode = if (task.leaderTransportEnum() == LeaderVisitTransportMode.TRANSPORTE_PUBLICO) "transit" else "driving"
                                        GeoDistanceHelper.openGoogleMapsDirections(
                                            context = context,
                                            originAddress = company?.fiscalAddress.orEmpty().ifBlank { "La Urbina, Caracas" },
                                            originLat = 0.0,
                                            originLng = 0.0,
                                            destAddress = clientSite?.address?.ifBlank { task.clientName } ?: task.clientName,
                                            destMapsUrl = clientSite?.mapsUrl.orEmpty(),
                                            destLat = clientSite?.latitude ?: 0.0,
                                            destLng = clientSite?.longitude ?: 0.0,
                                            travelMode = mode
                                        )
                                    },
                                    onEdit = { editingCleaning = task; showCleaningDialog = true },
                                    onDelete = { onDeleteCleaningSchedule(task.id) }
                                )
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }
            }
        }
    }

    if (showSupervisionDialog && company != null) {
        SupervisionEditorDialog(
            existing = editingReport,
            clients = snapshot.clients,
            workers = hiredLeadersPool,
            onDismiss = { showSupervisionDialog = false },
            onSave = { id, leader, phone, clientId, clientName, date, shift, assigned, present, st, check, inc, act ->
                onSaveSupervision(id, company.id, leader, phone, clientId, clientName, date, shift, assigned, present, st, check, inc, act)
                showSupervisionDialog = false
            }
        )
    }

    if (showAttendanceDialog && company != null) {
        AttendanceEditorDialog(
            existing = editingAttendance,
            clients = snapshot.clients,
            companyWorkers = snapshot.workers.filter { it.isActive() },
            allProjectWorkers = snapshot.allWorkers.filter { it.isActive() },
            defaultCompanyName = company.shortName,
            onDismiss = { showAttendanceDialog = false },
            onSave = { id, wId, wCed, wName, hiringCo, isBackup, cId, cName, leader, date, inT, outT, st, notes ->
                onSaveAttendance(id, company.id, wId, wCed, wName, hiringCo, isBackup, cId, cName, leader, date, inT, outT, st, notes)
                showAttendanceDialog = false
            }
        )
    }

    if (showCleaningDialog && company != null) {
        CleaningScheduleEditorDialog(
            existing = editingCleaning,
            activeCompanyId = company.id,
            clients = snapshot.clients,
            companyWorkers = snapshot.workers,
            allWorkers = snapshot.allWorkers,
            workerLoans = snapshot.workerLoans,
            onDismiss = { showCleaningDialog = false },
            onSave = { input ->
                onSaveCleaningSchedule(company.id, input)
                showCleaningDialog = false
            }
        )
    }
}

@Composable
private fun SupervisionReportCard(report: OperationSupervision, onEdit: () -> Unit, onDelete: () -> Unit) {
    val st = report.statusEnum()
    val (bg, fg) = when (st) {
        SupervisionStatus.CONFORME -> EmeraldContainer to EmeraldSuccess
        SupervisionStatus.OBSERVACION -> AmberContainer to AmberTertiary
        SupervisionStatus.NOVEDAD_CRITICA -> CrimsonContainer to CrimsonDanger
    }
    val pct = report.attendancePercent()
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(report.clientName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Líder: ${report.leaderName} • ${report.reportDate} (${report.shift})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(st.label, bg, fg)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Operarios presentes: ${report.presentOperators} / ${report.assignedOperators}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                Text("$pct%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = if (pct >= 90) EmeraldSuccess else AmberTertiary)
            }
            LinearProgressIndicator(progress = { (pct / 100f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(6.dp), color = if (pct >= 90) EmeraldSuccess else AmberTertiary)
            if (report.checklistSummary.isNotBlank()) Text("Checklist: ${report.checklistSummary}", style = MaterialTheme.typography.bodySmall)
            if (report.incidents.isNotBlank()) Text("Novedades: ${report.incidents}", style = MaterialTheme.typography.bodySmall, color = CrimsonDanger)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                OutlinedButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Editar")
                }
                Spacer(Modifier.width(6.dp))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar reporte", tint = CrimsonDanger)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AttendanceEntryCard(
    entry: WorkerAttendanceEntry,
    onQuickCheckOut: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val st = entry.statusEnum()
    val (bg, fg) = when (st) {
        AttendanceStatus.PRESENTE -> EmeraldContainer to EmeraldSuccess
        AttendanceStatus.BACKUP_CUBIERTO -> CyanContainer to CyanSecondary
        AttendanceStatus.RETARDO, AttendanceStatus.PERMISO -> AmberContainer to AmberTertiary
        AttendanceStatus.AUSENTE -> CrimsonContainer to CrimsonDanger
    }
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(entry.workerName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("${entry.clientName} • ${entry.attendanceDate}" + if (entry.leaderName.isNotBlank()) " • Líder: ${entry.leaderName}" else "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(st.label, bg, fg)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusPill("Entrada: ${entry.checkInTime.ifBlank { "--:--" }}", EmeraldContainer, EmeraldSuccess)
                StatusPill("Salida: ${entry.checkOutTime.ifBlank { "Pendiente" }}", if (entry.checkOutTime.isNotBlank()) NavyContainer else AmberContainer, if (entry.checkOutTime.isNotBlank()) NavyPrimary else AmberTertiary)
                if (entry.isBackup) {
                    StatusPill("Backup • Contratado: ${entry.workerCompanyName.ifBlank { "MANSERCA" }}", CyanContainer, CyanSecondary)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (entry.checkOutTime.isBlank()) Button(onClick = onQuickCheckOut) { Text("Marcar Salida") }
                OutlinedButton(onClick = onEdit) { Text("Editar") }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar asistencia", tint = CrimsonDanger)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CleaningTaskCard(
    item: CleaningScheduleItem,
    clientSite: ClientSite?,
    company: Company?,
    onToggleDone: () -> Unit,
    onOpenLeaderRoute: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val st = item.statusEnum()
    val cov = item.coverageEnum()
    val (bg, fg) = when (st) {
        CleaningTaskStatus.EJECUTADO -> EmeraldContainer to EmeraldSuccess
        CleaningTaskStatus.EN_PROCESO -> CyanContainer to CyanSecondary
        CleaningTaskStatus.PENDIENTE -> AmberContainer to AmberTertiary
    }
    val (covBg, covFg) = when (cov) {
        CleaningCoverageStatus.ASIGNADO -> EmeraldContainer to EmeraldSuccess
        CleaningCoverageStatus.FALTA_CUBIERTA_BACKUP, CleaningCoverageStatus.VACANTE_CUBIERTA_BACKUP -> CyanContainer to CyanSecondary
        CleaningCoverageStatus.FALTA_NO_CUBIERTA, CleaningCoverageStatus.VACANTE_NO_CUBIERTA -> CrimsonContainer to CrimsonDanger
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${item.clientName} — ${item.areaName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(item.taskDescription, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(st.label, bg, fg)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusPill(cov.label, covBg, covFg)
                StatusPill(item.frequencyEnum().label, NavyContainer, NavyPrimary)
                if (item.workWeekends) StatusPill("Fines de Semana", AmberContainer, AmberTertiary)
                if (item.workHolidays) StatusPill("Feriados", AmberContainer, AmberTertiary)
                if (item.scheduledVisitDate.isNotBlank()) StatusPill("Visita: ${item.scheduledVisitDate}", CyanContainer, CyanSecondary)
            }
            if (clientSite != null && clientSite.totalStaffCount() > 0) {
                Text("Estructura: ${clientSite.operatorCount} Op. • ${clientSite.utilityCount} Util. • ${clientSite.vacationerCount} Vac.", style = MaterialTheme.typography.labelSmall, color = NavyPrimary)
            }
            if (item.leaderName.isNotBlank() || item.assignedOperatorNames.isNotBlank() || item.backupWorkerName.isNotBlank()) {
                Text(
                    text = listOfNotNull(
                        item.leaderName.takeIf { it.isNotBlank() }?.let { "Líder: $it" },
                        item.assignedOperatorNames.takeIf { it.isNotBlank() }?.let { "Operarios: $it" },
                        item.backupWorkerName.takeIf { it.isNotBlank() }?.let { "Backup: $it" }
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val transportDesc = if (item.leaderTransportEnum() == LeaderVisitTransportMode.TRANSPORTE_PUBLICO) {
                "Ruta Líder: Transporte Público"
            } else {
                "Ruta Líder: Chofer ${item.leaderDriverName.ifBlank { "por asignar" }}"
            }
            Text(transportDesc, style = MaterialTheme.typography.labelSmall, color = CyanSecondary)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(onClick = onToggleDone) { Text(if (st == CleaningTaskStatus.EJECUTADO) "Reabrir" else "Ejecutado") }
                FilledTonalButton(onClick = onOpenLeaderRoute, modifier = Modifier.testTag("cleaning_route_${item.id}")) {
                    Icon(
                        imageVector = if (item.leaderTransportEnum() == LeaderVisitTransportMode.TRANSPORTE_PUBLICO) Icons.Rounded.DirectionsBus else Icons.Rounded.DirectionsCar,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Ruta Maps")
                }
                OutlinedButton(onClick = onEdit) { Text("Editar") }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar tarea de limpieza", tint = CrimsonDanger)
                }
            }
        }
    }
}
