package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AddBusiness
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PrecisionManufacturing
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.firebase.OperatorAccessManager
import com.example.data.firebase.signOut
import com.example.data.importer.ImportEntityType
import com.example.data.model.MachineryAsset
import com.example.data.model.Product
import com.example.ui.components.CompanyLogoBadge
import com.example.ui.components.DailyAlertsCenterSheet
import com.example.ui.components.InteractiveTutorialOverlay
import com.example.ui.components.OperatorAccountDialog
import com.example.ui.components.QrLabelDialog
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.formatBs
import com.example.ui.components.formatQty
import com.example.ui.components.formatUsd
import com.example.viewmodel.ErpAlertSeverity
import com.example.viewmodel.ErpAlertsEngine
import com.example.ui.screens.CatalogsScreen
import com.example.ui.screens.CompanyCreateDialog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DeliveryNotesScreen
import com.example.ui.screens.EppControlScreen
import com.example.ui.screens.FinancePayablesScreen
import com.example.ui.screens.GroupLoansScreen
import com.example.ui.screens.HrPayrollScreen
import com.example.ui.screens.ImportCenterDialog
import com.example.ui.screens.KardexScreen
import com.example.ui.screens.MachineryScreen
import com.example.ui.screens.MrpProjectionScreen
import com.example.ui.screens.NoteTemplateStudioScreen
import com.example.ui.screens.OperationsScreen
import com.example.ui.screens.ProjectSelectorScreen
import com.example.ui.screens.PurchaseApprovalsScreen
import com.example.ui.screens.SalesScreen
import com.example.ui.screens.TeamAuditScreen
import com.example.ui.screens.TransportMapsScreen
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.NavyPrimary
import com.example.viewmodel.DataLoadState
import com.example.viewmodel.ErpDestination
import com.example.viewmodel.ErpViewModel
import java.util.Locale

private fun ErpDestination.icon(): ImageVector = when (this) {
    ErpDestination.DASHBOARD -> Icons.Rounded.Dashboard
    ErpDestination.CATALOGS -> Icons.Rounded.Inventory2
    ErpDestination.MRP -> Icons.Rounded.Analytics
    ErpDestination.DELIVERIES -> Icons.Rounded.LocalShipping
    ErpDestination.PURCHASES -> Icons.Rounded.AutoAwesome
    ErpDestination.FINANCE -> Icons.Rounded.ReceiptLong
    ErpDestination.EPP -> Icons.Rounded.HealthAndSafety
    ErpDestination.MACHINERY -> Icons.Rounded.PrecisionManufacturing
    ErpDestination.KARDEX -> Icons.Rounded.History
    ErpDestination.HR_PAYROLL -> Icons.Rounded.Badge
    ErpDestination.OPERATIONS -> Icons.Rounded.Engineering
    ErpDestination.SALES -> Icons.Rounded.TrendingUp
    ErpDestination.TRANSPORT -> Icons.Rounded.DirectionsCar
    ErpDestination.GROUP_LOANS -> Icons.Rounded.SwapHoriz
    ErpDestination.NOTE_EDITOR -> Icons.Rounded.EditNote
    ErpDestination.TEAM_AUDIT -> Icons.Rounded.AdminPanelSettings
}

private val PRIMARY_BOTTOM_DESTINATIONS = listOf(
    ErpDestination.DASHBOARD,
    ErpDestination.DELIVERIES,
    ErpDestination.PURCHASES,
    ErpDestination.CATALOGS
)

private data class DepartmentGroup(
    val title: String,
    val items: List<Triple<ErpDestination, String, String>>
)

