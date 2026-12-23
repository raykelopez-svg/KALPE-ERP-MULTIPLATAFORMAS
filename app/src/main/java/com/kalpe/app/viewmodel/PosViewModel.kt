package com.kalpe.app.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.kalpe.app.R
import com.kalpe.app.data.industrial.BomFormula
import com.kalpe.app.data.industrial.InventoryBatch
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.pos.PosOrder
import com.kalpe.app.data.pos.PosOrderChannel
import com.kalpe.app.data.pos.PosOrderItem
import com.kalpe.app.data.pos.PosPaymentLine
import com.kalpe.app.data.pos.PosKdsItemStatus
import com.kalpe.app.data.pos.PosRepository
import com.kalpe.app.data.pos.PosShift
import com.kalpe.app.data.pos.PosShiftCloseSummary
import com.kalpe.app.data.pos.PosTable
import com.kalpe.app.data.pos.PosTableZone
import com.kalpe.app.data.repository.WorkspaceSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PosViewModel(
    appContext: Context,
    workspaceSession: WorkspaceSession,
    db: FirebaseFirestore = FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id)),
    auth: FirebaseAuth = FirebaseAuth.getInstance()
) : ViewModel() {

    private val repo = PosRepository(db, auth, workspaceSession)

    val shifts: StateFlow<List<PosShift>> = repo.observeShifts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val orders: StateFlow<List<PosOrder>> = repo.observeOrders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val tables: StateFlow<List<PosTable>> = repo.observeTables()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _lastCompletedOrder = MutableStateFlow<PosOrder?>(null)
    val lastCompletedOrder: StateFlow<PosOrder?> = _lastCompletedOrder.asStateFlow()

    private val _lastCloseSummary = MutableStateFlow<Pair<PosShift, PosShiftCloseSummary>?>(null)
    val lastCloseSummary: StateFlow<Pair<PosShift, PosShiftCloseSummary>?> = _lastCloseSummary.asStateFlow()

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun clearLastCompletedOrder() {
        _lastCompletedOrder.value = null
    }

    fun clearLastCloseSummary() {
        _lastCloseSummary.value = null
    }

    fun prepareForSignOut() {
        _snackbarMessage.value = null
        _lastCompletedOrder.value = null
        _lastCloseSummary.value = null
    }

    fun openShift(
        companyId: String,
        registerName: String,
        bcvRate: Double,
        openingCashUsd: Double,
        openingCashBs: Double,
        notes: String = "",
        onOpened: (PosShift) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repo.openShift(
                companyId = companyId,
                registerName = registerName,
                bcvRate = bcvRate,
                openingCashUsd = openingCashUsd,
                openingCashBs = openingCashBs,
                existingShiftsCount = shifts.value.count { it.companyId == companyId },
                notes = notes
            )
            _isBusy.value = false
            res.fold(
                onSuccess = { shift ->
                    _snackbarMessage.value = "Caja ${shift.shiftCode} abierta."
                    onOpened(shift)
                },
                onFailure = { _snackbarMessage.value = it.localizedMessage ?: "Error abriendo caja." }
            )
        }
    }

    fun closeShiftZ(
        shift: PosShift,
        declaredTotals: Map<String, Double>,
        bcvRate: Double,
        notes: String = "",
        onClosed: (PosShiftCloseSummary) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val shiftOrders = orders.value.filter { it.shiftId == shift.id }
            val res = repo.closeShiftZ(shift, shiftOrders, declaredTotals, bcvRate, notes)
            _isBusy.value = false
            res.fold(
                onSuccess = { summary ->
                    _lastCloseSummary.value = shift to summary
                    _snackbarMessage.value = "Cierre Z ${shift.shiftCode} registrado."
                    onClosed(summary)
                },
                onFailure = { _snackbarMessage.value = it.localizedMessage ?: "Error en Cierre Z." }
            )
        }
    }

    fun saveTable(
        existingId: String?,
        companyId: String,
        tableCode: String,
        name: String,
        zone: PosTableZone,
        capacity: Int,
        notes: String = ""
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repo.saveTable(existingId, companyId, tableCode, name, zone, capacity, notes)
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { if (existingId == null) "Mesa creada." else "Mesa actualizada." },
                onFailure = { it.localizedMessage ?: "Error guardando mesa." }
            )
        }
    }

    fun deleteTable(table: PosTable) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repo.deleteTable(table)
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { "Mesa eliminada." },
                onFailure = { it.localizedMessage ?: "Error eliminando mesa." }
            )
        }
    }

    fun sendOrUpdateTableOrder(
        existingOrder: PosOrder?,
        companyId: String,
        shiftId: String,
        table: PosTable?,
        orderChannel: PosOrderChannel,
        customerName: String,
        customerRif: String,
        items: List<PosOrderItem>,
        ticketDiscountPercent: Double,
        tipPercent: Double,
        bcvRate: Double,
        sendToKitchen: Boolean,
        notes: String = "",
        onSaved: (PosOrder) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repo.sendOrUpdateTableOrder(
                existingOrder = existingOrder,
                companyId = companyId,
                shiftId = shiftId,
                table = table,
                orderChannel = orderChannel,
                customerName = customerName,
                customerRif = customerRif,
                items = items,
                ticketDiscountPercent = ticketDiscountPercent,
                tipPercent = tipPercent,
                bcvRate = bcvRate,
                existingOrdersCount = orders.value.count { it.companyId == companyId },
                sendToKitchen = sendToKitchen,
                notes = notes
            )
            _isBusy.value = false
            res.fold(
                onSuccess = { saved ->
                    _snackbarMessage.value = if (sendToKitchen) {
                        "Comanda ${saved.ticketCode} enviada a estación."
                    } else {
                        "Orden ${saved.ticketCode} guardada."
                    }
                    onSaved(saved)
                },
                onFailure = { _snackbarMessage.value = it.localizedMessage ?: "Error enviando comanda." }
            )
        }
    }

    fun advanceKdsItemStatus(order: PosOrder, itemIndex: Int, newStatus: PosKdsItemStatus) {
        viewModelScope.launch {
            val res = repo.advanceKdsItemStatus(order, itemIndex, newStatus)
            res.onFailure { _snackbarMessage.value = it.localizedMessage ?: "Error actualizando KDS." }
        }
    }

    fun markTablePorCobrar(table: PosTable) {
        viewModelScope.launch {
            val res = repo.markTablePorCobrar(table)
            res.fold(
                onSuccess = { _snackbarMessage.value = "${table.name} marcada POR COBRAR." },
                onFailure = { _snackbarMessage.value = it.localizedMessage ?: "Error actualizando mesa." }
            )
        }
    }

    fun checkoutOrder(
        company: Company,
        shift: PosShift,
        existingOrder: PosOrder?,
        table: PosTable?,
        orderChannel: PosOrderChannel,
        customerName: String,
        customerRif: String,
        creditClient: ClientSite?,
        items: List<PosOrderItem>,
        ticketDiscountPercent: Double,
        tipPercent: Double,
        bcvRate: Double,
        payments: List<PosPaymentLine>,
        preferredChangeCurrency: String,
        productsById: Map<String, Product>,
        bomsByProductId: Map<String, BomFormula>,
        allBatches: List<InventoryBatch>,
        returnableActive: Boolean,
        notes: String = "",
        onCompleted: (PosOrder) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repo.checkoutOrderAtomic(
                company = company,
                shift = shift,
                existingOrder = existingOrder,
                table = table,
                orderChannel = orderChannel,
                customerName = customerName,
                customerRif = customerRif,
                creditClient = creditClient,
                items = items,
                ticketDiscountPercent = ticketDiscountPercent,
                tipPercent = tipPercent,
                bcvRate = bcvRate,
                payments = payments,
                preferredChangeCurrency = preferredChangeCurrency,
                productsById = productsById,
                bomsByProductId = bomsByProductId,
                allBatches = allBatches,
                returnableActive = returnableActive,
                existingOrdersCount = orders.value.count { it.companyId == company.id },
                notes = notes
            )
            _isBusy.value = false
            res.fold(
                onSuccess = { paid ->
                    _lastCompletedOrder.value = paid
                    _snackbarMessage.value = "Venta ${paid.ticketCode} cobrada."
                    onCompleted(paid)
                },
                onFailure = { _snackbarMessage.value = it.localizedMessage ?: "Error al cobrar ticket." }
            )
        }
    }

    fun voidPaidOrder(
        company: Company,
        order: PosOrder,
        voidReason: String,
        productsById: Map<String, Product>,
        bomsByProductId: Map<String, BomFormula>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repo.voidPaidOrderAtomic(company, order, voidReason, productsById, bomsByProductId)
            _isBusy.value = false
            _snackbarMessage.value = res.fold(
                onSuccess = { "Ticket ${order.ticketCode} anulado y stock reversado." },
                onFailure = { it.localizedMessage ?: "Error anulando ticket." }
            )
        }
    }
}
