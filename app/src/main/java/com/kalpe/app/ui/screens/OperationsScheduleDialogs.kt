package com.kalpe.app.ui.screens

import com.kalpe.app.ui.theme.kalpeColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.AttendanceStatus
import com.kalpe.app.data.model.CleaningActivityType
import com.kalpe.app.data.model.CleaningCoverageStatus
import com.kalpe.app.data.model.CleaningFrequency
import com.kalpe.app.data.model.CleaningScheduleItem
import com.kalpe.app.data.model.CleaningTaskStatus
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.LeaderVisitTransportMode
import com.kalpe.app.data.model.OperationSupervision
import com.kalpe.app.data.model.SupervisionStatus
import com.kalpe.app.data.model.TransportTrip
import com.kalpe.app.data.model.TransportTripStatus
import com.kalpe.app.data.model.Worker
import com.kalpe.app.data.model.WorkerAttendanceEntry
import com.kalpe.app.data.model.WorkerLoan
import com.kalpe.app.data.network.BcvRateService
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CleaningScheduleDialogInput(
    val existingId: String?,
    val clientId: String,
    val clientName: String,
    val leaderName: String,
    val areaZone: String,
    val taskDescription: String,
    val frequency: CleaningFrequency,
    val scheduledDays: String,
    val shift: String,
    val assignedWorkers: String,
    val status: CleaningTaskStatus,
    val notes: String,
    val coverageStatus: CleaningCoverageStatus,
    val backupWorkerName: String,
    val workWeekends: Boolean,
    val workHolidays: Boolean,
    val leaderVisitMode: LeaderVisitTransportMode,
    val leaderDriverName: String,
    val scheduledVisitDate: String,
    val activityType: CleaningActivityType = CleaningActivityType.INSPECCION,
    val selectedWeekdays: List<Int> = listOf(1, 2, 3, 4, 5),
    val weeklyFrequencyCount: Int = 1,
    val monthlyFrequencyCount: Int = 4,
    val scheduledTimeRange: String = "",
    val estimatedTransitMinutes: Int = 0
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SupervisionEditorDialog(
    existing: OperationSupervision?,
    clients: List<ClientSite>,
    workers: List<Worker>,
    onDismiss: () -> Unit,
    onSave: (String?, String, String, String, String, String, String, Int, Int, SupervisionStatus, String, String, String) -> Unit
) {
    var selectedClient by remember { mutableStateOf(clients.firstOrNull { it.id == existing?.clientId }) }
    var showClientMenu by remember { mutableStateOf(false) }
    var clientSearch by remember { mutableStateOf("") }
    var clientName by remember { mutableStateOf(existing?.clientName ?: "") }

    val leaderPool = remember(workers) {
        workers.filter { it.isActive() && it.isLeaderOrSupervisor() }.sortedBy { it.fullName }
    }
    var selectedLeader by remember {
        mutableStateOf(leaderPool.firstOrNull { it.fullName.equals(existing?.leaderName, ignoreCase = true) })
    }
    var showLeaderMenu by remember { mutableStateOf(false) }
    var leaderSearch by remember { mutableStateOf("") }
    var leaderName by remember { mutableStateOf(existing?.leaderName ?: "") }
    var leaderPhone by remember { mutableStateOf(existing?.leaderPhone ?: "") }

    var reportDate by remember { mutableStateOf(existing?.reportDate?.ifBlank { BcvRateService.todayIso() } ?: BcvRateService.todayIso()) }
    var shift by remember { mutableStateOf(existing?.shift?.ifBlank { "Diurno" } ?: "Diurno") }
    var assignedText by remember { mutableStateOf((existing?.assignedOperators ?: 4).toString()) }
    var presentText by remember { mutableStateOf((existing?.presentOperators ?: 4).toString()) }
    var status by remember { mutableStateOf(existing?.statusEnum() ?: SupervisionStatus.CONFORME) }
    var checklist by remember { mutableStateOf(existing?.checklistSummary ?: "") }
    var incidents by remember { mutableStateOf(existing?.incidents ?: "") }
    var actionsTaken by remember { mutableStateOf(existing?.actionsTaken ?: "") }

    val filteredClients = remember(clients, clientSearch) {
        clients.filter { SearchUtils.matchesNormalized(clientSearch, it.name, it.address, it.assignedLeaderName) }
    }
    val filteredLeaders = remember(leaderPool, leaderSearch) {
        leaderPool.filter { SearchUtils.matchesNormalized(leaderSearch, it.fullName, it.cedula, it.role, it.workCenter) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nuevo Reporte de Supervisión" else "Editar Supervisión") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (clients.isNotEmpty()) {
                    Box {
                        OutlinedButton(onClick = { showClientMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(selectedClient?.name ?: "Elegir Estructura / Cliente", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = showClientMenu, onDismissRequest = { showClientMenu = false }) {
                            OutlinedTextField(
                                value = clientSearch,
                                onValueChange = { clientSearch = it },
                                placeholder = { Text("Buscar estructura o líder...") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            filteredClients.take(40).forEach { c ->
                                DropdownMenuItem(
                                    text = { Text(c.name) },
                                    onClick = {
                                        selectedClient = c
                                        clientName = c.name
                                        if (c.assignedLeaderName.isNotBlank()) {
                                            leaderName = c.assignedLeaderName
                                            selectedLeader = leaderPool.firstOrNull {
                                                it.id == c.assignedLeaderWorkerId || it.fullName.equals(c.assignedLeaderName, ignoreCase = true)
                                            }
                                        }
                                        if (c.totalStaffCount() > 0) {
                                            assignedText = c.totalStaffCount().toString()
                                            presentText = c.totalStaffCount().toString()
                                        }
                                        showClientMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(value = clientName, onValueChange = { clientName = it }, label = { Text("Estructura / Servicio *") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                if (leaderPool.isNotEmpty()) {
                    Box {
                        OutlinedButton(onClick = { showLeaderMenu = true }, modifier = Modifier.fillMaxWidth().testTag("ops_leader_dropdown")) {
                            Text(
                                text = selectedLeader?.let { "Líder: ${it.fullName} (${it.role})" } ?: leaderName.ifBlank { "Seleccionar Líder / Supervisor *" },
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = showLeaderMenu, onDismissRequest = { showLeaderMenu = false }) {
                            OutlinedTextField(
                                value = leaderSearch,
                                onValueChange = { leaderSearch = it },
                                placeholder = { Text("Buscar líder o supervisor...") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            filteredLeaders.take(50).forEach { w ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(w.fullName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${w.role} • ${w.formattedShift()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    },
                                    onClick = { selectedLeader = w; leaderName = w.fullName; showLeaderMenu = false }
                                )
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = leaderName, onValueChange = { leaderName = it }, label = { Text("Líder asignado *") }, singleLine = true, modifier = Modifier.weight(1.3f))
                    OutlinedTextField(value = leaderPhone, onValueChange = { leaderPhone = it }, label = { Text("Teléfono") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = reportDate, onValueChange = { reportDate = it }, label = { Text("Fecha") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(value = shift, onValueChange = { shift = it }, label = { Text("Turno") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = assignedText, onValueChange = { assignedText = it.filter(Char::isDigit) }, label = { Text("Asignados") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = presentText, onValueChange = { presentText = it.filter(Char::isDigit) }, label = { Text("Presentes") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SupervisionStatus.entries.forEach { st ->
                        FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.label) })
                    }
                }
                OutlinedTextField(value = checklist, onValueChange = { checklist = it }, label = { Text("Checklist de calidad / insumos / uniformes") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = incidents, onValueChange = { incidents = it }, label = { Text("Novedades / Incidencias") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = actionsTaken, onValueChange = { actionsTaken = it }, label = { Text("Acciones correctivas") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        existing?.id, leaderName, leaderPhone, selectedClient?.id.orEmpty(), clientName,
                        reportDate, shift, assignedText.toIntOrNull() ?: 0, presentText.toIntOrNull() ?: 0,
                        status, checklist, incidents, actionsTaken
                    )
                },
                enabled = leaderName.trim().length >= 2 && clientName.trim().length >= 2
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttendanceEditorDialog(
    existing: WorkerAttendanceEntry?,
    clients: List<ClientSite>,
    companyWorkers: List<Worker>,
    allProjectWorkers: List<Worker>,
    defaultCompanyName: String,
    onDismiss: () -> Unit,
    onSave: (String?, String, String, String, String, Boolean, String, String, String, String, String, String, AttendanceStatus, String) -> Unit
) {
    val nowTime = remember { SimpleDateFormat("HH:mm", Locale.US).format(Date()) }
    var isBackup by remember { mutableStateOf(existing?.isBackup ?: false) }
    val selectableWorkers = remember(isBackup, companyWorkers, allProjectWorkers) {
        (if (isBackup) allProjectWorkers else companyWorkers).sortedBy { it.fullName }
    }
    var selectedWorker by remember { mutableStateOf(selectableWorkers.firstOrNull { it.id == existing?.workerId }) }
    var showWorkerMenu by remember { mutableStateOf(false) }
    var workerSearch by remember { mutableStateOf("") }
    var workerName by remember { mutableStateOf(existing?.workerName ?: "") }
    var workerCedula by remember { mutableStateOf(existing?.workerCedula ?: "") }
    var hiringCompany by remember { mutableStateOf(existing?.workerCompanyName?.ifBlank { defaultCompanyName } ?: defaultCompanyName) }

    var selectedClient by remember { mutableStateOf(clients.firstOrNull { it.id == existing?.clientId }) }
    var showClientMenu by remember { mutableStateOf(false) }
    var clientSearch by remember { mutableStateOf("") }
    var clientName by remember { mutableStateOf(existing?.clientName ?: "") }
    var leaderName by remember { mutableStateOf(existing?.leaderName ?: "") }

    val filteredWorkers = remember(selectableWorkers, workerSearch) {
        selectableWorkers.filter { SearchUtils.matchesNormalized(workerSearch, it.fullName, it.cedula, it.role, it.companyName, it.workCenter) }
    }
    val filteredClients = remember(clients, clientSearch) {
        clients.filter { SearchUtils.matchesNormalized(clientSearch, it.name, it.address, it.assignedLeaderName) }
    }

    var attendanceDate by remember { mutableStateOf(existing?.attendanceDate?.ifBlank { BcvRateService.todayIso() } ?: BcvRateService.todayIso()) }
    var checkInTime by remember { mutableStateOf(existing?.checkInTime?.ifBlank { nowTime } ?: nowTime) }
    var checkOutTime by remember { mutableStateOf(existing?.checkOutTime ?: "") }
    var status by remember { mutableStateOf(existing?.statusEnum() ?: AttendanceStatus.PRESENTE) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Registrar Entrada / Salida" else "Editar Asistencia") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = kalpeColors.slateContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = isBackup,
                            onCheckedChange = {
                                isBackup = it
                                if (it) status = AttendanceStatus.BACKUP_CUBIERTO
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Cobertura por Personal Backup / Préstamo", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text("Permite elegir personal de cualquier empresa manteniendo su empresa contratante.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                if (selectableWorkers.isNotEmpty()) {
                    Box {
                        OutlinedButton(onClick = { showWorkerMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(selectedWorker?.let { "${it.fullName} (${it.companyName.ifBlank { defaultCompanyName }})" } ?: "Seleccionar Operario / Backup *", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = showWorkerMenu, onDismissRequest = { showWorkerMenu = false }) {
                            OutlinedTextField(
                                value = workerSearch,
                                onValueChange = { workerSearch = it },
                                placeholder = { Text("Buscar por nombre, cédula o cargo...") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            filteredWorkers.take(50).forEach { w ->
                                DropdownMenuItem(
                                    text = { Text("${w.fullName} • ${w.role} • ${w.companyName.ifBlank { defaultCompanyName }}") },
                                    onClick = {
                                        selectedWorker = w
                                        workerName = w.fullName
                                        workerCedula = w.cedula
                                        hiringCompany = w.companyName.ifBlank { defaultCompanyName }
                                        showWorkerMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(value = workerName, onValueChange = { workerName = it }, label = { Text("Trabajador *") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                if (clients.isNotEmpty()) {
                    Box {
                        OutlinedButton(onClick = { showClientMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(selectedClient?.name ?: "Estructura / Servicio cubierto *", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = showClientMenu, onDismissRequest = { showClientMenu = false }) {
                            OutlinedTextField(
                                value = clientSearch,
                                onValueChange = { clientSearch = it },
                                placeholder = { Text("Buscar estructura...") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            filteredClients.take(40).forEach { c ->
                                DropdownMenuItem(
                                    text = { Text(c.name) },
                                    onClick = {
                                        selectedClient = c
                                        clientName = c.name
                                        if (c.assignedLeaderName.isNotBlank()) leaderName = c.assignedLeaderName
                                        showClientMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(value = clientName, onValueChange = { clientName = it }, label = { Text("Servicio / Estructura *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = leaderName, onValueChange = { leaderName = it }, label = { Text("Líder que supervisa") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = attendanceDate, onValueChange = { attendanceDate = it }, label = { Text("Fecha") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(value = checkInTime, onValueChange = { checkInTime = it }, label = { Text("Entrada") }, singleLine = true, modifier = Modifier.weight(0.9f))
                    OutlinedTextField(value = checkOutTime, onValueChange = { checkOutTime = it }, label = { Text("Salida") }, singleLine = true, modifier = Modifier.weight(0.9f))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AttendanceStatus.entries.forEach { st ->
                        FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.label) })
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Observaciones") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        existing?.id, selectedWorker?.id.orEmpty(), workerCedula, workerName,
                        hiringCompany, isBackup, selectedClient?.id.orEmpty(), clientName, leaderName,
                        attendanceDate, checkInTime, checkOutTime, status, notes
                    )
                },
                enabled = workerName.trim().length >= 2 && clientName.trim().length >= 2
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CleaningScheduleEditorDialog(
    existing: CleaningScheduleItem?,
    activeCompanyId: String,
    clients: List<ClientSite>,
    companyWorkers: List<Worker>,
    allWorkers: List<Worker>,
    workerLoans: List<WorkerLoan>,
    allTransportTrips: List<TransportTrip> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (CleaningScheduleDialogInput) -> Unit
) {
    var selectedClient by remember { mutableStateOf(clients.firstOrNull { it.id == existing?.clientId }) }
    var showClientMenu by remember { mutableStateOf(false) }
    var clientSearch by remember { mutableStateOf("") }
    var clientName by remember { mutableStateOf(existing?.clientName ?: "") }

    val availableStaff = remember(activeCompanyId, companyWorkers, allWorkers, workerLoans) {
        val loanedWorkerIds = workerLoans
            .filter { it.isCurrentlyActive() && it.borrowingCompanyId == activeCompanyId }
            .map { it.workerId }
            .toSet()
        (companyWorkers.filter { it.isActive() } + allWorkers.filter { it.isActive() && it.id in loanedWorkerIds })
            .distinctBy { it.id }
            .sortedBy { it.fullName }
    }
    val strictLeadersPool = remember(availableStaff) {
        availableStaff.filter { it.isLeaderOrSupervisor() }.sortedBy { it.fullName }
    }
    val choferesPool = remember(availableStaff, workerLoans, activeCompanyId, allWorkers, allTransportTrips) {
        val busyDrivers = allTransportTrips
            .filter { it.statusEnum().occupiesResources() }
            .map { it.driverName.trim().lowercase(Locale.ROOT) }
            .toSet()
        val allById = allWorkers.associateBy { it.id }
        val native = availableStaff.filter { it.role.contains("CHOFER", ignoreCase = true) }.map { it.fullName }
        val loaned = workerLoans.filter { loan ->
            loan.isCurrentlyActive() && loan.borrowingCompanyId == activeCompanyId &&
                (loan.workerRole.contains("CHOFER", ignoreCase = true) ||
                    allById[loan.workerId]?.role?.contains("CHOFER", ignoreCase = true) == true)
        }.map { it.workerName }
        (native + loaned)
            .distinct()
            .filter { it.trim().lowercase(Locale.ROOT) !in busyDrivers }
    }

    var showLeaderMenu by remember { mutableStateOf(false) }
    var leaderSearch by remember { mutableStateOf("") }
    var leaderName by remember { mutableStateOf(existing?.leaderName ?: "") }
    var activityType by remember { mutableStateOf(existing?.activityEnum() ?: CleaningActivityType.INSPECCION) }
    var areaZone by remember { mutableStateOf(existing?.areaName ?: "") }
    var taskDesc by remember { mutableStateOf(existing?.taskDescription ?: "") }
    var frequency by remember { mutableStateOf(existing?.frequencyEnum() ?: CleaningFrequency.DIARIA) }
    var selectedWeekdays by remember {
        mutableStateOf(existing?.selectedWeekdays?.filter { it in 1..7 }?.ifEmpty { listOf(1, 2, 3, 4, 5) } ?: listOf(1, 2, 3, 4, 5))
    }
    var weeklyCountText by remember { mutableStateOf((existing?.weeklyFrequencyCount ?: 1).toString()) }
    var monthlyCountText by remember { mutableStateOf((existing?.monthlyFrequencyCount ?: 4).toString()) }
    var days by remember { mutableStateOf(existing?.dayOfWeek?.ifBlank { "Lun-Vie" } ?: "Lun-Vie") }
    var shift by remember { mutableStateOf(existing?.shift?.ifBlank { "07:00 - 16:00" } ?: "07:00 - 16:00") }
    var scheduledTimeRange by remember { mutableStateOf(existing?.scheduledTimeRange ?: "") }
    var assignedOps by remember { mutableStateOf(existing?.assignedOperatorNames ?: "") }
    var coverageStatus by remember { mutableStateOf(existing?.coverageEnum() ?: CleaningCoverageStatus.ASIGNADO) }
    var backupWorkerName by remember { mutableStateOf(existing?.backupWorkerName ?: "") }
    var showBackupMenu by remember { mutableStateOf(false) }
    var backupSearch by remember { mutableStateOf("") }
    var workWeekends by remember { mutableStateOf(existing?.workWeekends ?: false) }
    var workHolidays by remember { mutableStateOf(existing?.workHolidays ?: false) }
    var leaderVisitMode by remember { mutableStateOf(existing?.leaderTransportEnum() ?: LeaderVisitTransportMode.TRANSPORTE_PUBLICO) }
    var leaderDriverName by remember { mutableStateOf(existing?.leaderDriverName ?: "") }
    var showChoferMenu by remember { mutableStateOf(false) }
    var driverSearch by remember { mutableStateOf("") }
    var scheduledVisitDate by remember { mutableStateOf(existing?.scheduledVisitDate?.ifBlank { BcvRateService.todayIso() } ?: BcvRateService.todayIso()) }
    var status by remember { mutableStateOf(existing?.statusEnum() ?: CleaningTaskStatus.PENDIENTE) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var showOpPickerMenu by remember { mutableStateOf(false) }
    var opSearch by remember { mutableStateOf("") }

    val filteredClients = remember(clients, clientSearch) {
        clients.filter { SearchUtils.matchesNormalized(clientSearch, it.name, it.address, it.assignedLeaderName) }
    }
    val filteredLeaders = remember(strictLeadersPool, leaderSearch) {
        strictLeadersPool.filter { SearchUtils.matchesNormalized(leaderSearch, it.fullName, it.cedula, it.role, it.workCenter) }
    }
    val filteredOps = remember(availableStaff, opSearch) {
        availableStaff.filter { SearchUtils.matchesNormalized(opSearch, it.fullName, it.cedula, it.role, it.workCenter) }
    }
    val filteredBackups = remember(allWorkers, backupSearch) {
        allWorkers.filter { it.isActive() && SearchUtils.matchesNormalized(backupSearch, it.fullName, it.cedula, it.role, it.companyName) }
    }
    val filteredDrivers = remember(choferesPool, driverSearch) {
        choferesPool.filter { SearchUtils.matchesNormalized(driverSearch, it) }
    }
    val weekdayLabels = remember { listOf(1 to "Lun", 2 to "Mar", 3 to "Mié", 4 to "Jue", 5 to "Vie", 6 to "Sáb", 7 to "Dom") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Cronograma Operativo y Limpieza" else "Editar Actividad Operativa") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Tipo de Actividad:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CleaningActivityType.entries.forEach { at ->
                        FilterChip(
                            selected = activityType == at,
                            onClick = {
                                activityType = at
                                if (at == CleaningActivityType.ADMINISTRATIVO && clientName.isBlank()) {
                                    clientName = "OFICINA PRINCIPAL"
                                    areaZone = "Administración / Documentación"
                                    if (taskDesc.isBlank()) {
                                        taskDesc = "Gestión administrativa, reportes, recaudos y actas"
                                    }
                                }
                            },
                            label = { Text(at.label) }
                        )
                    }
                }

                if (clients.isNotEmpty() && activityType != CleaningActivityType.ADMINISTRATIVO) {
                    Box {
                        OutlinedButton(onClick = { showClientMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(selectedClient?.name ?: "Seleccionar Estructura / Cliente *", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = showClientMenu, onDismissRequest = { showClientMenu = false }) {
                            OutlinedTextField(
                                value = clientSearch,
                                onValueChange = { clientSearch = it },
                                placeholder = { Text("Buscar cliente o estructura...") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            filteredClients.take(40).forEach { c ->
                                DropdownMenuItem(
                                    text = { Text("${c.name} (${c.workStartTime}-${c.workEndTime})") },
                                    onClick = {
                                        selectedClient = c
                                        clientName = c.name
                                        if (c.assignedLeaderName.isNotBlank()) leaderName = c.assignedLeaderName
                                        shift = "${c.workStartTime}-${c.workEndTime}"
                                        if (c.isInterdiario) frequency = CleaningFrequency.INTERDIARIA
                                        if (assignedOps.isBlank()) {
                                            val matchedWorkers = availableStaff.filter {
                                                it.workCenter.contains(c.name, ignoreCase = true) || c.name.contains(it.workCenter.takeIf(String::isNotBlank) ?: "---", ignoreCase = true)
                                            }.map { it.fullName }
                                            if (matchedWorkers.isNotEmpty()) assignedOps = matchedWorkers.joinToString(", ")
                                        }
                                        showClientMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
                selectedClient?.let { cl ->
                    Surface(shape = RoundedCornerShape(8.dp), color = kalpeColors.navyContainer.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Estructura: ${cl.operatorCount} Op. • ${cl.utilityCount} Util. • Horario ${cl.workStartTime}-${cl.workEndTime} • Líder: ${cl.assignedLeaderName.ifBlank { "Por asignar" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.navy,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                OutlinedTextField(value = clientName, onValueChange = { clientName = it }, label = { Text("Cliente / Sede / Oficina *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (strictLeadersPool.isNotEmpty()) {
                    Box {
                        OutlinedButton(onClick = { showLeaderMenu = true }, modifier = Modifier.fillMaxWidth().testTag("cleaning_editor_leader_picker")) {
                            Text(leaderName.ifBlank { "Líder / Supervisor (solo cargos de mando)" }, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = showLeaderMenu, onDismissRequest = { showLeaderMenu = false }) {
                            OutlinedTextField(
                                value = leaderSearch,
                                onValueChange = { leaderSearch = it },
                                placeholder = { Text("Buscar líder o coordinador...") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            filteredLeaders.take(40).forEach { w ->
                                DropdownMenuItem(
                                    text = { Text("${w.fullName} (${w.role} • ${w.formattedShift()})") },
                                    onClick = {
                                        leaderName = w.fullName
                                        if (shift.isBlank()) shift = w.formattedShift()
                                        showLeaderMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(value = leaderName, onValueChange = { leaderName = it }, label = { Text("Líder asignado") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = areaZone, onValueChange = { areaZone = it }, label = { Text("Área / Zona (ej. Pasillos, Oficina) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = taskDesc, onValueChange = { taskDesc = it }, label = { Text("Actividad / Protocolo *") }, maxLines = 2, modifier = Modifier.fillMaxWidth())

                Text("Frecuencia:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CleaningFrequency.entries.forEach { f ->
                        FilterChip(selected = frequency == f, onClick = { frequency = f }, label = { Text(f.label) })
                    }
                }
                Text("Días de la semana:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    weekdayLabels.forEach { (iso, lbl) ->
                        val active = iso in selectedWeekdays
                        FilterChip(
                            selected = active,
                            onClick = {
                                val next = if (active) (selectedWeekdays - iso).ifEmpty { listOf(iso) } else (selectedWeekdays + iso).sorted()
                                selectedWeekdays = next
                                days = next.mapNotNull { id -> weekdayLabels.firstOrNull { it.first == id }?.second }.joinToString(", ")
                            },
                            label = { Text(lbl) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = weeklyCountText, onValueChange = { weeklyCountText = it.filter(Char::isDigit).take(1) }, label = { Text("Veces/Sem") }, singleLine = true, modifier = Modifier.weight(0.8f))
                    OutlinedTextField(value = monthlyCountText, onValueChange = { monthlyCountText = it.filter(Char::isDigit).take(2) }, label = { Text("Veces/Mes") }, singleLine = true, modifier = Modifier.weight(0.8f))
                    OutlinedTextField(value = shift, onValueChange = { shift = it }, label = { Text("Horario") }, singleLine = true, modifier = Modifier.weight(1.2f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = days, onValueChange = { days = it }, label = { Text("Etiqueta días") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = scheduledTimeRange, onValueChange = { scheduledTimeRange = it }, label = { Text("Ventana (ej 08:00-09:30)") }, singleLine = true, modifier = Modifier.weight(1.1f))
                }

                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Turnos Especiales (Notifica a Nómina):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Trabaja Fines de Semana (Sáb/Dom)", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = workWeekends, onCheckedChange = { workWeekends = it })
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Cubre Días Feriados", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = workHolidays, onCheckedChange = { workHolidays = it })
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = assignedOps, onValueChange = { assignedOps = it }, label = { Text("Personal asignado") }, singleLine = true, modifier = Modifier.weight(1f))
                    if (availableStaff.isNotEmpty()) {
                        Box {
                            OutlinedButton(onClick = { showOpPickerMenu = true }) { Text("+ Personal") }
                            DropdownMenu(expanded = showOpPickerMenu, onDismissRequest = { showOpPickerMenu = false }) {
                                OutlinedTextField(
                                    value = opSearch,
                                    onValueChange = { opSearch = it },
                                    placeholder = { Text("Buscar trabajador...") },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                                filteredOps.take(40).forEach { w ->
                                    DropdownMenuItem(
                                        text = { Text("${w.fullName} • ${w.role}") },
                                        onClick = {
                                            assignedOps = if (assignedOps.isBlank()) w.fullName else "$assignedOps, ${w.fullName}"
                                            showOpPickerMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text("Cobertura de Puesto (Faltas / Vacantes / Backup):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CleaningCoverageStatus.entries.forEach { cs ->
                        FilterChip(selected = coverageStatus == cs, onClick = { coverageStatus = cs }, label = { Text(cs.label) })
                    }
                }
                if (coverageStatus == CleaningCoverageStatus.FALTA_CUBIERTA_BACKUP || coverageStatus == CleaningCoverageStatus.VACANTE_CUBIERTA_BACKUP) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = backupWorkerName, onValueChange = { backupWorkerName = it }, label = { Text("Nombre del Backup *") }, singleLine = true, modifier = Modifier.weight(1f))
                        if (allWorkers.isNotEmpty()) {
                            Box {
                                OutlinedButton(onClick = { showBackupMenu = true }) { Text("Backups") }
                                DropdownMenu(expanded = showBackupMenu, onDismissRequest = { showBackupMenu = false }) {
                                    OutlinedTextField(
                                        value = backupSearch,
                                        onValueChange = { backupSearch = it },
                                        placeholder = { Text("Buscar backup...") },
                                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                    filteredBackups.take(40).forEach { w ->
                                        DropdownMenuItem(
                                            text = { Text("${w.fullName} (${w.companyName})") },
                                            onClick = { backupWorkerName = w.fullName; showBackupMenu = false }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text("Recorrido Mensual del Líder y Traslado:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = scheduledVisitDate, onValueChange = { scheduledVisitDate = it }, label = { Text("Fecha visita del Líder (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LeaderVisitTransportMode.entries.forEach { tm ->
                        FilterChip(selected = leaderVisitMode == tm, onClick = { leaderVisitMode = tm }, label = { Text(tm.label) })
                    }
                }
                if (leaderVisitMode == LeaderVisitTransportMode.CHOFER_ASIGNADO) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = leaderDriverName, onValueChange = { leaderDriverName = it }, label = { Text("Chofer asignado") }, singleLine = true, modifier = Modifier.weight(1f))
                        Box {
                            OutlinedButton(onClick = { showChoferMenu = true }) { Text("Choferes (${choferesPool.size})") }
                            DropdownMenu(expanded = showChoferMenu, onDismissRequest = { showChoferMenu = false }) {
                                OutlinedTextField(
                                    value = driverSearch,
                                    onValueChange = { driverSearch = it },
                                    placeholder = { Text("Buscar chofer...") },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                                if (filteredDrivers.isEmpty()) {
                                    DropdownMenuItem(text = { Text("Sin choferes disponibles") }, onClick = { showChoferMenu = false })
                                } else {
                                    filteredDrivers.forEach { ch ->
                                        DropdownMenuItem(text = { Text(ch) }, onClick = { leaderDriverName = ch; showChoferMenu = false })
                                    }
                                }
                            }
                        }
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CleaningTaskStatus.entries.forEach { st ->
                        FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.label) })
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notas / Químicos / Maquinaria") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        CleaningScheduleDialogInput(
                            existingId = existing?.id,
                            clientId = selectedClient?.id.orEmpty(),
                            clientName = clientName,
                            leaderName = leaderName,
                            areaZone = areaZone,
                            taskDescription = taskDesc,
                            frequency = frequency,
                            scheduledDays = days,
                            shift = shift,
                            assignedWorkers = assignedOps,
                            status = status,
                            notes = notes,
                            coverageStatus = coverageStatus,
                            backupWorkerName = backupWorkerName,
                            workWeekends = workWeekends,
                            workHolidays = workHolidays,
                            leaderVisitMode = leaderVisitMode,
                            leaderDriverName = leaderDriverName,
                            scheduledVisitDate = scheduledVisitDate,
                            activityType = activityType,
                            selectedWeekdays = selectedWeekdays,
                            weeklyFrequencyCount = weeklyCountText.toIntOrNull()?.coerceIn(1, 7) ?: 1,
                            monthlyFrequencyCount = monthlyCountText.toIntOrNull()?.coerceIn(1, 31) ?: 4,
                            scheduledTimeRange = scheduledTimeRange,
                            estimatedTransitMinutes = existing?.estimatedTransitMinutes ?: 0
                        )
                    )
                },
                enabled = clientName.trim().length >= 2 && areaZone.trim().length >= 2 && taskDesc.trim().length >= 2,
                modifier = Modifier.testTag("cleaning_schedule_save_button")
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
