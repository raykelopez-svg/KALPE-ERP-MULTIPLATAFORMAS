package com.kalpe.app.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.kalpe.app.data.industrial.BatchQaStatus
import com.kalpe.app.data.industrial.BatchRecallReport
import com.kalpe.app.data.industrial.BatchSourceType
import com.kalpe.app.data.industrial.BomFormula
import com.kalpe.app.data.industrial.BomIngredient
import com.kalpe.app.data.industrial.HazardCompatibility
import com.kalpe.app.data.industrial.InventoryBatch
import com.kalpe.app.data.industrial.ManufacturingRepository
import com.kalpe.app.data.industrial.MrpIngredientRequirement
import com.kalpe.app.data.industrial.ProductionOrder
import com.kalpe.app.data.industrial.QaDecision
import com.kalpe.app.data.industrial.QaInspection
import com.kalpe.app.data.industrial.QaParameterMeasurement
import com.kalpe.app.data.industrial.Warehouse
import com.kalpe.app.data.industrial.WarehouseBatchRepository
import com.kalpe.app.data.industrial.WarehouseTransfer
import com.kalpe.app.data.industrial.WarehouseTransferItem
import com.kalpe.app.data.industrial.WarehouseType
import com.kalpe.app.data.model.KardexMovement
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.repository.WorkspaceSession
import com.kalpe.app.data.storage.MediaStorageRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class IndustrialViewModel(
    appContext: Context,
    private val workspaceSession: WorkspaceSession,
    db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    auth: FirebaseAuth = FirebaseAuth.getInstance()
) : ViewModel() {

    private val warehouseRepo = WarehouseBatchRepository(db, auth, workspaceSession)
    private val manufacturingRepo = ManufacturingRepository(db, auth, workspaceSession)
    private val mediaStorage = MediaStorageRepository(appContext) { FirebaseStorage.getInstance() }

    val warehouses: StateFlow<List<Warehouse>> = warehouseRepo.observeWarehouses()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val batches: StateFlow<List<InventoryBatch>> = warehouseRepo.observeBatches()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val transfers: StateFlow<List<WarehouseTransfer>> = warehouseRepo.observeTransfers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val bomFormulas: StateFlow<List<BomFormula>> = manufacturingRepo.observeBomFormulas()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val productionOrders: StateFlow<List<ProductionOrder>> = manufacturingRepo.observeProductionOrders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val qaInspections: StateFlow<List<QaInspection>> = manufacturingRepo.observeQaInspections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _recallReport = MutableStateFlow<BatchRecallReport?>(null)
    val recallReport: StateFlow<BatchRecallReport?> = _recallReport.asStateFlow()

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun prepareForSignOut() {
        _recallReport.value = null
        _snackbarMessage.value = null
    }

    // ---------- PHASE I1: WAREHOUSES, BATCHES & TRANSFERS ----------

    fun saveWarehouse(
        existingId: String?,
        companyId: String,
        code: String,
        name: String,
        type: WarehouseType,
        compatibility: HazardCompatibility,
        temperatureControl: Boolean,
        minTempC: Double?,
        maxTempC: Double?,
        address: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = warehouseRepo.saveWarehouse(
                existingId = existingId,
                companyId = companyId,
                code = code,
                name = name,
                warehouseType = type,
                hazardCompatibility = compatibility,
                temperatureControl = temperatureControl,
                minTempC = minTempC,
                maxTempC = maxTempC,
                address = address
            )
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { if (existingId == null) "Almacén creado." else "Almacén actualizado." },
                onFailure = { it.localizedMessage ?: "Error guardando almacén." }
            )
        }
    }

    fun registerBatch(
        companyId: String,
        warehouse: Warehouse,
        product: Product,
        batchCode: String,
        sourceType: BatchSourceType,
        sourceDocRef: String,
        manufactureDate: String,
        expirationDate: String,
        quantityInInputUom: Double,
        inputUom: String,
        unitCostPerInputUomUsd: Double,
        qaStatus: BatchQaStatus,
        storageTempC: Double?,
        notes: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = warehouseRepo.registerBatch(
                companyId = companyId,
                warehouseId = warehouse.id,
                warehouseName = warehouse.name,
                product = product,
                batchCode = batchCode,
                sourceType = sourceType,
                sourceDocRef = sourceDocRef,
                manufactureDate = manufactureDate,
                expirationDate = expirationDate,
                quantityInInputUom = quantityInInputUom,
                inputUom = inputUom,
                unitCostPerInputUomUsd = unitCostPerInputUomUsd,
                qaStatus = qaStatus,
                storageTempC = storageTempC,
                notes = notes
            )
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { "Lote $batchCode registrado en ${warehouse.name}." },
                onFailure = { it.localizedMessage ?: "Error registrando lote." }
            )
        }
    }

    fun createTransfer(
        companyId: String,
        fromWarehouse: Warehouse,
        toWarehouse: Warehouse,
        items: List<WarehouseTransferItem>,
        notes: String,
        actorName: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val companyBatches = batches.value.filter { it.companyId == companyId }
            val res = warehouseRepo.createTransfer(
                companyId = companyId,
                fromWarehouse = fromWarehouse,
                toWarehouse = toWarehouse,
                requestedItems = items,
                productsById = emptyMap(),
                batches = companyBatches,
                actorName = actorName,
                notes = notes
            )
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { "Traslado despachado hacia ${toWarehouse.name}." },
                onFailure = { it.localizedMessage ?: "Error creando traslado." }
            )
        }
    }

    fun completeTransfer(transfer: WarehouseTransfer, actorName: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = warehouseRepo.completeTransfer(
                transfer = transfer,
                actorName = actorName
            )
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { "Traslado ${transfer.transferCode} recibido." },
                onFailure = { it.localizedMessage ?: "Error completando traslado." }
            )
        }
    }

    fun cancelTransfer(transfer: WarehouseTransfer, actorName: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = warehouseRepo.cancelTransfer(transfer = transfer, actorName = actorName)
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { "Traslado ${transfer.transferCode} anulado." },
                onFailure = { it.localizedMessage ?: "Error cancelando traslado." }
            )
        }
    }

    // ---------- PHASE I2: BOM FORMULAS, PRODUCTION ORDERS, QA & RECALL ----------

    fun saveBom(
        existingId: String?,
        companyId: String,
        bomCode: String,
        version: Int,
        outputProduct: Product,
        outputQty: Double,
        outputUom: String,
        expectedYieldPercent: Double,
        estimatedLaborCostUsd: Double,
        estimatedOverheadCostUsd: Double,
        ingredients: List<BomIngredient>,
        processSteps: List<String>,
        safetyPpeNotes: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = manufacturingRepo.saveBom(
                existingId = existingId,
                companyId = companyId,
                bomCode = bomCode,
                version = version,
                outputProduct = outputProduct,
                outputQty = outputQty,
                outputUom = outputUom,
                expectedYieldPercent = expectedYieldPercent,
                estimatedLaborCostUsd = estimatedLaborCostUsd,
                estimatedOverheadCostUsd = estimatedOverheadCostUsd,
                ingredients = ingredients,
                processSteps = processSteps,
                safetyPpeNotes = safetyPpeNotes
            )
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { "Fórmula BOM $bomCode v$version guardada." },
                onFailure = { it.localizedMessage ?: "Error guardando fórmula BOM." }
            )
        }
    }

    fun createProductionOrder(
        companyId: String,
        bom: BomFormula,
        sourceWarehouseId: String,
        targetWarehouseId: String,
        plannedQty: Double,
        batchCode: String,
        expirationDate: String,
        assignedOperatorName: String,
        notes: String,
        productsById: Map<String, Product>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val count = productionOrders.value.count { it.companyId == companyId }
            val res = manufacturingRepo.createProductionOrder(
                companyId = companyId,
                bom = bom,
                sourceWarehouseId = sourceWarehouseId,
                targetWarehouseId = targetWarehouseId,
                plannedQty = plannedQty,
                batchCode = batchCode,
                expirationDate = expirationDate,
                assignedOperatorName = assignedOperatorName,
                notes = notes,
                existingOrdersCount = count,
                productsById = productsById
            )
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { code -> "Orden $code planificada." },
                onFailure = { it.localizedMessage ?: "Error creando orden de producción." }
            )
        }
    }

    fun generateShortagePurchaseRequest(
        companyId: String,
        order: ProductionOrder,
        shortages: List<MrpIngredientRequirement>,
        productsById: Map<String, Product>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = manufacturingRepo.generateShortagePurchaseRequest(
                companyId = companyId,
                order = order,
                shortages = shortages,
                productsById = productsById
            )
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { code -> "Solicitud de Compra $code enviada a Compras." },
                onFailure = { it.localizedMessage ?: "Error generando solicitud de compra." }
            )
        }
    }

    fun startProductionOrder(
        order: ProductionOrder,
        bom: BomFormula,
        productsById: Map<String, Product>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = manufacturingRepo.startProductionOrder(
                order = order,
                bom = bom,
                productsById = productsById,
                allBatches = batches.value.filter { it.companyId == order.companyId }
            )
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { "OP ${order.orderCode} iniciada. Materia prima descontada vía FEFO." },
                onFailure = { it.localizedMessage ?: "No se pudo iniciar la OP." }
            )
        }
    }

    fun completeProductionOrder(
        order: ProductionOrder,
        bom: BomFormula,
        actualProducedQty: Double,
        scrapQty: Double,
        laborCostUsd: Double,
        overheadCostUsd: Double,
        deviationReason: String,
        sendToQuarantineQa: Boolean,
        targetWarehouseName: String,
        expirationDate: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = manufacturingRepo.completeProductionOrder(
                order = order,
                bom = bom,
                actualProducedQty = actualProducedQty,
                scrapQty = scrapQty,
                laborCostUsd = laborCostUsd,
                overheadCostUsd = overheadCostUsd,
                deviationReason = deviationReason,
                sendToQuarantineQa = sendToQuarantineQa,
                targetWarehouseName = targetWarehouseName,
                expirationDate = expirationDate
            )
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = {
                    if (sendToQuarantineQa) "OP ${order.orderCode} cerrada en Cuarentena QA."
                    else "OP ${order.orderCode} completada e ingresada a stock."
                },
                onFailure = { it.localizedMessage ?: "Error cerrando OP." }
            )
        }
    }

    fun recordQaInspection(
        batch: InventoryBatch,
        inspectionCode: String,
        parameters: List<QaParameterMeasurement>,
        decision: QaDecision,
        coaUri: Uri?,
        notes: String,
        linkedOrder: ProductionOrder? = null
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val uploadedCoaUrl = if (coaUri != null) {
                mediaStorage.uploadPdfDocument(
                    workspaceId = workspaceSession.activeWorkspaceId.value,
                    moduleFolder = "qa_coa",
                    recordId = batch.batchCode,
                    pdfUri = coaUri
                ).getOrNull()?.downloadUrl.orEmpty()
            } else ""

            val res = manufacturingRepo.recordQaInspection(
                batch = batch,
                inspectionCode = inspectionCode,
                parameters = parameters,
                decision = decision,
                coaDocumentUrl = uploadedCoaUrl,
                notes = notes,
                linkedOrder = linkedOrder
            )
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { "Inspección QA $inspectionCode registrada (${decision.label})." },
                onFailure = { it.localizedMessage ?: "Error guardando inspección QA." }
            )
        }
    }

    fun runBatchRecallQuery(
        companyId: String,
        batchCodeQuery: String,
        kardex: List<KardexMovement>
    ) {
        _recallReport.value = manufacturingRepo.computeBatchRecallReport(
            batchCodeQuery = batchCodeQuery,
            batches = batches.value.filter { it.companyId == companyId },
            orders = productionOrders.value.filter { it.companyId == companyId },
            qaInspections = qaInspections.value.filter { it.companyId == companyId },
            kardex = kardex.filter { it.companyId == companyId }
        )
    }
}
