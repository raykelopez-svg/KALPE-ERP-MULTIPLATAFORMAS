package com.kalpe.app.ui.screens

import com.kalpe.app.ui.components.spotlightTarget

import com.kalpe.app.ui.theme.kalpeColors
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AssignmentReturn
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.exporter.ExportFormat
import com.kalpe.app.data.exporter.UniversalExporter
import com.kalpe.app.data.importer.ImportEntityType
import com.kalpe.app.data.model.EppBatchLineInput
import com.kalpe.app.data.model.EppCatalogData
import com.kalpe.app.data.model.EppRecordType
import com.kalpe.app.data.model.EppRenewalStatus
import com.kalpe.app.data.model.PdfTextOverrides
import com.kalpe.app.data.model.Worker
import com.kalpe.app.data.model.WorkerActiveEquipment
import com.kalpe.app.data.model.WorkerStatus
import com.kalpe.app.data.pdf.DepartmentPdfGenerator
import com.kalpe.app.data.pdf.ErpPdfGenerator
import com.kalpe.app.data.model.NoteTemplateType
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.ExportPreviewDialog
import com.kalpe.app.ui.components.ExportPreviewPayload
import com.kalpe.app.ui.components.ExportPreviewSheet
import com.kalpe.app.ui.components.KpiCard
import com.kalpe.app.ui.components.PdfPreviewDialog
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatQty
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
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot
import java.util.Locale

