package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.importer.ParsedDotationRow
import com.example.data.importer.ParsedMachineryRow
import com.example.data.importer.ParsedProductRow
import com.example.data.importer.ParsedSupplierPriceRow
import com.example.data.importer.ParsedSupplierRow
import com.example.data.importer.ParsedWorkerRow
import com.example.data.importer.SpreadsheetParser
import com.example.data.model.AiQuoteOptimization
import com.example.data.model.AuditLogEntry
import com.example.data.model.ClientDotationItem
import com.example.data.model.ClientSite
import com.example.data.model.Company
import com.example.data.model.DeliveryNote
import com.example.data.model.DeliveryNoteScope
import com.example.data.model.DeliveryNoteType
import com.example.data.model.DotationFrequency
import com.example.data.model.EppBatchLineInput
import com.example.data.model.EppCatalogData
import com.example.data.model.EppRecord
import com.example.data.model.EppRecordType
import com.example.data.model.ErpUserRole
import com.example.data.model.InvoiceStatus
import com.example.data.model.KardexMovement
import com.example.data.model.LogisticsMode
import com.example.data.model.MachineryAsset
import com.example.data.model.MachineryCatalogData
import com.example.data.model.MachineryMoveType
import com.example.data.model.MachineryMovement
import com.example.data.model.MachineryServiceConfig
import com.example.data.model.MachineryStatus
import com.example.data.model.MaintenanceFrequency
import com.example.data.model.MaintenanceShift
import com.example.data.model.MaintenanceStatus
import com.example.data.model.MaintenanceTask
import com.example.data.model.MovementType
import com.example.data.model.MrpDemandRow
import com.example.data.model.PaymentInstrument
import com.example.data.model.Product
import com.example.data.model.PurchaseRequest
import com.example.data.model.PurchaseStatus
import com.example.data.model.PurchaseUrgency
import com.example.data.model.QuoteBatchMode
import com.example.data.model.QuoteDraftLine
import com.example.data.model.ServiceModality
import com.example.data.model.SharedWorkspace
import com.example.data.model.SpecialService
import com.example.data.model.SpecialServiceStatus
import com.example.data.model.Supplier
import com.example.data.model.SupplierCorridorPlan
import com.example.data.model.SupplierPriceEntry
import com.example.data.model.VendorInvoice
import com.example.data.model.Worker
import com.example.data.model.WorkerStatus
import com.example.data.model.WorkspaceInviteCode
import com.example.data.model.WorkspaceSettings
import com.example.data.model.AccountingEntry
import com.example.data.model.AccountingEntryType
import com.example.data.model.CandidateStage
import com.example.data.model.ErpModuleKey
import com.example.data.model.OperationSupervision
import com.example.data.model.PayrollRecord
import com.example.data.model.PayrollStatus
import com.example.data.model.RecruitmentCandidate
import com.example.data.model.SalesOpportunity
import com.example.data.model.SalesOpportunityType
import com.example.data.model.SalesStage
import com.example.data.model.SupervisionStatus
import com.example.data.model.AttachedAiDocument
import com.example.data.model.AttendanceStatus
import com.example.data.model.CleaningCoverageStatus
import com.example.data.model.CleaningFrequency
import com.example.data.model.CleaningScheduleItem
import com.example.data.model.CleaningTaskStatus
import com.example.data.model.ErpLineItem
import com.example.data.model.ExecutiveAiMode
import com.example.data.model.InterCompanyStockRequest
import com.example.data.model.InvoiceWorkflowStage
import com.example.data.model.LeaderVisitTransportMode
import com.example.data.model.MachineryTechnician
import com.example.data.model.NoteTemplateConfig
import com.example.data.model.NoteTemplateType
import com.example.data.model.PayrollSettlementReason
import com.example.data.model.ReceptionLogDirection
import com.example.data.model.ReceptionLogEntry
import com.example.data.model.ReceptionLogType
import com.example.data.model.ReceptionStatus
import com.example.data.model.TransportTrip
import com.example.data.model.TransportTripStatus
import com.example.data.model.UserEnergyLevel
import com.example.data.model.WorkerAttendanceEntry
import com.example.data.model.WorkerLoan
import com.example.data.model.WorkerLoanDuration
import com.example.data.network.BcvRateService
import com.example.data.repository.AiAdvisorRepository
import com.example.data.repository.DepartmentRepository
import com.example.data.repository.EppMachineryRepository
import com.example.data.repository.ErpRepository
import com.example.data.repository.FinanceAuditRepository
import com.example.data.repository.GroupLoansRepository
import com.example.data.repository.TeamWorkspaceRepository
import com.example.data.repository.V3OperationsRepository
import com.example.data.repository.WorkspaceSession
import com.example.data.firebase.OperatorAccessManager
import com.example.data.seed.MansercaRealDataLoader
import com.example.data.util.AiDocumentReader
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.ceil

private const val VM_TAG = "ErpViewModel"
private const val MANSERCA_PRIVATE_OWNER_EMAIL = "raykelopez@gmail.com"

enum class ErpDestination(val label: String, val moduleKey: ErpModuleKey) {
    DASHBOARD("Panel", ErpModuleKey.DASHBOARD),
    CATALOGS("Catálogos", ErpModuleKey.CATALOGS),
    MRP("MRP", ErpModuleKey.INVENTORY),
    DELIVERIES("Entregas", ErpModuleKey.NOTES),
    PURCHASES("Compras", ErpModuleKey.PURCHASES),
    FINANCE("Admin./Contab.", ErpModuleKey.FINANCE),
    EPP("EPP", ErpModuleKey.EPP),
    MACHINERY("Equipos", ErpModuleKey.MACHINERY),
    KARDEX("Kardex", ErpModuleKey.INVENTORY),
    HR_PAYROLL("Nómina/RRHH", ErpModuleKey.HR_PAYROLL),
    OPERATIONS("Operaciones", ErpModuleKey.OPERATIONS),
    SALES("Ventas", ErpModuleKey.SALES),
    TRANSPORT("Transporte", ErpModuleKey.TRANSPORT),
    GROUP_LOANS("Préstamos Grupo", ErpModuleKey.GROUP_LOANS),
    NOTE_EDITOR("Centro Notas", ErpModuleKey.NOTE_EDITOR),
    TEAM_AUDIT("Equipo/Audit.", ErpModuleKey.TEAM_AUDIT)
}

sealed interface DataLoadState<out T> {
    data object Loading : DataLoadState<Nothing>
    data class Success<T>(val data: T) : DataLoadState<T>
    data class Error(val message: String) : DataLoadState<Nothing>
}

sealed interface ProjectsLoadState {
    data class Loading(val message: String = "Sincronizando tus espacios con la nube...") : ProjectsLoadState
    data class Success(
        val projects: List<SharedWorkspace>,
        val verifiedFromServer: Boolean
    ) : ProjectsLoadState
    data class Error(val message: String) : ProjectsLoadState
}

sealed interface AiPanelState {
    data object Idle : AiPanelState
    data object Loading : AiPanelState
    data class Streaming(val text: String) : AiPanelState
    data class Success(val text: String) : AiPanelState
    data class Error(val message: String) : AiPanelState
}

sealed interface QuoteAiState {
    data object Idle : QuoteAiState
    data object Loading : QuoteAiState
    data class Success(val optimization: AiQuoteOptimization) : QuoteAiState
    data class Error(val message: String) : QuoteAiState
}

data class ErpWorkspaceSnapshot(
    val settings: WorkspaceSettings,
    val companies: List<Company>,
    val activeCompany: Company?,
    val products: List<Product>,
    val allProducts: List<Product>,
    val suppliers: List<Supplier>,
    val clients: List<ClientSite>,
    val allClients: List<ClientSite>,
    val kardex: List<KardexMovement>,
    val deliveryNotes: List<DeliveryNote>,
    val purchaseRequests: List<PurchaseRequest>,
    val supplierPrices: List<SupplierPriceEntry>,
    val clientDotations: List<ClientDotationItem>,
    val allClientDotations: List<ClientDotationItem>,
    val workers: List<Worker>,
    val allWorkers: List<Worker> = emptyList(),
    val eppRecords: List<EppRecord>,
    val machineryAssets: List<MachineryAsset>,
    val machineryMovements: List<MachineryMovement>,
    val maintenanceTasks: List<MaintenanceTask>,
    val vendorInvoices: List<VendorInvoice>,
    val auditLogs: List<AuditLogEntry>,
    val specialServices: List<SpecialService> = emptyList(),
    val payrollRecords: List<PayrollRecord> = emptyList(),
    val recruitmentCandidates: List<RecruitmentCandidate> = emptyList(),
    val operationSupervisions: List<OperationSupervision> = emptyList(),
    val salesOpportunities: List<SalesOpportunity> = emptyList(),
    val accountingEntries: List<AccountingEntry> = emptyList(),
    val workerAttendance: List<WorkerAttendanceEntry> = emptyList(),
    val cleaningSchedules: List<CleaningScheduleItem> = emptyList(),
    val receptionLogs: List<ReceptionLogEntry> = emptyList(),
    val transportTrips: List<TransportTrip> = emptyList(),
    val noteTemplates: List<NoteTemplateConfig> = emptyList(),
    val machineryTechnicians: List<MachineryTechnician> = emptyList(),
    val workerLoans: List<WorkerLoan> = emptyList(),
    val interCompanyRequests: List<InterCompanyStockRequest> = emptyList()
)

