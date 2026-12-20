package com.kalpe.app.ui.screens

import com.kalpe.app.ui.theme.kalpeColors
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.TextButton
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
import com.kalpe.app.data.exporter.ExportFormat
import com.kalpe.app.data.exporter.UniversalExporter
import com.kalpe.app.data.model.CandidateStage
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.NoteTemplateType
import com.kalpe.app.data.model.PayrollRecord
import com.kalpe.app.data.model.PayrollSettlementReason
import com.kalpe.app.data.model.PayrollStatus
import com.kalpe.app.data.model.PdfTextOverrides
import com.kalpe.app.data.model.ReceptionLogDirection
import com.kalpe.app.data.model.ReceptionLogEntry
import com.kalpe.app.data.model.ReceptionLogType
import com.kalpe.app.data.model.ReceptionStatus
import com.kalpe.app.data.model.RecruitmentCandidate
import com.kalpe.app.data.network.BcvRateService
import com.kalpe.app.data.pdf.DepartmentPdfGenerator
import com.kalpe.app.data.pdf.ErpPdfGenerator
import com.kalpe.app.data.util.GeoDistanceHelper
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.ExportFormatDialog
import com.kalpe.app.ui.components.ExportPreviewDialog
import com.kalpe.app.ui.components.ExportPreviewPayload
import com.kalpe.app.ui.components.ExportPreviewSheet
import com.kalpe.app.ui.components.KpiCard
import com.kalpe.app.ui.components.PdfPreviewDialog
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatBs
import com.kalpe.app.ui.components.formatUsd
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
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HrPayrollScreen(
    snapshot: ErpWorkspaceSnapshot,
    onSavePayroll: (String, PayrollDialogInput, Double) -> Unit,
    onVoidPayroll: (PayrollRecord, String) -> Unit = { _, _ -> },
    onDeletePayroll: (String) -> Unit,
    onSaveCandidate: (String, CandidateDialogInput) -> Unit,
    onRequestUniformToWarehouse: (RecruitmentCandidate, Company) -> Unit,
    onHireCandidate: (RecruitmentCandidate, Company) -> Unit,
    onDeleteCandidate: (String) -> Unit,
    onSaveReceptionLog: (String, ReceptionDialogInput) -> Unit,
    onToggleReceptionValidated: (ReceptionLogEntry, Boolean) -> Unit,
    onDeleteReceptionLog: (String) -> Unit,
    onNotify: (String) -> Unit,
    initialTab: Int = 0
) {
    val context = LocalContext.current
    val company = snapshot.activeCompany
    val bcv = snapshot.settings.bcvRate

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) } // 0=Nómina, 1=Selección, 2=Recepción
    var searchQuery by remember { mutableStateOf("") }
    var payrollFilter by remember { mutableStateOf<PayrollStatus?>(null) }
    var payrollClientFilter by remember { mutableStateOf<String?>(null) }
    var payrollMonthFilter by remember { mutableStateOf<String?>(null) }
    var stageFilter by remember { mutableStateOf<CandidateStage?>(null) }
    var candidateMonthFilter by remember { mutableStateOf<String?>(null) }
    var receptionTypeFilter by remember { mutableStateOf<ReceptionLogType?>(null) }
    var receptionMonthFilter by remember { mutableStateOf<String?>(null) }

    var editingPayroll by remember { mutableStateOf<PayrollRecord?>(null) }
    var showPayrollDialog by remember { mutableStateOf(false) }
    var voidPayrollTarget by remember { mutableStateOf<PayrollRecord?>(null) }
    var editingCandidate by remember { mutableStateOf<RecruitmentCandidate?>(null) }
    var showCandidateDialog by remember { mutableStateOf(false) }
    var editingReception by remember { mutableStateOf<ReceptionLogEntry?>(null) }
    var showReceptionDialog by remember { mutableStateOf(false) }
    var pdfReceiptRecord by remember { mutableStateOf<PayrollRecord?>(null) }

    // Unified Export state for the active tab (0=Nómina, 1=Selección, 2=Recepción)
    var exportTabTarget by remember { mutableStateOf<Int?>(null) }
    var exportPreviewPayload by remember { mutableStateOf<ExportPreviewPayload?>(null) }
    var pdfTablePreview by remember { mutableStateOf<Triple<String, String, Pair<List<String>, List<List<String>>>>?>(null) }

    val weekendSiteNames = remember(snapshot.cleaningSchedules) {
        snapshot.cleaningSchedules
            .filter { it.workWeekends || it.workHolidays }
            .map { it.clientName }
            .filter { it.isNotBlank() }
            .toSet()
    }

    val totalPayrollUsd = snapshot.payrollRecords
        .filter { it.statusEnum() != PayrollStatus.ANULADA }
        .sumOf { it.netPayUsd }
    val paidPayrollCount = snapshot.payrollRecords.count { it.statusEnum() == PayrollStatus.PAGADA }
    val activeCandidates = snapshot.recruitmentCandidates.count {
        it.stageEnum() !in listOf(CandidateStage.CONTRATADO, CandidateStage.DESCARTADO, CandidateStage.NO_CALIFICO)
    }

    val payrollMonths = remember(snapshot.payrollRecords) {
        snapshot.payrollRecords.mapNotNull { it.periodMonth.takeIf(String::isNotBlank) }.distinct().sortedDescending()
    }
    val candidateMonths = remember(snapshot.recruitmentCandidates) {
        snapshot.recruitmentCandidates.mapNotNull { it.interviewDate.take(7).takeIf { m -> m.length == 7 } }.distinct().sortedDescending()
    }
    val receptionMonths = remember(snapshot.receptionLogs) {
        snapshot.receptionLogs.mapNotNull { it.logDate.take(7).takeIf { m -> m.length == 7 } }.distinct().sortedDescending()
    }

    val filteredPayroll = remember(snapshot.payrollRecords, payrollFilter, payrollClientFilter, payrollMonthFilter, company?.shortName, searchQuery) {
        snapshot.payrollRecords.filter { rec ->
            val grp = payrollGroupLabel(rec, company?.shortName ?: "Mi Empresa")
            (payrollFilter == null || rec.statusEnum() == payrollFilter) &&
                (payrollClientFilter == null || grp == payrollClientFilter) &&
                (payrollMonthFilter == null || rec.periodMonth == payrollMonthFilter) &&
                SearchUtils.matchesNormalized(searchQuery, rec.workerName, rec.workerCedula, rec.role, rec.workCenter, rec.periodLabel, rec.paymentRef, rec.notes)
        }
    }
    val filteredCandidates = remember(snapshot.recruitmentCandidates, stageFilter, candidateMonthFilter, searchQuery) {
        snapshot.recruitmentCandidates.filter { cand ->
            (stageFilter == null || cand.stageEnum() == stageFilter) &&
                (candidateMonthFilter == null || cand.interviewDate.startsWith(candidateMonthFilter!!)) &&
                SearchUtils.matchesNormalized(searchQuery, cand.fullName, cand.cedula, cand.targetRole, cand.targetWorkCenter, cand.phone, cand.email, cand.interviewNotes)
        }
    }
    val filteredLogs = remember(snapshot.receptionLogs, receptionTypeFilter, receptionMonthFilter, searchQuery) {
        snapshot.receptionLogs.filter { log ->
            (receptionTypeFilter == null || log.typeEnum() == receptionTypeFilter) &&
                (receptionMonthFilter == null || log.logDate.startsWith(receptionMonthFilter!!)) &&
                SearchUtils.matchesNormalized(searchQuery, log.personName, log.organization, log.subject, log.documentRef, log.targetPerson, log.notes)
        }
    }

    Scaffold(
        floatingActionButton = {
            if (company != null) {
                FloatingActionButton(
                    onClick = {
                        when (selectedTab) {
                            0 -> { editingPayroll = null; showPayrollDialog = true }
                            1 -> { editingCandidate = null; showCandidateDialog = true }
                            else -> { editingReception = null; showReceptionDialog = true }
                        }
                    },
                    containerColor = NavyPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("hr_add_fab")
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = when (selectedTab) {
                            0 -> "Nuevo recibo de nómina"
                            1 -> "Nuevo postulante"
                            else -> "Nuevo registro de recepción"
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
                .testTag("hr_payroll_screen")
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Nómina (${snapshot.payrollRecords.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("hr_tab_payroll")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Selección (${snapshot.recruitmentCandidates.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("hr_tab_recruitment")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Recepción (${snapshot.receptionLogs.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("hr_tab_reception")
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar por trabajador, cédula, postulante, cliente o documento...") },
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
                    .testTag("hr_search_input")
            )

            when (selectedTab) {
                0 -> {
                    val groupedClientNames = remember(snapshot.payrollRecords, company?.shortName) {
                        snapshot.payrollRecords.map { payrollGroupLabel(it, company?.shortName ?: "Mi Empresa") }.distinct().sorted()
                    }
                    val groupedPayroll = remember(filteredPayroll, company?.shortName) {
                        filteredPayroll.groupBy { payrollGroupLabel(it, company?.shortName ?: "Mi Empresa") }.toSortedMap()
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Nómina, Prestaciones y Liquidaciones", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                FilledTonalButton(
                                    onClick = { exportTabTarget = 0 },
                                    enabled = filteredPayroll.isNotEmpty(),
                                    modifier = Modifier.testTag("hr_export_payroll_button")
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Exportar")
                                }
                            }
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiCard(
                                    title = "Nómina Total",
                                    value = formatUsd(totalPayrollUsd),
                                    subtitle = formatBs(totalPayrollUsd, bcv),
                                    icon = Icons.Rounded.Payments,
                                    accentColor = kalpeColors.navy,
                                    modifier = Modifier.weight(1f)
                                )
                                KpiCard(
                                    title = "Recibos Pagados",
                                    value = "$paidPayrollCount / ${snapshot.payrollRecords.size}",
                                    subtitle = "${groupedClientNames.size} clientes / grupos",
                                    icon = Icons.Rounded.Badge,
                                    accentColor = kalpeColors.success,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        item {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                FilterChip(selected = payrollFilter == null, onClick = { payrollFilter = null }, label = { Text("Todos") })
                                PayrollStatus.entries.forEach { st ->
                                    FilterChip(
                                        selected = payrollFilter == st,
                                        onClick = { payrollFilter = if (payrollFilter == st) null else st },
                                        label = { Text(st.label) }
                                    )
                                }
                            }
                        }
                        if (payrollMonths.isNotEmpty()) {
                            item {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FilterChip(selected = payrollMonthFilter == null, onClick = { payrollMonthFilter = null }, label = { Text("Todos los meses") })
                                    payrollMonths.forEach { m ->
                                        FilterChip(selected = payrollMonthFilter == m, onClick = { payrollMonthFilter = if (payrollMonthFilter == m) null else m }, label = { Text(m) })
                                    }
                                }
                            }
                        }
                        if (groupedClientNames.size > 1) {
                            item {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FilterChip(selected = payrollClientFilter == null, onClick = { payrollClientFilter = null }, label = { Text("Todos los clientes") })
                                    groupedClientNames.forEach { grp ->
                                        FilterChip(
                                            selected = payrollClientFilter == grp,
                                            onClick = { payrollClientFilter = if (payrollClientFilter == grp) null else grp },
                                            label = { Text(grp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                        )
                                    }
                                }
                            }
                        }
                        if (groupedPayroll.isEmpty()) {
                            item {
                                ErpEmptyState(
                                    icon = Icons.Rounded.Payments,
                                    title = "Sin recibos de nómina",
                                    subtitle = "Registra salario base, cestaticket, bonos no salariales, vacaciones, prestaciones, liquidación, renuncias, reenganches y turnos de fines de semana/feriados."
                                )
                            }
                        } else {
                            groupedPayroll.forEach { (groupTitle, records) ->
                                val groupSubtotal = records.sumOf { it.netPayUsd }
                                item(key = "hdr_$groupTitle") {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = kalpeColors.navyContainer.copy(alpha = 0.7f),
                                        border = BorderStroke(1.dp, NavyPrimary.copy(alpha = 0.25f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(groupTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = kalpeColors.navy)
                                                Text("${records.size} recibo${if (records.size == 1) "" else "s"}", style = MaterialTheme.typography.labelSmall, color = kalpeColors.navy.copy(alpha = 0.8f))
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(formatUsd(groupSubtotal), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = kalpeColors.navy)
                                                Text(formatBs(groupSubtotal, bcv), style = MaterialTheme.typography.labelSmall, color = kalpeColors.navy.copy(alpha = 0.8f))
                                            }
                                        }
                                    }
                                }
                                items(records, key = { it.id }) { rec ->
                                    PayrollRecordCard(
                                        record = rec,
                                        onEdit = { editingPayroll = rec; showPayrollDialog = true },
                                        onPdf = { pdfReceiptRecord = rec },
                                        onVoid = { voidPayrollTarget = rec },
                                        onDelete = { onDeletePayroll(rec.id) }
                                    )
                                }
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                1 -> {
                    val waitingOrPotential = snapshot.recruitmentCandidates.count {
                        it.stageEnum() in listOf(CandidateStage.EN_ESPERA, CandidateStage.POTENCIAL)
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Reclutamiento, Pruebas y Tallas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                FilledTonalButton(
                                    onClick = { exportTabTarget = 1 },
                                    enabled = filteredCandidates.isNotEmpty(),
                                    modifier = Modifier.testTag("hr_export_recruitment_button")
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Exportar")
                                }
                            }
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiCard(
                                    title = "En Proceso / Espera",
                                    value = "$activeCandidates",
                                    subtitle = "$waitingOrPotential en espera / potencial",
                                    icon = Icons.Rounded.PersonSearch,
                                    accentColor = kalpeColors.slate,
                                    modifier = Modifier.weight(1f)
                                )
                                KpiCard(
                                    title = "Contratados",
                                    value = "${snapshot.recruitmentCandidates.count { it.stageEnum() == CandidateStage.CONTRATADO }}",
                                    subtitle = "${snapshot.recruitmentCandidates.count { it.stageEnum() == CandidateStage.NO_CALIFICO }} no calificó",
                                    icon = Icons.Rounded.HowToReg,
                                    accentColor = kalpeColors.success,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        if (candidateMonths.isNotEmpty()) {
                            item {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FilterChip(selected = candidateMonthFilter == null, onClick = { candidateMonthFilter = null }, label = { Text("Todos los meses") })
                                    candidateMonths.forEach { m ->
                                        FilterChip(selected = candidateMonthFilter == m, onClick = { candidateMonthFilter = if (candidateMonthFilter == m) null else m }, label = { Text(m) })
                                    }
                                }
                            }
                        }
                        item {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                FilterChip(selected = stageFilter == null, onClick = { stageFilter = null }, label = { Text("Todas las etapas") })
                                CandidateStage.entries.forEach { st ->
                                    FilterChip(
                                        selected = stageFilter == st,
                                        onClick = { stageFilter = if (stageFilter == st) null else st },
                                        label = { Text(st.label) }
                                    )
                                }
                            }
                        }
                        if (filteredCandidates.isEmpty()) {
                            item {
                                ErpEmptyState(
                                    icon = Icons.Rounded.PersonSearch,
                                    title = "Sin entrevistas registradas",
                                    subtitle = "Gestiona evaluaciones técnicas, exámenes médicos, prueba física de uniformes (nuevo o usado) y solicitud automática a Almacén."
                                )
                            }
                        } else {
                            items(filteredCandidates, key = { it.id }) { cand ->
                                CandidateCard(
                                    candidate = cand,
                                    clients = snapshot.clients,
                                    onEdit = { editingCandidate = cand; showCandidateDialog = true },
                                    onRequestUniform = { if (company != null) onRequestUniformToWarehouse(cand, company) },
                                    onHire = { if (company != null) onHireCandidate(cand, company) },
                                    onDelete = { onDeleteCandidate(cand.id) }
                                )
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                else -> {
                    val logs = snapshot.receptionLogs
                    val waitingCount = logs.count { it.statusEnum() == ReceptionStatus.EN_ESPERA }
                    val pendingValidationCount = logs.count { !it.validated && (it.directionEnum() == ReceptionLogDirection.SALIDA || it.directionEnum() == ReceptionLogDirection.ENTRADA) }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Recepción — Validación Entradas / Salidas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("Control mensual de visitas, despachos, notas internas y traslados.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.width(8.dp))
                                FilledTonalButton(
                                    onClick = { exportTabTarget = 2 },
                                    enabled = filteredLogs.isNotEmpty(),
                                    modifier = Modifier.testTag("hr_export_reception_button")
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Exportar")
                                }
                            }
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiCard(
                                    title = "Por Validar / Espera",
                                    value = "$pendingValidationCount / $waitingCount",
                                    subtitle = "Entradas/Salidas pendientes",
                                    icon = Icons.Rounded.SupportAgent,
                                    accentColor = if (pendingValidationCount > 0) kalpeColors.warning else kalpeColors.success,
                                    modifier = Modifier.weight(1f)
                                )
                                KpiCard(
                                    title = "Historial Mensual",
                                    value = "${filteredLogs.size}",
                                    subtitle = "${logs.count { it.validated }} validados",
                                    icon = Icons.Rounded.Badge,
                                    accentColor = kalpeColors.navy,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        if (receptionMonths.isNotEmpty()) {
                            item {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FilterChip(selected = receptionMonthFilter == null, onClick = { receptionMonthFilter = null }, label = { Text("Todos los meses") })
                                    receptionMonths.forEach { m ->
                                        FilterChip(selected = receptionMonthFilter == m, onClick = { receptionMonthFilter = if (receptionMonthFilter == m) null else m }, label = { Text(m) })
                                    }
                                }
                            }
                        }
                        item {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                FilterChip(selected = receptionTypeFilter == null, onClick = { receptionTypeFilter = null }, label = { Text("Todos") })
                                ReceptionLogType.entries.forEach { t ->
                                    FilterChip(
                                        selected = receptionTypeFilter == t,
                                        onClick = { receptionTypeFilter = if (receptionTypeFilter == t) null else t },
                                        label = { Text(t.label) }
                                    )
                                }
                            }
                        }
                        if (filteredLogs.isEmpty()) {
                            item {
                                ErpEmptyState(
                                    icon = Icons.Rounded.SupportAgent,
                                    title = "Sin registros en Recepción",
                                    subtitle = "Registra entradas y salidas de mercancía, visitas y paquetes con validación física."
                                )
                            }
                        } else {
                            items(filteredLogs, key = { it.id }) { log ->
                                ReceptionLogCard(
                                    log = log,
                                    onToggleValidated = { onToggleReceptionValidated(log, !log.validated) },
                                    onAdvanceStatus = {
                                        if (company != null) {
                                            val next = when (log.statusEnum()) {
                                                ReceptionStatus.EN_ESPERA -> ReceptionStatus.ATENDIDO
                                                ReceptionStatus.ATENDIDO -> ReceptionStatus.ENTREGADO
                                                ReceptionStatus.ENTREGADO -> ReceptionStatus.CERRADO
                                                ReceptionStatus.CERRADO -> ReceptionStatus.EN_ESPERA
                                            }
                                            onSaveReceptionLog(
                                                company.id,
                                                ReceptionDialogInput(
                                                    existingId = log.id,
                                                    logDate = log.logDate.ifBlank { BcvRateService.todayIso() },
                                                    logTime = log.entryTime,
                                                    entryType = log.typeEnum(),
                                                    direction = log.directionEnum(),
                                                    linkedModule = log.linkedModule,
                                                    documentRef = log.documentRef,
                                                    validated = log.validated,
                                                    personName = log.personName,
                                                    organization = log.organization,
                                                    phone = log.phone,
                                                    targetDepartment = log.targetPerson,
                                                    subject = log.subject,
                                                    status = next,
                                                    handledBy = log.recordedBy,
                                                    notes = log.notes
                                                )
                                            )
                                        }
                                    },
                                    onEdit = { editingReception = log; showReceptionDialog = true },
                                    onDelete = { onDeleteReceptionLog(log.id) }
                                )
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }
            }
        }
    }

    if (showPayrollDialog && company != null) {
        PayrollEditorDialog(
            existing = editingPayroll,
            workers = snapshot.workers,
            workerLoans = snapshot.workerLoans,
            clients = snapshot.clients,
            companyShortName = company.shortName,
            bcvRate = bcv,
            weekendSiteNames = weekendSiteNames,
            onDismiss = { showPayrollDialog = false },
            onSave = { input ->
                onSavePayroll(company.id, input, bcv)
                showPayrollDialog = false
            }
        )
    }

    if (showCandidateDialog && company != null) {
        CandidateEditorDialog(
            existing = editingCandidate,
            clients = snapshot.clients,
            onDismiss = { showCandidateDialog = false },
            onSave = { input ->
                onSaveCandidate(company.id, input)
                showCandidateDialog = false
            }
        )
    }

    if (showReceptionDialog && company != null) {
        ReceptionLogEditorDialog(
            existing = editingReception,
            onDismiss = { showReceptionDialog = false },
            onSave = { input ->
                onSaveReceptionLog(company.id, input)
                showReceptionDialog = false
            }
        )
    }

    exportTabTarget?.let { tab ->
        val (title, headers, rows, baseName) = when (tab) {
            0 -> {
                val h = listOf("Trabajador", "Cédula", "Concepto", "Cliente/Sede", "Mes", "Período", "Base $", "Cestaticket $", "Bono No Sal. $", "FinSem/Fer $", "Vacaciones $", "Prestac. $", "Liquidac. $", "Ded. $", "Neto $", "Neto Bs", "Estado")
                val r = filteredPayroll.map { p ->
                    listOf(
                        p.workerName, p.workerCedula, p.reasonEnum().label, p.workCenter,
                        p.periodMonth, p.periodLabel,
                        String.format(Locale.US, "%.2f", p.baseSalaryUsd),
                        String.format(Locale.US, "%.2f", p.cestaticketUsd),
                        String.format(Locale.US, "%.2f", p.nonSalaryBonusesUsd),
                        String.format(Locale.US, "%.2f", p.weekendHolidayBonusUsd),
                        String.format(Locale.US, "%.2f", p.vacationPayUsd),
                        String.format(Locale.US, "%.2f", p.prestacionesUsd),
                        String.format(Locale.US, "%.2f", p.liquidationUsd),
                        String.format(Locale.US, "%.2f", p.deductionsUsd),
                        String.format(Locale.US, "%.2f", p.netPayUsd),
                        String.format(Locale.US, "%.2f", p.netPayBs()),
                        p.statusEnum().label
                    )
                }
                Quad("Historial de Nómina ${company?.shortName ?: ""}", h, r, "Nomina_${company?.shortName ?: "ERP"}")
            }
            1 -> {
                val h = listOf("Nombre", "Cédula", "Cargo", "Estructura", "Fecha Entrevista", "Etapa", "Prueba Técnica", "Examen Médico", "Tallas Declaradas", "Tallas Reales", "Condición", "Solicitado Almacén")
                val r = filteredCandidates.map { c ->
                    listOf(
                        c.fullName, c.cedula, c.targetRole, c.targetWorkCenter,
                        c.interviewDate, c.stageEnum().label,
                        "${c.technicalTestScore}/100", c.medicalExamStatus,
                        "${c.declaredShirtSize}/${c.declaredPantsSize}/${c.declaredBootSize}",
                        "${c.effectiveShirtSize()}/${c.effectivePantsSize()}/${c.effectiveBootSize()}",
                        c.uniformCondition,
                        if (c.uniformRequestedToWarehouse) "SI" else "NO"
                    )
                }
                Quad("Historial Selección y Pruebas ${company?.shortName ?: ""}", h, r, "Seleccion_${company?.shortName ?: "ERP"}")
            }
            else -> {
                val h = listOf("Fecha", "Hora", "Flujo", "Tipo", "Persona", "Empresa", "Doc Ref", "Módulo", "Asunto", "Estado", "Validado")
                val r = filteredLogs.map { l ->
                    listOf(
                        l.logDate, l.entryTime, l.directionEnum().label, l.typeEnum().label,
                        l.personName, l.organization, l.documentRef, l.linkedModule,
                        l.subject, l.statusEnum().label, if (l.validated) "SI" else "NO"
                    )
                }
                Quad("Control Mensual Recepción ${company?.shortName ?: ""}", h, r, "Recepcion_${company?.shortName ?: "ERP"}")
            }
        }
        val subtitle = "${company?.name ?: "Empresa"} • ${rows.size} registros"
        ExportFormatDialog(
            title = title,
            subtitle = "$subtitle • Vista previa obligatoria antes de guardar/compartir",
            onDismiss = { exportTabTarget = null },
            onPreview = { format ->
                exportTabTarget = null
                if (format == com.kalpe.app.data.exporter.ExportFormat.PDF) {
                    pdfTablePreview = Triple(title, baseName, headers to rows)
                } else {
                    val bytes = UniversalExporter.buildExportBytes(
                        format = format,
                        title = title,
                        subtitle = subtitle,
                        company = company,
                        headers = headers,
                        rows = rows,
                        context = context
                    )
                    exportPreviewPayload = ExportPreviewPayload(
                        title = title,
                        subtitle = subtitle,
                        fileName = "$baseName.${format.ext}",
                        mimeType = format.mimeType,
                        bytes = bytes,
                        sheets = listOf(ExportPreviewSheet(title.take(28), headers, rows)),
                        rawTextPreview = if (format == com.kalpe.app.data.exporter.ExportFormat.JSON || format == com.kalpe.app.data.exporter.ExportFormat.TXT) {
                            bytes.toString(Charsets.UTF_8).take(14_000)
                        } else null,
                        onShare = { UniversalExporter.shareBytes(context, bytes, baseName, format, title) }
                    )
                }
            }
        )
    }

    exportPreviewPayload?.let { payload ->
        ExportPreviewDialog(
            title = payload.title,
            subtitle = payload.subtitle,
            fileName = payload.fileName,
            mimeType = payload.mimeType,
            bytes = payload.bytes,
            sheets = payload.sheets,
            rawTextPreview = payload.rawTextPreview,
            onShare = payload.onShare,
            onNotify = onNotify,
            onDismiss = { exportPreviewPayload = null }
        )
    }

    pdfTablePreview?.let { (docTitle, baseName, table) ->
        PdfPreviewDialog(
            documentTitle = docTitle,
            fileName = "$baseName.pdf",
            shareSubject = docTitle,
            initialOverrides = PdfTextOverrides(
                title = docTitle,
                subtitle = "${company?.name ?: "Empresa"} • ${table.second.size} registros",
                headerNote = company?.pdfHeaderNote.orEmpty(),
                footerNote = company?.pdfFooterNote.orEmpty()
            ),
            buildPdf = { ov ->
                DepartmentPdfGenerator.buildGenericTablePdf(
                    title = ov?.title?.ifBlank { docTitle } ?: docTitle,
                    subtitle = ov?.subtitle?.ifBlank { "${table.second.size} registros" } ?: "${table.second.size} registros",
                    company = company,
                    headers = table.first,
                    rows = table.second,
                    context = context,
                    overrides = ov
                )
            },
            onNotify = onNotify,
            onDismiss = { pdfTablePreview = null }
        )
    }

    pdfReceiptRecord?.let { rec ->
        if (company != null) {
            val payTpl = snapshot.noteTemplates.firstOrNull { it.typeEnum() == NoteTemplateType.RECIBO_NOMINA }
            val initialPayOverrides = (payTpl?.toOverrides() ?: PdfTextOverrides()).mergedWith(
                fallbackTitle = "RECIBO DE PAGO DE NÓMINA",
                fallbackSubtitle = "${rec.reasonEnum().label} • ${rec.periodLabel} ${rec.periodMonth}".trim(),
                fallbackHeaderNote = company.pdfHeaderNote,
                fallbackFooterNote = company.pdfFooterNote.ifBlank { "${company.shortName} • Gestión de Nómina" }
            ).let { base ->
                if (rec.notes.isNotBlank()) base.copy(observations = rec.notes) else base
            }
            PdfPreviewDialog(
                documentTitle = "Recibo de Nómina — ${rec.workerName}",
                fileName = "Recibo_Nomina_${rec.workerCedula.ifBlank { "EMP" }}_${rec.periodLabel.replace(' ', '_')}.pdf",
                shareSubject = "Recibo de Nómina ${rec.periodLabel} — ${rec.workerName}",
                initialOverrides = initialPayOverrides,
                buildPdf = { ov -> DepartmentPdfGenerator.buildPayrollReceiptPdf(company, rec, context, ov) },
                onNotify = onNotify,
                onDismiss = { pdfReceiptRecord = null }
            )
        }
    }

    val targetVoidPayroll = voidPayrollTarget
    if (targetVoidPayroll != null) {
        var voidReason by remember(targetVoidPayroll.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { voidPayrollTarget = null },
            title = { Text("Anular Recibo de Nómina") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${targetVoidPayroll.workerName} • ${targetVoidPayroll.periodLabel} • Neto: ${formatUsd(targetVoidPayroll.netPayUsd)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (targetVoidPayroll.statusEnum() == PayrollStatus.PAGADA && targetVoidPayroll.netPayUsd > 0.0) {
                        Text(
                            text = "Este recibo ya está pagado. Al anularlo se registrará un asiento de reversión automático en Contabilidad.",
                            style = MaterialTheme.typography.bodySmall,
                            color = kalpeColors.warning
                        )
                    }
                    OutlinedTextField(
                        value = voidReason,
                        onValueChange = { voidReason = it },
                        label = { Text("Motivo de anulación *") },
                        supportingText = { Text("Mínimo 3 caracteres") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("payroll_void_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onVoidPayroll(targetVoidPayroll, voidReason.trim())
                        voidPayrollTarget = null
                    },
                    enabled = voidReason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger),
                    modifier = Modifier.testTag("confirm_void_payroll_button")
                ) { Text("Anular Recibo") }
            },
            dismissButton = {
                TextButton(onClick = { voidPayrollTarget = null }) { Text("Cancelar") }
            }
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

private fun payrollGroupLabel(record: PayrollRecord, companyShortName: String): String {
    val isBackup = record.role.contains("BACKUP", ignoreCase = true) ||
        record.workCenter.contains("BACKUP", ignoreCase = true)
    return if (isBackup) {
        "Personal Backup — Contratado por $companyShortName"
    } else {
        record.workCenter.ifBlank { "Administración / Sede $companyShortName" }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PayrollRecordCard(
    record: PayrollRecord,
    onEdit: () -> Unit,
    onPdf: () -> Unit,
    onVoid: () -> Unit,
    onDelete: () -> Unit
) {
    val st = record.statusEnum()
    val (bg, fg) = when (st) {
        PayrollStatus.PAGADA -> kalpeColors.successContainer to kalpeColors.success
        PayrollStatus.APROBADA -> kalpeColors.slateContainer to kalpeColors.slate
        PayrollStatus.BORRADOR -> kalpeColors.warningContainer to kalpeColors.warning
        PayrollStatus.ANULADA -> kalpeColors.dangerContainer to kalpeColors.danger
    }
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (record.reasonEnum() != PayrollSettlementReason.REGULAR) {
                            StatusPill(record.reasonEnum().label, NavyContainer, NavyPrimary)
                        }
                        if (record.periodMonth.isNotBlank()) {
                            StatusPill(record.periodMonth, CyanContainer, CyanSecondary)
                        }
                    }
                    Text(record.workerName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("${record.workerCedula.ifBlank { "-" }} • ${record.role.ifBlank { "Personal" }} • ${record.periodLabel}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(label = st.label, containerColor = bg, contentColor = fg)
            }
            Text(
                text = buildString {
                    append("Base ${formatUsd(record.baseSalaryUsd)}")
                    if (record.cestaticketUsd > 0) append(" + Cestaticket ${formatUsd(record.cestaticketUsd)}")
                    if (record.nonSalaryBonusesUsd > 0) append(" + NoSal ${formatUsd(record.nonSalaryBonusesUsd)}")
                    if (record.weekendHolidayBonusUsd > 0) append(" + Fin/Fer ${formatUsd(record.weekendHolidayBonusUsd)}")
                    if (record.vacationPayUsd + record.prestacionesUsd + record.liquidationUsd > 0) {
                        append(" + Benef. ${formatUsd(record.vacationPayUsd + record.prestacionesUsd + record.liquidationUsd)}")
                    }
                    if (record.deductionsUsd > 0) append(" - Ded. ${formatUsd(record.deductionsUsd)}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Neto: ${formatUsd(record.netPayUsd)} (${formatBs(record.netPayUsd, record.bcvRate)})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = kalpeColors.navy
            )
            if (record.paymentRef.isNotBlank()) {
                Text("Ref. Pago: ${record.paymentRef}", style = MaterialTheme.typography.labelSmall, color = kalpeColors.slate)
            }
            if (st == PayrollStatus.ANULADA && record.voidReason.isNotBlank()) {
                Text("Motivo anulación: ${record.voidReason}", style = MaterialTheme.typography.labelSmall, color = kalpeColors.danger, fontWeight = FontWeight.SemiBold)
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilledTonalButton(onClick = onPdf) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Recibo PDF")
                }
                if (st != PayrollStatus.ANULADA) {
                    OutlinedButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Editar")
                    }
                    OutlinedButton(
                        onClick = onVoid,
                        modifier = Modifier.testTag("void_payroll_button_${record.id}")
                    ) {
                        Text("Anular", color = kalpeColors.danger)
                    }
                }
                if (st == PayrollStatus.BORRADOR) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar recibo", tint = kalpeColors.danger)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CandidateCard(
    candidate: RecruitmentCandidate,
    clients: List<ClientSite>,
    onEdit: () -> Unit,
    onRequestUniform: () -> Unit,
    onHire: () -> Unit,
    onDelete: () -> Unit
) {
    val st = candidate.stageEnum()
    val (bg, fg) = when (st) {
        CandidateStage.CONTRATADO -> kalpeColors.successContainer to kalpeColors.success
        CandidateStage.SELECCIONADO, CandidateStage.POTENCIAL -> kalpeColors.slateContainer to kalpeColors.slate
        CandidateStage.DESCARTADO, CandidateStage.NO_CALIFICO -> kalpeColors.dangerContainer to kalpeColors.danger
        else -> kalpeColors.warningContainer to kalpeColors.warning
    }
    val distanceInfo = remember(candidate.address, candidate.targetWorkCenter, clients) {
        if (candidate.address.isBlank()) null
        else {
            val candPt = GeoDistanceHelper.resolveCoordinates(address = candidate.address, name = candidate.fullName)
            val matchedClient = clients.firstOrNull {
                candidate.targetWorkCenter.isNotBlank() && it.name.equals(candidate.targetWorkCenter, ignoreCase = true)
            }
            val destPt = if (matchedClient != null) {
                GeoDistanceHelper.resolveCoordinates(
                    explicitLat = matchedClient.latitude,
                    explicitLng = matchedClient.longitude,
                    mapsUrl = matchedClient.mapsUrl,
                    address = matchedClient.address,
                    name = matchedClient.name
                )
            } else null
            if (destPt != null && candPt.hasValidCoords() && destPt.hasValidCoords()) {
                val route = GeoDistanceHelper.calculateRoute(candPt, destPt)
                "${route.distanceKm} km (~${route.estimatedMinutes} min) hasta ${matchedClient?.name ?: "Destino"}"
            } else null
        }
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(candidate.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("${candidate.targetRole} • ${candidate.targetWorkCenter.ifBlank { "Estructura por asignar" }}", style = MaterialTheme.typography.bodySmall, color = kalpeColors.navy)
                    Text(
                        "CI: ${candidate.cedula.ifBlank { "-" }} • Tel: ${candidate.phone.ifBlank { "-" }}" +
                            if (candidate.interviewDate.isNotBlank()) " • Entrev: ${candidate.interviewDate}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(label = st.label, containerColor = bg, contentColor = fg)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (candidate.technicalTestScore > 0) {
                    StatusPill("Prueba Técnica: ${candidate.technicalTestScore}/100", NavyContainer, NavyPrimary)
                }
                StatusPill(
                    label = "Médico: ${candidate.medicalExamStatus}",
                    containerColor = if (candidate.medicalExamStatus == "APTO") EmeraldContainer else if (candidate.medicalExamStatus == "NO_APTO") CrimsonContainer else AmberContainer,
                    contentColor = if (candidate.medicalExamStatus == "APTO") EmeraldSuccess else if (candidate.medicalExamStatus == "NO_APTO") CrimsonDanger else AmberTertiary
                )
                StatusPill(
                    label = "${candidate.uniformCondition} • Real: ${candidate.effectiveShirtSize()}/${candidate.effectivePantsSize()}/${candidate.effectiveBootSize()}",
                    containerColor = kalpeColors.slateContainer,
                    contentColor = kalpeColors.slate
                )
                if (candidate.uniformRequestedToWarehouse) {
                    StatusPill("Uniforme Solicitado", EmeraldContainer, EmeraldSuccess)
                }
            }
            if (candidate.address.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = kalpeColors.slate, modifier = Modifier.size(15.dp))
                    Text(candidate.address + (distanceInfo?.let { " • $it" } ?: ""), style = MaterialTheme.typography.labelSmall, color = kalpeColors.slate)
                }
            }
            if (candidate.decisionReason.isNotBlank()) {
                Text(
                    text = "Evaluación: ${candidate.decisionReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (st in listOf(CandidateStage.NO_CALIFICO, CandidateStage.DESCARTADO)) CrimsonDanger else NavyPrimary
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (st !in listOf(CandidateStage.DESCARTADO, CandidateStage.NO_CALIFICO)) {
                    FilledTonalButton(
                        onClick = onRequestUniform,
                        modifier = Modifier.testTag("request_uniform_${candidate.id}")
                    ) {
                        Icon(Icons.Rounded.Checkroom, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pedir ${candidate.uniformCondition} a Almacén")
                    }
                }
                if (st !in listOf(CandidateStage.CONTRATADO, CandidateStage.DESCARTADO, CandidateStage.NO_CALIFICO)) {
                    Button(
                        onClick = onHire,
                        modifier = Modifier.testTag("hire_candidate_${candidate.id}")
                    ) {
                        Icon(Icons.Rounded.HowToReg, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Contratar")
                    }
                }
                OutlinedButton(onClick = onEdit) { Text("Editar") }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar postulante", tint = kalpeColors.danger)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReceptionLogCard(
    log: ReceptionLogEntry,
    onToggleValidated: () -> Unit,
    onAdvanceStatus: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val st = log.statusEnum()
    val dir = log.directionEnum()
    val (bg, fg) = when (st) {
        ReceptionStatus.EN_ESPERA -> kalpeColors.warningContainer to kalpeColors.warning
        ReceptionStatus.ATENDIDO -> kalpeColors.slateContainer to kalpeColors.slate
        ReceptionStatus.ENTREGADO, ReceptionStatus.CERRADO -> kalpeColors.successContainer to kalpeColors.success
    }
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatusPill(
                            label = dir.label,
                            containerColor = when (dir) {
                                ReceptionLogDirection.ENTRADA -> EmeraldContainer
                                ReceptionLogDirection.SALIDA -> AmberContainer
                                ReceptionLogDirection.SEDE -> NavyContainer
                            },
                            contentColor = when (dir) {
                                ReceptionLogDirection.ENTRADA -> EmeraldSuccess
                                ReceptionLogDirection.SALIDA -> AmberTertiary
                                ReceptionLogDirection.SEDE -> NavyPrimary
                            }
                        )
                        if (log.documentRef.isNotBlank()) {
                            StatusPill(log.documentRef, CyanContainer, CyanSecondary)
                        }
                        if (log.validated) {
                            StatusPill("Validado Físicamente", EmeraldContainer, EmeraldSuccess)
                        }
                    }
                    Text("${log.typeEnum().label}: ${log.personName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = listOf(log.logDate, log.entryTime, log.organization, log.phone).filter { it.isNotBlank() }.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(label = st.label, containerColor = bg, contentColor = fg)
            }
            Text("Dirigido a: ${log.targetPerson.ifBlank { "Administración" }} — ${log.subject}", style = MaterialTheme.typography.bodySmall)
            if (log.notes.isNotBlank()) {
                Text(log.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalButton(
                    onClick = onToggleValidated,
                    colors = if (log.validated) ButtonDefaults.filledTonalButtonColors(containerColor = kalpeColors.successContainer) else ButtonDefaults.filledTonalButtonColors(),
                    modifier = Modifier.testTag("validate_reception_${log.id}")
                ) {
                    Icon(if (log.validated) Icons.Rounded.Verified else Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (log.validated) "Validado" else "Validar")
                }
                Button(onClick = onAdvanceStatus) {
                    Text(
                        when (st) {
                            ReceptionStatus.EN_ESPERA -> "Atendido"
                            ReceptionStatus.ATENDIDO -> "Entregado"
                            ReceptionStatus.ENTREGADO -> "Cerrar"
                            ReceptionStatus.CERRADO -> "Reabrir"
                        }
                    )
                }
                OutlinedButton(onClick = onEdit) { Text("Editar") }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar registro de recepción", tint = kalpeColors.danger)
                }
            }
        }
    }
}
