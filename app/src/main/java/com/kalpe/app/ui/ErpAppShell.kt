package com.kalpe.app.ui

import com.kalpe.app.ui.theme.kalpeColors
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.HelpOutline
import com.kalpe.app.ui.components.spotlightTarget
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
import androidx.compose.material.icons.rounded.Storefront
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
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalpe.app.data.firebase.OperatorAccessManager
import com.kalpe.app.data.firebase.signOut
import com.kalpe.app.data.importer.ImportEntityType
import com.kalpe.app.data.model.MachineryAsset
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.util.DepartmentKpiId
import com.kalpe.app.ui.components.CompanyLogoBadge
import com.kalpe.app.ui.components.DailyAlertsCenterSheet
import com.kalpe.app.ui.components.DepartmentEfficiencyBanner
import com.kalpe.app.ui.components.InteractiveTutorialOverlay
import com.kalpe.app.ui.components.KalpeDevicePreferences
import com.kalpe.app.ui.components.QrLabelDialog
import com.kalpe.app.ui.components.QrScannerDialog
import com.kalpe.app.ui.components.StartupPermissionsAndSignalDialog
import com.kalpe.app.ui.components.formatBs
import com.kalpe.app.ui.components.formatQty
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.viewmodel.ErpAlertSeverity
import com.kalpe.app.viewmodel.ErpAlertsEngine
import com.kalpe.app.viewmodel.NetworkSyncStatus
import com.kalpe.app.viewmodel.NetworkTransportProfile
import com.kalpe.app.viewmodel.WorkspaceConnectivityMonitor
import com.kalpe.app.ui.screens.CatalogsScreen
import com.kalpe.app.ui.screens.CompanyCreateDialog
import com.kalpe.app.ui.screens.DashboardScreen
import com.kalpe.app.ui.screens.DeliveryNotesScreen
import com.kalpe.app.ui.screens.EppControlScreen
import com.kalpe.app.ui.screens.FinancePayablesScreen
import com.kalpe.app.ui.screens.GroupLoansScreen
import com.kalpe.app.ui.screens.HrPayrollScreen
import com.kalpe.app.ui.screens.ImportCenterDialog
import com.kalpe.app.ui.screens.KardexScreen
import com.kalpe.app.ui.screens.MachineryScreen
import com.kalpe.app.ui.screens.MrpProjectionScreen
import com.kalpe.app.ui.screens.NoteTemplateStudioScreen
import com.kalpe.app.ui.screens.OperationsScreen
import com.kalpe.app.ui.screens.ProjectSelectorScreen
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.VerifiedUser
import com.kalpe.app.data.firebase.KalpeCloudFunctionsClient
import com.kalpe.app.ui.screens.LegalPrivacyScreen
import com.kalpe.app.ui.screens.PurchaseApprovalsScreen
import com.kalpe.app.ui.screens.ReceptionScreen
import com.kalpe.app.ui.screens.SalesScreen
import com.kalpe.app.ui.screens.SuperAdminScreen
import com.kalpe.app.ui.screens.TeamAuditScreen
import com.kalpe.app.ui.screens.TransportMapsScreen
import com.kalpe.app.data.market.MarketRfqItem
import com.kalpe.app.ui.screens.market.CreateMarketRfqDialog
import com.kalpe.app.ui.screens.market.MarketExplorerScreen
import com.kalpe.app.ui.screens.market.MarketRfqDraftRequest
import com.kalpe.app.ui.screens.market.VendorPortalScreen
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.NavyPrimary
import androidx.compose.material.icons.rounded.PointOfSale
import com.kalpe.app.ui.screens.industrial.ManufacturingScreen
import com.kalpe.app.ui.screens.industrial.WarehousesBatchesScreen
import com.kalpe.app.ui.screens.distribution.DistributionDsdScreen
import com.kalpe.app.ui.screens.distribution.ReturnablesAssetsScreen
import com.kalpe.app.ui.screens.pos.PosHorecaScreen
import com.kalpe.app.viewmodel.DataLoadState
import com.kalpe.app.viewmodel.DistributionViewModel
import com.kalpe.app.viewmodel.ErpDestination
import com.kalpe.app.viewmodel.ErpViewModel
import com.kalpe.app.viewmodel.IndustrialViewModel
import com.kalpe.app.viewmodel.MarketViewModel
import com.kalpe.app.viewmodel.PosViewModel
import com.kalpe.app.viewmodel.ProjectsLoadState
import java.util.Locale

