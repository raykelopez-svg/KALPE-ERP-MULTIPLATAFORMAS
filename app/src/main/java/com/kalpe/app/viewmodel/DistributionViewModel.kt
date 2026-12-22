package com.kalpe.app.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kalpe.app.data.distribution.ComodatoAsset
import com.kalpe.app.data.distribution.ComodatoStatus
import com.kalpe.app.data.distribution.ContainerMovement
import com.kalpe.app.data.distribution.ContainerMovementType
import com.kalpe.app.data.distribution.DispatchLoad
import com.kalpe.app.data.distribution.DispatchLoadItem
import com.kalpe.app.data.distribution.DispatchLoadType
import com.kalpe.app.data.distribution.DsdRouteRepository
import com.kalpe.app.data.distribution.OrderMode
import com.kalpe.app.data.distribution.PriceList
import com.kalpe.app.data.distribution.PriceListItem
import com.kalpe.app.data.distribution.ReturnableContainerAccount
import com.kalpe.app.data.distribution.ReturnablesComodatoRepository
import com.kalpe.app.data.distribution.SalesChannel
import com.kalpe.app.data.distribution.SalesOrder
import com.kalpe.app.data.distribution.SalesOrderItem
import com.kalpe.app.data.distribution.SalesOrderStatus
import com.kalpe.app.data.industrial.InventoryBatch
import com.kalpe.app.data.model.ClientInvoice
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.repository.WorkspaceSession
import com.kalpe.app.data.storage.MediaStorageRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DistributionViewModel(
    appContext: Context,
    private val workspaceSession: WorkspaceSession,
    db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    auth: FirebaseAuth = FirebaseAuth.getInstance()
) : ViewModel() {

    private val dsdRepo = DsdRouteRepository(db, auth, workspaceSession)
    private val returnablesRepo = ReturnablesComodatoRepository(db, auth, workspaceSession)
    private val mediaStorage = MediaStorageRepository(appContext)

    val priceLists: StateFlow<List<PriceList>> = dsdRepo.observePriceLists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val salesOrders: StateFlow<List<SalesOrder>> = dsdRepo.observeSalesOrders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val dispatchLoads: StateFlow<List<DispatchLoad>> = dsdRepo.observeDispatchLoads()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val returnableAccounts: StateFlow<List<ReturnableContainerAccount>> = returnablesRepo.observeReturnableAccounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val containerMovements: StateFlow<List<ContainerMovement>> = returnablesRepo.observeContainerMovements()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val comodatoAssets: StateFlow<List<ComodatoAsset>> = returnablesRepo.observeComodatoAssets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun prepareForSignOut() {
        _snackbarMessage.value = null
    }

    fun notifyMessage(message: String) {
        _snackbarMessage.value = message
    }

    // ---------- PHASE I3: DSD PRICE LISTS, PRESALES, LOAD & SETTLEMENT ----------

    fun savePriceList(
        existingId: String?,
        companyId: String,
        name: String,
        channel: SalesChannel,
        currency: String,
        items: List<PriceListItem>,
        active: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = dsdRepo.savePriceList(existingId, companyId, name, channel, currency, items, active)
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { if (existingId == null) "Lista de precios creada." else "Lista de precios actualizada." },
                onFailure = { it.localizedMessage ?: "Error guardando lista de precios." }
            )
        }
    }

    fun createSalesOrder(
        companyId: String,
        client: ClientSite,
        clientInvoices: List<ClientInvoice>,
        priceListId: String,
        orderMode: OrderMode,
        items: List<SalesOrderItem>,
        paymentType: String,
        deliveryDate: String,
        notes: String,
        activeRoleCode: String,
        creditOverrideApproved: Boolean,
        sourceMarketOrderId: String = ""
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val count = salesOrders.value.count { it.companyId == companyId }
            val res = dsdRepo.createSalesOrder(
                companyId = companyId,
                client = client,
                clientInvoices = clientInvoices,
                priceListId = priceListId,
                orderMode = orderMode,
                items = items,
                paymentType = paymentType,
                deliveryDate = deliveryDate,
                notes = notes,
                existingOrdersCount = count,
                activeRoleCode = activeRoleCode,
                creditOverrideApproved = creditOverrideApproved,
                sourceMarketOrderId = sourceMarketOrderId
            )
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { code -> "Pedido $code registrado (${client.name})." },
                onFailure = { it.localizedMessage ?: "Error creando pedido DSD." }
            )
        }
    }

    fun updateSalesOrderStatus(orderId: String, status: SalesOrderStatus) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = dsdRepo.updateSalesOrderStatus(orderId, status)
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { "Estado de pedido actualizado a ${status.label}." },
                onFailure = { it.localizedMessage ?: "Error actualizando pedido." }
            )
        }
    }

    fun createDispatchLoad(
        companyId: String,
        sourceWarehouseId: String,
        sourceWarehouseName: String,
        loadType: DispatchLoadType,
        driverName: String,
        sellerName: String,
        vehiclePlate: String,
        vehicleName: String,
        maxCapacityKg: Double,
        selectedOrders: List<SalesOrder>,
        requestedLines: List<DispatchLoadItem>,
        productsById: Map<String, Product>,
        availableBatches: List<InventoryBatch>,
        notes: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val count = dispatchLoads.value.count { it.companyId == companyId }
            val res = dsdRepo.createDispatchLoadAtomic(
                companyId = companyId,
                sourceWarehouseId = sourceWarehouseId,
                sourceWarehouseName = sourceWarehouseName,
                loadType = loadType,
                driverName = driverName,
                sellerName = sellerName,
                vehiclePlate = vehiclePlate,
                vehicleName = vehicleName,
                maxCapacityKg = maxCapacityKg,
                selectedOrders = selectedOrders,
                requestedLines = requestedLines,
                productsById = productsById,
                availableBatches = availableBatches,
                existingLoadsCount = count,
                notes = notes
            )
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { code -> "Carga $code despachada a ruta con picking FEFO." },
                onFailure = { it.localizedMessage ?: "Error creando carga de camión." }
            )
        }
    }

    fun markLoadPendingSettlement(load: DispatchLoad) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = dsdRepo.markLoadPendingSettlement(load)
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { "Carga ${load.loadCode} lista para liquidación." },
                onFailure = { it.localizedMessage ?: "Error actualizando estado de carga." }
            )
        }
    }

    fun settleDispatchLoad(
        load: DispatchLoad,
        settledItems: List<DispatchLoadItem>,
        linkedOrders: List<SalesOrder>,
        clientsById: Map<String, ClientSite>,
        productsById: Map<String, Product>,
        bcvRate: Double,
        cashCollectedUsd: Double,
        transferCollectedUsd: Double,
        posCollectedUsd: Double,
        creditAssignedUsd: Double,
        returnableClient: ClientSite?,
        returnableSku: String,
        returnableName: String,
        returnableDeliveredQty: Int,
        returnableCollectedQty: Int,
        returnableDepositUsd: Double,
        existingInvoicesCount: Int,
        notes: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = dsdRepo.settleDispatchLoadAtomic(
                load = load,
                settledItems = settledItems,
                linkedOrders = linkedOrders,
                clientsById = clientsById,
                productsById = productsById,
                bcvRate = bcvRate,
                cashCollectedUsd = cashCollectedUsd,
                transferCollectedUsd = transferCollectedUsd,
                posCollectedUsd = posCollectedUsd,
                creditAssignedUsd = creditAssignedUsd,
                returnableClient = returnableClient,
                returnableSku = returnableSku,
                returnableName = returnableName,
                returnableDeliveredQty = returnableDeliveredQty,
                returnableCollectedQty = returnableCollectedQty,
                returnableDepositUsd = returnableDepositUsd,
                existingAccounts = returnableAccounts.value,
                existingInvoicesCount = existingInvoicesCount,
                notes = notes
            )
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { b ->
                    "Ruta ${load.loadCode} liquidada. Facturable: $${b.expectedBillableUsd} | Dif.: $${b.cashDifferenceUsd}"
                },
                onFailure = { it.localizedMessage ?: "Error liquidando carga DSD." }
            )
        }
    }

    // ---------- PHASE I4: RETURNABLE CONTAINERS & COMODATOS ----------

    fun recordContainerMovement(
        companyId: String,
        client: ClientSite,
        containerSku: String,
        containerName: String,
        movementType: ContainerMovementType,
        quantity: Int,
        unitDepositUsd: Double,
        documentRef: String,
        notes: String,
        bcvRate: Double
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = returnablesRepo.recordContainerMovement(
                companyId = companyId,
                client = client,
                containerSku = containerSku,
                containerName = containerName,
                movementType = movementType,
                quantity = quantity,
                unitDepositUsd = unitDepositUsd,
                documentRef = documentRef,
                notes = notes,
                bcvRate = bcvRate,
                existingAccounts = returnableAccounts.value
            )
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { newBal -> "Movimiento registrado. Saldo actual de ${client.name}: $newBal und." },
                onFailure = { it.localizedMessage ?: "Error registrando movimiento de envases." }
            )
        }
    }

    fun saveComodatoAsset(
        existingId: String?,
        companyId: String,
        assetCode: String,
        assetName: String,
        serialNumber: String,
        client: ClientSite,
        installedDate: String,
        minMonthlyPurchaseUsd: Double,
        status: ComodatoStatus,
        lastAuditDate: String,
        photoAuditUrl: String,
        notes: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = returnablesRepo.saveComodatoAsset(
                existingId = existingId,
                companyId = companyId,
                assetCode = assetCode,
                assetName = assetName,
                serialNumber = serialNumber,
                client = client,
                installedDate = installedDate,
                minMonthlyPurchaseUsd = minMonthlyPurchaseUsd,
                status = status,
                lastAuditDate = lastAuditDate,
                photoAuditUrl = photoAuditUrl,
                notes = notes
            )
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { if (existingId == null) "Equipo en comodato registrado." else "Comodato actualizado." },
                onFailure = { it.localizedMessage ?: "Error guardando equipo en comodato." }
            )
        }
    }

    suspend fun uploadComodatoAuditPhoto(companyId: String, assetCode: String, uri: Uri): Result<String> =
        mediaStorage.uploadOperationalEvidence(
            workspaceId = workspaceSession.activeWorkspaceId.value,
            moduleFolder = "comodatos",
            recordId = "${companyId}_${assetCode.ifBlank { "audit" }}",
            imageUri = uri
        ).map { it.downloadUrl }

    fun scheduleComodatoMaintenance(
        asset: ComodatoAsset,
        technicianName: String,
        scheduledDate: String,
        notes: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = returnablesRepo.scheduleComodatoPreventiveMaintenance(asset, technicianName, scheduledDate, notes)
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { "Mantenimiento preventivo programado para ${asset.assetCode}." },
                onFailure = { it.localizedMessage ?: "Error programando mantenimiento." }
            )
        }
    }
}
