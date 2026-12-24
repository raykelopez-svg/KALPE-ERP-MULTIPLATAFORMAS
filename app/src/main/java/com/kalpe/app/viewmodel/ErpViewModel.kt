package com.kalpe.app.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalpe.app.data.importer.ImportEntityType
import com.kalpe.app.data.importer.ParsedDotationRow
import com.kalpe.app.data.importer.ParsedMachineryRow
import com.kalpe.app.data.importer.ParsedProductRow
import com.kalpe.app.data.importer.ParsedSupplierPriceRow
import com.kalpe.app.data.importer.ParsedSupplierRow
import com.kalpe.app.data.importer.ParsedWorkerRow
import com.kalpe.app.data.importer.SpreadsheetParser
import com.kalpe.app.data.model.AiQuoteOptimization
import com.kalpe.app.data.model.AssignedWorkerRef
import com.kalpe.app.data.model.AuditLogEntry
import com.kalpe.app.data.model.ClientDotationItem
import com.kalpe.app.data.model.ClientInvoice
import com.kalpe.app.data.model.ClientInvoiceStatus
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.DirectoryContact
import com.kalpe.app.data.util.ErpErrorFormatter
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.DeliveryNote
import com.kalpe.app.data.model.DeliveryNoteScope
import com.kalpe.app.data.model.DeliveryNoteType
import com.kalpe.app.data.model.DotationFrequency
import com.kalpe.app.data.model.EppBatchLineInput
import com.kalpe.app.data.model.EppCatalogData
import com.kalpe.app.data.model.EppRecord
import com.kalpe.app.data.model.EppRecordType
import com.kalpe.app.data.model.ErpUserRole
import com.kalpe.app.data.model.InvoiceStatus
import com.kalpe.app.data.model.KardexMovement
import com.kalpe.app.data.model.LogisticsMode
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
import com.kalpe.app.data.model.MovementType
import com.kalpe.app.data.model.MrpDemandRow
import com.kalpe.app.data.model.PaymentInstrument
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.PurchaseRequest
import com.kalpe.app.data.model.PurchaseStatus
import com.kalpe.app.data.model.PurchaseUrgency
import com.kalpe.app.data.model.SalesQuoteRequest
import com.kalpe.app.data.model.SalesQuoteRequestItem
import com.kalpe.app.data.model.ServiceCleaningPlan
import com.kalpe.app.data.model.SslRecord
import com.kalpe.app.data.model.CustomRoleDefinition
import com.kalpe.app.data.model.ErpActionPermission
import com.kalpe.app.data.model.QuoteBatchMode
import com.kalpe.app.data.model.QuoteDraftDocument
import com.kalpe.app.data.model.QuoteDraftItemPayload
import com.kalpe.app.data.model.QuoteDraftLine
import com.kalpe.app.data.model.QuoteDraftStatus
import com.kalpe.app.data.model.ServiceModality
import com.kalpe.app.data.model.SharedWorkspace
import com.kalpe.app.data.model.SpecialInventoryStatus
import com.kalpe.app.data.model.SpecialService
import com.kalpe.app.data.model.SpecialServiceInventoryItem
import com.kalpe.app.data.model.SpecialServiceStatus
import com.kalpe.app.data.model.Supplier
import com.kalpe.app.data.model.SupplierCorridorPlan
import com.kalpe.app.data.model.SupplierPriceEntry
import com.kalpe.app.data.model.VendorInvoice
import com.kalpe.app.data.model.Worker
import com.kalpe.app.data.model.WorkerStatus
import com.kalpe.app.data.model.WorkspaceAccessRequest
import com.kalpe.app.data.model.WorkspaceInviteCode
import com.kalpe.app.data.model.WorkspaceMemberCredential
import com.kalpe.app.data.model.WorkspaceSettings
import com.kalpe.app.data.model.AccountingEntry
import com.kalpe.app.data.model.AccountingEntryType
import com.kalpe.app.data.model.CandidateStage
import com.kalpe.app.data.model.CompanyFixedAsset
import com.kalpe.app.data.model.ErpModuleKey
import com.kalpe.app.data.model.FixedAssetStatus
import com.kalpe.app.data.model.OperationSupervision
import com.kalpe.app.data.model.PayrollRecord
import com.kalpe.app.data.model.PayrollStatus
import com.kalpe.app.data.model.RecruitmentCandidate
import com.kalpe.app.data.model.SalesOpportunity
import com.kalpe.app.data.model.SalesOpportunityType
import com.kalpe.app.data.model.SalesStage
import com.kalpe.app.data.model.SupervisionStatus
import com.kalpe.app.data.model.AttachedAiDocument
import com.kalpe.app.data.model.AttendanceStatus
import com.kalpe.app.data.model.CleaningActivityType
import com.kalpe.app.data.model.CleaningCoverageStatus
import com.kalpe.app.data.model.CleaningFrequency
import com.kalpe.app.data.model.CleaningScheduleItem
import com.kalpe.app.data.model.CleaningTaskStatus
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.ExecutiveAiMode
import com.kalpe.app.data.model.InterCompanyStockRequest
import com.kalpe.app.data.model.InvoiceWorkflowStage
import com.kalpe.app.data.model.LeaderVisitTransportMode
import com.kalpe.app.data.model.MachineryTechnician
import com.kalpe.app.data.model.NoteTemplateConfig
import com.kalpe.app.data.model.NoteTemplateType
import com.kalpe.app.data.model.PayrollSettlementReason
import com.kalpe.app.data.model.ReceptionLogDirection
import com.kalpe.app.data.model.ReceptionLogEntry
import com.kalpe.app.data.model.ReceptionLogType
import com.kalpe.app.data.model.ReceptionStatus
import com.kalpe.app.data.model.TransportTrip
import com.kalpe.app.data.model.TransportTripStatus
import com.kalpe.app.data.model.UserEnergyLevel
import com.kalpe.app.data.model.WorkerAttendanceEntry
import com.kalpe.app.data.model.WorkerLoan
import com.kalpe.app.data.model.WorkerLoanDuration
import com.kalpe.app.data.network.BcvRateService
import com.kalpe.app.data.repository.AiAdvisorRepository
import com.kalpe.app.data.repository.HistoricalPaginationRepository
import com.google.firebase.firestore.DocumentSnapshot
import com.kalpe.app.data.repository.DepartmentRepository
import com.kalpe.app.data.repository.EppMachineryRepository
import com.kalpe.app.data.repository.ErpRepository
import com.kalpe.app.data.repository.FinanceAuditRepository
import com.kalpe.app.data.repository.GroupLoansRepository
import com.kalpe.app.data.repository.TeamWorkspaceRepository
import com.kalpe.app.data.repository.V3OperationsRepository
import com.kalpe.app.data.repository.WorkspaceSession
import com.kalpe.app.data.firebase.OperatorAccessManager
import com.kalpe.app.data.seed.DemoSampleDataLoader
import com.kalpe.app.data.util.AiDocumentReader
import com.kalpe.app.data.util.OperationsScheduleEngine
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.ceil

private const val VM_TAG = "ErpViewModel"

enum class ErpDestination(val label: String, val moduleKey: ErpModuleKey) {
    DASHBOARD("Panel", ErpModuleKey.DASHBOARD),
    CATALOGS("Catálogos", ErpModuleKey.CATALOGS),
    MRP("MRP", ErpModuleKey.INVENTORY),
    DELIVERIES("Entregas", ErpModuleKey.NOTES),
    PURCHASES("Compras", ErpModuleKey.PURCHASES),
    MARKET("Kálpe Market", ErpModuleKey.PURCHASES),
    FINANCE("Administración y Contabilidad", ErpModuleKey.FINANCE),
    EPP("EPP", ErpModuleKey.EPP),
    MACHINERY("Equipos", ErpModuleKey.MACHINERY),
    KARDEX("Kardex", ErpModuleKey.INVENTORY),
    HR_PAYROLL("Nómina y Talento Humano", ErpModuleKey.HR_PAYROLL),
    RECEPTION("Recepción y Vigilancia", ErpModuleKey.RECEPTION),
    OPERATIONS("Operaciones", ErpModuleKey.OPERATIONS),
    SALES("Ventas", ErpModuleKey.SALES),
    TRANSPORT("Transporte", ErpModuleKey.TRANSPORT),
    GROUP_LOANS("Préstamos Grupo", ErpModuleKey.GROUP_LOANS),
    NOTE_EDITOR("Centro de Edición de Notas", ErpModuleKey.NOTE_EDITOR),
    TEAM_AUDIT("Equipo y Auditoría", ErpModuleKey.TEAM_AUDIT),
    WAREHOUSES_BATCHES("Almacenes y Lotes FEFO", ErpModuleKey.WAREHOUSES_BATCHES),
    MANUFACTURING("Manufactura y Calidad QA", ErpModuleKey.MANUFACTURING),
    DISTRIBUTION_DSD("Distribución y Preventa DSD", ErpModuleKey.DISTRIBUTION_DSD),
    RETURNABLES_ASSETS("Envases y Comodatos", ErpModuleKey.RETURNABLES_ASSETS),
    POS_HORECA("POS HoReCa", ErpModuleKey.POS_HORECA)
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
    val specialServiceInventory: List<SpecialServiceInventoryItem> = emptyList(),
    val payrollRecords: List<PayrollRecord> = emptyList(),
    val recruitmentCandidates: List<RecruitmentCandidate> = emptyList(),
    val operationSupervisions: List<OperationSupervision> = emptyList(),
    val salesOpportunities: List<SalesOpportunity> = emptyList(),
    val accountingEntries: List<AccountingEntry> = emptyList(),
    val companyFixedAssets: List<CompanyFixedAsset> = emptyList(),
    val workerAttendance: List<WorkerAttendanceEntry> = emptyList(),
    val cleaningSchedules: List<CleaningScheduleItem> = emptyList(),
    val receptionLogs: List<ReceptionLogEntry> = emptyList(),
    val transportTrips: List<TransportTrip> = emptyList(),
    val allTransportTrips: List<TransportTrip> = emptyList(),
    val noteTemplates: List<NoteTemplateConfig> = emptyList(),
    val machineryTechnicians: List<MachineryTechnician> = emptyList(),
    val workerLoans: List<WorkerLoan> = emptyList(),
    val interCompanyRequests: List<InterCompanyStockRequest> = emptyList(),
    val clientInvoices: List<ClientInvoice> = emptyList(),
    val quoteDrafts: List<QuoteDraftDocument> = emptyList(),
    val serviceCleaningPlans: List<ServiceCleaningPlan> = emptyList(),
    val sslRecords: List<SslRecord> = emptyList(),
    val salesQuoteRequests: List<SalesQuoteRequest> = emptyList()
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
    private val historicalPaginationRepository = HistoricalPaginationRepository(appContext, workspaceSession)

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
    private var lastAutoSyncedBcvKey: String = ""

    private val _isRefreshingBcv = MutableStateFlow(false)
    val isRefreshingBcv: StateFlow<Boolean> = _isRefreshingBcv.asStateFlow()

    private val _activeRole = MutableStateFlow(ErpUserRole.GERENCIA)
    val activeRole: StateFlow<ErpUserRole> = _activeRole.asStateFlow()

    private val _activeRoleCode = MutableStateFlow(ErpUserRole.GERENCIA.code)
    val activeRoleCode: StateFlow<String> = _activeRoleCode.asStateFlow()

    val currentUserId: String
        get() = runCatching { Firebase.auth.currentUser?.uid }.getOrNull().orEmpty()

    private val _selectedDestination = MutableStateFlow(ErpDestination.DASHBOARD)
    val selectedDestination: StateFlow<ErpDestination> = _selectedDestination.asStateFlow()

    private val _purchasesSubTab = MutableStateFlow(0) // 0 = Órdenes OC / IA, 1 = Cotizador y Transporte
    val purchasesSubTab: StateFlow<Int> = _purchasesSubTab.asStateFlow()

    private val _quoteDraftLines = MutableStateFlow<List<QuoteDraftLine>>(emptyList())
    val quoteDraftLines: StateFlow<List<QuoteDraftLine>> = _quoteDraftLines.asStateFlow()

    private val _activeQuoteDraftId = MutableStateFlow<String?>(null)
    val activeQuoteDraftId: StateFlow<String?> = _activeQuoteDraftId.asStateFlow()

    private val _activeQuoteCode = MutableStateFlow("")
    val activeQuoteCode: StateFlow<String> = _activeQuoteCode.asStateFlow()

    private val _activeQuoteDraftStatus = MutableStateFlow(QuoteDraftStatus.EN_PROCESO)
    val activeQuoteDraftStatus: StateFlow<QuoteDraftStatus> = _activeQuoteDraftStatus.asStateFlow()

    private val _activeQuoteObservation = MutableStateFlow("")
    val activeQuoteObservation: StateFlow<String> = _activeQuoteObservation.asStateFlow()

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

    private val _completedTourMissions = MutableStateFlow<Set<String>>(emptySet())
    val completedTourMissions: StateFlow<Set<String>> = _completedTourMissions.asStateFlow()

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
        get() {
            val user = runCatching { Firebase.auth.currentUser }.getOrNull()
            return user?.displayName
                ?.takeIf { it.isNotBlank() }
                ?: user?.email?.substringBefore("@")
                ?: "Administrador"
        }

    val currentUserEmail: String
        get() = runCatching { Firebase.auth.currentUser?.email }.getOrNull() ?: ""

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
    private val _paginationState = MutableStateFlow(HistoricalPaginationUiState())
    val paginationState: StateFlow<HistoricalPaginationUiState> = _paginationState.asStateFlow()

    private val _archivedKardex = MutableStateFlow<List<KardexMovement>>(emptyList())
    private val _archivedDeliveryNotes = MutableStateFlow<List<DeliveryNote>>(emptyList())
    private val _archivedAuditLogs = MutableStateFlow<List<AuditLogEntry>>(emptyList())
    private val _archivedEppRecords = MutableStateFlow<List<EppRecord>>(emptyList())

    private var kardexCursor: DocumentSnapshot? = null
    private var deliveryNotesCursor: DocumentSnapshot? = null
    private var auditLogsCursor: DocumentSnapshot? = null
    private var eppRecordsCursor: DocumentSnapshot? = null