private val DEPARTMENT_GROUPS = listOf(
    DepartmentGroup(
        title = "Almacén, Inventario y Logística",
        items = listOf(
            Triple(ErpDestination.CATALOGS, "Catálogos y Estructuras", "Productos, proveedores, estructuras de clientes y logos"),
            Triple(ErpDestination.DELIVERIES, "Notas de Entrega / Retorno", "Despachos, retornos, servicios especiales y maquinarias"),
            Triple(ErpDestination.TRANSPORT, "Transporte y Google Maps", "Choferes, vehículos, rutas en mapa y navegación GPS"),
            Triple(ErpDestination.GROUP_LOANS, "Préstamos e Inter-Empresas", "Préstamo de personal entre empresas y traslado de insumos"),
            Triple(ErpDestination.MRP, "Proyección MRP", "Demanda mensual por dotación de clientes"),
            Triple(ErpDestination.KARDEX, "Kardex Almacén", "Trazabilidad de entradas, salidas y ajustes")
        )
    ),
    DepartmentGroup(
        title = "Compras, Administración y Contabilidad",
        items = listOf(
            Triple(ErpDestination.PURCHASES, "Compras, Cotizador y RFQ", "Lotes, solicitudes desde Ventas, IA, pagos y aprobaciones"),
            Triple(ErpDestination.FINANCE, "Admin. / CxP / Contabilidad", "CxP, SENIAT, Serv. Especiales y Libro Contable")
        )
    ),
    DepartmentGroup(
        title = "Operaciones, EPP y Flota",
        items = listOf(
            Triple(ErpDestination.OPERATIONS, "Operaciones, Asistencia y Limpieza", "Líderes contratados, entradas/salidas y cronograma de limpieza"),
            Triple(ErpDestination.EPP, "EPP y Uniformes", "Actas LOPCYMAT, filtros anuales/mensuales y personal"),
            Triple(ErpDestination.MACHINERY, "Maquinarias y Cronograma", "Flota completa, técnicos editables, calendario y TR/RT")
        )
    ),
    DepartmentGroup(
        title = "Talento Humano, Recepción y Comercial",
        items = listOf(
            Triple(ErpDestination.HR_PAYROLL, "Nómina, Selección y Recepción", "Nómina por cliente, archivo de entrevistas y recepción"),
            Triple(ErpDestination.SALES, "Ventas y Licitaciones", "Cotización con inventario, RFQ a Compras y propuestas PDF")
        )
    ),
    DepartmentGroup(
        title = "Formatos PDF, Seguridad y Auditoría",
        items = listOf(
            Triple(ErpDestination.NOTE_EDITOR, "Centro de Notas y Plantillas PDF", "Edita textos y encabezados de todos los documentos exportables"),
            Triple(ErpDestination.TEAM_AUDIT, "Equipo, Roles y Auditoría", "Códigos de acceso, permisos, bloqueos y bitácora")
        )
    )
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ErpAppShell(
    viewModel: ErpViewModel,
    onRequestSignOut: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManagerProvider = remember(context) { lazy { CredentialManager.create(context) } }
    val performSignOut: () -> Unit = {
        if (onRequestSignOut != null) {
            onRequestSignOut()
        } else {
            viewModel.prepareForSignOut()
            signOut(credentialManagerProvider.value, scope)
        }
    }

    val activeWorkspaceId by viewModel.activeWorkspaceId.collectAsStateWithLifecycle()
    val projectSelectedInSession by viewModel.projectSelectedInSession.collectAsStateWithLifecycle()
    val projectsLoadState by viewModel.projectsLoadState.collectAsStateWithLifecycle()
    val projectSyncStatus by viewModel.projectSyncStatus.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    if (!projectSelectedInSession || activeWorkspaceId == null) {
        ProjectSelectorScreen(
            userName = viewModel.currentUserName,
            userEmail = viewModel.currentUserEmail,
            currentUserId = viewModel.currentUserId,
            projectsLoadState = projectsLoadState,
            syncStatusMessage = projectSyncStatus,
            snackbarMessage = snackbarMessage,
            onClearSnackbar = viewModel::clearSnackbar,
            onRefreshProjects = viewModel::refreshProjects,
            onOpenProject = viewModel::openProject,
            onCreateBlankProject = viewModel::createBlankProject,
            onCreateOrReloadMansercaProject = { existing ->
                viewModel.createOrReloadMansercaProject(existingWorkspace = existing, autoOpen = true)
            },
            onSetProjectPin = viewModel::setProjectSecurityPin,
            onUpdateProjectMetadata = viewModel::updateWorkspaceMetadata,
            onDeleteProject = viewModel::deleteProjectWorkspace,
            onJoinProjectByCode = viewModel::joinWorkspaceByCode,
            onSignOut = performSignOut
        )
        return
    }

    val destination by viewModel.selectedDestination.collectAsStateWithLifecycle()
    val allowedDestinations by viewModel.allowedDestinations.collectAsStateWithLifecycle()
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val activeSharedWorkspace by viewModel.activeSharedWorkspace.collectAsStateWithLifecycle()
    val activeWorkspaceInviteCodes by viewModel.activeWorkspaceInviteCodes.collectAsStateWithLifecycle()
    val isRefreshingBcv by viewModel.isRefreshingBcv.collectAsStateWithLifecycle()
    val purchasesSubTab by viewModel.purchasesSubTab.collectAsStateWithLifecycle()
    val workspaceState by viewModel.workspaceState.collectAsStateWithLifecycle()
    val executiveAiState by viewModel.executiveAiState.collectAsStateWithLifecycle()
    val executiveAiMode by viewModel.executiveAiMode.collectAsStateWithLifecycle()
    val executiveEnergyLevel by viewModel.executiveEnergyLevel.collectAsStateWithLifecycle()
    val attachedAiDocument by viewModel.attachedAiDocument.collectAsStateWithLifecycle()
    val showTutorialOverlay by viewModel.showTutorialOverlay.collectAsStateWithLifecycle()
    val openTourDirectory by viewModel.openTourDirectory.collectAsStateWithLifecycle()
    val completedTourModules by viewModel.completedTourModules.collectAsStateWithLifecycle()
    val activeOperator by OperatorAccessManager.activeOperator.collectAsStateWithLifecycle()
    val analyzingRequestId by viewModel.analyzingRequestId.collectAsStateWithLifecycle()
    val quoteDraftLines by viewModel.quoteDraftLines.collectAsStateWithLifecycle()
    val quoteBatchMode by viewModel.quoteBatchMode.collectAsStateWithLifecycle()
    val quoteBatchTitle by viewModel.quoteBatchTitle.collectAsStateWithLifecycle()
    val quoteRespectMinOrder by viewModel.quoteRespectMinOrder.collectAsStateWithLifecycle()
    val quoteProximityWeight by viewModel.quoteProximityWeight.collectAsStateWithLifecycle()
    val eppCatalogs by viewModel.eppCatalogs.collectAsStateWithLifecycle()
    val machineryCatalog by viewModel.machineryCatalog.collectAsStateWithLifecycle()
    val quoteAiState by viewModel.quoteAiState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var companyMenuExpanded by remember { mutableStateOf(false) }
    var showDepartmentsSheet by remember { mutableStateOf(false) }
    var showAlertsSheet by remember { mutableStateOf(false) }
    var showOperatorDialog by remember { mutableStateOf(false) }
    var showBcvDialog by remember { mutableStateOf(false) }
    var showNewCompanyDialog by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var scannedProduct by remember { mutableStateOf<Product?>(null) }
    var scannedAsset by remember { mutableStateOf<MachineryAsset?>(null) }
    var qrLabelRequest by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var importerInitialEntity by remember { mutableStateOf<ImportEntityType?>(null) }

    // If role permissions change and current destination is no longer permitted, fall back safely
    LaunchedEffect(allowedDestinations, destination) {
        if (destination !in allowedDestinations && allowedDestinations.isNotEmpty()) {
            viewModel.selectDestination(allowedDestinations.first())
        }
    }

    BackHandler(enabled = destination != ErpDestination.DASHBOARD) {
        viewModel.selectDestination(ErpDestination.DASHBOARD)
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val snapshot = (workspaceState as? DataLoadState.Success)?.data
    val dailyAlerts = remember(snapshot, allowedDestinations, activeRole) {
        ErpAlertsEngine.compute(snapshot, allowedDestinations, activeRole)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    title = {
                        Box {
                            Surface(
                                onClick = { companyMenuExpanded = true },
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("company_selector_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val activeComp = snapshot?.activeCompany
                                    val activeCompName = activeComp?.shortName
                                        ?: activeSharedWorkspace?.name
                                        ?: "Proyecto"
                                    CompanyLogoBadge(
                                        companyName = activeCompName,
                                        size = 26.dp,
                                        company = activeComp
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    Column {
                                        Text(
                                            text = activeComp?.shortName
                                                ?: activeSharedWorkspace?.name
                                                ?: "Sin Empresa",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${activeSharedWorkspace?.name ?: "Proyecto"} • ${activeRole.shortLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Cambiar empresa o proyecto",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = companyMenuExpanded,
                                onDismissRequest = { companyMenuExpanded = false }
                            ) {
                                snapshot?.companies?.forEach { comp ->
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            CompanyLogoBadge(
                                                companyName = comp.shortName.ifBlank { comp.name },
                                                size = 28.dp,
                                                company = comp
                                            )
                                        },
                                        text = {
                                            Column {
                                                Text(comp.shortName, fontWeight = FontWeight.SemiBold)
                                                Text(comp.rif, style = MaterialTheme.typography.labelSmall)
                                            }
                                        },
                                        onClick = {
                                            companyMenuExpanded = false
                                            viewModel.selectCompany(comp.id)
                                        }
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("+ Nueva Empresa") },
                                    leadingIcon = { Icon(Icons.Rounded.AddBusiness, contentDescription = null) },
                                    onClick = {
                                        companyMenuExpanded = false
                                        showNewCompanyDialog = true
                                    }
                                )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (activeOperator != null) "Operador: @${activeOperator!!.username}" else "Usuario y Clave vinculados"
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Rounded.ManageAccounts, contentDescription = null) },
                                        onClick = {
                                            companyMenuExpanded = false
                                            showOperatorDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Cambiar / Crear Proyecto") },
                                        leadingIcon = { Icon(Icons.Rounded.FolderSpecial, contentDescription = null) },
                                        onClick = {
                                            companyMenuExpanded = false
                                            viewModel.returnToProjectSelector()
                                        }
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { showAlertsSheet = true },
                                modifier = Modifier.testTag("topbar_alerts_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (dailyAlerts.isNotEmpty()) {
                                            val hasCrit = dailyAlerts.any { it.severity == ErpAlertSeverity.CRITICA }
                                            Badge(
                                                containerColor = if (hasCrit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
                                            ) {
                                                Text("${dailyAlerts.size.coerceAtMost(99)}")
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Notifications,
                                        contentDescription = "Centro de Alertas y Pendientes",
                                        tint = if (dailyAlerts.any { it.severity == ErpAlertSeverity.CRITICA }) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                            IconButton(
                                onClick = { viewModel.reopenTutorial(openDirectory = true) },
                                modifier = Modifier.testTag("topbar_tutorial_help_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.HelpOutline,
                                    contentDescription = "Guía / Tutorial interactivo",
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            }
                            IconButton(
                                onClick = { showQrScanner = true },
                                modifier = Modifier.testTag("topbar_qr_scanner_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCodeScanner,
                                    contentDescription = "Escanear QR o Código de Barras",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        if (snapshot != null) {
                            Surface(
                                onClick = { showBcvDialog = true },
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .padding(end = 2.dp)
                                    .testTag("bcv_rate_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isRefreshingBcv) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.CurrencyExchange,
                                            contentDescription = "Tasa BCV",
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "BCV ${String.format(Locale.US, "%.2f", snapshot.settings.bcvRate)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = performSignOut,
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = "Cerrar sesión"
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    val primaryAllowed = PRIMARY_BOTTOM_DESTINATIONS.filter { it in allowedDestinations }
                    val inDeptSheetDest = destination !in primaryAllowed
                    NavigationBar {
                        primaryAllowed.forEach { dest ->
                            NavigationBarItem(
                                selected = destination == dest,
                                onClick = { viewModel.selectDestination(dest) },
                                icon = { Icon(dest.icon(), contentDescription = dest.label) },
                                label = { Text(dest.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                            )
                        }
                        NavigationBarItem(
                            selected = inDeptSheetDest || showDepartmentsSheet,
                            onClick = { showDepartmentsSheet = true },
                            icon = { Icon(Icons.Rounded.Apps, contentDescription = "Departamentos") },
                            label = { Text("Deptos.", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.testTag("nav_departments_hub")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Spacer(Modifier.height(8.dp))
                            ErpDestination.entries
                                .filter { it in allowedDestinations }
                                .forEach { dest ->
                                    NavigationRailItem(
                                        selected = destination == dest,
                                        onClick = { viewModel.selectDestination(dest) },
                                        icon = { Icon(dest.icon(), contentDescription = dest.label) },
                                        label = { Text(dest.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        modifier = Modifier.testTag("rail_${dest.name.lowercase()}")
                                    )
                                }
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (val state = workspaceState) {
                        DataLoadState.Loading -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator()
                                Spacer(Modifier.height(12.dp))
                                Text("Sincronizando NexusERP en la nube...", style = MaterialTheme.typography.bodyMedium)
                            }
                        }

                        is DataLoadState.Error -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text("Error de conexión con Firestore", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))
                                Text(state.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                            }
                        }

                        is DataLoadState.Success -> {
                            val data = state.data
                            if (data.companies.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ElevatedCard(
                                        shape = RoundedCornerShape(20.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(24.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Business,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(44.dp)
                                            )
                                            Text(
                                                text = "Proyecto '${activeSharedWorkspace?.name ?: "Nuevo"}' listo desde cero",
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Este proyecto está completamente vacío. Registra tu primera empresa para empezar a cargar inventarios, proveedores, clientes y operaciones.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Button(
                                                onClick = { showNewCompanyDialog = true },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("empty_project_create_company_button")
                                            ) {
                                                Icon(Icons.Rounded.AddBusiness, contentDescription = null)
                                                Spacer(Modifier.width(8.dp))
                                                Text("Crear Primera Empresa")
                                            }
                                            OutlinedButton(
                                                onClick = { viewModel.returnToProjectSelector() },
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Icon(Icons.Rounded.FolderSpecial, contentDescription = null)
                                                Spacer(Modifier.width(8.dp))
                                                Text("Volver a Proyectos")
                                            }
                                        }
                                    }
                                }
                            } else {
                                val corridorPlans = remember(data.activeCompany, quoteDraftLines, data.suppliers) {
                                    viewModel.computeCorridorPlans(data.activeCompany, quoteDraftLines, data.suppliers)
                                }

                                when (destination) {
                                    ErpDestination.DASHBOARD -> DashboardScreen(
                                        snapshot = data,
                                        aiState = executiveAiState,
                                        executiveAiMode = executiveAiMode,
                                        executiveEnergyLevel = executiveEnergyLevel,
                                        attachedAiDocument = attachedAiDocument,
                                        allowedDestinations = allowedDestinations,
                                        onSelectAiMode = viewModel::selectExecutiveAiMode,
                                        onSelectEnergyLevel = viewModel::selectExecutiveEnergyLevel,
                                        onAttachAiDocumentUri = viewModel::attachAiDocumentFromUri,
                                        onClearAiDocument = viewModel::clearAttachedAiDocument,
                                        onCancelAi = viewModel::cancelExecutiveAiBriefing,
                                        onRequestAiBriefing = { q -> viewModel.requestExecutiveAiBriefing(data, q) },
                                        onGenerateCriticalPurchase = { viewModel.generateCriticalStockPurchaseRequest(data) },
                                        dailyAlerts = dailyAlerts,
                                        onOpenAlertsCenter = { showAlertsSheet = true },
                                        onSelectAlert = viewModel::openFromAlert,
                                        onOpenImporter = { entity -> importerInitialEntity = entity },
                                        onNavigate = viewModel::selectDestination,
                                        onNotify = viewModel::notifyMessage
                                    )

                                    ErpDestination.CATALOGS -> CatalogsScreen(
                                        snapshot = data,
                                        onSaveProduct = viewModel::saveProduct,
                                        onSaveSupplier = viewModel::saveSupplier,
                                        onSaveClient = { id, cid, input ->
                                            viewModel.saveClientSite(
                                                existingId = id,
                                                companyId = cid,
                                                name = input.name,
                                                address = input.address,
                                                contactName = input.contactName,
                                                contactPhone = input.contactPhone,
                                                dotationSummary = input.dotationSummary,
                                                mapsUrl = input.mapsUrl,
                                                active = input.active,
                                                latitude = input.latitude,
                                                longitude = input.longitude,
                                                assignedLeaderWorkerId = input.assignedLeaderWorkerId,
                                                assignedLeaderName = input.assignedLeaderName,
                                                operatorCount = input.operatorCount,
                                                utilityCount = input.utilityCount,
                                                vacationerCount = input.vacationerCount,
                                                uniformType = input.uniformType,
                                                eppFrequency = input.eppFrequency,
                                                eppProfileNotes = input.eppProfileNotes
                                            )
                                        },
                                        onSaveSupplierPrice = viewModel::saveSupplierPrice,
                                        onDeleteSupplierPrice = viewModel::deleteSupplierPrice,
                                        onCreateCompany = viewModel::createCompany,
                                        onUpdateCompany = viewModel::updateCompany,
                                        onSelectCompany = viewModel::selectCompany,
                                        onOpenImporter = { entity -> importerInitialEntity = entity },
                                        onNotifyMessage = viewModel::notifyMessage
                                    )

                                    ErpDestination.MRP -> MrpProjectionScreen(
                                        snapshot = data,
                                        computeMrpRows = viewModel::computeMrpRows,
                                        onSendToQuoter = { selected -> viewModel.sendMrpToQuoter(selected, data) },
                                        onSaveDotation = viewModel::saveClientDotation,
                                        onDeleteDotation = viewModel::deleteClientDotation,
                                        onOpenImporter = { entity -> importerInitialEntity = entity }
                                    )

                                    ErpDestination.KARDEX -> KardexScreen(
                                        snapshot = data,
                                        onRecordAdjustment = viewModel::recordStockAdjustment
                                    )

                                    ErpDestination.DELIVERIES -> DeliveryNotesScreen(
                                        snapshot = data,
                                        onEmitDeliveryNote = viewModel::emitDeliveryNote,
                                        onVoidDeliveryNote = viewModel::voidDeliveryNote,
                                        onSaveSpecialService = viewModel::saveSpecialService,
                                        onUpdateSpecialServiceStatus = { id, status -> viewModel.updateSpecialServiceStatus(id, status) },
                                        onDeleteSpecialService = viewModel::deleteSpecialService,
                                        onNotify = viewModel::notifyMessage
                                    )

                                    ErpDestination.PURCHASES -> PurchaseApprovalsScreen(
                                        snapshot = data,
                                        selectedSubTab = purchasesSubTab,
                                        onSelectSubTab = viewModel::selectPurchasesSubTab,
                                        analyzingRequestId = analyzingRequestId,
                                        quoteDraftLines = quoteDraftLines,
                                        corridorPlans = corridorPlans,
                                        quoteAiState = quoteAiState,
                                        quoteBatchMode = quoteBatchMode,
                                        quoteBatchTitle = quoteBatchTitle,
                                        quoteRespectMinOrder = quoteRespectMinOrder,
                                        quoteProximityWeight = quoteProximityWeight,
                                        requesterName = viewModel.currentUserName,
                                        onSetQuoteBatchMode = viewModel::setQuoteBatchMode,
                                        onSetQuoteBatchTitle = viewModel::setQuoteBatchTitle,
                                        onSetQuoteRespectMinOrder = { respect -> viewModel.setQuoteRespectMinOrder(respect, data) },
                                        onSetQuoteProximityWeight = { weight -> viewModel.setQuoteProximityWeight(weight, data) },
                                        onCreateRequest = viewModel::createPurchaseRequest,
                                        onAutoGenerateCritical = { viewModel.generateCriticalStockPurchaseRequest(data) },
                                        onAnalyzeWithAi = { req -> viewModel.analyzePurchaseWithAi(req, data) },
                                        onDecideRequest = viewModel::decidePurchaseRequest,
                                        onReceiveRequest = viewModel::receivePurchaseRequest,
                                        onAddQuoteProductsBatch = { items, obs -> viewModel.addProductsBatchToQuote(items, obs, data) },
                                        onImportQuoteBatchUri = { ctx, uri -> viewModel.importSpotQuoteBatchFromUri(ctx, uri, data) },
                                        onLoadSampleSpotLot = { viewModel.loadArchivo2SampleSpotLot(data) },
                                        onUpdateQuoteQty = viewModel::updateQuoteLineQty,
                                        onAssignQuoteSupplier = viewModel::assignQuoteLineSupplier,
                                        onAutoAssignLowest = { viewModel.autoAssignLowestPrices(data) },
                                        onRemoveQuoteLine = viewModel::removeQuoteLine,
                                        onClearQuoteDraft = viewModel::clearQuoteDraft,
                                        onOptimizeQuoteWithAi = { viewModel.optimizeQuoteWithAi(data) },
                                        onGenerateQuoteOrders = { prefix, compNotes, reason ->
                                            viewModel.generatePurchaseOrdersFromQuote(data, prefix, compNotes, reason)
                                        },
                                        onRecordPaymentAndRefund = viewModel::recordPurchasePaymentAndRefund,
                                        activeRole = activeRole,
                                        onGerenciaEditRequest = viewModel::gerenciaUpdatePurchaseRequest,
                                        onGerenciaDeleteRequest = viewModel::gerenciaDeletePurchaseRequest,
                                        onQuickCatalogProduct = { cid, sku, desc, cat, uom, cost ->
                                            viewModel.saveProduct(
                                                existingId = null,
                                                companyId = cid,
                                                sku = sku,
                                                category = cat,
                                                description = desc,
                                                uom = uom,
                                                ivaPercent = 16,
                                                averageCostUsd = cost,
                                                minStock = 1.0,
                                                initialStock = 0.0,
                                                specs = "Catalogado desde RFQ Ventas/Compras"
                                            )
                                        },
                                        onNotify = viewModel::notifyMessage
                                    )

                                    ErpDestination.FINANCE -> FinancePayablesScreen(
                                        snapshot = data,
                                        activeRole = activeRole,
                                        onCreateInvoice = viewModel::createVendorInvoice,
                                        onSubmitPaymentRequest = viewModel::submitInvoicePaymentRequest,
                                        onRegisterPayment = viewModel::registerInvoicePayment,
                                        onMarkRetencionSent = viewModel::markInvoiceRetencionSent,
                                        onRegisterRefund = viewModel::registerInvoiceRefund,
                                        onDeleteInvoice = viewModel::deleteVendorInvoice,
                                        onSaveSpecialService = { id, _, code, client, site, desc, date, sup, cost, billed, status, notes, machIds, machSummary ->
                                            data.activeCompany?.let { comp ->
                                                viewModel.saveSpecialService(
                                                    existingId = id,
                                                    company = comp,
                                                    serviceCode = code,
                                                    clientName = client,
                                                    siteLocation = site,
                                                    serviceDescription = desc,
                                                    scheduledDate = date,
                                                    supervisorName = sup,
                                                    estimatedCostUsd = cost,
                                                    billedAmountUsd = billed,
                                                    status = status,
                                                    notes = notes,
                                                    existingCount = data.specialServices.size,
                                                    assignedMachineryIds = machIds,
                                                    assignedMachinerySummary = machSummary
                                                )
                                            }
                                        },
                                        onUpdateSpecialServiceStatus = { id, status -> viewModel.updateSpecialServiceStatus(id, status) },
                                        onDeleteSpecialService = viewModel::deleteSpecialService,
                                        onOpenDeliveryNotesForService = { viewModel.selectDestination(ErpDestination.DELIVERIES) },
                                        onSaveAccountingEntry = viewModel::saveAccountingEntry,
                                        onDeleteAccountingEntry = viewModel::deleteAccountingEntry,
                                        onNotify = viewModel::notifyMessage
                                    )

                                    ErpDestination.EPP -> EppControlScreen(
                                        snapshot = data,
                                        catalogs = eppCatalogs,
                                        nextControlNumber = viewModel.computeNextEppControlNumber(data),
                                        onSaveWorker = viewModel::saveWorker,
                                        onRecordEppBatchNote = viewModel::recordEppBatchNote,
                                        onOpenImporter = { entity -> importerInitialEntity = entity },
                                        onNotify = viewModel::notifyMessage
                                    )

                                    ErpDestination.MACHINERY -> MachineryScreen(
                                        snapshot = data,
                                        machineryCatalog = machineryCatalog,
                                        onSaveAsset = viewModel::saveMachineryAsset,
                                        onRecordMovement = { cid, asset, type, dest, resStatus, transport, receiver, reason, notes ->
                                            viewModel.recordMachineryMovement(
                                                companyId = cid,
                                                asset = asset,
                                                movementType = type,
                                                destinationLocation = dest,
                                                resultingStatus = resStatus,
                                                transportName = transport,
                                                receiverName = receiver,
                                                reason = reason,
                                                notes = notes,
                                                existingMoveCount = data.machineryMovements.size
                                            )
                                        },
                                        onSaveMaintenanceTask = viewModel::saveMaintenanceTask,
                                        onUpdateMaintenanceStatus = viewModel::updateMaintenanceStatus,
                                        onUpdateServiceConfig = viewModel::updateServiceScheduleConfig,
                                        onGenerateMonthlySchedule = viewModel::generateMonthlyMaintenanceSchedule,
                                        onSaveTechnician = viewModel::saveMachineryTechnician,
                                        onDeleteTechnician = viewModel::deleteMachineryTechnician,
                                        onOpenImporter = { entity -> importerInitialEntity = entity },
                                        onNotify = viewModel::notifyMessage
                                    )

                                    ErpDestination.HR_PAYROLL -> HrPayrollScreen(
                                        snapshot = data,
                                        onSavePayroll = { cid, input, bcv ->
                                            viewModel.savePayrollRecord(
                                                existingId = input.existingId,
                                                companyId = cid,
                                                worker = input.worker,
                                                workerCedula = input.workerCedula,
                                                workerName = input.workerName,
                                                role = input.role,
                                                workCenter = input.workCenter,
                                                periodLabel = input.periodLabel,
                                                baseSalaryUsd = input.baseSalaryUsd,
                                                bonusesUsd = input.bonusesUsd,
                                                deductionsUsd = input.deductionsUsd,
                                                bcvRate = bcv,
                                                paymentRef = input.paymentRef,
                                                status = input.status,
                                                notes = input.notes,
                                                cestaticketUsd = input.cestaticketUsd,
                                                nonSalaryBonusesUsd = input.nonSalaryBonusesUsd,
                                                weekendHolidayBonusUsd = input.weekendHolidayBonusUsd,
                                                vacationPayUsd = input.vacationPayUsd,
                                                prestacionesUsd = input.prestacionesUsd,
                                                liquidationUsd = input.liquidationUsd,
                                                settlementReason = input.settlementReason,
                                                weekendDaysWorked = input.weekendDaysWorked,
                                                holidaysWorked = input.holidaysWorked,
                                                periodMonth = input.periodMonth
                                            )
                                        },
                                        onDeletePayroll = viewModel::deletePayrollRecord,
                                        onSaveCandidate = { cid, input ->
                                            viewModel.saveRecruitmentCandidate(
                                                existingId = input.existingId,
                                                companyId = cid,
                                                fullName = input.fullName,
                                                cedula = input.cedula,
                                                phone = input.phone,
                                                email = input.email,
                                                targetRole = input.targetRole,
                                                targetWorkCenter = input.targetWorkCenter,
                                                stage = input.stage,
                                                interviewNotes = input.interviewNotes,
                                                salaryExpectationUsd = input.salaryExpectationUsd,
                                                address = input.address,
                                                decisionReason = input.decisionReason,
                                                interviewDate = input.interviewDate,
                                                technicalTestScore = input.technicalTestScore,
                                                technicalTestNotes = input.technicalTestNotes,
                                                medicalExamStatus = input.medicalExamStatus,
                                                medicalExamNotes = input.medicalExamNotes,
                                                declaredShirtSize = input.declaredShirtSize,
                                                declaredPantsSize = input.declaredPantsSize,
                                                declaredBootSize = input.declaredBootSize,
                                                fittedShirtSize = input.fittedShirtSize,
                                                fittedPantsSize = input.fittedPantsSize,
                                                fittedBootSize = input.fittedBootSize,
                                                uniformCondition = input.uniformCondition,
                                                uniformRequestedToWarehouse = input.uniformRequestedToWarehouse
                                            )
                                        },
                                        onRequestUniformToWarehouse = { cand, comp ->
                                            viewModel.requestCandidateUniformToWarehouse(cand, comp, data)
                                        },
                                        onHireCandidate = viewModel::hireCandidateToWorker,
                                        onDeleteCandidate = viewModel::deleteRecruitmentCandidate,
                                        onSaveReceptionLog = { cid, input ->
                                            viewModel.saveReceptionLog(
                                                existingId = input.existingId,
                                                companyId = cid,
                                                logDate = input.logDate,
                                                logTime = input.logTime,
                                                entryType = input.entryType,
                                                personName = input.personName,
                                                organization = input.organization,
                                                phone = input.phone,
                                                targetDepartment = input.targetDepartment,
                                                subject = input.subject,
                                                status = input.status,
                                                handledBy = input.handledBy,
                                                notes = input.notes,
                                                direction = input.direction,
                                                linkedModule = input.linkedModule,
                                                documentRef = input.documentRef,
                                                validated = input.validated
                                            )
                                        },
                                        onToggleReceptionValidated = viewModel::toggleReceptionValidated,
                                        onDeleteReceptionLog = viewModel::deleteReceptionLog,
                                        onNotify = viewModel::notifyMessage
                                    )

                                    ErpDestination.OPERATIONS -> OperationsScreen(
                                        snapshot = data,
                                        onSaveSupervision = viewModel::saveOperationSupervision,
                                        onDeleteSupervision = viewModel::deleteOperationSupervision,
                                        onSaveAttendance = viewModel::saveWorkerAttendance,
                                        onDeleteAttendance = viewModel::deleteWorkerAttendance,
                                        onSaveCleaningSchedule = { cid, input ->
                                            viewModel.saveCleaningSchedule(
                                                existingId = input.existingId,
                                                companyId = cid,
                                                clientId = input.clientId,
                                                clientName = input.clientName,
                                                leaderName = input.leaderName,
                                                areaZone = input.areaZone,
                                                taskDescription = input.taskDescription,
                                                frequency = input.frequency,
                                                scheduledDays = input.scheduledDays,
                                                shift = input.shift,
                                                assignedWorkers = input.assignedWorkers,
                                                status = input.status,
                                                notes = input.notes,
                                                coverageStatus = input.coverageStatus,
                                                backupWorkerName = input.backupWorkerName,
                                                workWeekends = input.workWeekends,
                                                workHolidays = input.workHolidays,
                                                leaderVisitMode = input.leaderVisitMode,
                                                leaderDriverName = input.leaderDriverName,
                                                scheduledVisitDate = input.scheduledVisitDate
                                            )
                                        },
                                        onDeleteCleaningSchedule = viewModel::deleteCleaningSchedule
                                    )

                                    ErpDestination.SALES -> SalesScreen(
                                        snapshot = data,
                                        onSaveOpportunity = viewModel::saveSalesOpportunity,
                                        onCreateSalesRfq = viewModel::createSalesRfqToPurchases,
                                        onExecuteWonAutomation = viewModel::executeOpportunityWonAutomation,
                                        onDeleteOpportunity = viewModel::deleteSalesOpportunity,
                                        onNotify = viewModel::notifyMessage
                                    )

                                    ErpDestination.TRANSPORT -> TransportMapsScreen(
                                        snapshot = data,
                                        onSaveTrip = viewModel::saveTransportTrip,
                                        onDeleteTrip = viewModel::deleteTransportTrip,
                                        onNotify = viewModel::notifyMessage
                                    )

                                    ErpDestination.GROUP_LOANS -> GroupLoansScreen(
                                        snapshot = data,
                                        onSaveWorkerLoan = viewModel::saveWorkerLoan,
                                        onFinishWorkerLoan = viewModel::finishWorkerLoan,
                                        onDeleteWorkerLoan = viewModel::deleteWorkerLoan,
                                        onCreateStockRequest = viewModel::createInterCompanyStockRequest,
                                        onApproveStockRequest = { req -> viewModel.approveInterCompanyStockRequest(req, data) },
                                        onRejectStockRequest = viewModel::rejectInterCompanyRequest,
                                        onNotify = viewModel::notifyMessage
                                    )

                                    ErpDestination.NOTE_EDITOR -> NoteTemplateStudioScreen(
                                        snapshot = data,
                                        onSaveTemplate = viewModel::saveNoteTemplate,
                                        onNotify = viewModel::notifyMessage
                                    )

                                    ErpDestination.TEAM_AUDIT -> TeamAuditScreen(
                                        snapshot = data,
                                        currentUserId = viewModel.currentUserId,
                                        activeRole = activeRole,
                                        activeWorkspace = activeSharedWorkspace,
                                        activeWorkspaceInviteCodes = activeWorkspaceInviteCodes,
                                        onSelectRole = viewModel::selectUserRole,
                                        onCreateCustomInviteCode = viewModel::createCustomInviteCode,
                                        onUpdateInviteCode = viewModel::updateInviteCode,
                                        onToggleInviteCodeActive = viewModel::toggleInviteCodeActive,
                                        onDeleteInviteCode = viewModel::deleteInviteCode,
                                        onUpdateMemberRole = viewModel::updateTeamMemberRole,
                                        onRemoveMember = viewModel::removeTeamMember,
                                        onBlockMember = viewModel::blockTeamMember,
                                        onUnblockUser = viewModel::unblockTeamUser,
                                        onUpdateRolePermissions = viewModel::updateRolePermissions,
                                        onOpenQrScanner = { showQrScanner = true },
                                        onNotify = viewModel::notifyMessage
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Visual Grouped Departments Hub ModalBottomSheet
    if (showDepartmentsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showDepartmentsSheet = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 18.dp, end = 18.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Departamentos NexusERP",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = NavyPrimary
                        )
                        Text(
                            text = "Rol activo: ${activeRole.label} • ${allowedDestinations.size} módulos habilitados",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                DEPARTMENT_GROUPS.forEach { group ->
                    val visibleItems = group.items.filter { it.first in allowedDestinations }
                    if (visibleItems.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = group.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = CyanSecondary
                            )
                            visibleItems.forEach { (dest, title, subtitle) ->
                                val isSelected = destination == dest
                                Surface(
                                    onClick = {
                                        showDepartmentsSheet = false
                                        viewModel.selectDestination(dest)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) NavyPrimary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("dept_item_${dest.name.lowercase()}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = dest.icon(),
                                            contentDescription = title,
                                            tint = if (isSelected) NavyPrimary else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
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
    }

    if (importerInitialEntity != null && snapshot != null) {
        ImportCenterDialog(
            initialEntityType = importerInitialEntity!!,
            snapshot = snapshot,
            onDismiss = { importerInitialEntity = null },
            onImportProducts = { cid, rows, replace ->
                viewModel.importProfitProducts(cid, rows, replace, snapshot.products)
            },
            onImportSuppliers = { rows ->
                viewModel.importSuppliersBatch(rows, snapshot.suppliers)
            },
            onImportSupplierPrices = { rows ->
                viewModel.importSupplierPricesBatch(rows, snapshot.suppliers, snapshot.supplierPrices)
            },
            onImportClientDotations = { cid, rows ->
                viewModel.importClientDotationsBatch(cid, rows, snapshot.clients, snapshot.clientDotations)
            },
            onImportWorkers = { cid, rows, replace ->
                viewModel.importWorkersBatch(cid, rows, replace, snapshot.workers)
            },
            onImportMachinery = { cid, rows, replace ->
                viewModel.importMachineryBatch(cid, rows, replace, snapshot.machineryAssets)
            },
            onNotify = viewModel::notifyMessage
        )
    }

    if (showBcvDialog && snapshot != null) {
        var bcvInput by remember(snapshot.settings.bcvRate) {
            mutableStateOf(String.format(Locale.US, "%.2f", snapshot.settings.bcvRate))
        }
        AlertDialog(
            onDismissRequest = { showBcvDialog = false },
            title = { Text("Tasa Oficial BCV (Bs./USD)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = buildString {
                            append("Fuente actual: ${snapshot.settings.bcvSource.ifBlank { "Manual" }}")
                            if (snapshot.settings.bcvLastSyncDate.isNotBlank()) {
                                append(" • Última consulta: ${snapshot.settings.bcvLastSyncDate}")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(
                        onClick = { viewModel.refreshBcvRateFromApi() },
                        enabled = !isRefreshingBcv,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("refresh_bcv_api_button")
                    ) {
                        if (isRefreshingBcv) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Consultando BCV...")
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Consultar Tasa Oficial BCV Hoy")
                        }
                    }
                    HorizontalDivider()
                    OutlinedTextField(
                        value = bcvInput,
                        onValueChange = { bcvInput = it },
                        label = { Text("Edición manual Bs. por 1 USD") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bcv_manual_input")
                    )
                }
            },
            confirmButton = {
                val parsed = bcvInput.replace(',', '.').toDoubleOrNull() ?: 0.0
                Button(
                    onClick = {
                        viewModel.updateBcvRate(parsed, source = "Manual")
                        showBcvDialog = false
                    },
                    enabled = parsed > 0.0,
                    modifier = Modifier.testTag("bcv_save_manual_button")
                ) { Text("Guardar Tasa") }
            },
            dismissButton = { TextButton(onClick = { showBcvDialog = false }) { Text("Cerrar") } }
        )
    }

    if (showNewCompanyDialog) {
        CompanyCreateDialog(
            onDismiss = { showNewCompanyDialog = false },
            onCreate = { name, short, rif, addr, agent, pct, wh, pOc, pNe, logoB64, headerNote, footerNote, deliveryIntro, machineryIntro ->
                viewModel.createCompany(
                    name = name,
                    shortName = short,
                    rif = rif,
                    fiscalAddress = addr,
                    withholdingAgent = agent,
                    withholdingPercent = pct,
                    warehouseName = wh,
                    prefixOc = pOc,
                    prefixNe = pNe,
                    customLogoBase64 = logoB64,
                    pdfHeaderNote = headerNote,
                    pdfFooterNote = footerNote,
                    pdfDeliveryIntro = deliveryIntro,
                    pdfMachineryIntro = machineryIntro
                )
                showNewCompanyDialog = false
            }
        )
    }

    if (showQrScanner) {
        QrScannerDialog(
            onCodeScanned = { raw ->
                showQrScanner = false
                val trimmed = raw.trim()
                val upper = trimmed.uppercase(Locale.US)
                when {
                    upper.startsWith("NEXUSERP:JOIN:") -> {
                        viewModel.joinWorkspaceByCode(trimmed)
                    }
                    snapshot != null -> {
                        val prod = snapshot.products.firstOrNull {
                            it.sku.equals(trimmed, ignoreCase = true) ||
                                it.sku.equals(trimmed.removePrefix("NEXUSERP:SKU:"), ignoreCase = true)
                        }
                        val asset = snapshot.machineryAssets.firstOrNull {
                            it.code.equals(trimmed, ignoreCase = true) ||
                                it.previousCode.equals(trimmed, ignoreCase = true) ||
                                it.code.equals(trimmed.removePrefix("NEXUSERP:ASSET:"), ignoreCase = true)
                        }
                        when {
                            prod != null -> scannedProduct = prod
                            asset != null -> scannedAsset = asset
                            upper.matches(Regex("^[A-Z0-9_\\-]{4,32}$")) -> {
                                viewModel.joinWorkspaceByCode(upper)
                            }
                            else -> viewModel.notifyMessage("Código escaneado '$trimmed' no encontrado en Productos, Maquinarias ni Invitaciones.")
                        }
                    }
                    else -> viewModel.joinWorkspaceByCode(trimmed)
                }
            },
            onDismiss = { showQrScanner = false }
        )
    }

    scannedProduct?.let { prod ->
        val bcv = snapshot?.settings?.bcvRate ?: 52.5
        AlertDialog(
            onDismissRequest = { scannedProduct = null },
            title = { Text("Producto Escaneado: ${prod.sku}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(prod.description, fontWeight = FontWeight.Bold)
                    Text("Rubro: ${prod.category} • UDM: ${prod.uom}")
                    Text("Stock actual: ${formatQty(prod.currentStock)} (Mínimo: ${formatQty(prod.minStock)})")
                    Text("Costo promedio: ${formatUsd(prod.averageCostUsd)} (${formatBs(prod.averageCostUsd, bcv)})")
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            scannedProduct = null
                            qrLabelRequest = Triple(prod.description, "Etiqueta SKU", prod.sku)
                        }
                    ) { Text("Ver QR") }
                    Button(
                        onClick = {
                            if (snapshot != null) {
                                viewModel.addProductToQuote(prod, (prod.minStock - prod.currentStock).coerceAtLeast(1.0), snapshot)
                                viewModel.selectPurchasesSubTab(1)
                                viewModel.selectDestination(ErpDestination.PURCHASES)
                            }
                            scannedProduct = null
                        }
                    ) { Text("Cotizar") }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        scannedProduct = null
                        viewModel.selectDestination(ErpDestination.KARDEX)
                    }
                ) { Text("Ir a Kardex") }
            }
        )
    }

    scannedAsset?.let { asset ->
        AlertDialog(
            onDismissRequest = { scannedAsset = null },
            title = { Text("Maquinaria Escaneada: ${asset.code}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(asset.description, fontWeight = FontWeight.Bold)
                    Text("Categoría: ${asset.category} • Modelo: ${asset.model.ifBlank { "-" }}")
                    Text("Ubicación actual: ${asset.currentLocation}")
                    Text("Estado: ${asset.statusEnum().label}")
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            scannedAsset = null
                            qrLabelRequest = Triple(asset.description, "Etiqueta Equipo", asset.code)
                        }
                    ) { Text("Ver QR") }
                    Button(
                        onClick = {
                            scannedAsset = null
                            viewModel.selectDestination(ErpDestination.MACHINERY)
                        }
                    ) { Text("Abrir Flota") }
                }
            },
            dismissButton = {
                TextButton(onClick = { scannedAsset = null }) { Text("Cerrar") }
            }
        )
    }

    qrLabelRequest?.let { (title, subtitle, code) ->
        QrLabelDialog(
            title = title,
            subtitle = subtitle,
            displayCode = code,
            qrPayload = code,
            companyShortName = snapshot?.activeCompany?.shortName,
            onCopied = viewModel::notifyMessage,
            onDismiss = { qrLabelRequest = null }
        )
    }

    if (showAlertsSheet) {
        DailyAlertsCenterSheet(
            alerts = dailyAlerts,
            companyName = snapshot?.activeCompany?.shortName ?: activeSharedWorkspace?.name ?: "Empresa",
            onSelectAlert = { alert ->
                showAlertsSheet = false
                viewModel.openFromAlert(alert)
            },
            onDismiss = { showAlertsSheet = false }
        )
    }

    if (showOperatorDialog) {
        OperatorAccountDialog(
            activeOperator = activeOperator,
            onDismiss = { showOperatorDialog = false },
            onOperatorChanged = { /* state updated in OperatorAccessManager */ },
            onNotify = viewModel::notifyMessage
        )
    }

    if (showTutorialOverlay) {
        InteractiveTutorialOverlay(
            currentDestination = destination,
            allowedDestinations = allowedDestinations,
            completedModules = completedTourModules,
            openDirectoryInitially = openTourDirectory,
            onMarkModuleCompleted = viewModel::markTourModuleCompleted,
            onNavigateTo = viewModel::selectDestination,
            onDismiss = viewModel::dismissTutorial
        )
    }
}
