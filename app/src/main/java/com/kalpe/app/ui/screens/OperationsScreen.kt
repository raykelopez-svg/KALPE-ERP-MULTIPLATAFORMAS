package com.kalpe.app.ui.screens

import com.kalpe.app.ui.components.spotlightTarget

import com.kalpe.app.ui.theme.kalpeColors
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.OutlinedTextField
import com.kalpe.app.data.model.AttendanceStatus
import com.kalpe.app.data.model.CleaningActivityType
import com.kalpe.app.data.model.CleaningCoverageStatus
import com.kalpe.app.data.model.CleaningFrequency
import com.kalpe.app.data.model.CleaningScheduleItem
import com.kalpe.app.data.model.CleaningTaskStatus
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.LeaderVisitTransportMode
import com.kalpe.app.data.model.OperationSupervision
import com.kalpe.app.data.model.ServiceCleaningPlan
import com.kalpe.app.data.model.SupervisionStatus
import com.kalpe.app.data.model.Worker
import com.kalpe.app.data.model.WorkerAttendanceEntry
import com.kalpe.app.data.model.WorkspaceMember
import com.kalpe.app.data.network.BcvRateService
import com.kalpe.app.data.util.GeoDistanceHelper
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.KpiCard
import com.kalpe.app.ui.components.ServiceCalendarMode
import com.kalpe.app.ui.components.ServiceCleaningCalendarPanel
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
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot
import java.text.SimpleDateFormat
import java.util.Calendar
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
    onDeleteCleaningSchedule: (String) -> Unit,
    onGenerateLeaderCleaningSchedule: (
        companyId: String,
        leaderName: String,
        yearMonth: String,
        sites: List<ClientSite>,
        includeInspection: Boolean,
        includeFollowUp: Boolean,
        includeProductDelivery: Boolean,
        transportMode: LeaderVisitTransportMode,
        driverName: String,
        overwriteExisting: Boolean,
        includeAdministrative: Boolean,
        selectedWeekdays: List<Int>,
        frequency: CleaningFrequency,
        visitsPerWeek: Int,
        visitsPerMonth: Int,
        adminWeekdays: List<Int>,
        workWeekends: Boolean,
        leaderWorker: Worker?
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onClearCleaningMonth: (companyId: String, yearMonth: String, leaderName: String?) -> Unit = { _, _, _ -> },
    currentUserId: String = "",
    currentUserName: String = "",
    activeRoleCode: String = "GERENCIA",
    activeRoleLabel: String = "Gerencia General",
    isOwnerOrGerencia: Boolean = true,
    workspaceMembers: List<WorkspaceMember> = emptyList(),
    onAssignLeaderToClient: (clientId: String, leaderUid: String, leaderName: String, leaderWorkerId: String) -> Unit = { _, _, _, _ -> },
    onSaveServiceCleaningPlan: (
        existingId: String?,
        companyId: String,
        clientId: String,
        clientName: String,
        assignedLeaderUid: String,
        leaderName: String,
        areaZone: String,
        taskTitle: String,
        taskChecklist: String,
        frequency: String,
        daysOfWeek: String,
        shift: String,
        assignedOperators: String,
        requiredSupplies: String,
        status: String,
        lastVerifiedDate: String,
        notes: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onDeleteServiceCleaningPlan: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val company = snapshot.activeCompany
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Supervisión, 1=Asistencia, 2=Visitas Líderes, 3=Limpieza Servicio
    var searchQuery by remember { mutableStateOf("") }

    // Strict Leader scoping: Leaders ONLY see their assigned services (Gerencia / Ops Managers see all)
    val isOpsManager = remember(isOwnerOrGerencia, activeRoleCode, activeRoleLabel) {
        isOwnerOrGerencia ||
            activeRoleCode.equals("GERENCIA", ignoreCase = true) ||
            activeRoleLabel.contains("gerente", ignoreCase = true) ||
            activeRoleLabel.contains("jefe", ignoreCase = true) ||
            activeRoleLabel.contains("coordinador", ignoreCase = true)
    }
    val isScopedLeader = !isOpsManager && (
        activeRoleCode.equals("OPERACIONES", ignoreCase = true) ||
            activeRoleLabel.contains("lider", ignoreCase = true) ||
            activeRoleLabel.contains("líder", ignoreCase = true)
        )

    val scopedClients = remember(snapshot.clients, isScopedLeader, currentUserId, currentUserName) {
        if (!isScopedLeader) snapshot.clients
        else snapshot.clients.filter { cli ->
            (currentUserId.isNotBlank() && cli.assignedLeaderUid == currentUserId) ||
                (currentUserName.isNotBlank() && cli.assignedLeaderName.equals(currentUserName, ignoreCase = true))
        }
    }
    val scopedClientIds = remember(scopedClients) { scopedClients.map { it.id }.toSet() }
    val scopedClientNames = remember(scopedClients) { scopedClients.map { it.name.trim().lowercase(Locale.ROOT) }.toSet() }

    fun matchesScopedService(clientId: String, clientName: String, leaderUid: String, leaderName: String): Boolean {
        if (!isScopedLeader) return true
        if (currentUserId.isNotBlank() && leaderUid == currentUserId) return true
        if (clientId.isNotBlank() && clientId in scopedClientIds) return true
        if (clientName.isNotBlank() && clientName.trim().lowercase(Locale.ROOT) in scopedClientNames) return true
        if (currentUserName.isNotBlank() && leaderName.equals(currentUserName, ignoreCase = true)) return true
        return false
    }

    var statusFilter by remember { mutableStateOf<SupervisionStatus?>(null) }
    var editingReport by remember { mutableStateOf<OperationSupervision?>(null) }
    var showSupervisionDialog by remember { mutableStateOf(false) }
    var showAssignServicesDialog by remember { mutableStateOf(false) }

    var editingAttendance by remember { mutableStateOf<WorkerAttendanceEntry?>(null) }
    var showAttendanceDialog by remember { mutableStateOf(false) }
    var attendanceClientFilter by remember { mutableStateOf<String?>(null) }

    var editingCleaning by remember { mutableStateOf<CleaningScheduleItem?>(null) }
    var showCleaningDialog by remember { mutableStateOf(false) }
    var showGenerateLeaderDialog by remember { mutableStateOf(false) }
    var confirmClearCleaningMonth by remember { mutableStateOf<Pair<String, String?>?>(null) }
    var cleaningViewCalendar by remember { mutableStateOf(true) }
    val initCleanCal = remember { Calendar.getInstance() }
    var cleaningCalYear by remember { mutableIntStateOf(initCleanCal.get(Calendar.YEAR)) }
    var cleaningCalMonth by remember { mutableIntStateOf(initCleanCal.get(Calendar.MONTH) + 1) }
    var cleaningSelectedDay by remember { mutableStateOf<Int?>(null) }
    var cleaningClientFilter by remember { mutableStateOf<String?>(null) }
    var cleaningLeaderFilter by remember { mutableStateOf<String?>(null) }
    var showCleaningPdfPreview by remember { mutableStateOf(false) }

    var editingServicePlan by remember { mutableStateOf<ServiceCleaningPlan?>(null) }
    var showServicePlanDialog by remember { mutableStateOf(false) }
    var servicePlanClientFilter by remember { mutableStateOf<String?>(null) }

    val reports = remember(snapshot.operationSupervisions, isScopedLeader, scopedClientIds, scopedClientNames, currentUserId, currentUserName) {
        snapshot.operationSupervisions.filter {
            matchesScopedService(it.clientId, it.clientName, it.assignedLeaderUid, it.leaderName)
        }
    }
    val scopedAttendance = remember(snapshot.workerAttendance, isScopedLeader, scopedClientIds, scopedClientNames, currentUserId, currentUserName) {
        snapshot.workerAttendance.filter {
            matchesScopedService(it.clientId, it.clientName, it.assignedLeaderUid, it.leaderName)
        }
    }
    val scopedCleaningSchedules = remember(snapshot.cleaningSchedules, isScopedLeader, scopedClientIds, scopedClientNames, currentUserId, currentUserName) {
        snapshot.cleaningSchedules.filter {
            matchesScopedService(it.clientId, it.clientName, it.assignedLeaderUid, it.leaderName)
        }
    }
    val scopedServicePlans = remember(snapshot.serviceCleaningPlans, isScopedLeader, scopedClientIds, scopedClientNames, currentUserId, currentUserName) {
        snapshot.serviceCleaningPlans.filter {
            matchesScopedService(it.clientId, it.clientName, it.assignedLeaderUid, it.leaderName)
        }
    }
    val filteredReports = remember(reports, statusFilter, searchQuery) {
        reports.filter {
            (statusFilter == null || it.statusEnum() == statusFilter) &&
                SearchUtils.matchesNormalized(searchQuery, it.clientName, it.leaderName, it.shift, it.checklistSummary, it.incidents)
        }
    }
    val avgAttendance = remember(reports) {
        if (reports.isEmpty()) 100 else reports.map { it.attendancePercent() }.average().toInt()
    }
    val criticalCount = reports.count { it.statusEnum() == SupervisionStatus.NOVEDAD_CRITICA }

    val companyAndLoanedWorkers = remember(snapshot.workers, snapshot.allWorkers, snapshot.workerLoans, company?.id) {
        val cid = company?.id.orEmpty()
        val loanedIds = snapshot.workerLoans
            .filter { it.isCurrentlyActive() && it.borrowingCompanyId == cid }
            .map { it.workerId }
            .toSet()
        (snapshot.workers.filter { it.isActive() } +
            snapshot.allWorkers.filter { it.isActive() && it.id in loanedIds })
            .distinctBy { it.id }
            .sortedBy { it.fullName }
    }

    val hiredLeadersPool = remember(companyAndLoanedWorkers) {
        companyAndLoanedWorkers.filter { it.isLeaderOrSupervisor() }.sortedBy { it.fullName }
    }

    Scaffold(
        floatingActionButton = {
            if (company != null) {
                FloatingActionButton(
                    onClick = {
                        when (selectedTab) {
                            0 -> { editingReport = null; showSupervisionDialog = true }
                            1 -> { editingAttendance = null; showAttendanceDialog = true }
                            2 -> { editingCleaning = null; showCleaningDialog = true }
                            else -> { editingServicePlan = null; showServicePlanDialog = true }
                        }
                    },
                    containerColor = NavyPrimary,
                    contentColor = Color.White,
                    modifier = Modifier
                        .testTag("ops_add_supervision_fab")
                        .spotlightTarget("ops_add_supervision_fab")
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = when (selectedTab) {
                            0 -> "Nuevo reporte de supervisión"
                            1 -> "Registrar entrada o salida"
                            2 -> "Nueva visita de líder"
                            else -> "Nuevo plan de limpieza del servicio"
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
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 12.dp,
                modifier = Modifier.spotlightTarget("ops_tabs_bar")
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Supervisión (${reports.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("ops_tab_supervision")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Asistencia (${scopedAttendance.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("ops_tab_attendance")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Visitas Líderes (${scopedCleaningSchedules.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("ops_tab_cleaning")
                )
                Tab(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    text = { Text("Limpieza Servicio (${scopedServicePlans.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("ops_tab_service_cleaning")
                )
            }

            if (isScopedLeader) {
                Surface(
                    color = CyanContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "Vista de Líder: mostrando únicamente tus ${scopedClients.size} servicio(s) asignado(s).",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanSecondary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            } else if (isOpsManager) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    FilledTonalButton(
                        onClick = { showAssignServicesDialog = true },
                        modifier = Modifier.testTag("ops_assign_leaders_button")
                    ) {
                        Icon(Icons.Rounded.HowToReg, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Asignar Servicios a Líderes")
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar por líder, cliente, trabajador o actividad...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("ops_search_input")
            )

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
                    val entries = scopedAttendance
                    val filteredEntries = remember(entries, attendanceClientFilter, searchQuery) {
                        entries.filter {
                            (attendanceClientFilter == null || it.clientName == attendanceClientFilter) &&
                                SearchUtils.matchesNormalized(searchQuery, it.workerName, it.workerCedula, it.clientName, it.leaderName, it.notes)
                        }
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

                2 -> {
                    val itemsList = scopedCleaningSchedules
                    val filteredItems = remember(itemsList, cleaningClientFilter, cleaningLeaderFilter, searchQuery) {
                        itemsList.filter {
                            (cleaningClientFilter == null || it.clientName == cleaningClientFilter) &&
                                (cleaningLeaderFilter == null || it.leaderName == cleaningLeaderFilter) &&
                                SearchUtils.matchesNormalized(
                                    searchQuery,
                                    it.clientName,
                                    it.leaderName,
                                    it.areaName,
                                    it.taskDescription,
                                    it.assignedOperatorNames,
                                    it.backupWorkerName,
                                    it.activityEnum().label,
                                    it.scheduledTimeRange
                                )
                        }
                    }
                    val activeCleaningYm = remember(cleaningCalYear, cleaningCalMonth) {
                        String.format(Locale.US, "%04d-%02d", cleaningCalYear, cleaningCalMonth)
                    }
                    val displayedCleaningItems = remember(filteredItems, cleaningViewCalendar, cleaningCalYear, cleaningCalMonth, cleaningSelectedDay) {
                        if (!cleaningViewCalendar) {
                            filteredItems
                        } else if (cleaningSelectedDay != null) {
                            val d = cleaningSelectedDay!!
                            val c = Calendar.getInstance().apply {
                                set(Calendar.YEAR, cleaningCalYear)
                                set(Calendar.MONTH, cleaningCalMonth - 1)
                                set(Calendar.DAY_OF_MONTH, d)
                            }
                            val dow = c.get(Calendar.DAY_OF_WEEK)
                            filteredItems.filter { cleaningItemMatchesDate(it, cleaningCalYear, cleaningCalMonth, d, dow) }
                        } else {
                            val prefix = String.format(Locale.US, "%04d-%02d-", cleaningCalYear, cleaningCalMonth)
                            filteredItems.filter { item ->
                                item.scheduledVisitDate.isBlank() ||
                                    item.scheduledVisitDate.startsWith(prefix) ||
                                    !Regex("^\\d{4}-\\d{2}-\\d{2}.*").matches(item.scheduledVisitDate)
                            }
                        }
                    }
                    val hasScheduledVisitsInCleaningMonth = remember(itemsList, activeCleaningYm) {
                        itemsList.any { it.scheduledVisitDate.startsWith("$activeCleaningYm-") }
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
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Cronograma de Limpieza, Cobertura y Rutas", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("Estructura de cliente, faltas/vacantes con Backup, calendario mensual y recorrido de visitas del Líder.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = cleaningViewCalendar,
                                        onClick = { cleaningViewCalendar = true },
                                        leadingIcon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        label = { Text("Calendario") },
                                        modifier = Modifier.testTag("cleaning_view_calendar")
                                    )
                                    FilterChip(
                                        selected = !cleaningViewCalendar,
                                        onClick = { cleaningViewCalendar = false },
                                        leadingIcon = { Icon(Icons.Rounded.FormatListBulleted, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        label = { Text("Lista") },
                                        modifier = Modifier.testTag("cleaning_view_list")
                                    )
                                    Button(
                                        onClick = { showGenerateLeaderDialog = true },
                                        enabled = company != null,
                                        modifier = Modifier.testTag("open_generate_leader_cleaning_button")
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Generar Mes (Líder)")
                                    }
                                    if (hasScheduledVisitsInCleaningMonth && company != null) {
                                        OutlinedButton(
                                            onClick = { showCleaningPdfPreview = true },
                                            modifier = Modifier.testTag("preview_cleaning_pdf_button")
                                        ) {
                                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Vista Previa PDF")
                                        }
                                        OutlinedButton(
                                            onClick = { confirmClearCleaningMonth = activeCleaningYm to cleaningLeaderFilter },
                                            modifier = Modifier.testTag("clear_cleaning_month_button")
                                        ) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = kalpeColors.danger)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Borrar $activeCleaningYm", color = kalpeColors.danger)
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiCard(
                                    title = "Faltas / Vacantes",
                                    value = "$uncoveredCount",
                                    subtitle = "${itemsList.count { it.backupWorkerName.isNotBlank() }} cubiertas c/ Backup",
                                    icon = Icons.Rounded.WarningAmber,
                                    accentColor = if (uncoveredCount > 0) kalpeColors.danger else kalpeColors.success,
                                    modifier = Modifier.weight(1f)
                                )
                                KpiCard(
                                    title = "Fin Sem. / Feriados",
                                    value = "$weekendHolidayCount",
                                    subtitle = "Sincronizado a Nómina",
                                    icon = Icons.Rounded.CleaningServices,
                                    accentColor = kalpeColors.navy,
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
                        if (cleaningViewCalendar) {
                            item {
                                CleaningMonthlyCalendarCard(
                                    year = cleaningCalYear,
                                    month1To12 = cleaningCalMonth,
                                    itemsList = filteredItems,
                                    selectedDay = cleaningSelectedDay,
                                    onChangeMonth = { y, m ->
                                        cleaningCalYear = y
                                        cleaningCalMonth = m
                                    },
                                    onSelectDay = { cleaningSelectedDay = it }
                                )
                            }
                            if (cleaningSelectedDay != null) {
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Visitas/tareas del día $cleaningSelectedDay/${String.format(Locale.US, "%02d", cleaningCalMonth)}/$cleaningCalYear (${displayedCleaningItems.size})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = kalpeColors.navy
                                        )
                                        OutlinedButton(onClick = { cleaningSelectedDay = null }) {
                                            Text("Ver todo el mes")
                                        }
                                    }
                                }
                            }
                        }
                        if (displayedCleaningItems.isEmpty()) {
                            item { ErpEmptyState(Icons.Rounded.CleaningServices, if (cleaningSelectedDay != null) "Sin visitas para este día" else "Sin actividades de limpieza programadas", "Pulsa 'Generar Mes (Líder)' o '+' para crear inspecciones, seguimientos y entregas de insumos.") }
                        } else {
                            items(displayedCleaningItems, key = { it.id }) { task ->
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
                                                    scheduledVisitDate = task.scheduledVisitDate,
                                                    activityType = task.activityEnum(),
                                                    selectedWeekdays = task.selectedWeekdays,
                                                    weeklyFrequencyCount = task.weeklyFrequencyCount,
                                                    monthlyFrequencyCount = task.monthlyFrequencyCount,
                                                    scheduledTimeRange = task.scheduledTimeRange,
                                                    estimatedTransitMinutes = task.estimatedTransitMinutes
                                                )
                                            )
                                        }
                                    },
                                    onOpenLeaderRoute = {
                                        val mode = if (task.leaderTransportEnum() == LeaderVisitTransportMode.TRANSPORTE_PUBLICO) "transit" else "driving"
                                        val compOrigin = GeoDistanceHelper.resolveCoordinates(
                                            explicitLat = company?.latitude ?: 0.0,
                                            explicitLng = company?.longitude ?: 0.0,
                                            mapsUrl = company?.mapsUrl.orEmpty(),
                                            address = company?.fiscalAddress.orEmpty(),
                                            name = company?.warehouseName.orEmpty()
                                        )
                                        GeoDistanceHelper.openGoogleMapsDirections(
                                            context = context,
                                            originAddress = company?.fiscalAddress.orEmpty(),
                                            originLat = compOrigin.latitude,
                                            originLng = compOrigin.longitude,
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

                else -> {
                    val filteredPlans = remember(scopedServicePlans, servicePlanClientFilter, searchQuery) {
                        scopedServicePlans.filter { p ->
                            (servicePlanClientFilter == null || p.clientName == servicePlanClientFilter) &&
                                SearchUtils.matchesNormalized(searchQuery, p.clientName, p.effectiveArea(), p.taskTitle, p.effectiveChecklist(), p.effectiveOperators(), p.leaderName)
                        }
                    }
                    val donePlans = scopedServicePlans.count { it.status.equals("CUMPLIDO", ignoreCase = true) }
                    var serviceCalMode by remember { mutableStateOf(ServiceCalendarMode.MONTH) }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("ops_service_cleaning_list"),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Column {
                                Text("Cronograma de Limpieza por Servicio", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    "Rutinas obligatorias que ejecutan los operarios de limpieza y mantenimiento en cada sede",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiCard("Tareas Totales", "${scopedServicePlans.size}", "Rutinas activas", Icons.Rounded.CleaningServices, NavyPrimary, Modifier.weight(1f))
                                KpiCard("Cumplidas", "$donePlans", "${scopedServicePlans.size - donePlans} pendientes", Icons.Rounded.Schedule, EmeraldSuccess, Modifier.weight(1f))
                            }
                        }
                        if (scopedClients.isNotEmpty()) {
                            item {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FilterChip(
                                        selected = servicePlanClientFilter == null,
                                        onClick = { servicePlanClientFilter = null },
                                        label = { Text("Todos (${scopedServicePlans.size})") }
                                    )
                                    scopedClients.take(15).forEach { cli ->
                                        FilterChip(
                                            selected = servicePlanClientFilter == cli.name,
                                            onClick = { servicePlanClientFilter = if (servicePlanClientFilter == cli.name) null else cli.name },
                                            label = { Text(cli.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                        )
                                    }
                                }
                            }
                        }
                        item(key = "service_cleaning_calendar_panel") {
                            ServiceCleaningCalendarPanel(
                                plans = filteredPlans,
                                company = company,
                                mode = serviceCalMode,
                                onSelectMode = { serviceCalMode = it },
                                onMarkCompleted = { plan, verifiedDate ->
                                    if (company != null) {
                                        onSaveServiceCleaningPlan(
                                            plan.id, company.id, plan.clientId, plan.clientName,
                                            plan.assignedLeaderUid, plan.leaderName, plan.effectiveArea(),
                                            plan.taskTitle, plan.effectiveChecklist(), plan.frequency,
                                            plan.daysOfWeek, plan.shift, plan.effectiveOperators(),
                                            plan.requiredSupplies, "CUMPLIDO", verifiedDate, plan.notes
                                        )
                                    }
                                },
                                onEditPlan = { plan ->
                                    editingServicePlan = plan
                                    showServicePlanDialog = true
                                },
                                onDeletePlan = onDeleteServiceCleaningPlan
                            )
                        }
                        if (serviceCalMode == ServiceCalendarMode.LIST) {
                        if (filteredPlans.isEmpty()) {
                            item {
                                ErpEmptyState(
                                    icon = Icons.Rounded.CleaningServices,
                                    title = "Sin cronograma de limpieza por servicio",
                                    subtitle = "Pulsa + para programar áreas, checklists, turnos e insumos de limpieza que deben cumplir los trabajadores."
                                )
                            }
                        } else {
                            items(filteredPlans, key = { it.id }) { plan ->
                                val (stBg, stFg) = when (plan.status.uppercase(Locale.ROOT)) {
                                    "CUMPLIDO" -> EmeraldContainer to EmeraldSuccess
                                    "EN_PROCESO" -> CyanContainer to CyanSecondary
                                    else -> AmberContainer to AmberTertiary
                                }
                                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("${plan.clientName} — ${plan.effectiveArea()}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                Text(plan.taskTitle, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                            }
                                            StatusPill(plan.status.ifBlank { "PENDIENTE" }, stBg, stFg)
                                        }
                                        if (plan.effectiveChecklist().isNotBlank()) {
                                            Text("Checklist: ${plan.effectiveChecklist()}", style = MaterialTheme.typography.bodySmall)
                                        }
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            StatusPill(plan.frequency.ifBlank { "DIARIA" }, NavyContainer, NavyPrimary)
                                            StatusPill(plan.daysOfWeek.ifBlank { "Lun-Vie" }, CyanContainer, CyanSecondary)
                                            StatusPill("Turno: ${plan.shift.ifBlank { "MAÑANA" }}", AmberContainer, AmberTertiary)
                                        }
                                        if (plan.effectiveOperators().isNotBlank()) {
                                            Text("Operarios: ${plan.effectiveOperators()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        if (plan.requiredSupplies.isNotBlank()) {
                                            Text("Insumos: ${plan.requiredSupplies}", style = MaterialTheme.typography.labelSmall, color = kalpeColors.slate)
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            val nextStatus = when (plan.status.uppercase(Locale.ROOT)) {
                                                "PENDIENTE" -> "EN_PROCESO"
                                                "EN_PROCESO" -> "CUMPLIDO"
                                                else -> "PENDIENTE"
                                            }
                                            Button(onClick = {
                                                if (company != null) {
                                                    onSaveServiceCleaningPlan(
                                                        plan.id, company.id, plan.clientId, plan.clientName,
                                                        plan.assignedLeaderUid, plan.leaderName, plan.effectiveArea(),
                                                        plan.taskTitle, plan.effectiveChecklist(), plan.frequency,
                                                        plan.daysOfWeek, plan.shift, plan.effectiveOperators(),
                                                        plan.requiredSupplies, nextStatus, BcvRateService.todayIso(), plan.notes
                                                    )
                                                }
                                            }) {
                                                Text(if (plan.status.equals("CUMPLIDO", ignoreCase = true)) "Reabrir" else "Marcar $nextStatus")
                                            }
                                            OutlinedButton(onClick = { editingServicePlan = plan; showServicePlanDialog = true }) { Text("Editar") }
                                            Spacer(Modifier.weight(1f))
                                            IconButton(onClick = { onDeleteServiceCleaningPlan(plan.id) }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar plan de limpieza", tint = kalpeColors.danger)
                                            }
                                        }
                                    }
                                }
                            }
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
            clients = scopedClients,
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
            clients = scopedClients,
            companyWorkers = snapshot.workers.filter { it.isActive() },
            allProjectWorkers = companyAndLoanedWorkers,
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
            clients = scopedClients,
            companyWorkers = snapshot.workers,
            allWorkers = companyAndLoanedWorkers,
            workerLoans = snapshot.workerLoans,
            allTransportTrips = snapshot.allTransportTrips,
            onDismiss = { showCleaningDialog = false },
            onSave = { input ->
                onSaveCleaningSchedule(company.id, input)
                showCleaningDialog = false
            }
        )
    }

    if (showServicePlanDialog && company != null) {
        ServiceCleaningPlanDialog(
            existing = editingServicePlan,
            clients = scopedClients,
            defaultLeaderUid = currentUserId,
            defaultLeaderName = currentUserName,
            onDismiss = { showServicePlanDialog = false },
            onSave = { cId, cName, lUid, lName, area, title, checklist, freq, days, shift, ops, supplies, status, notes ->
                onSaveServiceCleaningPlan(
                    editingServicePlan?.id, company.id, cId, cName, lUid, lName, area, title,
                    checklist, freq, days, shift, ops, supplies, status, BcvRateService.todayIso(), notes
                )
                showServicePlanDialog = false
            }
        )
    }

    if (showAssignServicesDialog && company != null) {
        AssignServicesToLeadersDialog(
            clients = snapshot.clients,
            workspaceMembers = workspaceMembers,
            onDismiss = { showAssignServicesDialog = false },
            onAssign = { clientId, leaderUid, leaderName ->
                onAssignLeaderToClient(clientId, leaderUid, leaderName, "")
            }
        )
    }

    if (showGenerateLeaderDialog && company != null) {
        val currentYm = String.format(Locale.US, "%04d-%02d", cleaningCalYear, cleaningCalMonth)
        GenerateCleaningLeaderScheduleDialog(
            company = company,
            activeCompanyId = company.id,
            initialYearMonth = currentYm,
            clients = scopedClients,
            workers = companyAndLoanedWorkers,
            workerLoans = snapshot.workerLoans,
            allTransportTrips = snapshot.allTransportTrips,
            existingSchedules = scopedCleaningSchedules,
            onDismiss = { showGenerateLeaderDialog = false },
            onGenerate = { leader, ym, sites, insp, follow, delivery, includeAdmin, weekdays, freq, perWeek, perMonth, adminDays, wknd, leaderWorker, mode, driver, overwrite ->
                onGenerateLeaderCleaningSchedule(
                    company.id,
                    leader,
                    ym,
                    sites,
                    insp,
                    follow,
                    delivery,
                    mode,
                    driver,
                    overwrite,
                    includeAdmin,
                    weekdays,
                    freq,
                    perWeek,
                    perMonth,
                    adminDays,
                    wknd,
                    leaderWorker
                )
                val parts = ym.split("-")
                parts.getOrNull(0)?.toIntOrNull()?.let { cleaningCalYear = it }
                parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..12 }?.let { cleaningCalMonth = it }
                cleaningSelectedDay = null
                cleaningViewCalendar = true
                showGenerateLeaderDialog = false
            },
            onClearMonth = { ym, leader ->
                showGenerateLeaderDialog = false
                confirmClearCleaningMonth = ym to leader
            }
        )
    }

    val clearCleaningTarget = confirmClearCleaningMonth
    if (clearCleaningTarget != null && company != null) {
        val (targetYm, targetLeader) = clearCleaningTarget
        val count = snapshot.cleaningSchedules.count {
            it.scheduledVisitDate.startsWith("$targetYm-") &&
                (targetLeader.isNullOrBlank() || it.leaderName.equals(targetLeader, ignoreCase = true))
        }
        AlertDialog(
            onDismissRequest = { confirmClearCleaningMonth = null },
            title = { Text("Borrar Visitas $targetYm") },
            text = {
                val scope = targetLeader?.takeIf { it.isNotBlank() }?.let { " del líder $it" } ?: ""
                Text("Se eliminarán $count visitas programadas en $targetYm$scope para volver a planificar.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearCleaningMonth(company.id, targetYm, targetLeader)
                        cleaningSelectedDay = null
                        confirmClearCleaningMonth = null
                    }
                ) {
                    Text("Borrar Mes")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCleaningMonth = null }) { Text("Cancelar") }
            }
        )
    }

    if (showCleaningPdfPreview && company != null) {
        val activeYm = String.format(Locale.US, "%04d-%02d", cleaningCalYear, cleaningCalMonth)
        val leaderLabel = cleaningLeaderFilter?.takeIf { it.isNotBlank() } ?: "Todos los Líderes"
        val pdfItems = snapshot.cleaningSchedules.filter {
            (it.scheduledVisitDate.startsWith("$activeYm-") || it.scheduledVisitDate.isBlank()) &&
                (cleaningLeaderFilter.isNullOrBlank() || it.leaderName.equals(cleaningLeaderFilter, ignoreCase = true)) &&
                (cleaningClientFilter.isNullOrBlank() || it.clientName.equals(cleaningClientFilter, ignoreCase = true))
        }.sortedWith(compareBy({ it.scheduledVisitDate }, { it.scheduledTimeRange }))
        com.kalpe.app.ui.components.PdfPreviewDialog(
            documentTitle = "Cronograma $activeYm — $leaderLabel",
            fileName = "Cronograma_${activeYm}_${leaderLabel.replace(Regex("[^A-Za-z0-9_-]"), "_")}.pdf",
            shareSubject = "Cronograma Mensual $activeYm ($leaderLabel)",
            buildPdf = { overrides ->
                com.kalpe.app.data.pdf.DepartmentPdfGenerator.buildCleaningSchedulePdf(
                    company = company,
                    clientLabel = "$leaderLabel ($activeYm)",
                    items = pdfItems,
                    context = context,
                    overrides = overrides
                )
            },
            onNotify = { /* handled cleanly by preview actions */ },
            onDismiss = { showCleaningPdfPreview = false }
        )
    }
}

@Composable
private fun SupervisionReportCard(report: OperationSupervision, onEdit: () -> Unit, onDelete: () -> Unit) {
    val st = report.statusEnum()
    val (bg, fg) = when (st) {
        SupervisionStatus.CONFORME -> kalpeColors.successContainer to kalpeColors.success
        SupervisionStatus.OBSERVACION -> kalpeColors.warningContainer to kalpeColors.warning
        SupervisionStatus.NOVEDAD_CRITICA -> kalpeColors.dangerContainer to kalpeColors.danger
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
                Text("$pct%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = if (pct >= 90) kalpeColors.success else kalpeColors.warning)
            }
            LinearProgressIndicator(progress = { (pct / 100f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(6.dp), color = if (pct >= 90) kalpeColors.success else kalpeColors.warning)
            if (report.checklistSummary.isNotBlank()) Text("Checklist: ${report.checklistSummary}", style = MaterialTheme.typography.bodySmall)
            if (report.incidents.isNotBlank()) Text("Novedades: ${report.incidents}", style = MaterialTheme.typography.bodySmall, color = kalpeColors.danger)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                OutlinedButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Editar")
                }
                Spacer(Modifier.width(6.dp))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar reporte", tint = kalpeColors.danger)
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
        AttendanceStatus.PRESENTE -> kalpeColors.successContainer to kalpeColors.success
        AttendanceStatus.BACKUP_CUBIERTO -> kalpeColors.slateContainer to kalpeColors.slate
        AttendanceStatus.RETARDO, AttendanceStatus.PERMISO -> kalpeColors.warningContainer to kalpeColors.warning
        AttendanceStatus.AUSENTE -> kalpeColors.dangerContainer to kalpeColors.danger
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
                    StatusPill("Backup • Contratado: ${entry.workerCompanyName.ifBlank { "Empresa Origen" }}", CyanContainer, CyanSecondary)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (entry.checkOutTime.isBlank()) Button(onClick = onQuickCheckOut) { Text("Marcar Salida") }
                OutlinedButton(onClick = onEdit) { Text("Editar") }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar asistencia", tint = kalpeColors.danger)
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
        CleaningTaskStatus.EJECUTADO -> kalpeColors.successContainer to kalpeColors.success
        CleaningTaskStatus.EN_PROCESO -> kalpeColors.slateContainer to kalpeColors.slate
        CleaningTaskStatus.PENDIENTE -> kalpeColors.warningContainer to kalpeColors.warning
    }
    val (covBg, covFg) = when (cov) {
        CleaningCoverageStatus.ASIGNADO -> kalpeColors.successContainer to kalpeColors.success
        CleaningCoverageStatus.FALTA_CUBIERTA_BACKUP, CleaningCoverageStatus.VACANTE_CUBIERTA_BACKUP -> kalpeColors.slateContainer to kalpeColors.slate
        CleaningCoverageStatus.FALTA_NO_CUBIERTA, CleaningCoverageStatus.VACANTE_NO_CUBIERTA -> kalpeColors.dangerContainer to kalpeColors.danger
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
                StatusPill(
                    label = item.activityEnum().label,
                    containerColor = if (item.activityEnum() == CleaningActivityType.ADMINISTRATIVO) AmberContainer else NavyContainer,
                    contentColor = if (item.activityEnum() == CleaningActivityType.ADMINISTRATIVO) AmberTertiary else NavyPrimary
                )
                StatusPill(cov.label, covBg, covFg)
                StatusPill(item.frequencyEnum().label, NavyContainer, NavyPrimary)
                if (item.workWeekends) StatusPill("Fines de Semana", AmberContainer, AmberTertiary)
                if (item.workHolidays) StatusPill("Feriados", AmberContainer, AmberTertiary)
                if (item.scheduledVisitDate.isNotBlank()) StatusPill("Visita: ${item.scheduledVisitDate}", CyanContainer, CyanSecondary)
                if (item.scheduledTimeRange.isNotBlank()) StatusPill(item.scheduledTimeRange, EmeraldContainer, EmeraldSuccess)
                if (item.estimatedTransitMinutes > 0) StatusPill("Traslado ~${item.estimatedTransitMinutes}m", CyanContainer, CyanSecondary)
            }
            if (clientSite != null && clientSite.totalStaffCount() > 0) {
                Text("Estructura: ${clientSite.operatorCount} Op. • ${clientSite.utilityCount} Util. • ${clientSite.vacationerCount} Vac.", style = MaterialTheme.typography.labelSmall, color = kalpeColors.navy)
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
            Text(transportDesc, style = MaterialTheme.typography.labelSmall, color = kalpeColors.slate)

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
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar tarea de limpieza", tint = kalpeColors.danger)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServiceCleaningPlanDialog(
    existing: ServiceCleaningPlan?,
    clients: List<ClientSite>,
    defaultLeaderUid: String,
    defaultLeaderName: String,
    onDismiss: () -> Unit,
    onSave: (
        clientId: String,
        clientName: String,
        assignedLeaderUid: String,
        leaderName: String,
        areaZone: String,
        taskTitle: String,
        taskChecklist: String,
        frequency: String,
        daysOfWeek: String,
        shift: String,
        assignedOperators: String,
        requiredSupplies: String,
        status: String,
        notes: String
    ) -> Unit
) {
    var selectedClient by remember {
        mutableStateOf(
            clients.firstOrNull { it.id == existing?.clientId || it.name.equals(existing?.clientName, ignoreCase = true) }
                ?: clients.firstOrNull()
        )
    }
    var clientNameManual by remember { mutableStateOf(existing?.clientName ?: selectedClient?.name.orEmpty()) }
    var areaZone by remember { mutableStateOf(existing?.effectiveArea() ?: "") }
    var taskTitle by remember { mutableStateOf(existing?.taskTitle ?: "") }
    var taskChecklist by remember { mutableStateOf(existing?.effectiveChecklist() ?: "") }
    var frequency by remember { mutableStateOf(existing?.frequency?.ifBlank { "DIARIA" } ?: "DIARIA") }
    var daysOfWeek by remember { mutableStateOf(existing?.daysOfWeek?.ifBlank { "Lun-Vie" } ?: "Lun-Vie") }
    var shift by remember { mutableStateOf(existing?.shift?.ifBlank { "MAÑANA" } ?: "MAÑANA") }
    var assignedOperators by remember { mutableStateOf(existing?.effectiveOperators() ?: "") }
    var requiredSupplies by remember { mutableStateOf(existing?.requiredSupplies ?: "") }
    var status by remember { mutableStateOf(existing?.status?.ifBlank { "PENDIENTE" } ?: "PENDIENTE") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nuevo Plan de Limpieza del Servicio" else "Editar Plan de Limpieza") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (clients.isNotEmpty()) {
                    Text("Servicio / Sede:", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        clients.take(15).forEach { cli ->
                            FilterChip(
                                selected = selectedClient?.id == cli.id,
                                onClick = { selectedClient = cli; clientNameManual = cli.name },
                                label = { Text(cli.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = clientNameManual,
                    onValueChange = { clientNameManual = it },
                    label = { Text("Cliente / Servicio *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = areaZone,
                    onValueChange = { areaZone = it },
                    label = { Text("Área / Zona * (Ej. Baños, Pasillos, Recepción)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = taskTitle,
                    onValueChange = { taskTitle = it },
                    label = { Text("Tarea de Limpieza *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = taskChecklist,
                    onValueChange = { taskChecklist = it },
                    label = { Text("Checklist paso a paso para operarios") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Frecuencia:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("DIARIA", "INTERDIARIA", "SEMANAL", "QUINCENAL", "MENSUAL").forEach { f ->
                        FilterChip(selected = frequency == f, onClick = { frequency = f }, label = { Text(f) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = daysOfWeek, onValueChange = { daysOfWeek = it }, label = { Text("Días") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = shift, onValueChange = { shift = it }, label = { Text("Turno") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = assignedOperators,
                    onValueChange = { assignedOperators = it },
                    label = { Text("Trabajadores de Limpieza Asignados") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = requiredSupplies,
                    onValueChange = { requiredSupplies = it },
                    label = { Text("Insumos / Equipos requeridos") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val c = selectedClient
                    onSave(
                        c?.id.orEmpty(),
                        clientNameManual.trim(),
                        c?.assignedLeaderUid?.ifBlank { defaultLeaderUid } ?: defaultLeaderUid,
                        c?.assignedLeaderName?.ifBlank { defaultLeaderName } ?: defaultLeaderName,
                        areaZone.trim(),
                        taskTitle.trim(),
                        taskChecklist.trim(),
                        frequency,
                        daysOfWeek.trim(),
                        shift.trim(),
                        assignedOperators.trim(),
                        requiredSupplies.trim(),
                        status,
                        notes.trim()
                    )
                },
                enabled = clientNameManual.trim().length >= 2 && areaZone.trim().length >= 2 && taskTitle.trim().length >= 2
            ) { Text("Guardar Plan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssignServicesToLeadersDialog(
    clients: List<ClientSite>,
    workspaceMembers: List<WorkspaceMember>,
    onDismiss: () -> Unit,
    onAssign: (clientId: String, leaderUid: String, leaderName: String) -> Unit
) {
    var selectedLeader by remember { mutableStateOf(workspaceMembers.firstOrNull { it.roleCode.equals("OPERACIONES", ignoreCase = true) } ?: workspaceMembers.firstOrNull()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Asignar Servicios a Líderes", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Selecciona un usuario Líder y toca los servicios que supervisará. Los líderes solo verán sus servicios asignados.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (workspaceMembers.isEmpty()) {
                    Text("No hay usuarios del equipo sincronizados aún en este proyecto.", style = MaterialTheme.typography.bodySmall, color = AmberTertiary)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        workspaceMembers.forEach { m ->
                            FilterChip(
                                selected = selectedLeader?.uid == m.uid,
                                onClick = { selectedLeader = m },
                                label = { Text("${m.displayName.ifBlank { m.email.substringBefore('@') }} (${m.roleCode})") }
                            )
                        }
                    }
                    clients.forEach { cli ->
                        val isAssignedToSelected = selectedLeader != null && cli.assignedLeaderUid == selectedLeader!!.uid
                        Surface(
                            onClick = {
                                val target = selectedLeader ?: return@Surface
                                if (isAssignedToSelected) {
                                    onAssign(cli.id, "", "")
                                } else {
                                    onAssign(cli.id, target.uid, target.displayName.ifBlank { target.email.substringBefore('@') })
                                }
                            },
                            shape = MaterialTheme.shapes.small,
                            color = if (isAssignedToSelected) EmeraldContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cli.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (cli.assignedLeaderName.isNotBlank()) "Líder actual: ${cli.assignedLeaderName}" else "Sin líder asignado",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    if (isAssignedToSelected) "Asignado ✓" else "Asignar",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isAssignedToSelected) EmeraldSuccess else NavyPrimary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Listo") } }
    )
}
