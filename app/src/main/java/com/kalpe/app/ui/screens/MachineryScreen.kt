package com.kalpe.app.ui.screens

import com.kalpe.app.ui.components.spotlightTarget

import com.kalpe.app.ui.theme.kalpeColors
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PrecisionManufacturing
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.importer.ImportEntityType
import com.kalpe.app.data.model.MachineryAsset
import com.kalpe.app.data.model.MachineryCatalogData
import com.kalpe.app.data.model.MachineryMoveType
import com.kalpe.app.data.model.MachineryMovement
import com.kalpe.app.data.model.MachineryServiceConfig
import com.kalpe.app.data.model.MachineryStatus
import com.kalpe.app.data.model.MaintenanceFrequency
import com.kalpe.app.data.model.MaintenanceShift
import com.kalpe.app.data.model.MaintenanceStatus
import com.kalpe.app.data.model.MaintenanceTask
import com.kalpe.app.data.model.NoteTemplateType
import com.kalpe.app.data.model.PdfTextOverrides
import com.kalpe.app.data.pdf.DepartmentPdfGenerator
import com.kalpe.app.data.pdf.ErpPdfGenerator
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.KpiCard
import com.kalpe.app.ui.components.PdfPreviewDialog
import com.kalpe.app.ui.components.QrLabelDialog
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private sealed class MachineryPdfEditorRequest {
    data object ScheduleReport : MachineryPdfEditorRequest()
    data class MonthlyCalendar(val year: Int, val month: Int) : MachineryPdfEditorRequest()
    data class TransferNote(val movement: MachineryMovement, val asset: MachineryAsset?) : MachineryPdfEditorRequest()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MachineryScreen(
    snapshot: ErpWorkspaceSnapshot,
    machineryCatalog: MachineryCatalogData,
    onSaveAsset: (
        existingId: String?,
        companyId: String,
        code: String,
        previousCode: String,
        category: String,
        description: String,
        model: String,
        quantity: Double,
        currentLocation: String,
        status: MachineryStatus,
        observations: String
    ) -> Unit,
    onRecordMovement: (
        companyId: String,
        asset: MachineryAsset,
        movementType: MachineryMoveType,
        destinationLocation: String,
        resultingStatus: MachineryStatus,
        transportName: String,
        receiverName: String,
        reason: String,
        notes: String
    ) -> Unit,
    onSaveMaintenanceTask: (
        existingId: String?,
        companyId: String,
        asset: MachineryAsset?,
        assetCode: String,
        assetDescription: String,
        location: String,
        technicianName: String,
        frequency: MaintenanceFrequency,
        shift: MaintenanceShift,
        scheduledDate: String,
        status: MaintenanceStatus,
        notes: String
    ) -> Unit,
    onUpdateMaintenanceStatus: (taskId: String, newStatus: MaintenanceStatus, notes: String, newDate: String?) -> Unit,
    onUpdateServiceConfig: (MachineryServiceConfig) -> Unit,
    onGenerateMonthlySchedule: (companyId: String, yearMonth: String, assets: List<MachineryAsset>, existingTasks: List<MaintenanceTask>, overwriteExisting: Boolean) -> Unit,
    onClearMaintenanceMonth: (companyId: String, yearMonth: String) -> Unit = { _, _ -> },
    onSaveTechnician: (
        existingId: String?,
        companyId: String,
        fullName: String,
        phone: String,
        specialty: String,
        zone: String,
        active: Boolean,
        availableWeekdays: List<Int>,
        allowWeekends: Boolean,
        printSymbol: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onDeleteTechnician: (String) -> Unit = {},
    onUpdateCustomMachineryCategories: (List<String>) -> Unit = {},
    onOpenImporter: (ImportEntityType) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val company = snapshot.activeCompany
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<MachineryStatus?>(null) }
    var locationFilter by remember { mutableStateOf<String?>(null) }
    var showCategoryBoard by remember { mutableStateOf(false) }
    var showCustomMachineryCategoriesDialog by remember { mutableStateOf(false) }
    var showTechniciansDialog by remember { mutableStateOf(false) }

    // Schedule filters & Calendar state
    var maintenanceFilter by remember { mutableStateOf<MaintenanceStatus?>(null) }
    var shiftFilter by remember { mutableStateOf<MaintenanceShift?>(null) }
    var techFilter by remember { mutableStateOf<String?>(null) }
    var scheduleViewCalendar by remember { mutableStateOf(true) }

    val initialYm = remember(snapshot.maintenanceTasks) {
        val sample = snapshot.maintenanceTasks.firstOrNull { it.scheduledDate.length >= 7 }?.scheduledDate
        if (sample != null) {
            val y = sample.take(4).toIntOrNull()
            val m = sample.drop(5).take(2).toIntOrNull()
            if (y != null && m != null && m in 1..12) y to m else null
        } else null
    } ?: remember {
        val c = Calendar.getInstance()
        c.get(Calendar.YEAR) to (c.get(Calendar.MONTH) + 1)
    }
    var calendarYear by remember(initialYm) { mutableIntStateOf(initialYm.first) }
    var calendarMonth by remember(initialYm) { mutableIntStateOf(initialYm.second) }
    var selectedCalendarDay by remember { mutableStateOf<Int?>(null) }

    // Movement filters
    var moveTypeFilter by remember { mutableStateOf<MachineryMoveType?>(null) }

    // Dialog states
    var showAssetDialog by remember { mutableStateOf(false) }
    var editingAsset by remember { mutableStateOf<MachineryAsset?>(null) }
    var transferTarget by remember { mutableStateOf<Pair<MachineryAsset?, MachineryMoveType>?>(null) }
    var showTaskDialog by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<MaintenanceTask?>(null) }
    var outcomeTarget by remember { mutableStateOf<Pair<MaintenanceTask, MaintenanceStatus>?>(null) }
    var editingServiceConfig by remember { mutableStateOf<MachineryServiceConfig?>(null) }
    var showGenerateScheduleDialog by remember { mutableStateOf(false) }
    var confirmClearMonthYm by remember { mutableStateOf<String?>(null) }
    var qrLabelAsset by remember { mutableStateOf<MachineryAsset?>(null) }
    var pdfEditorRequest by remember { mutableStateOf<MachineryPdfEditorRequest?>(null) }

    var pendingPdfBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingPdfLabel by remember { mutableStateOf("Documento PDF") }
    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val bytes = pendingPdfBytes
        pendingPdfBytes = null
        if (uri != null && bytes != null) {
            ErpPdfGenerator.writeBytesToUri(context, uri, bytes)
                .onSuccess { onNotify("$pendingPdfLabel guardado correctamente.") }
                .onFailure { onNotify(it.localizedMessage ?: "No se pudo guardar el PDF.") }
        }
    }

    val assets = snapshot.machineryAssets
    val movements = snapshot.machineryMovements
    val tasks = snapshot.maintenanceTasks

    val totalUnits = assets.sumOf { it.quantity }.toInt()
    val operationalUnits = assets.filter { it.statusEnum() == MachineryStatus.OPERATIVA }.sumOf { it.quantity }.toInt()
    val repairUnits = assets.filter { it.statusEnum() == MachineryStatus.POR_REPARAR }.sumOf { it.quantity }.toInt()
    val outUnits = assets.filter { it.statusEnum() == MachineryStatus.SIN_REPARACION }.sumOf { it.quantity }.toInt()
    val executedTasks = tasks.count { it.statusEnum() == MaintenanceStatus.EJECUTADA }

    val defaultWarehouse = company?.warehouseName?.ifBlank { "ALMACÉN PRINCIPAL" } ?: "ALMACÉN PRINCIPAL"
    val extraDefaultLocs = listOf(defaultWarehouse, "TALLER EXTERNO").distinct()
    val suggestedLocations = remember(snapshot.clients, assets, defaultWarehouse) {
        (extraDefaultLocs +
            snapshot.clients.map { it.name } +
            assets.map { it.currentLocation })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
    }
    val mergedTechnicianNames = remember(snapshot.machineryTechnicians) {
        snapshot.machineryTechnicians
            .filter { it.active }
            .map { it.fullName.trim() }
            .filter { it.isNotBlank() }
            .distinct()
    }

    val mergedServiceConfigs = remember(machineryCatalog.serviceConfigs, assets, mergedTechnicianNames) {
        val byLoc = machineryCatalog.serviceConfigs.associateBy { it.location.uppercase(Locale.ROOT) }.toMutableMap()
        assets.map { it.currentLocation.trim() }.filter { it.isNotBlank() }.distinct().forEach { loc ->
            val key = loc.uppercase(Locale.ROOT)
            if (key !in byLoc) {
                val isWarehouse = key.contains("ALMACEN") || key.contains("TALLER")
                byLoc[key] = MachineryServiceConfig(
                    location = loc,
                    included = !isWarehouse,
                    frequency = MaintenanceFrequency.MENSUAL.code,
                    shiftV1 = MaintenanceShift.MANANA.code,
                    techV1 = mergedTechnicianNames.firstOrNull() ?: "",
                    dayV1 = 10
                )
            }
        }
        byLoc.values.sortedWith(compareByDescending<MachineryServiceConfig> { it.included }.thenBy { it.location })
    }

    val filteredAssets = remember(assets, searchQuery, statusFilter, locationFilter) {
        assets.filter { a ->
            val matchesQ = SearchUtils.matchesNormalized(searchQuery, a.code, a.previousCode, a.description, a.category, a.model, a.currentLocation)
            val matchesSt = statusFilter == null || a.statusEnum() == statusFilter
            val matchesLoc = locationFilter == null || a.currentLocation.equals(locationFilter, ignoreCase = true)
            matchesQ && matchesSt && matchesLoc
        }
    }

    val filteredTasks = remember(tasks, searchQuery, maintenanceFilter, shiftFilter, techFilter) {
        tasks.filter { t ->
            val matchesQ = SearchUtils.matchesNormalized(searchQuery, t.assetCode, t.assetDescription, t.location, t.technicianName)
            val matchesSt = maintenanceFilter == null || t.statusEnum() == maintenanceFilter
            val matchesSh = shiftFilter == null || t.shiftEnum() == shiftFilter
            val matchesTech = techFilter == null || t.technicianName.equals(techFilter, ignoreCase = true)
            matchesQ && matchesSt && matchesSh && matchesTech
        }.sortedWith(compareBy<MaintenanceTask> { it.scheduledDate }.thenBy { it.location }.thenBy { it.assetCode })
    }

    val displayedTasks = remember(filteredTasks, scheduleViewCalendar, calendarYear, calendarMonth, selectedCalendarDay) {
        if (!scheduleViewCalendar) {
            filteredTasks
        } else {
            val monthPrefix = String.format(Locale.US, "%04d-%02d-", calendarYear, calendarMonth)
            val dayExact = selectedCalendarDay?.let { String.format(Locale.US, "%04d-%02d-%02d", calendarYear, calendarMonth, it) }
            filteredTasks.filter { t ->
                if (dayExact != null) t.scheduledDate.startsWith(dayExact)
                else t.scheduledDate.startsWith(monthPrefix)
            }
        }
    }

    val filteredMovements = remember(movements, searchQuery, moveTypeFilter) {
        movements.filter { mv ->
            val matchesQ = SearchUtils.matchesNormalized(searchQuery, mv.controlNumber, mv.assetCode, mv.assetDescription, mv.originLocation, mv.destinationLocation, mv.receiverName)
            val matchesType = moveTypeFilter == null || mv.moveTypeEnum() == moveTypeFilter
            matchesQ && matchesType
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 12.dp,
            modifier = Modifier.spotlightTarget("machinery_tabs_bar")
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Flota ($totalUnits)", maxLines = 1) },
                modifier = Modifier.testTag("machinery_tab_fleet")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Cronograma (${tasks.size})", maxLines = 1) },
                modifier = Modifier.testTag("machinery_tab_maintenance")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Sedes (${mergedServiceConfigs.count { it.included }})", maxLines = 1) },
                modifier = Modifier.testTag("machinery_tab_services")
            )
            Tab(
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                text = { Text("Notas TR/RT (${movements.size})", maxLines = 1) },
                modifier = Modifier.testTag("machinery_tab_transfers")
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Fleet KPI Strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiCard(
                        title = "Operativas",
                        value = "$operationalUnits / $totalUnits",
                        subtitle = if (totalUnits > 0) "${(operationalUnits * 100 / totalUnits)}% disponible" else "Sin equipos",
                        icon = Icons.Rounded.PrecisionManufacturing,
                        accentColor = kalpeColors.success,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Taller / Baja",
                        value = "$repairUnits / $outUnits",
                        subtitle = "$executedTasks/${tasks.size} visitas ejec.",
                        icon = Icons.Rounded.Build,
                        accentColor = if (repairUnits > 0) kalpeColors.warning else kalpeColors.slate,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Action Toolbar (Action buttons above search bar for consistency)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                when (selectedTab) {
                                    1 -> {
                                        editingTask = null
                                        showTaskDialog = true
                                    }
                                    3 -> transferTarget = null to MachineryMoveType.TRASLADO
                                    else -> {
                                        editingAsset = null
                                        showAssetDialog = true
                                    }
                                }
                            },
                            enabled = company != null && (selectedTab != 3 || assets.isNotEmpty()),
                            modifier = Modifier
                                .testTag("machinery_primary_action_button")
                                .spotlightTarget("machinery_primary_action_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when (selectedTab) {
                                    1 -> "Nueva Visita"
                                    3 -> "Nota TR / RT"
                                    else -> "Nuevo Equipo"
                                }
                            )
                        }

                        if (selectedTab == 0) {
                            OutlinedButton(
                                onClick = { showCustomMachineryCategoriesDialog = true },
                                modifier = Modifier.testTag("manage_machinery_categories_button")
                            ) {
                                Text("Categorías")
                            }
                            if (assets.isNotEmpty()) {
                                FilledTonalButton(
                                    onClick = { showCategoryBoard = !showCategoryBoard },
                                    modifier = Modifier.testTag("toggle_fleet_board_button")
                                ) {
                                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (showCategoryBoard) "Ocultar Tablero" else "Tablero")
                                }
                                OutlinedButton(
                                    onClick = { transferTarget = null to MachineryMoveType.TRASLADO }
                                ) {
                                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Traslado / Retiro")
                                }
                            }
                        }

                        if (selectedTab == 1 || selectedTab == 2) {
                            FilledTonalButton(
                                onClick = { showTechniciansDialog = true },
                                modifier = Modifier.testTag("manage_technicians_button")
                            ) {
                                Icon(Icons.Rounded.Engineering, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Técnicos (${mergedTechnicianNames.size})")
                            }
                        }

                        OutlinedButton(
                            onClick = { onOpenImporter(ImportEntityType.MACHINERY) },
                            modifier = Modifier.testTag("import_machinery_button")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importar")
                        }
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        placeholder = {
                            Text(
                                when (selectedTab) {
                                    0 -> "Buscar por equipo, código AM-, sede o marca..."
                                    1 -> "Buscar visita por equipo, sede o técnico..."
                                    2 -> "Buscar sede o servicio..."
                                    else -> "Buscar nota TR/RT, equipo o receptor..."
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("machinery_search_input")
                    )

                    // Tab-specific filters
                    when (selectedTab) {
                        0 -> {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilterChip(
                                    selected = statusFilter == null && locationFilter == null,
                                    onClick = {
                                        statusFilter = null
                                        locationFilter = null
                                    },
                                    label = { Text("Todos (${assets.size})") }
                                )
                                MachineryStatus.entries.forEach { st ->
                                    val count = assets.count { it.statusEnum() == st }
                                    FilterChip(
                                        selected = statusFilter == st,
                                        onClick = { statusFilter = if (statusFilter == st) null else st },
                                        label = { Text("${st.label} ($count)") }
                                    )
                                }
                                val keyLocations = listOf(defaultWarehouse, "TALLER EXTERNO").distinct()
                                keyLocations.forEach { keyLoc ->
                                    val count = assets.count { it.currentLocation.equals(keyLoc, ignoreCase = true) }
                                    if (count > 0) {
                                        FilterChip(
                                            selected = locationFilter.equals(keyLoc, ignoreCase = true),
                                            onClick = {
                                                locationFilter = if (locationFilter.equals(keyLoc, ignoreCase = true)) null else keyLoc
                                            },
                                            label = { Text("$keyLoc ($count)") }
                                        )
                                    }
                                }
                            }
                        }
                        1 -> {
                            // Lista / Calendario Visual toggle + Status/Shift filters
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = scheduleViewCalendar,
                                    onClick = { scheduleViewCalendar = true },
                                    leadingIcon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Calendario Visual") },
                                    modifier = Modifier.testTag("machinery_view_calendar")
                                )
                                FilterChip(
                                    selected = !scheduleViewCalendar,
                                    onClick = { scheduleViewCalendar = false },
                                    leadingIcon = { Icon(Icons.Rounded.FormatListBulleted, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Lista Completa") },
                                    modifier = Modifier.testTag("machinery_view_list")
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilterChip(
                                    selected = maintenanceFilter == null,
                                    onClick = { maintenanceFilter = null },
                                    label = { Text("Todas (${tasks.size})") }
                                )
                                MaintenanceStatus.entries.forEach { st ->
                                    val c = tasks.count { it.statusEnum() == st }
                                    FilterChip(
                                        selected = maintenanceFilter == st,
                                        onClick = { maintenanceFilter = if (maintenanceFilter == st) null else st },
                                        label = { Text("${st.label} ($c)") }
                                    )
                                }
                                MaintenanceShift.entries.forEach { sh ->
                                    FilterChip(
                                        selected = shiftFilter == sh,
                                        onClick = { shiftFilter = if (shiftFilter == sh) null else sh },
                                        label = { Text("Turno ${sh.label}") }
                                    )
                                }
                            }
                        }
                        3 -> {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilterChip(
                                    selected = moveTypeFilter == null,
                                    onClick = { moveTypeFilter = null },
                                    label = { Text("Todas (${movements.size})") }
                                )
                                MachineryMoveType.entries.forEach { mt ->
                                    val c = movements.count { it.moveTypeEnum() == mt }
                                    FilterChip(
                                        selected = moveTypeFilter == mt,
                                        onClick = { moveTypeFilter = if (moveTypeFilter == mt) null else mt },
                                        label = { Text("${mt.label} (${mt.prefix}: $c)") }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Tab Content
            when (selectedTab) {
                0 -> {
                    if (showCategoryBoard && assets.isNotEmpty()) {
                        item { FleetCategoryControlBoard(assets = assets) }
                    }
                    if (filteredAssets.isEmpty()) {
                        item {
                            ErpEmptyState(
                                icon = Icons.Rounded.PrecisionManufacturing,
                                title = "Sin maquinarias registradas",
                                subtitle = "Registra equipos en la empresa activa o importa tu inventario de flota."
                            )
                        }
                    } else {
                        items(filteredAssets, key = { it.id }) { asset ->
                            MachineryAssetCard(
                                asset = asset,
                                onEdit = {
                                    editingAsset = asset
                                    showAssetDialog = true
                                },
                                onTransfer = { transferTarget = asset to MachineryMoveType.TRASLADO },
                                onReturnToBase = { transferTarget = asset to MachineryMoveType.RETIRO },
                                onShowQr = { qrLabelAsset = asset }
                            )
                        }
                    }
                }

                1 -> {
                    val activeCalendarYm = String.format(Locale.US, "%04d-%02d", calendarYear, calendarMonth)
                    val hasTasksInCalendarMonth = tasks.any { it.scheduledDate.startsWith("$activeCalendarYm-") }
                    item {
                        MaintenanceComplianceHeaderCard(
                            periodLabel = machineryCatalog.activePeriod,
                            tasks = tasks,
                            selectedTech = techFilter,
                            technicians = snapshot.machineryTechnicians,
                            canClearMonth = hasTasksInCalendarMonth && company != null,
                            onSelectTech = { techFilter = it },
                            onGenerateMonth = { showGenerateScheduleDialog = true },
                            onClearMonth = { confirmClearMonthYm = activeCalendarYm },
                            onOpenSchedulePdfEditor = {
                                pdfEditorRequest = MachineryPdfEditorRequest.ScheduleReport
                            },
                            onOpenCalendarPdfEditor = {
                                pdfEditorRequest = MachineryPdfEditorRequest.MonthlyCalendar(calendarYear, calendarMonth)
                            }
                        )
                    }

                    if (scheduleViewCalendar) {
                        item {
                            MaintenanceMonthlyCalendarCard(
                                year = calendarYear,
                                month1To12 = calendarMonth,
                                tasks = filteredTasks,
                                selectedDay = selectedCalendarDay,
                                technicians = snapshot.machineryTechnicians,
                                onChangeMonth = { y, m ->
                                    calendarYear = y
                                    calendarMonth = m
                                },
                                onSelectDay = { selectedCalendarDay = it }
                            )
                        }
                        if (selectedCalendarDay != null) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Visitas del día $selectedCalendarDay/${String.format(Locale.US, "%02d", calendarMonth)}/$calendarYear (${displayedTasks.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = kalpeColors.navy
                                    )
                                    OutlinedButton(onClick = { selectedCalendarDay = null }) {
                                        Text("Ver todo el mes")
                                    }
                                }
                            }
                        }
                    }

                    if (displayedTasks.isEmpty()) {
                        item {
                            ErpEmptyState(
                                icon = Icons.Rounded.CalendarMonth,
                                title = if (selectedCalendarDay != null) "Sin visitas para este día" else "Sin visitas de mantenimiento",
                                subtitle = "Genera el cronograma del mes desde las sedes activas o cambia el mes seleccionado."
                            )
                        }
                    } else {
                        items(displayedTasks, key = { it.id }) { task ->
                            MaintenanceTaskCardEnhanced(
                                task = task,
                                availableTechnicians = mergedTechnicianNames,
                                technicians = snapshot.machineryTechnicians,
                                onQuickChangeTechnician = { newTech ->
                                    if (company != null) {
                                        val linked = assets.firstOrNull { it.id == task.assetId || it.code == task.assetCode }
                                        onSaveMaintenanceTask(
                                            task.id,
                                            company.id,
                                            linked,
                                            task.assetCode,
                                            task.assetDescription,
                                            task.location,
                                            newTech,
                                            task.frequencyEnum(),
                                            task.shiftEnum(),
                                            task.scheduledDate,
                                            task.statusEnum(),
                                            task.notes
                                        )
                                    }
                                },
                                onEdit = {
                                    editingTask = task
                                    showTaskDialog = true
                                },
                                onMarkOutcome = { targetStatus ->
                                    outcomeTarget = task to targetStatus
                                }
                            )
                        }
                    }
                }

                2 -> {
                    val filteredConfigs = mergedServiceConfigs.filter { cfg ->
                        SearchUtils.matchesNormalized(searchQuery, cfg.location, cfg.techV1, cfg.techV2)
                    }
                    if (filteredConfigs.isEmpty()) {
                        item {
                            ErpEmptyState(
                                icon = Icons.Rounded.LocationOn,
                                title = "Sin sedes configuradas",
                                subtitle = "Las ubicaciones de tus equipos aparecerán aquí para definir frecuencia, turno y técnico asignado."
                            )
                        }
                    } else {
                        items(filteredConfigs, key = { it.location }) { cfg ->
                            val locAssets = assets.filter { it.currentLocation.equals(cfg.location, ignoreCase = true) }
                            val opCount = locAssets.count { it.statusEnum() == MachineryStatus.OPERATIVA }
                            val repCount = locAssets.count { it.statusEnum() == MachineryStatus.POR_REPARAR }
                            ServiceScheduleConfigCard(
                                config = cfg,
                                operationalCount = opCount,
                                repairCount = repCount,
                                onToggleIncluded = { isOn -> onUpdateServiceConfig(cfg.copy(included = isOn)) },
                                onEdit = { editingServiceConfig = cfg }
                            )
                        }
                    }
                }

                else -> {
                    if (filteredMovements.isEmpty()) {
                        item {
                            ErpEmptyState(
                                icon = Icons.Rounded.SwapHoriz,
                                title = "Sin notas de traslado o retiro",
                                subtitle = "Al registrar un traslado (TR) o retiro (RT), la ubicación del equipo se actualiza y se genera su nota oficial en PDF."
                            )
                        }
                    } else {
                        items(filteredMovements, key = { it.id }) { mv ->
                            val linkedAsset = assets.firstOrNull { it.id == mv.assetId || it.code == mv.assetCode }
                            MachineryMovementCard(
                                movement = mv,
                                onSavePdf = { pdfEditorRequest = MachineryPdfEditorRequest.TransferNote(mv, linkedAsset) },
                                onSharePdf = { pdfEditorRequest = MachineryPdfEditorRequest.TransferNote(mv, linkedAsset) }
                            )
                        }
                    }
                }
            }
        }
    }

    // Mandatory Visual PDF Preview Dialog (with live Text Editor, Print, Save & Share)
    val activePdfReq = pdfEditorRequest
    if (activePdfReq != null && company != null) {
        val scheduleTpl = snapshot.noteTemplates.firstOrNull { it.typeEnum() == NoteTemplateType.CRONOGRAMA_MAQUINARIA }
        val trTpl = snapshot.noteTemplates.firstOrNull { it.typeEnum() == NoteTemplateType.MAQUINARIA_TR_RT }
        when (activePdfReq) {
            MachineryPdfEditorRequest.ScheduleReport -> {
                val mode = if (executedTasks > 0) "EJECUTADO Y SEGUIMIENTO" else "PLANIFICACIÓN"
                val initial = (scheduleTpl?.toOverrides() ?: PdfTextOverrides()).mergedWith(
                    fallbackTitle = "CRONOGRAMA DE MANTENIMIENTO PREVENTIVO",
                    fallbackSubtitle = mode,
                    fallbackHeaderNote = company.pdfHeaderNote,
                    fallbackIntroText = company.pdfMachineryIntro,
                    fallbackFooterNote = company.pdfFooterNote.ifBlank { "${company.shortName} • Control de Flota" }
                )
                PdfPreviewDialog(
                    documentTitle = "Informe Cronograma y Flota (${company.shortName})",
                    fileName = "Cronograma_Mantenimiento_${machineryCatalog.activePeriod.replace(' ', '_')}.pdf",
                    shareSubject = "Cronograma Mantenimiento Preventivo - ${company.shortName}",
                    initialOverrides = initial,
                    buildPdf = { ov ->
                        ErpPdfGenerator.buildMaintenanceSchedulePdf(
                            company = company,
                            periodLabel = machineryCatalog.activePeriod,
                            tasks = filteredTasks.ifEmpty { tasks },
                            modeLabel = mode,
                            context = context,
                            overrides = ov,
                            allAssets = assets,
                            technicians = snapshot.machineryTechnicians
                        )
                    },
                    onNotify = onNotify,
                    onDismiss = { pdfEditorRequest = null }
                )
            }

            is MachineryPdfEditorRequest.MonthlyCalendar -> {
                val ymTag = String.format(Locale.US, "%04d-%02d", activePdfReq.year, activePdfReq.month)
                val initial = (scheduleTpl?.toOverrides() ?: PdfTextOverrides()).mergedWith(
                    fallbackTitle = "CRONOGRAMA DE MANTENIMIENTO PREVENTIVO — $ymTag",
                    fallbackSubtitle = "${company.name} (${company.rif})",
                    fallbackHeaderNote = company.pdfHeaderNote,
                    fallbackIntroText = company.pdfMachineryIntro,
                    fallbackFooterNote = company.pdfFooterNote.ifBlank { "${company.shortName} • Calendario Visual" }
                )
                PdfPreviewDialog(
                    documentTitle = "Calendario Mensual $ymTag (${company.shortName})",
                    fileName = "Calendario_Mantenimiento_${ymTag}_${company.shortName.replace(' ', '_')}.pdf",
                    shareSubject = "Calendario Mensual de Mantenimiento $ymTag — ${company.shortName}",
                    initialOverrides = initial,
                    buildPdf = { ov ->
                        DepartmentPdfGenerator.buildMaintenanceCalendarPdf(
                            company = company,
                            year = activePdfReq.year,
                            month1To12 = activePdfReq.month,
                            tasks = filteredTasks.ifEmpty { tasks },
                            context = context,
                            overrides = ov,
                            technicians = snapshot.machineryTechnicians
                        )
                    },
                    onNotify = onNotify,
                    onDismiss = { pdfEditorRequest = null }
                )
            }

            is MachineryPdfEditorRequest.TransferNote -> {
                val mv = activePdfReq.movement
                val isTransfer = mv.moveTypeEnum() == MachineryMoveType.TRASLADO
                val initial = (trTpl?.toOverrides() ?: PdfTextOverrides()).mergedWith(
                    fallbackTitle = if (isTransfer) "NOTA DE TRASLADO DE MAQUINARIA" else "NOTA DE RETIRO DE MAQUINARIA",
                    fallbackSubtitle = mv.moveTypeEnum().label.uppercase(Locale.ROOT),
                    fallbackHeaderNote = company.pdfHeaderNote,
                    fallbackIntroText = company.pdfMachineryIntro,
                    fallbackFooterNote = company.pdfFooterNote
                ).let { base ->
                    if (mv.notes.isNotBlank()) base.copy(observations = mv.notes) else base
                }
                PdfPreviewDialog(
                    documentTitle = "Nota ${mv.controlNumber} — ${mv.assetCode}",
                    fileName = "${mv.controlNumber}_${mv.assetCode}.pdf",
                    shareSubject = "Nota ${mv.controlNumber} - ${mv.assetCode}",
                    initialOverrides = initial,
                    buildPdf = { ov ->
                        ErpPdfGenerator.buildMachineryTransferPdf(company, mv, activePdfReq.asset, context, ov)
                    },
                    onNotify = onNotify,
                    onDismiss = { pdfEditorRequest = null }
                )
            }
        }
    }

    // Dialogs
    if (showAssetDialog && company != null) {
        MachineryAssetDialog(
            existing = editingAsset,
            catalog = machineryCatalog,
            existingAssets = assets,
            customCategories = snapshot.settings.customMachineryCategories,
            controlledLocations = suggestedLocations,
            onDismiss = { showAssetDialog = false },
            onSave = { id, code, prev, cat, desc, model, qty, loc, st, obs ->
                onSaveAsset(id, company.id, code, prev, cat, desc, model, qty, loc, st, obs)
                showAssetDialog = false
            }
        )
    }

    if (showCustomMachineryCategoriesDialog) {
        com.kalpe.app.ui.components.CustomCategoriesManagerDialog(
            title = "Categorías de Maquinaria",
            subtitle = "Crea, edita o elimina tipos de equipos y sus prefijos (ej. ASP|ASPIRADORA, PUL|PULIDORA) para generar correlativos automáticos.",
            baseCategories = com.kalpe.app.data.util.InventoryCorrelativeHelper.BASE_MACHINERY_CATEGORIES,
            initialCustomRaw = snapshot.settings.customMachineryCategories,
            onDismiss = { showCustomMachineryCategoriesDialog = false },
            onSave = { nextList ->
                onUpdateCustomMachineryCategories(nextList)
                showCustomMachineryCategoriesDialog = false
            }
        )
    }

    val activeTransfer = transferTarget
    if (activeTransfer != null && company != null) {
        MachineryMovementDialog(
            initialAsset = activeTransfer.first,
            initialMoveType = activeTransfer.second,
            assets = assets,
            suggestedLocations = suggestedLocations,
            defaultWarehouse = defaultWarehouse,
            onDismiss = { transferTarget = null },
            onConfirm = { asset, type, dest, resStatus, transport, receiver, reason, notes ->
                onRecordMovement(company.id, asset, type, dest, resStatus, transport, receiver, reason, notes)
                transferTarget = null
            }
        )
    }

    if (showTaskDialog && company != null) {
        MaintenanceTaskDialog(
            existing = editingTask,
            assets = assets,
            catalog = machineryCatalog,
            controlledLocations = suggestedLocations,
            availableTechnicians = mergedTechnicianNames,
            technicianProfiles = snapshot.machineryTechnicians,
            onDismiss = { showTaskDialog = false },
            onSave = { id, asset, code, desc, loc, tech, freq, shift, date, st, notes ->
                onSaveMaintenanceTask(id, company.id, asset, code, desc, loc, tech, freq, shift, date, st, notes)
                showTaskDialog = false
            }
        )
    }

    if (showTechniciansDialog && company != null) {
        val loanedIds = remember(snapshot.workerLoans, company.id) {
            snapshot.workerLoans
                .filter { it.isCurrentlyActive() && it.borrowingCompanyId == company.id }
                .map { it.workerId }
                .toSet()
        }
        val scopedWorkers = remember(snapshot.workers, snapshot.allWorkers, loanedIds) {
            (snapshot.workers + snapshot.allWorkers.filter { it.id in loanedIds }).distinctBy { it.id }
        }
        TechniciansManagerDialog(
            technicians = snapshot.machineryTechnicians,
            workers = scopedWorkers,
            onDismiss = { showTechniciansDialog = false },
            onSave = { existingId, fullName, phone, specialty, zone, active, availableWeekdays, allowWeekends, printSymbol ->
                onSaveTechnician(existingId, company.id, fullName, phone, specialty, zone, active, availableWeekdays, allowWeekends, printSymbol)
            },
            onDelete = onDeleteTechnician
        )
    }

    val activeOutcome = outcomeTarget
    if (activeOutcome != null) {
        MaintenanceOutcomeDialog(
            task = activeOutcome.first,
            targetStatus = activeOutcome.second,
            outcomeOptions = machineryCatalog.outcomeOptions,
            onDismiss = { outcomeTarget = null },
            onConfirm = { st, notes, newDate ->
                onUpdateMaintenanceStatus(activeOutcome.first.id, st, notes, newDate)
                outcomeTarget = null
            }
        )
    }

    val activeServiceCfg = editingServiceConfig
    if (activeServiceCfg != null) {
        ServiceScheduleConfigDialog(
            existing = activeServiceCfg,
            technicians = mergedTechnicianNames,
            technicianProfiles = snapshot.machineryTechnicians,
            onDismiss = { editingServiceConfig = null },
            onSave = { updated ->
                onUpdateServiceConfig(updated)
                editingServiceConfig = null
            }
        )
    }

    if (showGenerateScheduleDialog && company != null) {
        val currentYm = String.format(Locale.US, "%04d-%02d", calendarYear, calendarMonth)
        GenerateScheduleDialog(
            activeServicesCount = mergedServiceConfigs.count { it.included },
            existingTasks = tasks,
            initialYearMonth = currentYm,
            onDismiss = { showGenerateScheduleDialog = false },
            onGenerate = { ym, overwrite ->
                onGenerateMonthlySchedule(company.id, ym, assets, tasks, overwrite)
                val parts = ym.split("-")
                parts.getOrNull(0)?.toIntOrNull()?.let { calendarYear = it }
                parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..12 }?.let { calendarMonth = it }
                selectedCalendarDay = null
                showGenerateScheduleDialog = false
            },
            onClearMonth = { ym ->
                showGenerateScheduleDialog = false
                confirmClearMonthYm = ym
            }
        )
    }

    val clearTargetYm = confirmClearMonthYm
    if (clearTargetYm != null && company != null) {
        val countInMonth = tasks.count { it.scheduledDate.startsWith("$clearTargetYm-") }
        AlertDialog(
            onDismissRequest = { confirmClearMonthYm = null },
            title = { Text("Borrar Cronograma $clearTargetYm") },
            text = {
                Text(
                    "Se eliminarán las $countInMonth visitas programadas en $clearTargetYm para poder planificar o generar el mes nuevamente."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearMaintenanceMonth(company.id, clearTargetYm)
                        selectedCalendarDay = null
                        confirmClearMonthYm = null
                    }
                ) {
                    Text("Borrar Mes")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearMonthYm = null }) { Text("Cancelar") }
            }
        )
    }

    val activeQrAsset = qrLabelAsset
    if (activeQrAsset != null) {
        QrLabelDialog(
            title = activeQrAsset.description,
            subtitle = "${activeQrAsset.category} • ${activeQrAsset.currentLocation} • ${activeQrAsset.statusEnum().label}",
            displayCode = activeQrAsset.code,
            qrPayload = activeQrAsset.code,
            companyShortName = company?.shortName,
            onCopied = onNotify,
            onDismiss = { qrLabelAsset = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MachineryAssetCard(
    asset: MachineryAsset,
    onEdit: () -> Unit,
    onTransfer: () -> Unit,
    onReturnToBase: () -> Unit,
    onShowQr: () -> Unit
) {
    val st = asset.statusEnum()
    val (bg, fg) = when (st) {
        MachineryStatus.OPERATIVA -> kalpeColors.successContainer to kalpeColors.success
        MachineryStatus.POR_REPARAR -> kalpeColors.warningContainer to kalpeColors.warning
        MachineryStatus.SIN_REPARACION -> kalpeColors.dangerContainer to kalpeColors.danger
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        StatusPill(label = asset.code, containerColor = kalpeColors.navyContainer, contentColor = kalpeColors.navy)
                        StatusPill(label = asset.category, containerColor = kalpeColors.slateContainer, contentColor = kalpeColors.slate)
                    }
                    Text(
                        text = asset.description,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        softWrap = true
                    )
                    val meta = buildString {
                        if (asset.model.isNotBlank()) append("Modelo: ${asset.model} • ")
                        append("Cant: ${formatQty(asset.quantity)}")
                        if (asset.previousCode.isNotBlank()) append(" • Ant: ${asset.previousCode}")
                    }
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, softWrap = true)
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    StatusPill(label = st.label, containerColor = bg, contentColor = fg)
                    Row {
                        IconButton(onClick = onShowQr) {
                            Icon(Icons.Rounded.QrCode2, contentDescription = "Etiqueta QR ${asset.code}", tint = kalpeColors.slate)
                        }
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Editar equipo ${asset.code}", tint = kalpeColors.navy)
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Ubicación actual: ${asset.currentLocation}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    softWrap = true
                )
            }

            if (asset.observations.isNotBlank() && !asset.observations.equals(st.label, ignoreCase = true)) {
                Text(
                    text = asset.observations,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    softWrap = true
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilledTonalButton(onClick = onTransfer) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Traslado (TR)")
                }
                OutlinedButton(onClick = onReturnToBase) {
                    Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Retiro (RT)")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MachineryMovementCard(
    movement: MachineryMovement,
    onSavePdf: () -> Unit,
    onSharePdf: () -> Unit
) {
    val isTransfer = movement.moveTypeEnum() == MachineryMoveType.TRASLADO
    val fmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    val dateLabel = movement.createdAt?.toDate()?.let { fmt.format(it) } ?: fmt.format(Date())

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
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StatusPill(
                        label = movement.controlNumber,
                        containerColor = if (isTransfer) kalpeColors.slateContainer else kalpeColors.warningContainer,
                        contentColor = if (isTransfer) kalpeColors.slate else kalpeColors.warning
                    )
                    StatusPill(
                        label = movement.assetCode,
                        containerColor = kalpeColors.navyContainer,
                        contentColor = kalpeColors.navy
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(dateLabel, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
            }
            Text(movement.assetDescription, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, softWrap = true)
            Text(
                text = "${movement.originLocation}  →  ${movement.destinationLocation}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                softWrap = true
            )
            Text(
                text = "Recibe: ${movement.receiverName} • Estado: ${movement.statusEnum().label}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                softWrap = true
            )
            if (movement.notes.isNotBlank()) {
                Text(
                    text = movement.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    softWrap = true
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilledTonalButton(onClick = onSavePdf) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF Nota")
                }
                OutlinedButton(onClick = onSharePdf) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Compartir")
                }
            }
        }
    }
}