private fun <T> Flow<T>.toSafeStateFlow(
    scope: CoroutineScope,
    fallback: T,
    onError: (String) -> Unit
): StateFlow<T> = this
    .catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.e(VM_TAG, "Firestore stream error: ${root.message}", root)
        onError(root.message ?: "Error sincronizando datos con Firestore.")
        emit(fallback)
    }
    .stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = fallback
    )

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class ErpViewModel(
    appContext: Context,
    private val workspaceSession: WorkspaceSession,
    private val teamWorkspaceRepository: TeamWorkspaceRepository,
    private val erpRepository: ErpRepository,
    private val eppMachineryRepository: EppMachineryRepository,
    private val financeAuditRepository: FinanceAuditRepository,
    private val departmentRepository: DepartmentRepository = DepartmentRepository(appContext, workspaceSession),
    private val v3OperationsRepository: V3OperationsRepository = V3OperationsRepository(appContext, workspaceSession),
    private val groupLoansRepository: GroupLoansRepository = GroupLoansRepository(appContext, workspaceSession),
    aiRepositoryOverride: AiAdvisorRepository? = null
) : ViewModel() {

    private val aiRepository: AiAdvisorRepository by lazy {
        aiRepositoryOverride ?: AiAdvisorRepository()
    }

    private val applicationContext = appContext.applicationContext
    private val bgScope: CoroutineScope = viewModelScope + Dispatchers.Default
    private val rolePrefs by lazy {
        applicationContext.getSharedPreferences("nexuserp_prefs", Context.MODE_PRIVATE)
    }

    val activeWorkspaceId: StateFlow<String?> = workspaceSession.activeWorkspaceId

    private val _projectSelectedInSession = MutableStateFlow(false)
    val projectSelectedInSession: StateFlow<Boolean> = _projectSelectedInSession.asStateFlow()

    private val _projectsRefreshTick = MutableStateFlow(0)
    private val _projectsLoadState = MutableStateFlow<ProjectsLoadState>(
        ProjectsLoadState.Loading("Sincronizando tus espacios con la nube...")
    )
    val projectsLoadState: StateFlow<ProjectsLoadState> = _projectsLoadState.asStateFlow()

    private val _projectsLoaded = MutableStateFlow(false)
    val projectsLoaded: StateFlow<Boolean> = _projectsLoaded.asStateFlow()

    private val _projectSyncStatus = MutableStateFlow<String?>(null)
    val projectSyncStatus: StateFlow<String?> = _projectSyncStatus.asStateFlow()

    @Volatile
    private var autoProvisionedManserca = false

    @Volatile
    private var lastAutoSyncedBcvKey: String = ""

    private val _isRefreshingBcv = MutableStateFlow(false)
    val isRefreshingBcv: StateFlow<Boolean> = _isRefreshingBcv.asStateFlow()

    private val _activeRole = MutableStateFlow(ErpUserRole.GERENCIA)
    val activeRole: StateFlow<ErpUserRole> = _activeRole.asStateFlow()

    val currentUserId: String
        get() = Firebase.auth.currentUser?.uid.orEmpty()

    private val _selectedDestination = MutableStateFlow(ErpDestination.DASHBOARD)
    val selectedDestination: StateFlow<ErpDestination> = _selectedDestination.asStateFlow()

    private val _purchasesSubTab = MutableStateFlow(0) // 0 = Órdenes OC / IA, 1 = Cotizador y Transporte
    val purchasesSubTab: StateFlow<Int> = _purchasesSubTab.asStateFlow()

    private val _quoteDraftLines = MutableStateFlow<List<QuoteDraftLine>>(emptyList())
    val quoteDraftLines: StateFlow<List<QuoteDraftLine>> = _quoteDraftLines.asStateFlow()

    private val _quoteBatchMode = MutableStateFlow(QuoteBatchMode.PUNTUAL)
    val quoteBatchMode: StateFlow<QuoteBatchMode> = _quoteBatchMode.asStateFlow()

    private val _quoteBatchTitle = MutableStateFlow("Requerimiento Puntual de Compra")
    val quoteBatchTitle: StateFlow<String> = _quoteBatchTitle.asStateFlow()

    private val _quoteRespectMinOrder = MutableStateFlow(true)
    val quoteRespectMinOrder: StateFlow<Boolean> = _quoteRespectMinOrder.asStateFlow()

    private val _quoteProximityWeight = MutableStateFlow(0.05)
    val quoteProximityWeight: StateFlow<Double> = _quoteProximityWeight.asStateFlow()

    private val _quoteAiState = MutableStateFlow<QuoteAiState>(QuoteAiState.Idle)
    val quoteAiState: StateFlow<QuoteAiState> = _quoteAiState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _streamError = MutableStateFlow<String?>(null)
    val streamError: StateFlow<String?> = _streamError.asStateFlow()

    private val _executiveAiState = MutableStateFlow<AiPanelState>(AiPanelState.Idle)
    val executiveAiState: StateFlow<AiPanelState> = _executiveAiState.asStateFlow()

    private var executiveAiJob: Job? = null

    private val _executiveAiMode = MutableStateFlow(ExecutiveAiMode.INTEGRAL_3_EN_1)
    val executiveAiMode: StateFlow<ExecutiveAiMode> = _executiveAiMode.asStateFlow()

    private val _executiveEnergyLevel = MutableStateFlow(UserEnergyLevel.ESTABLE)
    val executiveEnergyLevel: StateFlow<UserEnergyLevel> = _executiveEnergyLevel.asStateFlow()

    private val _attachedAiDocument = MutableStateFlow<AttachedAiDocument?>(null)
    val attachedAiDocument: StateFlow<AttachedAiDocument?> = _attachedAiDocument.asStateFlow()

    private val _showTutorialOverlay = MutableStateFlow(false)
    val showTutorialOverlay: StateFlow<Boolean> = _showTutorialOverlay.asStateFlow()

    private val _openTourDirectory = MutableStateFlow(false)
    val openTourDirectory: StateFlow<Boolean> = _openTourDirectory.asStateFlow()

    private val _completedTourModules = MutableStateFlow<Set<ErpDestination>>(emptySet())
    val completedTourModules: StateFlow<Set<ErpDestination>> = _completedTourModules.asStateFlow()

    private val _analyzingRequestId = MutableStateFlow<String?>(null)
    val analyzingRequestId: StateFlow<String?> = _analyzingRequestId.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _eppCatalogs = MutableStateFlow(EppCatalogData())
    val eppCatalogs: StateFlow<EppCatalogData> = _eppCatalogs.asStateFlow()

    private val _machineryCatalog = MutableStateFlow(MachineryCatalogData())
    val machineryCatalog: StateFlow<MachineryCatalogData> = _machineryCatalog.asStateFlow()

    private val _archivo3EppHistory = MutableStateFlow<List<EppRecord>>(emptyList())

    val currentUserName: String
        get() = Firebase.auth.currentUser?.displayName
            ?.takeIf { it.isNotBlank() }
            ?: Firebase.auth.currentUser?.email?.substringBefore("@")
            ?: "Administrador"

    val currentUserEmail: String
        get() = Firebase.auth.currentUser?.email ?: ""

    val isMansercaPrivateOwner: Boolean
        get() = currentUserEmail.trim().equals(MANSERCA_PRIVATE_OWNER_EMAIL, ignoreCase = true)

    private val settingsFlow = erpRepository.observeSettings()
        .toSafeStateFlow(bgScope, null) { _streamError.value = it }
    private val companiesFlow = erpRepository.observeCompanies()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val productsFlow = erpRepository.observeProducts()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val suppliersFlow = erpRepository.observeSuppliers()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val clientsFlow = erpRepository.observeClients()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val kardexFlow = erpRepository.observeKardex()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val deliveryNotesFlow = erpRepository.observeDeliveryNotes()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val purchaseRequestsFlow = erpRepository.observePurchaseRequests()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val supplierPricesFlow = erpRepository.observeSupplierPrices()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val clientDotationsFlow = erpRepository.observeClientDotations()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val workersFlow = eppMachineryRepository.observeWorkers()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val eppRecordsFlow = eppMachineryRepository.observeEppRecords()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val machineryAssetsFlow = eppMachineryRepository.observeMachineryAssets()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val machineryMovementsFlow = eppMachineryRepository.observeMachineryMovements()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val maintenanceTasksFlow = eppMachineryRepository.observeMaintenanceTasks()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val vendorInvoicesFlow = financeAuditRepository.observeVendorInvoices()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val auditLogsFlow = financeAuditRepository.observeAuditLogs()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val specialServicesFlow = erpRepository.observeSpecialServices()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val payrollFlow = departmentRepository.observePayrollRecords()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }
    private val candidatesFlow = departmentRepository.observeRecruitmentCandidates()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }
    private val supervisionsFlow = departmentRepository.observeOperationSupervisions()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }
    private val salesFlow = departmentRepository.observeSalesOpportunities()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }
    private val accountingFlow = departmentRepository.observeAccountingEntries()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }
    private val workerAttendanceFlow = v3OperationsRepository.observeWorkerAttendance()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }
    private val cleaningSchedulesFlow = v3OperationsRepository.observeCleaningSchedules()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }
    private val receptionLogsFlow = v3OperationsRepository.observeReceptionLogs()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }
    private val transportTripsFlow = v3OperationsRepository.observeTransportTrips()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }
    private val noteTemplatesFlow = v3OperationsRepository.observeNoteTemplates()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }
    private val machineryTechniciansFlow = v3OperationsRepository.observeMachineryTechnicians()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }
    private val workerLoansFlow = groupLoansRepository.observeWorkerLoans()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }
    private val interCompanyRequestsFlow = groupLoansRepository.observeInterCompanyRequests()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }

    private val _myWorkspaces = MutableStateFlow<List<SharedWorkspace>>(emptyList())
    val myWorkspaces: StateFlow<List<SharedWorkspace>> = _myWorkspaces.asStateFlow()

    val myInviteCodes: StateFlow<List<WorkspaceInviteCode>> = teamWorkspaceRepository.observeMyInviteCodes()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if user has no invite codes */ }

    /** Strictly scoped to ONLY the active project's invite codes — never leaks codes across projects. */
    val activeWorkspaceInviteCodes: StateFlow<List<WorkspaceInviteCode>> = combine(
        myInviteCodes,
        activeWorkspaceId
    ) { codes, wsId ->
        if (wsId.isNullOrBlank()) emptyList() else codes.filter { it.workspaceId == wsId }
    }.stateIn(
        scope = bgScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    val activeSharedWorkspace: StateFlow<SharedWorkspace?> = combine(
        myWorkspaces,
        activeWorkspaceId
    ) { list, wsId ->
        if (wsId == null) null else list.firstOrNull { it.id == wsId }
    }.stateIn(
        scope = bgScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = null
    )

    val allowedDestinations: StateFlow<Set<ErpDestination>> = combine(
        activeSharedWorkspace,
        activeRole
    ) { ws, role ->
        val codes = if (ws != null) {
            if (ws.isOwner(currentUserId)) {
                ErpDestination.entries.map { it.moduleKey.code }.toSet()
            } else {
                ws.allowedModuleCodesForRole(role)
            }
        } else {
            role.defaultModuleCodes()
        }
        ErpDestination.entries.filter { dest ->
            dest == ErpDestination.DASHBOARD || dest.moduleKey.code in codes
        }.toSet()
    }.stateIn(
        scope = bgScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ErpDestination.entries.toSet()
    )

    private val coreBundle = combine(
        settingsFlow,
        companiesFlow,
        productsFlow,
        suppliersFlow,
        clientsFlow
    ) { settings, companies, products, suppliers, clients ->
        CoreBundle(settings, companies, products, suppliers, clients)
    }

    private val opsBundle = combine(
        kardexFlow,
        deliveryNotesFlow,
        purchaseRequestsFlow,
        supplierPricesFlow,
        clientDotationsFlow
    ) { kardex, notes, requests, prices, dotations ->
        OpsBundle(kardex, notes, requests, prices, dotations)
    }

    private val phase34Bundle = combine(
        workersFlow,
        eppRecordsFlow,
        machineryAssetsFlow,
        machineryMovementsFlow,
        maintenanceTasksFlow
    ) { workers, eppRecords, assets, moves, tasks ->
        Phase34Bundle(workers, eppRecords, assets, moves, tasks)
    }

    private val deptBundle = combine(
        payrollFlow,
        candidatesFlow,
        supervisionsFlow,
        salesFlow,
        accountingFlow
    ) { payroll, candidates, supervisions, sales, accounting ->
        DeptBundle(payroll, candidates, supervisions, sales, accounting)
    }

    private val v3OpsBundleA = combine(
        workerAttendanceFlow,
        cleaningSchedulesFlow,
        receptionLogsFlow,
        transportTripsFlow,
        noteTemplatesFlow
    ) { attendance, cleaning, reception, trips, templates ->
        V3OpsBundle(attendance, cleaning, reception, trips, templates, emptyList())
    }

    private val v3OpsBundle = combine(
        v3OpsBundleA,
        machineryTechniciansFlow
    ) { bundle, technicians ->
        bundle.copy(technicians = technicians)
    }

    private val groupLoansBundle = combine(
        workerLoansFlow,
        interCompanyRequestsFlow
    ) { loans, stockReqs ->
        GroupLoansBundle(loans, stockReqs)
    }

    private val deptV3AndLoansBundle = combine(
        deptBundle,
        v3OpsBundle,
        groupLoansBundle
    ) { dept, v3, loans ->
        Triple(dept, v3, loans)
    }

    private val phase5Bundle = combine(
        vendorInvoicesFlow,
        auditLogsFlow,
        specialServicesFlow,
        _archivo3EppHistory,
        deptV3AndLoansBundle
    ) { invoices, logs, specialServices, archiveEpp, (dept, v3, loans) ->
        Phase5Bundle(invoices, logs, specialServices, archiveEpp, dept, v3, loans)
    }

    val workspaceState: StateFlow<DataLoadState<ErpWorkspaceSnapshot>> = combine(
        coreBundle,
        opsBundle,
        phase34Bundle,
        phase5Bundle,
        _streamError
    ) { core, ops, p34, p5, error ->
        if (error != null && core.companies.isEmpty()) {
            DataLoadState.Error(error)
        } else if (core.settings == null && core.companies.isEmpty()) {
            DataLoadState.Loading
        } else {
            val effectiveSettings = core.settings ?: WorkspaceSettings()
            val sortedCompanies = core.companies.sortedBy { it.shortName }
            val activeCompany = sortedCompanies.firstOrNull { it.id == effectiveSettings.activeCompanyId }
                ?: sortedCompanies.firstOrNull()
            val cid = activeCompany?.id.orEmpty()

            val includeArchivo3History = effectiveSettings.dataVersion.startsWith("archivo", ignoreCase = true)
            val mergedCompanyEpp = buildList {
                val seenIds = HashSet<String>()
                p34.eppRecords.forEach { rec ->
                    if (rec.companyId == cid && seenIds.add(rec.id)) add(rec)
                }
                if (includeArchivo3History) {
                    p5.archivo3EppHistory.forEach { rec ->
                        if (rec.companyId == cid && seenIds.add(rec.id)) add(rec)
                    }
                }
            }.sortedWith(
                compareByDescending<EppRecord> { it.sortEpochSeconds() }
                    .thenByDescending { it.controlNumber.toIntOrNull() ?: 0 }
            )

            DataLoadState.Success(
                ErpWorkspaceSnapshot(
                    settings = effectiveSettings,
                    companies = sortedCompanies,
                    activeCompany = activeCompany,
                    products = core.products.filter { it.companyId == cid }.sortedBy { it.sku },
                    allProducts = core.products,
                    suppliers = core.suppliers.sortedBy { it.name },
                    clients = core.clients.filter { it.companyId == cid }.sortedBy { it.name },
                    allClients = core.clients,
                    kardex = ops.kardex.filter { it.companyId == cid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    deliveryNotes = ops.deliveryNotes.filter { it.companyId == cid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    purchaseRequests = ops.purchaseRequests.filter { it.companyId == cid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    supplierPrices = ops.supplierPrices.sortedWith(
                        compareBy<SupplierPriceEntry> { it.productSku }.thenBy { it.netBasePriceUsd() }
                    ),
                    clientDotations = ops.clientDotations.filter { it.companyId == cid }
                        .sortedWith(compareBy<ClientDotationItem> { it.clientName }.thenBy { it.productSku }),
                    allClientDotations = ops.clientDotations,
                    workers = p34.workers.filter { it.companyId == cid }.sortedBy { it.fullName },
                    allWorkers = p34.workers.sortedBy { it.fullName },
                    eppRecords = mergedCompanyEpp,
                    machineryAssets = p34.machineryAssets.filter { it.companyId == cid }.sortedBy { it.code },
                    machineryMovements = p34.machineryMovements.filter { it.companyId == cid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    maintenanceTasks = p34.maintenanceTasks.filter { it.companyId == cid }.sortedWith(
                        compareBy<MaintenanceTask> { it.status == MaintenanceStatus.EJECUTADA.code }
                            .thenBy { it.scheduledDate }
                    ),
                    vendorInvoices = p5.vendorInvoices.filter { it.companyId == cid }
                        .sortedWith(
                            compareBy<VendorInvoice> { it.status == InvoiceStatus.PAGADA.code }
                                .thenByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                        ),
                    auditLogs = p5.auditLogs.filter { it.companyId == cid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    specialServices = p5.specialServices.filter { it.companyId == cid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    payrollRecords = p5.dept.payroll.filter { it.companyId == cid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    recruitmentCandidates = p5.dept.candidates.filter { it.companyId == cid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    operationSupervisions = p5.dept.supervisions.filter { it.companyId == cid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    salesOpportunities = p5.dept.sales.filter { it.companyId == cid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    accountingEntries = p5.dept.accounting.filter { it.companyId == cid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    workerAttendance = p5.v3.attendance.filter { it.companyId == cid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    cleaningSchedules = p5.v3.cleaning.filter { it.companyId == cid }
                        .sortedBy { it.clientName },
                    receptionLogs = p5.v3.reception.filter { it.companyId == cid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    transportTrips = p5.v3.trips.filter { it.companyId == cid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    noteTemplates = p5.v3.templates.filter { it.companyId == cid },
                    machineryTechnicians = p5.v3.technicians.filter { it.companyId == cid }
                        .sortedBy { it.fullName },
                    workerLoans = p5.loans.workerLoans
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    interCompanyRequests = p5.loans.interCompanyRequests
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                )
            )
        }
    }
        .conflate()
        .debounce(25L)
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = bgScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = DataLoadState.Loading
        )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            workspaceSession.restoreSavedWorkspaceId()
            val savedRole = ErpUserRole.fromCode(
                rolePrefs.getString("active_role", ErpUserRole.GERENCIA.code)
            )
            if (_activeRole.value == ErpUserRole.GERENCIA && savedRole != ErpUserRole.GERENCIA) {
                _activeRole.value = savedRole
            }
        }

        // Resilient, server-confirmed workspace synchronization (survives sign-out / re-sign-in
        // and never misclassifies an empty local cache snapshot as a brand-new user).
        viewModelScope.launch(Dispatchers.IO) {
            _projectsRefreshTick.flatMapLatest { _ ->
                kotlinx.coroutines.flow.flow {
                    val existing = _myWorkspaces.value
                    if (existing.isEmpty()) {
                        _projectsLoadState.value = ProjectsLoadState.Loading("Sincronizando tus espacios con la nube...")
                    }
                    // Kick off explicit SERVER fetch in parallel so empty local cache cannot stall or mislead UI.
                    val serverVerifyJob = viewModelScope.launch(Dispatchers.IO) {
                        val serverResult = teamWorkspaceRepository.fetchMyWorkspacesFromServer()
                        serverResult.onSuccess { serverList ->
                            _myWorkspaces.value = serverList
                            _projectsLoaded.value = true
                            _projectsLoadState.value = ProjectsLoadState.Success(
                                projects = serverList,
                                verifiedFromServer = true
                            )
                            maybeAutoProvisionManserca(serverList)
                        }.onFailure { err ->
                            val currentList = _myWorkspaces.value
                            if (currentList.isEmpty()) {
                                _projectsLoaded.value = true
                                _projectsLoadState.value = ProjectsLoadState.Error(
                                    err.localizedMessage?.takeIf { it.isNotBlank() }
                                        ?: "No se pudo conectar con la nube para cargar tus proyectos. Verifica tu internet e intenta de nuevo."
                                )
                            }
                        }
                    }
                    try {
                        teamWorkspaceRepository.observeMyWorkspacesWithMetadata().collect { snap ->
                            emit(snap)
                        }
                    } finally {
                        serverVerifyJob.cancel()
                    }
                }.catch { err ->
                    val fsError = generateSequence(err) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && err is CancellationException) throw err
                    val root = fsError ?: err
                    Log.e(VM_TAG, "Workspace stream error: ${root.message}", root)
                    // Fallback to direct SERVER fetch with token refresh before showing error
                    val fallbackRes = teamWorkspaceRepository.fetchMyWorkspacesFromServer()
                    fallbackRes.onSuccess { list ->
                        _myWorkspaces.value = list
                        _projectsLoaded.value = true
                        _projectsLoadState.value = ProjectsLoadState.Success(list, verifiedFromServer = true)
                        maybeAutoProvisionManserca(list)
                    }.onFailure { retryErr ->
                        _projectsLoaded.value = true
                        if (_myWorkspaces.value.isEmpty()) {
                            _projectsLoadState.value = ProjectsLoadState.Error(
                                retryErr.localizedMessage?.takeIf { it.isNotBlank() }
                                    ?: root.localizedMessage
                                    ?: "No se pudieron cargar tus espacios corporativos. Pulsa Reintentar."
                            )
                        }
                    }
                }
            }.collect { snap ->
                val list = snap.workspaces
                if (list.isNotEmpty()) {
                    _myWorkspaces.value = list
                    _projectsLoaded.value = true
                    _projectsLoadState.value = ProjectsLoadState.Success(
                        projects = list,
                        verifiedFromServer = !snap.isFromCache
                    )
                    if (!snap.isFromCache) {
                        maybeAutoProvisionManserca(list)
                    }
                } else if (!snap.isFromCache) {
                    // Server explicitly confirmed 0 workspaces for this user.
                    _myWorkspaces.value = emptyList()
                    _projectsLoaded.value = true
                    _projectsLoadState.value = ProjectsLoadState.Success(
                        projects = emptyList(),
                        verifiedFromServer = true
                    )
                    maybeAutoProvisionManserca(emptyList())
                } else {
                    // Empty snapshot from local cache only: keep Loading state until SERVER confirms!
                    if (_projectsLoadState.value !is ProjectsLoadState.Error && _myWorkspaces.value.isEmpty()) {
                        _projectsLoadState.value = ProjectsLoadState.Loading("Verificando tus espacios en la nube...")
                    }
                }
            }
        }

        // Defer bundled CSV catalog & history parsing until a project is actually opened
        // so startup CPU/disk I/O never competes with the initial window SurfaceSyncGroup.
        viewModelScope.launch(Dispatchers.IO) {
            _projectSelectedInSession.first { it }
            val savedDone = rolePrefs.getString("tutorial_modules_done_v4", "").orEmpty()
                .split(",")
                .mapNotNull { code -> ErpDestination.entries.firstOrNull { it.name == code.trim() } }
                .toSet()
            _completedTourModules.value = savedDone
            val shouldShowTour = !rolePrefs.getBoolean("tutorial_completed_v4", false)
            OperatorAccessManager.syncCloudOperatorsToLocal(applicationContext)
            val (catalogs, history) = MansercaRealDataLoader.readArchivo3Bundle(applicationContext)
            _eppCatalogs.value = catalogs
            _archivo3EppHistory.value = history
            val machCatalog = MansercaRealDataLoader.readArchivo4MachineryCatalog(applicationContext)
            _machineryCatalog.value = machCatalog
            if (shouldShowTour) {
                delay(180L)
                _openTourDirectory.value = false
                _showTutorialOverlay.value = true
            }
        }
        viewModelScope.launch(Dispatchers.Default) {
            combine(myWorkspaces, activeWorkspaceId) { workspaces, wsId ->
                wsId to workspaces.firstOrNull { it.id == wsId }
            }.collect { (wsId, sharedWs) ->
                if (wsId != null && sharedWs != null) {
                    val assigned = sharedWs.roleForUser(currentUserId)
                    _activeRole.value = assigned
                }
            }
        }
        // Only attach the settingsFlow listener for daily BCV sync AFTER a project is opened.
        viewModelScope.launch(Dispatchers.Default) {
            _projectSelectedInSession.flatMapLatest { selected ->
                if (!selected) {
                    emptyFlow()
                } else {
                    combine(settingsFlow, activeWorkspaceId) { settings, wsId -> settings to wsId }
                }
            }.collect { (settings, wsId) ->
                if (settings != null && !wsId.isNullOrBlank()) {
                    syncDailyBcvRateIfNeeded(wsId, settings)
                }
            }
        }
    }

    private fun maybeAutoProvisionManserca(serverConfirmedList: List<SharedWorkspace>) {
        // STRICT PRIVACY LOCK: Only raykelopez@gmail.com auto-provisions the private MANSERCA workspace,
        // and ONLY after a real server-confirmed list shows it does not already exist.
        if (isMansercaPrivateOwner && !autoProvisionedManserca) {
            autoProvisionedManserca = true
            val hasManserca = serverConfirmedList.any { it.name.trim().equals("MANSERCA", ignoreCase = true) }
            if (!hasManserca) {
                createOrReloadMansercaProject(existingWorkspace = null, autoOpen = false)
            }
        }
    }

    fun refreshProjects() {
        _projectsRefreshTick.value = _projectsRefreshTick.value + 1
    }

    fun prepareForSignOut() {
        _projectSelectedInSession.value = false
        workspaceSession.setActiveWorkspaceId(null)
        OperatorAccessManager.clearActiveOperator(applicationContext)
    }

    fun selectUserRole(role: ErpUserRole) {
        val shared = activeSharedWorkspace.value
        if (shared != null && !shared.isOwner(currentUserId)) {
            _snackbarMessage.value = "En equipo compartido tu rol asignado por Gerencia es ${shared.roleForUser(currentUserId).label}."
            return
        }
        _activeRole.value = role
        rolePrefs.edit().putString("active_role", role.code).apply()
        _snackbarMessage.value = "Perfil activo cambiado a: ${role.label}"
    }

    fun selectDestination(destination: ErpDestination) {
        _selectedDestination.value = destination
    }

    fun selectPurchasesSubTab(tab: Int) {
        _purchasesSubTab.value = tab.coerceIn(0, 1)
    }

    fun openFromAlert(alert: ErpAlertItem) {
        _selectedDestination.value = alert.targetDestination
        alert.targetPurchasesSubTab?.let { selectPurchasesSubTab(it) }
    }

    fun notifyMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun updateBcvRate(rate: Double, source: String = "Manual") =
        runAction("Tasa BCV actualizada a Bs. ${"%.2f".format(rate)}/$") {
            erpRepository.updateBcvRate(rate, BcvRateService.todayIso(), source)
        }

    private fun syncDailyBcvRateIfNeeded(workspaceId: String, settings: WorkspaceSettings) {
        val today = BcvRateService.todayIso()
        val syncKey = "$workspaceId|$today"
        if (settings.bcvLastSyncDate == today || lastAutoSyncedBcvKey == syncKey) return
        lastAutoSyncedBcvKey = syncKey
        viewModelScope.launch {
            BcvRateService.fetchOfficialRate().onSuccess { fetched ->
                if (fetched.rate > 0.0) {
                    erpRepository.updateBcvRate(fetched.rate, today, fetched.sourceLabel)
                }
            }
        }
    }

    fun refreshBcvRateFromApi() {
        viewModelScope.launch {
            _isRefreshingBcv.value = true
            val today = BcvRateService.todayIso()
            BcvRateService.fetchOfficialRate().onSuccess { fetched ->
                erpRepository.updateBcvRate(fetched.rate, today, fetched.sourceLabel)
                    .onSuccess {
                        _snackbarMessage.value = "Tasa oficial BCV sincronizada: Bs. ${String.format(Locale.US, "%.2f", fetched.rate)}/$ (${fetched.sourceLabel})"
                    }
                    .onFailure { err ->
                        _snackbarMessage.value = err.localizedMessage ?: "No se pudo guardar la tasa BCV."
                    }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "No se pudo consultar la tasa oficial BCV. Puedes editarla manualmente."
            }
            _isRefreshingBcv.value = false
        }
    }

    fun selectCompany(companyId: String) = runAction("Empresa activa cambiada") {
        _executiveAiState.value = AiPanelState.Idle
        _quoteDraftLines.value = emptyList()
        _quoteAiState.value = QuoteAiState.Idle
        erpRepository.setActiveCompany(companyId)
    }

    fun createCompany(
        name: String,
        shortName: String,
        rif: String,
        fiscalAddress: String,
        withholdingAgent: Boolean,
        withholdingPercent: Int,
        warehouseName: String,
        prefixOc: String,
        prefixNe: String,
        customLogoBase64: String = "",
        pdfHeaderNote: String = "",
        pdfFooterNote: String = "",
        pdfDeliveryIntro: String = "",
        pdfMachineryIntro: String = ""
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = erpRepository.createCompany(
                name, shortName, rif, fiscalAddress,
                withholdingAgent, withholdingPercent, warehouseName, prefixOc, prefixNe,
                customLogoBase64, pdfHeaderNote, pdfFooterNote, pdfDeliveryIntro, pdfMachineryIntro
            )
            result.onSuccess { newId ->
                erpRepository.setActiveCompany(newId)
                _snackbarMessage.value = "Empresa $shortName creada y activada."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Error al crear empresa."
            }
            _isBusy.value = false
        }
    }

    fun updateCompany(
        companyId: String,
        name: String,
        shortName: String,
        rif: String,
        fiscalAddress: String,
        withholdingAgent: Boolean,
        withholdingPercent: Int,
        warehouseName: String,
        prefixOc: String,
        prefixNe: String,
        customLogoBase64: String? = null,
        pdfHeaderNote: String? = null,
        pdfFooterNote: String? = null,
        pdfDeliveryIntro: String? = null,
        pdfMachineryIntro: String? = null
    ) = runAction(
        if (withholdingAgent) "Empresa $shortName actualizada (Agente Ret. IVA $withholdingPercent%)"
        else "Empresa $shortName actualizada (NO Agente de Retención IVA)"
    ) {
        erpRepository.updateCompany(
            companyId = companyId,
            name = name,
            shortName = shortName,
            rif = rif,
            fiscalAddress = fiscalAddress,
            withholdingAgent = withholdingAgent,
            withholdingPercent = if (withholdingAgent) withholdingPercent else 0,
            warehouseName = warehouseName,
            prefixOc = prefixOc,
            prefixNe = prefixNe,
            customLogoBase64 = customLogoBase64,
            pdfHeaderNote = pdfHeaderNote,
            pdfFooterNote = pdfFooterNote,
            pdfDeliveryIntro = pdfDeliveryIntro,
            pdfMachineryIntro = pdfMachineryIntro
        )
    }

    fun saveProduct(
        existingId: String?,
        companyId: String,
        sku: String,
        category: String,
        description: String,
        uom: String,
        ivaPercent: Int,
        averageCostUsd: Double,
        minStock: Double,
        initialStock: Double,
        specs: String
    ) = runAction(if (existingId == null) "Producto agregado al catálogo" else "Producto actualizado") {
        erpRepository.saveProduct(
            existingId, companyId, sku, category, description,
            uom, ivaPercent, averageCostUsd, minStock, initialStock, specs
        )
    }

    fun importProductsCsv(companyId: String, csvText: String) {
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.importProductsCsv(companyId, csvText)
                .onSuccess { count -> _snackbarMessage.value = "$count productos importados al catálogo." }
                .onFailure { err -> _snackbarMessage.value = err.localizedMessage ?: "Error importando archivo." }
            _isBusy.value = false
        }
    }

    fun saveSupplier(
        existingId: String?,
        name: String,
        rif: String,
        paymentTerms: String,
        pricesIncludeIva: Boolean,
        minOrderUsd: Double,
        logisticsMode: LogisticsMode,
        fixedFreightUsd: Double,
        corridor: String,
        distanceKm: Double,
        travelMinutes: Int,
        phone: String,
        emails: List<String> = emptyList(),
        address: String = "",
        mapsUrl: String = ""
    ) = runAction(if (existingId == null) "Proveedor registrado" else "Proveedor actualizado") {
        erpRepository.saveSupplier(
            existingId, name, rif, paymentTerms, pricesIncludeIva,
            minOrderUsd, logisticsMode, fixedFreightUsd, corridor, distanceKm, travelMinutes, phone,
            emails, address, mapsUrl
        )
    }

    fun saveClientSite(
        existingId: String?,
        companyId: String,
        name: String,
        address: String,
        contactName: String,
        contactPhone: String,
        dotationSummary: String,
        mapsUrl: String = "",
        active: Boolean = true,
        latitude: Double = 0.0,
        longitude: Double = 0.0,
        assignedLeaderWorkerId: String = "",
        assignedLeaderName: String = "",
        operatorCount: Int = 0,
        utilityCount: Int = 0,
        vacationerCount: Int = 0,
        uniformType: String = "",
        eppFrequency: String = "SEMESTRAL",
        eppProfileNotes: String = ""
    ) = runAction(if (existingId == null) "Estructura de cliente registrada" else "Estructura actualizada") {
        erpRepository.saveClientSite(
            existingId = existingId,
            companyId = companyId,
            name = name,
            address = address,
            contactName = contactName,
            contactPhone = contactPhone,
            dotationSummary = dotationSummary,
            mapsUrl = mapsUrl,
            active = active,
            latitude = latitude,
            longitude = longitude,
            assignedLeaderWorkerId = assignedLeaderWorkerId,
            assignedLeaderName = assignedLeaderName,
            operatorCount = operatorCount,
            utilityCount = utilityCount,
            vacationerCount = vacationerCount,
            uniformType = uniformType,
            eppFrequency = eppFrequency,
            eppProfileNotes = eppProfileNotes
        )
    }

    fun saveSupplierPrice(
        existingId: String?,
        productSku: String,
        productDescription: String,
        supplier: Supplier,
        unitPriceUsd: Double,
        includesIva: Boolean,
        presentation: String,
        notes: String
    ) = runAction(if (existingId == null) "Precio de proveedor guardado" else "Precio actualizado") {
        erpRepository.saveSupplierPrice(
            existingId, productSku, productDescription, supplier,
            unitPriceUsd, includesIva, presentation, notes
        )
    }

    fun deleteSupplierPrice(priceId: String) = runAction("Precio eliminado de la matriz") {
        erpRepository.deleteSupplierPrice(priceId)
    }

    fun saveClientDotation(
        existingId: String?,
        companyId: String,
        client: ClientSite,
        productSku: String,
        productDescription: String,
        monthlyQuantity: Double,
        frequency: DotationFrequency
    ) = runAction(if (existingId == null) "Dotación registrada para MRP" else "Dotación actualizada") {
        erpRepository.saveClientDotation(
            existingId, companyId, client, productSku, productDescription, monthlyQuantity, frequency
        )
    }

    fun deleteClientDotation(dotationId: String) = runAction("Dotación eliminada") {
        erpRepository.deleteClientDotation(dotationId)
    }

    // --- PHASE 2 BATCH EXCEL / CSV IMPORTERS ---

    fun importProfitProducts(
        companyId: String,
        rows: List<ParsedProductRow>,
        replaceExisting: Boolean,
        existingCompanyProducts: List<Product>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.importProfitProducts(companyId, rows, replaceExisting, existingCompanyProducts)
                .onSuccess { (created, updated) ->
                    _snackbarMessage.value = "Catálogo de productos sincronizado: $created nuevos, $updated actualizados."
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Error importando productos."
                }
            _isBusy.value = false
        }
    }

    fun importSuppliersBatch(rows: List<ParsedSupplierRow>, existingSuppliers: List<Supplier>) {
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.importSuppliersBatch(rows, existingSuppliers)
                .onSuccess { (created, updated) ->
                    _snackbarMessage.value = "Proveedores sincronizados: $created nuevos, $updated actualizados."
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Error importando proveedores."
                }
            _isBusy.value = false
        }
    }

    fun importSupplierPricesBatch(
        rows: List<ParsedSupplierPriceRow>,
        existingSuppliers: List<Supplier>,
        existingPrices: List<SupplierPriceEntry>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.importSupplierPricesBatch(rows, existingSuppliers, existingPrices)
                .onSuccess { (created, updated) ->
                    _snackbarMessage.value = "Matriz de precios actualizada: $created nuevos, $updated actualizados."
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Error importando precios de proveedores."
                }
            _isBusy.value = false
        }
    }

    fun importClientDotationsBatch(
        companyId: String,
        rows: List<ParsedDotationRow>,
        existingClients: List<ClientSite>,
        existingDotations: List<ClientDotationItem>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.importClientDotationsBatch(companyId, rows, existingClients, existingDotations)
                .onSuccess { (created, updated) ->
                    _snackbarMessage.value = "Dotaciones MRP cargadas: $created nuevas, $updated actualizadas."
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Error importando dotaciones de clientes."
                }
            _isBusy.value = false
        }
    }

    // --- MRP ENGINE & MULTI-SUPPLIER QUOTER ---

    fun computeMrpRows(
        snapshot: ErpWorkspaceSnapshot,
        horizonMonths: Int,
        groupWide: Boolean
    ): List<MrpDemandRow> {
        val months = horizonMonths.coerceIn(1, 12)
        val dotations = if (groupWide) snapshot.allClientDotations else snapshot.clientDotations
        val clientsPool = if (groupWide) snapshot.allClients else snapshot.clients
        val productsPool = if (groupWide) snapshot.allProducts else snapshot.products

        // Group products by Profit SKU (in group mode aggregate currentStock & minStock across companies)
        val productBySku = linkedMapOf<String, Product>()
        productsPool.forEach { prod ->
            val key = prod.sku.trim().uppercase(Locale.ROOT)
            val prev = productBySku[key]
            if (prev == null) {
                productBySku[key] = prod
            } else if (groupWide) {
                productBySku[key] = prev.copy(
                    currentStock = prev.currentStock + prod.currentStock,
                    minStock = prev.minStock + prod.minStock
                )
            }
        }

        // Accumulate monthly demand per SKU -> List<Pair<ClientName, MonthlyQty>>
        val demandBySku = linkedMapOf<String, MutableList<Pair<String, Double>>>()
        val clientsWithStructuredDotation = dotations.map { it.clientId }.toSet()

        dotations.forEach { dot ->
            val sku = dot.productSku.trim().uppercase(Locale.ROOT)
            val rate = dot.effectiveMonthlyRate()
            if (sku.isNotEmpty() && rate > 0.0) {
                demandBySku.getOrPut(sku) { mutableListOf() }.add(dot.clientName to rate)
            }
        }

        // Fallback compatibility for Phase 1 clients with dotationSummary ("SKU:QTY, ...")
        clientsPool.forEach { client ->
            if (client.id !in clientsWithStructuredDotation && client.dotationSummary.contains(":")) {
                client.dotationSummary.split(',').forEach { token ->
                    val parts = token.trim().split(':')
                    if (parts.size == 2) {
                        val sku = parts[0].trim().uppercase(Locale.ROOT)
                        val qty = parts[1].trim().toDoubleOrNull()
                        if (sku.isNotEmpty() && qty != null && qty > 0.0) {
                            demandBySku.getOrPut(sku) { mutableListOf() }.add(client.name to qty)
                        }
                    }
                }
            }
        }

        val pricesBySku = snapshot.supplierPrices.groupBy { it.productSku.trim().uppercase(Locale.ROOT) }
        val activeCompanyId = snapshot.activeCompany?.id.orEmpty()

        val allSkus = (productBySku.keys + demandBySku.keys).distinct().sorted()
        return allSkus.mapNotNull { sku ->
            val prod = productBySku[sku] ?: run {
                val sampleDot = dotations.firstOrNull { it.productSku.equals(sku, ignoreCase = true) }
                Product(
                    id = "virtual_$sku",
                    companyId = activeCompanyId,
                    sku = sku,
                    category = "Por Catalogar",
                    description = sampleDot?.productDescription?.ifBlank { "Artículo $sku" } ?: "Artículo $sku",
                    uom = "UND",
                    ivaPercent = 16,
                    averageCostUsd = 0.0,
                    minStock = 0.0,
                    currentStock = 0.0
                )
            }
            val breakdown = demandBySku[sku].orEmpty()
            val monthlyDemand = breakdown.sumOf { it.second }
            val projectedDemand = monthlyDemand * months
            val targetStock = projectedDemand + prod.minStock
            val deficit = (targetStock - prod.currentStock).coerceAtLeast(0.0)
            val suggested = if (deficit > 0.0) ceil(deficit) else 0.0

            if (monthlyDemand <= 0.0 && suggested <= 0.0) return@mapNotNull null

            val bestPrice = pricesBySku[sku].orEmpty()
                .minByOrNull { it.netBasePriceUsd(prod.ivaPercent) }

            MrpDemandRow(
                product = prod,
                monthlyDemand = monthlyDemand,
                projectedDemand = projectedDemand,
                targetStock = targetStock,
                suggestedBuyQty = suggested,
                clientBreakdown = breakdown,
                bestSupplierPrice = bestPrice
            )
        }.sortedWith(compareByDescending<MrpDemandRow> { it.suggestedBuyQty > 0.0 }.thenByDescending { it.estimatedLineUsd })
    }

    fun computeCorridorPlans(
        company: Company?,
        lines: List<QuoteDraftLine>,
        suppliers: List<Supplier>
    ): List<SupplierCorridorPlan> {
        val extraStopUsd = 1.88
        val suppliersById = suppliers.associateBy { it.id }
        val grouped = lines.filter { it.selectedSupplierId.isNotBlank() && it.quantity > 0.0 }
            .groupBy { it.selectedSupplierId }

        data class RawStop(
            val supplier: Supplier,
            val supLines: List<QuoteDraftLine>,
            val subtotal: Double,
            val iva: Double,
            val withholding: Double,
            val meetsFree: Boolean,
            val missingFree: Double,
            val meetsMinOrder: Boolean,
            val individualTripUsd: Double
        )

        val rawStops = grouped.mapNotNull { (supId, supLines) ->
            val supplier = suppliersById[supId] ?: return@mapNotNull null
            val subtotal = supLines.sumOf { it.lineSubtotalUsd }
            val iva = supLines.sumOf { it.lineIvaUsd }
            val withholding = if (company?.withholdingAgent == true) {
                iva * (company.withholdingPercent / 100.0)
            } else 0.0

            val mode = supplier.logisticsEnum()
            val meetsMin = supplier.minOrderUsd <= 0.0 || subtotal >= supplier.minOrderUsd - 0.01
            val meetsFree = mode == LogisticsMode.DELIVERY_GRATIS && meetsMin
            val missingFree = if (mode == LogisticsMode.DELIVERY_GRATIS && !meetsFree) {
                (supplier.minOrderUsd - subtotal).coerceAtLeast(0.0)
            } else 0.0

            RawStop(
                supplier = supplier,
                supLines = supLines,
                subtotal = subtotal,
                iva = iva,
                withholding = withholding,
                meetsFree = meetsFree,
                missingFree = missingFree,
                meetsMinOrder = meetsMin,
                individualTripUsd = supplier.fixedFreightUsd.coerceAtLeast(0.0)
            )
        }

        // Consolidate vial-corridor pickup trips (Archivo 2: anchor pays full round-trip, extra stops in same corridor pay min(trip, $1.88))
        val pickupStops = rawStops.filter { !it.meetsFree && it.individualTripUsd > 0.0 }
        val consolidatedCostBySupId = mutableMapOf<String, Double>()
        pickupStops
            .groupBy { stop ->
                val clean = stop.supplier.corridor.trim().uppercase(Locale.ROOT)
                if (clean.isBlank()) "SOLO_${stop.supplier.id}" else clean
            }
            .values
            .forEach { corridorGroup ->
                val sorted = corridorGroup.sortedByDescending { it.individualTripUsd }
                sorted.forEachIndexed { idx, stop ->
                    consolidatedCostBySupId[stop.supplier.id] = if (idx == 0) {
                        stop.individualTripUsd
                    } else {
                        minOf(stop.individualTripUsd, extraStopUsd)
                    }
                }
            }

        return rawStops.map { stop ->
            val freight = when {
                stop.meetsFree -> 0.0
                else -> consolidatedCostBySupId[stop.supplier.id] ?: stop.individualTripUsd
            }
            val savings = (stop.individualTripUsd - freight).coerceAtLeast(0.0)
            val netPayable = (stop.subtotal + stop.iva - stop.withholding + freight).coerceAtLeast(0.0)

            SupplierCorridorPlan(
                supplier = stop.supplier,
                lines = stop.supLines,
                subtotalUsd = stop.subtotal,
                ivaUsd = stop.iva,
                withholdingUsd = stop.withholding,
                freightUsd = freight,
                meetsFreeDelivery = stop.meetsFree,
                missingForFreeDeliveryUsd = stop.missingFree,
                netPayableUsd = netPayable,
                individualTripUsd = stop.individualTripUsd,
                logisticsSavingsUsd = savings,
                meetsMinOrder = stop.meetsMinOrder
            )
        }.sortedByDescending { it.subtotalUsd }
    }

    fun setQuoteBatchTitle(title: String) {
        _quoteBatchTitle.value = title
    }

    fun setQuoteBatchMode(mode: QuoteBatchMode) {
        _quoteBatchMode.value = mode
    }

    fun setQuoteRespectMinOrder(respect: Boolean, snapshot: ErpWorkspaceSnapshot) {
        _quoteRespectMinOrder.value = respect
        if (_quoteDraftLines.value.isNotEmpty()) {
            optimizeDraftLinesInternal(snapshot, overwriteManual = false)
        }
    }

    fun setQuoteProximityWeight(weight: Double, snapshot: ErpWorkspaceSnapshot) {
        _quoteProximityWeight.value = weight.coerceIn(0.0, 0.25)
        if (_quoteDraftLines.value.isNotEmpty()) {
            optimizeDraftLinesInternal(snapshot, overwriteManual = false)
        }
    }

    private fun buildOptimizedDraftLine(
        product: Product,
        quantity: Double,
        observation: String,
        offers: List<SupplierPriceEntry>,
        suppliersById: Map<String, Supplier>,
        defaultSupplierId: String,
        proximityWeight: Double
    ): QuoteDraftLine {
        val avgBase = if (offers.isNotEmpty()) {
            offers.map { it.netBasePriceUsd(product.ivaPercent) }.average()
        } else 0.0

        val bestOffer = offers.minByOrNull { offer ->
            val pack = offer.parsedPackUnits()
            val realQty = if (pack > 1.0) ceil(quantity / pack).coerceAtLeast(1.0) * pack else quantity
            val lineTotalWithIva = realQty * offer.grossPriceUsd(product.ivaPercent)
            val dist = suppliersById[offer.supplierId]?.distanceKm ?: 10.0
            lineTotalWithIva * (1.0 + proximityWeight * (dist / 20.0))
        }

        val supId = bestOffer?.supplierId ?: defaultSupplierId
        val unitBase = bestOffer?.netBasePriceUsd(product.ivaPercent) ?: product.averageCostUsd
        val pres = bestOffer?.presentation?.ifBlank { product.uom } ?: product.uom
        val pack = bestOffer?.parsedPackUnits() ?: 1.0

        return QuoteDraftLine(
            product = product,
            quantity = quantity,
            selectedSupplierId = supId,
            unitBasePriceUsd = unitBase,
            isManualSelection = false,
            observation = observation,
            presentation = pres,
            packUnits = pack,
            marketAvgUnitBaseUsd = avgBase
        )
    }

    private fun applyMinOrderStage2(
        lines: List<QuoteDraftLine>,
        pricesBySku: Map<String, List<SupplierPriceEntry>>,
        suppliersById: Map<String, Supplier>,
        respectMinOrder: Boolean,
        proximityWeight: Double
    ): List<QuoteDraftLine> {
        if (!respectMinOrder || lines.isEmpty()) return lines
        val working = lines.toMutableList()
        // Identify suppliers that fail minimum order amount
        val totalsBySup = working.groupBy { it.selectedSupplierId }
            .mapValues { (_, list) -> list.sumOf { it.lineSubtotalUsd } }
        val underMinSupIds = totalsBySup.filter { (supId, total) ->
            val minUsd = suppliersById[supId]?.minOrderUsd ?: 0.0
            minUsd > 0.0 && total < minUsd - 0.01
        }.keys
        if (underMinSupIds.isEmpty()) return working

        val validSupIds = suppliersById.keys - underMinSupIds
        for (i in working.indices) {
            val line = working[i]
            if (line.isManualSelection || line.selectedSupplierId !in underMinSupIds) continue
            val skuKey = line.product.sku.trim().uppercase(Locale.ROOT)
            val altOffers = pricesBySku[skuKey].orEmpty().filter { it.supplierId in validSupIds }
            val bestAlt = altOffers.minByOrNull { offer ->
                val pack = offer.parsedPackUnits()
                val realQty = if (pack > 1.0) ceil(line.quantity / pack).coerceAtLeast(1.0) * pack else line.quantity
                val lineTotal = realQty * offer.grossPriceUsd(line.product.ivaPercent)
                val dist = suppliersById[offer.supplierId]?.distanceKm ?: 10.0
                lineTotal * (1.0 + proximityWeight * (dist / 20.0))
            }
            if (bestAlt != null) {
                working[i] = line.copy(
                    selectedSupplierId = bestAlt.supplierId,
                    unitBasePriceUsd = bestAlt.netBasePriceUsd(line.product.ivaPercent),
                    presentation = bestAlt.presentation.ifBlank { line.product.uom },
                    packUnits = bestAlt.parsedPackUnits(),
                    isManualSelection = false
                )
            }
        }
        return working
    }

    private fun optimizeDraftLinesInternal(snapshot: ErpWorkspaceSnapshot, overwriteManual: Boolean) {
        val pricesBySku = snapshot.supplierPrices.groupBy { it.productSku.trim().uppercase(Locale.ROOT) }
        val suppliersById = snapshot.suppliers.associateBy { it.id }
        val defaultSupId = snapshot.suppliers.firstOrNull()?.id.orEmpty()
        val weight = _quoteProximityWeight.value

        val stage1 = _quoteDraftLines.value.map { line ->
            val skuKey = line.product.sku.trim().uppercase(Locale.ROOT)
            val offers = pricesBySku[skuKey].orEmpty()
            val avgBase = if (offers.isNotEmpty()) offers.map { it.netBasePriceUsd(line.product.ivaPercent) }.average() else line.marketAvgUnitBaseUsd
            if (!overwriteManual && line.isManualSelection) {
                line.copy(marketAvgUnitBaseUsd = avgBase)
            } else {
                buildOptimizedDraftLine(
                    product = line.product,
                    quantity = line.quantity,
                    observation = line.observation,
                    offers = offers,
                    suppliersById = suppliersById,
                    defaultSupplierId = defaultSupId,
                    proximityWeight = weight
                )
            }
        }
        _quoteDraftLines.value = applyMinOrderStage2(
            lines = stage1,
            pricesBySku = pricesBySku,
            suppliersById = suppliersById,
            respectMinOrder = _quoteRespectMinOrder.value,
            proximityWeight = weight
        )
    }

    fun sendMrpToQuoter(selectedItems: List<Pair<MrpDemandRow, Double>>, snapshot: ErpWorkspaceSnapshot) {
        val valid = selectedItems.filter { it.second > 0.0 }
        if (valid.isEmpty()) {
            _snackbarMessage.value = "Selecciona al menos un ítem con cantidad mayor a 0."
            return
        }
        val pricesBySku = snapshot.supplierPrices.groupBy { it.productSku.trim().uppercase(Locale.ROOT) }
        val suppliersById = snapshot.suppliers.associateBy { it.id }
        val defaultSupplierId = snapshot.suppliers.firstOrNull()?.id.orEmpty()
        val weight = _quoteProximityWeight.value

        val stage1 = valid.map { (row, qty) ->
            val skuKey = row.product.sku.trim().uppercase(Locale.ROOT)
            buildOptimizedDraftLine(
                product = row.product,
                quantity = qty,
                observation = "Proyección MRP",
                offers = pricesBySku[skuKey].orEmpty(),
                suppliersById = suppliersById,
                defaultSupplierId = defaultSupplierId,
                proximityWeight = weight
            )
        }
        _quoteBatchMode.value = QuoteBatchMode.PROYECCION_MRP
        _quoteBatchTitle.value = "Reposición Proyección MRP — ${snapshot.activeCompany?.shortName.orEmpty()}"
        _quoteDraftLines.value = applyMinOrderStage2(stage1, pricesBySku, suppliersById, _quoteRespectMinOrder.value, weight)
        _quoteAiState.value = QuoteAiState.Idle
        _purchasesSubTab.value = 1
        _selectedDestination.value = ErpDestination.PURCHASES
        _snackbarMessage.value = "${stage1.size} ítems enviados al Cotizador con optimización de precio y mínimos."
    }

    fun addProductToQuote(product: Product, quantity: Double, snapshot: ErpWorkspaceSnapshot) {
        addProductsBatchToQuote(listOf(product to quantity), "", snapshot)
    }

    fun addProductsBatchToQuote(
        items: List<Pair<Product, Double>>,
        observation: String = "",
        snapshot: ErpWorkspaceSnapshot
    ) {
        val valid = items.filter { it.second > 0.0 }
        if (valid.isEmpty()) return

        if (_quoteDraftLines.value.isEmpty()) {
            _quoteBatchMode.value = QuoteBatchMode.PUNTUAL
            if (_quoteBatchTitle.value.startsWith("Reposición Proyección")) {
                _quoteBatchTitle.value = "Requerimiento Puntual de Compra"
            }
        }

        val pricesBySku = snapshot.supplierPrices.groupBy { it.productSku.trim().uppercase(Locale.ROOT) }
        val suppliersById = snapshot.suppliers.associateBy { it.id }
        val defaultSupId = snapshot.suppliers.firstOrNull()?.id.orEmpty()
        val weight = _quoteProximityWeight.value

        val current = _quoteDraftLines.value.toMutableList()
        valid.forEach { (product, qty) ->
            val skuKey = product.sku.trim().uppercase(Locale.ROOT)
            val newLine = buildOptimizedDraftLine(
                product = product,
                quantity = qty,
                observation = observation,
                offers = pricesBySku[skuKey].orEmpty(),
                suppliersById = suppliersById,
                defaultSupplierId = defaultSupId,
                proximityWeight = weight
            )
            val idx = current.indexOfFirst { it.product.sku.equals(product.sku, ignoreCase = true) }
            if (idx >= 0) {
                current[idx] = current[idx].copy(quantity = qty)
            } else {
                current.add(newLine)
            }
        }

        _quoteDraftLines.value = applyMinOrderStage2(current, pricesBySku, suppliersById, _quoteRespectMinOrder.value, weight)
        _quoteAiState.value = QuoteAiState.Idle
        _snackbarMessage.value = if (valid.size == 1) {
            "Ítem ${valid.first().first.sku} agregado al lote de cotización."
        } else {
            "${valid.size} ítems agregados al lote de cotización."
        }
    }

    fun loadArchivo2SampleSpotLot(snapshot: ErpWorkspaceSnapshot) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val seedItems = withContext(Dispatchers.IO) {
                    MansercaRealDataLoader.readSpotQuoteLot(applicationContext)
                }
                if (seedItems.isEmpty()) {
                    _snackbarMessage.value = "No se encontró el lote puntual precargado."
                    return@launch
                }
                val companyId = snapshot.activeCompany?.id.orEmpty()
                val companyProductsBySku = snapshot.products.associateBy { it.sku.trim().uppercase(Locale.ROOT) }
                val allProductsBySku = snapshot.allProducts.associateBy { it.sku.trim().uppercase(Locale.ROOT) }
                val pricesBySku = snapshot.supplierPrices.groupBy { it.productSku.trim().uppercase(Locale.ROOT) }
                val suppliersById = snapshot.suppliers.associateBy { it.id }
                val defaultSupId = snapshot.suppliers.firstOrNull()?.id.orEmpty()
                val weight = _quoteProximityWeight.value

                val lines = seedItems.map { item ->
                    val skuKey = item.sku.trim().uppercase(Locale.ROOT)
                    val offers = pricesBySku[skuKey].orEmpty()
                    val product = companyProductsBySku[skuKey]
                        ?: allProductsBySku[skuKey]?.copy(companyId = companyId)
                        ?: Product(
                            id = "spot_$skuKey",
                            companyId = companyId,
                            sku = skuKey,
                            category = "Cotización Puntual",
                            description = offers.firstOrNull()?.productDescription?.ifBlank { "Artículo $skuKey" } ?: "Artículo $skuKey",
                            uom = offers.firstOrNull()?.presentation?.takeWhile { it.isLetter() }?.ifBlank { "UND" } ?: "UND",
                            ivaPercent = 16,
                            averageCostUsd = offers.minOfOrNull { it.netBasePriceUsd(16) } ?: 0.0
                        )
                    buildOptimizedDraftLine(
                        product = product,
                        quantity = item.quantity,
                        observation = item.observation,
                        offers = offers,
                        suppliersById = suppliersById,
                        defaultSupplierId = defaultSupId,
                        proximityWeight = weight
                    )
                }

                _quoteBatchMode.value = QuoteBatchMode.PUNTUAL
                _quoteBatchTitle.value = "Requerimiento Puntual — ${snapshot.activeCompany?.shortName ?: "Compra"}"
                _quoteDraftLines.value = applyMinOrderStage2(lines, pricesBySku, suppliersById, _quoteRespectMinOrder.value, weight)
                _quoteAiState.value = QuoteAiState.Idle
                _snackbarMessage.value = "Lote Puntual cargado con ${lines.size} ítems y matriz real de proveedores."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarMessage.value = e.localizedMessage ?: "Error cargando el lote puntual."
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun importSpotQuoteBatchFromUri(context: Context, uri: Uri, snapshot: ErpWorkspaceSnapshot) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val (fileName, sheetName, rows) = withContext(Dispatchers.IO) {
                    val sheet = SpreadsheetParser.readFromUri(context, uri)
                    val (chosen, parsed) = SpreadsheetParser.parseSpotRequirementLot(sheet)
                    Triple(sheet.fileName, chosen, parsed)
                }
                if (rows.isEmpty()) {
                    _snackbarMessage.value = "No se detectaron ítems válidos en '$fileName' (requiere columnas Código y Cantidad)."
                    return@launch
                }
                val companyId = snapshot.activeCompany?.id.orEmpty()
                val companyProductsBySku = snapshot.products.associateBy { it.sku.trim().uppercase(Locale.ROOT) }
                val allProductsBySku = snapshot.allProducts.associateBy { it.sku.trim().uppercase(Locale.ROOT) }
                val pricesBySku = snapshot.supplierPrices.groupBy { it.productSku.trim().uppercase(Locale.ROOT) }
                val suppliersById = snapshot.suppliers.associateBy { it.id }
                val defaultSupId = snapshot.suppliers.firstOrNull()?.id.orEmpty()
                val weight = _quoteProximityWeight.value

                val lines = rows.map { row ->
                    val skuKey = row.sku.trim().uppercase(Locale.ROOT)
                    val offers = pricesBySku[skuKey].orEmpty()
                    val product = companyProductsBySku[skuKey]
                        ?: allProductsBySku[skuKey]?.copy(companyId = companyId)
                        ?: Product(
                            id = "spot_$skuKey",
                            companyId = companyId,
                            sku = skuKey,
                            category = "Cotización Puntual",
                            description = row.description.ifBlank {
                                offers.firstOrNull()?.productDescription?.ifBlank { "Artículo $skuKey" } ?: "Artículo $skuKey"
                            },
                            uom = row.uom.ifBlank { "UND" },
                            ivaPercent = 16,
                            averageCostUsd = offers.minOfOrNull { it.netBasePriceUsd(16) } ?: 0.0
                        )
                    buildOptimizedDraftLine(
                        product = product,
                        quantity = row.quantity,
                        observation = row.observation,
                        offers = offers,
                        suppliersById = suppliersById,
                        defaultSupplierId = defaultSupId,
                        proximityWeight = weight
                    )
                }

                _quoteBatchMode.value = QuoteBatchMode.PUNTUAL
                _quoteBatchTitle.value = "Lote ${fileName.substringBeforeLast('.')} ($sheetName)".take(80)
                _quoteDraftLines.value = applyMinOrderStage2(lines, pricesBySku, suppliersById, _quoteRespectMinOrder.value, weight)
                _quoteAiState.value = QuoteAiState.Idle
                _snackbarMessage.value = "Lote importado: ${lines.size} ítems cotizados desde '$fileName'."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarMessage.value = e.localizedMessage ?: "Error leyendo el archivo de lote."
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun updateQuoteLineQty(productSku: String, newQty: Double) {
        if (newQty <= 0.0) return
        _quoteDraftLines.value = _quoteDraftLines.value.map { line ->
            if (line.product.sku.equals(productSku, ignoreCase = true)) line.copy(quantity = newQty) else line
        }
    }

    fun assignQuoteLineSupplier(
        productSku: String,
        supplierId: String,
        unitBasePriceUsd: Double,
        presentation: String = "",
        packUnits: Double = 1.0
    ) {
        _quoteDraftLines.value = _quoteDraftLines.value.map { line ->
            if (line.product.sku.equals(productSku, ignoreCase = true)) {
                line.copy(
                    selectedSupplierId = supplierId,
                    unitBasePriceUsd = unitBasePriceUsd.coerceAtLeast(0.0),
                    presentation = presentation.ifBlank { line.product.uom },
                    packUnits = packUnits.coerceAtLeast(1.0),
                    isManualSelection = true
                )
            } else line
        }
    }

    fun autoAssignLowestPrices(snapshot: ErpWorkspaceSnapshot) {
        optimizeDraftLinesInternal(snapshot, overwriteManual = true)
        val ruleLabel = if (_quoteRespectMinOrder.value) "respetando mínimos" else "modo libre"
        val proxPct = (_quoteProximityWeight.value * 100).toInt()
        _snackbarMessage.value = "Lote re-optimizado automáticamente ($ruleLabel, cercanía $proxPct%)."
    }

    fun removeQuoteLine(productSku: String) {
        _quoteDraftLines.value = _quoteDraftLines.value.filterNot {
            it.product.sku.equals(productSku, ignoreCase = true)
        }
    }

    fun clearQuoteDraft() {
        _quoteDraftLines.value = emptyList()
        _quoteAiState.value = QuoteAiState.Idle
    }

    fun optimizeQuoteWithAi(snapshot: ErpWorkspaceSnapshot) {
        val company = snapshot.activeCompany ?: return
        val lines = _quoteDraftLines.value
        if (lines.isEmpty()) {
            _snackbarMessage.value = "Agrega ítems al cotizador antes de optimizar con IA."
            return
        }
        val plans = computeCorridorPlans(company, lines, snapshot.suppliers)
        viewModelScope.launch {
            _quoteAiState.value = QuoteAiState.Loading
            try {
                val result = aiRepository.optimizeMultiSupplierQuote(
                    company = company,
                    lines = lines,
                    plans = plans,
                    allPrices = snapshot.supplierPrices,
                    suppliers = snapshot.suppliers,
                    bcvRate = snapshot.settings.bcvRate
                )
                _quoteAiState.value = QuoteAiState.Success(result)
            } catch (e: TimeoutCancellationException) {
                Log.e(VM_TAG, "AI quote optimization timed out", e)
                _quoteAiState.value = QuoteAiState.Error("La IA tardó demasiado en analizar el plan de transporte. Intenta de nuevo.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "AI quote optimization failed", e)
                _quoteAiState.value = QuoteAiState.Error(e.localizedMessage ?: "Error optimizando cotización con IA.")
            }
        }
    }

    fun generatePurchaseOrdersFromQuote(
        snapshot: ErpWorkspaceSnapshot,
        titlePrefix: String,
        comparisonNotes: String = "",
        selectedSupplierReason: String = ""
    ) {
        val company = snapshot.activeCompany ?: return
        val lines = _quoteDraftLines.value
        val plans = computeCorridorPlans(company, lines, snapshot.suppliers)
        if (plans.isEmpty()) {
            _snackbarMessage.value = "Asigna al menos un proveedor a los ítems del cotizador."
            return
        }
        val aiSummary = (_quoteAiState.value as? QuoteAiState.Success)?.optimization?.let { opt ->
            buildString {
                appendLine(opt.executiveSummary)
                if (opt.consolidationTips.isNotEmpty()) {
                    append("Recomendaciones: ")
                    append(opt.consolidationTips.joinToString(" • "))
                }
            }.trim()
        }.orEmpty()

        val autoComparison = if (comparisonNotes.isNotBlank()) comparisonNotes else {
            val pricesBySku = snapshot.supplierPrices.groupBy { it.productSku.trim().uppercase(Locale.ROOT) }
            lines.take(8).joinToString(" | ") { line ->
                val offers = pricesBySku[line.product.sku.trim().uppercase(Locale.ROOT)].orEmpty()
                val supNames = offers.sortedBy { it.netBasePriceUsd(line.product.ivaPercent) }.take(3)
                    .joinToString("/") { "${it.supplierName.take(14)} $${String.format(Locale.US, "%.2f", it.netBasePriceUsd(line.product.ivaPercent))}" }
                "${line.product.sku}: ${supNames.ifBlank { "Única oferta" }}"
            }.take(1400)
        }

        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.createPurchaseOrdersFromQuote(
                company = company,
                plans = plans,
                requesterName = currentUserName,
                titlePrefix = titlePrefix,
                aiNotes = aiSummary,
                modeLabel = _quoteBatchMode.value.label,
                comparisonNotes = autoComparison,
                selectedSupplierReason = selectedSupplierReason
            ).onSuccess { codes ->
                _quoteDraftLines.value = emptyList()
                _quoteAiState.value = QuoteAiState.Idle
                _purchasesSubTab.value = 0
                _snackbarMessage.value = "Generadas ${codes.size} Órdenes de Compra (pendientes de aprobación de Gerencia): ${codes.joinToString(", ")}"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "No se pudieron generar las Órdenes de Compra."
            }
            _isBusy.value = false
        }
    }

    // --- KARDEX, DELIVERY NOTES & PURCHASE APPROVALS ---

    fun recordStockAdjustment(
        product: Product,
        movementType: MovementType,
        quantity: Double,
        documentRef: String,
        notes: String
    ) = runAction("Movimiento registrado en Kardex") {
        erpRepository.recordStockAdjustment(product, movementType, quantity, documentRef, notes, currentUserName)
    }

    fun emitDeliveryNote(
        company: Company,
        client: ClientSite?,
        receiverName: String,
        carrierName: String,
        notes: String,
        items: List<Pair<Product, Double>>,
        bcvRate: Double,
        noteType: DeliveryNoteType = DeliveryNoteType.ENTREGA,
        noteScope: DeliveryNoteScope = DeliveryNoteScope.MATERIALES,
        serviceType: ServiceModality = ServiceModality.FIJO,
        specialServiceName: String = "",
        customClientName: String = "",
        returnReason: String = "",
        referenceNoteCode: String = "",
        workerName: String = "",
        workerCedula: String = "",
        specialServiceId: String = "",
        specialServiceCode: String = "",
        linkedSourceNoteId: String = ""
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.emitDeliveryNote(
                company = company,
                client = client,
                receiverName = receiverName,
                carrierName = carrierName,
                dispatcherName = currentUserName,
                notes = notes,
                items = items,
                bcvRate = bcvRate,
                noteType = noteType,
                noteScope = noteScope,
                serviceType = serviceType,
                specialServiceName = specialServiceName,
                customClientName = customClientName,
                returnReason = returnReason,
                referenceNoteCode = referenceNoteCode,
                workerName = workerName,
                workerCedula = workerCedula,
                specialServiceId = specialServiceId,
                specialServiceCode = specialServiceCode,
                linkedSourceNoteId = linkedSourceNoteId
            ).onSuccess { ctrl ->
                _snackbarMessage.value = if (noteType == DeliveryNoteType.RETORNO) {
                    "Nota de Retorno $ctrl registrada y reingresada al Kardex."
                } else {
                    "Nota de Entrega $ctrl emitida y descontada del Kardex."
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "No se pudo emitir la nota."
            }
            _isBusy.value = false
        }
    }

    fun voidDeliveryNote(note: DeliveryNote, reason: String, productsById: Map<String, Product>) {
        if (!_activeRole.value.canVoidNotes) {
            _snackbarMessage.value = "Rol ${_activeRole.value.shortLabel} sin permiso para anular Notas de Entrega. Cambia a Gerencia o Administración."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.voidDeliveryNote(note, reason, productsById, currentUserName)
                .onSuccess {
                    financeAuditRepository.recordAuditEvent(
                        companyId = note.companyId,
                        module = "ALMACEN",
                        action = "ANULACION_NE",
                        documentRef = note.controlNumber,
                        summary = "Nota ${note.controlNumber} (${note.clientName}) anulada y stock reversado. Motivo: $reason",
                        actorName = currentUserName,
                        actorRole = _activeRole.value
                    )
                    _snackbarMessage.value = "Nota ${note.controlNumber} anulada y stock reversado"
                }.onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Error anulando nota de entrega."
                }
            _isBusy.value = false
        }
    }

    fun createPurchaseRequest(
        company: Company,
        title: String,
        supplier: Supplier?,
        urgency: PurchaseUrgency,
        justification: String,
        items: List<Pair<Product, Double>>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.createPurchaseRequest(
                company, title, currentUserName, supplier, urgency, justification, items
            ).onSuccess { code ->
                _snackbarMessage.value = "Solicitud $code creada. Puedes evaluarla con IA."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Error creando solicitud."
            }
            _isBusy.value = false
        }
    }

    fun generateCriticalStockPurchaseRequest(snapshot: ErpWorkspaceSnapshot) {
        val company = snapshot.activeCompany ?: return
        val critical = snapshot.products.filter { it.belowMinimum() }
        if (critical.isEmpty()) {
            _snackbarMessage.value = "No hay productos en stock crítico para esta empresa."
            return
        }
        val items = critical.map { prod ->
            val targetQty = ((prod.minStock * 2.0) - prod.currentStock).coerceAtLeast(1.0)
            prod to targetQty
        }
        val defaultSupplier = snapshot.suppliers.firstOrNull { it.logisticsMode == LogisticsMode.DELIVERY_GRATIS.code }
            ?: snapshot.suppliers.firstOrNull()
        createPurchaseRequest(
            company = company,
            title = "Reposición automática stock crítico (${critical.size} ítems)",
            supplier = defaultSupplier,
            urgency = PurchaseUrgency.CRITICA,
            justification = "Generada automáticamente por alerta de quiebre de stock en ${company.shortName}.",
            items = items
        )
    }

    fun analyzePurchaseWithAi(request: PurchaseRequest, snapshot: ErpWorkspaceSnapshot) {
        val company = snapshot.activeCompany ?: return
        viewModelScope.launch {
            _analyzingRequestId.value = request.id
            try {
                val productsById = snapshot.allProducts.associateBy { it.id }
                val decision = aiRepository.analyzePurchaseRequest(
                    company = company,
                    request = request,
                    suppliers = snapshot.suppliers,
                    productsById = productsById,
                    bcvRate = snapshot.settings.bcvRate
                )
                val matchedSupplier = snapshot.suppliers.firstOrNull {
                    it.name.equals(decision.recommendedSupplierName, ignoreCase = true) ||
                        decision.recommendedSupplierName.contains(it.name, ignoreCase = true)
                }
                val formattedText = buildString {
                    appendLine("Acción IA: ${decision.recommendedAction}")
                    appendLine(decision.executiveSummary)
                    if (decision.logisticsNotes.isNotBlank()) {
                        appendLine("Logística y Fiscal: ${decision.logisticsNotes}")
                    }
                    if (decision.riskAlerts.isNotEmpty()) {
                        append("Alertas: ")
                        append(decision.riskAlerts.joinToString(" • "))
                    }
                }.trim()

                erpRepository.savePurchaseAiAnalysis(
                    requestId = request.id,
                    recommendation = formattedText,
                    recommendedSupplierName = decision.recommendedSupplierName,
                    decisionScore = decision.decisionScore,
                    matchedSupplierId = matchedSupplier?.id ?: request.supplierId,
                    matchedSupplierName = matchedSupplier?.name ?: request.supplierName
                ).onSuccess {
                    _snackbarMessage.value = "Análisis IA completado (Puntaje: ${decision.decisionScore}/100)."
                }.onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo guardar el análisis IA."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(VM_TAG, "AI purchase analysis timed out", e)
                _snackbarMessage.value = "La evaluación IA tardó demasiado. Intenta nuevamente."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "AI purchase analysis failed", e)
                _snackbarMessage.value = e.localizedMessage ?: "Error ejecutando análisis IA."
            } finally {
                _analyzingRequestId.value = null
            }
        }
    }

    fun decidePurchaseRequest(request: PurchaseRequest, approve: Boolean, notes: String) {
        if (_activeRole.value != ErpUserRole.GERENCIA) {
            _snackbarMessage.value = "Solo Gerencia General puede aprobar o rechazar Órdenes de Compra."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.decidePurchaseRequest(request, approve, notes)
                .onSuccess {
                    financeAuditRepository.recordAuditEvent(
                        companyId = request.companyId,
                        module = "COMPRAS",
                        action = if (approve) "APROBACION_OC" else "RECHAZO_OC",
                        documentRef = request.requestCode,
                        summary = "${if (approve) "Aprobada" else "Rechazada"} ${request.requestCode} (${request.supplierName}) por $${String.format(Locale.US, "%.2f", request.totalUsd)}.",
                        actorName = currentUserName,
                        actorRole = _activeRole.value
                    )
                    _snackbarMessage.value = if (approve) "Solicitud ${request.requestCode} aprobada" else "Solicitud ${request.requestCode} rechazada"
                }.onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Error procesando decisión de compra."
                }
            _isBusy.value = false
        }
    }

    fun receivePurchaseRequest(request: PurchaseRequest, productsById: Map<String, Product>) {
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.receivePurchaseRequest(request, productsById, currentUserName)
                .onSuccess {
                    financeAuditRepository.recordAuditEvent(
                        companyId = request.companyId,
                        module = "ALMACEN",
                        action = "RECEPCION_OC",
                        documentRef = request.requestCode,
                        summary = "Recibida mercancía de ${request.requestCode} (${request.supplierName}) e ingresada al Kardex.",
                        actorName = currentUserName,
                        actorRole = _activeRole.value
                    )
                    _snackbarMessage.value = "Compra ${request.requestCode} recibida e ingresada al Kardex"
                }.onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Error recibiendo orden de compra."
                }
            _isBusy.value = false
        }
    }

    fun recordPurchasePaymentAndRefund(
        request: PurchaseRequest,
        paymentMethod: PaymentInstrument?,
        paymentReference: String,
        paymentBank: String,
        paymentDate: String,
        paidAmountUsd: Double,
        refundAmountUsd: Double,
        refundReference: String,
        refundReason: String,
        refundDate: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.recordPurchasePaymentAndRefund(
                request = request,
                paymentMethod = paymentMethod,
                paymentReference = paymentReference,
                paymentBank = paymentBank,
                paymentDate = paymentDate,
                paidAmountUsd = paidAmountUsd,
                refundAmountUsd = refundAmountUsd,
                refundReference = refundReference,
                refundReason = refundReason,
                refundDate = refundDate
            ).onSuccess {
                val summary = buildString {
                    append("Actualizado pago/reintegro en ${request.requestCode}")
                    if (paymentReference.isNotBlank()) {
                        append(" • ${paymentMethod?.label ?: "Pago"} Ref #$paymentReference ($${String.format(Locale.US, "%.2f", paidAmountUsd)})")
                    }
                    if (refundAmountUsd > 0.0) {
                        append(" • Reintegro $${String.format(Locale.US, "%.2f", refundAmountUsd)}")
                    }
                }
                financeAuditRepository.recordAuditEvent(
                    companyId = request.companyId,
                    module = "COMPRAS",
                    action = if (refundAmountUsd > 0.0) "PAGO_REINTEGRO_OC" else "REFERENCIA_PAGO_OC",
                    documentRef = request.requestCode,
                    summary = summary,
                    actorName = currentUserName,
                    actorRole = _activeRole.value
                )
                _snackbarMessage.value = "Referencia de pago y reintegro guardada en ${request.requestCode}."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Error guardando referencia de pago."
            }
            _isBusy.value = false
        }
    }

    fun gerenciaUpdatePurchaseRequest(
        request: PurchaseRequest,
        company: Company,
        title: String,
        supplier: Supplier?,
        urgency: PurchaseUrgency,
        justification: String,
        items: List<com.example.data.model.ErpLineItem>,
        editReason: String
    ) {
        if (_activeRole.value != ErpUserRole.GERENCIA) {
            _snackbarMessage.value = "Solo Gerencia General puede editar Órdenes de Compra ya emitidas o aprobadas."
            return
        }
        val subtotal = items.sumOf { it.quantity * it.unitCostUsd }
        val iva = subtotal * 0.16
        val whPct = if (company.withholdingAgent) company.withholdingPercent else 0
        val withholding = iva * (whPct / 100.0)
        val total = subtotal + iva - withholding
        runAction("Orden ${request.requestCode} editada por Gerencia y registrada en auditoría") {
            erpRepository.gerenciaUpdatePurchaseRequest(
                request = request,
                newTitle = title,
                newSupplierId = supplier?.id ?: request.supplierId,
                newSupplierName = supplier?.name ?: request.supplierName,
                newUrgency = urgency,
                newStatus = request.statusEnum(),
                newJustification = justification,
                newItems = items,
                newSubtotalUsd = subtotal,
                newIvaUsd = iva,
                newWithholdingUsd = withholding,
                newTotalUsd = total,
                auditReason = editReason,
                actorName = currentUserName
            )
        }
    }

    fun gerenciaDeletePurchaseRequest(request: PurchaseRequest, deleteReason: String) {
        if (_activeRole.value != ErpUserRole.GERENCIA) {
            _snackbarMessage.value = "Solo Gerencia General puede eliminar Órdenes de Compra."
            return
        }
        runAction("Orden ${request.requestCode} eliminada por Gerencia y auditada") {
            erpRepository.gerenciaDeletePurchaseRequest(request, deleteReason, currentUserName)
        }
    }

    fun saveSpecialService(
        existingId: String?,
        company: Company,
        serviceCode: String,
        clientName: String,
        siteLocation: String,
        serviceDescription: String,
        scheduledDate: String,
        supervisorName: String,
        estimatedCostUsd: Double,
        billedAmountUsd: Double,
        status: SpecialServiceStatus,
        notes: String,
        existingCount: Int,
        assignedMachineryIds: List<String> = emptyList(),
        assignedMachinerySummary: String = ""
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.saveSpecialService(
                existingId = existingId,
                company = company,
                serviceCode = serviceCode,
                clientName = clientName,
                siteLocation = siteLocation,
                serviceDescription = serviceDescription,
                scheduledDate = scheduledDate,
                supervisorName = supervisorName,
                estimatedCostUsd = estimatedCostUsd,
                billedAmountUsd = billedAmountUsd,
                status = status,
                notes = notes,
                existingCount = existingCount,
                assignedMachineryIds = assignedMachineryIds,
                assignedMachinerySummary = assignedMachinerySummary
            ).onSuccess { code ->
                _snackbarMessage.value = if (existingId == null) {
                    "Servicio Especial $code registrado."
                } else {
                    "Servicio Especial $code actualizado."
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Error guardando servicio especial."
            }
            _isBusy.value = false
        }
    }

    fun updateSpecialServiceStatus(serviceId: String, newStatus: SpecialServiceStatus, notes: String? = null) =
        runAction("Servicio Especial marcado como ${newStatus.label}") {
            erpRepository.updateSpecialServiceStatus(serviceId, newStatus, notes)
        }

    fun deleteSpecialService(serviceId: String) = runAction("Servicio Especial eliminado") {
        erpRepository.deleteSpecialService(serviceId)
    }

    fun selectExecutiveAiMode(mode: ExecutiveAiMode) {
        _executiveAiMode.value = mode
    }

    fun selectExecutiveEnergyLevel(level: UserEnergyLevel) {
        _executiveEnergyLevel.value = level
    }

    fun attachAiDocumentFromUri(uri: Uri) {
        viewModelScope.launch {
            _isBusy.value = true
            AiDocumentReader.readFromUri(applicationContext, uri)
                .onSuccess { doc ->
                    _attachedAiDocument.value = doc
                    _snackbarMessage.value = "Documento adjunto listo para auditoría IA: ${doc.fileName}"
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo leer el archivo adjunto."
                }
            _isBusy.value = false
        }
    }

    fun clearAttachedAiDocument() {
        _attachedAiDocument.value = null
    }

    fun cancelExecutiveAiBriefing() {
        executiveAiJob?.cancel()
        executiveAiJob = null
        if (_executiveAiState.value is AiPanelState.Loading || _executiveAiState.value is AiPanelState.Streaming) {
            _executiveAiState.value = AiPanelState.Idle
        }
    }

    fun requestExecutiveAiBriefing(
        snapshot: ErpWorkspaceSnapshot,
        customQuestion: String = ""
    ) {
        val company = snapshot.activeCompany ?: return
        executiveAiJob?.cancel()
        executiveAiJob = viewModelScope.launch {
            _executiveAiState.value = AiPanelState.Loading
            try {
                val pending = snapshot.purchaseRequests.filter { it.status == PurchaseStatus.PENDIENTE.code }
                val finalText = aiRepository.streamExecutiveBriefing(
                    company = company,
                    products = snapshot.products,
                    pendingRequests = pending,
                    suppliers = snapshot.suppliers,
                    vendorInvoices = snapshot.vendorInvoices,
                    workers = snapshot.workers,
                    machineryAssets = snapshot.machineryAssets,
                    maintenanceTasks = snapshot.maintenanceTasks,
                    specialServices = snapshot.specialServices,
                    salesOpportunities = snapshot.salesOpportunities,
                    bcvRate = snapshot.settings.bcvRate,
                    mode = _executiveAiMode.value,
                    energyLevel = _executiveEnergyLevel.value,
                    customQuestion = customQuestion,
                    attachedDocument = _attachedAiDocument.value
                ) { partial ->
                    _executiveAiState.value = AiPanelState.Streaming(partial)
                }
                _executiveAiState.value = if (finalText.isNotBlank()) {
                    AiPanelState.Success(finalText)
                } else {
                    AiPanelState.Error("La IA devolvió una respuesta vacía.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(VM_TAG, "Executive AI briefing timed out", e)
                _executiveAiState.value = AiPanelState.Error("Tiempo de espera agotado al consultar la IA. Pulsa Reintentar.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Executive AI briefing failed", e)
                _executiveAiState.value = AiPanelState.Error(e.localizedMessage ?: "Error al consultar el Asesor IA.")
            }
        }
    }

    fun dismissTutorial(markCompleted: Boolean = true) {
        _showTutorialOverlay.value = false
        _openTourDirectory.value = false
        if (markCompleted) {
            viewModelScope.launch(Dispatchers.IO) {
                rolePrefs.edit().putBoolean("tutorial_completed_v4", true).apply()
            }
        }
    }

    fun reopenTutorial(openDirectory: Boolean = true) {
        _openTourDirectory.value = openDirectory
        _showTutorialOverlay.value = true
    }

    fun markTourModuleCompleted(destination: ErpDestination) {
        val updated = _completedTourModules.value + destination
        _completedTourModules.value = updated
        viewModelScope.launch(Dispatchers.IO) {
            rolePrefs.edit()
                .putString("tutorial_modules_done_v4", updated.joinToString(",") { it.name })
                .apply()
        }
    }

    // --- PHASE 3: EPP & UNIFORMS ACTIONS ---

    fun saveWorker(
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
        bootSize: String
    ) = runAction(if (existingId == null) "Trabajador registrado" else "Ficha del trabajador actualizada") {
        eppMachineryRepository.saveWorker(
            existingId, companyId, companyName, cedula, fullName, role,
            workCenter, status, hireDate, exitDate, shirtSize, pantsSize, bootSize
        )
    }

    fun deleteWorker(workerId: String) = runAction("Trabajador eliminado del listado") {
        eppMachineryRepository.deleteWorker(workerId)
    }

    fun recordEppMovement(
        companyId: String,
        recordType: EppRecordType,
        worker: Worker,
        linkedProduct: Product?,
        itemCode: String,
        itemDescription: String,
        size: String,
        quantity: Double,
        reason: String,
        notes: String,
        existingRecordCount: Int
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            eppMachineryRepository.recordEppMovement(
                companyId = companyId,
                recordType = recordType,
                worker = worker,
                linkedProduct = linkedProduct,
                itemCode = itemCode,
                itemDescription = itemDescription,
                size = size,
                quantity = quantity,
                reason = reason,
                notes = notes,
                deliveredBy = currentUserName,
                existingRecordCount = existingRecordCount
            ).onSuccess { ctrl ->
                val stockInfo = if (linkedProduct != null) " y sincronizado con Kardex" else ""
                _snackbarMessage.value = "${recordType.label} $ctrl registrada$stockInfo."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Error registrando movimiento EPP."
            }
            _isBusy.value = false
        }
    }

    fun computeNextEppControlNumber(snapshot: ErpWorkspaceSnapshot): Int {
        val baseNext = if (snapshot.settings.dataVersion.startsWith("archivo", ignoreCase = true)) {
            _eppCatalogs.value.nextControlNumber
        } else {
            1
        }
        val maxLive = eppRecordsFlow.value.maxOfOrNull { it.controlNumber.trim().toIntOrNull() ?: 0 } ?: 0
        val maxVisible = snapshot.eppRecords.maxOfOrNull { it.controlNumber.trim().toIntOrNull() ?: 0 } ?: 0
        return maxOf(baseNext, maxLive + 1, maxVisible + 1)
    }

    fun recordEppBatchNote(
        companyId: String,
        recordType: EppRecordType,
        worker: Worker,
        lines: List<EppBatchLineInput>,
        notes: String,
        controlNumber: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            eppMachineryRepository.recordEppBatchNote(
                companyId = companyId,
                recordType = recordType,
                worker = worker,
                lines = lines,
                notes = notes,
                deliveredBy = currentUserName,
                controlNumber = controlNumber
            ).onSuccess { (ctrl, created) ->
                val linkedCount = lines.count { it.linkedProduct != null }
                val kardexTag = if (linkedCount > 0) " ($linkedCount enlazado(s) a Kardex)" else ""
                _snackbarMessage.value =
                    "${if (recordType == EppRecordType.ENTREGA) "Nota de Entrega" else "Retorno"} N° $ctrl registrada (${created.size} ítems)$kardexTag."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Error registrando nota EPP."
            }
            _isBusy.value = false
        }
    }

    fun importWorkersBatch(
        companyId: String,
        rows: List<ParsedWorkerRow>,
        replaceExisting: Boolean,
        existingWorkers: List<Worker>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            eppMachineryRepository.importWorkersBatch(companyId, rows, replaceExisting, existingWorkers)
                .onSuccess { (created, updated) ->
                    _snackbarMessage.value = "Personal EPP importado: $created nuevos, $updated actualizados."
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Error importando trabajadores."
                }
            _isBusy.value = false
        }
    }

    // --- PHASE 4: MACHINERY, TR/RT TRANSFERS & MAINTENANCE ACTIONS ---

    fun saveMachineryAsset(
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
    ) = runAction(if (existingId == null) "Equipo registrado en inventario" else "Equipo actualizado") {
        eppMachineryRepository.saveMachineryAsset(
            existingId, companyId, code, previousCode, category,
            description, model, quantity, currentLocation, status, observations
        )
    }

    fun deleteMachineryAsset(assetId: String) = runAction("Equipo eliminado del inventario") {
        eppMachineryRepository.deleteMachineryAsset(assetId)
    }

    fun recordMachineryMovement(
        companyId: String,
        asset: MachineryAsset,
        movementType: MachineryMoveType,
        destinationLocation: String,
        resultingStatus: MachineryStatus,
        transportName: String,
        receiverName: String,
        reason: String,
        notes: String,
        existingMoveCount: Int
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            eppMachineryRepository.recordMachineryMovement(
                companyId = companyId,
                asset = asset,
                movementType = movementType,
                destinationLocation = destinationLocation,
                resultingStatus = resultingStatus,
                transportName = transportName,
                receiverName = receiverName,
                dispatcherName = currentUserName,
                reason = reason,
                notes = notes,
                existingMoveCount = existingMoveCount
            ).onSuccess { ctrl ->
                _snackbarMessage.value = "Nota $ctrl registrada. Ubicación actualizada a $destinationLocation."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Error registrando movimiento de equipo."
            }
            _isBusy.value = false
        }
    }

    fun saveMaintenanceTask(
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
    ) = runAction(if (existingId == null) "Visita de mantenimiento programada" else "Mantenimiento actualizado") {
        eppMachineryRepository.saveMaintenanceTask(
            existingId, companyId, asset, assetCode, assetDescription,
            location, technicianName, frequency, shift, scheduledDate, status, notes
        )
    }

    fun updateMaintenanceStatus(
        taskId: String,
        newStatus: MaintenanceStatus,
        notes: String,
        newDate: String? = null
    ) = runAction("Mantenimiento marcado como ${newStatus.label}") {
        eppMachineryRepository.updateMaintenanceStatus(taskId, newStatus, notes, newDate)
    }

    fun deleteMaintenanceTask(taskId: String) = runAction("Visita eliminada del cronograma") {
        eppMachineryRepository.deleteMaintenanceTask(taskId)
    }

    fun updateServiceScheduleConfig(updated: MachineryServiceConfig) {
        val current = _machineryCatalog.value
        val exists = current.serviceConfigs.any { it.location.equals(updated.location, ignoreCase = true) }
        val nextList = if (exists) {
            current.serviceConfigs.map {
                if (it.location.equals(updated.location, ignoreCase = true)) updated else it
            }
        } else {
            current.serviceConfigs + updated
        }
        _machineryCatalog.value = current.copy(serviceConfigs = nextList)
        _snackbarMessage.value = "Configuración actualizada para ${updated.location}."
    }

    fun generateMonthlyMaintenanceSchedule(
        companyId: String,
        yearMonth: String,
        assets: List<MachineryAsset>,
        existingTasks: List<MaintenanceTask>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val configs = _machineryCatalog.value.serviceConfigs.filter { it.included }
            val technicians = machineryTechniciansFlow.value.filter { it.companyId == companyId && it.active }
            val defaultTech = technicians.firstOrNull()?.fullName
                ?: _machineryCatalog.value.technicians.firstOrNull()
                ?: "MISAEL VELÁSQUEZ"
            val existingKeys = existingTasks
                .filter { it.scheduledDate.startsWith(yearMonth) }
                .map { "${it.assetCode.uppercase()}|${it.scheduledDate}" }
                .toMutableSet()

            fun resolveAllowedDate(rawDay: Int, techName: String): String {
                val parts = yearMonth.split("-")
                val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
                val monthIdx = ((parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1).coerceIn(0, 11)
                val cal = java.util.Calendar.getInstance().apply {
                    set(java.util.Calendar.YEAR, year)
                    set(java.util.Calendar.MONTH, monthIdx)
                    set(java.util.Calendar.DAY_OF_MONTH, 1)
                }
                val maxDay = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
                val desired = rawDay.coerceIn(1, maxDay)
                val techObj = technicians.firstOrNull { it.fullName.equals(techName.trim(), ignoreCase = true) }

                fun isAllowedDay(day: Int): Boolean {
                    cal.set(java.util.Calendar.DAY_OF_MONTH, day)
                    val dow = cal.get(java.util.Calendar.DAY_OF_WEEK)
                    return if (techObj != null) {
                        techObj.allowsCalendarDayOfWeek(dow)
                    } else {
                        dow != java.util.Calendar.SATURDAY && dow != java.util.Calendar.SUNDAY
                    }
                }

                if (isAllowedDay(desired)) {
                    return "$yearMonth-${desired.toString().padStart(2, '0')}"
                }
                for (offset in 1..maxDay) {
                    val fwd = desired + offset
                    if (fwd <= maxDay && isAllowedDay(fwd)) {
                        return "$yearMonth-${fwd.toString().padStart(2, '0')}"
                    }
                    val back = desired - offset
                    if (back >= 1 && isAllowedDay(back)) {
                        return "$yearMonth-${back.toString().padStart(2, '0')}"
                    }
                }
                return "$yearMonth-${desired.toString().padStart(2, '0')}"
            }

            var createdCount = 0
            for (cfg in configs) {
                val locAssets = assets.filter {
                    it.currentLocation.equals(cfg.location, ignoreCase = true) &&
                        it.statusEnum() == MachineryStatus.OPERATIVA
                }
                val freq = MaintenanceFrequency.fromCode(cfg.frequency)
                val tech1 = cfg.techV1.ifBlank { defaultTech }
                val shift1 = MaintenanceShift.fromCode(cfg.shiftV1)
                val day1 = cfg.dayV1.coerceIn(1, 28)
                val date1 = resolveAllowedDate(day1, tech1)

                for (asset in locAssets) {
                    val key1 = "${asset.code.uppercase()}|$date1"
                    if (existingKeys.add(key1)) {
                        val res = eppMachineryRepository.saveMaintenanceTask(
                            existingId = null,
                            companyId = companyId,
                            asset = asset,
                            assetCode = asset.code,
                            assetDescription = asset.description,
                            location = asset.currentLocation,
                            technicianName = tech1,
                            frequency = freq,
                            shift = shift1,
                            scheduledDate = date1,
                            status = MaintenanceStatus.PENDIENTE,
                            notes = "[V1] PENDIENTE"
                        )
                        if (res.isSuccess) createdCount++
                    }

                    if (freq == MaintenanceFrequency.QUINCENAL) {
                        val tech2 = cfg.techV2.ifBlank { tech1 }
                        val shift2 = MaintenanceShift.fromCode(cfg.shiftV2.ifBlank { cfg.shiftV1 })
                        val rawDay2 = if (cfg.dayV2 in 1..28) cfg.dayV2 else (day1 + 14).coerceAtMost(28)
                        val date2 = resolveAllowedDate(rawDay2, tech2)
                        val key2 = "${asset.code.uppercase()}|$date2"
                        if (existingKeys.add(key2)) {
                            val res = eppMachineryRepository.saveMaintenanceTask(
                                existingId = null,
                                companyId = companyId,
                                asset = asset,
                                assetCode = asset.code,
                                assetDescription = asset.description,
                                location = asset.currentLocation,
                                technicianName = tech2,
                                frequency = freq,
                                shift = shift2,
                                scheduledDate = date2,
                                status = MaintenanceStatus.PENDIENTE,
                                notes = "[V2] PENDIENTE"
                            )
                            if (res.isSuccess) createdCount++
                        }
                    }
                }
            }
            _snackbarMessage.value = if (createdCount > 0) {
                "Cronograma $yearMonth generado respetando días disponibles de técnicos (sin fines de semana no autorizados): $createdCount visitas."
            } else {
                "Todas las visitas de $yearMonth ya están programadas para los servicios activos."
            }
            _isBusy.value = false
        }
    }

    fun importMachineryBatch(
        companyId: String,
        rows: List<ParsedMachineryRow>,
        replaceExisting: Boolean,
        existingAssets: List<MachineryAsset>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            eppMachineryRepository.importMachineryBatch(companyId, rows, replaceExisting, existingAssets)
                .onSuccess { (created, updated) ->
                    _snackbarMessage.value = "Inventario de maquinarias sincronizado: $created nuevos, $updated actualizados."
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Error importando maquinarias."
                }
            _isBusy.value = false
        }
    }

    // --- PHASE 5: VENDOR INVOICES (CxP), SENIAT WITHHOLDINGS & AUDIT ---

    fun createVendorInvoice(
        company: Company,
        purchaseRequestId: String,
        purchaseRequestCode: String,
        supplierId: String,
        supplierName: String,
        supplierRif: String,
        invoiceNumber: String,
        controlNumber: String,
        issueDate: String,
        dueDate: String,
        subtotalUsd: Double,
        applyIva: Boolean,
        withholdingPercentOverride: Int?,
        bcvRate: Double,
        notes: String,
        existingInvoiceCount: Int,
        editableLineItems: List<ErpLineItem> = emptyList(),
        products: List<Product> = emptyList(),
        existingPrices: List<SupplierPriceEntry> = emptyList()
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            financeAuditRepository.createVendorInvoice(
                company = company,
                purchaseRequestId = purchaseRequestId,
                purchaseRequestCode = purchaseRequestCode,
                supplierId = supplierId,
                supplierName = supplierName,
                supplierRif = supplierRif,
                invoiceNumber = invoiceNumber,
                controlNumber = controlNumber,
                issueDate = issueDate,
                dueDate = dueDate,
                subtotalUsd = subtotalUsd,
                applyIva = applyIva,
                withholdingPercentOverride = withholdingPercentOverride,
                bcvRate = bcvRate,
                notes = notes,
                existingInvoiceCount = existingInvoiceCount,
                actorName = currentUserName,
                actorRole = _activeRole.value,
                editableLineItems = editableLineItems
            ).onSuccess { refCode ->
                var costMsg = ""
                if (editableLineItems.isNotEmpty() && products.isNotEmpty()) {
                    erpRepository.syncProductCostsFromInvoice(
                        companyId = company.id,
                        supplierId = supplierId,
                        supplierName = supplierName,
                        editedLines = editableLineItems,
                        products = products,
                        existingPrices = existingPrices
                    ).onSuccess { updatedCount ->
                        if (updatedCount > 0) {
                            costMsg = " • Precios actualizados en $updatedCount producto(s)"
                        }
                    }
                }
                _snackbarMessage.value = "Factura registrada y enviada a Administración. Ref: $refCode$costMsg"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Error registrando factura en CxP."
            }
            _isBusy.value = false
        }
    }

    fun submitInvoicePaymentRequest(
        invoice: VendorInvoice,
        paymentBsAmount: Double,
        notes: String
    ) = runAction("Solicitud de pago enviada a Gerencia") {
        financeAuditRepository.submitPaymentRequestToAdmin(
            invoice = invoice,
            paymentBsAmount = paymentBsAmount,
            notes = notes,
            actorName = currentUserName,
            actorRole = _activeRole.value
        )
    }

    fun registerInvoicePayment(
        invoice: VendorInvoice,
        amountUsd: Double,
        paymentMethod: String,
        reference: String,
        notes: String,
        paymentProofRef: String = reference,
        paymentBsAmount: Double = amountUsd * invoice.bcvRate
    ) {
        if (!_activeRole.value.canPayInvoices) {
            _snackbarMessage.value = "Rol ${_activeRole.value.shortLabel} sin permiso de tesorería. Cambia a Gerencia o Administración."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            financeAuditRepository.registerInvoicePayment(
                invoice = invoice,
                amountUsd = amountUsd,
                paymentMethod = paymentMethod,
                reference = reference,
                notes = notes,
                actorName = currentUserName,
                actorRole = _activeRole.value,
                paymentProofRef = paymentProofRef,
                paymentBsAmount = paymentBsAmount
            ).onSuccess { newStatus ->
                _snackbarMessage.value = if (newStatus == InvoiceStatus.PAGADA) {
                    "Factura ${invoice.invoiceNumber} pagada con comprobante cargado. Administración ya puede emitir retención/correo."
                } else {
                    "Abono registrado en ${invoice.invoiceNumber} (ABONADA)."
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Error registrando pago de factura."
            }
            _isBusy.value = false
        }
    }

    fun markInvoiceRetencionSent(
        invoice: VendorInvoice,
        voucherNo: String,
        sentToEmails: List<String>
    ) = runAction("Retención y notificación registradas en historial") {
        financeAuditRepository.markRetencionAndEmailSent(
            invoice = invoice,
            voucherNo = voucherNo,
            sentToEmails = sentToEmails,
            actorName = currentUserName,
            actorRole = _activeRole.value
        )
    }

    fun registerInvoiceRefund(
        invoice: VendorInvoice,
        refundUsd: Double,
        refundRef: String,
        refundReason: String
    ) {
        if (!_activeRole.value.canPayInvoices) {
            _snackbarMessage.value = "Rol ${_activeRole.value.shortLabel} sin permiso de tesorería. Cambia a Gerencia o Administración."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            financeAuditRepository.registerInvoiceRefund(
                invoice = invoice,
                refundUsd = refundUsd,
                refundRef = refundRef,
                refundReason = refundReason,
                actorName = currentUserName,
                actorRole = _activeRole.value
            ).onSuccess { totalRefund ->
                _snackbarMessage.value = "Reintegro registrado en ${invoice.invoiceNumber} (Total reintegrado: $${String.format(Locale.US, "%.2f", totalRefund)})."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Error registrando reintegro."
            }
            _isBusy.value = false
        }
    }

    fun deleteVendorInvoice(invoice: VendorInvoice) = runAction("Factura eliminada de CxP") {
        financeAuditRepository.deleteVendorInvoice(invoice)
    }

    // --- PROJECTS, MULTI-USER WORKSPACES & REAL DATA LOADER ---

    fun openProject(workspace: SharedWorkspace) {
        viewModelScope.launch {
            _isBusy.value = true
            _streamError.value = null
            _executiveAiState.value = AiPanelState.Idle
            _quoteDraftLines.value = emptyList()
            _quoteAiState.value = QuoteAiState.Idle
            _selectedDestination.value = ErpDestination.DASHBOARD

            val isManserca = workspace.name.trim().equals("MANSERCA", ignoreCase = true)
            val isOwner = workspace.isOwner(currentUserId)
            val currentVersion = erpRepository.getWorkspaceDataVersion(workspace.id)

            if (isManserca && isOwner && isMansercaPrivateOwner && currentVersion != MansercaRealDataLoader.ARCHIVO1_DATA_VERSION) {
                _projectSyncStatus.value = "Sincronizando catálogos, flota y cronogramas del espacio corporativo..."
                val loadRes = erpRepository.loadMansercaArchivo1IntoWorkspace(
                    context = applicationContext,
                    workspaceId = workspace.id,
                    wipeFirst = true,
                    onStatus = { status -> _projectSyncStatus.value = status }
                )
                _projectSyncStatus.value = null
                loadRes.onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudieron sincronizar los datos del espacio."
                    _isBusy.value = false
                    return@launch
                }
            } else if (isOwner && (currentVersion == null || !erpRepository.hasAnyCompanyInWorkspace(workspace.id))) {
                _projectSyncStatus.value = "Verificando configuración y empresa base del espacio..."
                erpRepository.initializeBlankProjectWorkspace(
                    workspaceId = workspace.id,
                    projectName = workspace.name
                )
                _projectSyncStatus.value = null
            }

            workspaceSession.setActiveWorkspaceId(workspace.id)
            _activeRole.value = workspace.roleForUser(currentUserId)
            _projectSelectedInSession.value = true
            _isBusy.value = false
        }
    }

    fun returnToProjectSelector() {
        _streamError.value = null
        _executiveAiState.value = AiPanelState.Idle
        _quoteDraftLines.value = emptyList()
        _quoteAiState.value = QuoteAiState.Idle
        _selectedDestination.value = ErpDestination.DASHBOARD
        _projectSelectedInSession.value = false
    }

    fun createBlankProject(
        projectName: String,
        firstCompanyName: String?,
        firstCompanyShortName: String?,
        firstCompanyRif: String?
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val cleanProjectName = projectName.trim()
            _projectSyncStatus.value = "Guardando espacio '$cleanProjectName' en la nube..."
            teamWorkspaceRepository.createSharedWorkspace(cleanProjectName, copyPersonalData = false)
                .onSuccess { wsId ->
                    _projectSyncStatus.value = "Configurando empresa inicial y parámetros del espacio..."
                    erpRepository.initializeBlankProjectWorkspace(
                        workspaceId = wsId,
                        projectName = cleanProjectName,
                        firstCompanyName = firstCompanyName,
                        firstCompanyShortName = firstCompanyShortName,
                        firstCompanyRif = firstCompanyRif
                    ).onSuccess {
                        _streamError.value = null
                        _executiveAiState.value = AiPanelState.Idle
                        _quoteDraftLines.value = emptyList()
                        _selectedDestination.value = ErpDestination.DASHBOARD
                        workspaceSession.setActiveWorkspaceId(wsId)
                        _activeRole.value = ErpUserRole.GERENCIA
                        _projectSelectedInSession.value = true
                        refreshProjects()
                        _snackbarMessage.value = "Espacio '$cleanProjectName' creado y guardado en la nube."
                    }.onFailure { err ->
                        _snackbarMessage.value = err.localizedMessage ?: "Error inicializando el espacio en la nube."
                    }
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo guardar el espacio. Verifica tu conexión."
                }
            _projectSyncStatus.value = null
            _isBusy.value = false
        }
    }

    fun createOrReloadMansercaProject(
        existingWorkspace: SharedWorkspace?,
        autoOpen: Boolean = true
    ) {
        if (!isMansercaPrivateOwner) {
            _snackbarMessage.value = "Acción reservada para el propietario privado del espacio."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val targetWsId = if (existingWorkspace != null) {
                existingWorkspace.id
            } else {
                _projectSyncStatus.value = "Creando proyecto MANSERCA..."
                val created = teamWorkspaceRepository.createSharedWorkspace("MANSERCA", copyPersonalData = false)
                created.getOrElse { err ->
                    _projectSyncStatus.value = null
                    _isBusy.value = false
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo crear el proyecto MANSERCA."
                    return@launch
                }
            }

            _projectSyncStatus.value = "Sincronizando empresas, inventarios, EPP y flota de maquinarias..."
            erpRepository.loadMansercaArchivo1IntoWorkspace(
                context = applicationContext,
                workspaceId = targetWsId,
                wipeFirst = existingWorkspace != null,
                onStatus = { status -> _projectSyncStatus.value = status }
            ).onSuccess { summary ->
                _snackbarMessage.value =
                    "Espacio sincronizado: ${summary.companiesCount} empresas, ${summary.productsCount} productos, ${summary.workersCount} operarios, ${summary.machineryCount} equipos y ${summary.maintenanceTasksCount} visitas."
                if (autoOpen) {
                    _streamError.value = null
                    _executiveAiState.value = AiPanelState.Idle
                    _quoteDraftLines.value = emptyList()
                    _selectedDestination.value = ErpDestination.DASHBOARD
                    workspaceSession.setActiveWorkspaceId(targetWsId)
                    _activeRole.value = ErpUserRole.GERENCIA
                    _projectSelectedInSession.value = true
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Error sincronizando el espacio corporativo."
            }
            _projectSyncStatus.value = null
            _isBusy.value = false
        }
    }

    fun createSharedWorkspace(name: String, copyPersonalData: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            teamWorkspaceRepository.createSharedWorkspace(name, copyPersonalData)
                .onSuccess { wsId ->
                    _streamError.value = null
                    if (!copyPersonalData) {
                        erpRepository.initializeBlankProjectWorkspace(wsId)
                    }
                    workspaceSession.setActiveWorkspaceId(wsId)
                    _activeRole.value = ErpUserRole.GERENCIA
                    _projectSelectedInSession.value = true
                    _snackbarMessage.value = "Proyecto '$name' activado. Ya puedes crear códigos y QR."
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo crear el proyecto."
                }
            _isBusy.value = false
        }
    }

    fun switchToSharedWorkspace(workspace: SharedWorkspace) {
        openProject(workspace)
    }

    fun switchToPersonalWorkspace() {
        returnToProjectSelector()
    }

    fun createCustomInviteCode(
        workspace: SharedWorkspace,
        rawCode: String,
        role: ErpUserRole,
        label: String,
        maxUses: Int,
        areaPosition: String = ""
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            teamWorkspaceRepository.createCustomInviteCode(workspace, rawCode, role, label, maxUses, areaPosition)
                .onSuccess { normalized ->
                    _snackbarMessage.value = "Código '$normalized' (${role.shortLabel}) creado. ¡Listo para compartir o mostrar QR!"
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo crear el código de acceso."
                }
            _isBusy.value = false
        }
    }

    fun updateInviteCode(
        codeDoc: WorkspaceInviteCode,
        assignedRole: ErpUserRole,
        label: String,
        areaPosition: String,
        maxUses: Int,
        active: Boolean
    ) = runAction("Código ${codeDoc.code} actualizado") {
        teamWorkspaceRepository.updateInviteCode(codeDoc, assignedRole, label, areaPosition, maxUses, active)
    }

    fun toggleInviteCodeActive(codeDoc: WorkspaceInviteCode, active: Boolean) =
        runAction(if (active) "Código ${codeDoc.code} activado" else "Código ${codeDoc.code} desactivado") {
            teamWorkspaceRepository.toggleInviteCodeActive(codeDoc, active)
        }

    fun deleteInviteCode(code: String) = runAction("Código $code eliminado") {
        teamWorkspaceRepository.deleteInviteCode(code)
    }

    fun joinWorkspaceByCode(rawInput: String) {
        viewModelScope.launch {
            _isBusy.value = true
            teamWorkspaceRepository.joinWorkspaceByCode(rawInput)
                .onSuccess { (wsId, wsName) ->
                    _streamError.value = null
                    _selectedDestination.value = ErpDestination.DASHBOARD
                    workspaceSession.setActiveWorkspaceId(wsId)
                    _projectSelectedInSession.value = true
                    _snackbarMessage.value = "Te uniste exitosamente al proyecto '$wsName'."
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo validar el código de acceso."
                }
            _isBusy.value = false
        }
    }

    fun updateTeamMemberRole(workspace: SharedWorkspace, memberUid: String, newRole: ErpUserRole) =
        runAction("Rol actualizado a ${newRole.label}") {
            teamWorkspaceRepository.updateMemberRole(workspace, memberUid, newRole)
        }

    fun removeTeamMember(workspace: SharedWorkspace, memberUid: String) =
        runAction("Miembro removido del espacio compartido") {
            teamWorkspaceRepository.removeMember(workspace, memberUid)
        }

    fun blockTeamMember(workspace: SharedWorkspace, memberUid: String, memberEmail: String) =
        runAction("Usuario removido y bloqueado permanentemente de este proyecto") {
            teamWorkspaceRepository.blockMember(workspace, memberUid, memberEmail)
        }

    fun unblockTeamUser(workspace: SharedWorkspace, targetUid: String?, targetEmail: String?) =
        runAction("Usuario desbloqueado") {
            teamWorkspaceRepository.unblockUser(workspace, targetUid, targetEmail)
        }

    fun updateRolePermissions(workspace: SharedWorkspace, role: ErpUserRole, allowedModuleCodes: List<String>) =
        runAction("Permisos actualizados para el rol ${role.label}") {
            teamWorkspaceRepository.updateRolePermissions(workspace, role, allowedModuleCodes)
        }

    fun setProjectSecurityPin(workspace: SharedWorkspace, newPin: String) =
        runAction("PIN de seguridad guardado para '${workspace.name}'") {
            teamWorkspaceRepository.setProjectSecurityPin(workspace, newPin)
        }

    fun updateWorkspaceMetadata(workspace: SharedWorkspace, newName: String, newDescription: String) =
        runAction("Proyecto '$newName' actualizado") {
            teamWorkspaceRepository.updateWorkspaceMetadata(workspace, newName, newDescription)
        }

    fun deleteProjectWorkspace(workspace: SharedWorkspace) {
        viewModelScope.launch {
            _isBusy.value = true
            teamWorkspaceRepository.deleteWorkspace(workspace)
                .onSuccess {
                    if (activeWorkspaceId.value == workspace.id) {
                        _projectSelectedInSession.value = false
                        workspaceSession.setActiveWorkspaceId(null)
                    }
                    _snackbarMessage.value = "Proyecto '${workspace.name}' eliminado."
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "No se pudo borrar el proyecto."
                }
            _isBusy.value = false
        }
    }

    // --- NEW DEPARTMENTS: HR/PAYROLL, OPERATIONS, SALES, ACCOUNTING ---

    fun savePayrollRecord(
        existingId: String?,
        companyId: String,
        worker: Worker?,
        workerCedula: String,
        workerName: String,
        role: String,
        workCenter: String,
        periodLabel: String,
        baseSalaryUsd: Double,
        bonusesUsd: Double,
        deductionsUsd: Double,
        bcvRate: Double,
        paymentRef: String,
        status: PayrollStatus,
        notes: String,
        cestaticketUsd: Double = 0.0,
        nonSalaryBonusesUsd: Double = 0.0,
        weekendHolidayBonusUsd: Double = 0.0,
        vacationPayUsd: Double = 0.0,
        prestacionesUsd: Double = 0.0,
        liquidationUsd: Double = 0.0,
        settlementReason: PayrollSettlementReason = PayrollSettlementReason.REGULAR,
        weekendDaysWorked: Int = 0,
        holidaysWorked: Int = 0,
        periodMonth: String = ""
    ) = runAction(if (existingId == null) "Recibo de nómina registrado" else "Recibo de nómina actualizado") {
        departmentRepository.savePayrollRecord(
            existingId = existingId,
            companyId = companyId,
            workerId = worker?.id.orEmpty(),
            workerCedula = workerCedula,
            workerName = workerName,
            role = role,
            workCenter = workCenter,
            periodLabel = periodLabel,
            baseSalaryUsd = baseSalaryUsd,
            bonusesUsd = bonusesUsd,
            deductionsUsd = deductionsUsd,
            bcvRate = bcvRate,
            paymentRef = paymentRef,
            status = status,
            notes = notes,
            cestaticketUsd = cestaticketUsd,
            nonSalaryBonusesUsd = nonSalaryBonusesUsd,
            weekendHolidayBonusUsd = weekendHolidayBonusUsd,
            vacationPayUsd = vacationPayUsd,
            prestacionesUsd = prestacionesUsd,
            liquidationUsd = liquidationUsd,
            settlementReason = settlementReason,
            weekendDaysWorked = weekendDaysWorked,
            holidaysWorked = holidaysWorked,
            periodMonth = periodMonth
        )
    }

    fun deletePayrollRecord(id: String) = runAction("Registro de nómina eliminado") {
        departmentRepository.deletePayrollRecord(id)
    }

    fun saveRecruitmentCandidate(
        existingId: String?,
        companyId: String,
        fullName: String,
        cedula: String,
        phone: String,
        email: String,
        targetRole: String,
        targetWorkCenter: String,
        stage: CandidateStage,
        interviewNotes: String,
        salaryExpectationUsd: Double,
        address: String = "",
        decisionReason: String = "",
        interviewDate: String = "",
        technicalTestScore: Int = 0,
        technicalTestNotes: String = "",
        medicalExamStatus: String = "PENDIENTE",
        medicalExamNotes: String = "",
        declaredShirtSize: String = "M",
        declaredPantsSize: String = "32",
        declaredBootSize: String = "40",
        fittedShirtSize: String = "",
        fittedPantsSize: String = "",
        fittedBootSize: String = "",
        uniformCondition: String = "UN24",
        uniformRequestedToWarehouse: Boolean = false
    ) = runAction(if (existingId == null) "Postulante / entrevista archivada" else "Ficha de postulante actualizada") {
        departmentRepository.saveRecruitmentCandidate(
            existingId = existingId,
            companyId = companyId,
            fullName = fullName,
            cedula = cedula,
            phone = phone,
            email = email,
            targetRole = targetRole,
            targetWorkCenter = targetWorkCenter,
            stage = stage,
            interviewNotes = interviewNotes,
            salaryExpectationUsd = salaryExpectationUsd,
            address = address,
            decisionReason = decisionReason,
            interviewDate = interviewDate,
            technicalTestScore = technicalTestScore,
            technicalTestNotes = technicalTestNotes,
            medicalExamStatus = medicalExamStatus,
            medicalExamNotes = medicalExamNotes,
            declaredShirtSize = declaredShirtSize,
            declaredPantsSize = declaredPantsSize,
            declaredBootSize = declaredBootSize,
            fittedShirtSize = fittedShirtSize,
            fittedPantsSize = fittedPantsSize,
            fittedBootSize = fittedBootSize,
            uniformCondition = uniformCondition,
            uniformRequestedToWarehouse = uniformRequestedToWarehouse
        )
    }

    fun requestCandidateUniformToWarehouse(
        candidate: RecruitmentCandidate,
        company: Company,
        snapshot: ErpWorkspaceSnapshot
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val cond = if (candidate.uniformCondition.equals("UM24", true)) "UM24" else "UN24"
            val condDesc = if (cond == "UM24") "Usado / Recuperado" else "Nuevo"
            val shirt = candidate.effectiveShirtSize()
            val pants = candidate.effectivePantsSize()
            val boots = candidate.effectiveBootSize()
            val today = BcvRateService.todayIso()

            // Look for matching uniform products in warehouse
            val matchingProducts = snapshot.products.filter { prod ->
                val hay = "${prod.sku} ${prod.description} ${prod.category}".uppercase(Locale.ROOT)
                hay.contains(cond) || hay.contains("UNIF") || hay.contains("CAMISA") || hay.contains("PANTAL") || hay.contains("BOTA")
            }.take(3)

            val client = snapshot.clients.firstOrNull {
                it.name.equals(candidate.targetWorkCenter, ignoreCase = true)
            } ?: snapshot.clients.firstOrNull()

            var statusDetail = ""
            if (matchingProducts.isNotEmpty() && matchingProducts.all { it.currentStock >= 1.0 }) {
                val res = erpRepository.emitDeliveryNote(
                    company = company,
                    client = client,
                    receiverName = candidate.fullName,
                    carrierName = "Retiro RRHH / Almacén",
                    dispatcherName = currentUserName,
                    notes = "Dotación de ingreso $cond ($condDesc) • Tallas reales: Camisa $shirt, Pantalón $pants, Bota $boots".take(290),
                    items = matchingProducts.map { it to 1.0 },
                    bcvRate = snapshot.settings.bcvRate,
                    noteType = DeliveryNoteType.ENTREGA,
                    noteScope = DeliveryNoteScope.EPP_UNIFORMES,
                    serviceType = ServiceModality.FIJO,
                    workerName = candidate.fullName,
                    workerCedula = candidate.cedula
                )
                res.onSuccess { ne ->
                    statusDetail = "Nota de Entrega $ne generada en Almacén ($cond - $condDesc)."
                    v3OperationsRepository.saveReceptionLog(
                        existingId = null,
                        companyId = company.id,
                        logDate = today,
                        logTime = java.text.SimpleDateFormat("HH:mm", Locale.US).format(java.util.Date()),
                        entryType = ReceptionLogType.PAQUETE,
                        personName = candidate.fullName,
                        organization = candidate.targetWorkCenter.ifBlank { company.shortName },
                        phone = candidate.phone,
                        targetDepartment = "Almacén -> RRHH",
                        subject = "Salida Uniforme $cond ($ne): Camisa $shirt, Pant. $pants, Bota $boots",
                        status = ReceptionStatus.EN_ESPERA,
                        handledBy = currentUserName,
                        notes = "Validar entrega de uniforme $condDesc al nuevo ingreso.",
                        direction = ReceptionLogDirection.SALIDA,
                        linkedModule = "SELECCION_UNIFORMES",
                        documentRef = ne,
                        validated = false
                    )
                }.onFailure { err ->
                    statusDetail = err.localizedMessage ?: "No se pudo emitir nota automática."
                }
            } else {
                val itemsToQuote = listOf(
                    ErpLineItem(
                        productId = "unif_${cond}_1",
                        sku = "$cond-KIT",
                        description = "Kit Uniforme $cond ($condDesc) Camisa $shirt / Pantalón $pants / Bota $boots",
                        uom = "KIT",
                        quantity = 1.0,
                        unitCostUsd = 35.0,
                        rubro = com.example.data.model.ProductRubro.UNIFORMES_EPP.code
                    )
                )
                erpRepository.createSalesRfqPurchaseRequest(
                    company = company,
                    proposalCode = "RRHH-$cond",
                    clientName = "${candidate.fullName} (${candidate.targetWorkCenter.ifBlank { company.shortName }})",
                    requesterName = currentUserName,
                    requestedItems = itemsToQuote,
                    justification = "Solicitud de uniforme $cond ($condDesc) post-prueba física para ${candidate.fullName}"
                ).onSuccess { (_, rfqCode) ->
                    statusDetail = "Sin stock en Almacén: generada solicitud $rfqCode a Compras para uniforme $cond."
                }
            }

            departmentRepository.saveRecruitmentCandidate(
                existingId = candidate.id,
                companyId = company.id,
                fullName = candidate.fullName,
                cedula = candidate.cedula,
                phone = candidate.phone,
                email = candidate.email,
                targetRole = candidate.targetRole,
                targetWorkCenter = candidate.targetWorkCenter,
                stage = candidate.stageEnum(),
                interviewNotes = candidate.interviewNotes,
                salaryExpectationUsd = candidate.salaryExpectationUsd,
                address = candidate.address,
                latitude = candidate.latitude,
                longitude = candidate.longitude,
                decisionReason = candidate.decisionReason,
                interviewDate = candidate.interviewDate,
                technicalTestScore = candidate.technicalTestScore,
                technicalTestNotes = candidate.technicalTestNotes,
                medicalExamStatus = candidate.medicalExamStatus,
                medicalExamNotes = candidate.medicalExamNotes,
                declaredShirtSize = candidate.declaredShirtSize,
                declaredPantsSize = candidate.declaredPantsSize,
                declaredBootSize = candidate.declaredBootSize,
                fittedShirtSize = shirt,
                fittedPantsSize = pants,
                fittedBootSize = boots,
                uniformCondition = cond,
                uniformRequestedToWarehouse = true
            )
            financeAuditRepository.recordAuditEvent(
                companyId = company.id,
                module = "RRHH_SELECCION",
                action = "SOLICITUD_UNIFORME_$cond",
                documentRef = candidate.cedula.ifBlank { candidate.fullName.take(20) },
                summary = "Uniforme $cond ($shirt/$pants/$boots) solicitado a Almacén para ${candidate.fullName}. $statusDetail",
                actorName = currentUserName,
                actorRole = _activeRole.value
            )
            _snackbarMessage.value = statusDetail.ifBlank { "Solicitud de uniforme $cond enviada a Almacén." }
            _isBusy.value = false
        }
    }

    fun hireCandidateToWorker(candidate: RecruitmentCandidate, company: Company) {
        viewModelScope.launch {
            _isBusy.value = true
            val today = BcvRateService.todayIso()
            val workerRes = eppMachineryRepository.saveWorker(
                existingId = null,
                companyId = company.id,
                companyName = company.shortName,
                cedula = candidate.cedula.ifBlank { "V-${System.currentTimeMillis() % 10000000}" },
                fullName = candidate.fullName,
                role = candidate.targetRole.ifBlank { "OPERARIO" },
                workCenter = candidate.targetWorkCenter.ifBlank { company.shortName },
                status = WorkerStatus.ACTIVO,
                hireDate = today,
                exitDate = "",
                shirtSize = candidate.effectiveShirtSize(),
                pantsSize = candidate.effectivePantsSize(),
                bootSize = candidate.effectiveBootSize()
            )
            workerRes.onSuccess {
                departmentRepository.saveRecruitmentCandidate(
                    existingId = candidate.id,
                    companyId = company.id,
                    fullName = candidate.fullName,
                    cedula = candidate.cedula,
                    phone = candidate.phone,
                    email = candidate.email,
                    targetRole = candidate.targetRole,
                    targetWorkCenter = candidate.targetWorkCenter,
                    stage = CandidateStage.CONTRATADO,
                    interviewNotes = candidate.interviewNotes,
                    salaryExpectationUsd = candidate.salaryExpectationUsd,
                    address = candidate.address,
                    latitude = candidate.latitude,
                    longitude = candidate.longitude,
                    decisionReason = candidate.decisionReason.ifBlank { "Aprobado y contratado (${candidate.uniformCondition})" },
                    interviewDate = candidate.interviewDate.ifBlank { today },
                    technicalTestScore = candidate.technicalTestScore,
                    technicalTestNotes = candidate.technicalTestNotes,
                    medicalExamStatus = candidate.medicalExamStatus,
                    medicalExamNotes = candidate.medicalExamNotes,
                    declaredShirtSize = candidate.declaredShirtSize,
                    declaredPantsSize = candidate.declaredPantsSize,
                    declaredBootSize = candidate.declaredBootSize,
                    fittedShirtSize = candidate.fittedShirtSize,
                    fittedPantsSize = candidate.fittedPantsSize,
                    fittedBootSize = candidate.fittedBootSize,
                    uniformCondition = candidate.uniformCondition,
                    uniformRequestedToWarehouse = candidate.uniformRequestedToWarehouse
                )
                _snackbarMessage.value = "${candidate.fullName} contratado con tallas reales (${candidate.effectiveShirtSize()}/${candidate.effectivePantsSize()}/${candidate.effectiveBootSize()}) y agregado al Personal activo."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Error al contratar postulante."
            }
            _isBusy.value = false
        }
    }

    fun deleteRecruitmentCandidate(id: String) = runAction("Postulante eliminado") {
        departmentRepository.deleteRecruitmentCandidate(id)
    }

    fun saveOperationSupervision(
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
    ) = runAction(if (existingId == null) "Reporte de supervisión registrado" else "Reporte de supervisión actualizado") {
        departmentRepository.saveOperationSupervision(
            existingId = existingId,
            companyId = companyId,
            leaderName = leaderName,
            leaderPhone = leaderPhone,
            clientId = clientId,
            clientName = clientName,
            reportDate = reportDate,
            shift = shift,
            assignedOperators = assignedOperators,
            presentOperators = presentOperators,
            serviceStatus = serviceStatus,
            checklistSummary = checklistSummary,
            incidents = incidents,
            actionsTaken = actionsTaken
        )
    }

    fun deleteOperationSupervision(id: String) = runAction("Reporte de supervisión eliminado") {
        departmentRepository.deleteOperationSupervision(id)
    }

    fun saveSalesOpportunity(
        existingId: String?,
        companyId: String,
        proposalCode: String,
        clientName: String,
        contactName: String,
        contactPhone: String,
        opportunityType: SalesOpportunityType,
        stage: SalesStage,
        estimatedAmountUsd: Double,
        monthlyRecurringUsd: Double,
        probabilityPercent: Int,
        expectedCloseDate: String,
        scopeDescription: String,
        notes: String,
        items: List<ErpLineItem> = emptyList(),
        linkedRfqId: String = "",
        linkedRfqCode: String = "",
        billingNotified: Boolean = false,
        warehouseNotified: Boolean = false,
        transportNotified: Boolean = false,
        recruitmentNotified: Boolean = false
    ) = runAction(if (existingId == null) "Oportunidad comercial creada" else "Oportunidad comercial actualizada") {
        departmentRepository.saveSalesOpportunity(
            existingId = existingId,
            companyId = companyId,
            proposalCode = proposalCode,
            clientName = clientName,
            contactName = contactName,
            contactPhone = contactPhone,
            opportunityType = opportunityType,
            stage = stage,
            estimatedAmountUsd = estimatedAmountUsd,
            monthlyRecurringUsd = monthlyRecurringUsd,
            probabilityPercent = probabilityPercent,
            expectedCloseDate = expectedCloseDate,
            scopeDescription = scopeDescription,
            notes = notes,
            items = items,
            linkedRfqId = linkedRfqId,
            linkedRfqCode = linkedRfqCode,
            billingNotified = billingNotified,
            warehouseNotified = warehouseNotified,
            transportNotified = transportNotified,
            recruitmentNotified = recruitmentNotified
        )
    }

    /**
     * Full Post-Win (GANADO) Automation Pipeline:
     * 1. Notifies Administration / Accounting to emit client invoice & verify payment.
     * 2. Splits items: missing/zero-stock -> RFQ to Compras; in-stock -> Warehouse dispatch + Chofer TransportTrip + Reception exit check.
     * 3. For SERVICIO_FIJO -> checks staff availability and opens Recruitment demand in RRHH if needed.
     */
    fun executeOpportunityWonAutomation(
        company: Company,
        opportunity: SalesOpportunity,
        snapshot: ErpWorkspaceSnapshot
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val today = BcvRateService.todayIso()
            val timeStr = java.text.SimpleDateFormat("HH:mm", Locale.US).format(java.util.Date())
            val items = opportunity.parsedItems()
            val productsById = snapshot.products.associateBy { it.id }
            val productsBySku = snapshot.products.associateBy { it.sku.trim().uppercase(Locale.ROOT) }

            val missingOrZero = mutableListOf<ErpLineItem>()
            val readyInStock = mutableListOf<ErpLineItem>()
            items.forEach { line ->
                val prod = productsById[line.productId]
                    ?: productsBySku[line.sku.trim().uppercase(Locale.ROOT)]
                if (prod == null || prod.currentStock <= 0.0 || prod.currentStock < line.quantity) {
                    val missingQty = if (prod == null) line.quantity else (line.quantity - prod.currentStock).coerceAtLeast(1.0)
                    missingOrZero.add(line.copy(quantity = missingQty))
                } else {
                    readyInStock.add(line)
                }
            }

            var rfqId = opportunity.linkedRfqId
            var rfqCode = opportunity.linkedRfqCode
            val triggers = mutableListOf<String>()

            // 1. Admin/Contabilidad: pending billing record
            if (!opportunity.billingNotified) {
                val billAmount = if (opportunity.estimatedAmountUsd > 0.0) opportunity.estimatedAmountUsd else opportunity.monthlyRecurringUsd.coerceAtLeast(1.0)
                departmentRepository.saveAccountingEntry(
                    existingId = null,
                    companyId = company.id,
                    entryDate = today,
                    entryType = AccountingEntryType.INGRESO,
                    category = "Por Facturar — Ventas",
                    concept = "Servicio Ganado ${opportunity.proposalCode}: ${opportunity.clientName} (${opportunity.typeEnum().label})".take(200),
                    documentRef = opportunity.proposalCode,
                    paymentMethod = PaymentInstrument.TRANSFERENCIA,
                    amountUsd = billAmount,
                    bcvRate = snapshot.settings.bcvRate,
                    linkedServiceId = opportunity.id,
                    notes = "Generado automáticamente al ganar propuesta Ventas. Emitir factura y confirmar pago cliente para despacho."
                )
                triggers.add("Admin/Facturación")
            }

            // 2A. Compras RFQ if missing or zero-stock items exist
            if (missingOrZero.isNotEmpty() && rfqCode.isBlank()) {
                erpRepository.createSalesRfqPurchaseRequest(
                    company = company,
                    proposalCode = opportunity.proposalCode,
                    clientName = opportunity.clientName,
                    requesterName = currentUserName,
                    requestedItems = missingOrZero,
                    justification = "Auto-disparo Ventas GANADO (${opportunity.proposalCode}): ${missingOrZero.size} ítem(s) en stock 0 o faltantes para comprar y entregar a Almacén."
                ).onSuccess { (id, code) ->
                    rfqId = id
                    rfqCode = code
                    triggers.add("Compras ($code)")
                }
            }

            // 2B. Transport Trip (Chofer-filtered) & Reception exit alert for dispatch
            if (!opportunity.transportNotified && (readyInStock.isNotEmpty() || items.isNotEmpty())) {
                val choferWorkers = snapshot.allWorkers.filter {
                    it.isActive() && it.role.contains("CHOFER", ignoreCase = true) &&
                        (it.companyId == company.id || snapshot.workerLoans.any { loan ->
                            loan.isCurrentlyActive() && loan.workerId == it.id && loan.borrowingCompanyId == company.id
                        })
                }
                val driverName = choferWorkers.firstOrNull()?.fullName ?: "Chofer por asignar"
                val destClient = snapshot.clients.firstOrNull {
                    it.name.equals(opportunity.clientName, ignoreCase = true)
                }
                v3OperationsRepository.saveTransportTrip(
                    existingId = null,
                    companyId = company.id,
                    tripCode = "DESP-${opportunity.proposalCode.take(12)}",
                    driverName = driverName,
                    vehicleName = "Unidad Corporativa",
                    vehiclePlate = "POR-ASIGNAR",
                    originName = company.warehouseName.ifBlank { "Almacén Principal" },
                    originAddress = company.fiscalAddress,
                    originLat = 10.4806,
                    originLng = -66.9036,
                    destinationName = opportunity.clientName,
                    destinationAddress = destClient?.address.orEmpty(),
                    destinationMapsUrl = destClient?.mapsUrl.orEmpty(),
                    destinationLat = destClient?.latitude ?: 0.0,
                    destinationLng = destClient?.longitude ?: 0.0,
                    purpose = "Despacho Ventas ${opportunity.proposalCode} (${readyInStock.size} listos / ${missingOrZero.size} en compra)",
                    tripDate = today,
                    departureTime = timeStr,
                    arrivalTime = "",
                    returnTime = "",
                    distanceKm = 0.0,
                    estimatedMinutes = 30,
                    status = TransportTripStatus.EN_RUTA,
                    notes = "Ruta generada automáticamente desde Ventas GANADO. Validar salida en Recepción."
                )
                v3OperationsRepository.saveReceptionLog(
                    existingId = null,
                    companyId = company.id,
                    logDate = today,
                    logTime = timeStr,
                    entryType = ReceptionLogType.PAQUETE,
                    personName = driverName,
                    organization = opportunity.clientName,
                    phone = opportunity.contactPhone,
                    targetDepartment = "Almacén -> Transporte",
                    subject = "Salida Despacho ${opportunity.proposalCode} (${items.size} ítems)",
                    status = ReceptionStatus.EN_ESPERA,
                    handledBy = currentUserName,
                    notes = "Validar salida física de equipos/productos hacia ${opportunity.clientName}.",
                    direction = ReceptionLogDirection.SALIDA,
                    linkedModule = "VENTAS_GANADO",
                    documentRef = opportunity.proposalCode,
                    validated = false
                )
                triggers.add("Transporte/Recepción")
            }

            // 3. RRHH Recruitment vacancy alert for SERVICIO_FIJO if staff coverage is needed
            var recNotified = opportunity.recruitmentNotified
            if (!recNotified && opportunity.typeEnum() == SalesOpportunityType.SERVICIO_FIJO) {
                val assignedActive = snapshot.workers.count {
                    it.isActive() && it.workCenter.equals(opportunity.clientName, ignoreCase = true)
                }
                if (assignedActive == 0) {
                    departmentRepository.saveRecruitmentCandidate(
                        existingId = null,
                        companyId = company.id,
                        fullName = "Vacante: ${opportunity.clientName}".take(120),
                        cedula = "VAC-${System.currentTimeMillis() % 100000}",
                        phone = opportunity.contactPhone,
                        email = "",
                        targetRole = "OPERARIO DE LIMPIEZA",
                        targetWorkCenter = opportunity.clientName,
                        stage = CandidateStage.POSTULADO,
                        interviewNotes = "Requerimiento automático desde Ventas (${opportunity.proposalCode}): ${opportunity.scopeDescription.take(300)}",
                        salaryExpectationUsd = 0.0,
                        decisionReason = "Búsqueda abierta por servicio fijo ganado sin operarios asignados",
                        interviewDate = today
                    )
                    recNotified = true
                    triggers.add("RRHH (Búsqueda)")
                }
            }

            departmentRepository.saveSalesOpportunity(
                existingId = opportunity.id,
                companyId = company.id,
                proposalCode = opportunity.proposalCode,
                clientName = opportunity.clientName,
                contactName = opportunity.contactName,
                contactPhone = opportunity.contactPhone,
                opportunityType = opportunity.typeEnum(),
                stage = SalesStage.GANADO,
                estimatedAmountUsd = opportunity.estimatedAmountUsd,
                monthlyRecurringUsd = opportunity.monthlyRecurringUsd,
                probabilityPercent = 100,
                expectedCloseDate = opportunity.expectedCloseDate,
                scopeDescription = opportunity.scopeDescription,
                notes = opportunity.notes,
                items = items,
                linkedRfqId = rfqId,
                linkedRfqCode = rfqCode,
                billingNotified = true,
                warehouseNotified = true,
                transportNotified = true,
                recruitmentNotified = recNotified
            )
            financeAuditRepository.recordAuditEvent(
                companyId = company.id,
                module = "VENTAS",
                action = "CIERRE_GANADO_AUTOMATIZACION",
                documentRef = opportunity.proposalCode,
                summary = "Servicio ${opportunity.proposalCode} ganado. Disparado hacia: ${triggers.joinToString(", ").ifBlank { "Seguimiento completo" }}".take(240),
                actorName = currentUserName,
                actorRole = _activeRole.value
            )
            _snackbarMessage.value = "Servicio ganado automatizado -> ${triggers.joinToString(" • ").ifBlank { "Registro completado" }}"
            _isBusy.value = false
        }
    }

    /**
     * Closed-loop Sales -> Purchases RFQ: sends missing/out-of-stock items directly to Compras
     * as a structured RFQ PurchaseRequest and links the RFQ code back onto the SalesOpportunity.
     */
    fun createSalesRfqToPurchases(
        company: Company,
        opportunity: SalesOpportunity,
        missingItems: List<ErpLineItem>,
        justification: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.createSalesRfqPurchaseRequest(
                company = company,
                proposalCode = opportunity.proposalCode,
                clientName = opportunity.clientName,
                requesterName = currentUserName,
                requestedItems = missingItems,
                justification = justification
            ).onSuccess { (rfqId, rfqCode) ->
                departmentRepository.saveSalesOpportunity(
                    existingId = opportunity.id,
                    companyId = opportunity.companyId,
                    proposalCode = opportunity.proposalCode,
                    clientName = opportunity.clientName,
                    contactName = opportunity.contactName,
                    contactPhone = opportunity.contactPhone,
                    opportunityType = opportunity.typeEnum(),
                    stage = opportunity.stageEnum(),
                    estimatedAmountUsd = opportunity.estimatedAmountUsd,
                    monthlyRecurringUsd = opportunity.monthlyRecurringUsd,
                    probabilityPercent = opportunity.probabilityPercent,
                    expectedCloseDate = opportunity.expectedCloseDate,
                    scopeDescription = opportunity.scopeDescription,
                    notes = opportunity.notes,
                    items = opportunity.parsedItems(),
                    linkedRfqId = rfqId,
                    linkedRfqCode = rfqCode,
                    billingNotified = opportunity.billingNotified,
                    warehouseNotified = opportunity.warehouseNotified,
                    transportNotified = opportunity.transportNotified,
                    recruitmentNotified = opportunity.recruitmentNotified
                )
                financeAuditRepository.recordAuditEvent(
                    companyId = company.id,
                    module = "VENTAS",
                    action = "SOLICITUD_COTIZACION_RFQ",
                    documentRef = rfqCode,
                    summary = "Ventas solicitó a Compras cotizar ${missingItems.size} ítem(s) faltante(s) para ${opportunity.proposalCode}",
                    actorName = currentUserName,
                    actorRole = _activeRole.value
                )
                _snackbarMessage.value = "RFQ $rfqCode enviada a Compras para buscar proveedor y catalogar ítems."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "No se pudo generar la solicitud a Compras."
            }
            _isBusy.value = false
        }
    }

    fun deleteSalesOpportunity(id: String) = runAction("Oportunidad eliminada") {
        departmentRepository.deleteSalesOpportunity(id)
    }

    fun saveAccountingEntry(
        existingId: String?,
        companyId: String,
        entryDate: String,
        entryType: AccountingEntryType,
        category: String,
        concept: String,
        documentRef: String,
        paymentMethod: PaymentInstrument,
        amountUsd: Double,
        bcvRate: Double,
        linkedServiceId: String,
        notes: String
    ) = runAction(if (existingId == null) "Asiento contable registrado" else "Asiento contable actualizado") {
        departmentRepository.saveAccountingEntry(
            existingId = existingId,
            companyId = companyId,
            entryDate = entryDate,
            entryType = entryType,
            category = category,
            concept = concept,
            documentRef = documentRef,
            paymentMethod = paymentMethod,
            amountUsd = amountUsd,
            bcvRate = bcvRate,
            linkedServiceId = linkedServiceId,
            notes = notes
        )
    }

    fun deleteAccountingEntry(id: String) = runAction("Asiento contable eliminado") {
        departmentRepository.deleteAccountingEntry(id)
    }

    // --- NEXUSERP V3: ATTENDANCE, CLEANING SCHEDULES, RECEPTION, TRANSPORT, NOTE TEMPLATES & TECHNICIANS ---

    fun saveWorkerAttendance(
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
    ) = runAction(if (existingId == null) "Entrada/salida registrada" else "Asistencia actualizada") {
        v3OperationsRepository.saveWorkerAttendance(
            existingId, companyId, workerId, workerCedula, workerName, hiringCompanyName,
            isBackup, clientId, clientName, leaderName, attendanceDate, checkInTime, checkOutTime, status, notes
        )
    }

    fun deleteWorkerAttendance(id: String) = runAction("Registro de asistencia eliminado") {
        v3OperationsRepository.deleteWorkerAttendance(id)
    }

    fun saveCleaningSchedule(
        existingId: String?,
        companyId: String,
        clientId: String,
        clientName: String,
        leaderName: String,
        areaZone: String,
        taskDescription: String,
        frequency: CleaningFrequency,
        scheduledDays: String,
        shift: String,
        assignedWorkers: String,
        status: CleaningTaskStatus,
        notes: String,
        coverageStatus: CleaningCoverageStatus = CleaningCoverageStatus.ASIGNADO,
        backupWorkerName: String = "",
        workWeekends: Boolean = false,
        workHolidays: Boolean = false,
        leaderVisitMode: LeaderVisitTransportMode = LeaderVisitTransportMode.TRANSPORTE_PUBLICO,
        leaderDriverName: String = "",
        scheduledVisitDate: String = ""
    ) = runAction(if (existingId == null) "Actividad de cronograma de limpieza agregada" else "Cronograma de limpieza actualizado") {
        v3OperationsRepository.saveCleaningSchedule(
            existingId, companyId, clientId, clientName, leaderName, areaZone,
            taskDescription, frequency, scheduledDays, shift, assignedWorkers, status, notes,
            coverageStatus, backupWorkerName, workWeekends, workHolidays,
            leaderVisitMode, leaderDriverName, scheduledVisitDate
        )
    }

    fun deleteCleaningSchedule(id: String) = runAction("Actividad de cronograma eliminada") {
        v3OperationsRepository.deleteCleaningSchedule(id)
    }

    fun saveReceptionLog(
        existingId: String?,
        companyId: String,
        logDate: String,
        logTime: String,
        entryType: ReceptionLogType,
        personName: String,
        organization: String,
        phone: String,
        targetDepartment: String,
        subject: String,
        status: ReceptionStatus,
        handledBy: String,
        notes: String,
        direction: ReceptionLogDirection = ReceptionLogDirection.SEDE,
        linkedModule: String = "",
        documentRef: String = "",
        validated: Boolean = false
    ) = runAction(if (existingId == null) "Registro de recepción guardado" else "Registro de recepción actualizado") {
        v3OperationsRepository.saveReceptionLog(
            existingId, companyId, logDate, logTime, entryType, personName,
            organization, phone, targetDepartment, subject, status, handledBy, notes,
            direction, linkedModule, documentRef, validated
        )
    }

    fun toggleReceptionValidated(entry: ReceptionLogEntry, validated: Boolean) =
        runAction(if (validated) "Entrada/Salida validada en Recepción" else "Validación revertida") {
            v3OperationsRepository.toggleReceptionValidated(entry, validated)
        }

    fun deleteReceptionLog(id: String) = runAction("Registro de recepción eliminado") {
        v3OperationsRepository.deleteReceptionLog(id)
    }

    fun saveTransportTrip(
        existingId: String?,
        companyId: String,
        tripCode: String,
        driverName: String,
        vehicleName: String,
        vehiclePlate: String,
        originName: String,
        originAddress: String,
        originLat: Double,
        originLng: Double,
        destinationName: String,
        destinationAddress: String,
        destinationMapsUrl: String,
        destinationLat: Double,
        destinationLng: Double,
        purpose: String,
        tripDate: String,
        departureTime: String,
        arrivalTime: String,
        returnTime: String,
        distanceKm: Double,
        estimatedMinutes: Int,
        status: TransportTripStatus,
        notes: String
    ) = runAction(if (existingId == null) "Viaje de transporte registrado" else "Estado de viaje actualizado") {
        v3OperationsRepository.saveTransportTrip(
            existingId, companyId, tripCode, driverName, vehicleName, vehiclePlate,
            originName, originAddress, originLat, originLng,
            destinationName, destinationAddress, destinationMapsUrl, destinationLat, destinationLng,
            purpose, tripDate, departureTime, arrivalTime, returnTime, distanceKm, estimatedMinutes, status, notes
        )
    }

    fun deleteTransportTrip(id: String) = runAction("Viaje eliminado") {
        v3OperationsRepository.deleteTransportTrip(id)
    }

    fun saveNoteTemplate(
        existingId: String?,
        companyId: String,
        templateType: NoteTemplateType,
        customTitle: String,
        headerNote: String,
        introParagraph: String,
        footerNote: String,
        signatureLeftLabel: String,
        signatureRightLabel: String
    ) = runAction("Plantilla '${templateType.label}' guardada para esta empresa") {
        v3OperationsRepository.saveNoteTemplate(
            existingId, companyId, templateType, customTitle, headerNote,
            introParagraph, footerNote, signatureLeftLabel, signatureRightLabel
        )
    }

    fun saveMachineryTechnician(
        existingId: String?,
        companyId: String,
        fullName: String,
        phone: String,
        specialty: String,
        zone: String,
        active: Boolean,
        availableWeekdays: List<Int> = listOf(1, 2, 3, 4, 5),
        allowWeekends: Boolean = false,
        printSymbol: String = "●"
    ) = runAction(if (existingId == null) "Técnico agregado" else "Datos del técnico actualizados") {
        v3OperationsRepository.saveMachineryTechnician(
            existingId, companyId, fullName, phone, specialty, zone, active,
            availableWeekdays, allowWeekends, printSymbol
        )
    }

    fun deleteMachineryTechnician(id: String) = runAction("Técnico eliminado") {
        v3OperationsRepository.deleteMachineryTechnician(id)
    }

    // --- GROUP LOANS & INTER-COMPANY STOCK REQUESTS ---

    fun saveWorkerLoan(
        existingId: String?,
        worker: Worker,
        hiringCompanyName: String,
        borrowingCompany: Company,
        durationType: WorkerLoanDuration,
        targetClientName: String,
        startDate: String,
        endDate: String,
        notes: String
    ) = runAction(if (existingId == null) "Préstamo de personal registrado" else "Préstamo actualizado") {
        groupLoansRepository.saveWorkerLoan(
            existingId = existingId,
            worker = worker,
            hiringCompanyName = hiringCompanyName,
            borrowingCompany = borrowingCompany,
            durationType = durationType,
            targetClientName = targetClientName,
            startDate = startDate,
            endDate = endDate,
            notes = notes
        )
    }

    fun finishWorkerLoan(loanId: String) = runAction("Préstamo finalizado") {
        groupLoansRepository.finishWorkerLoan(loanId)
    }

    fun deleteWorkerLoan(loanId: String) = runAction("Préstamo eliminado") {
        groupLoansRepository.deleteWorkerLoan(loanId)
    }

    fun createInterCompanyStockRequest(
        requestingCompany: Company,
        sourceCompany: Company,
        items: List<ErpLineItem>,
        notes: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            groupLoansRepository.createInterCompanyStockRequest(
                requestingCompany = requestingCompany,
                sourceCompany = sourceCompany,
                requesterName = currentUserName,
                items = items,
                notes = notes
            ).onSuccess { code ->
                _snackbarMessage.value = "Solicitud interna $code enviada a ${sourceCompany.shortName}."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "No se pudo enviar la solicitud entre empresas."
            }
            _isBusy.value = false
        }
    }

    fun approveInterCompanyStockRequest(
        request: InterCompanyStockRequest,
        snapshot: ErpWorkspaceSnapshot
    ) {
        val sourceCompany = snapshot.companies.firstOrNull { it.id == request.sourceCompanyId }
        if (sourceCompany == null) {
            _snackbarMessage.value = "No se encontró la empresa proveedora."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val sourceProds = snapshot.allProducts.filter { it.companyId == request.sourceCompanyId }
            val targetProds = snapshot.allProducts.filter { it.companyId == request.requestingCompanyId }
            groupLoansRepository.approveAndDispatchStockRequest(
                request = request,
                sourceCompany = sourceCompany,
                sourceProducts = sourceProds,
                targetProducts = targetProds,
                approverName = currentUserName,
                bcvRate = snapshot.settings.bcvRate
            ).onSuccess { ctrl ->
                _snackbarMessage.value = "Solicitud ${request.requestCode} aprobada. Nota de Entrega Interna $ctrl generada y enviada a Recepción."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Error despachando solicitud interna."
            }
            _isBusy.value = false
        }
    }

    fun rejectInterCompanyRequest(requestId: String, reason: String) =
        runAction("Solicitud interna rechazada") {
            groupLoansRepository.rejectInterCompanyRequest(requestId, currentUserName, reason)
        }

    private fun runAction(successMessage: String, block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _isBusy.value = true
            block().onSuccess {
                _snackbarMessage.value = successMessage
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Error al ejecutar la operación."
            }
            _isBusy.value = false
        }
    }

    private data class CoreBundle(
        val settings: WorkspaceSettings?,
        val companies: List<Company>,
        val products: List<Product>,
        val suppliers: List<Supplier>,
        val clients: List<ClientSite>
    )

    private data class OpsBundle(
        val kardex: List<KardexMovement>,
        val deliveryNotes: List<DeliveryNote>,
        val purchaseRequests: List<PurchaseRequest>,
        val supplierPrices: List<SupplierPriceEntry>,
        val clientDotations: List<ClientDotationItem>
    )

    private data class Phase34Bundle(
        val workers: List<Worker>,
        val eppRecords: List<EppRecord>,
        val machineryAssets: List<MachineryAsset>,
        val machineryMovements: List<MachineryMovement>,
        val maintenanceTasks: List<MaintenanceTask>
    )

    private data class DeptBundle(
        val payroll: List<PayrollRecord>,
        val candidates: List<RecruitmentCandidate>,
        val supervisions: List<OperationSupervision>,
        val sales: List<SalesOpportunity>,
        val accounting: List<AccountingEntry>
    )

    private data class V3OpsBundle(
        val attendance: List<WorkerAttendanceEntry>,
        val cleaning: List<CleaningScheduleItem>,
        val reception: List<ReceptionLogEntry>,
        val trips: List<TransportTrip>,
        val templates: List<NoteTemplateConfig>,
        val technicians: List<MachineryTechnician>
    )

    private data class GroupLoansBundle(
        val workerLoans: List<WorkerLoan>,
        val interCompanyRequests: List<InterCompanyStockRequest>
    )

    private data class Phase5Bundle(
        val vendorInvoices: List<VendorInvoice>,
        val auditLogs: List<AuditLogEntry>,
        val specialServices: List<SpecialService>,
        val archivo3EppHistory: List<EppRecord>,
        val dept: DeptBundle,
        val v3: V3OpsBundle,
        val loans: GroupLoansBundle
    )
}