private fun ErpDestination.icon(): ImageVector = when (this) {
    ErpDestination.DASHBOARD -> Icons.Rounded.Dashboard
    ErpDestination.CATALOGS -> Icons.Rounded.Inventory2
    ErpDestination.MRP -> Icons.Rounded.Analytics
    ErpDestination.DELIVERIES -> Icons.Rounded.LocalShipping
    ErpDestination.PURCHASES -> Icons.Rounded.AutoAwesome
    ErpDestination.MARKET -> Icons.Rounded.Storefront
    ErpDestination.FINANCE -> Icons.Rounded.ReceiptLong
    ErpDestination.EPP -> Icons.Rounded.HealthAndSafety
    ErpDestination.MACHINERY -> Icons.Rounded.PrecisionManufacturing
    ErpDestination.KARDEX -> Icons.Rounded.History
    ErpDestination.HR_PAYROLL -> Icons.Rounded.Badge
    ErpDestination.RECEPTION -> Icons.Rounded.VerifiedUser
    ErpDestination.OPERATIONS -> Icons.Rounded.Engineering
    ErpDestination.SALES -> Icons.Rounded.TrendingUp
    ErpDestination.TRANSPORT -> Icons.Rounded.DirectionsCar
    ErpDestination.GROUP_LOANS -> Icons.Rounded.SwapHoriz
    ErpDestination.NOTE_EDITOR -> Icons.Rounded.EditNote
    ErpDestination.TEAM_AUDIT -> Icons.Rounded.AdminPanelSettings
    ErpDestination.WAREHOUSES_BATCHES -> Icons.Rounded.Inventory2
    ErpDestination.MANUFACTURING -> Icons.Rounded.PrecisionManufacturing
    ErpDestination.DISTRIBUTION_DSD -> Icons.Rounded.LocalShipping
    ErpDestination.RETURNABLES_ASSETS -> Icons.Rounded.SwapHoriz
    ErpDestination.POS_HORECA -> Icons.Rounded.PointOfSale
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
            Triple(ErpDestination.WAREHOUSES_BATCHES, "Almacenes, UOM y Lotes FEFO", "Multialmacén, traslados atómicos, caducidad FEFO y Picking PDF"),
            Triple(ErpDestination.DELIVERIES, "Notas de Entrega / Retorno", "Despachos, retornos, servicios especiales y maquinarias"),
            Triple(ErpDestination.TRANSPORT, "Transporte y Google Maps", "Choferes, vehículos, rutas en mapa y navegación GPS"),
            Triple(ErpDestination.GROUP_LOANS, "Préstamos e Inter-Empresas", "Préstamo de personal entre empresas y traslado de insumos"),
            Triple(ErpDestination.MRP, "Proyección MRP", "Demanda mensual por dotación de clientes"),
            Triple(ErpDestination.KARDEX, "Kardex Almacén", "Trazabilidad de entradas, salidas y ajustes")
        )
    ),
    DepartmentGroup(
        title = "Manufactura, Calidad QA y Distribución DSD",
        items = listOf(
            Triple(ErpDestination.POS_HORECA, "POS Mostrador HoReCa", "Caja rápida bimoneda USD/Bs, mesas/KDS, recetas BOM y Cierre Z"),
            Triple(ErpDestination.MANUFACTURING, "Manufactura BOM y Calidad QA", "Fórmulas, Órdenes de Producción, costeo real, COA y Recall"),
            Triple(ErpDestination.DISTRIBUTION_DSD, "Distribución y Preventa DSD", "Listas de precios por canal, rutas, carga en camión y liquidación"),
            Triple(ErpDestination.RETURNABLES_ASSETS, "Envases Retornables y Comodatos", "Kardex de envases por cliente, depósitos y equipos en comodato")
        )
    ),
    DepartmentGroup(
        title = "Compras, Administración y Contabilidad",
        items = listOf(
            Triple(ErpDestination.PURCHASES, "Compras y Cotizador", "Lotes, solicitudes desde Ventas, pagos y aprobaciones"),
            Triple(ErpDestination.MARKET, "Kálpe Market B2B", "Explora proveedores verificados, sincroniza precios y gestiona tu Portal"),
            Triple(ErpDestination.FINANCE, "Administración y Contabilidad", "Cuentas por Pagar, Facturación Clientes, SENIAT, Contabilidad y Mobiliario")
        )
    ),
    DepartmentGroup(
        title = "Operaciones y Maquinarias",
        items = listOf(
            Triple(ErpDestination.OPERATIONS, "Operaciones, Asistencia y Limpieza", "Líderes asignados, asistencia, cronograma de visitas y limpieza por servicio"),
            Triple(ErpDestination.MACHINERY, "Maquinarias y Cronograma", "Flota completa, técnicos editables, calendario, traslados y retiros")
        )
    ),
    DepartmentGroup(
        title = "Talento Humano, Seguridad Laboral y Comercial",
        items = listOf(
            Triple(ErpDestination.HR_PAYROLL, "Nómina, EPP y Seguridad LOPCYMAT", "Nómina, selección, dotación EPP/uniformes y departamento SSL (INPSASEL)"),
            Triple(ErpDestination.EPP, "EPP, Uniformes y LOPCYMAT (Acceso Directo)", "Control de dotación EPP, retornos y alertas de reposición en Nómina"),
            Triple(ErpDestination.RECEPTION, "Recepción y Vigilancia", "Visitas, paquetes y validación de salidas internas"),
            Triple(ErpDestination.SALES, "Ventas y Licitaciones", "Cotización por proveedor, precios aislados, solicitudes a Compras y propuestas PDF")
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
    marketViewModel: MarketViewModel,
    industrialViewModel: IndustrialViewModel,
    distributionViewModel: DistributionViewModel,
    posViewModel: PosViewModel,
    onRequestSignOut: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManagerProvider = remember(context) { lazy { CredentialManager.create(context) } }
    val performSignOut: () -> Unit = {
        if (onRequestSignOut != null) {
            onRequestSignOut()
        } else {
            posViewModel.prepareForSignOut()
            distributionViewModel.prepareForSignOut()
            industrialViewModel.prepareForSignOut()
            marketViewModel.prepareForSignOut()
            viewModel.prepareForSignOut()
            signOut(credentialManagerProvider.value, scope)
        }
    }

    val activeWorkspaceId by viewModel.activeWorkspaceId.collectAsStateWithLifecycle()
    val projectSelectedInSession by viewModel.projectSelectedInSession.collectAsStateWithLifecycle()
    val projectsLoadState by viewModel.projectsLoadState.collectAsStateWithLifecycle()
    val projectSyncStatus by viewModel.projectSyncStatus.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val myAccessRequests by viewModel.myAccessRequests.collectAsStateWithLifecycle()
    val myMarketVendors by marketViewModel.myVendors.collectAsStateWithLifecycle()
    val buyerConnections by marketViewModel.buyerConnections.collectAsStateWithLifecycle()
    val buyerOrders by marketViewModel.buyerOrders.collectAsStateWithLifecycle()
    val vendorLatestListingMillis by marketViewModel.vendorLatestListingMillis.collectAsStateWithLifecycle()
    val marketIsBusy by marketViewModel.isBusy.collectAsStateWithLifecycle()
    val marketSnackbarMessage by marketViewModel.snackbarMessage.collectAsStateWithLifecycle()
    val paginationState by viewModel.paginationState.collectAsStateWithLifecycle()
    val networkStatus by remember(context) {
        WorkspaceConnectivityMonitor.observeStatus(context)
    }.collectAsStateWithLifecycle(initialValue = NetworkSyncStatus.ONLINE)
    val transportProfile by remember(context) {
        WorkspaceConnectivityMonitor.observeTransportProfile(context)
    }.collectAsStateWithLifecycle(initialValue = NetworkTransportProfile.WIFI)
    var manualSignalSaver by remember {
        mutableStateOf(KalpeDevicePreferences.isManualSignalSaverEnabled(context))
    }
    var showPermissionsSignalDialog by remember { mutableStateOf(false) }
    var isFirstLaunchPermsPrompt by remember { mutableStateOf(false) }

    // Automatically suspend Firestore background retry loops when offline or in Signal-Saver Mode
    LaunchedEffect(networkStatus, manualSignalSaver) {
        val shouldUseNetwork = networkStatus == NetworkSyncStatus.ONLINE && !manualSignalSaver
        viewModel.setFirestoreNetworkOnline(shouldUseNetwork)
    }

    // Prompt essential runtime permissions once when first entering the ERP workspace
    LaunchedEffect(projectSelectedInSession) {
        if (projectSelectedInSession &&
            !KalpeDevicePreferences.wasStartupPermissionsPrompted(context) &&
            KalpeDevicePreferences.missingRuntimePermissions(context).isNotEmpty()
        ) {
            isFirstLaunchPermsPrompt = true
            showPermissionsSignalDialog = true
        }
    }

    var showStandaloneVendorPortal by remember { mutableStateOf(false) }
    var showInErpVendorPortal by remember { mutableStateOf(false) }
    var showLegalPrivacyScreen by remember { mutableStateOf(false) }
    var showSuperAdminScreen by remember { mutableStateOf(false) }
    var isSuperAdmin by remember { mutableStateOf(false) }
    var pendingMarketRfqDraft by remember { mutableStateOf<MarketRfqDraftRequest?>(null) }
    val availableProjects = (projectsLoadState as? ProjectsLoadState.Success)?.projects.orEmpty()

    LaunchedEffect(viewModel.currentUserId) {
        isSuperAdmin = KalpeCloudFunctionsClient.isCurrentUserSuperAdmin(forceRefresh = false)
    }

    if (showLegalPrivacyScreen) {
        LegalPrivacyScreen(
            userEmail = viewModel.currentUserEmail,
            onNavigateBack = { showLegalPrivacyScreen = false },
            onAccountDeleted = {
                showLegalPrivacyScreen = false
                performSignOut()
            }
        )
        return
    }

    if (showSuperAdminScreen && isSuperAdmin) {
        SuperAdminScreen(
            onNavigateBack = { showSuperAdminScreen = false }
        )
        return
    }

    if (!projectSelectedInSession || activeWorkspaceId == null) {
        if (showStandaloneVendorPortal) {
            VendorPortalScreen(
                marketViewModel = marketViewModel,
                availableWorkspaces = availableProjects,
                userEmail = viewModel.currentUserEmail,
                isStandalone = true,
                onNavigateBack = { showStandaloneVendorPortal = false }
            )
            return
        }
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
            onVerifyAndOpenMemberProject = viewModel::verifyAndOpenSharedWorkspace,
            myAccessRequests = myAccessRequests,
            onCreateBlankProject = viewModel::createBlankProject,
            onCreateDemoProject = viewModel::createDemoSampleProject,
            onSetProjectPin = viewModel::setProjectSecurityPin,
            onVerifyProjectPin = viewModel::verifyProjectSecurityPin,
            onUpdateProjectMetadata = viewModel::updateWorkspaceMetadata,
            onDeleteProject = viewModel::deleteProjectWorkspace,
            onJoinProjectByCode = viewModel::joinWorkspaceByCode,
            myMarketVendors = myMarketVendors,
            onOpenVendorPortal = { showStandaloneVendorPortal = true },
            isSuperAdmin = isSuperAdmin,
            onOpenSuperAdmin = { showSuperAdminScreen = true },
            onOpenLegalPrivacy = { showLegalPrivacyScreen = true },
            onSignOut = performSignOut
        )
        return
    }

    val resolvedBuyerWorkspaceId = activeWorkspaceId ?: viewModel.currentUserId
    val isPersonalBuyerWorkspace = activeWorkspaceId == null
    LaunchedEffect(resolvedBuyerWorkspaceId, isPersonalBuyerWorkspace) {
        marketViewModel.bindBuyerWorkspace(resolvedBuyerWorkspaceId, isPersonalBuyerWorkspace)
    }

    val destination by viewModel.selectedDestination.collectAsStateWithLifecycle()
    val allowedDestinations by viewModel.allowedDestinations.collectAsStateWithLifecycle()
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val activeRoleCode by viewModel.activeRoleCode.collectAsStateWithLifecycle()
    val activeRoleLabel by viewModel.activeRoleLabel.collectAsStateWithLifecycle()
    val canApprovePurchases by viewModel.canApprovePurchases.collectAsStateWithLifecycle()
    val canReceivePurchases by viewModel.canReceivePurchases.collectAsStateWithLifecycle()
    val canPayPurchaseOrders by viewModel.canPayPurchaseOrders.collectAsStateWithLifecycle()
    val canPayInvoices by viewModel.canPayInvoices.collectAsStateWithLifecycle()
    val canDeleteDeliveryNotes by viewModel.canDeleteDeliveryNotes.collectAsStateWithLifecycle()
    val activeSharedWorkspace by viewModel.activeSharedWorkspace.collectAsStateWithLifecycle()
    val activeWorkspaceInviteCodes by viewModel.activeWorkspaceInviteCodes.collectAsStateWithLifecycle()
    val incomingAccessRequests by viewModel.incomingAccessRequests.collectAsStateWithLifecycle()
    val activeMemberCredentials by viewModel.activeWorkspaceMemberCredentials.collectAsStateWithLifecycle()
    val workspaceMembers = remember(activeSharedWorkspace, activeMemberCredentials) {
        val fromWs = activeSharedWorkspace?.parsedMembers().orEmpty()
        val fromCreds = activeMemberCredentials.map { c ->
            com.kalpe.app.data.model.WorkspaceMember(
                uid = c.memberUid.ifBlank { c.id },
                displayName = c.memberName.ifBlank { c.username },
                email = c.memberEmail.ifBlank { c.username },
                roleCode = c.assignedRole,
                roleLabel = c.roleLabel(activeSharedWorkspace)
            )
        }
        (fromWs + fromCreds).distinctBy { it.uid.ifBlank { it.email } }
    }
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
    val completedTourMissions by viewModel.completedTourMissions.collectAsStateWithLifecycle()
    val analyzingRequestId by viewModel.analyzingRequestId.collectAsStateWithLifecycle()
    val quoteDraftLines by viewModel.quoteDraftLines.collectAsStateWithLifecycle()
    val activeQuoteDraftId by viewModel.activeQuoteDraftId.collectAsStateWithLifecycle()
    val activeQuoteCode by viewModel.activeQuoteCode.collectAsStateWithLifecycle()
    val activeQuoteDraftStatus by viewModel.activeQuoteDraftStatus.collectAsStateWithLifecycle()
    val activeQuoteObservation by viewModel.activeQuoteObservation.collectAsStateWithLifecycle()
    val quoteBatchMode by viewModel.quoteBatchMode.collectAsStateWithLifecycle()
    val quoteBatchTitle by viewModel.quoteBatchTitle.collectAsStateWithLifecycle()
    val quoteRespectMinOrder by viewModel.quoteRespectMinOrder.collectAsStateWithLifecycle()
    val quoteProximityWeight by viewModel.quoteProximityWeight.collectAsStateWithLifecycle()
    val eppCatalogs by viewModel.eppCatalogs.collectAsStateWithLifecycle()
    val machineryCatalog by viewModel.machineryCatalog.collectAsStateWithLifecycle()
    val quoteAiState by viewModel.quoteAiState.collectAsStateWithLifecycle()
    val industrialWarehouses by industrialViewModel.warehouses.collectAsStateWithLifecycle()
    val industrialBatches by industrialViewModel.batches.collectAsStateWithLifecycle()
    val industrialTransfers by industrialViewModel.transfers.collectAsStateWithLifecycle()
    val industrialBoms by industrialViewModel.bomFormulas.collectAsStateWithLifecycle()
    val industrialOrders by industrialViewModel.productionOrders.collectAsStateWithLifecycle()
    val industrialQa by industrialViewModel.qaInspections.collectAsStateWithLifecycle()
    val industrialRecall by industrialViewModel.recallReport.collectAsStateWithLifecycle()
    val industrialBusy by industrialViewModel.isBusy.collectAsStateWithLifecycle()
    val industrialSnackbar by industrialViewModel.snackbarMessage.collectAsStateWithLifecycle()
    val dsdPriceLists by distributionViewModel.priceLists.collectAsStateWithLifecycle()
    val dsdSalesOrders by distributionViewModel.salesOrders.collectAsStateWithLifecycle()
    val dsdDispatchLoads by distributionViewModel.dispatchLoads.collectAsStateWithLifecycle()
    val returnableAccounts by distributionViewModel.returnableAccounts.collectAsStateWithLifecycle()
    val containerMovements by distributionViewModel.containerMovements.collectAsStateWithLifecycle()
    val comodatoAssets by distributionViewModel.comodatoAssets.collectAsStateWithLifecycle()
    val distributionBusy by distributionViewModel.isBusy.collectAsStateWithLifecycle()
    val distributionSnackbar by distributionViewModel.snackbarMessage.collectAsStateWithLifecycle()
    val posShifts by posViewModel.shifts.collectAsStateWithLifecycle()
    val posOrders by posViewModel.orders.collectAsStateWithLifecycle()
    val posTables by posViewModel.tables.collectAsStateWithLifecycle()
    val posBusy by posViewModel.isBusy.collectAsStateWithLifecycle()
    val posSnackbar by posViewModel.snackbarMessage.collectAsStateWithLifecycle()
    val posLastCompletedOrder by posViewModel.lastCompletedOrder.collectAsStateWithLifecycle()
    val posLastCloseSummary by posViewModel.lastCloseSummary.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var companyMenuExpanded by remember { mutableStateOf(false) }
    var showDepartmentsSheet by remember { mutableStateOf(false) }
    var showAlertsSheet by remember { mutableStateOf(false) }
    var showBcvDialog by remember { mutableStateOf(false) }
    var showNewCompanyDialog by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var scannedProduct by remember { mutableStateOf<Product?>(null) }
    var scannedAsset by remember { mutableStateOf<MachineryAsset?>(null) }
    var qrLabelRequest by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var importerInitialEntity by remember { mutableStateOf<ImportEntityType?>(null) }
    var pendingCatalogTab by remember { mutableStateOf<com.kalpe.app.ui.screens.CatalogSubTab?>(null) }
    var directPreviewNote by remember { mutableStateOf<com.kalpe.app.data.model.DeliveryNote?>(null) }
    var pendingCompanySwitch by remember { mutableStateOf<com.kalpe.app.data.model.Company?>(null) }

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

    LaunchedEffect(industrialSnackbar) {
        val msg = industrialSnackbar
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            industrialViewModel.clearSnackbar()
        }
    }

    LaunchedEffect(distributionSnackbar) {
        val msg = distributionSnackbar
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            distributionViewModel.clearSnackbar()
        }
    }

    LaunchedEffect(posSnackbar) {
        val msg = posSnackbar
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            posViewModel.clearSnackbar()
        }
    }

    LaunchedEffect(marketSnackbarMessage) {
        val msg = marketSnackbarMessage
        if (msg != null && !showInErpVendorPortal) {
            snackbarHostState.showSnackbar(msg)
            marketViewModel.clearSnackbar()
        }
    }

    val snapshot = (workspaceState as? DataLoadState.Success)?.data
    val requestCompanySwitch: (String) -> Unit = { targetCompanyId ->
        val target = snapshot?.companies?.firstOrNull { it.id == targetCompanyId }
        if (target != null && target.id != snapshot?.activeCompany?.id) {
            pendingCompanySwitch = target
        }
    }
    val activeCompanyId = snapshot?.activeCompany?.id.orEmpty()
    val activeCompanyPrimaryInviteCode = remember(activeWorkspaceInviteCodes, activeCompanyId) {
        if (activeCompanyId.isBlank()) null
        else activeWorkspaceInviteCodes.firstOrNull { it.active && it.companyId == activeCompanyId }?.code
    }
    val pendingRequestsForActiveWs = remember(
        incomingAccessRequests,
        activeSharedWorkspace?.id,
        activeSharedWorkspace?.ownerUid,
        activeCompanyId
    ) {
        val ws = activeSharedWorkspace
        if (ws != null && ws.isOwner(viewModel.currentUserId)) {
            incomingAccessRequests.filter {
                it.workspaceId == ws.id &&
                    it.status == com.kalpe.app.data.model.AccessRequestStatus.PENDIENTE.code &&
                    (activeCompanyId.isBlank() || it.companyId.isBlank() || it.companyId == activeCompanyId)
            }
        } else {
            emptyList()
        }
    }
    val dailyAlerts = remember(
        snapshot,
        allowedDestinations,
        activeRole,
        pendingRequestsForActiveWs,
        canApprovePurchases,
        canPayInvoices,
        industrialBatches,
        industrialOrders,
        dsdSalesOrders,
        dsdDispatchLoads,
        returnableAccounts,
        comodatoAssets
    ) {
        ErpAlertsEngine.compute(
            snapshot = snapshot,
            allowedDestinations = allowedDestinations,
            activeRole = activeRole,
            pendingAccessRequests = pendingRequestsForActiveWs,
            canApprovePurchases = canApprovePurchases,
            canPayInvoices = canPayInvoices,
            batches = industrialBatches,
            productionOrders = industrialOrders,
            salesOrders = dsdSalesOrders,
            dispatchLoads = dsdDispatchLoads,
            returnableAccounts = returnableAccounts,
            comodatoAssets = comodatoAssets
        )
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
                                modifier = Modifier
                                    .testTag("company_selector_chip")
                                    .spotlightTarget("company_selector_chip")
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
                                            text = "${activeSharedWorkspace?.name ?: "Proyecto"} • $activeRoleLabel",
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
                                    val isCurrentComp = comp.id == snapshot.activeCompany?.id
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
                                                Text(
                                                    text = if (isCurrentComp) "${comp.shortName} (Activa)" else comp.shortName,
                                                    fontWeight = if (isCurrentComp) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                    color = if (isCurrentComp) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(comp.rif, style = MaterialTheme.typography.labelSmall)
                                            }
                                        },
                                        onClick = {
                                            companyMenuExpanded = false
                                            if (!isCurrentComp) {
                                                requestCompanySwitch(comp.id)
                                            }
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
                                    text = { Text("Cambiar / Crear Proyecto") },
                                    leadingIcon = { Icon(Icons.Rounded.FolderSpecial, contentDescription = null) },
                                    onClick = {
                                        companyMenuExpanded = false
                                        viewModel.returnToProjectSelector()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Permisos y Ahorro de Señal") },
                                    leadingIcon = { Icon(Icons.Rounded.VerifiedUser, contentDescription = null) },
                                    onClick = {
                                        companyMenuExpanded = false
                                        isFirstLaunchPermsPrompt = false
                                        showPermissionsSignalDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Privacidad, Legal y Cuenta") },
                                    leadingIcon = { Icon(Icons.Rounded.PrivacyTip, contentDescription = null) },
                                    onClick = {
                                        companyMenuExpanded = false
                                        showLegalPrivacyScreen = true
                                    }
                                )
                                if (isSuperAdmin) {
                                    DropdownMenuItem(
                                        text = { Text("Consola Super-Admin Kálpe") },
                                        leadingIcon = { Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null) },
                                        onClick = {
                                            companyMenuExpanded = false
                                            showSuperAdminScreen = true
                                        }
                                    )
                                }
                            }
                        }
                    },
                        actions = {
                            IconButton(
                                onClick = { showAlertsSheet = true },
                                modifier = Modifier
                                    .testTag("topbar_alerts_button")
                                    .spotlightTarget("topbar_alerts_button")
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
                                modifier = Modifier
                                    .testTag("topbar_tutorial_help_button")
                                    .spotlightTarget("topbar_tutorial_help_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.HelpOutline,
                                    contentDescription = "Guía / Tutorial interactivo",
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            }
                            IconButton(
                                onClick = { showQrScanner = true },
                                modifier = Modifier
                                    .testTag("topbar_qr_scanner_button")
                                    .spotlightTarget("topbar_qr_scanner_button")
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
                                    .spotlightTarget("bcv_rate_button")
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
                                label = {
                                    Text(
                                        text = dest.label,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier
                                    .testTag("nav_${dest.name.lowercase()}")
                                    .spotlightTarget("nav_${dest.name.lowercase()}")
                            )
                        }
                        NavigationBarItem(
                            selected = inDeptSheetDest || showDepartmentsSheet,
                            onClick = { showDepartmentsSheet = true },
                            icon = { Icon(Icons.Rounded.Apps, contentDescription = "Módulos y Departamentos") },
                            label = {
                                Text(
                                    text = "Módulos",
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .testTag("nav_departments_hub")
                                .spotlightTarget("nav_departments_hub")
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
                        modifier = Modifier
                            .fillMaxHeight()
                            .spotlightTarget("rail_navigation"),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Spacer(Modifier.height(8.dp))
                            ErpDestination.entries
                                .filter { dest ->
                                    dest in allowedDestinations &&
                                        !(dest == ErpDestination.EPP && ErpDestination.HR_PAYROLL in allowedDestinations)
                                }
                                .forEach { dest ->
                                    NavigationRailItem(
                                        selected = destination == dest,
                                        onClick = { viewModel.selectDestination(dest) },
                                        icon = { Icon(dest.icon(), contentDescription = dest.label) },
                                        label = {
                                            Text(
                                                text = dest.label,
                                                fontSize = 10.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.testTag("rail_${dest.name.lowercase()}")
                                    )
                                }
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    if (networkStatus == NetworkSyncStatus.OFFLINE || manualSignalSaver) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("offline_sync_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudOff,
                                    contentDescription = "Sin conexión o ahorro de señal",
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (networkStatus == NetworkSyncStatus.OFFLINE) {
                                        "Sin señal (Ahorro activo): cambios guardados localmente; se subirán al volver la red."
                                    } else {
                                        "Ahorro de señal activo: red pausada para cuidar batería/datos. Toca Reconectar para sincronizar."
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        if (manualSignalSaver) {
                                            manualSignalSaver = false
                                            KalpeDevicePreferences.setManualSignalSaverEnabled(context, false)
                                            viewModel.notifyMessage("Reconectando y sincronizando cambios pendientes...")
                                        } else {
                                            isFirstLaunchPermsPrompt = false
                                            showPermissionsSignalDialog = true
                                        }
                                    },
                                    modifier = Modifier.testTag("offline_banner_action_button")
                                ) {
                                    Text(if (manualSignalSaver) "Reconectar" else "Estado")
                                }
                            }
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (val state = workspaceState) {
                        DataLoadState.Loading -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator()
                                Spacer(Modifier.height(12.dp))
                                Text("Sincronizando Kálpe en la nube...", style = MaterialTheme.typography.bodyMedium)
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

                                val activeDeptKpiId = when (destination) {
                                    ErpDestination.PURCHASES, ErpDestination.MARKET -> DepartmentKpiId.PURCHASES
                                    ErpDestination.OPERATIONS -> DepartmentKpiId.OPERATIONS
                                    ErpDestination.CATALOGS,
                                    ErpDestination.DELIVERIES,
                                    ErpDestination.KARDEX,
                                    ErpDestination.MRP,
                                    ErpDestination.GROUP_LOANS -> DepartmentKpiId.CATALOGS
                                    ErpDestination.TRANSPORT -> DepartmentKpiId.TRANSPORT
                                    ErpDestination.MACHINERY -> DepartmentKpiId.MACHINERY
                                    ErpDestination.FINANCE -> DepartmentKpiId.FINANCE
                                    ErpDestination.HR_PAYROLL, ErpDestination.EPP -> DepartmentKpiId.HR
                                    ErpDestination.SALES -> DepartmentKpiId.SALES
                                    ErpDestination.RECEPTION -> DepartmentKpiId.RECEPTION
                                    else -> null
                                }

                                Column(modifier = Modifier.fillMaxSize()) {
                                    if (activeDeptKpiId != null) {
                                        DepartmentEfficiencyBanner(
                                            snapshot = data,
                                            departmentId = activeDeptKpiId,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                                        initialTab = pendingCatalogTab,
                                        onConsumeInitialTab = { pendingCatalogTab = null },
                                        onSaveProduct = viewModel::saveProduct,
                                        onSaveSupplier = { id, input ->
                                            viewModel.saveSupplier(
                                                existingId = id,
                                                name = input.name,
                                                rif = input.rif,
                                                paymentTerms = input.paymentTerms,
                                                pricesIncludeIva = input.pricesIncludeIva,
                                                minOrderUsd = input.minOrderUsd,
                                                logisticsMode = input.logisticsMode,
                                                fixedFreightUsd = input.fixedFreightUsd,
                                                corridor = input.corridor,
                                                distanceKm = input.distanceKm,
                                                travelMinutes = input.travelMinutes,
                                                phone = input.phone,
                                                emails = input.emails,
                                                address = input.address,
                                                mapsUrl = input.mapsUrl,
                                                latitude = input.latitude,
                                                longitude = input.longitude,
                                                contactName = input.contactName,
                                                whatsapp = input.whatsapp,
                                                category = input.category,
                                                bankDetails = input.bankDetails,
                                                notes = input.notes,
                                                contacts = input.contacts
                                            )
                                        },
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
                                                assignedLeaderUid = input.assignedLeaderUid,
                                                operatorCount = input.operatorCount,
                                                utilityCount = input.utilityCount,
                                                vacationerCount = input.vacationerCount,
                                                uniformType = input.uniformType,
                                                eppFrequency = input.eppFrequency,
                                                eppProfileNotes = input.eppProfileNotes,
                                                workStartTime = input.workStartTime,
                                                workEndTime = input.workEndTime,
                                                workDaysPattern = input.workDaysPattern,
                                                isInterdiario = input.isInterdiario,
                                                visitDurationMinutes = input.visitDurationMinutes,
                                                rif = input.rif,
                                                legalName = input.legalName,
                                                fiscalAddress = input.fiscalAddress,
                                                corporateEmails = input.corporateEmails,
                                                contacts = input.contacts,
                                                paymentTerms = input.paymentTerms,
                                                commercialNotes = input.commercialNotes,
                                                salesChannel = input.salesChannel,
                                                priceListId = input.priceListId,
                                                routeZone = input.routeZone,
                                                visitDays = input.visitDays,
                                                assignedSellerName = input.assignedSellerName,
                                                creditLimitUsd = input.creditLimitUsd,
                                                creditDays = input.creditDays,
                                                currentBalanceUsd = input.currentBalanceUsd,
                                                creditBlocked = input.creditBlocked
                                            )
                                        },
                                        workspaceMembers = workspaceMembers,
                                        onSaveSupplierPrice = viewModel::saveSupplierPrice,
                                        onDeleteSupplierPrice = viewModel::deleteSupplierPrice,
                                        onCreateCompany = { name, short, rif, addr, mapsUrl, agent, pct, wh, pOc, pNe, logoB64, hNote, fNote, dIntro, mIntro, prof, mods, posSub, posKds, posBom, posNeg, posPaper ->
                                            viewModel.createCompany(name, short, rif, addr, mapsUrl, agent, pct, wh, pOc, pNe, logoB64, hNote, fNote, dIntro, mIntro, prof, mods, posSub, posKds, posBom, posNeg, posPaper)
                                        },
                                        onUpdateCompany = { cid, name, short, rif, addr, mapsUrl, agent, pct, wh, pOc, pNe, logoB64, hNote, fNote, dIntro, mIntro, prof, mods, posSub, posKds, posBom, posNeg, posPaper ->
                                            viewModel.updateCompany(cid, name, short, rif, addr, mapsUrl, agent, pct, wh, pOc, pNe, logoB64, hNote, fNote, dIntro, mIntro, prof, mods, posSub, posKds, posBom, posNeg, posPaper)
                                        },
                                        onUploadProductMsdsPdf = { uri ->
                                            com.kalpe.app.data.storage.MediaStorageRepository(context).uploadPdfDocument(
                                                workspaceId = activeWorkspaceId,
                                                moduleFolder = "msds",
                                                recordId = data.activeCompany?.id?.ifBlank { "prod" } ?: "prod",
                                                pdfUri = uri
                                            ).map { it.downloadUrl }
                                        },
                                        onSelectCompany = requestCompanySwitch,
                                        activeCompanyInviteCode = activeCompanyPrimaryInviteCode,
                                        onOpenCompanyAccessCodes = {
                                            if (ErpDestination.TEAM_AUDIT in allowedDestinations) {
                                                viewModel.selectDestination(ErpDestination.TEAM_AUDIT)
                                            } else {
                                                viewModel.notifyMessage("Solo Gerencia/Equipo tiene acceso a los códigos de invitación.")
                                            }
                                        },
                                        onSaveSpecialServiceInventoryItem = viewModel::saveSpecialServiceInventoryItem,
                                        onDeleteSpecialServiceInventoryItem = viewModel::deleteSpecialServiceInventoryItem,
                                        onUpdateCustomStockCategories = { cats -> viewModel.updateCustomCategories(customStockCategories = cats) },
                                        onOpenImporter = { entity -> importerInitialEntity = entity },
                                        linkedMarketVendor = marketViewModel.vendorLinkedToWorkspace(activeWorkspaceId),
                                        marketBuyerConnections = buyerConnections,
                                        marketVendorLatestListingMillis = vendorLatestListingMillis,
                                        marketIsBusy = marketIsBusy,
                                        onOpenMarketExplorer = {
                                            if (ErpDestination.MARKET in allowedDestinations || viewModel.isGerenciaOrOwnerNow()) {
                                                showInErpVendorPortal = false
                                                viewModel.selectDestination(ErpDestination.MARKET)
                                            } else {
                                                viewModel.notifyMessage("Tu rol no tiene acceso a Kálpe Market B2B.")
                                            }
                                        },
                                        onPublishProductToMarket = { prod, priceUsd, incIva, mode, avail, validUntil ->
                                            val vendor = marketViewModel.vendorLinkedToWorkspace(activeWorkspaceId)
                                            if (vendor != null) {
                                                marketViewModel.publishErpProductToMarket(
                                                    vendor = vendor,
                                                    sourceWorkspaceId = resolvedBuyerWorkspaceId,
                                                    product = prod,
                                                    publicPriceUsd = priceUsd,
                                                    includesIva = incIva,
                                                    priceMode = mode,
                                                    availability = avail,
                                                    priceValidUntil = validUntil
                                                )
                                            }
                                        },
                                        onSyncMarketConnection = { conn, sup ->
                                            marketViewModel.syncConnectionPricesToErp(
                                                buyerWorkspaceId = resolvedBuyerWorkspaceId,
                                                isPersonalWorkspace = isPersonalBuyerWorkspace,
                                                connection = conn,
                                                localSupplier = sup
                                            )
                                        },
                                        onOpenMachinery = { viewModel.selectDestination(ErpDestination.MACHINERY) },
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
                                        onRecordAdjustment = viewModel::recordStockAdjustment,
                                        hasMoreHistory = paginationState.kardexHasMore && data.kardex.size >= 40,
                                        isLoadingMoreHistory = paginationState.kardexLoadingMore,
                                        onLoadMoreHistory = viewModel::loadMoreKardex
                                    )

                                    ErpDestination.DELIVERIES -> DeliveryNotesScreen(
                                        snapshot = data,
                                        onEmitDeliveryNote = viewModel::emitDeliveryNote,
                                        onVoidDeliveryNote = viewModel::voidDeliveryNote,
                                        onUpdateDeliveryNoteDispatch = viewModel::updateDeliveryNoteDispatchStatus,
                                        canDeleteDeliveryNotes = canDeleteDeliveryNotes,
                                        onDeleteDeliveryNoteGerencia = viewModel::deleteDeliveryNoteGerencia,
                                        onSaveSpecialService = viewModel::saveSpecialService,
                                        onReconcileSpecialServiceReturn = viewModel::reconcileSpecialServiceReturn,
                                        onUpdateSpecialServiceStatus = { id, status -> viewModel.updateSpecialServiceStatus(id, status) },
                                        onDeleteSpecialService = viewModel::deleteSpecialService,
                                        onSaveSpecialServiceInventoryItem = viewModel::saveSpecialServiceInventoryItem,
                                        onDeleteSpecialServiceInventoryItem = viewModel::deleteSpecialServiceInventoryItem,
                                        onOpenReturnableInCatalogs = {
                                            pendingCatalogTab = com.kalpe.app.ui.screens.CatalogSubTab.RETURNABLE
                                            viewModel.selectDestination(ErpDestination.CATALOGS)
                                        },
                                        hasMoreHistory = paginationState.deliveryNotesHasMore && data.deliveryNotes.size >= 40,
                                        isLoadingMoreHistory = paginationState.deliveryNotesLoadingMore,
                                        onLoadMoreHistory = viewModel::loadMoreDeliveryNotes,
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
                                        onLoadLowStock = { viewModel.loadLowStockProductsToQuote(data) },
                                        onUpdateQuoteQty = viewModel::updateQuoteLineQty,
                                        onAssignQuoteSupplier = viewModel::assignQuoteLineSupplier,
                                        onAssignQuoteSupplierAndSavePrice = { sku, supplier, priceUsd, includesIva, presentation, packUnits, saveToMatrix ->
                                            viewModel.assignQuoteLineSupplierAndSavePrice(
                                                productSku = sku,
                                                supplier = supplier,
                                                enteredPriceUsd = priceUsd,
                                                includesIva = includesIva,
                                                presentation = presentation,
                                                packUnits = packUnits,
                                                saveToMasterMatrix = saveToMatrix,
                                                existingPrices = data.supplierPrices
                                            )
                                        },
                                        onAssignAllQuoteLinesToSupplier = { supplier ->
                                            viewModel.assignAllQuoteLinesToSupplier(supplier, data)
                                        },
                                        onAutoAssignLowest = { viewModel.autoAssignLowestPrices(data) },
                                        onRemoveQuoteLine = viewModel::removeQuoteLine,
                                        onClearQuoteDraft = viewModel::clearQuoteDraft,
                                        onOptimizeQuoteWithAi = { viewModel.optimizeQuoteWithAi(data) },
                                        onGenerateQuoteOrders = { prefix, compNotes, reason ->
                                            viewModel.generatePurchaseOrdersFromQuote(data, prefix, compNotes, reason)
                                        },
                                        onRecordPaymentAndRefund = viewModel::recordPurchasePaymentAndRefund,
                                        activeRole = activeRole,
                                        canApprovePurchases = canApprovePurchases,
                                        canReceivePurchases = canReceivePurchases,
                                        canPayPurchaseOrders = canPayPurchaseOrders,
                                        activeQuoteDraftId = activeQuoteDraftId,
                                        activeQuoteCode = activeQuoteCode,
                                        activeQuoteStatus = activeQuoteDraftStatus,
                                        activeQuoteObservation = activeQuoteObservation,
                                        onSetActiveQuoteObservation = viewModel::setActiveQuoteObservation,
                                        onStartNewQuote = { viewModel.startNewQuoteDraft(data.activeCompany?.shortName.orEmpty()) },
                                        onSaveQuoteDraft = { targetStatus -> viewModel.saveCurrentQuoteDraft(data, targetStatus) },
                                        onLoadQuoteDraft = { draft -> viewModel.loadQuoteDraftIntoEditor(draft, data) },
                                        onDecideQuoteDraft = viewModel::decideQuoteDraft,
                                        onReopenQuoteDraft = viewModel::reopenQuoteDraftToProcess,
                                        onCancelQuoteDraft = viewModel::cancelQuoteDraft,
                                        onDuplicateQuoteDraft = { draft -> viewModel.duplicateQuoteDraft(draft, data) },
                                        onDeleteQuoteDraft = viewModel::deleteQuoteDraft,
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
                                        onSendQuoteToSales = { clientName, marginPct, quoteTitle ->
                                            viewModel.sendQuoteBatchToSales(data, clientName, marginPct, quoteTitle)
                                        },
                                        marketBuyerConnections = buyerConnections,
                                        marketBuyerOrders = buyerOrders,
                                        onSendOrderToMarket = { req, conn ->
                                            val activeComp = data.activeCompany
                                            if (activeComp != null) {
                                                marketViewModel.sendPurchaseRequestToMarket(
                                                    buyerWorkspaceId = resolvedBuyerWorkspaceId,
                                                    company = activeComp,
                                                    request = req,
                                                    connection = conn,
                                                    onComplete = viewModel::notifyMessage
                                                )
                                            }
                                        },
                                        onOpenMarketRfqFromQuoter = {
                                            val rfqItems = quoteDraftLines.map { line ->
                                                MarketRfqItem(
                                                    sku = line.product.sku,
                                                    description = line.product.description,
                                                    uom = line.product.uom,
                                                    quantity = line.quantity
                                                )
                                            }
                                            pendingMarketRfqDraft = MarketRfqDraftRequest(
                                                sourceModule = "COMPRAS",
                                                initialTitle = quoteBatchTitle.ifBlank { "Licitación Cotizador Compras" },
                                                initialItems = rfqItems
                                            )
                                        },
                                        onSaveSalesQuoteRequest = { existingId, cid, reqCode, oppId, propCode, cliName, reqDate, status, items, notes, pNotes, respBy ->
                                            viewModel.saveSalesQuoteRequest(
                                                existingId = existingId,
                                                companyId = cid,
                                                requestCode = reqCode,
                                                salesOpportunityId = oppId,
                                                salesProposalCode = propCode,
                                                clientName = cliName,
                                                requestDate = reqDate,
                                                status = status,
                                                items = items,
                                                notes = notes,
                                                purchasesNotes = pNotes,
                                                respondedByName = respBy
                                            )
                                        },
                                        onDeleteSalesQuoteRequest = viewModel::deleteSalesQuoteRequest,
                                        onNotify = viewModel::notifyMessage
                                    )

                                    ErpDestination.FINANCE -> FinancePayablesScreen(
                                        snapshot = data,
                                        activeRole = activeRole,
                                        canPayInvoices = canPayInvoices,
                                        onCreateInvoice = viewModel::createVendorInvoice,
                                        onSubmitPaymentRequest = viewModel::submitInvoicePaymentRequest,
                                        onRegisterPayment = viewModel::registerInvoicePayment,
                                        onMarkRetencionSent = viewModel::markInvoiceRetencionSent,
                                        onRegisterRefund = viewModel::registerInvoiceRefund,
                                        onVoidInvoice = viewModel::voidVendorInvoice,
                                        onDeleteInvoice = viewModel::deleteVendorInvoice,
                                        onCreateClientInvoice = viewModel::createClientInvoice,
                                        onRegisterClientInvoiceCollection = viewModel::registerClientInvoiceCollection,
                                        onVoidClientInvoice = viewModel::voidClientInvoice,
                                        onDeleteClientInvoice = viewModel::deleteClientInvoice,
                                        onSaveAccountingEntry = viewModel::saveAccountingEntry,
                                        onDeleteAccountingEntry = viewModel::deleteAccountingEntry,
                                        onSaveFixedAsset = viewModel::saveCompanyFixedAsset,
                                        onDeleteFixedAsset = viewModel::deleteCompanyFixedAsset,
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
                                        onClearMaintenanceMonth = viewModel::clearMaintenanceMonth,
                                        onSaveTechnician = viewModel::saveMachineryTechnician,
                                        onDeleteTechnician = viewModel::deleteMachineryTechnician,
                                        onUpdateCustomMachineryCategories = { cats -> viewModel.updateCustomCategories(customMachineryCategories = cats) },
                                        onOpenImporter = { entity -> importerInitialEntity = entity },
                                        onNotify = viewModel::notifyMessage
                                    )

                                    ErpDestination.EPP,
                                    ErpDestination.HR_PAYROLL -> HrPayrollScreen(
                                        snapshot = data,
                                        initialTab = if (destination == ErpDestination.EPP) 2 else 0,
                                        eppCatalogs = eppCatalogs,
                                        eppNextControlNumber = viewModel.computeNextEppControlNumber(data),
                                        onSaveWorker = viewModel::saveWorker,
                                        onRecordEppBatchNote = viewModel::recordEppBatchNote,
                                        onOpenImporter = { entity -> importerInitialEntity = entity },
                                        onSaveSslRecord = viewModel::saveSslRecord,
                                        onDeleteSslRecord = viewModel::deleteSslRecord,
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
                                        onVoidPayroll = viewModel::voidPayrollRecord,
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
                                        onNotify = viewModel::notifyMessage
                                    )

                                    ErpDestination.RECEPTION -> ReceptionScreen(
                                        snapshot = data,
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
                                        onSaveSupervision = { id, cid, lName, lPhone, cliId, cliName, rDate, shift, assOps, presOps, st, chk, inc, act ->
                                            val matchedCli = data.clients.firstOrNull { it.id == cliId || it.name.equals(cliName, ignoreCase = true) }
                                            viewModel.saveOperationSupervision(
                                                existingId = id,
                                                companyId = cid,
                                                leaderName = lName,
                                                leaderPhone = lPhone,
                                                clientId = cliId,
                                                clientName = cliName,
                                                reportDate = rDate,
                                                shift = shift,
                                                assignedOperators = assOps,
                                                presentOperators = presOps,
                                                serviceStatus = st,
                                                checklistSummary = chk,
                                                incidents = inc,
                                                actionsTaken = act,
                                                assignedLeaderUid = matchedCli?.assignedLeaderUid.orEmpty().ifBlank { viewModel.currentUserId }
                                            )
                                        },
                                        onDeleteSupervision = viewModel::deleteOperationSupervision,
                                        onSaveAttendance = { id, cid, wId, wCed, wName, hComp, isBk, cliId, cliName, lName, aDate, inT, outT, st, n ->
                                            val matchedCli = data.clients.firstOrNull { it.id == cliId || it.name.equals(cliName, ignoreCase = true) }
                                            viewModel.saveWorkerAttendance(
                                                existingId = id,
                                                companyId = cid,
                                                workerId = wId,
                                                workerCedula = wCed,
                                                workerName = wName,
                                                hiringCompanyName = hComp,
                                                isBackup = isBk,
                                                clientId = cliId,
                                                clientName = cliName,
                                                leaderName = lName,
                                                attendanceDate = aDate,
                                                checkInTime = inT,
                                                checkOutTime = outT,
                                                status = st,
                                                notes = n,
                                                assignedLeaderUid = matchedCli?.assignedLeaderUid.orEmpty().ifBlank { viewModel.currentUserId }
                                            )
                                        },
                                        onDeleteAttendance = viewModel::deleteWorkerAttendance,
                                        onSaveCleaningSchedule = { cid, input ->
                                            val matchedCli = data.clients.firstOrNull { it.id == input.clientId || it.name.equals(input.clientName, ignoreCase = true) }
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
                                                scheduledVisitDate = input.scheduledVisitDate,
                                                activityType = input.activityType,
                                                selectedWeekdays = input.selectedWeekdays,
                                                weeklyFrequencyCount = input.weeklyFrequencyCount,
                                                monthlyFrequencyCount = input.monthlyFrequencyCount,
                                                scheduledTimeRange = input.scheduledTimeRange,
                                                estimatedTransitMinutes = input.estimatedTransitMinutes,
                                                assignedLeaderUid = matchedCli?.assignedLeaderUid.orEmpty().ifBlank { viewModel.currentUserId }
                                            )
                                        },
                                        onDeleteCleaningSchedule = viewModel::deleteCleaningSchedule,
                                        onGenerateLeaderCleaningSchedule = viewModel::generateMonthlyLeaderCleaningSchedule,
                                        onClearCleaningMonth = viewModel::clearCleaningMonth,
                                        currentUserId = viewModel.currentUserId,
                                        currentUserName = viewModel.currentUserName,
                                        activeRoleCode = activeRoleCode,
                                        activeRoleLabel = activeRoleLabel,
                                        isOwnerOrGerencia = viewModel.isGerenciaOrOwnerNow(),
                                        workspaceMembers = workspaceMembers,
                                        onAssignLeaderToClient = viewModel::assignLeaderToClient,
                                        onSaveServiceCleaningPlan = viewModel::saveServiceCleaningPlan,
                                        onDeleteServiceCleaningPlan = viewModel::deleteServiceCleaningPlan
                                    )

                                    ErpDestination.SALES -> SalesScreen(
                                        snapshot = data,
                                        onSaveOpportunity = { id, cid, code, client, contact, phone, type, stage, est, mrr, prob, close, scope, notes, items, rfqId, rfqCode, costBase, marginPct, pricingMode, linkedQuote, supName, clientDir ->
                                            viewModel.saveSalesOpportunity(
                                                existingId = id,
                                                companyId = cid,
                                                proposalCode = code,
                                                clientName = client,
                                                contactName = contact,
                                                contactPhone = phone,
                                                opportunityType = type,
                                                stage = stage,
                                                estimatedAmountUsd = est,
                                                monthlyRecurringUsd = mrr,
                                                probabilityPercent = prob,
                                                expectedCloseDate = close,
                                                scopeDescription = scope,
                                                notes = notes,
                                                items = items,
                                                linkedRfqId = rfqId,
                                                linkedRfqCode = rfqCode,
                                                costBaseUsd = costBase,
                                                marginPercent = marginPct,
                                                pricingMode = pricingMode,
                                                linkedQuoteTitle = linkedQuote,
                                                selectedSupplierName = supName,
                                                clientId = clientDir.clientId,
                                                clientRif = clientDir.clientRif,
                                                clientLegalName = clientDir.clientLegalName,
                                                clientAddress = clientDir.clientAddress,
                                                clientMapsUrl = clientDir.clientMapsUrl,
                                                corporateEmails = clientDir.corporateEmails,
                                                contacts = clientDir.contacts,
                                                paymentTerms = clientDir.paymentTerms,
                                                syncToClientDirectory = clientDir.syncToClientDirectory,
                                                selectedSupplierId = clientDir.selectedSupplierId,
                                                linkedQuoteRequestId = clientDir.linkedQuoteRequestId,
                                                linkedQuoteRequestCode = clientDir.linkedQuoteRequestCode
                                            )
                                        },
                                        onCreateSalesRfq = viewModel::createSalesRfqToPurchases,
                                        onExecuteWonAutomation = viewModel::executeOpportunityWonAutomation,
                                        onOpenMarketRfqFromOpportunity = { opp ->
                                            val oppLines = opp.parsedItems().map { line ->
                                                MarketRfqItem(
                                                    sku = line.sku,
                                                    description = line.description.ifBlank { line.sku },
                                                    uom = line.uom,
                                                    quantity = line.quantity
                                                )
                                            }.ifEmpty {
                                                listOf(
                                                    MarketRfqItem(
                                                        sku = opp.proposalCode.ifBlank { "SERVICIO" },
                                                        description = opp.scopeDescription.ifBlank {
                                                            "Cotización comercial ${opp.proposalCode} para ${opp.clientName}"
                                                        }.take(140),
                                                        uom = "SERVICIO",
                                                        quantity = 1.0
                                                    )
                                                )
                                            }
                                            pendingMarketRfqDraft = MarketRfqDraftRequest(
                                                sourceModule = "VENTAS",
                                                linkedSalesOpportunityId = opp.id,
                                                initialTitle = "Licitación ${opp.proposalCode} • ${opp.clientName}",
                                                initialNotes = opp.scopeDescription,
                                                initialItems = oppLines
                                            )
                                        },
                                        onSaveSalesQuoteRequest = { existingId, cid, reqCode, oppId, propCode, cliName, reqDate, status, items, notes, pNotes, respBy ->
                                            viewModel.saveSalesQuoteRequest(
                                                existingId = existingId,
                                                companyId = cid,
                                                requestCode = reqCode,
                                                salesOpportunityId = oppId,
                                                salesProposalCode = propCode,
                                                clientName = cliName,
                                                requestDate = reqDate,
                                                status = status,
                                                items = items,
                                                notes = notes,
                                                purchasesNotes = pNotes,
                                                respondedByName = respBy
                                            )
                                        },
                                        onDeleteSalesQuoteRequest = viewModel::deleteSalesQuoteRequest,
                                        onDeleteOpportunity = viewModel::deleteSalesOpportunity,
                                        onNotify = viewModel::notifyMessage
                                    )

                                    ErpDestination.TRANSPORT -> TransportMapsScreen(
                                        snapshot = data,
                                        activeWorkspace = activeSharedWorkspace,
                                        currentUserId = viewModel.currentUserId,
                                        currentUserName = viewModel.currentUserName,
                                        onSaveTrip = viewModel::saveTransportTrip,
                                        onUpdateDriverLocationLive = viewModel::updateTransportDriverLocationLive,
                                        onDeleteTrip = viewModel::deleteTransportTrip,
                                        onNotify = viewModel::notifyMessage,
                                        onOpenDeliveryNotePdf = { note ->
                                            val matched = data.deliveryNotes.firstOrNull {
                                                (note.id.isNotBlank() && it.id == note.id) ||
                                                    (note.controlNumber.isNotBlank() && it.controlNumber.equals(note.controlNumber, ignoreCase = true))
                                            }
                                            if (matched != null) {
                                                directPreviewNote = matched
                                            } else {
                                                viewModel.notifyMessage(
                                                    "No se pudo abrir la vista previa PDF.\n" +
                                                        "Causa: La nota ${note.controlNumber.ifBlank { note.id }} no está disponible en el historial activo.\n" +
                                                        "Solución: Verifica en Entregas si fue archivada o actualiza la pantalla."
                                                )
                                            }
                                        }
                                    )

                                    ErpDestination.GROUP_LOANS -> GroupLoansScreen(
                                        snapshot = data,
                                        onSaveWorkerLoan = viewModel::saveWorkerLoan,
                                        onApproveWorkerLoan = viewModel::approveWorkerLoan,
                                        onRejectWorkerLoan = viewModel::rejectWorkerLoan,
                                        onFinishWorkerLoan = viewModel::finishWorkerLoan,
                                        onDeleteWorkerLoan = viewModel::deleteWorkerLoan,
                                        onCreateStockRequest = viewModel::createInterCompanyStockRequest,
                                        onApproveStockRequest = { req -> viewModel.approveInterCompanyStockRequest(req, data) },
                                        onRejectStockRequest = viewModel::rejectInterCompanyRequest,
                                        onNotify = viewModel::notifyMessage
                                    )

                                    ErpDestination.NOTE_EDITOR -> NoteTemplateStudioScreen(
                                        snapshot = data,
                                        onSaveTemplate = { id, cid, type, title, subtitle, header, intro, clause, footer, sigL, sigC, sigR, logoPos, logoScale, fontScale, primaryHex, accentHex, showPrices, showCodes, showSigs ->
                                            viewModel.saveNoteTemplate(
                                                existingId = id,
                                                companyId = cid,
                                                templateType = type,
                                                customTitle = title,
                                                customSubtitle = subtitle,
                                                headerNote = header,
                                                introParagraph = intro,
                                                legalClause = clause,
                                                footerNote = footer,
                                                signatureLeftLabel = sigL,
                                                signatureCenterLabel = sigC,
                                                signatureRightLabel = sigR,
                                                logoPosition = logoPos,
                                                logoScale = logoScale,
                                                fontScale = fontScale,
                                                primaryColorHex = primaryHex,
                                                accentColorHex = accentHex,
                                                showPrices = showPrices,
                                                showCodes = showCodes,
                                                showSignatures = showSigs
                                            )
                                        },
                                        onNotify = viewModel::notifyMessage
                                    )

                                    ErpDestination.MARKET -> {
                                        if (showInErpVendorPortal) {
                                            VendorPortalScreen(
                                                marketViewModel = marketViewModel,
                                                availableWorkspaces = availableProjects,
                                                userEmail = viewModel.currentUserEmail,
                                                isStandalone = false,
                                                onNavigateBack = { showInErpVendorPortal = false }
                                            )
                                        } else {
                                            MarketExplorerScreen(
                                                snapshot = data,
                                                buyerWorkspaceId = resolvedBuyerWorkspaceId,
                                                isPersonalWorkspace = isPersonalBuyerWorkspace,
                                                actorName = viewModel.currentUserName,
                                                actorRoleCode = activeRoleCode,
                                                marketViewModel = marketViewModel,
                                                onOpenVendorPortal = { showInErpVendorPortal = true },
                                                onNotify = viewModel::notifyMessage
                                            )
                                        }
                                    }

                                    ErpDestination.TEAM_AUDIT -> TeamAuditScreen(
                                        snapshot = data,
                                        currentUserId = viewModel.currentUserId,
                                        activeRoleCode = activeRoleCode,
                                        activeRoleLabel = activeRoleLabel,
                                        activeWorkspace = activeSharedWorkspace,
                                        activeWorkspaceInviteCodes = activeWorkspaceInviteCodes,
                                        incomingAccessRequests = incomingAccessRequests,
                                        memberCredentials = activeMemberCredentials,
                                        onSelectRoleCode = viewModel::selectUserRoleCode,
                                        onGenerateOrRotateCompanyInviteCode = viewModel::generateOrRotateCompanyInviteCode,
                                        onCreateCustomInviteCode = { ws, code, roleCode, label, maxUses, areaPos, compId, compName ->
                                            viewModel.createCustomInviteCode(ws, code, roleCode, label, maxUses, areaPos, compId, compName)
                                        },
                                        onUpdateInviteCode = { codeDoc, roleCode, label, areaPos, maxUses, active ->
                                            viewModel.updateInviteCode(codeDoc, roleCode, label, areaPos, maxUses, active)
                                        },
                                        onToggleInviteCodeActive = viewModel::toggleInviteCodeActive,
                                        onDeleteInviteCode = viewModel::deleteInviteCode,
                                        onApproveAccessRequest = { ws, req, roleCode, username, password ->
                                            viewModel.approveAccessRequest(ws, req, roleCode, username, password)
                                        },
                                        onRejectAccessRequest = viewModel::rejectAccessRequest,
                                        onAssignMemberCredential = { ws, memberUid, memberEmail, memberName, roleCode, username, password ->
                                            viewModel.assignOrResetMemberCredential(ws, memberUid, memberEmail, memberName, roleCode, username, password)
                                        },
                                        onUpdateMemberRole = { ws, memberUid, newRoleCode ->
                                            viewModel.updateTeamMemberRole(ws, memberUid, newRoleCode)
                                        },
                                        onRemoveMember = viewModel::removeTeamMember,
                                        onBlockMember = viewModel::blockTeamMember,
                                        onUnblockUser = viewModel::unblockTeamUser,
                                        onUpdateRolePermissions = viewModel::updateRolePermissions,
                                        onSaveCustomRole = viewModel::saveCustomRole,
                                        onDeleteCustomRole = viewModel::deleteCustomRole,
                                        onOpenQrScanner = { showQrScanner = true },
                                        hasMoreAuditHistory = paginationState.auditLogsHasMore && data.auditLogs.size >= 40,
                                        isLoadingMoreAuditHistory = paginationState.auditLogsLoadingMore,
                                        onLoadMoreAuditHistory = viewModel::loadMoreAuditLogs,
                                        onRestoreAuditSnapshot = viewModel::restoreAuditSnapshot,
                                        onNotify = viewModel::notifyMessage
                                    )

                                    ErpDestination.WAREHOUSES_BATCHES -> WarehousesBatchesScreen(
                                        company = data.activeCompany,
                                        products = data.products,
                                        warehouses = industrialWarehouses.filter { it.companyId == activeCompanyId },
                                        batches = industrialBatches.filter { it.companyId == activeCompanyId },
                                        transfers = industrialTransfers.filter { it.companyId == activeCompanyId },
                                        actorName = viewModel.currentUserName,
                                        isBusy = industrialBusy,
                                        isSharedWorkspaceActive = activeWorkspaceId != null,
                                        onSaveWarehouse = { exId, code, name, type, compat, tempCtrl, minT, maxT, addr ->
                                            industrialViewModel.saveWarehouse(
                                                existingId = exId,
                                                companyId = activeCompanyId,
                                                code = code,
                                                name = name,
                                                type = type,
                                                compatibility = compat,
                                                temperatureControl = tempCtrl,
                                                minTempC = minT,
                                                maxTempC = maxT,
                                                address = addr
                                            )
                                        },
                                        onRegisterBatch = { wh, prod, bCode, srcType, srcRef, mfg, exp, qty, uom, uCost, qa, tempC, notes ->
                                            industrialViewModel.registerBatch(
                                                companyId = activeCompanyId,
                                                warehouse = wh,
                                                product = prod,
                                                batchCode = bCode,
                                                sourceType = srcType,
                                                sourceDocRef = srcRef,
                                                manufactureDate = mfg,
                                                expirationDate = exp,
                                                quantityInInputUom = qty,
                                                inputUom = uom,
                                                unitCostPerInputUomUsd = uCost,
                                                qaStatus = qa,
                                                storageTempC = tempC,
                                                notes = notes
                                            )
                                        },
                                        onCreateTransfer = { fromW, toW, items, notes ->
                                            industrialViewModel.createTransfer(
                                                companyId = activeCompanyId,
                                                fromWarehouse = fromW,
                                                toWarehouse = toW,
                                                items = items,
                                                notes = notes,
                                                actorName = viewModel.currentUserName
                                            )
                                        },
                                        onCompleteTransfer = { trf ->
                                            industrialViewModel.completeTransfer(trf, viewModel.currentUserName)
                                        },
                                        onCancelTransfer = { trf ->
                                            industrialViewModel.cancelTransfer(trf, viewModel.currentUserName)
                                        },
                                        onNotifyMessage = viewModel::notifyMessage
                                    )

                                    ErpDestination.MANUFACTURING -> ManufacturingScreen(
                                        company = data.activeCompany,
                                        products = data.products,
                                        warehouses = industrialWarehouses.filter { it.companyId == activeCompanyId },
                                        batches = industrialBatches.filter { it.companyId == activeCompanyId },
                                        kardex = data.kardex,
                                        bomFormulas = industrialBoms.filter { it.companyId == activeCompanyId },
                                        productionOrders = industrialOrders.filter { it.companyId == activeCompanyId },
                                        qaInspections = industrialQa.filter { it.companyId == activeCompanyId },
                                        recallReport = industrialRecall,
                                        actorName = viewModel.currentUserName,
                                        isBusy = industrialBusy,
                                        isSharedWorkspaceActive = activeWorkspaceId != null,
                                        onSaveBom = { exId, bCode, ver, outP, qty, uom, yld, lab, ovh, ings, steps, ppe ->
                                            industrialViewModel.saveBom(
                                                existingId = exId,
                                                companyId = activeCompanyId,
                                                bomCode = bCode,
                                                version = ver,
                                                outputProduct = outP,
                                                outputQty = qty,
                                                outputUom = uom,
                                                expectedYieldPercent = yld,
                                                estimatedLaborCostUsd = lab,
                                                estimatedOverheadCostUsd = ovh,
                                                ingredients = ings,
                                                processSteps = steps,
                                                safetyPpeNotes = ppe
                                            )
                                        },
                                        onCreateOrder = { bom, srcId, tgtId, qty, lot, exp, opName, notes ->
                                            industrialViewModel.createProductionOrder(
                                                companyId = activeCompanyId,
                                                bom = bom,
                                                sourceWarehouseId = srcId,
                                                targetWarehouseId = tgtId,
                                                plannedQty = qty,
                                                batchCode = lot,
                                                expirationDate = exp,
                                                assignedOperatorName = opName,
                                                notes = notes,
                                                productsById = data.products.associateBy { it.id }
                                            )
                                        },
                                        onGenerateShortagePr = { order, shortages ->
                                            industrialViewModel.generateShortagePurchaseRequest(
                                                companyId = activeCompanyId,
                                                order = order,
                                                shortages = shortages,
                                                productsById = data.products.associateBy { it.id }
                                            )
                                        },
                                        onStartOrder = { order, bom ->
                                            industrialViewModel.startProductionOrder(
                                                order = order,
                                                bom = bom,
                                                productsById = data.products.associateBy { it.id }
                                            )
                                        },
                                        onCompleteOrder = { order, bom, actual, scrap, lab, ovh, reason, toQa, tName, exp ->
                                            industrialViewModel.completeProductionOrder(
                                                order = order,
                                                bom = bom,
                                                actualProducedQty = actual,
                                                scrapQty = scrap,
                                                laborCostUsd = lab,
                                                overheadCostUsd = ovh,
                                                deviationReason = reason,
                                                sendToQuarantineQa = toQa,
                                                targetWarehouseName = tName,
                                                expirationDate = exp
                                            )
                                        },
                                        onRecordQaInspection = { batch, code, params, dec, coaUri, notes, linkedOp ->
                                            industrialViewModel.recordQaInspection(
                                                batch = batch,
                                                inspectionCode = code,
                                                parameters = params,
                                                decision = dec,
                                                coaUri = coaUri,
                                                notes = notes,
                                                linkedOrder = linkedOp
                                            )
                                        },
                                        onRunRecallQuery = { query ->
                                            industrialViewModel.runBatchRecallQuery(
                                                companyId = activeCompanyId,
                                                batchCodeQuery = query,
                                                kardex = data.kardex
                                            )
                                        },
                                        onNotifyMessage = viewModel::notifyMessage
                                    )

                                    ErpDestination.DISTRIBUTION_DSD -> DistributionDsdScreen(
                                        company = data.activeCompany,
                                        clients = data.clients,
                                        products = data.products,
                                        warehouses = industrialWarehouses,
                                        vehicles = data.companyFixedAssets,
                                        clientInvoices = data.clientInvoices,
                                        priceLists = dsdPriceLists,
                                        salesOrders = dsdSalesOrders,
                                        dispatchLoads = dsdDispatchLoads,
                                        activeRoleCode = activeRoleCode,
                                        isBusy = distributionBusy,
                                        isSharedWorkspaceActive = activeWorkspaceId != null,
                                        onSavePriceList = { exId, name, channel, currency, items, active ->
                                            distributionViewModel.savePriceList(exId, activeCompanyId, name, channel, currency, items, active)
                                        },
                                        onCreateSalesOrder = { client, plId, mode, items, payType, date, notes, override ->
                                            distributionViewModel.createSalesOrder(
                                                companyId = activeCompanyId,
                                                client = client,
                                                clientInvoices = data.clientInvoices,
                                                priceListId = plId,
                                                orderMode = mode,
                                                items = items,
                                                paymentType = payType,
                                                deliveryDate = date,
                                                notes = notes,
                                                activeRoleCode = activeRoleCode,
                                                creditOverrideApproved = override
                                            )
                                        },
                                        onUpdateOrderStatus = distributionViewModel::updateSalesOrderStatus,
                                        onCreateDispatchLoad = { wh, loadType, drv, sel, plate, vehName, maxKg, ords, lines, notes ->
                                            distributionViewModel.createDispatchLoad(
                                                companyId = activeCompanyId,
                                                sourceWarehouseId = wh.id,
                                                sourceWarehouseName = wh.name,
                                                loadType = loadType,
                                                driverName = drv,
                                                sellerName = sel,
                                                vehiclePlate = plate,
                                                vehicleName = vehName,
                                                maxCapacityKg = maxKg,
                                                selectedOrders = ords,
                                                requestedLines = lines,
                                                productsById = data.products.associateBy { it.id },
                                                availableBatches = industrialBatches,
                                                notes = notes
                                            )
                                        },
                                        onMarkLoadPendingSettlement = distributionViewModel::markLoadPendingSettlement,
                                        onSettleDispatchLoad = { load, items, linked, cash, transf, pos, cred, rCli, rSku, rName, rDel, rCol, rDep, notes ->
                                            distributionViewModel.settleDispatchLoad(
                                                load = load,
                                                settledItems = items,
                                                linkedOrders = linked,
                                                clientsById = data.clients.associateBy { it.id },
                                                productsById = data.products.associateBy { it.id },
                                                bcvRate = data.settings.bcvRate,
                                                cashCollectedUsd = cash,
                                                transferCollectedUsd = transf,
                                                posCollectedUsd = pos,
                                                creditAssignedUsd = cred,
                                                returnableClient = rCli,
                                                returnableSku = rSku,
                                                returnableName = rName,
                                                returnableDeliveredQty = rDel,
                                                returnableCollectedQty = rCol,
                                                returnableDepositUsd = rDep,
                                                existingInvoicesCount = data.clientInvoices.size,
                                                notes = notes
                                            )
                                        },
                                        onNotifyMessage = viewModel::notifyMessage
                                    )

                                    ErpDestination.RETURNABLES_ASSETS -> ReturnablesAssetsScreen(
                                        company = data.activeCompany,
                                        clients = data.clients,
                                        salesOrders = dsdSalesOrders,
                                        clientInvoices = data.clientInvoices,
                                        returnableAccounts = returnableAccounts,
                                        containerMovements = containerMovements,
                                        comodatoAssets = comodatoAssets,
                                        isBusy = distributionBusy,
                                        isSharedWorkspaceActive = activeWorkspaceId != null,
                                        onRecordContainerMovement = { cli, sku, name, type, qty, dep, ref, notes ->
                                            distributionViewModel.recordContainerMovement(
                                                companyId = activeCompanyId,
                                                client = cli,
                                                containerSku = sku,
                                                containerName = name,
                                                movementType = type,
                                                quantity = qty,
                                                unitDepositUsd = dep,
                                                documentRef = ref,
                                                notes = notes,
                                                bcvRate = data.settings.bcvRate
                                            )
                                        },
                                        onSaveComodato = { exId, code, name, serial, cli, instDate, minUsd, st, auditDate, photoUrl, notes ->
                                            distributionViewModel.saveComodatoAsset(
                                                existingId = exId,
                                                companyId = activeCompanyId,
                                                assetCode = code,
                                                assetName = name,
                                                serialNumber = serial,
                                                client = cli,
                                                installedDate = instDate,
                                                minMonthlyPurchaseUsd = minUsd,
                                                status = st,
                                                lastAuditDate = auditDate,
                                                photoAuditUrl = photoUrl,
                                                notes = notes
                                            )
                                        },
                                        onUploadAuditPhoto = { code, uri ->
                                            distributionViewModel.uploadComodatoAuditPhoto(activeCompanyId, code, uri)
                                        },
                                        onScheduleMaintenance = { asset, tech, date, notes ->
                                            distributionViewModel.scheduleComodatoMaintenance(asset, tech, date, notes)
                                        },
                                        onNotifyMessage = viewModel::notifyMessage
                                    )

                                    ErpDestination.POS_HORECA -> PosHorecaScreen(
                                        company = data.activeCompany,
                                        activeRole = activeRole,
                                        bcvRate = data.settings.bcvRate,
                                        products = data.products,
                                        clients = data.clients,
                                        priceLists = dsdPriceLists,
                                        boms = industrialBoms,
                                        batches = industrialBatches,
                                        shifts = posShifts,
                                        orders = posOrders,
                                        tables = posTables,
                                        lastCompletedOrder = posLastCompletedOrder,
                                        lastCloseSummary = posLastCloseSummary,
                                        isBusy = posBusy,
                                        posViewModel = posViewModel,
                                        onNotifyMessage = viewModel::notifyMessage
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
    }

    // Visual Grouped Departments Hub ModalBottomSheet
    if (showPermissionsSignalDialog) {
        StartupPermissionsAndSignalDialog(
            isFirstLaunchPrompt = isFirstLaunchPermsPrompt,
            networkStatus = networkStatus,
            transportProfile = transportProfile,
            manualSignalSaver = manualSignalSaver,
            bcvLastSyncDate = snapshot?.settings?.bcvLastSyncDate.orEmpty(),
            bcvRate = snapshot?.settings?.bcvRate ?: 45.0,
            onToggleManualSignalSaver = { enabled ->
                manualSignalSaver = enabled
                KalpeDevicePreferences.setManualSignalSaverEnabled(context, enabled)
                viewModel.notifyMessage(
                    if (enabled) {
                        "Modo Ahorro de Señal activado. Tus cambios se guardarán localmente."
                    } else {
                        "Modo en línea restaurado. Sincronizando cambios pendientes..."
                    }
                )
            },
            onSyncBcvNow = {
                viewModel.refreshBcvRateFromApi()
            },
            onDismiss = {
                showPermissionsSignalDialog = false
                isFirstLaunchPermsPrompt = false
            }
        )
    }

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
                            text = "Departamentos Kálpe",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = kalpeColors.navy
                        )
                        val visibleDeptCount = remember(allowedDestinations) {
                            DEPARTMENT_GROUPS.sumOf { group ->
                                group.items.count { (dest, _, _) ->
                                    dest in allowedDestinations &&
                                        !(dest == ErpDestination.EPP && ErpDestination.HR_PAYROLL in allowedDestinations)
                                }
                            }
                        }
                        Text(
                            text = "Rol activo: $activeRoleLabel • $visibleDeptCount módulos habilitados",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                DEPARTMENT_GROUPS.forEach { group ->
                    val visibleItems = group.items.filter { (dest, _, _) ->
                        dest in allowedDestinations &&
                            !(dest == ErpDestination.EPP && ErpDestination.HR_PAYROLL in allowedDestinations)
                    }
                    if (visibleItems.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = group.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = kalpeColors.slate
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
            onExtractWithAi = { uri, entityType ->
                viewModel.extractImportCandidatesWithAi(context, uri, entityType, snapshot)
            },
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
            onCreate = { name, short, rif, addr, mapsUrl, agent, pct, wh, pOc, pNe, logoB64, headerNote, footerNote, deliveryIntro, machineryIntro, prof, mods, posSub, posKds, posBom, posNeg, posPaper ->
                viewModel.createCompany(
                    name = name,
                    shortName = short,
                    rif = rif,
                    fiscalAddress = addr,
                    mapsUrl = mapsUrl,
                    withholdingAgent = agent,
                    withholdingPercent = pct,
                    warehouseName = wh,
                    prefixOc = pOc,
                    prefixNe = pNe,
                    customLogoBase64 = logoB64,
                    pdfHeaderNote = headerNote,
                    pdfFooterNote = footerNote,
                    pdfDeliveryIntro = deliveryIntro,
                    pdfMachineryIntro = machineryIntro,
                    industryProfile = prof,
                    enabledModules = mods,
                    posBusinessSubtype = posSub,
                    posEnableTablesAndKds = posKds,
                    posAutoDeductBom = posBom,
                    posAllowNegativeStockOverride = posNeg,
                    posThermalPaperWidthMm = posPaper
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
                    upper.startsWith("KALPE:JOIN:") || upper.startsWith("NEXUSERP:JOIN:") -> {
                        viewModel.joinWorkspaceByCode(trimmed)
                    }
                    snapshot != null -> {
                        val prod = snapshot.products.firstOrNull {
                            it.sku.equals(trimmed, ignoreCase = true) ||
                                it.sku.equals(trimmed.removePrefix("KALPE:SKU:").removePrefix("NEXUSERP:SKU:"), ignoreCase = true)
                        }
                        val asset = snapshot.machineryAssets.firstOrNull {
                            it.code.equals(trimmed, ignoreCase = true) ||
                                it.previousCode.equals(trimmed, ignoreCase = true) ||
                                it.code.equals(trimmed.removePrefix("KALPE:ASSET:").removePrefix("NEXUSERP:ASSET:"), ignoreCase = true)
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
                    Text("Rubro: ${prod.category} • Unidad de Medida: ${prod.uom}")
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

    pendingMarketRfqDraft?.let { draft ->
        CreateMarketRfqDialog(
            draft = draft,
            buyerConnections = buyerConnections,
            defaultDeliveryZone = snapshot?.activeCompany?.fiscalAddress.orEmpty(),
            isBusy = marketIsBusy,
            onDismiss = { pendingMarketRfqDraft = null },
            onSubmit = { title, category, zone, reqDate, notes, items, invited, openMarket ->
                marketViewModel.createMarketRfq(
                    buyerWorkspaceId = resolvedBuyerWorkspaceId,
                    buyerName = snapshot?.activeCompany?.name ?: "Mi Empresa",
                    sourceModule = draft.sourceModule,
                    linkedSalesOpportunityId = draft.linkedSalesOpportunityId,
                    title = title,
                    category = category,
                    deliveryZone = zone,
                    requiredDate = reqDate,
                    notes = notes,
                    items = items,
                    invitedConnections = invited,
                    isOpenMarket = openMarket,
                    onComplete = { msg ->
                        pendingMarketRfqDraft = null
                        viewModel.notifyMessage(msg)
                        viewModel.selectDestination(ErpDestination.MARKET)
                    }
                )
            }
        )
    }

    directPreviewNote?.let { note ->
        val comp = snapshot?.activeCompany
        if (comp != null) {
            val docTitle = when (note.noteTypeEnum()) {
                com.kalpe.app.data.model.DeliveryNoteType.RETORNO -> "Nota de Retorno"
                com.kalpe.app.data.model.DeliveryNoteType.ENTREGA -> "Nota de Entrega"
            }
            val savedOv = snapshot.noteTemplates
                .firstOrNull {
                    it.companyId == comp.id &&
                        it.templateType == com.kalpe.app.data.model.NoteTemplateType.NOTA_ENTREGA.code
                }
                ?.toOverrides()
            val initialOv = (savedOv ?: com.kalpe.app.data.model.PdfTextOverrides()).mergedWith(
                fallbackTitle = docTitle.uppercase(Locale.ROOT),
                fallbackHeaderNote = comp.pdfHeaderNote,
                fallbackIntroText = comp.pdfDeliveryIntro,
                fallbackFooterNote = comp.pdfFooterNote
            ).let { base ->
                if (note.notes.isNotBlank()) base.copy(observations = note.notes) else base
            }
            com.kalpe.app.ui.components.PdfPreviewDialog(
                documentTitle = "$docTitle ${note.controlNumber}",
                fileName = "${note.controlNumber.ifBlank { "nota" }}.pdf",
                shareSubject = "$docTitle ${note.controlNumber}",
                initialOverrides = initialOv,
                initialShowPrices = false,
                buildPdfWithPricing = { ov, show ->
                    com.kalpe.app.data.pdf.ErpPdfGenerator.buildDeliveryNotePdf(
                        comp, note, context, ov, showPrices = show
                    )
                },
                onNotify = viewModel::notifyMessage,
                onDismiss = { directPreviewNote = null }
            )
        } else {
            directPreviewNote = null
        }
    }

    pendingCompanySwitch?.let { targetComp ->
        val currentComp = snapshot?.activeCompany
        val currentLabel = currentComp?.shortName?.ifBlank { currentComp.name } ?: "la empresa actual"
        val targetLabel = targetComp.shortName.ifBlank { targetComp.name }
        AlertDialog(
            onDismissRequest = { pendingCompanySwitch = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = "¿Seguro que deseas cambiar de empresa?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.testTag("company_switch_confirm_dialog")
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CompanyLogoBadge(
                                companyName = targetLabel,
                                size = 38.dp,
                                company = targetComp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$currentLabel  →  $targetLabel",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${targetComp.name} • RIF ${targetComp.rif.ifBlank { "S/N" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Text(
                        text = "Cada empresa mantiene completamente separados sus inventarios, personal, códigos de acceso, notas y finanzas (solo se vinculan mediante Préstamos del Grupo).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingCompanySwitch = null
                        viewModel.selectCompany(targetComp.id)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_company_switch_button")
                ) {
                    Text("Sí, cambiar a $targetLabel")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingCompanySwitch = null },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cancel_company_switch_button")
                ) {
                    Text("Quedarme en $currentLabel")
                }
            }
        )
    }

    if (showTutorialOverlay) {
        InteractiveTutorialOverlay(
            currentDestination = destination,
            allowedDestinations = allowedDestinations,
            activeRole = activeRole,
            completedModules = completedTourModules,
            completedMissions = completedTourMissions,
            openDirectoryInitially = openTourDirectory,
            onMarkModuleCompleted = viewModel::markTourModuleCompleted,
            onMarkMissionCompleted = viewModel::markTourMissionCompleted,
            onResetTutorialProgress = viewModel::resetTutorialProgress,
            onNavigateTo = viewModel::selectDestination,
            onDismiss = viewModel::dismissTutorial
        )
    }
}