private enum class EppExportDataset(val label: String) {
    ENTREGAS("Entregas EPP (según filtro)"),
    RETORNOS("Retornos EPP (según filtro)"),
    PERSONAL_ACTIVO("Personal Activo"),
    PERSONAL_INACTIVO("Personal Inactivo / Retirado")
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun EppControlScreen(
    snapshot: ErpWorkspaceSnapshot,
    catalogs: EppCatalogData,
    nextControlNumber: Int,
    onSaveWorker: (
        existingId: String?,
        companyId: String,
        companyName: String,
        cedula: String,
        fullName: String,
        role: String,
        workCenter: String,
        status: WorkerStatus,
        hireDate: String,
        exitDate: String,
        shirtSize: String,
        pantsSize: String,
        bootSize: String,
        workStartTime: String,
        workEndTime: String,
        workDaysPattern: String,
        isInterdiario: Boolean
    ) -> Unit,
    onRecordEppBatchNote: (
        companyId: String,
        recordType: EppRecordType,
        worker: Worker,
        lines: List<EppBatchLineInput>,
        notes: String,
        controlNumber: String
    ) -> Unit,
    onOpenImporter: (ImportEntityType) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val company = snapshot.activeCompany
    val companyId = company?.id.orEmpty()

    var exportPreviewPayload by remember { mutableStateOf<ExportPreviewPayload?>(null) }
    var pdfTablePreview by remember { mutableStateOf<Triple<String, String, Pair<List<String>, List<List<String>>>>?>(null) }

    var activeTab by remember { mutableIntStateOf(0) } // 0=Personal, 1=Notas EPP, 2=Inventario EPP
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ACTIVOS") } // TODOS, ACTIVOS, RETIRADOS
    var historyFilter by remember { mutableStateOf("TODOS") } // TODOS, ENTREGAS, RETORNOS

    // Period & Item filters shared cleanly between Historial & Inventario
    var invMode by remember { mutableStateOf(EppRecordType.ENTREGA) }
    val availableYears = remember(snapshot.eppRecords) { EppAnalyticsHelper.availableYears(snapshot.eppRecords) }
    var selectedYear by remember(availableYears) { mutableIntStateOf(0) } // 0 = Todos
    var selectedMonth by remember { mutableIntStateOf(0) } // 0 = Todos
    var selectedItemFilter by remember { mutableStateOf<String?>(null) }
    var showMonthMenu by remember { mutableStateOf(false) }
    var showItemMenu by remember { mutableStateOf(false) }

    val availableItems = remember(snapshot.eppRecords) {
        snapshot.eppRecords
            .map { it.itemDescription.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.uppercase(Locale.ROOT) }
            .sorted()
    }

    var editingWorker by remember { mutableStateOf<Worker?>(null) }
    var showWorkerForm by remember { mutableStateOf(false) }
    var profileWorker by remember { mutableStateOf<Worker?>(null) }
    var showBatchNoteDialog by remember { mutableStateOf(false) }
    var noteInitialType by remember { mutableStateOf(EppRecordType.ENTREGA) }
    var noteInitialWorker by remember { mutableStateOf<Worker?>(null) }
    var noteInitialReturnItem by remember { mutableStateOf<WorkerActiveEquipment?>(null) }

    var showExportDialog by remember { mutableStateOf(false) }
    var showEstructuraProfiles by remember { mutableStateOf(false) }
    var pdfEditorNote by remember { mutableStateOf<EppGroupedNote?>(null) }

    val configuredEstructuras = remember(snapshot.clients) {
        snapshot.clients.filter { it.active && (it.totalStaffCount() > 0 || it.uniformType.isNotBlank() || it.assignedLeaderName.isNotBlank()) }
    }

    val activeWorkersCount = remember(snapshot.workers) { snapshot.workers.count { it.isActive() } }
    val deliveriesCount = remember(snapshot.eppRecords) { snapshot.eppRecords.count { it.isDelivery() } }
    val returnsCount = remember(snapshot.eppRecords) { snapshot.eppRecords.count { !it.isDelivery() } }

    // Records matching period + item filter (for exact Entregado vs Retornado KPIs & filtered exports)
    val periodItemFilteredRecords = remember(snapshot.eppRecords, selectedYear, selectedMonth, selectedItemFilter) {
        snapshot.eppRecords.filter { rec ->
            val iso = rec.effectiveDateIso()
            val matchYear = selectedYear == 0 || iso.take(4).toIntOrNull() == selectedYear
            val matchMonth = selectedMonth !in 1..12 || iso.drop(5).take(2).toIntOrNull() == selectedMonth
            val matchItem = selectedItemFilter == null ||
                rec.itemDescription.trim().equals(selectedItemFilter, ignoreCase = true)
            matchYear && matchMonth && matchItem
        }
    }
    val periodDeliveredUnits = remember(periodItemFilteredRecords) {
        periodItemFilteredRecords.filter { it.isDelivery() }.sumOf { it.quantity }
    }
    val periodReturnedUnits = remember(periodItemFilteredRecords) {
        periodItemFilteredRecords.filter { !it.isDelivery() }.sumOf { it.quantity }
    }

    val filteredWorkers = remember(snapshot.workers, searchQuery, statusFilter) {
        snapshot.workers.filter { w ->
            val matchesStatus = when (statusFilter) {
                "ACTIVOS" -> w.isActive()
                "RETIRADOS" -> !w.isActive()
                else -> true
            }
            val matchesQuery = SearchUtils.matchesNormalized(searchQuery, w.fullName, w.cedula, w.workCenter, w.role, w.companyName)
            matchesStatus && matchesQuery
        }
    }

    val groupedNotes = remember(periodItemFilteredRecords, searchQuery, historyFilter) {
        val filtered = periodItemFilteredRecords.filter { rec ->
            val matchesType = when (historyFilter) {
                "ENTREGAS" -> rec.isDelivery()
                "RETORNOS" -> !rec.isDelivery()
                else -> true
            }
            val matchesQ = SearchUtils.matchesNormalized(
                searchQuery,
                rec.controlNumber,
                rec.workerName,
                rec.workerCedula,
                rec.itemDescription,
                rec.itemCode,
                rec.workCenter
            )
            matchesType && matchesQ
        }
        EppAnalyticsHelper.groupRecordsIntoNotes(filtered)
    }

    val inventoryRows = remember(periodItemFilteredRecords, invMode, searchQuery) {
        val base = EppAnalyticsHelper.computeInventoryDashboardRows(
            companyRecords = periodItemFilteredRecords,
            mode = invMode,
            selectedYear = 0,
            selectedMonth = 0
        )
        base.filter {
            SearchUtils.matchesNormalized(searchQuery, it.description, it.itemCode, it.size)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("epp_control_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + KPI Strip
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column {
                    Text(
                        text = "Control de EPP y Uniformes",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${company?.shortName ?: "Empresa"} • Actas LOPCYMAT Art. 53/54 • Sig. Control N° $nextControlNumber",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Importar & Exportar prominently placed above search
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { onOpenImporter(ImportEntityType.WORKERS) },
                        modifier = Modifier.testTag("import_workers_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Importar")
                    }
                    OutlinedButton(
                        onClick = { showExportDialog = true },
                        modifier = Modifier.testTag("export_epp_button")
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Exportar")
                    }
                    OutlinedButton(
                        onClick = {
                            editingWorker = null
                            showWorkerForm = true
                        },
                        modifier = Modifier.testTag("epp_add_worker_button")
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Trabajador")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiCard(
                        title = "Personal Activo",
                        value = "$activeWorkersCount",
                        subtitle = "${snapshot.workers.size} registrados",
                        icon = Icons.Rounded.Groups,
                        accentColor = kalpeColors.navy,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Entregas / Retornos",
                        value = "$deliveriesCount / $returnsCount",
                        subtitle = "Registros empresa",
                        icon = Icons.Rounded.Checkroom,
                        accentColor = kalpeColors.slate,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Quick Action Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            noteInitialType = EppRecordType.ENTREGA
                            noteInitialWorker = null
                            noteInitialReturnItem = null
                            showBatchNoteDialog = true
                        },
                        enabled = snapshot.workers.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("epp_new_delivery_button")
                            .spotlightTarget("epp_new_delivery_button")
                    ) {
                        Icon(Icons.Rounded.Checkroom, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Nota Entrega", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = {
                            noteInitialType = EppRecordType.RETORNO
                            noteInitialWorker = null
                            noteInitialReturnItem = null
                            showBatchNoteDialog = true
                        },
                        enabled = snapshot.workers.isNotEmpty(),
                        modifier = Modifier.weight(1f).testTag("epp_new_return_button")
                    ) {
                        Icon(Icons.Rounded.AssignmentReturn, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Retorno", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // 3 Official Tabs: Personal, Notas EPP, Inventario EPP
        item {
            PrimaryTabRow(
                selectedTabIndex = activeTab,
                modifier = Modifier.spotlightTarget("epp_tabs_bar")
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Personal (${snapshot.workers.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("epp_tab_workers")
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Notas (${groupedNotes.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("epp_tab_history")
                )
                Tab(
                    selected = activeTab == 2,
                    onClick = { activeTab = 2 },
                    text = { Text("Inventario", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("epp_tab_inventory")
                )
            }
        }

        // Search Bar
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        when (activeTab) {
                            0 -> "Buscar cédula, nombre, centro de trabajo o cargo..."
                            1 -> "Buscar N° Control, cédula, trabajador o equipo..."
                            else -> "Filtrar por equipo, código o talla..."
                        }
                    )
                },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("epp_search_input")
            )
        }

        // Shared Period & Item Filter Card on Tabs 1 & 2 (Entregado vs Retornado balance)
        if (activeTab == 1 || activeTab == 2) {
            item {
                EppPeriodItemFilterCard(
                    availableYears = availableYears,
                    selectedYear = selectedYear,
                    onSelectYear = { selectedYear = it },
                    selectedMonth = selectedMonth,
                    showMonthMenu = showMonthMenu,
                    onShowMonthMenu = { showMonthMenu = it },
                    onSelectMonth = { selectedMonth = it },
                    availableItems = availableItems,
                    selectedItem = selectedItemFilter,
                    showItemMenu = showItemMenu,
                    onShowItemMenu = { showItemMenu = it },
                    onSelectItem = { selectedItemFilter = it },
                    deliveredUnits = periodDeliveredUnits,
                    returnedUnits = periodReturnedUnits
                )
            }
        }

        // TAB 0: PERSONAL
        if (activeTab == 0) {
            if (configuredEstructuras.isNotEmpty()) {
                item {
                    val totalProjectedStaff = configuredEstructuras.sumOf { it.totalStaffCount() }
                    EppSurfaceCard(onClick = { showEstructuraProfiles = !showEstructuraProfiles }) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Dotación EPP / Uniformes por Estructura",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = kalpeColors.navy
                                    )
                                    Text(
                                        text = "${configuredEstructuras.size} estructuras • $totalProjectedStaff puestos proyectados (Op/Ut/Vac)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    label = if (showEstructuraProfiles) "Ocultar" else "Ver perfiles",
                                    containerColor = kalpeColors.slateContainer,
                                    contentColor = kalpeColors.slate
                                )
                            }
                            if (showEstructuraProfiles) {
                                HorizontalDivider()
                                configuredEstructuras.forEach { est ->
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = est.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            StatusPill(
                                                label = est.eppFrequency.ifBlank { "Semestral" },
                                                containerColor = kalpeColors.warningContainer,
                                                contentColor = kalpeColors.warning
                                            )
                                        }
                                        Text(
                                            text = "Líder: ${est.assignedLeaderName.ifBlank { "Por asignar" }} • ${est.operatorCount} Op / ${est.utilityCount} Ut / ${est.vacationerCount} Vac",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (est.uniformType.isNotBlank()) {
                                            Text(
                                                text = "Uniforme: ${est.uniformType}" + if (est.eppProfileNotes.isNotBlank()) " • ${est.eppProfileNotes}" else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = kalpeColors.slate
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ACTIVOS" to "Activos", "RETIRADOS" to "Inactivos", "TODOS" to "Todos").forEach { (key, label) ->
                        FilterChip(
                            selected = statusFilter == key,
                            onClick = { statusFilter = key },
                            label = { Text(label) }
                        )
                    }
                }
            }

            if (filteredWorkers.isEmpty()) {
                item {
                    ErpEmptyState(
                        icon = Icons.Rounded.Groups,
                        title = "Sin trabajadores para mostrar",
                        subtitle = "Agrega trabajadores manualmente o importa tu listado para emitir notas LOPCYMAT."
                    )
                }
            } else {
                items(filteredWorkers.take(80), key = { it.id }) { worker ->
                    val wRecords = remember(worker.id, snapshot.eppRecords) {
                        EppAnalyticsHelper.workerRecords(worker, snapshot.eppRecords)
                    }
                    val activeGear = remember(worker.id, wRecords, catalogs) {
                        EppAnalyticsHelper.computeWorkerActiveEquipment(worker, wRecords, catalogs)
                    }
                    val overdueCount = activeGear.count { it.renewalStatus == EppRenewalStatus.VENCIDO }
                    WorkerCard(
                        worker = worker,
                        activeGearCount = activeGear.size,
                        overdueCount = overdueCount,
                        onOpenProfile = { profileWorker = worker },
                        onDeliver = {
                            noteInitialType = EppRecordType.ENTREGA
                            noteInitialWorker = worker
                            noteInitialReturnItem = null
                            showBatchNoteDialog = true
                        },
                        onReturn = {
                            noteInitialType = EppRecordType.RETORNO
                            noteInitialWorker = worker
                            noteInitialReturnItem = null
                            showBatchNoteDialog = true
                        }
                    )
                }
                if (filteredWorkers.size > 80) {
                    item {
                        Text(
                            text = "Mostrando 80 de ${filteredWorkers.size} trabajadores. Usa el buscador por cédula o nombre para filtrar al instante.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // TAB 1: NOTAS Y MOVIMIENTOS
        if (activeTab == 1) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("TODOS" to "Todos", "ENTREGAS" to "Entregas", "RETORNOS" to "Retornos").forEach { (key, label) ->
                        FilterChip(
                            selected = historyFilter == key,
                            onClick = { historyFilter = key },
                            label = { Text(label) }
                        )
                    }
                }
            }

            if (groupedNotes.isEmpty()) {
                item {
                    ErpEmptyState(
                        icon = Icons.Rounded.Gavel,
                        title = "Sin notas EPP para el filtro",
                        subtitle = "Ajusta el filtro de ítem, año o mes, o emite una nueva Nota de Entrega / Retorno LOPCYMAT."
                    )
                }
            } else {
                items(groupedNotes.take(80), key = { it.key }) { note ->
                    EppGroupedNoteCard(
                        note = note,
                        onSavePdf = { pdfEditorNote = note },
                        onSharePdf = { pdfEditorNote = note }
                    )
                }
                if (groupedNotes.size > 80) {
                    item {
                        Text(
                            text = "Mostrando las 80 notas más recientes de ${groupedNotes.size}. Usa el buscador o filtros para ubicar una nota.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // TAB 2: DASHBOARD INVENTARIO EPP
        if (activeTab == 2) {
            item {
                EppSurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Consolidado por Artículo y Talla",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(
                                label = company?.shortName ?: "Empresa",
                                containerColor = kalpeColors.navyContainer,
                                contentColor = kalpeColors.navy
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = invMode == EppRecordType.ENTREGA,
                                onClick = { invMode = EppRecordType.ENTREGA },
                                label = { Text("Entregados") }
                            )
                            FilterChip(
                                selected = invMode == EppRecordType.RETORNO,
                                onClick = { invMode = EppRecordType.RETORNO },
                                label = { Text("Retornados") }
                            )
                        }

                        val totalUnits = inventoryRows.sumOf { it.totalQty }
                        val nuevosUnits = inventoryRows.filter {
                            it.itemCode.equals("NUEVO", ignoreCase = true) ||
                                it.itemCode.startsWith("UNIFN", ignoreCase = true) ||
                                it.itemCode.equals("UN24", ignoreCase = true)
                        }.sumOf { it.totalQty }
                        val usadosUnits = inventoryRows.filter {
                            it.itemCode.equals("USADO", ignoreCase = true) ||
                                it.itemCode.startsWith("UNIFU", ignoreCase = true) ||
                                it.itemCode.equals("UM24", ignoreCase = true)
                        }.sumOf { it.totalQty }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = kalpeColors.navyContainer,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        "Total ${if (invMode == EppRecordType.ENTREGA) "Entregado" else "Retornado"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = kalpeColors.navy
                                    )
                                    Text(
                                        formatQty(totalUnits),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = kalpeColors.navy
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = kalpeColors.slateContainer,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("Nuevos / Usados", style = MaterialTheme.typography.labelSmall, color = kalpeColors.slate)
                                    Text(
                                        "${formatQty(nuevosUnits)} / ${formatQty(usadosUnits)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = kalpeColors.slate
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (inventoryRows.isEmpty()) {
                item {
                    ErpEmptyState(
                        icon = Icons.Rounded.Inventory2,
                        title = "Sin movimientos en el período",
                        subtitle = "Cambia el filtro de Ítem, Año, Mes o Modo (Entregados / Retornados) para ver el consolidado."
                    )
                }
            } else {
                items(inventoryRows, key = { "${it.description}|${it.itemCode}|${it.size}" }) { row ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Código ${row.itemCode} • Talla ${row.size} • ${row.movementsCount} mov.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            StatusPill(
                                label = "${formatQty(row.totalQty)} und",
                                containerColor = if (invMode == EppRecordType.ENTREGA) kalpeColors.successContainer else kalpeColors.warningContainer,
                                contentColor = if (invMode == EppRecordType.ENTREGA) kalpeColors.success else kalpeColors.warning
                            )
                        }
                    }
                }
            }
        }
    }

    // Export Dataset + Multi-Format Dialog (always previews before Save/Share)
    if (showExportDialog) {
        EppExportDatasetDialog(
            companyName = company?.shortName ?: "Empresa",
            entregasCount = periodItemFilteredRecords.count { it.isDelivery() },
            retornosCount = periodItemFilteredRecords.count { !it.isDelivery() },
            activeWorkersCount = snapshot.workers.count { it.isActive() },
            inactiveWorkersCount = snapshot.workers.count { !it.isActive() },
            onDismiss = { showExportDialog = false },
            onPreview = { dataset, format ->
                val periodTag = buildString {
                    if (selectedYear > 0) append("$selectedYear") else append("Todos")
                    if (selectedMonth in 1..12) append("_M$selectedMonth")
                }
                val (title, subtitle, baseName, table) = when (dataset) {
                    EppExportDataset.ENTREGAS -> {
                        val recs = periodItemFilteredRecords.filter { it.isDelivery() }
                        Quadruple(
                            "HISTORIAL DE ENTREGAS EPP Y UNIFORMES",
                            "Período: $periodTag • ${selectedItemFilter ?: "Todos los ítems"} • ${recs.size} reg.",
                            "EPP_Entregas_${company?.shortName ?: "Emp"}_$periodTag",
                            UniversalExporter.eppRecordsTable(recs)
                        )
                    }
                    EppExportDataset.RETORNOS -> {
                        val recs = periodItemFilteredRecords.filter { !it.isDelivery() }
                        Quadruple(
                            "HISTORIAL DE RETORNOS EPP Y UNIFORMES",
                            "Período: $periodTag • ${selectedItemFilter ?: "Todos los ítems"} • ${recs.size} reg.",
                            "EPP_Retornos_${company?.shortName ?: "Emp"}_$periodTag",
                            UniversalExporter.eppRecordsTable(recs)
                        )
                    }
                    EppExportDataset.PERSONAL_ACTIVO -> {
                        val list = snapshot.workers.filter { it.isActive() }
                        Quadruple(
                            "LISTADO DE PERSONAL ACTIVO",
                            "${company?.name ?: "Empresa"} • ${list.size} trabajadores activos",
                            "Personal_Activo_${company?.shortName ?: "Emp"}",
                            UniversalExporter.workersTable(list)
                        )
                    }
                    EppExportDataset.PERSONAL_INACTIVO -> {
                        val list = snapshot.workers.filter { !it.isActive() }
                        Quadruple(
                            "LISTADO DE PERSONAL INACTIVO / RETIRADO",
                            "${company?.name ?: "Empresa"} • ${list.size} trabajadores inactivos",
                            "Personal_Inactivo_${company?.shortName ?: "Emp"}",
                            UniversalExporter.workersTable(list)
                        )
                    }
                }
                showExportDialog = false
                val cleanBase = baseName.replace(" ", "_")
                if (format == ExportFormat.PDF) {
                    pdfTablePreview = Triple(title, cleanBase, table)
                } else {
                    val bytes = UniversalExporter.buildExportBytes(
                        format = format,
                        title = title,
                        subtitle = subtitle,
                        company = company,
                        headers = table.first,
                        rows = table.second,
                        context = context
                    )
                    exportPreviewPayload = ExportPreviewPayload(
                        title = title,
                        subtitle = subtitle,
                        fileName = "$cleanBase.${format.ext}",
                        mimeType = format.mimeType,
                        bytes = bytes,
                        sheets = listOf(ExportPreviewSheet(dataset.label, table.first, table.second)),
                        rawTextPreview = if (format == ExportFormat.JSON || format == ExportFormat.TXT) {
                            bytes.toString(Charsets.UTF_8).take(14_000)
                        } else null,
                        onShare = { UniversalExporter.shareBytes(context, bytes, cleanBase, format, "Compartir $title") }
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

    // Mandatory Visual PDF Preview for LOPCYMAT EPP Note (with live text editor, Print, Save & Share)
    val activePdfNote = pdfEditorNote
    if (activePdfNote != null && company != null) {
        val eppTpl = snapshot.noteTemplates.firstOrNull { it.typeEnum() == NoteTemplateType.ACTA_EPP }
        val baseEppOverrides = (eppTpl?.toOverrides() ?: PdfTextOverrides()).mergedWith(
            fallbackHeaderNote = company.pdfHeaderNote,
            fallbackFooterNote = company.pdfFooterNote.ifBlank { "${company.shortName} • Control de Equipos de Protección Personal" }
        )
        val initialEppOverrides = baseEppOverrides.copy(
            title = if (activePdfNote.isDelivery) {
                baseEppOverrides.title.ifBlank { "EQUIPOS DE PROTECCIÓN PERSONAL — NOTA DE ENTREGA" }
            } else {
                "EQUIPOS DE PROTECCIÓN PERSONAL — REGISTRO DE RETORNO"
            },
            subtitle = baseEppOverrides.subtitle.ifBlank {
                if (activePdfNote.isDelivery) "NUEVA ENTREGA" else "RETORNO"
            },
            observations = activePdfNote.lines.firstOrNull()?.notes.orEmpty().ifBlank { baseEppOverrides.observations }
        )
        val kind = if (activePdfNote.isDelivery) "NOTA_EPP" else "RETORNO_EPP"
        val cleanCtrl = activePdfNote.controlNumber.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val fileName = "${kind}_${cleanCtrl}_${company.shortName.replace(" ", "_")}.pdf"
        PdfPreviewDialog(
            documentTitle = "Acta LOPCYMAT Número ${activePdfNote.controlNumber}",
            fileName = fileName,
            shareSubject = "Nota Equipos de Protección Personal Número ${activePdfNote.controlNumber} — ${activePdfNote.workerName}",
            initialOverrides = initialEppOverrides,
            buildPdf = { ov -> ErpPdfGenerator.buildEppDeliveryPdf(company, activePdfNote.lines, context, ov) },
            onNotify = onNotify,
            onDismiss = { pdfEditorNote = null }
        )
    }

    // Dialogs
    if (showWorkerForm) {
        WorkerFormDialog(
            existing = editingWorker,
            defaultCompanyName = company?.name ?: "",
            catalogs = catalogs,
            onDismiss = { showWorkerForm = false },
            onSave = { id, compName, ced, name, role, wc, status, hire, exit, shirt, pants, boot, start, end, days, inter ->
                onSaveWorker(id, companyId, compName, ced, name, role, wc, status, hire, exit, shirt, pants, boot, start, end, days, inter)
                showWorkerForm = false
            }
        )
    }

    profileWorker?.let { w ->
        val wRecs = remember(w.id, snapshot.eppRecords) {
            EppAnalyticsHelper.workerRecords(w, snapshot.eppRecords)
        }
        WorkerProfileDialog(
            worker = w,
            records = wRecs,
            catalogs = catalogs,
            onDismiss = { profileWorker = null },
            onEdit = {
                editingWorker = w
                profileWorker = null
                showWorkerForm = true
            },
            onNewDelivery = {
                noteInitialType = EppRecordType.ENTREGA
                noteInitialWorker = w
                noteInitialReturnItem = null
                profileWorker = null
                showBatchNoteDialog = true
            },
            onNewReturn = { activeItem ->
                noteInitialType = EppRecordType.RETORNO
                noteInitialWorker = w
                noteInitialReturnItem = activeItem
                profileWorker = null
                showBatchNoteDialog = true
            }
        )
    }

    if (showBatchNoteDialog) {
        EppBatchNoteDialog(
            initialType = noteInitialType,
            initialWorker = noteInitialWorker,
            initialReturnItem = noteInitialReturnItem,
            workers = snapshot.workers,
            companyRecords = snapshot.eppRecords,
            catalogProducts = snapshot.products,
            catalogs = catalogs,
            suggestedControlNumber = nextControlNumber,
            onDismiss = { showBatchNoteDialog = false },
            onConfirm = { type, worker, lines, notes, ctrl ->
                onRecordEppBatchNote(companyId, type, worker, lines, notes, ctrl)
                showBatchNoteDialog = false
            }
        )
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EppPeriodItemFilterCard(
    availableYears: List<Int>,
    selectedYear: Int,
    onSelectYear: (Int) -> Unit,
    selectedMonth: Int,
    showMonthMenu: Boolean,
    onShowMonthMenu: (Boolean) -> Unit,
    onSelectMonth: (Int) -> Unit,
    availableItems: List<String>,
    selectedItem: String?,
    showItemMenu: Boolean,
    onShowItemMenu: (Boolean) -> Unit,
    onSelectItem: (String?) -> Unit,
    deliveredUnits: Double,
    returnedUnits: Double
) {
    val monthName = EppAnalyticsHelper.MONTH_OPTIONS.firstOrNull { it.first == selectedMonth }?.second ?: "Todos"
    val netUnits = (deliveredUnits - returnedUnits).coerceAtLeast(0.0)

    EppSurfaceCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Filtros por Período e Ítem",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            // Year chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = selectedYear == 0,
                    onClick = { onSelectYear(0) },
                    label = { Text("Todos los años") }
                )
                availableYears.forEach { yr ->
                    FilterChip(
                        selected = selectedYear == yr,
                        onClick = { onSelectYear(yr) },
                        label = { Text(yr.toString()) }
                    )
                }
            }

            // Month & Item Dropdowns
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { onShowMonthMenu(true) },
                        modifier = Modifier.fillMaxWidth().testTag("epp_month_filter_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Mes: $monthName",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = showMonthMenu, onDismissRequest = { onShowMonthMenu(false) }) {
                        EppAnalyticsHelper.MONTH_OPTIONS.forEach { (num, lbl) ->
                            DropdownMenuItem(
                                text = { Text(lbl) },
                                onClick = {
                                    onSelectMonth(num)
                                    onShowMonthMenu(false)
                                }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1.3f)) {
                    OutlinedButton(
                        onClick = { onShowItemMenu(true) },
                        modifier = Modifier.fillMaxWidth().testTag("epp_item_filter_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = selectedItem ?: "Ítem: Todos",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = showItemMenu, onDismissRequest = { onShowItemMenu(false) }) {
                        DropdownMenuItem(
                            text = { Text("Todos los ítems") },
                            onClick = {
                                onSelectItem(null)
                                onShowItemMenu(false)
                            }
                        )
                        availableItems.forEach { itemDesc ->
                            DropdownMenuItem(
                                text = { Text(itemDesc, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                onClick = {
                                    onSelectItem(itemDesc)
                                    onShowItemMenu(false)
                                }
                            )
                        }
                    }
                }
            }

            // Exact Entregado vs Retornado KPI strip for the current filter
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = kalpeColors.successContainer,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("Entregado", style = MaterialTheme.typography.labelSmall, color = kalpeColors.success)
                        Text(formatQty(deliveredUnits), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = kalpeColors.success)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = kalpeColors.warningContainer,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("Retornado", style = MaterialTheme.typography.labelSmall, color = kalpeColors.warning)
                        Text(formatQty(returnedUnits), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = kalpeColors.warning)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = kalpeColors.navyContainer,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("En Uso Neto", style = MaterialTheme.typography.labelSmall, color = kalpeColors.navy)
                        Text(formatQty(netUnits), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = kalpeColors.navy)
                    }
                }
            }
        }
    }
}

@Composable
private fun EppExportDatasetDialog(
    companyName: String,
    entregasCount: Int,
    retornosCount: Int,
    activeWorkersCount: Int,
    inactiveWorkersCount: Int,
    onDismiss: () -> Unit,
    onPreview: (dataset: EppExportDataset, format: ExportFormat) -> Unit
) {
    var selectedDataset by remember { mutableStateOf(EppExportDataset.ENTREGAS) }
    var selectedFormat by remember { mutableStateOf(ExportFormat.EXCEL) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Exportar Control EPP ($companyName)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("1. Selecciona los datos a previsualizar:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                EppExportDataset.entries.forEach { ds ->
                    val count = when (ds) {
                        EppExportDataset.ENTREGAS -> entregasCount
                        EppExportDataset.RETORNOS -> retornosCount
                        EppExportDataset.PERSONAL_ACTIVO -> activeWorkersCount
                        EppExportDataset.PERSONAL_INACTIVO -> inactiveWorkersCount
                    }
                    val isSel = selectedDataset == ds
                    Surface(
                        onClick = { selectedDataset = ds },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSel) NavyContainer.copy(alpha = 0.6f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (isSel) NavyPrimary else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            RadioButton(selected = isSel, onClick = { selectedDataset = ds })
                            Spacer(Modifier.width(4.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ds.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                                Text("$count registros", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text("2. Formato de archivo:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                ExportFormat.entries.forEach { fmt ->
                    val isSel = selectedFormat == fmt
                    Surface(
                        onClick = { selectedFormat = fmt },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSel) CyanContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (isSel) CyanSecondary else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            RadioButton(selected = isSel, onClick = { selectedFormat = fmt })
                            Spacer(Modifier.width(4.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(fmt.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Text(fmt.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onPreview(selectedDataset, selectedFormat) },
                modifier = Modifier.testTag("epp_export_preview_button")
            ) {
                Text("Ver Vista Previa")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}

@Composable
private fun EppSurfaceCard(
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(modifier = Modifier.padding(14.dp)) { content() }
        }
    } else {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(modifier = Modifier.padding(14.dp)) { content() }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkerCard(
    worker: Worker,
    activeGearCount: Int,
    overdueCount: Int,
    onOpenProfile: () -> Unit,
    onDeliver: () -> Unit,
    onReturn: () -> Unit
) {
    val displayName = worker.fullName.ifBlank { worker.cedula.ifBlank { "Trabajador" } }
    val isBackup = worker.role.contains("BACKUP", ignoreCase = true) ||
        worker.workCenter.contains("BACKUP", ignoreCase = true)
    EppSurfaceCard(onClick = onOpenProfile) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Badge, contentDescription = null, tint = kalpeColors.navy, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${worker.cedula} • ${worker.role.ifBlank { "Personal" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    label = worker.statusEnum().label,
                    containerColor = if (worker.isActive()) EmeraldContainer else CrimsonContainer,
                    contentColor = if (worker.isActive()) EmeraldSuccess else CrimsonDanger
                )
            }

            Text(
                text = "${worker.workCenter.ifBlank { "Sin sede" }} • C:${worker.shirtSize} P:${worker.pantsSize} B:${worker.bootSize}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (isBackup || overdueCount > 0 || activeGearCount > 0) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isBackup) {
                        StatusPill(
                            label = "Backup • ${worker.companyName.ifBlank { "Empresa Origen" }}",
                            containerColor = kalpeColors.navyContainer,
                            contentColor = kalpeColors.navy
                        )
                    }
                    if (overdueCount > 0) {
                        StatusPill(
                            label = "$overdueCount vencido${if (overdueCount == 1) "" else "s"}",
                            containerColor = kalpeColors.dangerContainer,
                            contentColor = kalpeColors.danger
                        )
                    } else if (activeGearCount > 0) {
                        StatusPill(
                            label = "$activeGearCount activo${if (activeGearCount == 1) "" else "s"}",
                            containerColor = kalpeColors.slateContainer,
                            contentColor = kalpeColors.slate
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenProfile,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("Ficha", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                FilledTonalButton(
                    onClick = onDeliver,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("Entregar", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onReturn,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("Retorno", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun EppGroupedNoteCard(
    note: EppGroupedNote,
    onSavePdf: () -> Unit,
    onSharePdf: () -> Unit
) {
    EppSurfaceCard {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "N° ${note.controlNumber} • ${note.workerName.ifBlank { note.workerCedula.ifBlank { "Trabajador" } }}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${note.workerCedula} • ${note.workCenter.ifBlank { "Sede" }} • ${note.dateIso}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(6.dp))
                StatusPill(
                    label = if (note.isDelivery) "Entrega (${note.lines.size})" else "Retorno (${note.lines.size})",
                    containerColor = if (note.isDelivery) kalpeColors.successContainer else kalpeColors.warningContainer,
                    contentColor = if (note.isDelivery) kalpeColors.success else kalpeColors.warning
                )
            }

            HorizontalDivider()

            note.lines.take(5).forEach { line ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "• ${line.itemDescription}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${line.itemCode} • T.${line.size} • x${formatQty(line.quantity)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = kalpeColors.navy
                    )
                }
            }
            if (note.lines.size > 5) {
                Text(
                    text = "+ ${note.lines.size - 5} ítem(s) adicionales en esta nota",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onSavePdf,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF LOPCYMAT", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onSharePdf,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Compartir", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
    }
}