    private val liveKardexFlow = erpRepository.observeKardex(HistoricalPageReducer.DEFAULT_PAGE_SIZE.toLong())
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val liveDeliveryNotesFlow = erpRepository.observeDeliveryNotes(HistoricalPageReducer.DEFAULT_PAGE_SIZE.toLong())
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val liveEppRecordsFlow = eppMachineryRepository.observeEppRecords(HistoricalPageReducer.DEFAULT_PAGE_SIZE.toLong())
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val liveAuditLogsFlow = financeAuditRepository.observeAuditLogs(HistoricalPageReducer.DEFAULT_PAGE_SIZE.toLong())
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }

    private val kardexFlow = combine(liveKardexFlow, _archivedKardex) { live, archived ->
        HistoricalPageReducer.mergeLiveAndArchived(
            liveItems = live,
            archivedItems = archived,
            idSelector = { it.id },
            timestampMillisSelector = { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
        )
    }.toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }

    private val deliveryNotesFlow = combine(liveDeliveryNotesFlow, _archivedDeliveryNotes) { live, archived ->
        HistoricalPageReducer.mergeLiveAndArchived(
            liveItems = live,
            archivedItems = archived,
            idSelector = { it.id },
            timestampMillisSelector = { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
        )
    }.toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }

    private val purchaseRequestsFlow = erpRepository.observePurchaseRequests()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val supplierPricesFlow = erpRepository.observeSupplierPrices()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val clientDotationsFlow = erpRepository.observeClientDotations()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val workersFlow = eppMachineryRepository.observeWorkers()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val eppRecordsFlow = combine(liveEppRecordsFlow, _archivedEppRecords) { live, archived ->
        HistoricalPageReducer.mergeLiveAndArchived(
            liveItems = live,
            archivedItems = archived,
            idSelector = { it.id },
            timestampMillisSelector = { it.createdAt?.toDate()?.time ?: (it.sortEpochSeconds() * 1000L) }
        )
    }.toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val machineryAssetsFlow = eppMachineryRepository.observeMachineryAssets()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val machineryMovementsFlow = eppMachineryRepository.observeMachineryMovements()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val maintenanceTasksFlow = eppMachineryRepository.observeMaintenanceTasks()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val vendorInvoicesFlow = financeAuditRepository.observeVendorInvoices()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val clientInvoicesFlow = financeAuditRepository.observeClientInvoices()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }
    private val auditLogsFlow = combine(liveAuditLogsFlow, _archivedAuditLogs) { live, archived ->
        HistoricalPageReducer.mergeLiveAndArchived(
            liveItems = live,
            archivedItems = archived,
            idSelector = { it.id },
            timestampMillisSelector = { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
        )
    }.toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val specialServicesFlow = erpRepository.observeSpecialServices()
        .toSafeStateFlow(bgScope, emptyList()) { _streamError.value = it }
    private val specialServiceInventoryFlow = erpRepository.observeSpecialServiceInventory()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }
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
    private val companyFixedAssetsFlow = departmentRepository.observeCompanyFixedAssets()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }
    private val sslRecordsFlow = departmentRepository.observeSslRecords()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }
    private val salesQuoteRequestsFlow = departmentRepository.observeSalesQuoteRequests()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }
    private val workerAttendanceFlow = v3OperationsRepository.observeWorkerAttendance()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }
    private val cleaningSchedulesFlow = v3OperationsRepository.observeCleaningSchedules()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }
    private val serviceCleaningPlansFlow = v3OperationsRepository.observeServiceCleaningPlans()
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
    private val quoteDraftsFlow = erpRepository.observeQuoteDrafts()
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

    val myAccessRequests: StateFlow<List<WorkspaceAccessRequest>> = teamWorkspaceRepository.observeMyAccessRequests()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if empty */ }

    val incomingAccessRequests: StateFlow<List<WorkspaceAccessRequest>> = teamWorkspaceRepository.observeIncomingAccessRequests()
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal if user owns no projects */ }

    val activeRoleLabel: StateFlow<String> = combine(
        activeSharedWorkspace,
        activeRoleCode
    ) { ws, code ->
        ws?.roleLabelForCode(code) ?: ErpUserRole.fromCode(code).label
    }.stateIn(
        scope = bgScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ErpUserRole.GERENCIA.label
    )

    private fun resolveActiveSharedWorkspace(): SharedWorkspace? {
        val wsId = workspaceSession.activeWorkspaceId.value?.takeIf { it.isNotBlank() } ?: return null
        return activeSharedWorkspace.value ?: _myWorkspaces.value.firstOrNull { it.id == wsId }
    }

    private fun hasResolvedWorkspaceAction(
        workspaces: List<SharedWorkspace>,
        wsId: String?,
        roleCode: String,
        action: ErpActionPermission
    ): Boolean {
        val cleanWsId = wsId?.trim()?.takeIf { it.isNotBlank() } ?: return true
        val ws = workspaces.firstOrNull { it.id == cleanWsId }
            ?: return ErpUserRole.entries
                .firstOrNull { it.code.equals(roleCode.trim(), ignoreCase = true) }
                ?.hasAction(action) ?: false
        val isOwnerUser = ws.isOwner(currentUserId)
        val effectiveCode = if (isOwnerUser) ErpUserRole.GERENCIA.code else ws.roleCodeForUser(currentUserId)
        return isOwnerUser ||
            effectiveCode.equals(ErpUserRole.GERENCIA.code, ignoreCase = true) ||
            ws.hasActionPermission(effectiveCode, false, action)
    }

    fun isGerenciaOrOwnerNow(): Boolean {
        val wsId = workspaceSession.activeWorkspaceId.value?.takeIf { it.isNotBlank() } ?: return true
        val ws = resolveActiveSharedWorkspace()
        val code = _activeRoleCode.value.uppercase(Locale.ROOT)
        if (ws == null) return code == ErpUserRole.GERENCIA.code
        val isOwnerUser = ws.isOwner(currentUserId)
        val memberRole = ws.roleCodeForUser(currentUserId).uppercase(Locale.ROOT)
        return isOwnerUser || memberRole == ErpUserRole.GERENCIA.code
    }

    fun hasActionPermission(action: ErpActionPermission): Boolean =
        hasResolvedWorkspaceAction(
            workspaces = _myWorkspaces.value,
            wsId = workspaceSession.activeWorkspaceId.value,
            roleCode = _activeRoleCode.value,
            action = action
        )

    fun canPayPurchaseOrdersNow(): Boolean {
        val wsId = workspaceSession.activeWorkspaceId.value?.takeIf { it.isNotBlank() } ?: return true
        val ws = resolveActiveSharedWorkspace() ?: return _activeRoleCode.value.uppercase(Locale.ROOT) in setOf(
            ErpUserRole.GERENCIA.code,
            ErpUserRole.ADMINISTRACION.code,
            ErpUserRole.COMPRAS.code
        )
        val isOwnerUser = ws.isOwner(currentUserId)
        val effectiveCode = if (isOwnerUser) ErpUserRole.GERENCIA.code else ws.roleCodeForUser(currentUserId)
        return ws.canPayPurchaseOrders(effectiveCode, isOwnerUser)
    }

    val canApprovePurchases: StateFlow<Boolean> = combine(
        myWorkspaces,
        activeWorkspaceId,
        activeRoleCode
    ) { workspaces, wsId, code ->
        hasResolvedWorkspaceAction(workspaces, wsId, code, ErpActionPermission.APPROVE_PURCHASES)
    }.stateIn(scope = bgScope, started = SharingStarted.WhileSubscribed(5000L), initialValue = true)

    val canReceivePurchases: StateFlow<Boolean> = combine(
        myWorkspaces,
        activeWorkspaceId,
        activeRoleCode
    ) { workspaces, wsId, code ->
        hasResolvedWorkspaceAction(workspaces, wsId, code, ErpActionPermission.RECEIVE_PURCHASES)
    }.stateIn(scope = bgScope, started = SharingStarted.WhileSubscribed(5000L), initialValue = true)

    val canPayPurchaseOrders: StateFlow<Boolean> = combine(
        myWorkspaces,
        activeWorkspaceId,
        activeRoleCode
    ) { workspaces, wsId, code ->
        val cleanWsId = wsId?.trim()?.takeIf { it.isNotBlank() } ?: return@combine true
        val ws = workspaces.firstOrNull { it.id == cleanWsId }
            ?: return@combine code.trim().uppercase(Locale.ROOT) in setOf(
                ErpUserRole.GERENCIA.code,
                ErpUserRole.ADMINISTRACION.code,
                ErpUserRole.COMPRAS.code
            )
        val isOwnerUser = ws.isOwner(currentUserId)
        val effectiveCode = if (isOwnerUser) ErpUserRole.GERENCIA.code else ws.roleCodeForUser(currentUserId)
        ws.canPayPurchaseOrders(effectiveCode, isOwnerUser)
    }.stateIn(scope = bgScope, started = SharingStarted.WhileSubscribed(5000L), initialValue = true)

    val canPayInvoices: StateFlow<Boolean> = combine(
        myWorkspaces,
        activeWorkspaceId,
        activeRoleCode
    ) { workspaces, wsId, code ->
        hasResolvedWorkspaceAction(workspaces, wsId, code, ErpActionPermission.PAY_INVOICES)
    }.stateIn(scope = bgScope, started = SharingStarted.WhileSubscribed(5000L), initialValue = true)

    val canVoidNotes: StateFlow<Boolean> = combine(
        myWorkspaces,
        activeWorkspaceId,
        activeRoleCode
    ) { workspaces, wsId, code ->
        hasResolvedWorkspaceAction(workspaces, wsId, code, ErpActionPermission.VOID_NOTES)
    }.stateIn(scope = bgScope, started = SharingStarted.WhileSubscribed(5000L), initialValue = true)

    val canDeleteDeliveryNotes: StateFlow<Boolean> = combine(
        myWorkspaces,
        activeWorkspaceId,
        activeRoleCode
    ) { workspaces, wsId, code ->
        val cleanWsId = wsId?.trim()?.takeIf { it.isNotBlank() } ?: return@combine true
        val ws = workspaces.firstOrNull { it.id == cleanWsId }
            ?: return@combine code.equals(ErpUserRole.GERENCIA.code, ignoreCase = true)
        val isOwnerUser = ws.isOwner(currentUserId)
        val memberRole = ws.roleCodeForUser(currentUserId)
        isOwnerUser || memberRole.equals(ErpUserRole.GERENCIA.code, ignoreCase = true)
    }.stateIn(scope = bgScope, started = SharingStarted.WhileSubscribed(5000L), initialValue = true)

    val canManageQuotes: StateFlow<Boolean> = combine(
        myWorkspaces,
        activeWorkspaceId,
        activeRoleCode
    ) { workspaces, wsId, code ->
        hasResolvedWorkspaceAction(workspaces, wsId, code, ErpActionPermission.MANAGE_QUOTES)
    }.stateIn(scope = bgScope, started = SharingStarted.WhileSubscribed(5000L), initialValue = true)

    val activeWorkspaceMemberCredentials: StateFlow<List<WorkspaceMemberCredential>> = activeSharedWorkspace
        .flatMapLatest { ws ->
            if (ws != null && (ws.isOwner(currentUserId) || ws.roleCodeForUser(currentUserId) == ErpUserRole.GERENCIA.code)) {
                teamWorkspaceRepository.observeWorkspaceMemberCredentials(ws.id)
            } else {
                flowOf(emptyList())
            }
        }
        .toSafeStateFlow(bgScope, emptyList()) { /* Non-fatal */ }

    val allowedDestinations: StateFlow<Set<ErpDestination>> = combine(
        myWorkspaces,
        activeWorkspaceId,
        activeRoleCode,
        companiesFlow,
        settingsFlow
    ) { workspaces, wsId, roleCode, companies, settings ->
        val cleanWsId = wsId?.trim()?.takeIf { it.isNotBlank() }
        val ws = cleanWsId?.let { id -> workspaces.firstOrNull { it.id == id } }
        val activeCompany = companies.firstOrNull { it.id == settings?.activeCompanyId }
            ?: companies.firstOrNull()
        val enabledModules = com.kalpe.app.data.industrial.IndustryProfileResolver
            .resolveEnabledModules(activeCompany, ws)
        val codes = when {
            ws != null -> {
                if (ws.isOwner(currentUserId) && roleCode.equals(ErpUserRole.GERENCIA.code, ignoreCase = true)) {
                    ErpDestination.entries.map { it.moduleKey.code }.toSet()
                } else {
                    val effectiveCode = if (ws.isOwner(currentUserId)) roleCode else ws.roleCodeForUser(currentUserId)
                    ws.allowedModuleCodesForRoleCode(effectiveCode)
                }
            }
            cleanWsId == null -> ErpUserRole.entries
                .firstOrNull { it.code.equals(roleCode.trim(), ignoreCase = true) }
                ?.defaultModuleCodes()?.toSet()
                ?: setOf(ErpModuleKey.DASHBOARD.code)
            else -> ErpUserRole.entries
                .firstOrNull { it.code.equals(roleCode.trim(), ignoreCase = true) }
                ?.defaultModuleCodes()?.toSet()
                ?: setOf(ErpModuleKey.DASHBOARD.code)
        }
        ErpDestination.entries.filter { dest ->
            val roleAllowed = dest == ErpDestination.DASHBOARD || dest.moduleKey.code in codes
            val moduleAllowed = com.kalpe.app.data.industrial.IndustryProfileResolver
                .isDestinationAllowedByIndustryProfile(dest.moduleKey.code, enabledModules)
            roleAllowed && moduleAllowed
        }.toSet()
    }.stateIn(
        scope = bgScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ErpDestination.entries.filter {
            com.kalpe.app.data.industrial.IndustryProfileResolver.isDestinationAllowedByIndustryProfile(
                it.moduleKey.code,
                com.kalpe.app.data.industrial.KalpeSystemModule.LEGACY_DEFAULT_MODULES
            )
        }.toSet()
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

    private val deptBundleA = combine(
        payrollFlow,
        candidatesFlow,
        supervisionsFlow,
        salesFlow,
        accountingFlow
    ) { payroll, candidates, supervisions, sales, accounting ->
        DeptBundle(payroll, candidates, supervisions, sales, accounting, emptyList())
    }

    private val deptBundle = combine(
        deptBundleA,
        companyFixedAssetsFlow,
        sslRecordsFlow,
        salesQuoteRequestsFlow
    ) { bundle, fixedAssets, sslRecords, salesQuoteRequests ->
        bundle.copy(
            fixedAssets = fixedAssets,
            sslRecords = sslRecords,
            salesQuoteRequests = salesQuoteRequests
        )
    }

    private val v3OpsBundleA = combine(
        workerAttendanceFlow,
        cleaningSchedulesFlow,
        receptionLogsFlow,
        transportTripsFlow,
        noteTemplatesFlow
    ) { attendance, cleaning, reception, trips, templates ->
        V3OpsBundle(attendance, cleaning, reception, trips, templates, emptyList(), emptyList())
    }

    private val v3OpsBundle = combine(
        v3OpsBundleA,
        machineryTechniciansFlow,
        serviceCleaningPlansFlow
    ) { bundle, technicians, serviceCleaningPlans ->
        bundle.copy(
            technicians = technicians,
            serviceCleaningPlans = serviceCleaningPlans
        )
    }

    private val groupLoansBundle = combine(
        workerLoansFlow,
        interCompanyRequestsFlow,
        clientInvoicesFlow,
        specialServiceInventoryFlow,
        quoteDraftsFlow
    ) { loans, stockReqs, clientInv, specialInv, quoteDrafts ->
        GroupLoansBundle(loans, stockReqs, clientInv, specialInv, quoteDrafts)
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
                    specialServiceInventory = p5.loans.specialServiceInventory.filter { it.companyId == cid }
                        .sortedBy { it.code },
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
                    companyFixedAssets = p5.dept.fixedAssets.filter { it.companyId == cid }
                        .sortedBy { it.assetCode },
                    workerAttendance = p5.v3.attendance.filter { it.companyId == cid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    cleaningSchedules = p5.v3.cleaning.filter { it.companyId == cid }
                        .sortedBy { it.clientName },
                    receptionLogs = p5.v3.reception.filter { it.companyId == cid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    transportTrips = p5.v3.trips.filter { it.companyId == cid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    allTransportTrips = p5.v3.trips
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    noteTemplates = p5.v3.templates.filter { it.companyId == cid },
                    machineryTechnicians = p5.v3.technicians.filter { it.companyId == cid }
                        .sortedBy { it.fullName },
                    workerLoans = p5.loans.workerLoans
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    interCompanyRequests = p5.loans.interCompanyRequests
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    clientInvoices = p5.loans.clientInvoices.filter { it.companyId == cid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    quoteDrafts = p5.loans.quoteDrafts.filter { it.companyId == cid }
                        .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: Long.MAX_VALUE },
                    serviceCleaningPlans = p5.v3.serviceCleaningPlans.filter { it.companyId == cid }
                        .sortedBy { it.clientName },
                    sslRecords = p5.dept.sslRecords.filter { it.companyId == cid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE },
                    salesQuoteRequests = p5.dept.salesQuoteRequests.filter { it.companyId == cid }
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
            // Always start sessions with GERENCIA as local default; shared member roles are synced
            // authoritatively from SharedWorkspace.memberRoles once workspaces emit.
            rolePrefs.edit().putString("active_role", ErpUserRole.GERENCIA.code).apply()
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
                        }.onFailure { err ->
                            val currentList = _myWorkspaces.value
                            if (currentList.isEmpty()) {
                                _projectsLoaded.value = true
                                _projectsLoadState.value = ProjectsLoadState.Error(
                                    ErpErrorFormatter.format(err, "conectar con la nube para cargar tus proyectos")
                                )
                            }
                        }
                    }
                    // Safety watchdog: never allow Loading state to spin indefinitely if both streams stall.
                    val watchdogJob = viewModelScope.launch(Dispatchers.IO) {
                        delay(15_000L)
                        if (_projectsLoadState.value is ProjectsLoadState.Loading && _myWorkspaces.value.isEmpty()) {
                            _projectsLoaded.value = true
                            _projectsLoadState.value = ProjectsLoadState.Error(
                                "La sincronización tardó demasiado. Verifica tu conexión a internet y pulsa Reintentar."
                            )
                        }
                    }
                    try {
                        teamWorkspaceRepository.observeMyWorkspacesWithMetadata().collect { snap ->
                            emit(snap)
                        }
                    } finally {
                        watchdogJob.cancel()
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
                    }.onFailure { retryErr ->
                        _projectsLoaded.value = true
                        if (_myWorkspaces.value.isEmpty()) {
                            _projectsLoadState.value = ProjectsLoadState.Error(
                                ErpErrorFormatter.format(retryErr, "cargar tus espacios corporativos")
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
                } else if (!snap.isFromCache) {
                    // Server explicitly confirmed 0 workspaces for this user.
                    _myWorkspaces.value = emptyList()
                    _projectsLoaded.value = true
                    _projectsLoadState.value = ProjectsLoadState.Success(
                        projects = emptyList(),
                        verifiedFromServer = true
                    )
                } else {
                    // Empty snapshot from local cache only: keep Loading state until SERVER confirms!
                    if (_projectsLoadState.value !is ProjectsLoadState.Error && _myWorkspaces.value.isEmpty()) {
                        _projectsLoadState.value = ProjectsLoadState.Loading("Verificando tus espacios en la nube...")
                    }
                }
            }
        }

        // Defer default catalog initialization until a project is actually opened
        // so startup CPU/disk I/O never competes with the initial window SurfaceSyncGroup.
        viewModelScope.launch(Dispatchers.IO) {
            _projectSelectedInSession.first { it }
            val savedDone = rolePrefs.getString("tutorial_modules_done_v4", "").orEmpty()
                .split(",")
                .mapNotNull { code -> ErpDestination.entries.firstOrNull { it.name == code.trim() } }
                .toSet()
            _completedTourModules.value = savedDone
            val savedMissions = rolePrefs.getString("tutorial_missions_done_v4", "").orEmpty()
                .split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toSet()
            _completedTourMissions.value = savedMissions
            val shouldShowTour = !rolePrefs.getBoolean("tutorial_completed_v4", false)
            OperatorAccessManager.syncCloudOperatorsToLocal(applicationContext)
            _eppCatalogs.value = DemoSampleDataLoader.defaultEppCatalogs()
            _archivo3EppHistory.value = emptyList()
            _machineryCatalog.value = DemoSampleDataLoader.defaultMachineryCatalog()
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
                if (wsId != null && sharedWs != null && !sharedWs.isOwner(currentUserId)) {
                    val assignedCode = sharedWs.roleCodeForUser(currentUserId)
                    _activeRoleCode.value = assignedCode
                    _activeRole.value = ErpUserRole.fromCode(assignedCode)
                }
            }
        }
        viewModelScope.launch(Dispatchers.Default) {
            activeWorkspaceId.collect {
                resetHistoricalPagination()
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

    private fun resetHistoricalPagination() {
        kardexCursor = null
        deliveryNotesCursor = null
        auditLogsCursor = null
        eppRecordsCursor = null
        _archivedKardex.value = emptyList()
        _archivedDeliveryNotes.value = emptyList()
        _archivedAuditLogs.value = emptyList()
        _archivedEppRecords.value = emptyList()
        _paginationState.value = HistoricalPaginationUiState()
    }

    fun loadMoreKardex() {
        val current = _paginationState.value
        if (current.kardexLoadingMore || !current.kardexHasMore) return
        viewModelScope.launch(Dispatchers.IO) {
            _paginationState.value = _paginationState.value.copy(kardexLoadingMore = true)
            val oldest = (_archivedKardex.value.lastOrNull() ?: liveKardexFlow.value.lastOrNull())?.createdAt
            val res = historicalPaginationRepository.fetchKardexPage(kardexCursor, oldest)
            res.onSuccess { slice ->
                kardexCursor = slice.lastCursorSnapshot ?: kardexCursor
                val mergedArchive = HistoricalPageReducer.mergeLiveAndArchived(
                    liveItems = _archivedKardex.value,
                    archivedItems = slice.items,
                    idSelector = { it.id },
                    timestampMillisSelector = { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                )
                _archivedKardex.value = mergedArchive
                _paginationState.value = _paginationState.value.copy(
                    kardexArchivedCount = mergedArchive.size,
                    kardexHasMore = slice.hasMore,
                    kardexLoadingMore = false
                )
            }.onFailure { err ->
                _paginationState.value = _paginationState.value.copy(kardexLoadingMore = false)
                _snackbarMessage.value = err.message ?: "No se pudo cargar el historial de Kardex."
            }
        }
    }

    fun loadMoreDeliveryNotes() {
        val current = _paginationState.value
        if (current.deliveryNotesLoadingMore || !current.deliveryNotesHasMore) return
        viewModelScope.launch(Dispatchers.IO) {
            _paginationState.value = _paginationState.value.copy(deliveryNotesLoadingMore = true)
            val oldest = (_archivedDeliveryNotes.value.lastOrNull() ?: liveDeliveryNotesFlow.value.lastOrNull())?.createdAt
            val res = historicalPaginationRepository.fetchDeliveryNotesPage(deliveryNotesCursor, oldest)
            res.onSuccess { slice ->
                deliveryNotesCursor = slice.lastCursorSnapshot ?: deliveryNotesCursor
                val mergedArchive = HistoricalPageReducer.mergeLiveAndArchived(
                    liveItems = _archivedDeliveryNotes.value,
                    archivedItems = slice.items,
                    idSelector = { it.id },
                    timestampMillisSelector = { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                )
                _archivedDeliveryNotes.value = mergedArchive
                _paginationState.value = _paginationState.value.copy(
                    deliveryNotesArchivedCount = mergedArchive.size,
                    deliveryNotesHasMore = slice.hasMore,
                    deliveryNotesLoadingMore = false
                )
            }.onFailure { err ->
                _paginationState.value = _paginationState.value.copy(deliveryNotesLoadingMore = false)
                _snackbarMessage.value = err.message ?: "No se pudieron cargar más notas de entrega."
            }
        }
    }

    fun loadMoreAuditLogs() {
        val current = _paginationState.value
        if (current.auditLogsLoadingMore || !current.auditLogsHasMore) return
        viewModelScope.launch(Dispatchers.IO) {
            _paginationState.value = _paginationState.value.copy(auditLogsLoadingMore = true)
            val oldest = (_archivedAuditLogs.value.lastOrNull() ?: liveAuditLogsFlow.value.lastOrNull())?.createdAt
            val res = historicalPaginationRepository.fetchAuditLogsPage(auditLogsCursor, oldest)
            res.onSuccess { slice ->
                auditLogsCursor = slice.lastCursorSnapshot ?: auditLogsCursor
                val mergedArchive = HistoricalPageReducer.mergeLiveAndArchived(
                    liveItems = _archivedAuditLogs.value,
                    archivedItems = slice.items,
                    idSelector = { it.id },
                    timestampMillisSelector = { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                )
                _archivedAuditLogs.value = mergedArchive
                _paginationState.value = _paginationState.value.copy(
                    auditLogsArchivedCount = mergedArchive.size,
                    auditLogsHasMore = slice.hasMore,
                    auditLogsLoadingMore = false
                )
            }.onFailure { err ->
                _paginationState.value = _paginationState.value.copy(auditLogsLoadingMore = false)
                _snackbarMessage.value = err.message ?: "No se pudo cargar el historial de auditoría."
            }
        }
    }

    fun loadMoreEppRecords() {
        val current = _paginationState.value
        if (current.eppRecordsLoadingMore || !current.eppRecordsHasMore) return
        viewModelScope.launch(Dispatchers.IO) {
            _paginationState.value = _paginationState.value.copy(eppRecordsLoadingMore = true)
            val oldest = (_archivedEppRecords.value.lastOrNull() ?: liveEppRecordsFlow.value.lastOrNull())?.createdAt
            val res = historicalPaginationRepository.fetchEppRecordsPage(eppRecordsCursor, oldest)
            res.onSuccess { slice ->
                eppRecordsCursor = slice.lastCursorSnapshot ?: eppRecordsCursor
                val mergedArchive = HistoricalPageReducer.mergeLiveAndArchived(
                    liveItems = _archivedEppRecords.value,
                    archivedItems = slice.items,
                    idSelector = { it.id },
                    timestampMillisSelector = { it.createdAt?.toDate()?.time ?: (it.sortEpochSeconds() * 1000L) }
                )
                _archivedEppRecords.value = mergedArchive
                _paginationState.value = _paginationState.value.copy(
                    eppRecordsArchivedCount = mergedArchive.size,
                    eppRecordsHasMore = slice.hasMore,
                    eppRecordsLoadingMore = false
                )
            }.onFailure { err ->
                _paginationState.value = _paginationState.value.copy(eppRecordsLoadingMore = false)
                _snackbarMessage.value = err.message ?: "No se pudieron cargar más registros de EPP."
            }
        }
    }

    fun refreshProjects() {
        _projectsRefreshTick.value = _projectsRefreshTick.value + 1
    }

    fun prepareForSignOut() {
        resetHistoricalPagination()
        _projectSelectedInSession.value = false
        workspaceSession.setActiveWorkspaceId(null)
        OperatorAccessManager.clearActiveOperator(applicationContext)
    }

    fun selectUserRole(role: ErpUserRole) {
        selectUserRoleCode(role.code)
    }

    fun selectUserRoleCode(roleCode: String) {
        val cleanCode = roleCode.trim().uppercase(Locale.ROOT).ifBlank { ErpUserRole.GERENCIA.code }
        val shared = resolveActiveSharedWorkspace()
        if (shared != null && !shared.isOwner(currentUserId)) {
            val assignedLabel = shared.roleLabelForCode(shared.roleCodeForUser(currentUserId))
            _snackbarMessage.value = "En equipo compartido tu rol asignado por Gerencia es $assignedLabel."
            return
        }
        _activeRoleCode.value = cleanCode
        _activeRole.value = ErpUserRole.fromCode(cleanCode)
        // Only persist GERENCIA as default; never persist owner role-preview restrictions across restarts.
        if (cleanCode == ErpUserRole.GERENCIA.code) {
            rolePrefs.edit().putString("active_role", ErpUserRole.GERENCIA.code).apply()
        }
        val label = shared?.roleLabelForCode(cleanCode) ?: ErpUserRole.fromCode(cleanCode).label
        _snackbarMessage.value = "Vista previa activa: $label"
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

    fun updateCustomCategories(
        customStockCategories: List<String>? = null,
        customMachineryCategories: List<String>? = null
    ) = runAction("Categorías actualizadas") {
        erpRepository.updateCustomCategories(
            customStockCategories = customStockCategories,
            customMachineryCategories = customMachineryCategories
        )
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
                        _snackbarMessage.value = ErpErrorFormatter.format(err, "guardar la tasa BCV")
                    }
            }.onFailure { err ->
                _snackbarMessage.value = ErpErrorFormatter.format(err, "consultar la tasa oficial BCV. Puedes editarla manualmente")
            }
            _isRefreshingBcv.value = false
        }
    }

    fun selectCompany(companyId: String) = runAction("Empresa activa cambiada") {
        _executiveAiState.value = AiPanelState.Idle
        resetActiveQuoteEditorState()
        erpRepository.setActiveCompany(companyId)
    }

    fun createCompany(
        name: String,
        shortName: String,
        rif: String,
        fiscalAddress: String,
        mapsUrl: String = "",
        withholdingAgent: Boolean,
        withholdingPercent: Int,
        warehouseName: String,
        prefixOc: String,
        prefixNe: String,
        customLogoBase64: String = "",
        pdfHeaderNote: String = "",
        pdfFooterNote: String = "",
        pdfDeliveryIntro: String = "",
        pdfMachineryIntro: String = "",
        industryProfile: String? = null,
        enabledModules: List<String>? = null,
        posBusinessSubtype: String? = null,
        posEnableTablesAndKds: Boolean? = null,
        posAutoDeductBom: Boolean? = null,
        posAllowNegativeStockOverride: Boolean? = null,
        posThermalPaperWidthMm: Int? = null
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = erpRepository.createCompany(
                name = name,
                shortName = shortName,
                rif = rif,
                fiscalAddress = fiscalAddress,
                mapsUrl = mapsUrl,
                withholdingAgent = withholdingAgent,
                withholdingPercent = withholdingPercent,
                warehouseName = warehouseName,
                prefixOc = prefixOc,
                prefixNe = prefixNe,
                customLogoBase64 = customLogoBase64,
                pdfHeaderNote = pdfHeaderNote,
                pdfFooterNote = pdfFooterNote,
                pdfDeliveryIntro = pdfDeliveryIntro,
                pdfMachineryIntro = pdfMachineryIntro,
                industryProfile = industryProfile,
                enabledModules = enabledModules,
                posBusinessSubtype = posBusinessSubtype,
                posEnableTablesAndKds = posEnableTablesAndKds,
                posAutoDeductBom = posAutoDeductBom,
                posAllowNegativeStockOverride = posAllowNegativeStockOverride,
                posThermalPaperWidthMm = posThermalPaperWidthMm
            )
            result.onSuccess { newId ->
                erpRepository.setActiveCompany(newId)
                _snackbarMessage.value = "Empresa $shortName creada y activada."
            }.onFailure { err ->
                _snackbarMessage.value = ErpErrorFormatter.format(err, "crear empresa")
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
        mapsUrl: String = "",
        withholdingAgent: Boolean,
        withholdingPercent: Int,
        warehouseName: String,
        prefixOc: String,
        prefixNe: String,
        customLogoBase64: String? = null,
        pdfHeaderNote: String? = null,
        pdfFooterNote: String? = null,
        pdfDeliveryIntro: String? = null,
        pdfMachineryIntro: String? = null,
        industryProfile: String? = null,
        enabledModules: List<String>? = null,
        posBusinessSubtype: String? = null,
        posEnableTablesAndKds: Boolean? = null,
        posAutoDeductBom: Boolean? = null,
        posAllowNegativeStockOverride: Boolean? = null,
        posThermalPaperWidthMm: Int? = null
    ) = runAction(
        if (withholdingAgent) "Empresa $shortName actualizada (Agente de Retención IVA $withholdingPercent%)"
        else "Empresa $shortName actualizada (NO Agente de Retención IVA)"
    ) {
        erpRepository.updateCompany(
            companyId = companyId,
            name = name,
            shortName = shortName,
            rif = rif,
            fiscalAddress = fiscalAddress,
            mapsUrl = mapsUrl,
            withholdingAgent = withholdingAgent,
            withholdingPercent = if (withholdingAgent) withholdingPercent else 0,
            warehouseName = warehouseName,
            prefixOc = prefixOc,
            prefixNe = prefixNe,
            customLogoBase64 = customLogoBase64,
            pdfHeaderNote = pdfHeaderNote,
            pdfFooterNote = pdfFooterNote,
            pdfDeliveryIntro = pdfDeliveryIntro,
            pdfMachineryIntro = pdfMachineryIntro,
            industryProfile = industryProfile,
            enabledModules = enabledModules,
            posBusinessSubtype = posBusinessSubtype,
            posEnableTablesAndKds = posEnableTablesAndKds,
            posAutoDeductBom = posAutoDeductBom,
            posAllowNegativeStockOverride = posAllowNegativeStockOverride,
            posThermalPaperWidthMm = posThermalPaperWidthMm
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
        specs: String,
        industrialExtra: com.kalpe.app.data.industrial.ProductIndustrialExtra? = null
    ) = runAction(if (existingId == null) "Producto agregado al catálogo" else "Producto actualizado") {
        erpRepository.saveProduct(
            existingId = existingId,
            companyId = companyId,
            sku = sku,
            category = category,
            description = description,
            uom = uom,
            ivaPercent = ivaPercent,
            averageCostUsd = averageCostUsd,
            minStock = minStock,
            initialStock = initialStock,
            specs = specs,
            industrialExtra = industrialExtra
        )
    }

    fun importProductsCsv(companyId: String, csvText: String) {
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.importProductsCsv(companyId, csvText)
                .onSuccess { count -> _snackbarMessage.value = "$count productos importados al catálogo." }
                .onFailure { err -> _snackbarMessage.value = ErpErrorFormatter.format(err, "importando archivo") }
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
        mapsUrl: String = "",
        latitude: Double = 0.0,
        longitude: Double = 0.0,
        contactName: String = "",
        whatsapp: String = "",
        category: String = "",
        bankDetails: String = "",
        notes: String = "",
        contacts: List<DirectoryContact> = emptyList()
    ) = runAction(if (existingId == null) "Proveedor registrado" else "Proveedor actualizado") {
        erpRepository.saveSupplier(
            existingId = existingId,
            name = name,
            rif = rif,
            paymentTerms = paymentTerms,
            pricesIncludeIva = pricesIncludeIva,
            minOrderUsd = minOrderUsd,
            logisticsMode = logisticsMode,
            fixedFreightUsd = fixedFreightUsd,
            corridor = corridor,
            distanceKm = distanceKm,
            travelMinutes = travelMinutes,
            phone = phone,
            emails = emails,
            address = address,
            mapsUrl = mapsUrl,
            latitude = latitude,
            longitude = longitude,
            contactName = contactName,
            whatsapp = whatsapp,
            category = category,
            bankDetails = bankDetails,
            notes = notes,
            contacts = contacts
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
        assignedLeaderUid: String = "",
        operatorCount: Int = 0,
        utilityCount: Int = 0,
        vacationerCount: Int = 0,
        uniformType: String = "",
        eppFrequency: String = "SEMESTRAL",
        eppProfileNotes: String = "",
        workStartTime: String = "07:00",
        workEndTime: String = "16:00",
        workDaysPattern: String = "Lun-Vie",
        isInterdiario: Boolean = false,
        visitDurationMinutes: Int = 60,
        rif: String = "",
        legalName: String = "",
        fiscalAddress: String = "",
        corporateEmails: List<String> = emptyList(),
        contacts: List<DirectoryContact> = emptyList(),
        paymentTerms: String = "",
        commercialNotes: String = "",
        salesChannel: String = "",
        priceListId: String = "",
        routeZone: String = "",
        visitDays: List<String> = emptyList(),
        assignedSellerName: String = "",
        creditLimitUsd: Double = 0.0,
        creditDays: Int = 0,
        currentBalanceUsd: Double = 0.0,
        creditBlocked: Boolean = false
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
            assignedLeaderUid = assignedLeaderUid,
            operatorCount = operatorCount,
            utilityCount = utilityCount,
            vacationerCount = vacationerCount,
            uniformType = uniformType,
            eppFrequency = eppFrequency,
            eppProfileNotes = eppProfileNotes,
            workStartTime = workStartTime,
            workEndTime = workEndTime,
            workDaysPattern = workDaysPattern,
            isInterdiario = isInterdiario,
            visitDurationMinutes = visitDurationMinutes,
            rif = rif,
            legalName = legalName,
            fiscalAddress = fiscalAddress,
            corporateEmails = corporateEmails,
            contacts = contacts,
            paymentTerms = paymentTerms,
            commercialNotes = commercialNotes,
            salesChannel = salesChannel,
            priceListId = priceListId,
            routeZone = routeZone,
            visitDays = visitDays,
            assignedSellerName = assignedSellerName,
            creditLimitUsd = creditLimitUsd,
            creditDays = creditDays,
            currentBalanceUsd = currentBalanceUsd,
            creditBlocked = creditBlocked
        )
    }

    fun assignLeaderToClient(
        clientId: String,
        leaderUid: String,
        leaderName: String,
        leaderWorkerId: String = ""
    ) = runAction("Líder asignado al servicio correctamente") {
        erpRepository.updateClientAssignedLeader(clientId, leaderUid, leaderName, leaderWorkerId)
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

    fun deleteSupplierPrice(priceId: String) = runAuditedDelete(
        collection = "supplier_prices",
        docId = priceId,
        module = "CATALOGOS",
        label = "Precio de proveedor",
        successMessage = "Precio eliminado de la matriz (respaldado en Auditoría)."
    ) {
        erpRepository.deleteSupplierPrice(priceId)
    }

    fun saveClientDotation(
        existingId: String?,
        companyId: String,
        client: ClientSite,
        productSku: String,
        productDescription: String,
        monthlyQuantity: Double,
        frequency: DotationFrequency,
        nextDeliveryDate: String = ""
    ) = runAction(if (existingId == null) "Dotación registrada para MRP" else "Dotación actualizada") {
        erpRepository.saveClientDotation(
            existingId, companyId, client, productSku, productDescription, monthlyQuantity, frequency, nextDeliveryDate
        )
    }

    fun deleteClientDotation(dotationId: String) = runAuditedDelete(
        collection = "client_dotations",
        docId = dotationId,
        module = "MRP_DOTACION",
        label = "Dotación de cliente",
        successMessage = "Dotación eliminada (respaldada en Auditoría)."
    ) {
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
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "importando productos")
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
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "importando proveedores")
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
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "importando precios de proveedores")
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
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "importando dotaciones de clientes")
                }
            _isBusy.value = false
        }
    }

    // --- MRP ENGINE & MULTI-SUPPLIER QUOTER ---

    fun computeMrpRows(
        snapshot: ErpWorkspaceSnapshot,
        horizonMonths: Int,
        groupWide: Boolean,
        targetStartYearMonth: String = ""
    ): List<MrpDemandRow> = MrpQuoterCalculator.computeMrpRows(
        snapshot = snapshot,
        horizonMonths = horizonMonths,
        groupWide = groupWide,
        targetStartYearMonth = targetStartYearMonth
    )

    fun computeCorridorPlans(
        company: Company?,
        lines: List<QuoteDraftLine>,
        suppliers: List<Supplier>
    ): List<SupplierCorridorPlan> = MrpQuoterCalculator.computeCorridorPlans(
        company = company,
        lines = lines,
        suppliers = suppliers
    )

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
        val defaultSupId = ""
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
        val defaultSupplierId = ""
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
        val defaultSupId = ""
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

    private fun resetActiveQuoteEditorState() {
        _quoteDraftLines.value = emptyList()
        _activeQuoteDraftId.value = null
        _activeQuoteCode.value = ""
        _activeQuoteDraftStatus.value = QuoteDraftStatus.EN_PROCESO
        _activeQuoteObservation.value = ""
        _quoteBatchMode.value = QuoteBatchMode.PUNTUAL
        _quoteBatchTitle.value = "Requerimiento Puntual de Compra"
        _quoteAiState.value = QuoteAiState.Idle
    }

    fun setActiveQuoteObservation(observation: String) {
        _activeQuoteObservation.value = observation
    }

    fun startNewQuoteDraft(companyShortName: String = "") {
        resetActiveQuoteEditorState()
        val suffix = companyShortName.trim()
        _quoteBatchTitle.value = if (suffix.isNotBlank()) "Nueva Cotización — $suffix" else "Nueva Cotización de Compra"
    }

    fun loadLowStockProductsToQuote(snapshot: ErpWorkspaceSnapshot) {
        val company = snapshot.activeCompany
        if (company == null) {
            _snackbarMessage.value = "Selecciona una empresa activa antes de cargar stock bajo."
            return
        }
        val lowItems = snapshot.products.filter { it.belowMinimum() || it.currentStock <= 0.0 }
        if (lowItems.isEmpty()) {
            _snackbarMessage.value = "Todos los productos de ${company.shortName} están por encima del mínimo."
            return
        }
        val pricesBySku = snapshot.supplierPrices.groupBy { it.productSku.trim().uppercase(Locale.ROOT) }
        val suppliersById = snapshot.suppliers.associateBy { it.id }
        val defaultSupId = ""
        val weight = _quoteProximityWeight.value

        val lines = lowItems.map { product ->
            val skuKey = product.sku.trim().uppercase(Locale.ROOT)
            val targetQty = if (product.minStock > 0.0) {
                ((product.minStock * 2.0) - product.currentStock).coerceAtLeast(1.0)
            } else {
                1.0
            }
            val obs = if (product.currentStock <= 0.0) "Agotado (Stock 0)" else "Bajo mínimo"
            buildOptimizedDraftLine(
                product = product,
                quantity = targetQty,
                observation = obs,
                offers = pricesBySku[skuKey].orEmpty(),
                suppliersById = suppliersById,
                defaultSupplierId = defaultSupId,
                proximityWeight = weight
            )
        }
        _quoteBatchMode.value = QuoteBatchMode.PROYECCION_MRP
        _quoteBatchTitle.value = "Reposición Stock Bajo — ${company.shortName}"
        _quoteDraftLines.value = applyMinOrderStage2(lines, pricesBySku, suppliersById, _quoteRespectMinOrder.value, weight)
        _quoteAiState.value = QuoteAiState.Idle
        _snackbarMessage.value = "${lines.size} producto(s) reales en stock bajo cargados al cotizador."
    }

    fun assignQuoteLineSupplierAndSavePrice(
        productSku: String,
        supplier: Supplier,
        enteredPriceUsd: Double,
        includesIva: Boolean,
        presentation: String,
        packUnits: Double,
        saveToMasterMatrix: Boolean,
        existingPrices: List<SupplierPriceEntry>
    ) {
        val line = _quoteDraftLines.value.firstOrNull { it.product.sku.equals(productSku, ignoreCase = true) } ?: return
        val ivaPct = line.product.ivaPercent
        val unitBase = if (includesIva && ivaPct > 0) {
            enteredPriceUsd.coerceAtLeast(0.0) / (1.0 + ivaPct / 100.0)
        } else {
            enteredPriceUsd.coerceAtLeast(0.0)
        }
        val cleanPres = presentation.trim().ifBlank { line.product.uom }
        val safePack = packUnits.coerceAtLeast(1.0)

        assignQuoteLineSupplier(
            productSku = productSku,
            supplierId = supplier.id,
            unitBasePriceUsd = unitBase,
            presentation = cleanPres,
            packUnits = safePack
        )

        if (saveToMasterMatrix) {
            val existing = existingPrices.firstOrNull {
                it.productSku.equals(productSku, ignoreCase = true) && it.supplierId == supplier.id
            }
            viewModelScope.launch {
                erpRepository.saveSupplierPrice(
                    existingId = existing?.id,
                    productSku = line.product.sku,
                    productDescription = line.product.description,
                    supplier = supplier,
                    unitPriceUsd = enteredPriceUsd.coerceAtLeast(0.0),
                    includesIva = includesIva,
                    presentation = cleanPres,
                    notes = "Actualizado desde Cotizador"
                ).onSuccess {
                    _snackbarMessage.value = "Proveedor ${supplier.name} asignado y precio guardado en Matriz Maestra."
                }.onFailure { err ->
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "proveedor asignado, pero no se pudo guardar el precio en la matriz")
                }
            }
        } else {
            _snackbarMessage.value = "Proveedor ${supplier.name} asignado a ${line.product.sku}."
        }
    }

    fun assignAllQuoteLinesToSupplier(
        supplier: Supplier,
        snapshot: ErpWorkspaceSnapshot
    ) {
        val currentLines = _quoteDraftLines.value
        if (currentLines.isEmpty()) return
        val pricesBySkuAndSup = snapshot.supplierPrices
            .filter { it.supplierId == supplier.id }
            .associateBy { it.productSku.trim().uppercase(Locale.ROOT) }
        var matchedPrices = 0
        _quoteDraftLines.value = currentLines.map { line ->
            val offer = pricesBySkuAndSup[line.product.sku.trim().uppercase(Locale.ROOT)]
            if (offer != null) {
                matchedPrices++
                line.copy(
                    selectedSupplierId = supplier.id,
                    unitBasePriceUsd = offer.netBasePriceUsd(line.product.ivaPercent),
                    presentation = offer.presentation.ifBlank { line.product.uom },
                    packUnits = offer.parsedPackUnits(),
                    isManualSelection = true
                )
            } else {
                line.copy(
                    selectedSupplierId = supplier.id,
                    isManualSelection = true
                )
            }
        }
        _snackbarMessage.value = "Todos los ítems asignados a ${supplier.name} ($matchedPrices con tarifa de matriz)."
    }

    fun loadQuoteDraftIntoEditor(draft: QuoteDraftDocument, snapshot: ErpWorkspaceSnapshot) {
        val companyProductsById = snapshot.products.associateBy { it.id }
        val companyProductsBySku = snapshot.products.associateBy { it.sku.trim().uppercase(Locale.ROOT) }
        val allProductsBySku = snapshot.allProducts.associateBy { it.sku.trim().uppercase(Locale.ROOT) }
        val pricesBySku = snapshot.supplierPrices.groupBy { it.productSku.trim().uppercase(Locale.ROOT) }

        val restored = draft.parsedItems().map { payload ->
            val skuKey = payload.sku.trim().uppercase(Locale.ROOT)
            val prod = companyProductsById[payload.productId]
                ?: companyProductsBySku[skuKey]
                ?: allProductsBySku[skuKey]
                ?: Product(
                    id = payload.productId.ifBlank { "spot_$skuKey" },
                    companyId = draft.companyId,
                    sku = payload.sku,
                    category = "Cotización Guardada",
                    description = payload.description.ifBlank { payload.sku },
                    uom = payload.uom.ifBlank { "UND" },
                    ivaPercent = payload.ivaPercent,
                    averageCostUsd = payload.unitBasePriceUsd
                )
            val offers = pricesBySku[skuKey].orEmpty()
            val avgBase = if (offers.isNotEmpty()) offers.map { it.netBasePriceUsd(prod.ivaPercent) }.average() else 0.0
            QuoteDraftLine(
                product = prod,
                quantity = payload.quantity.coerceAtLeast(1.0),
                selectedSupplierId = payload.selectedSupplierId,
                unitBasePriceUsd = payload.unitBasePriceUsd.coerceAtLeast(0.0),
                isManualSelection = payload.manualSelection,
                observation = payload.observation,
                presentation = payload.presentation.ifBlank { prod.uom },
                packUnits = payload.packUnits.coerceAtLeast(1.0),
                marketAvgUnitBaseUsd = avgBase
            )
        }
        _activeQuoteDraftId.value = draft.id
        _activeQuoteCode.value = draft.quoteCode
        _activeQuoteDraftStatus.value = draft.statusEnum()
        _activeQuoteObservation.value = draft.observation
        _quoteBatchMode.value = draft.batchModeEnum()
        _quoteBatchTitle.value = draft.title
        _quoteRespectMinOrder.value = draft.respectMinOrder
        _quoteProximityWeight.value = draft.proximityWeight
        _quoteDraftLines.value = restored
        _quoteAiState.value = QuoteAiState.Idle
        _purchasesSubTab.value = 1
        _snackbarMessage.value = "Cotización ${draft.quoteCode} cargada (${draft.statusEnum().label})."
    }

    fun saveCurrentQuoteDraft(
        snapshot: ErpWorkspaceSnapshot,
        targetStatus: QuoteDraftStatus
    ) {
        val company = snapshot.activeCompany ?: return
        val lines = _quoteDraftLines.value
        if (lines.isEmpty()) {
            _snackbarMessage.value = "Agrega al menos un producto antes de guardar la cotización."
            return
        }
        val supById = snapshot.suppliers.associateBy { it.id }
        val payloadItems = lines.map { line ->
            QuoteDraftItemPayload(
                productId = line.product.id,
                sku = line.product.sku,
                description = line.product.description,
                uom = line.product.uom,
                quantity = line.quantity,
                selectedSupplierId = line.selectedSupplierId,
                selectedSupplierName = supById[line.selectedSupplierId]?.name.orEmpty(),
                unitBasePriceUsd = line.unitBasePriceUsd,
                manualSelection = line.isManualSelection,
                observation = line.observation,
                presentation = line.presentation,
                packUnits = line.packUnits,
                ivaPercent = line.product.ivaPercent
            )
        }
        val subtotal = lines.sumOf { it.lineSubtotalUsd }
        val iva = lines.sumOf { it.lineIvaUsd }
        val withholding = if (company.withholdingAgent) iva * (company.withholdingPercent / 100.0) else 0.0
        val total = subtotal + iva - withholding

        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.saveOrUpdateQuoteDraft(
                existingId = _activeQuoteDraftId.value,
                existingQuoteCode = _activeQuoteCode.value,
                existingCount = snapshot.quoteDrafts.size,
                company = company,
                title = _quoteBatchTitle.value,
                batchMode = _quoteBatchMode.value,
                status = targetStatus,
                requesterName = currentUserName,
                observation = _activeQuoteObservation.value,
                items = payloadItems,
                subtotalUsd = subtotal,
                ivaUsd = iva,
                withholdingUsd = withholding,
                totalUsd = total,
                respectMinOrder = _quoteRespectMinOrder.value,
                proximityWeight = _quoteProximityWeight.value
            ).onSuccess { saved ->
                _activeQuoteDraftId.value = saved.id
                _activeQuoteCode.value = saved.quoteCode
                _activeQuoteDraftStatus.value = saved.statusEnum()
                val label = if (targetStatus == QuoteDraftStatus.POR_APROBACION) {
                    "Cotización ${saved.quoteCode} enviada a revisión (Por Aprobación)."
                } else {
                    "Cotización ${saved.quoteCode} guardada en proceso."
                }
                _snackbarMessage.value = label
            }.onFailure { err ->
                _snackbarMessage.value = ErpErrorFormatter.format(err, "guardar la cotización")
            }
            _isBusy.value = false
        }
    }

    fun decideQuoteDraft(draft: QuoteDraftDocument, approve: Boolean, reasonOrNotes: String) {
        if (!hasActionPermission(ErpActionPermission.APPROVE_PURCHASES)) {
            _snackbarMessage.value = "Tu rol actual no tiene permiso para aprobar o rechazar cotizaciones."
            return
        }
        val next = if (approve) QuoteDraftStatus.APROBADA else QuoteDraftStatus.RECHAZADA
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.transitionQuoteDraftStatus(draft.id, next, reasonOrNotes)
                .onSuccess {
                    if (_activeQuoteDraftId.value == draft.id) {
                        _activeQuoteDraftStatus.value = next
                    }
                    financeAuditRepository.recordAuditEvent(
                        companyId = draft.companyId,
                        module = "COMPRAS",
                        action = if (approve) "APROBACION_COTIZACION" else "RECHAZO_COTIZACION",
                        documentRef = draft.quoteCode,
                        summary = "${if (approve) "Aprobada" else "Rechazada"} cotización ${draft.quoteCode} (${draft.title}). ${reasonOrNotes.trim()}".take(240),
                        actorName = currentUserName,
                        actorRole = _activeRoleCode.value
                    )
                    _snackbarMessage.value = if (approve) {
                        "Cotización ${draft.quoteCode} aprobada."
                    } else {
                        "Cotización ${draft.quoteCode} rechazada."
                    }
                }.onFailure { err ->
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "actualizando el estado de la cotización")
                }
            _isBusy.value = false
        }
    }

    fun reopenQuoteDraftToProcess(draft: QuoteDraftDocument, notes: String = "") {
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.transitionQuoteDraftStatus(draft.id, QuoteDraftStatus.EN_PROCESO, notes)
                .onSuccess {
                    if (_activeQuoteDraftId.value == draft.id) {
                        _activeQuoteDraftStatus.value = QuoteDraftStatus.EN_PROCESO
                    }
                    _snackbarMessage.value = "Cotización ${draft.quoteCode} devuelta a En Proceso."
                }.onFailure { err ->
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "reabrir la cotización")
                }
            _isBusy.value = false
        }
    }

    fun cancelQuoteDraft(draftId: String?, quoteCode: String, reason: String) {
        if (draftId.isNullOrBlank()) {
            resetActiveQuoteEditorState()
            _snackbarMessage.value = "Borrador en curso descartado."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.transitionQuoteDraftStatus(draftId, QuoteDraftStatus.CANCELADA, reason)
                .onSuccess {
                    if (_activeQuoteDraftId.value == draftId) {
                        resetActiveQuoteEditorState()
                    }
                    _snackbarMessage.value = "Cotización $quoteCode cancelada."
                }.onFailure { err ->
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "cancelar la cotización")
                }
            _isBusy.value = false
        }
    }

    fun duplicateQuoteDraft(draft: QuoteDraftDocument, snapshot: ErpWorkspaceSnapshot) {
        val company = snapshot.activeCompany ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val copiedItems = draft.parsedItems()
            erpRepository.saveOrUpdateQuoteDraft(
                existingId = null,
                existingQuoteCode = "",
                existingCount = snapshot.quoteDrafts.size,
                company = company,
                title = "${draft.title} (Copia)".take(160),
                batchMode = draft.batchModeEnum(),
                status = QuoteDraftStatus.EN_PROCESO,
                requesterName = currentUserName,
                observation = draft.observation,
                items = copiedItems,
                subtotalUsd = draft.subtotalUsd,
                ivaUsd = draft.ivaUsd,
                withholdingUsd = draft.withholdingUsd,
                totalUsd = draft.totalUsd,
                respectMinOrder = draft.respectMinOrder,
                proximityWeight = draft.proximityWeight
            ).onSuccess { copyDoc ->
                _snackbarMessage.value = "Copia creada como ${copyDoc.quoteCode} (En Proceso)."
            }.onFailure { err ->
                _snackbarMessage.value = ErpErrorFormatter.format(err, "duplicar la cotización")
            }
            _isBusy.value = false
        }
    }

    fun deleteQuoteDraft(draft: QuoteDraftDocument) {
        viewModelScope.launch {
            _isBusy.value = true
            val snapshot = financeAuditRepository.captureDocumentSnapshot("quote_drafts", draft.id)
            erpRepository.deleteQuoteDraft(draft.id)
                .onSuccess {
                    if (snapshot != null) {
                        val (compId, capturedId, json) = snapshot
                        val fallbackComp = (workspaceState.value as? DataLoadState.Success<ErpWorkspaceSnapshot>)?.data?.activeCompany?.id.orEmpty()
                        financeAuditRepository.recordAuditEvent(
                            companyId = compId.ifBlank { fallbackComp },
                            module = "COMPRAS",
                            action = "ELIMINACION",
                            documentRef = draft.quoteCode.ifBlank { capturedId.take(16) }.take(60),
                            summary = "Cotización eliminada (${draft.quoteCode}). Respaldo disponible para consulta y restauración.",
                            actorName = currentUserName,
                            actorRole = _activeRoleCode.value,
                            snapshotCollection = "quote_drafts",
                            snapshotDocId = capturedId,
                            snapshotJson = json,
                            restorable = true
                        )
                    }
                    if (_activeQuoteDraftId.value == draft.id) {
                        resetActiveQuoteEditorState()
                    }
                    _snackbarMessage.value = "Cotización ${draft.quoteCode} eliminada (respaldada en Auditoría)."
                }.onFailure { err ->
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "eliminar la cotización ${draft.quoteCode}")
                }
            _isBusy.value = false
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
                val defaultSupId = ""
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
                _snackbarMessage.value = com.kalpe.app.data.util.ErpErrorFormatter.format(e, "leer el archivo de lote")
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
                _quoteAiState.value = QuoteAiState.Error(com.kalpe.app.data.util.ErpErrorFormatter.format(e, "optimizar la cotización con análisis"))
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
                val activeId = _activeQuoteDraftId.value
                if (!activeId.isNullOrBlank()) {
                    val existingCodes = snapshot.quoteDrafts.firstOrNull { it.id == activeId }?.linkedPurchaseCodes.orEmpty()
                    erpRepository.linkPurchaseCodesToQuoteDraft(
                        draftId = activeId,
                        newCodes = codes,
                        existingCodes = existingCodes,
                        approverNotes = "Órdenes de Compra generadas: ${codes.joinToString(", ")}"
                    )
                }
                resetActiveQuoteEditorState()
                _purchasesSubTab.value = 0
                _snackbarMessage.value = "Generadas ${codes.size} Órdenes de Compra (pendientes de aprobación): ${codes.joinToString(", ")}"
            }.onFailure { err ->
                _snackbarMessage.value = ErpErrorFormatter.format(err, "generar las Órdenes de Compra")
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
        assignedWorkers: List<AssignedWorkerRef> = emptyList(),
        specialServiceId: String = "",
        specialServiceCode: String = "",
        linkedSourceNoteId: String = "",
        specialPoolItems: List<Pair<SpecialServiceInventoryItem, Double>> = emptyList(),
        returnDestinations: Map<String, Pair<String, String>> = emptyMap(),
        returnClosures: Map<String, com.kalpe.app.data.model.ReturnLineClosure> = emptyMap()
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val currentSnap = (workspaceState.value as? DataLoadState.Success<ErpWorkspaceSnapshot>)?.data
            val productsById = currentSnap?.products?.associateBy { it.id }.orEmpty()
            val specialById = currentSnap?.specialServiceInventory?.associateBy { it.id }.orEmpty()

            if (noteType == DeliveryNoteType.ENTREGA && specialServiceId.isNotBlank() && currentSnap != null) {
                val targetSvc = currentSnap.specialServices.firstOrNull { it.id == specialServiceId }
                val existingOutbound = currentSnap.deliveryNotes.firstOrNull { n ->
                    !n.voided() && !n.isReturnNote() && (
                        n.specialServiceId == specialServiceId ||
                            (specialServiceCode.isNotBlank() && n.specialServiceCode.equals(specialServiceCode, ignoreCase = true))
                        )
                }
                if ((targetSvc != null && targetSvc.dispatchedNoteId.isNotBlank()) || existingOutbound != null) {
                    val existingCode = existingOutbound?.controlNumber ?: targetSvc?.serviceCode.orEmpty()
                    _snackbarMessage.value = "Candado anti-duplicado: el servicio ya fue despachado ($existingCode). No puedes emitir otra nota de salida."
                    _isBusy.value = false
                    return@launch
                }
            }

            if (noteType == DeliveryNoteType.RETORNO && linkedSourceNoteId.isNotBlank() && currentSnap != null) {
                val srcNote = currentSnap.deliveryNotes.firstOrNull { it.id == linkedSourceNoteId }
                if (srcNote != null) {
                    val prevAccounted = currentSnap.deliveryNotes
                        .filter { !it.voided() && it.isReturnNote() && (it.linkedSourceNoteId == srcNote.id || it.referenceNoteCode.equals(srcNote.controlNumber, ignoreCase = true)) }
                        .flatMap { it.parsedItems() }
                        .groupBy { "${it.inventorySource}:${it.productId.ifBlank { it.sku }}" }
                        .mapValues { (_, list) ->
                            list.sumOf { it.quantity + (if (it.closedWithoutReturn) it.nonReturnedQty else 0.0) }
                        }
                    val dispatchedByKey = srcNote.parsedItems()
                        .groupBy { "${it.inventorySource}:${it.productId.ifBlank { it.sku }}" }
                        .mapValues { (_, list) -> list.sumOf { it.quantity } }
                    for ((prod, qty) in items) {
                        val key = "MAIN:${prod.id}"
                        val disp = dispatchedByKey[key] ?: dispatchedByKey["MAIN:${prod.sku}"] ?: continue
                        val prev = prevAccounted[key] ?: prevAccounted["MAIN:${prod.sku}"] ?: 0.0
                        val closure = returnClosures[prod.id] ?: returnClosures[prod.sku]
                        val closedNow = if (closure?.closedWithoutReturn == true) closure.nonReturnedQty else 0.0
                        if (qty + closedNow + prev > disp + 0.0001) {
                            _snackbarMessage.value = "Candado anti-doble retorno: ${prod.description} solo tiene ${(disp - prev).coerceAtLeast(0.0)} ${prod.uom} pendientes."
                            _isBusy.value = false
                            return@launch
                        }
                    }
                    for ((sItem, qty) in specialPoolItems) {
                        val key = "SPECIAL_POOL:${sItem.id}"
                        val disp = dispatchedByKey[key] ?: dispatchedByKey["SPECIAL_POOL:${sItem.code}"] ?: continue
                        val prev = prevAccounted[key] ?: prevAccounted["SPECIAL_POOL:${sItem.code}"] ?: 0.0
                        val closure = returnClosures[sItem.id] ?: returnClosures[sItem.code]
                        val closedNow = if (closure?.closedWithoutReturn == true) closure.nonReturnedQty else 0.0
                        if (qty + closedNow + prev > disp + 0.0001) {
                            _snackbarMessage.value = "Candado anti-doble retorno: ${sItem.name} solo tiene ${(disp - prev).coerceAtLeast(0.0)} ${sItem.uom} pendientes."
                            _isBusy.value = false
                            return@launch
                        }
                    }
                }
            }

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
                assignedWorkers = assignedWorkers,
                specialServiceId = specialServiceId,
                specialServiceCode = specialServiceCode,
                linkedSourceNoteId = linkedSourceNoteId,
                specialPoolItems = specialPoolItems,
                returnDestinations = returnDestinations,
                allProductsById = productsById,
                allSpecialInventoryById = specialById,
                returnClosures = returnClosures
            ).onSuccess { ctrl ->
                if (specialServiceId.isNotBlank()) {
                    erpRepository.appendSpecialServiceDispatchedOrReturned(
                        serviceId = specialServiceId,
                        items = items,
                        isReturn = noteType == DeliveryNoteType.RETORNO,
                        missingObservation = returnReason,
                        specialPoolItems = specialPoolItems
                    )
                }
                _snackbarMessage.value = if (noteType == DeliveryNoteType.RETORNO) {
                    "Nota de Retorno $ctrl registrada y reingresada al inventario."
                } else {
                    "Nota de Entrega $ctrl emitida y descontada del inventario."
                }
            }.onFailure { err ->
                _snackbarMessage.value = ErpErrorFormatter.format(err, "emitir la nota")
            }
            _isBusy.value = false
        }
    }

    fun updateDeliveryNoteDispatchStatus(note: DeliveryNote, newStatus: String) {
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.updateDeliveryNoteDispatchStatus(note, newStatus)
                .onSuccess {
                    val normalized = newStatus.uppercase(Locale.ROOT)
                    val queued = note.transportTripId.isBlank() &&
                        normalized in setOf("PROGRAMADA", "EN_RUTA", "REPROGRAMAR")
                    financeAuditRepository.recordAuditEvent(
                        companyId = note.companyId,
                        module = "ALMACEN",
                        action = "ESTADO_DESPACHO",
                        documentRef = note.controlNumber,
                        summary = "Despacho de ${note.controlNumber} actualizado a $normalized",
                        actorName = currentUserName,
                        actorRole = activeRoleLabel.value
                    )
                    _snackbarMessage.value = if (queued) {
                        "Solicitud de ruta enviada a Transporte para ${note.controlNumber}. Asígnala en Transporte."
                    } else {
                        "Estado de despacho de ${note.controlNumber} actualizado."
                    }
                }
                .onFailure {
                    _snackbarMessage.value = it.message ?: "Error actualizando estado de despacho"
                }
            _isBusy.value = false
        }
    }

    fun voidDeliveryNote(
        note: DeliveryNote,
        reason: String,
        productsById: Map<String, Product>,
        specialInventoryById: Map<String, SpecialServiceInventoryItem> = emptyMap()
    ) {
        if (!hasActionPermission(ErpActionPermission.VOID_NOTES)) {
            val label = activeRoleLabel.value
            _snackbarMessage.value = "Rol $label sin permiso para anular Notas de Entrega."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.voidDeliveryNote(note, reason, productsById, currentUserName, specialInventoryById)
                .onSuccess {
                    financeAuditRepository.recordAuditEvent(
                        companyId = note.companyId,
                        module = "ALMACEN",
                        action = "ANULACION_NE",
                        documentRef = note.controlNumber,
                        summary = "Nota ${note.controlNumber} (${note.clientName}) anulada y stock reversado. Motivo: $reason",
                        actorName = currentUserName,
                        actorRole = _activeRoleCode.value
                    )
                    _snackbarMessage.value = "Nota ${note.controlNumber} anulada y stock reversado"
                }.onFailure { err ->
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "anulando nota de entrega")
                }
            _isBusy.value = false
        }
    }

    fun deleteDeliveryNoteGerencia(
        note: DeliveryNote,
        reason: String,
        productsById: Map<String, Product>,
        specialInventoryById: Map<String, SpecialServiceInventoryItem> = emptyMap()
    ) {
        if (!isGerenciaOrOwnerNow()) {
            _snackbarMessage.value = "Solo Gerencia General / Administrador puede eliminar Notas de Entrega."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.deleteDeliveryNoteGerencia(
                note = note,
                reason = reason,
                productsById = productsById,
                actorName = currentUserName,
                actorRole = _activeRoleCode.value,
                specialInventoryById = specialInventoryById
            ).onSuccess {
                _snackbarMessage.value = "Nota ${note.controlNumber} eliminada (stock reversado y auditado)."
            }.onFailure { err ->
                _snackbarMessage.value = ErpErrorFormatter.format(err, "eliminando nota de entrega")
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
                _snackbarMessage.value = ErpErrorFormatter.format(err, "creando solicitud")
            }
            _isBusy.value = false
        }
    }

    fun generateCriticalStockPurchaseRequest(snapshot: ErpWorkspaceSnapshot) {
        if (_isBusy.value) return
        val company = snapshot.activeCompany ?: return
        val critical = snapshot.products.filter { it.belowMinimum() }
        if (critical.isEmpty()) {
            _snackbarMessage.value = "No hay productos en stock crítico para esta empresa."
            return
        }
        val existingPendingAuto = snapshot.purchaseRequests.firstOrNull { req ->
            req.companyId == company.id &&
                req.status == PurchaseStatus.PENDIENTE.code &&
                req.title.startsWith("Reposición automática stock crítico", ignoreCase = true)
        }
        if (existingPendingAuto != null) {
            _snackbarMessage.value = "Ya existe una solicitud pendiente de stock crítico (${existingPendingAuto.requestCode})."
            return
        }
        val pricesBySku = snapshot.supplierPrices.groupBy { it.productSku.trim().uppercase(Locale.ROOT) }
        val suppliersById = snapshot.suppliers.associateBy { it.id }

        data class MatchedCritical(
            val product: Product,
            val targetQty: Double,
            val supplier: Supplier?,
            val unitCostUsd: Double
        )

        val matched = critical.map { prod ->
            val targetQty = ((prod.minStock * 2.0) - prod.currentStock).coerceAtLeast(1.0)
            val skuKey = prod.sku.trim().uppercase(Locale.ROOT)
            val bestOffer = pricesBySku[skuKey].orEmpty()
                .filter { it.supplierId in suppliersById && it.unitPriceUsd > 0.0 }
                .minByOrNull { it.netBasePriceUsd(prod.ivaPercent) }
            val sup = bestOffer?.let { suppliersById[it.supplierId] }
            val unitCost = bestOffer?.netBasePriceUsd(prod.ivaPercent) ?: prod.averageCostUsd
            MatchedCritical(prod, targetQty, sup, unitCost)
        }

        val groups = matched.groupBy { it.supplier?.id.orEmpty() }
        viewModelScope.launch {
            _isBusy.value = true
            val createdCodes = mutableListOf<String>()
            var unquotedCount = 0
            var lastError: Throwable? = null
            var curCompany = company

            for ((supId, entries) in groups) {
                val sup = suppliersById[supId]
                if (sup == null) unquotedCount += entries.size
                val groupTitle = if (sup != null) {
                    "Reposición automática stock crítico — ${sup.name} (${entries.size} ítems)"
                } else {
                    "Reposición automática stock crítico — Por cotizar (${entries.size} ítems)"
                }.take(140)
                val groupJust = if (sup != null) {
                    "Alerta de quiebre de stock en ${company.shortName}. Proveedor asignado según mejor precio registrado en matriz."
                } else {
                    "Alerta de quiebre de stock en ${company.shortName}. Ítems sin oferta registrada en proveedores; cotizar antes de aprobar."
                }.take(400)
                val overrides = entries.associate { it.product.id to it.unitCostUsd }
                val res = erpRepository.createPurchaseRequest(
                    company = curCompany,
                    title = groupTitle,
                    requesterName = currentUserName,
                    supplier = sup,
                    urgency = PurchaseUrgency.CRITICA,
                    justification = groupJust,
                    items = entries.map { it.product to it.targetQty },
                    unitCostOverrides = overrides
                )
                res.onSuccess { code ->
                    createdCodes += code
                    curCompany = curCompany.copy(nextOcNumber = curCompany.nextOcNumber + 1)
                }.onFailure { err ->
                    lastError = err
                }
            }

            _snackbarMessage.value = when {
                createdCodes.isNotEmpty() && unquotedCount > 0 ->
                    "Se crearon ${createdCodes.size} orden(es): ${createdCodes.joinToString(", ")}. ($unquotedCount ítem(s) quedaron 'Por cotizar' por no tener precios registrados)."
                createdCodes.isNotEmpty() ->
                    "Se crearon ${createdCodes.size} orden(es) con proveedores reales según matriz de precios: ${createdCodes.joinToString(", ")}."
                lastError != null ->
                    ErpErrorFormatter.format(lastError, "crear la solicitud de stock crítico")
                else -> "No se pudo generar la orden de stock crítico."
            }
            _isBusy.value = false
        }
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
                    _snackbarMessage.value = com.kalpe.app.data.util.ErpErrorFormatter.format(err, "guardar el análisis de compra")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(VM_TAG, "AI purchase analysis timed out", e)
                _snackbarMessage.value = "La evaluación tardó demasiado.\nCausa: Tiempo de espera agotado.\nSolución: Verifica tu conexión e intenta nuevamente."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "AI purchase analysis failed", e)
                _snackbarMessage.value = com.kalpe.app.data.util.ErpErrorFormatter.format(e, "ejecutar el análisis de compra")
            } finally {
                _analyzingRequestId.value = null
            }
        }
    }

    fun decidePurchaseRequest(request: PurchaseRequest, approve: Boolean, notes: String) {
        if (!hasActionPermission(ErpActionPermission.APPROVE_PURCHASES)) {
            _snackbarMessage.value = "Tu rol actual no tiene permiso para aprobar o rechazar Órdenes de Compra."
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
                        actorRole = _activeRoleCode.value
                    )
                    _snackbarMessage.value = if (approve) "Solicitud ${request.requestCode} aprobada" else "Solicitud ${request.requestCode} rechazada"
                }.onFailure { err ->
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "procesar la decisión de compra")
                }
            _isBusy.value = false
        }
    }

    fun receivePurchaseRequest(request: PurchaseRequest, productsById: Map<String, Product>) {
        if (!hasActionPermission(ErpActionPermission.RECEIVE_PURCHASES)) {
            _snackbarMessage.value = "Solo Propietario, Gerencia, Almacén o Administración pueden recibir mercancía al Kardex."
            return
        }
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
                        actorRole = _activeRoleCode.value
                    )
                    _snackbarMessage.value = "Compra ${request.requestCode} recibida e ingresada al Kardex"
                }.onFailure { err ->
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "recibiendo orden de compra")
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
        if (!canPayPurchaseOrdersNow()) {
            _snackbarMessage.value = "Solo Propietario, Gerencia, Administración o Compras pueden registrar pagos o reintegros en órdenes de compra."
            return
        }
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
                    actorRole = _activeRoleCode.value
                )
                _snackbarMessage.value = "Referencia de pago y reintegro guardada en ${request.requestCode}."
            }.onFailure { err ->
                _snackbarMessage.value = ErpErrorFormatter.format(err, "guardando referencia de pago")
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
        items: List<com.kalpe.app.data.model.ErpLineItem>,
        editReason: String
    ) {
        if (!hasActionPermission(ErpActionPermission.APPROVE_PURCHASES)) {
            _snackbarMessage.value = "Tu rol actual no tiene permiso para editar Órdenes de Compra emitidas o aprobadas."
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
        if (!hasActionPermission(ErpActionPermission.APPROVE_PURCHASES)) {
            _snackbarMessage.value = "Tu rol actual no tiene permiso para eliminar Órdenes de Compra."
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
        siteMapsUrl: String = "",
        siteLatitude: Double = 0.0,
        siteLongitude: Double = 0.0,
        serviceDescription: String,
        scheduledDate: String,
        durationDays: Int = 1,
        endDate: String = "",
        supervisorName: String,
        linkedSalesId: String = "",
        linkedSalesCode: String = "",
        transportModality: String = "",
        assignedWorkers: List<AssignedWorkerRef> = emptyList(),
        estimatedCostUsd: Double,
        billedAmountUsd: Double,
        status: SpecialServiceStatus,
        notes: String,
        existingCount: Int,
        assignedMachineryIds: List<String> = emptyList(),
        assignedMachinerySummary: String = "",
        dispatchedItems: List<ErpLineItem> = emptyList()
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            erpRepository.saveSpecialService(
                existingId = existingId,
                company = company,
                serviceCode = serviceCode,
                clientName = clientName,
                siteLocation = siteLocation,
                siteMapsUrl = siteMapsUrl,
                siteLatitude = siteLatitude,
                siteLongitude = siteLongitude,
                serviceDescription = serviceDescription,
                scheduledDate = scheduledDate,
                durationDays = durationDays,
                endDate = endDate,
                supervisorName = supervisorName,
                linkedSalesId = linkedSalesId,
                linkedSalesCode = linkedSalesCode,
                transportModality = transportModality,
                assignedWorkers = assignedWorkers,
                estimatedCostUsd = estimatedCostUsd,
                billedAmountUsd = billedAmountUsd,
                status = status,
                notes = notes,
                existingCount = existingCount,
                assignedMachineryIds = assignedMachineryIds,
                assignedMachinerySummary = assignedMachinerySummary,
                dispatchedItems = dispatchedItems
            ).onSuccess { code ->
                _snackbarMessage.value = if (existingId == null) {
                    "Servicio Especial $code registrado."
                } else {
                    "Servicio Especial $code actualizado."
                }
            }.onFailure { err ->
                _snackbarMessage.value = ErpErrorFormatter.format(err, "guardando servicio especial")
            }
            _isBusy.value = false
        }
    }

    fun reconcileSpecialServiceReturn(
        serviceId: String,
        returnedItems: List<ErpLineItem>,
        missingObservation: String,
        markCompleted: Boolean
    ) = runAction(
        if (markCompleted) "Retorno conciliado, NR emitida y servicio culminado" else "Retorno conciliado y cerrado (NR emitida)"
    ) {
        val currentSnap = (workspaceState.value as? DataLoadState.Success<ErpWorkspaceSnapshot>)?.data
        erpRepository.reconcileSpecialServiceReturn(
            serviceId = serviceId,
            returnedItems = returnedItems,
            missingObservation = missingObservation,
            markCompleted = markCompleted,
            actorName = currentUserName,
            productsById = currentSnap?.products?.associateBy { it.id }.orEmpty(),
            specialInventoryById = currentSnap?.specialServiceInventory?.associateBy { it.id }.orEmpty(),
            company = currentSnap?.activeCompany,
            bcvRate = currentSnap?.settings?.bcvRate ?: 1.0
        )
    }

    fun updateSpecialServiceStatus(serviceId: String, newStatus: SpecialServiceStatus, notes: String? = null) =
        runAction("Servicio Especial marcado como ${newStatus.label}") {
            val currentSnap = (workspaceState.value as? DataLoadState.Success<ErpWorkspaceSnapshot>)?.data
            if (newStatus == SpecialServiceStatus.EN_EJECUCION && currentSnap != null) {
                val targetSvc = currentSnap.specialServices.firstOrNull { it.id == serviceId }
                val targetMachIds = targetSvc?.assignedMachineryIds?.filter { it.isNotBlank() }?.toSet().orEmpty()
                if (targetMachIds.isNotEmpty()) {
                    val conflict = currentSnap.specialServices.firstOrNull { other ->
                        other.id != serviceId &&
                            other.statusEnum() == SpecialServiceStatus.EN_EJECUCION &&
                            other.assignedMachineryIds.any { it in targetMachIds }
                    }
                    if (conflict != null) {
                        val sharedId = conflict.assignedMachineryIds.first { it in targetMachIds }
                        val machName = currentSnap.machineryAssets.firstOrNull { it.id == sharedId }?.let { "${it.code} ${it.description}" } ?: sharedId
                        return@runAction Result.failure(
                            IllegalStateException("Conflicto de maquinaria: $machName ya está en ejecución en ${conflict.serviceCode} (${conflict.clientName}).")
                        )
                    }
                }
            }
            erpRepository.updateSpecialServiceStatus(serviceId, newStatus, notes)
        }

    fun transferBetweenMainAndSpecialPool(
        companyId: String,
        toSpecialPool: Boolean,
        product: Product?,
        specialItem: SpecialServiceInventoryItem?,
        quantity: Double,
        notes: String = ""
    ) = runAction(
        if (toSpecialPool) "Transferido a Inventario Retornable (Servicios Especiales)"
        else "Transferido a Inventario Principal"
    ) {
        erpRepository.transferBetweenMainAndSpecialPool(
            companyId = companyId,
            toSpecialPool = toSpecialPool,
            product = product,
            specialItem = specialItem,
            quantity = quantity,
            actorName = currentUserName,
            notes = notes
        )
    }

    fun deleteSpecialService(serviceId: String) = runAuditedDelete(
        collection = "special_services",
        docId = serviceId,
        module = "SERVICIOS_ESPECIALES",
        label = "Servicio Especial",
        successMessage = "Servicio Especial eliminado"
    ) { erpRepository.deleteSpecialService(serviceId) }

    fun saveSpecialServiceInventoryItem(
        existingId: String?,
        companyId: String,
        code: String,
        name: String,
        category: String,
        uom: String,
        totalQuantity: Double,
        availableQuantity: Double,
        unitValueUsd: Double,
        conditionStatus: SpecialInventoryStatus,
        notes: String
    ) = runAction(if (existingId == null) "Material retornable agregado al inventario" else "Material retornable actualizado") {
        erpRepository.saveSpecialServiceInventoryItem(
            existingId = existingId,
            companyId = companyId,
            code = code,
            name = name,
            category = category,
            uom = uom,
            totalQuantity = totalQuantity,
            availableQuantity = availableQuantity,
            unitValueUsd = unitValueUsd,
            conditionStatus = conditionStatus,
            notes = notes
        )
    }

    fun deleteSpecialServiceInventoryItem(itemId: String) = runAuditedDelete(
        collection = "special_service_inventory",
        docId = itemId,
        module = "INVENTARIO_RETORNABLE",
        label = "Material retornable",
        successMessage = "Material eliminado del inventario retornable"
    ) { erpRepository.deleteSpecialServiceInventoryItem(itemId) }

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
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "leer el archivo adjunto")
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
                _executiveAiState.value = AiPanelState.Error(com.kalpe.app.data.util.ErpErrorFormatter.format(e, "consultar el Asesor Ejecutivo"))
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

    fun markTourMissionCompleted(targetKey: String) {
        val updated = _completedTourMissions.value + targetKey
        _completedTourMissions.value = updated
        viewModelScope.launch(Dispatchers.IO) {
            rolePrefs.edit()
                .putString("tutorial_missions_done_v4", updated.joinToString(","))
                .apply()
        }
    }

    fun resetTutorialProgress() {
        _completedTourModules.value = emptySet()
        _completedTourMissions.value = emptySet()
        viewModelScope.launch(Dispatchers.IO) {
            rolePrefs.edit()
                .remove("tutorial_modules_done_v4")
                .remove("tutorial_missions_done_v4")
                .putBoolean("tutorial_completed_v4", false)
                .apply()
        }
        reopenTutorial(openDirectory = true)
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
        bootSize: String,
        workStartTime: String = "07:00",
        workEndTime: String = "16:00",
        workDaysPattern: String = "Lun-Vie",
        isInterdiario: Boolean = false
    ) = runAction(if (existingId == null) "Trabajador registrado" else "Ficha del trabajador actualizada") {
        eppMachineryRepository.saveWorker(
            existingId, companyId, companyName, cedula, fullName, role,
            workCenter, status, hireDate, exitDate, shirtSize, pantsSize, bootSize,
            workStartTime, workEndTime, workDaysPattern, isInterdiario
        )
    }

    fun deleteWorker(workerId: String) = runAuditedDelete(
        collection = "workers",
        docId = workerId,
        module = "PERSONAL",
        label = "Trabajador",
        successMessage = "Trabajador eliminado del listado"
    ) { eppMachineryRepository.deleteWorker(workerId) }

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
                _snackbarMessage.value = ErpErrorFormatter.format(err, "registrando movimiento EPP")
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
                _snackbarMessage.value = ErpErrorFormatter.format(err, "registrando nota EPP")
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
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "importando trabajadores")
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

    fun deleteMachineryAsset(assetId: String) = runAuditedDelete(
        collection = "machinery_assets",
        docId = assetId,
        module = "MAQUINARIA",
        label = "Equipo de maquinaria",
        successMessage = "Equipo eliminado del inventario"
    ) { eppMachineryRepository.deleteMachineryAsset(assetId) }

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
                _snackbarMessage.value = ErpErrorFormatter.format(err, "registrando movimiento de equipo")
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

    fun deleteMaintenanceTask(taskId: String) = runAuditedDelete(
        collection = "maintenance_tasks",
        docId = taskId,
        module = "MANTENIMIENTO",
        label = "Visita de mantenimiento",
        successMessage = "Visita eliminada del cronograma"
    ) { eppMachineryRepository.deleteMaintenanceTask(taskId) }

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
        existingTasks: List<MaintenanceTask>,
        overwriteExisting: Boolean = false
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val cleanYm = yearMonth.trim()
                val configs = _machineryCatalog.value.serviceConfigs.filter { it.included }
                val technicians = machineryTechniciansFlow.value.filter { it.companyId == companyId && it.active }
                val techNamesPool = technicians.map { it.fullName.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                val existingMonthTasks = existingTasks.filter {
                    it.companyId == companyId && it.scheduledDate.startsWith("$cleanYm-")
                }
                if (existingMonthTasks.isNotEmpty() && !overwriteExisting) {
                    _snackbarMessage.value = "Ya existe un cronograma planificado para $cleanYm (${existingMonthTasks.size} visitas). Puedes sobrescribirlo o borrar ese mes."
                    return@launch
                }
                val needsDefaultTech = configs.any { it.techV1.isBlank() }
                if (needsDefaultTech && techNamesPool.isEmpty()) {
                    _snackbarMessage.value = "Agrega al menos un técnico en 'Técnicos' (desde Trabajadores o Externo) antes de generar el cronograma."
                    return@launch
                }

                if (existingMonthTasks.isNotEmpty() && overwriteExisting) {
                    val delRes = eppMachineryRepository.deleteMaintenanceTasksForMonth(companyId, cleanYm)
                    if (delRes.isFailure) {
                        _snackbarMessage.value = ErpErrorFormatter.format(delRes.exceptionOrNull(), "sobrescribir el mes $cleanYm")
                        return@launch
                    }
                }

                val existingKeys = existingTasks
                    .filterNot { overwriteExisting && it.companyId == companyId && it.scheduledDate.startsWith("$cleanYm-") }
                    .filter { it.scheduledDate.startsWith("$cleanYm-") }
                    .map { "${it.assetCode.uppercase()}|${it.scheduledDate}" }
                    .toMutableSet()

                fun resolveAllowedDate(rawDay: Int, techName: String): String {
                    val parts = cleanYm.split("-")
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
                        return "$cleanYm-${desired.toString().padStart(2, '0')}"
                    }
                    for (offset in 1..maxDay) {
                        val fwd = desired + offset
                        if (fwd <= maxDay && isAllowedDay(fwd)) {
                            return "$cleanYm-${fwd.toString().padStart(2, '0')}"
                        }
                        val back = desired - offset
                        if (back >= 1 && isAllowedDay(back)) {
                            return "$cleanYm-${back.toString().padStart(2, '0')}"
                        }
                    }
                    return "$cleanYm-${desired.toString().padStart(2, '0')}"
                }

                var createdCount = 0
                configs.forEachIndexed { cfgIndex, cfg ->
                    val locAssets = assets.filter {
                        it.currentLocation.equals(cfg.location, ignoreCase = true) &&
                            it.statusEnum() == MachineryStatus.OPERATIVA
                    }
                    val freq = MaintenanceFrequency.fromCode(cfg.frequency)
                    val fallbackTech = techNamesPool.getOrNull(cfgIndex % techNamesPool.size.coerceAtLeast(1)).orEmpty()
                    val tech1 = cfg.techV1.ifBlank { fallbackTech }
                    if (tech1.isBlank()) return@forEachIndexed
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
                _machineryCatalog.value = _machineryCatalog.value.copy(activePeriod = cleanYm)
                _snackbarMessage.value = if (createdCount > 0) {
                    val verb = if (overwriteExisting && existingMonthTasks.isNotEmpty()) "sobrescrito" else "generado"
                    "Cronograma $cleanYm $verb respetando días disponibles de técnicos: $createdCount visitas."
                } else {
                    "No se generaron nuevas visitas para $cleanYm (verifica sedes incluidas y equipos operativos)."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun clearMaintenanceMonth(companyId: String, yearMonth: String) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val targetIds = (workspaceState.value as? DataLoadState.Success<ErpWorkspaceSnapshot>)?.data
                    ?.maintenanceTasks
                    ?.filter { it.companyId == companyId && it.scheduledDate.trim().startsWith("${yearMonth.trim()}-") }
                    ?.map { it.id }
                    ?.filter { it.isNotBlank() }
                    ?.take(100)
                    .orEmpty()
                val backups = targetIds.mapNotNull { id ->
                    financeAuditRepository.captureDocumentSnapshot("maintenance_tasks", id)
                }
                eppMachineryRepository.deleteMaintenanceTasksForMonth(companyId, yearMonth)
                    .onSuccess { deleted ->
                        var backedUp = 0
                        backups.forEach { (compId, capturedId, json) ->
                            val docRef = runCatching {
                                org.json.JSONObject(json).optString("scheduledDate").takeIf { it.isNotBlank() }
                            }.getOrNull() ?: yearMonth
                            financeAuditRepository.recordAuditEvent(
                                companyId = compId.ifBlank { companyId },
                                module = "MANTENIMIENTO",
                                action = "ELIMINACION",
                                documentRef = docRef.take(60),
                                summary = "Visita de mantenimiento $yearMonth eliminada ($docRef). Respaldo disponible para restauración.",
                                actorName = currentUserName,
                                actorRole = _activeRoleCode.value,
                                snapshotCollection = "maintenance_tasks",
                                snapshotDocId = capturedId,
                                snapshotJson = json,
                                restorable = true
                            )
                            backedUp++
                        }
                        _snackbarMessage.value = if (deleted > 0) {
                            "Cronograma $yearMonth borrado ($deleted visitas eliminadas, $backedUp respaldadas en Auditoría)."
                        } else {
                            "No había visitas planificadas para $yearMonth."
                        }
                    }
                    .onFailure { err ->
                        _snackbarMessage.value = ErpErrorFormatter.format(err, "borrar el cronograma de mantenimiento $yearMonth")
                    }
            } finally {
                _isBusy.value = false
            }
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
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "importando maquinarias")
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
                actorRole = _activeRoleCode.value,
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
                _snackbarMessage.value = ErpErrorFormatter.format(err, "registrando factura en Cuentas por Pagar")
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
            actorRole = _activeRoleCode.value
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
        if (!hasActionPermission(ErpActionPermission.PAY_INVOICES)) {
            _snackbarMessage.value = "Rol ${activeRoleLabel.value} sin permiso de tesorería."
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
                actorRole = _activeRoleCode.value,
                paymentProofRef = paymentProofRef,
                paymentBsAmount = paymentBsAmount
            ).onSuccess { newStatus ->
                _snackbarMessage.value = if (newStatus == InvoiceStatus.PAGADA) {
                    "Factura ${invoice.invoiceNumber} pagada con comprobante y asentada en Contabilidad."
                } else {
                    "Abono registrado en ${invoice.invoiceNumber} y asentado en Contabilidad."
                }
            }.onFailure { err ->
                _snackbarMessage.value = com.kalpe.app.data.util.ErpErrorFormatter.format(err, "registrar el pago de la factura")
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
            actorRole = _activeRoleCode.value
        )
    }

    fun registerInvoiceRefund(
        invoice: VendorInvoice,
        refundUsd: Double,
        refundRef: String,
        refundReason: String
    ) {
        if (!hasActionPermission(ErpActionPermission.PAY_INVOICES)) {
            _snackbarMessage.value = "Rol ${activeRoleLabel.value} sin permiso de tesorería."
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
                actorRole = _activeRoleCode.value
            ).onSuccess { totalRefund ->
                _snackbarMessage.value = "Reintegro registrado en ${invoice.invoiceNumber} y asentado en Contabilidad (Total: $${String.format(Locale.US, "%.2f", totalRefund)})."
            }.onFailure { err ->
                _snackbarMessage.value = com.kalpe.app.data.util.ErpErrorFormatter.format(err, "registrar el reintegro")
            }
            _isBusy.value = false
        }
    }

    fun voidVendorInvoice(invoice: VendorInvoice, reason: String) {
        if (!hasActionPermission(ErpActionPermission.PAY_INVOICES)) {
            _snackbarMessage.value = "No se puede anular la factura ${invoice.invoiceNumber}.\nCausa: Tu rol no tiene permiso de tesorería.\nSolución: Solicita a Gerencia o Administración realizar la anulación."
            return
        }
        runAction("Factura ${invoice.invoiceNumber} anulada y trazabilidad conservada") {
            financeAuditRepository.voidVendorInvoice(invoice, reason, currentUserName, _activeRoleCode.value)
        }
    }

    fun deleteVendorInvoice(invoice: VendorInvoice) {
        val check = com.kalpe.app.data.util.SafeDeletionPolicy.checkVendorInvoiceDeletion(invoice)
        if (!check.allowed) {
            _snackbarMessage.value = check.message
            return
        }
        runAuditedDelete(
            collection = "vendor_invoices",
            docId = invoice.id,
            module = "CXP_FISCAL",
            label = "Factura de proveedor",
            successMessage = "Factura eliminada de Cuentas por Pagar (respaldada en Auditoría)."
        ) {
            financeAuditRepository.deleteVendorInvoice(invoice)
        }
    }

    // --- CLIENT INVOICING (FACTURACION A CLIENTES - ADMINISTRACION) ---

    fun createClientInvoice(
        company: Company,
        salesOpportunityId: String,
        salesProposalCode: String,
        clientName: String,
        clientRif: String,
        issueDate: String,
        dueDate: String,
        items: List<ErpLineItem>,
        subtotalOverrideUsd: Double?,
        applyIva: Boolean,
        bcvRate: Double,
        notes: String,
        existingInvoiceCount: Int
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            financeAuditRepository.createClientInvoice(
                company = company,
                salesOpportunityId = salesOpportunityId,
                salesProposalCode = salesProposalCode,
                clientName = clientName,
                clientRif = clientRif,
                issueDate = issueDate,
                dueDate = dueDate,
                items = items,
                subtotalOverrideUsd = subtotalOverrideUsd,
                applyIva = applyIva,
                bcvRate = bcvRate,
                notes = notes,
                existingInvoiceCount = existingInvoiceCount,
                actorName = currentUserName,
                actorRole = _activeRoleCode.value
            ).onSuccess { invNo ->
                _snackbarMessage.value = "Factura $invNo emitida al cliente $clientName."
            }.onFailure { err ->
                _snackbarMessage.value = com.kalpe.app.data.util.ErpErrorFormatter.format(err, "emitir la factura al cliente")
            }
            _isBusy.value = false
        }
    }

    fun registerClientInvoiceCollection(
        invoice: ClientInvoice,
        amountUsd: Double,
        paymentMethod: PaymentInstrument,
        paymentRef: String,
        notes: String,
        bcvRate: Double
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            financeAuditRepository.registerClientInvoiceCollection(
                invoice = invoice,
                amountUsd = amountUsd,
                paymentMethod = paymentMethod,
                paymentRef = paymentRef,
                notes = notes,
                bcvRate = bcvRate,
                actorName = currentUserName,
                actorRole = _activeRoleCode.value
            ).onSuccess { st ->
                _snackbarMessage.value = if (st == ClientInvoiceStatus.COBRADA) {
                    "Factura ${invoice.invoiceNumber} cobrada totalmente y asentada en Ingresos."
                } else {
                    "Abono de cobro registrado en ${invoice.invoiceNumber} y asentado en Contabilidad."
                }
            }.onFailure { err ->
                _snackbarMessage.value = com.kalpe.app.data.util.ErpErrorFormatter.format(err, "registrar el cobro de la factura")
            }
            _isBusy.value = false
        }
    }

    fun voidClientInvoice(invoice: ClientInvoice, reason: String) = runAction("Factura ${invoice.invoiceNumber} anulada") {
        financeAuditRepository.voidClientInvoice(invoice, reason, currentUserName, _activeRoleCode.value)
    }

    fun deleteClientInvoice(invoice: ClientInvoice) {
        val check = com.kalpe.app.data.util.SafeDeletionPolicy.checkClientInvoiceDeletion(invoice)
        if (!check.allowed) {
            _snackbarMessage.value = check.message
            return
        }
        runAuditedDelete(
            collection = "client_invoices",
            docId = invoice.id,
            module = "FACTURACION_CLIENTES",
            label = "Factura de cliente",
            successMessage = "Factura eliminada (respaldada en Auditoría)."
        ) {
            financeAuditRepository.deleteClientInvoice(invoice)
        }
    }

    // --- PROJECTS, MULTI-USER WORKSPACES & REAL DATA LOADER ---

    fun openProject(workspace: SharedWorkspace) {
        viewModelScope.launch {
            _isBusy.value = true
            _streamError.value = null
            _executiveAiState.value = AiPanelState.Idle
            resetActiveQuoteEditorState()
            _selectedDestination.value = ErpDestination.DASHBOARD

            val isOwner = workspace.isOwner(currentUserId)
            val currentVersion = erpRepository.getWorkspaceDataVersion(workspace.id)

            if (isOwner && (currentVersion == null || !erpRepository.hasAnyCompanyInWorkspace(workspace.id))) {
                _projectSyncStatus.value = "Verificando configuración y empresa base del espacio..."
                erpRepository.initializeBlankProjectWorkspace(
                    workspaceId = workspace.id,
                    projectName = workspace.name
                )
                _projectSyncStatus.value = null
            }

            workspaceSession.setActiveWorkspaceId(workspace.id)
            val assignedCode = if (isOwner) {
                ErpUserRole.GERENCIA.code
            } else {
                workspace.roleCodeForUser(currentUserId)
            }
            _activeRoleCode.value = assignedCode
            _activeRole.value = ErpUserRole.fromCode(assignedCode)
            if (isOwner) {
                rolePrefs.edit().putString("active_role", ErpUserRole.GERENCIA.code).apply()
            } else {
                val assignedCompanyId = workspace.companyIdForUser(currentUserId)
                if (assignedCompanyId.isNotBlank()) {
                    runCatching { erpRepository.setActiveCompany(assignedCompanyId) }
                }
            }
            _projectSelectedInSession.value = true
            _isBusy.value = false
        }
    }

    fun returnToProjectSelector() {
        _streamError.value = null
        _executiveAiState.value = AiPanelState.Idle
        resetActiveQuoteEditorState()
        _selectedDestination.value = ErpDestination.DASHBOARD
        _projectSelectedInSession.value = false
    }

    fun createBlankProject(
        projectName: String,
        firstCompanyName: String?,
        firstCompanyShortName: String?,
        firstCompanyRif: String?,
        industryProfile: String? = null,
        enabledModules: List<String>? = null
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val cleanProjectName = projectName.trim()
            _projectSyncStatus.value = "Guardando espacio '$cleanProjectName' en la nube..."
            teamWorkspaceRepository.createSharedWorkspace(
                name = cleanProjectName,
                copyPersonalData = false,
                industryProfile = industryProfile,
                enabledModules = enabledModules
            )
                .onSuccess { wsId ->
                    _projectSyncStatus.value = "Configurando empresa inicial y parámetros del espacio..."
                    erpRepository.initializeBlankProjectWorkspace(
                        workspaceId = wsId,
                        projectName = cleanProjectName,
                        firstCompanyName = firstCompanyName,
                        firstCompanyShortName = firstCompanyShortName,
                        firstCompanyRif = firstCompanyRif,
                        industryProfile = industryProfile,
                        enabledModules = enabledModules
                    ).onSuccess {
                        _streamError.value = null
                        _executiveAiState.value = AiPanelState.Idle
                        resetActiveQuoteEditorState()
                        _selectedDestination.value = ErpDestination.DASHBOARD
                        workspaceSession.setActiveWorkspaceId(wsId)
                        _activeRoleCode.value = ErpUserRole.GERENCIA.code
                        _activeRole.value = ErpUserRole.GERENCIA
                        _projectSelectedInSession.value = true
                        refreshProjects()
                        _snackbarMessage.value = "Espacio '$cleanProjectName' creado y guardado en la nube."
                    }.onFailure { err ->
                        _snackbarMessage.value = ErpErrorFormatter.format(err, "inicializando el espacio en la nube")
                    }
                }
                .onFailure { err ->
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "guardar el espacio. Verifica tu conexión")
                }
            _projectSyncStatus.value = null
            _isBusy.value = false
        }
    }

    fun createDemoSampleProject() {
        viewModelScope.launch {
            _isBusy.value = true
            _projectSyncStatus.value = "Creando espacio de demostración Kálpe Demo..."
            val created = teamWorkspaceRepository.createSharedWorkspace("Demo Kálpe", copyPersonalData = false)
            val targetWsId = created.getOrElse { err ->
                _projectSyncStatus.value = null
                _isBusy.value = false
                _snackbarMessage.value = ErpErrorFormatter.format(err, "crear el espacio de demostración")
                return@launch
            }

            erpRepository.loadDemoSampleIntoWorkspace(
                workspaceId = targetWsId,
                onStatus = { status -> _projectSyncStatus.value = status }
            ).onSuccess { summary ->
                _snackbarMessage.value =
                    "Espacio Demo Kálpe listo: ${summary.companiesCount} empresas, ${summary.productsCount} productos y ${summary.workersCount} operarios ficticios."
                _streamError.value = null
                _executiveAiState.value = AiPanelState.Idle
                resetActiveQuoteEditorState()
                _selectedDestination.value = ErpDestination.DASHBOARD
                workspaceSession.setActiveWorkspaceId(targetWsId)
                _activeRoleCode.value = ErpUserRole.GERENCIA.code
                _activeRole.value = ErpUserRole.GERENCIA
                _projectSelectedInSession.value = true
                refreshProjects()
            }.onFailure { err ->
                _snackbarMessage.value = ErpErrorFormatter.format(err, "cargando datos de demostración")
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
                    _activeRoleCode.value = ErpUserRole.GERENCIA.code
                    _activeRole.value = ErpUserRole.GERENCIA
                    _projectSelectedInSession.value = true
                    _snackbarMessage.value = "Proyecto '$name' activado. Ya puedes crear códigos y QR."
                }
                .onFailure { err ->
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "crear el proyecto")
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

    fun generateOrRotateCompanyInviteCode(
        workspace: SharedWorkspace,
        company: Company,
        roleCode: String,
        maxUses: Int,
        areaPosition: String = "",
        label: String = ""
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            teamWorkspaceRepository.generateOrRotateCompanyInviteCode(
                workspace = workspace,
                company = company,
                roleCode = roleCode,
                maxUses = maxUses,
                areaPosition = areaPosition,
                label = label
            ).onSuccess { generated ->
                val roleName = workspace.roleLabelForCode(roleCode)
                _snackbarMessage.value = "Código único '$generated' generado para ${company.shortName} ($roleName)."
            }.onFailure { err ->
                _snackbarMessage.value = ErpErrorFormatter.format(err, "generar el código único de la empresa")
            }
            _isBusy.value = false
        }
    }

    fun createCustomInviteCode(
        workspace: SharedWorkspace,
        rawCode: String,
        roleCode: String,
        label: String,
        maxUses: Int,
        areaPosition: String = "",
        companyId: String = "",
        companyName: String = ""
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            teamWorkspaceRepository.createCustomInviteCode(
                workspace = workspace,
                rawCode = rawCode,
                roleCode = roleCode,
                label = label,
                maxUses = maxUses,
                areaPosition = areaPosition,
                companyId = companyId,
                companyName = companyName
            ).onSuccess { normalized ->
                val roleLabel = workspace.roleLabelForCode(roleCode)
                _snackbarMessage.value = "Código '$normalized' ($roleLabel) creado y listo para compartir o mostrar código QR."
            }.onFailure { err ->
                _snackbarMessage.value = ErpErrorFormatter.format(err, "crear el código de acceso")
            }
            _isBusy.value = false
        }
    }

    fun updateInviteCode(
        codeDoc: WorkspaceInviteCode,
        assignedRoleCode: String,
        label: String,
        areaPosition: String,
        maxUses: Int,
        active: Boolean,
        companyId: String = codeDoc.companyId,
        companyName: String = codeDoc.companyName
    ) = runAction("Código ${codeDoc.code} actualizado") {
        teamWorkspaceRepository.updateInviteCode(
            codeDoc = codeDoc,
            assignedRoleCode = assignedRoleCode,
            label = label,
            areaPosition = areaPosition,
            maxUses = maxUses,
            active = active,
            companyId = companyId,
            companyName = companyName
        )
    }

    fun toggleInviteCodeActive(codeDoc: WorkspaceInviteCode, active: Boolean) =
        runAction(if (active) "Código ${codeDoc.code} activado" else "Código ${codeDoc.code} desactivado") {
            teamWorkspaceRepository.toggleInviteCodeActive(codeDoc, active)
        }

    fun deleteInviteCode(code: String) = runAction("Código $code eliminado") {
        teamWorkspaceRepository.deleteInviteCode(code)
    }

    fun verifyAndOpenSharedWorkspace(
        workspace: SharedWorkspace,
        username: String,
        password: String,
        onError: (String) -> Unit
    ) {
        if (workspace.isOwner(currentUserId)) {
            openProject(workspace)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            teamWorkspaceRepository.verifyMemberWorkspaceCredential(workspace, username, password)
                .onSuccess { cred ->
                    _isBusy.value = false
                    openProject(workspace)
                    _snackbarMessage.value = "Acceso validado para @${cred.username} (${workspace.name})."
                }
                .onFailure { err ->
                    _isBusy.value = false
                    onError(ErpErrorFormatter.format(err, "verificar el usuario o clave para este proyecto"))
                }
        }
    }

    fun joinWorkspaceByCode(rawInput: String) {
        viewModelScope.launch {
            _isBusy.value = true
            teamWorkspaceRepository.requestJoinByCode(rawInput)
                .onSuccess { req ->
                    _snackbarMessage.value =
                        "Solicitud enviada a Gerencia de '${req.workspaceName}'. Espera su aprobación y el usuario/clave asignado."
                }
                .onFailure { err ->
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "enviar la solicitud de acceso")
                }
            _isBusy.value = false
        }
    }

    fun approveAccessRequest(
        workspace: SharedWorkspace,
        request: WorkspaceAccessRequest,
        assignedRoleCode: String,
        assignedUsername: String,
        rawPassword: String,
        companyId: String = request.companyId,
        companyName: String = request.companyName
    ) = runAction(
        "Acceso aprobado para ${request.applicantEmail.ifBlank { request.applicantName }} (@${assignedUsername.trim().lowercase(Locale.US)})"
    ) {
        teamWorkspaceRepository.approveAccessRequest(
            workspace = workspace,
            request = request,
            assignedRoleCode = assignedRoleCode,
            assignedUsername = assignedUsername,
            rawPassword = rawPassword,
            companyId = companyId,
            companyName = companyName
        )
    }

    fun rejectAccessRequest(
        request: WorkspaceAccessRequest,
        reason: String
    ) = runAction("Solicitud de ${request.applicantEmail.ifBlank { request.applicantName }} rechazada") {
        teamWorkspaceRepository.rejectAccessRequest(request, reason)
    }

    fun assignOrResetMemberCredential(
        workspace: SharedWorkspace,
        memberUid: String,
        memberEmail: String,
        memberName: String,
        assignedRoleCode: String,
        assignedUsername: String,
        rawPassword: String,
        companyId: String = workspace.companyIdForUser(memberUid),
        companyName: String = ""
    ) = runAction("Usuario y clave asignados a @${assignedUsername.trim().lowercase(Locale.US)}") {
        teamWorkspaceRepository.assignOrResetMemberCredential(
            workspace = workspace,
            memberUid = memberUid,
            memberEmail = memberEmail,
            memberName = memberName,
            assignedRoleCode = assignedRoleCode,
            assignedUsername = assignedUsername,
            rawPassword = rawPassword,
            companyId = companyId,
            companyName = companyName
        )
    }

    fun updateTeamMemberRole(
        workspace: SharedWorkspace,
        memberUid: String,
        newRoleCode: String,
        companyId: String? = null,
        companyName: String = ""
    ) = runAction("Rol actualizado a ${workspace.roleLabelForCode(newRoleCode)}") {
        teamWorkspaceRepository.updateMemberRole(workspace, memberUid, newRoleCode, companyId, companyName)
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

    fun updateRolePermissions(workspace: SharedWorkspace, roleCode: String, allowedModuleCodes: List<String>) =
        runAction("Permisos actualizados para el rol ${workspace.roleLabelForCode(roleCode)}") {
            teamWorkspaceRepository.updateRolePermissions(workspace, roleCode, allowedModuleCodes)
        }

    fun saveCustomRole(workspace: SharedWorkspace, roleDef: CustomRoleDefinition) {
        viewModelScope.launch {
            _isBusy.value = true
            teamWorkspaceRepository.saveCustomRole(workspace, roleDef)
                .onSuccess { saved ->
                    _snackbarMessage.value = "Rol personalizado '${saved.label}' guardado."
                }.onFailure { err ->
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "guardar el rol personalizado")
                }
            _isBusy.value = false
        }
    }

    fun deleteCustomRole(workspace: SharedWorkspace, roleCode: String) {
        viewModelScope.launch {
            _isBusy.value = true
            teamWorkspaceRepository.deleteCustomRole(workspace, roleCode)
                .onSuccess {
                    _snackbarMessage.value = "Rol personalizado eliminado."
                }.onFailure { err ->
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "eliminar el rol")
                }
            _isBusy.value = false
        }
    }

    fun setProjectSecurityPin(
        workspace: SharedWorkspace,
        newPin: String,
        onResult: ((Boolean, String?) -> Unit)? = null
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            teamWorkspaceRepository.setProjectSecurityPin(workspace, newPin)
                .onSuccess {
                    _snackbarMessage.value = "PIN de seguridad guardado para '${workspace.name}'."
                    onResult?.invoke(true, null)
                }
                .onFailure { err ->
                    val msg = ErpErrorFormatter.format(err, "guardar el PIN del proyecto")
                    _snackbarMessage.value = msg
                    onResult?.invoke(false, msg)
                }
            _isBusy.value = false
        }
    }

    fun verifyProjectSecurityPin(
        workspace: SharedWorkspace,
        rawPin: String,
        onResult: (TeamWorkspaceRepository.PinVerifyStatus, String?) -> Unit
    ) {
        viewModelScope.launch {
            teamWorkspaceRepository.verifyProjectSecurityPin(workspace, rawPin)
                .onSuccess { status ->
                    val msg = when (status) {
                        TeamWorkspaceRepository.PinVerifyStatus.MATCH -> null
                        TeamWorkspaceRepository.PinVerifyStatus.MISMATCH ->
                            "El PIN ingresado no coincide con el guardado en el servidor. Intenta nuevamente o restablécelo como Propietario."
                        TeamWorkspaceRepository.PinVerifyStatus.NOT_CONFIGURED ->
                            "No hay un PIN guardado en el servidor para '${workspace.name}'. Crea uno nuevo ahora."
                    }
                    onResult(status, msg)
                }
                .onFailure { err ->
                    onResult(
                        TeamWorkspaceRepository.PinVerifyStatus.MISMATCH,
                        ErpErrorFormatter.format(err, "verificar el PIN")
                    )
                }
        }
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
                    _snackbarMessage.value = ErpErrorFormatter.format(err, "borrar el proyecto")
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
    ) = runAction(
        when {
            status == PayrollStatus.PAGADA -> "Recibo de nómina pagado y asentado en Contabilidad"
            existingId == null -> "Recibo de nómina registrado"
            else -> "Recibo de nómina actualizado"
        }
    ) {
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

    fun voidPayrollRecord(record: PayrollRecord, reason: String) = runAction(
        "Recibo de nómina anulado${if (record.statusEnum() == PayrollStatus.PAGADA) " y revertido en Contabilidad" else ""}"
    ) {
        departmentRepository.voidPayrollRecord(record, reason, currentUserName, _activeRoleCode.value)
    }

    fun deletePayrollRecord(id: String) {
        val snap = (workspaceState.value as? DataLoadState.Success<ErpWorkspaceSnapshot>)?.data
        val record = snap?.payrollRecords?.firstOrNull { it.id == id }
        if (record != null) {
            val check = com.kalpe.app.data.util.SafeDeletionPolicy.checkPayrollDeletion(record)
            if (!check.allowed) {
                _snackbarMessage.value = check.message
                return
            }
        }
        runAuditedDelete(
            collection = "payroll_records",
            docId = id,
            module = "NOMINA_RRHH",
            label = "Recibo de nómina",
            successMessage = "Registro de nómina eliminado (respaldado en Auditoría)."
        ) {
            departmentRepository.deletePayrollRecord(id)
        }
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
        uniformCondition: String = "NUEVO",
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
            val isUsed = candidate.uniformCondition.equals("USADO", true) || candidate.uniformCondition.equals("UM24", true)
            val cond = if (isUsed) "USADO" else "NUEVO"
            val condDesc = if (isUsed) "Usado o Recuperado" else "Nuevo"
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
                    carrierName = "Retiro Talento Humano / Almacén",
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
                        targetDepartment = "Almacén -> Talento Humano",
                        subject = "Salida Uniforme $cond ($ne): Camisa $shirt, Pantalón $pants, Bota $boots",
                        status = ReceptionStatus.EN_ESPERA,
                        handledBy = currentUserName,
                        notes = "Validar entrega de uniforme $condDesc al nuevo ingreso.",
                        direction = ReceptionLogDirection.SALIDA,
                        linkedModule = "SELECCION_UNIFORMES",
                        documentRef = ne,
                        validated = false
                    )
                }.onFailure { err ->
                    statusDetail = ErpErrorFormatter.format(err, "emitir nota automática")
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
                        rubro = com.kalpe.app.data.model.ProductRubro.UNIFORMES_EPP.code
                    )
                )
                erpRepository.createSalesRfqPurchaseRequest(
                    company = company,
                    proposalCode = "TALENTO-$cond",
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
                actorRole = _activeRoleCode.value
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
                _snackbarMessage.value = com.kalpe.app.data.util.ErpErrorFormatter.format(err, "contratar al postulante")
            }
            _isBusy.value = false
        }
    }

    fun deleteRecruitmentCandidate(id: String) = runAuditedDelete(
        collection = "recruitment_candidates",
        docId = id,
        module = "SELECCION_RRHH",
        label = "Postulante",
        successMessage = "Postulante eliminado (respaldado en Auditoría)."
    ) {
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
        actionsTaken: String,
        assignedLeaderUid: String = ""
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
            actionsTaken = actionsTaken,
            assignedLeaderUid = assignedLeaderUid
        )
    }

    fun deleteOperationSupervision(id: String) = runAuditedDelete(
        collection = "operation_supervisions",
        docId = id,
        module = "OPERACIONES",
        label = "Reporte de supervisión",
        successMessage = "Reporte de supervisión eliminado (respaldado en Auditoría)."
    ) {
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
        recruitmentNotified: Boolean = false,
        costBaseUsd: Double = 0.0,
        marginPercent: Double = 30.0,
        pricingMode: String = "AUTO_MARGIN",
        linkedQuoteTitle: String = "",
        selectedSupplierName: String = "",
        clientId: String = "",
        clientRif: String = "",
        clientLegalName: String = "",
        clientAddress: String = "",
        clientMapsUrl: String = "",
        corporateEmails: List<String> = emptyList(),
        contacts: List<DirectoryContact> = emptyList(),
        paymentTerms: String = "",
        syncToClientDirectory: Boolean = false,
        selectedSupplierId: String = "",
        linkedQuoteRequestId: String = "",
        linkedQuoteRequestCode: String = ""
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val resolvedClientId = if (syncToClientDirectory && clientName.trim().length >= 2) {
                syncClientDirectoryFromOpportunity(
                    companyId = companyId,
                    explicitClientId = clientId,
                    clientName = clientName.trim(),
                    rif = clientRif.trim(),
                    legalName = clientLegalName.trim(),
                    address = clientAddress.trim(),
                    mapsUrl = clientMapsUrl.trim(),
                    contactName = contactName.trim(),
                    contactPhone = contactPhone.trim(),
                    corporateEmails = corporateEmails,
                    contacts = contacts,
                    paymentTerms = paymentTerms.trim()
                )
            } else {
                clientId
            }

            val result = departmentRepository.saveSalesOpportunity(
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
                recruitmentNotified = recruitmentNotified,
                costBaseUsd = costBaseUsd,
                marginPercent = marginPercent,
                pricingMode = pricingMode,
                linkedQuoteTitle = linkedQuoteTitle,
                selectedSupplierName = selectedSupplierName,
                clientId = resolvedClientId,
                clientRif = clientRif,
                clientLegalName = clientLegalName,
                clientAddress = clientAddress,
                clientMapsUrl = clientMapsUrl,
                corporateEmails = corporateEmails,
                contacts = contacts,
                paymentTerms = paymentTerms,
                selectedSupplierId = selectedSupplierId,
                linkedQuoteRequestId = linkedQuoteRequestId,
                linkedQuoteRequestCode = linkedQuoteRequestCode
            )
            result.onSuccess {
                val baseMsg = if (existingId == null) "Oportunidad comercial creada" else "Oportunidad comercial actualizada"
                val syncSuffix = if (syncToClientDirectory && resolvedClientId.isNotBlank()) " y cliente sincronizado en Cartera." else "."
                _snackbarMessage.value = "$baseMsg$syncSuffix"
            }.onFailure { err ->
                _snackbarMessage.value = ErpErrorFormatter.format(err, "guardar la oportunidad comercial")
            }
            _isBusy.value = false
        }
    }

    fun saveSalesQuoteRequest(
        existingId: String?,
        companyId: String,
        requestCode: String,
        salesOpportunityId: String,
        salesProposalCode: String,
        clientName: String,
        requestDate: String,
        status: String,
        items: List<SalesQuoteRequestItem>,
        notes: String = "",
        purchasesNotes: String = "",
        respondedByName: String = "",
        onSavedId: ((String) -> Unit)? = null
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            departmentRepository.saveSalesQuoteRequest(
                existingId = existingId,
                companyId = companyId,
                requestCode = requestCode,
                salesOpportunityId = salesOpportunityId,
                salesProposalCode = salesProposalCode,
                clientName = clientName,
                requestedByName = currentUserName,
                requestDate = requestDate,
                status = status,
                items = items,
                notes = notes,
                purchasesNotes = purchasesNotes,
                respondedByName = respondedByName
            ).onSuccess { docId ->
                _snackbarMessage.value = if (status == "COTIZADO_PARA_VENTAS") {
                    "Cotización devuelta a Ventas correctamente."
                } else {
                    "Solicitud de cotización enviada a Compras."
                }
                onSavedId?.invoke(docId)
            }.onFailure { err ->
                _snackbarMessage.value = ErpErrorFormatter.format(err, "guardar solicitud de cotización")
            }
            _isBusy.value = false
        }
    }

    fun deleteSalesQuoteRequest(id: String) = runAuditedDelete(
        collection = "sales_quote_requests",
        docId = id,
        module = "VENTAS",
        label = "Solicitud de cotización",
        successMessage = "Solicitud de cotización eliminada"
    ) { departmentRepository.deleteSalesQuoteRequest(id) }

    private suspend fun syncClientDirectoryFromOpportunity(
        companyId: String,
        explicitClientId: String,
        clientName: String,
        rif: String,
        legalName: String,
        address: String,
        mapsUrl: String,
        contactName: String,
        contactPhone: String,
        corporateEmails: List<String>,
        contacts: List<DirectoryContact>,
        paymentTerms: String
    ): String {
        val currentClients = (workspaceState.value as? DataLoadState.Success<ErpWorkspaceSnapshot>)?.data?.clients.orEmpty()
        val normRif = rif.uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]"), "")
        val existingClient = currentClients.firstOrNull {
            explicitClientId.isNotBlank() && it.id == explicitClientId
        } ?: currentClients.firstOrNull {
            normRif.length >= 6 && it.rif.uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]"), "") == normRif
        } ?: currentClients.firstOrNull {
            it.companyId == companyId && it.name.trim().equals(clientName, ignoreCase = true)
        }

        val mergedEmails = ((existingClient?.allCorporateEmails().orEmpty()) + corporateEmails + contacts.map { it.email })
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.contains("@") }
            .distinct()

        val mergedContacts = if (existingClient == null) {
            contacts
        } else {
            val base = existingClient.parsedContacts().toMutableList()
            contacts.forEach { incoming ->
                val exists = base.any {
                    it.name.equals(incoming.name, ignoreCase = true) &&
                        (it.email.equals(incoming.email, ignoreCase = true) || incoming.email.isBlank())
                }
                if (!exists) base.add(incoming)
            }
            base
        }

        val saveRes = erpRepository.saveClientSite(
            existingId = existingClient?.id,
            companyId = existingClient?.companyId?.ifBlank { companyId } ?: companyId,
            name = existingClient?.name?.ifBlank { clientName } ?: clientName,
            address = existingClient?.address?.ifBlank { address } ?: address,
            contactName = existingClient?.contactName?.ifBlank { contactName } ?: contactName,
            contactPhone = existingClient?.contactPhone?.ifBlank { contactPhone } ?: contactPhone,
            dotationSummary = existingClient?.dotationSummary.orEmpty(),
            mapsUrl = existingClient?.mapsUrl?.ifBlank { mapsUrl } ?: mapsUrl,
            active = existingClient?.active ?: true,
            latitude = existingClient?.latitude ?: 0.0,
            longitude = existingClient?.longitude ?: 0.0,
            assignedLeaderWorkerId = existingClient?.assignedLeaderWorkerId.orEmpty(),
            assignedLeaderName = existingClient?.assignedLeaderName.orEmpty(),
            operatorCount = existingClient?.operatorCount ?: 0,
            utilityCount = existingClient?.utilityCount ?: 0,
            vacationerCount = existingClient?.vacationerCount ?: 0,
            uniformType = existingClient?.uniformType.orEmpty(),
            eppFrequency = existingClient?.eppFrequency?.ifBlank { "SEMESTRAL" } ?: "SEMESTRAL",
            eppProfileNotes = existingClient?.eppProfileNotes.orEmpty(),
            workStartTime = existingClient?.workStartTime?.ifBlank { "07:00" } ?: "07:00",
            workEndTime = existingClient?.workEndTime?.ifBlank { "16:00" } ?: "16:00",
            workDaysPattern = existingClient?.workDaysPattern?.ifBlank { "Lun-Vie" } ?: "Lun-Vie",
            isInterdiario = existingClient?.isInterdiario ?: false,
            visitDurationMinutes = existingClient?.visitDurationMinutes ?: 60,
            rif = existingClient?.rif?.ifBlank { rif } ?: rif,
            legalName = existingClient?.legalName?.ifBlank { legalName } ?: legalName,
            fiscalAddress = existingClient?.fiscalAddress?.ifBlank { address } ?: address,
            corporateEmails = mergedEmails,
            contacts = mergedContacts,
            paymentTerms = existingClient?.paymentTerms?.ifBlank { paymentTerms } ?: paymentTerms,
            commercialNotes = existingClient?.commercialNotes.orEmpty()
        )
        return if (saveRes.isSuccess) {
            existingClient?.id.orEmpty()
        } else {
            existingClient?.id.orEmpty()
        }
    }

    fun sendQuoteBatchToSales(
        snapshot: ErpWorkspaceSnapshot,
        clientName: String,
        marginPercent: Double,
        quoteTitle: String
    ) {
        val company = snapshot.activeCompany
        val lines = _quoteDraftLines.value
        if (company == null || lines.isEmpty()) {
            notifyMessage("Agrega ítems al cotizador antes de enviar a Ventas.")
            return
        }
        val cleanClient = clientName.trim()
        if (cleanClient.length < 2) {
            notifyMessage("Indica el cliente o prospecto destino en Ventas.")
            return
        }
        val supById = snapshot.suppliers.associateBy { it.id }
        val erpItems = lines.map { line ->
            val rubro = com.kalpe.app.data.model.ProductRubro.classifyProduct(line.product).label
            val supName = supById[line.selectedSupplierId]?.name.orEmpty()
            ErpLineItem(
                productId = if (line.product.id.startsWith("spot_")) "" else line.product.id,
                sku = line.product.sku,
                description = line.product.description,
                uom = line.product.uom,
                quantity = line.realQuantity,
                unitCostUsd = line.unitBasePriceUsd,
                rubro = rubro,
                operationMode = "VENTA",
                selectedSupplierId = line.selectedSupplierId,
                selectedSupplierName = supName
            )
        }
        val costBase = erpItems.sumOf { it.lineTotalUsd() }
        val clampedMargin = marginPercent.coerceIn(0.0, 500.0)
        val salePrice = costBase * (1.0 + clampedMargin / 100.0)
        val supplierNames = lines.mapNotNull { supById[it.selectedSupplierId]?.name }.distinct().joinToString(", ")
        val primarySupplierId = lines.map { it.selectedSupplierId }.firstOrNull { it.isNotBlank() }.orEmpty()
        val nextCode = "PROP-2026-%03d".format(snapshot.salesOpportunities.size + 1)
        val cleanTitle = quoteTitle.trim().ifBlank { "Cotización Compras (${lines.size} ítems)" }
        viewModelScope.launch {
            _isBusy.value = true
            val res = departmentRepository.saveSalesOpportunity(
                existingId = null,
                companyId = company.id,
                proposalCode = nextCode,
                clientName = cleanClient,
                contactName = "",
                contactPhone = "",
                opportunityType = SalesOpportunityType.VENTA_PRODUCTOS,
                stage = SalesStage.COTIZADO,
                estimatedAmountUsd = salePrice,
                monthlyRecurringUsd = 0.0,
                probabilityPercent = 60,
                expectedCloseDate = BcvRateService.todayIso(),
                scopeDescription = "Generado desde Cotizador de Compras: $cleanTitle (${lines.size} ítems). Proveedores base: ${supplierNames.ifBlank { "Matriz" }}.",
                notes = "Costos referenciales enviados por Compras (Base: $${String.format(Locale.US, "%.2f", costBase)}). Definir precio de venta al cliente en Ventas.",
                items = erpItems,
                costBaseUsd = costBase,
                marginPercent = clampedMargin,
                pricingMode = "AUTO_MARGIN",
                linkedQuoteTitle = cleanTitle,
                selectedSupplierId = primarySupplierId,
                selectedSupplierName = supplierNames
            )
            _isBusy.value = false
            res.onSuccess {
                val activeId = _activeQuoteDraftId.value
                if (!activeId.isNullOrBlank()) {
                    val existingCodes = snapshot.quoteDrafts.firstOrNull { it.id == activeId }?.linkedPurchaseCodes.orEmpty()
                    erpRepository.linkPurchaseCodesToQuoteDraft(
                        draftId = activeId,
                        newCodes = listOf(nextCode),
                        existingCodes = existingCodes,
                        approverNotes = "Costos enviados a Ventas como propuesta $nextCode"
                    )
                }
                notifyMessage("Costos enviados a Ventas ($nextCode). Define el precio final y margen desde Ventas.")
                selectDestination(ErpDestination.SALES)
            }.onFailure { err ->
                notifyMessage(ErpErrorFormatter.format(err, "enviar la cotización a Ventas"))
            }
        }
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

            // 2B. Transport Trip (Chofer-filtered & idle across all companies) & Reception exit alert for dispatch
            val alreadyHasTrip = snapshot.allTransportTrips.any {
                it.linkedDocumentRef.equals(opportunity.proposalCode, ignoreCase = true) &&
                    it.statusEnum() != TransportTripStatus.CANCELADO
            }
            if (!opportunity.transportNotified && !alreadyHasTrip && (readyInStock.isNotEmpty() || items.isNotEmpty())) {
                val busyDrivers = snapshot.allTransportTrips
                    .filter { it.statusEnum().occupiesResources() }
                    .map { it.driverName.trim().lowercase(Locale.ROOT) }
                    .toSet()
                val choferWorkers = snapshot.allWorkers.filter {
                    it.isActive() && it.role.contains("CHOFER", ignoreCase = true) &&
                        (it.companyId == company.id || snapshot.workerLoans.any { loan ->
                            loan.isCurrentlyActive() && loan.workerId == it.id && loan.borrowingCompanyId == company.id
                        }) &&
                        it.fullName.trim().lowercase(Locale.ROOT) !in busyDrivers
                }
                val driverName = choferWorkers.firstOrNull()?.fullName ?: "Chofer por asignar"
                val destClient = snapshot.clients.firstOrNull {
                    it.name.equals(opportunity.clientName, ignoreCase = true)
                }
                val companyOriginPt = com.kalpe.app.data.util.GeoDistanceHelper.resolveCoordinates(
                    explicitLat = company.latitude,
                    explicitLng = company.longitude,
                    mapsUrl = company.mapsUrl,
                    address = company.fiscalAddress,
                    name = company.warehouseName
                )
                v3OperationsRepository.saveTransportTrip(
                    existingId = null,
                    companyId = company.id,
                    tripCode = "DESP-${opportunity.proposalCode.take(12)}",
                    driverName = driverName,
                    vehicleName = "Unidad Corporativa",
                    vehiclePlate = "POR-ASIGNAR",
                    originName = company.warehouseName.ifBlank { "Almacén Principal" },
                    originAddress = company.fiscalAddress,
                    originLat = companyOriginPt.latitude,
                    originLng = companyOriginPt.longitude,
                    destinationName = opportunity.clientName,
                    destinationAddress = destClient?.address.orEmpty(),
                    destinationMapsUrl = destClient?.mapsUrl.orEmpty(),
                    destinationLat = destClient?.latitude ?: 0.0,
                    destinationLng = destClient?.longitude ?: 0.0,
                    purpose = "Despacho Ventas ${opportunity.proposalCode} (${readyInStock.size} listos / ${missingOrZero.size} en compra)",
                    tripDate = today,
                    departureTime = "",
                    arrivalTime = "",
                    returnTime = "",
                    distanceKm = 0.0,
                    estimatedMinutes = 0,
                    status = TransportTripStatus.PROGRAMADO,
                    notes = "Ruta generada automáticamente desde Ventas GANADO. Asigna chofer/placa y pulsa 'Salir' para despachar.",
                    linkedDocumentRef = opportunity.proposalCode,
                    stops = listOf(
                        com.kalpe.app.data.model.TransportRouteStop(
                            stopId = "stop_1",
                            order = 1,
                            destinationType = "CLIENTE",
                            destinationName = opportunity.clientName,
                            address = destClient?.address.orEmpty(),
                            mapsUrl = destClient?.mapsUrl.orEmpty(),
                            latitude = destClient?.latitude ?: 0.0,
                            longitude = destClient?.longitude ?: 0.0,
                            linkedDeliveryNoteCode = opportunity.proposalCode,
                            status = com.kalpe.app.data.model.TransportStopStatus.PENDIENTE.code
                        )
                    )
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
                    triggers.add("Talento Humano (Búsqueda)")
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
                recruitmentNotified = recNotified,
                costBaseUsd = opportunity.costBaseUsd,
                marginPercent = opportunity.marginPercent,
                pricingMode = opportunity.pricingMode,
                linkedQuoteTitle = opportunity.linkedQuoteTitle,
                selectedSupplierName = opportunity.selectedSupplierName
            )
            financeAuditRepository.recordAuditEvent(
                companyId = company.id,
                module = "VENTAS",
                action = "CIERRE_GANADO_AUTOMATIZACION",
                documentRef = opportunity.proposalCode,
                summary = "Servicio ${opportunity.proposalCode} ganado. Disparado hacia: ${triggers.joinToString(", ").ifBlank { "Seguimiento completo" }}".take(240),
                actorName = currentUserName,
                actorRole = _activeRoleCode.value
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
                    recruitmentNotified = opportunity.recruitmentNotified,
                    costBaseUsd = opportunity.costBaseUsd,
                    marginPercent = opportunity.marginPercent,
                    pricingMode = opportunity.pricingMode,
                    linkedQuoteTitle = opportunity.linkedQuoteTitle,
                    selectedSupplierName = opportunity.selectedSupplierName
                )
                financeAuditRepository.recordAuditEvent(
                    companyId = company.id,
                    module = "VENTAS",
                    action = "SOLICITUD_COTIZACION_RFQ",
                    documentRef = rfqCode,
                    summary = "Ventas solicitó a Compras cotizar ${missingItems.size} ítem(s) faltante(s) para ${opportunity.proposalCode}",
                    actorName = currentUserName,
                    actorRole = _activeRoleCode.value
                )
                _snackbarMessage.value = "RFQ $rfqCode enviada a Compras para buscar proveedor y catalogar ítems."
            }.onFailure { err ->
                _snackbarMessage.value = ErpErrorFormatter.format(err, "generar la solicitud a Compras")
            }
            _isBusy.value = false
        }
    }

    fun deleteSalesOpportunity(id: String) = runAuditedDelete(
        collection = "sales_opportunities",
        docId = id,
        module = "VENTAS",
        label = "Oportunidad o cotización",
        successMessage = "Oportunidad eliminada"
    ) { departmentRepository.deleteSalesOpportunity(id) }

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

    fun deleteAccountingEntry(id: String) = runAuditedDelete(
        collection = "accounting_entries",
        docId = id,
        module = "CONTABILIDAD",
        label = "Asiento contable",
        successMessage = "Asiento contable eliminado"
    ) { departmentRepository.deleteAccountingEntry(id) }

    fun saveCompanyFixedAsset(
        existingId: String?,
        companyId: String,
        assetCode: String,
        name: String,
        category: String,
        locationArea: String,
        assignedResponsible: String,
        brandModelSerial: String,
        acquisitionDate: String,
        acquisitionCostUsd: Double,
        status: FixedAssetStatus,
        notes: String,
        vehiclePlate: String = "",
        vehicleType: String = "",
        vehicleBrand: String = "",
        vehicleModel: String = "",
        vehicleYear: String = "",
        vehicleColor: String = "",
        defaultDriverName: String = "",
        currentOdometerKm: Double = 0.0,
        insuranceExpiryDate: String = ""
    ) = runAction(if (existingId == null) "Activo fijo registrado" else "Activo fijo actualizado") {
        departmentRepository.saveCompanyFixedAsset(
            existingId = existingId,
            companyId = companyId,
            assetCode = assetCode,
            name = name,
            category = category,
            locationArea = locationArea,
            assignedResponsible = assignedResponsible,
            brandModelSerial = brandModelSerial,
            acquisitionDate = acquisitionDate,
            acquisitionCostUsd = acquisitionCostUsd,
            status = status,
            notes = notes,
            vehiclePlate = vehiclePlate,
            vehicleType = vehicleType,
            vehicleBrand = vehicleBrand,
            vehicleModel = vehicleModel,
            vehicleYear = vehicleYear,
            vehicleColor = vehicleColor,
            defaultDriverName = defaultDriverName,
            currentOdometerKm = currentOdometerKm,
            insuranceExpiryDate = insuranceExpiryDate
        )
    }

    fun deleteCompanyFixedAsset(id: String) = runAuditedDelete(
        collection = "company_fixed_assets",
        docId = id,
        module = "CONTABILIDAD",
        label = "Mobiliario o equipo",
        successMessage = "Activo fijo eliminado"
    ) { departmentRepository.deleteCompanyFixedAsset(id) }

    fun saveSslRecord(
        existingId: String?,
        companyId: String,
        category: String,
        recordCode: String,
        title: String,
        workerId: String = "",
        workerName: String = "",
        workerCedula: String = "",
        workCenter: String = "",
        eventDate: String = "",
        expiryDate: String = "",
        severity: String = "NA",
        status: String = "VIGENTE",
        inpsasel60MinDone: Boolean = false,
        inpsasel24HrDone: Boolean = false,
        inpsaselRefCode: String = "",
        medicalResult: String = "",
        responsibleName: String = "",
        details: String = "",
        correctiveActions: String = "",
        notes: String = ""
    ) = runAction(if (existingId == null) "Registro LOPCYMAT guardado" else "Registro LOPCYMAT actualizado") {
        departmentRepository.saveSslRecord(
            existingId = existingId,
            companyId = companyId,
            category = category,
            recordCode = recordCode,
            title = title,
            workerId = workerId,
            workerName = workerName,
            workerCedula = workerCedula,
            workCenter = workCenter,
            eventDate = eventDate,
            expiryDate = expiryDate,
            severity = severity,
            status = status,
            inpsasel60MinDone = inpsasel60MinDone,
            inpsasel24HrDone = inpsasel24HrDone,
            inpsaselRefCode = inpsaselRefCode,
            medicalResult = medicalResult,
            responsibleName = responsibleName,
            details = details,
            correctiveActions = correctiveActions,
            notes = notes
        )
    }

    fun deleteSslRecord(id: String) = runAuditedDelete(
        collection = "ssl_records",
        docId = id,
        module = "NOMINA_SSL",
        label = "Registro SSL / LOPCYMAT",
        successMessage = "Registro LOPCYMAT eliminado"
    ) { departmentRepository.deleteSslRecord(id) }

    // --- KÁLPE V3: ATTENDANCE, CLEANING SCHEDULES, RECEPTION, TRANSPORT, NOTE TEMPLATES & TECHNICIANS ---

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
        notes: String,
        assignedLeaderUid: String = ""
    ) = runAction(if (existingId == null) "Entrada/salida registrada" else "Asistencia actualizada") {
        v3OperationsRepository.saveWorkerAttendance(
            existingId, companyId, workerId, workerCedula, workerName, hiringCompanyName,
            isBackup, clientId, clientName, leaderName, attendanceDate, checkInTime, checkOutTime, status, notes, assignedLeaderUid
        )
    }

    fun deleteWorkerAttendance(id: String) = runAuditedDelete(
        collection = "worker_attendance",
        docId = id,
        module = "ASISTENCIA",
        label = "Registro de asistencia",
        successMessage = "Registro de asistencia eliminado"
    ) { v3OperationsRepository.deleteWorkerAttendance(id) }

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
        scheduledVisitDate: String = "",
        activityType: CleaningActivityType = CleaningActivityType.INSPECCION,
        selectedWeekdays: List<Int> = listOf(1, 2, 3, 4, 5),
        weeklyFrequencyCount: Int = 1,
        monthlyFrequencyCount: Int = 4,
        scheduledTimeRange: String = "",
        estimatedTransitMinutes: Int = 0,
        assignedLeaderUid: String = ""
    ) = runAction(if (existingId == null) "Actividad de cronograma de visitas agregada" else "Cronograma de visitas actualizado") {
        v3OperationsRepository.saveCleaningSchedule(
            existingId = existingId,
            companyId = companyId,
            clientId = clientId,
            clientName = clientName,
            leaderName = leaderName,
            areaZone = areaZone,
            taskDescription = taskDescription,
            frequency = frequency,
            scheduledDays = scheduledDays,
            shift = shift,
            assignedWorkers = assignedWorkers,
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
            weeklyFrequencyCount = weeklyFrequencyCount,
            monthlyFrequencyCount = monthlyFrequencyCount,
            scheduledTimeRange = scheduledTimeRange,
            estimatedTransitMinutes = estimatedTransitMinutes,
            assignedLeaderUid = assignedLeaderUid
        )
    }

    fun deleteCleaningSchedule(id: String) = runAuditedDelete(
        collection = "cleaning_schedules",
        docId = id,
        module = "OPERACIONES_LIMPIEZA",
        label = "Actividad de cronograma",
        successMessage = "Actividad de cronograma eliminada (respaldada en Auditoría)."
    ) {
        v3OperationsRepository.deleteCleaningSchedule(id)
    }

    fun saveServiceCleaningPlan(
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
        lastVerifiedDate: String = "",
        notes: String = ""
    ) = runAction(if (existingId == null) "Plan de limpieza del servicio registrado" else "Plan de limpieza actualizado") {
        v3OperationsRepository.saveServiceCleaningPlan(
            existingId = existingId,
            companyId = companyId,
            clientId = clientId,
            clientName = clientName,
            assignedLeaderUid = assignedLeaderUid,
            leaderName = leaderName,
            areaZone = areaZone,
            taskTitle = taskTitle,
            taskChecklist = taskChecklist,
            frequency = frequency,
            daysOfWeek = daysOfWeek,
            shift = shift,
            assignedOperators = assignedOperators,
            requiredSupplies = requiredSupplies,
            status = status,
            lastVerifiedDate = lastVerifiedDate,
            notes = notes
        )
    }

    fun deleteServiceCleaningPlan(id: String) = runAuditedDelete(
        collection = "service_cleaning_plans",
        docId = id,
        module = "OPERACIONES_LIMPIEZA",
        label = "Plan de limpieza por servicio",
        successMessage = "Plan de limpieza eliminado"
    ) {
        v3OperationsRepository.deleteServiceCleaningPlan(id)
    }

    fun generateMonthlyLeaderCleaningSchedule(
        companyId: String,
        leaderName: String,
        yearMonth: String,
        sites: List<ClientSite>,
        includeInspection: Boolean,
        includeFollowUp: Boolean,
        includeProductDelivery: Boolean,
        transportMode: LeaderVisitTransportMode,
        driverName: String,
        overwriteExisting: Boolean = false,
        includeAdministrative: Boolean = false,
        selectedWeekdays: List<Int> = listOf(1, 2, 3, 4, 5),
        frequency: CleaningFrequency = CleaningFrequency.SEMANAL,
        visitsPerWeek: Int = 2,
        visitsPerMonth: Int = 4,
        adminWeekdays: List<Int> = listOf(5),
        workWeekends: Boolean = false,
        leaderWorker: Worker? = null
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val cleanYm = yearMonth.trim()
                val cleanLeader = leaderName.trim()
                val existing = cleaningSchedulesFlow.value.filter {
                    it.companyId == companyId &&
                        it.scheduledVisitDate.startsWith("$cleanYm-") &&
                        it.leaderName.equals(cleanLeader, ignoreCase = true)
                }
                if (existing.isNotEmpty() && !overwriteExisting) {
                    _snackbarMessage.value = "Ya existe un cronograma de $cleanLeader para $cleanYm (${existing.size} visitas). Puedes sobrescribirlo o borrarlo."
                    return@launch
                }
                if (sites.isEmpty() && !includeAdministrative) {
                    _snackbarMessage.value = "Selecciona al menos una sede o marca jornadas administrativas para generar el cronograma."
                    return@launch
                }
                if (existing.isNotEmpty() && overwriteExisting) {
                    val delRes = v3OperationsRepository.deleteCleaningSchedulesForMonth(companyId, cleanYm, cleanLeader)
                    if (delRes.isFailure) {
                        _snackbarMessage.value = ErpErrorFormatter.format(delRes.exceptionOrNull(), "sobrescribir el mes")
                        return@launch
                    }
                }

                val activities = buildSet {
                    if (includeInspection) add(CleaningActivityType.INSPECCION)
                    if (includeFollowUp) add(CleaningActivityType.SEGUIMIENTO)
                    if (includeProductDelivery) add(CleaningActivityType.ENTREGA_PRODUCTOS)
                    if (includeAdministrative) add(CleaningActivityType.ADMINISTRATIVO)
                }.ifEmpty { setOf(CleaningActivityType.INSPECCION) }

                val company = companiesFlow.value.firstOrNull { it.id == companyId }
                val resolvedLeader = leaderWorker ?: workersFlow.value.firstOrNull {
                    it.companyId == companyId && it.fullName.equals(cleanLeader, ignoreCase = true)
                }

                val plan = OperationsScheduleEngine.generateMonthlyPlan(
                    company = company,
                    yearMonth = cleanYm,
                    leader = resolvedLeader,
                    leaderNameFallback = cleanLeader,
                    assignedClients = sites,
                    selectedActivities = activities,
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

                var created = 0
                plan.items.forEach { item ->
                    val res = v3OperationsRepository.saveCleaningSchedule(
                        existingId = null,
                        companyId = companyId,
                        clientId = item.clientId,
                        clientName = item.clientName,
                        leaderName = item.leaderName,
                        areaZone = item.areaName,
                        taskDescription = item.taskDescription,
                        frequency = item.frequencyEnum(),
                        scheduledDays = item.dayOfWeek,
                        shift = item.shift,
                        assignedWorkers = item.assignedOperatorNames,
                        status = CleaningTaskStatus.PENDIENTE,
                        notes = item.notes,
                        coverageStatus = CleaningCoverageStatus.ASIGNADO,
                        backupWorkerName = "",
                        workWeekends = item.workWeekends,
                        workHolidays = false,
                        leaderVisitMode = transportMode,
                        leaderDriverName = item.leaderDriverName,
                        scheduledVisitDate = item.scheduledVisitDate,
                        activityType = item.activityEnum(),
                        selectedWeekdays = item.selectedWeekdays,
                        weeklyFrequencyCount = item.weeklyFrequencyCount,
                        monthlyFrequencyCount = item.monthlyFrequencyCount,
                        scheduledTimeRange = item.scheduledTimeRange,
                        estimatedTransitMinutes = item.estimatedTransitMinutes
                    )
                    if (res.isSuccess) created++
                }
                val warnText = if (plan.capacityWarnings.isNotEmpty()) {
                    " • ${plan.capacityWarnings.size} alerta(s) de horario/ruta."
                } else ""
                _snackbarMessage.value = "Cronograma $cleanYm para $cleanLeader: $created actividades generadas$warnText"
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun clearCleaningMonth(companyId: String, yearMonth: String, leaderName: String? = null) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val cleanLeader = leaderName?.trim().orEmpty()
                val targetIds = (workspaceState.value as? DataLoadState.Success<ErpWorkspaceSnapshot>)?.data
                    ?.cleaningSchedules
                    ?.filter { item ->
                        item.companyId == companyId &&
                            item.scheduledVisitDate.trim().startsWith("${yearMonth.trim()}-") &&
                            (cleanLeader.isBlank() || item.leaderName.trim().equals(cleanLeader, ignoreCase = true))
                    }
                    ?.map { it.id }
                    ?.filter { it.isNotBlank() }
                    ?.take(100)
                    .orEmpty()
                val backups = targetIds.mapNotNull { id ->
                    financeAuditRepository.captureDocumentSnapshot("cleaning_schedules", id)
                }
                v3OperationsRepository.deleteCleaningSchedulesForMonth(companyId, yearMonth, leaderName)
                    .onSuccess { deleted ->
                        var backedUp = 0
                        backups.forEach { (compId, capturedId, json) ->
                            val docRef = runCatching {
                                org.json.JSONObject(json).optString("scheduledVisitDate").takeIf { it.isNotBlank() }
                            }.getOrNull() ?: yearMonth
                            financeAuditRepository.recordAuditEvent(
                                companyId = compId.ifBlank { companyId },
                                module = "CRONOGRAMAS",
                                action = "ELIMINACION",
                                documentRef = docRef.take(60),
                                summary = "Visita de liderazgo $yearMonth eliminada ($docRef). Respaldo disponible para restauración.",
                                actorName = currentUserName,
                                actorRole = _activeRoleCode.value,
                                snapshotCollection = "cleaning_schedules",
                                snapshotDocId = capturedId,
                                snapshotJson = json,
                                restorable = true
                            )
                            backedUp++
                        }
                        val scopeLabel = leaderName?.takeIf { it.isNotBlank() }?.let { " de $it" } ?: ""
                        _snackbarMessage.value = if (deleted > 0) {
                            "Visitas del mes $yearMonth$scopeLabel borradas ($deleted registros, $backedUp respaldados en Auditoría)."
                        } else {
                            "No había visitas programadas en $yearMonth$scopeLabel."
                        }
                    }
                    .onFailure { err ->
                        _snackbarMessage.value = ErpErrorFormatter.format(err, "borrar el cronograma de limpieza $yearMonth")
                    }
            } finally {
                _isBusy.value = false
            }
        }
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

    fun deleteReceptionLog(id: String) = runAuditedDelete(
        collection = "reception_logs",
        docId = id,
        module = "RECEPCION",
        label = "Registro de recepción",
        successMessage = "Registro de recepción eliminado"
    ) { v3OperationsRepository.deleteReceptionLog(id) }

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
        notes: String,
        linkedDocumentRef: String = "",
        linkedDeliveryNoteIds: List<String> = emptyList(),
        stops: List<com.kalpe.app.data.model.TransportRouteStop> = emptyList(),
        activeStopId: String = "",
        odometerStartKm: Double = 0.0,
        odometerEndKm: Double = 0.0,
        fuelCostUsd: Double = 0.0,
        tollCostUsd: Double = 0.0,
        cancelReason: String = "",
        earlyReturnReason: String = "",
        requestNonce: String = "",
        driverUserId: String = "",
        driverWorkerId: String = "",
        driverLat: Double = 0.0,
        driverLng: Double = 0.0,
        driverLocationAddress: String = "",
        driverLocationUpdatedAt: String = ""
    ) = runAction(
        successMessage = if (existingId == null) "Viaje de transporte registrado" else "Estado de viaje actualizado",
        errorContext = if (existingId == null) {
            "registrar el viaje ${tripCode.trim().ifBlank { "de transporte" }}"
        } else {
            "actualizar el viaje ${tripCode.trim().ifBlank { "de transporte" }}"
        }
    ) {
        val currentSnap = (workspaceState.value as? DataLoadState.Success<ErpWorkspaceSnapshot>)?.data
        val allTrips = currentSnap?.allTransportTrips.orEmpty()

        // Idempotency guard against rapid double taps
        if (existingId == null && requestNonce.isNotBlank() && allTrips.any { it.requestNonce == requestNonce }) {
            return@runAction Result.success(Unit)
        }

        // Strict driver lock in SAME company AND across all sibling companies
        val driverBusy = if (status.occupiesResources() && !driverName.trim().equals("Chofer por asignar", ignoreCase = true)) {
            allTrips.firstOrNull { trip ->
                trip.id != existingId &&
                    trip.statusEnum().occupiesResources() &&
                    trip.driverName.trim().equals(driverName.trim(), ignoreCase = true)
            }
        } else null
        if (driverBusy != null) {
            val busyComp = currentSnap?.companies?.firstOrNull { it.id == driverBusy.companyId }?.shortName ?: "otra empresa"
            val scopeLabel = if (driverBusy.companyId == companyId) "en esta misma empresa" else "con $busyComp"
            return@runAction Result.failure(
                IllegalStateException("El chofer $driverName ya tiene un viaje activo (${driverBusy.tripCode}) $scopeLabel hasta confirmar su retorno.")
            )
        }

        // Strict normalized vehicle/plate lock across all active trips
        val normPlate = vehiclePlate.uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]"), "")
        val plateBusy = if (status.occupiesResources() && normPlate.length >= 3 && normPlate != "PORASIGNAR" && normPlate != "SP") {
            allTrips.firstOrNull { trip ->
                trip.id != existingId &&
                    trip.statusEnum().occupiesResources() &&
                    trip.normalizedPlate() == normPlate
            }
        } else null
        if (plateBusy != null) {
            val busyComp = currentSnap?.companies?.firstOrNull { it.id == plateBusy.companyId }?.shortName ?: "otra empresa"
            return@runAction Result.failure(
                IllegalStateException("El vehículo placa $vehiclePlate ya está asignado al viaje activo ${plateBusy.tripCode} ($busyComp).")
            )
        }

        val prevTrip = existingId?.let { id -> allTrips.firstOrNull { it.id == id } }
        val res = v3OperationsRepository.saveTransportTrip(
            existingId = existingId,
            companyId = companyId,
            tripCode = tripCode,
            driverName = driverName,
            vehicleName = vehicleName,
            vehiclePlate = vehiclePlate,
            originName = originName,
            originAddress = originAddress,
            originLat = originLat,
            originLng = originLng,
            destinationName = destinationName,
            destinationAddress = destinationAddress,
            destinationMapsUrl = destinationMapsUrl,
            destinationLat = destinationLat,
            destinationLng = destinationLng,
            purpose = purpose,
            tripDate = tripDate,
            departureTime = departureTime,
            arrivalTime = arrivalTime,
            returnTime = returnTime,
            distanceKm = distanceKm,
            estimatedMinutes = estimatedMinutes,
            status = status,
            notes = notes,
            linkedDocumentRef = linkedDocumentRef,
            linkedDeliveryNoteIds = linkedDeliveryNoteIds,
            stops = stops,
            activeStopId = activeStopId,
            odometerStartKm = odometerStartKm,
            odometerEndKm = odometerEndKm,
            fuelCostUsd = fuelCostUsd,
            tollCostUsd = tollCostUsd,
            cancelReason = cancelReason,
            earlyReturnReason = earlyReturnReason,
            requestNonce = requestNonce,
            driverUserId = driverUserId,
            driverWorkerId = driverWorkerId,
            driverLat = driverLat,
            driverLng = driverLng,
            driverLocationAddress = driverLocationAddress,
            driverLocationUpdatedAt = driverLocationUpdatedAt
        )

        // Reception / Garita cross-sync on real transitions (SALIDA on EN_RUTA, ENTRADA on COMPLETADO)
        if (res.isSuccess && prevTrip?.statusEnum() != status) {
            val nowTime = java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(java.util.Date())
            val todayIso = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(java.util.Date())
            if (status == TransportTripStatus.EN_RUTA) {
                runCatching {
                    v3OperationsRepository.saveReceptionLog(
                        existingId = null,
                        companyId = companyId,
                        logDate = todayIso,
                        logTime = departureTime.ifBlank { nowTime },
                        entryType = ReceptionLogType.VISITANTE,
                        personName = driverName,
                        organization = "$vehicleName ($vehiclePlate)",
                        phone = "",
                        targetDepartment = "Garita / Despacho",
                        subject = "Salida Ruta $tripCode -> ${destinationName.take(60)}",
                        status = ReceptionStatus.ATENDIDO,
                        handledBy = currentUserName,
                        notes = "Registro automático de salida. ${linkedDocumentRef.take(60)}",
                        direction = ReceptionLogDirection.SALIDA,
                        linkedModule = "TRANSPORTE",
                        documentRef = tripCode,
                        validated = true
                    )
                }
            } else if (status == TransportTripStatus.COMPLETADO) {
                runCatching {
                    v3OperationsRepository.saveReceptionLog(
                        existingId = null,
                        companyId = companyId,
                        logDate = todayIso,
                        logTime = returnTime.ifBlank { nowTime },
                        entryType = ReceptionLogType.VISITANTE,
                        personName = driverName,
                        organization = "$vehicleName ($vehiclePlate)",
                        phone = "",
                        targetDepartment = "Garita / Retorno",
                        subject = "Retorno Ruta $tripCode en Sede",
                        status = ReceptionStatus.ENTREGADO,
                        handledBy = currentUserName,
                        notes = "Retorno confirmado. Km fin: ${if (odometerEndKm > 0) "$odometerEndKm" else "N/D"}",
                        direction = ReceptionLogDirection.ENTRADA,
                        linkedModule = "TRANSPORTE",
                        documentRef = tripCode,
                        validated = true
                    )
                }
            }
        }
        res
    }

    fun updateTransportDriverLocationLive(
        tripId: String,
        driverLat: Double,
        driverLng: Double,
        driverLocationAddress: String,
        driverLocationUpdatedAt: String
    ) {
        if (tripId.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                v3OperationsRepository.updateTransportDriverLocationLive(
                    tripId = tripId,
                    driverLat = driverLat,
                    driverLng = driverLng,
                    driverLocationAddress = driverLocationAddress,
                    driverLocationUpdatedAt = driverLocationUpdatedAt
                )
            }.onFailure { err ->
                android.util.Log.w("ErpViewModel", "Live GPS sync deferred: ${err.message}")
            }
        }
    }

    fun deleteTransportTrip(id: String) = runAuditedDelete(
        collection = "transport_trips",
        docId = id,
        module = "TRANSPORTE",
        label = "Viaje de transporte",
        successMessage = "Viaje eliminado"
    ) { v3OperationsRepository.deleteTransportTrip(id) }

    fun saveNoteTemplate(
        existingId: String?,
        companyId: String,
        templateType: NoteTemplateType,
        customTitle: String,
        customSubtitle: String = "",
        headerNote: String,
        introParagraph: String,
        legalClause: String = "",
        footerNote: String,
        signatureLeftLabel: String,
        signatureCenterLabel: String = "TRANSPORTADO POR",
        signatureRightLabel: String,
        logoPosition: String = "LEFT",
        logoScale: Double = 1.0,
        fontScale: Double = 1.0,
        primaryColorHex: String = "",
        accentColorHex: String = "",
        showPrices: Boolean = true,
        showCodes: Boolean = true,
        showSignatures: Boolean = true
    ) = runAction("Plantilla '${templateType.label}' guardada para esta empresa") {
        v3OperationsRepository.saveNoteTemplate(
            existingId = existingId,
            companyId = companyId,
            templateType = templateType,
            customTitle = customTitle,
            customSubtitle = customSubtitle,
            headerNote = headerNote,
            introParagraph = introParagraph,
            legalClause = legalClause,
            footerNote = footerNote,
            signatureLeftLabel = signatureLeftLabel,
            signatureCenterLabel = signatureCenterLabel,
            signatureRightLabel = signatureRightLabel,
            logoPosition = logoPosition,
            logoScale = logoScale,
            fontScale = fontScale,
            primaryColorHex = primaryColorHex,
            accentColorHex = accentColorHex,
            showPrices = showPrices,
            showCodes = showCodes,
            showSignatures = showSignatures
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

    fun deleteMachineryTechnician(id: String) {
        val snap = (workspaceState.value as? DataLoadState.Success<ErpWorkspaceSnapshot>)?.data
        val tech = snap?.machineryTechnicians?.firstOrNull { it.id == id }
        if (tech != null) {
            val check = com.kalpe.app.data.util.SafeDeletionPolicy.checkMachineryTechnicianDeletion(
                technicianId = tech.id,
                technicianName = tech.fullName,
                maintenanceTasks = snap.maintenanceTasks
            )
            if (!check.allowed) {
                _snackbarMessage.value = check.message
                return
            }
        }
        runAuditedDelete(
            collection = "machinery_technicians",
            docId = id,
            module = "MAQUINARIAS",
            label = "Técnico",
            successMessage = "Técnico eliminado (respaldado en Auditoría)."
        ) {
            v3OperationsRepository.deleteMachineryTechnician(id)
        }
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
    ) = runAction(if (existingId == null) "Solicitud de préstamo enviada (Pendiente de Aprobación)" else "Préstamo actualizado") {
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

    fun approveWorkerLoan(loanId: String) = runAction("Préstamo aceptado y activado") {
        groupLoansRepository.approveWorkerLoan(loanId, currentUserName)
    }

    fun rejectWorkerLoan(loanId: String, reason: String) = runAction("Préstamo rechazado") {
        groupLoansRepository.rejectWorkerLoan(loanId, reason, currentUserName)
    }

    fun finishWorkerLoan(loanId: String) = runAction("Préstamo finalizado") {
        groupLoansRepository.finishWorkerLoan(loanId)
    }

    fun deleteWorkerLoan(loanId: String) {
        val snap = (workspaceState.value as? DataLoadState.Success<ErpWorkspaceSnapshot>)?.data
        val loan = snap?.workerLoans?.firstOrNull { it.id == loanId }
        if (loan != null) {
            val check = com.kalpe.app.data.util.SafeDeletionPolicy.checkWorkerLoanDeletion(loan)
            if (!check.allowed) {
                _snackbarMessage.value = check.message
                return
            }
        }
        runAuditedDelete(
            collection = "worker_loans",
            docId = loanId,
            module = "PRESTAMOS_GRUPO",
            label = "Préstamo de trabajador",
            successMessage = "Préstamo eliminado (respaldado en Auditoría)."
        ) {
            groupLoansRepository.deleteWorkerLoan(loanId)
        }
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
                _snackbarMessage.value = ErpErrorFormatter.format(err, "enviar la solicitud entre empresas")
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
                _snackbarMessage.value = ErpErrorFormatter.format(err, "despachando solicitud interna")
            }
            _isBusy.value = false
        }
    }

    fun rejectInterCompanyRequest(requestId: String, reason: String) =
        runAction("Solicitud interna rechazada") {
            groupLoansRepository.rejectInterCompanyRequest(requestId, currentUserName, reason)
        }

    data class AiImportReviewCandidate(
        val id: String,
        val primaryLabel: String,
        val secondaryLabel: String,
        val detailLabel: String,
        val isDuplicate: Boolean,
        val duplicateReason: String,
        val productRow: ParsedProductRow? = null,
        val supplierPriceRow: ParsedSupplierPriceRow? = null,
        val supplierRow: ParsedSupplierRow? = null,
        val dotationRow: ParsedDotationRow? = null,
        val workerRow: ParsedWorkerRow? = null,
        val machineryRow: ParsedMachineryRow? = null
    )

    data class AiImportReviewBatch(
        val fileName: String,
        val entityType: ImportEntityType,
        val summary: String,
        val warnings: List<String>,
        val candidates: List<AiImportReviewCandidate>
    )

    suspend fun extractImportCandidatesWithAi(
        context: Context,
        uri: Uri,
        entityType: ImportEntityType,
        snapshot: ErpWorkspaceSnapshot
    ): Result<AiImportReviewBatch> = runCatching {
        val doc = AiDocumentReader.readFromUri(context, uri).getOrThrow()
        fun norm(s: String): String = s.trim().lowercase(java.util.Locale.ROOT).replace(Regex("\\s+"), " ")
        fun normKey(s: String): String = s.trim().uppercase(java.util.Locale.ROOT).replace(Regex("[^A-Z0-9]"), "")

        val hints = when (entityType) {
            ImportEntityType.PRODUCTS -> snapshot.products.take(40).map { "${it.sku} | ${it.description} | $${it.averageCostUsd}" }
            ImportEntityType.SUPPLIER_PRICES -> snapshot.supplierPrices.take(40).map { "${it.productSku} | ${it.supplierName} | $${it.unitPriceUsd}" }
            ImportEntityType.SUPPLIERS -> snapshot.suppliers.take(40).map { "${it.name} | ${it.rif} | ${it.corridor}" }
            ImportEntityType.CLIENT_DOTATIONS -> snapshot.clientDotations.take(40).map { "${it.clientName} | ${it.productSku} | ${it.monthlyQuantity}" }
            ImportEntityType.WORKERS -> snapshot.workers.take(40).map { "${it.cedula} | ${it.fullName} | ${it.workCenter}" }
            ImportEntityType.MACHINERY -> snapshot.machineryAssets.take(40).map { "${it.code} | ${it.description} | ${it.currentLocation}" }
        }

        val result = aiRepository.extractImportRowsFromDocument(
            entityType = entityType,
            document = doc,
            existingSampleHints = hints
        )

        val candidates = result.rows.mapIndexedNotNull { idx, raw ->
            when (entityType) {
                ImportEntityType.PRODUCTS -> {
                    val sku = raw.code.ifBlank { "AI-SKU-${idx + 1}" }
                    val desc = raw.name.ifBlank { return@mapIndexedNotNull null }
                    val row = ParsedProductRow(
                        sku = sku,
                        description = desc,
                        category = raw.category.ifBlank { "General" },
                        uom = raw.uom.ifBlank { "UND" },
                        averageCostUsd = raw.amount.coerceAtLeast(0.0),
                        minStock = raw.minQty.coerceAtLeast(0.0),
                        currentStock = raw.stockQty.coerceAtLeast(0.0),
                        ivaPercent = if (raw.ivaPercent == 0) 0 else 16,
                        specs = raw.extra1
                    )
                    val dupSku = snapshot.products.firstOrNull { normKey(it.sku) == normKey(sku) }
                    val dupDesc = snapshot.products.firstOrNull { norm(it.description) == norm(desc) }
                    val dup = dupSku ?: dupDesc
                    AiImportReviewCandidate(
                        id = "prod_${idx}_${sku}",
                        primaryLabel = "$sku — $desc",
                        secondaryLabel = "${row.category} • ${row.uom}",
                        detailLabel = "Costo $${String.format(java.util.Locale.US, "%.2f", row.averageCostUsd)} • Stock ${row.currentStock} / Mín ${row.minStock}",
                        isDuplicate = dup != null,
                        duplicateReason = when {
                            dupSku != null -> "Ya existe SKU ${dupSku.sku} (${dupSku.description})"
                            dupDesc != null -> "Ya existe descripción similar (${dupDesc.sku})"
                            else -> ""
                        },
                        productRow = row
                    )
                }

                ImportEntityType.SUPPLIER_PRICES -> {
                    val sku = raw.code.ifBlank { "SKU-AI-${idx + 1}" }
                    val supName = raw.extra1.ifBlank { raw.category }.ifBlank { return@mapIndexedNotNull null }
                    val desc = raw.name.ifBlank { sku }
                    val row = ParsedSupplierPriceRow(
                        productSku = sku,
                        productDescription = desc,
                        supplierName = supName,
                        unitPriceUsd = raw.amount.coerceAtLeast(0.0),
                        includesIva = raw.includesIva,
                        presentation = raw.uom.ifBlank { "UND" },
                        notes = raw.extra2
                    )
                    val dup = snapshot.supplierPrices.firstOrNull {
                        normKey(it.productSku) == normKey(sku) && norm(it.supplierName) == norm(supName)
                    }
                    AiImportReviewCandidate(
                        id = "sp_${idx}_${sku}",
                        primaryLabel = "$sku — $desc",
                        secondaryLabel = "Proveedor: $supName",
                        detailLabel = "$${String.format(java.util.Locale.US, "%.2f", row.unitPriceUsd)} (${if (row.includesIva) "Inc. IVA" else "+IVA"}) • ${row.presentation}",
                        isDuplicate = dup != null,
                        duplicateReason = if (dup != null) "Ya registrado a $${String.format(java.util.Locale.US, "%.2f", dup.unitPriceUsd)}" else "",
                        supplierPriceRow = row
                    )
                }

                ImportEntityType.SUPPLIERS -> {
                    val supName = raw.name.ifBlank { return@mapIndexedNotNull null }
                    val rif = raw.code.ifBlank { "J-000000000" }
                    val row = ParsedSupplierRow(
                        name = supName,
                        rif = rif,
                        paymentTerms = raw.uom.ifBlank { "Contado" },
                        pricesIncludeIva = raw.includesIva,
                        minOrderUsd = raw.amount.coerceAtLeast(0.0),
                        logisticsMode = if (raw.stockQty > 0.0) LogisticsMode.FLETE_FIJO else LogisticsMode.DELIVERY_GRATIS,
                        fixedFreightUsd = raw.stockQty.coerceAtLeast(0.0),
                        corridor = raw.category,
                        distanceKm = raw.minQty.coerceAtLeast(0.0),
                        travelMinutes = raw.ivaPercent.coerceAtLeast(0),
                        phone = raw.extra1,
                        address = raw.extra2,
                        mapsUrl = raw.extra3
                    )
                    val dup = snapshot.suppliers.firstOrNull {
                        (rif != "J-000000000" && normKey(it.rif) == normKey(rif)) || norm(it.name) == norm(supName)
                    }
                    AiImportReviewCandidate(
                        id = "sup_${idx}_${supName}",
                        primaryLabel = "$supName ($rif)",
                        secondaryLabel = "${row.paymentTerms} • ${row.corridor.ifBlank { "Sin zona" }}",
                        detailLabel = "Mínimo $${String.format(java.util.Locale.US, "%.2f", row.minOrderUsd)} • Tel: ${row.phone.ifBlank { "N/D" }}",
                        isDuplicate = dup != null,
                        duplicateReason = if (dup != null) "Ya existe proveedor ${dup.name} (${dup.rif})" else "",
                        supplierRow = row
                    )
                }

                ImportEntityType.CLIENT_DOTATIONS -> {
                    val client = raw.code.ifBlank { return@mapIndexedNotNull null }
                    val sku = raw.secondaryCode.ifBlank { return@mapIndexedNotNull null }
                    val freq = DotationFrequency.fromCode(raw.category)
                    val row = ParsedDotationRow(
                        clientName = client,
                        productSku = sku,
                        productDescription = raw.name.ifBlank { sku },
                        monthlyQuantity = raw.amount.coerceAtLeast(1.0),
                        frequency = freq
                    )
                    val dup = snapshot.clientDotations.firstOrNull {
                        norm(it.clientName) == norm(client) && normKey(it.productSku) == normKey(sku)
                    }
                    AiImportReviewCandidate(
                        id = "dot_${idx}_${client}_$sku",
                        primaryLabel = "$client — $sku",
                        secondaryLabel = row.productDescription,
                        detailLabel = "Cant: ${row.monthlyQuantity} • Frecuencia: ${freq.label}",
                        isDuplicate = dup != null,
                        duplicateReason = if (dup != null) "Ya asignada (${dup.monthlyQuantity} ${dup.frequencyEnum().label})" else "",
                        dotationRow = row
                    )
                }

                ImportEntityType.WORKERS -> {
                    val cedula = raw.code.ifBlank { return@mapIndexedNotNull null }
                    val fullName = raw.name.ifBlank { return@mapIndexedNotNull null }
                    val sizesSplit = raw.extra3.split("|", "/", ",").map { it.trim() }
                    val row = ParsedWorkerRow(
                        cedula = cedula,
                        fullName = fullName,
                        role = raw.category.ifBlank { "Operario" },
                        workCenter = raw.uom.ifBlank { "Sede Principal" },
                        companyName = raw.extra1.substringBefore("/").trim().ifBlank { snapshot.activeCompany?.shortName ?: "Mi Empresa" },
                        status = if (raw.extra2.contains("INACT", ignoreCase = true) || raw.extra2.contains("RETIR", ignoreCase = true)) {
                            WorkerStatus.RETIRADO
                        } else {
                            WorkerStatus.ACTIVO
                        },
                        hireDate = raw.extra1.substringAfter("/", "").trim(),
                        exitDate = "",
                        shirtSize = raw.secondaryCode,
                        pantsSize = sizesSplit.getOrNull(0).orEmpty(),
                        bootSize = sizesSplit.getOrNull(1).orEmpty()
                    )
                    val dup = snapshot.workers.firstOrNull {
                        normKey(it.cedula) == normKey(cedula) || norm(it.fullName) == norm(fullName)
                    }
                    AiImportReviewCandidate(
                        id = "wrk_${idx}_${cedula}",
                        primaryLabel = "$cedula — $fullName",
                        secondaryLabel = "${row.role} • ${row.workCenter}",
                        detailLabel = "Estado: ${row.status.label} • Tallas: ${row.shirtSize}/${row.pantsSize}/${row.bootSize}",
                        isDuplicate = dup != null,
                        duplicateReason = if (dup != null) "Ya registrado: ${dup.fullName} (${dup.cedula})" else "",
                        workerRow = row
                    )
                }

                ImportEntityType.MACHINERY -> {
                    val code = raw.code.ifBlank { return@mapIndexedNotNull null }
                    val desc = raw.name.ifBlank { return@mapIndexedNotNull null }
                    val status = MachineryStatus.fromCode(raw.extra2)
                    val row = ParsedMachineryRow(
                        code = code,
                        previousCode = raw.secondaryCode,
                        category = raw.category.ifBlank { "MAQUINARIA" },
                        description = desc,
                        model = raw.uom,
                        quantity = raw.stockQty.coerceAtLeast(1.0),
                        currentLocation = raw.extra1.ifBlank { snapshot.activeCompany?.warehouseName ?: "ALMACEN PRINCIPAL" },
                        status = status,
                        observations = raw.extra3
                    )
                    val dup = snapshot.machineryAssets.firstOrNull {
                        normKey(it.code) == normKey(code) || norm(it.description) == norm(desc)
                    }
                    AiImportReviewCandidate(
                        id = "maq_${idx}_${code}",
                        primaryLabel = "$code — $desc",
                        secondaryLabel = "${row.category} • ${row.currentLocation}",
                        detailLabel = "Cant: ${row.quantity} • Estado: ${status.label}",
                        isDuplicate = dup != null,
                        duplicateReason = if (dup != null) "Equipo existente: ${dup.code} en ${dup.currentLocation}" else "",
                        machineryRow = row
                    )
                }
            }
        }

        AiImportReviewBatch(
            fileName = doc.fileName,
            entityType = entityType,
            summary = result.summary,
            warnings = result.warnings,
            candidates = candidates
        )
    }

    fun restoreAuditSnapshot(entry: AuditLogEntry) = runAction(
        successMessage = "Registro restaurado correctamente desde Auditoría",
        errorContext = "restaurar el registro desde Auditoría"
    ) {
        financeAuditRepository.restoreFromAuditLog(
            entry = entry,
            actorName = currentUserName,
            actorRole = _activeRoleCode.value
        )
    }

    private fun runAuditedDelete(
        collection: String,
        docId: String,
        module: String,
        label: String,
        successMessage: String,
        deleteBlock: suspend () -> Result<Unit>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val snapshot = financeAuditRepository.captureDocumentSnapshot(collection, docId)
            val result = deleteBlock()
            result.onSuccess {
                if (snapshot != null) {
                    val (compId, capturedId, json) = snapshot
                    val fallbackComp = (workspaceState.value as? DataLoadState.Success<ErpWorkspaceSnapshot>)?.data?.activeCompany?.id.orEmpty()
                    val docRef = runCatching {
                        val obj = org.json.JSONObject(json)
                        listOf("tripCode", "controlNumber", "code", "assetCode", "sku", "proposalCode", "invoiceNumber", "requestCode", "fullName", "name", "description")
                            .firstNotNullOfOrNull { k -> obj.optString(k).takeIf { it.isNotBlank() } }
                            ?: capturedId.take(16)
                    }.getOrDefault(capturedId.take(16))
                    financeAuditRepository.recordAuditEvent(
                        companyId = compId.ifBlank { fallbackComp },
                        module = module,
                        action = "ELIMINACION",
                        documentRef = docRef.take(60),
                        summary = "$label eliminado ($docRef). Respaldo completo disponible para consulta y restauración.",
                        actorName = currentUserName,
                        actorRole = _activeRoleCode.value,
                        snapshotCollection = collection,
                        snapshotDocId = capturedId,
                        snapshotJson = json,
                        restorable = true
                    )
                }
                _snackbarMessage.value = successMessage
            }.onFailure { err ->
                _snackbarMessage.value = com.kalpe.app.data.util.ErpErrorFormatter.format(
                    err,
                    contextLabel = "eliminar ${label.lowercase(Locale.getDefault())}"
                )
            }
            _isBusy.value = false
        }
    }

    private fun runAction(
        successMessage: String,
        errorContext: String? = null,
        block: suspend () -> Result<Unit>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            block().onSuccess {
                _snackbarMessage.value = successMessage
            }.onFailure { err ->
                val ctx = errorContext ?: successMessage
                    .replace(Regex("(?i)(registrad[oa]|actualizad[oa]|eliminad[oa]|completad[oa]|guardad[oa]|aprobado|enviad[oa])"), "")
                    .trim()
                    .lowercase(Locale.getDefault())
                    .ifBlank { "ejecutar esta operación" }
                    .let { "procesar: $it" }
                _snackbarMessage.value = com.kalpe.app.data.util.ErpErrorFormatter.format(err, ctx)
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
        val accounting: List<AccountingEntry>,
        val fixedAssets: List<CompanyFixedAsset>,
        val sslRecords: List<SslRecord> = emptyList(),
        val salesQuoteRequests: List<SalesQuoteRequest> = emptyList()
    )

    private data class V3OpsBundle(
        val attendance: List<WorkerAttendanceEntry>,
        val cleaning: List<CleaningScheduleItem>,
        val reception: List<ReceptionLogEntry>,
        val trips: List<TransportTrip>,
        val templates: List<NoteTemplateConfig>,
        val technicians: List<MachineryTechnician>,
        val serviceCleaningPlans: List<ServiceCleaningPlan> = emptyList()
    )

    private data class GroupLoansBundle(
        val workerLoans: List<WorkerLoan>,
        val interCompanyRequests: List<InterCompanyStockRequest>,
        val clientInvoices: List<ClientInvoice> = emptyList(),
        val specialServiceInventory: List<SpecialServiceInventoryItem> = emptyList(),
        val quoteDrafts: List<QuoteDraftDocument> = emptyList()
    )

    fun setFirestoreNetworkOnline(online: Boolean) {
        viewModelScope.launch {
            erpRepository.setFirestoreNetworkEnabled(online)
        }
    }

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
