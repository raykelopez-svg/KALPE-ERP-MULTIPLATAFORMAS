package com.kalpe.app.ui.screens

import com.kalpe.app.ui.components.spotlightTarget

import com.kalpe.app.ui.theme.kalpeColors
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.DeliveryNote
import com.kalpe.app.data.model.DeliveryNoteScope
import com.kalpe.app.data.model.DeliveryNoteType
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.InterCompanyRequestStatus
import com.kalpe.app.data.model.InterCompanyStockRequest
import com.kalpe.app.data.model.ServiceModality
import com.kalpe.app.data.model.Worker
import com.kalpe.app.data.model.WorkerLoan
import com.kalpe.app.data.model.WorkerLoanDuration
import com.kalpe.app.data.model.WorkerLoanStatus
import com.kalpe.app.data.model.WorkerStatus
import com.kalpe.app.data.pdf.ErpPdfGenerator
import com.kalpe.app.ui.components.ErpEmptyState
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
import com.kalpe.app.data.model.TransportTrip
import com.kalpe.app.data.model.TransportTripStatus
import com.kalpe.app.data.util.SearchUtils
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.foundation.layout.heightIn
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun GroupLoansScreen(
    snapshot: ErpWorkspaceSnapshot,
    onSaveWorkerLoan: (
        existingId: String?,
        worker: Worker,
        hiringCompanyName: String,
        borrowingCompany: Company,
        durationType: WorkerLoanDuration,
        targetClientName: String,
        startDate: String,
        endDate: String,
        notes: String
    ) -> Unit,
    onApproveWorkerLoan: (String) -> Unit = {},
    onRejectWorkerLoan: (String, String) -> Unit = { _, _ -> },
    onFinishWorkerLoan: (String) -> Unit,
    onDeleteWorkerLoan: (String) -> Unit,
    onCreateStockRequest: (
        requestingCompany: Company,
        sourceCompany: Company,
        items: List<ErpLineItem>,
        notes: String
    ) -> Unit,
    onApproveStockRequest: (InterCompanyStockRequest) -> Unit,
    onRejectStockRequest: (String, String) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val company = snapshot.activeCompany
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateLoanDialog by remember { mutableStateOf(false) }
    var showCreateStockDialog by remember { mutableStateOf(false) }
    var rejectingLoan by remember { mutableStateOf<WorkerLoan?>(null) }
    var rejectingRequest by remember { mutableStateOf<InterCompanyStockRequest?>(null) }
    var pdfPreviewPayload by remember { mutableStateOf<Pair<String, ByteArray>?>(null) }

    var loanFilter by remember { mutableStateOf("TODOS") }
    var loanSearchQuery by remember { mutableStateOf("") }
    var stockFilter by remember { mutableStateOf("TODOS") }
    var stockSearchQuery by remember { mutableStateOf("") }

    val activeLoans = snapshot.workerLoans.count { it.isCurrentlyActive() }
    val pendingLoans = snapshot.workerLoans.count { it.isPendingApproval() }
    val pendingStockReqs = snapshot.interCompanyRequests.count { it.statusEnum() == InterCompanyRequestStatus.PENDIENTE }

    Scaffold(
        floatingActionButton = {
            if (company != null) {
                FloatingActionButton(
                    onClick = {
                        if (selectedTab == 0) showCreateLoanDialog = true
                        else showCreateStockDialog = true
                    },
                    containerColor = NavyPrimary,
                    contentColor = Color.White,
                    modifier = Modifier
                        .testTag("group_loans_add_fab")
                        .spotlightTarget("group_loans_add_fab")
                ) {
                    Icon(
                        imageVector = if (selectedTab == 0) Icons.Rounded.GroupAdd else Icons.Rounded.Add,
                        contentDescription = if (selectedTab == 0) "Prestar personal entre empresas" else "Solicitar insumos a empresa del grupo"
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("group_loans_screen")
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(
                    text = "Préstamos e Inter-Empresas del Grupo",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${company?.shortName ?: "Empresa"} • Personal compartido (Choferes, Líderes, Backup) y traslado de stock entre empresas",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiCard(
                        title = "Personal Prestado",
                        value = activeLoans.toString(),
                        subtitle = "${snapshot.workerLoans.size} registros históricos",
                        icon = Icons.Rounded.People,
                        accentColor = kalpeColors.navy,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Pedidos Stock Grupo",
                        value = pendingStockReqs.toString(),
                        subtitle = "${snapshot.interCompanyRequests.size} solicitudes totales",
                        icon = Icons.Rounded.SwapHoriz,
                        accentColor = kalpeColors.slate,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                modifier = Modifier.spotlightTarget("grouploans_tabs_bar")
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Préstamo de Personal ($activeLoans)") },
                    modifier = Modifier.testTag("group_loans_tab_staff")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Pedidos de Stock ($pendingStockReqs)") },
                    modifier = Modifier.testTag("group_loans_tab_stock")
                )
            }

            if (selectedTab == 0) {
                val filteredLoans = remember(snapshot.workerLoans, loanFilter, loanSearchQuery, company?.id) {
                    snapshot.workerLoans.filter { loan ->
                        val matchesMode = when (loanFilter) {
                            "PENDIENTES" -> loan.isPendingApproval()
                            "RECIBIDOS" -> loan.borrowingCompanyId == company?.id
                            "PRESTADOS" -> loan.hiringCompanyId == company?.id
                            "ACTIVOS" -> loan.isCurrentlyActive()
                            else -> true
                        }
                        val matchesQ = SearchUtils.matchesNormalized(
                            loanSearchQuery,
                            loan.workerName,
                            loan.workerCedula,
                            loan.workerRole,
                            loan.hiringCompanyName,
                            loan.borrowingCompanyName,
                            loan.targetClientName,
                            loan.notes
                        )
                        matchesMode && matchesQ
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        OutlinedTextField(
                            value = loanSearchQuery,
                            onValueChange = { loanSearchQuery = it },
                            placeholder = { Text("Buscar trabajador, cédula, empresa o cliente...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (loanSearchQuery.isNotBlank()) {
                                    IconButton(onClick = { loanSearchQuery = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda")
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("group_loans_staff_search_input")
                        )
                    }
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(
                                "TODOS" to "Todos",
                                "PENDIENTES" to "Pendientes ($pendingLoans)",
                                "ACTIVOS" to "Activos ($activeLoans)",
                                "RECIBIDOS" to "Recibidos aquí",
                                "PRESTADOS" to "Prestados desde aquí"
                            ).forEach { (key, lbl) ->
                                FilterChip(
                                    selected = loanFilter == key,
                                    onClick = { loanFilter = key },
                                    label = { Text(lbl) }
                                )
                            }
                        }
                    }
                    if (filteredLoans.isEmpty()) {
                        item {
                            ErpEmptyState(
                                icon = Icons.Rounded.GroupAdd,
                                title = "Sin préstamos de personal registrados",
                                subtitle = "Comparte choferes, líderes, backup u operarios entre empresas del grupo con aprobación formal conservando la nómina en su empresa contratante."
                            )
                        }
                    } else {
                        items(filteredLoans, key = { it.id }) { loan ->
                            WorkerLoanCard(
                                loan = loan,
                                activeCompanyId = company?.id.orEmpty(),
                                onApprove = { onApproveWorkerLoan(loan.id) },
                                onReject = { rejectingLoan = loan },
                                onFinish = { onFinishWorkerLoan(loan.id) },
                                onDelete = { onDeleteWorkerLoan(loan.id) }
                            )
                        }
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            } else {
                val filteredReqs = remember(snapshot.interCompanyRequests, stockFilter, stockSearchQuery, company?.id) {
                    snapshot.interCompanyRequests.filter { req ->
                        val matchesMode = when (stockFilter) {
                            "POR_APROBAR" -> req.sourceCompanyId == company?.id && req.statusEnum() == InterCompanyRequestStatus.PENDIENTE
                            "MIS_PEDIDOS" -> req.requestingCompanyId == company?.id
                            else -> true
                        }
                        val matchesQ = SearchUtils.matchesNormalized(
                            stockSearchQuery,
                            req.requestCode,
                            req.sourceCompanyName,
                            req.requestingCompanyName,
                            req.requesterName,
                            req.notes,
                            req.linkedDeliveryNoteCode,
                            req.parsedItems().joinToString(" ") { "${it.sku} ${it.description}" }
                        )
                        matchesMode && matchesQ
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        OutlinedTextField(
                            value = stockSearchQuery,
                            onValueChange = { stockSearchQuery = it },
                            placeholder = { Text("Buscar código, producto, empresa o solicitante...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (stockSearchQuery.isNotBlank()) {
                                    IconButton(onClick = { stockSearchQuery = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda")
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("group_loans_stock_search_input")
                        )
                    }
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("TODOS" to "Todos", "POR_APROBAR" to "Por Aprobar (Origen)", "MIS_PEDIDOS" to "Solicitados por ${company?.shortName ?: "mí"}").forEach { (key, lbl) ->
                                FilterChip(
                                    selected = stockFilter == key,
                                    onClick = { stockFilter = key },
                                    label = { Text(lbl) }
                                )
                            }
                        }
                    }
                    if (filteredReqs.isEmpty()) {
                        item {
                            ErpEmptyState(
                                icon = Icons.Rounded.Inventory2,
                                title = "Sin solicitudes de insumos entre empresas",
                                subtitle = "Si tu empresa se queda sin un insumo (ej. cloro), solicítalo a otra empresa del grupo para emitir nota de entrega interna y trasladar inventario."
                            )
                        }
                    } else {
                        items(filteredReqs, key = { it.id }) { req ->
                            InterCompanyStockRequestCard(
                                req = req,
                                activeCompanyId = company?.id.orEmpty(),
                                onApprove = { onApproveStockRequest(req) },
                                onReject = { rejectingRequest = req },
                                onViewInternalNotePdf = {
                                    val srcComp = snapshot.companies.firstOrNull { it.id == req.sourceCompanyId } ?: company
                                    if (srcComp == null) {
                                        onNotify("No se encontró la empresa emisora para generar la nota.")
                                    } else {
                                        val note = snapshot.deliveryNotes.firstOrNull { it.id == req.linkedDeliveryNoteId }
                                            ?: DeliveryNote(
                                                id = req.linkedDeliveryNoteId,
                                                companyId = srcComp.id,
                                                controlNumber = req.linkedDeliveryNoteCode.ifBlank { req.requestCode },
                                                noteType = DeliveryNoteType.ENTREGA.code,
                                                noteScope = DeliveryNoteScope.MATERIALES.code,
                                                serviceType = ServiceModality.FIJO.code,
                                                clientName = "TRANSFERENCIA INTERNA — ${req.requestingCompanyName}",
                                                receiverName = req.requesterName.ifBlank { req.requestingCompanyName },
                                                carrierName = "Logística Interna Grupo",
                                                dispatcherName = req.approverName.ifBlank { "Almacén" },
                                                notes = "Solicitud interempresa ${req.requestCode}. ${req.notes}".trim(),
                                                status = "EMITIDA",
                                                items = req.items,
                                                totalUsd = req.parsedItems().sumOf { it.quantity * it.unitCostUsd },
                                                bcvRateAtIssue = snapshot.settings.bcvRate
                                            )
                                        val bytes = ErpPdfGenerator.buildDeliveryNotePdf(
                                            company = srcComp,
                                            note = note,
                                            context = context
                                        )
                                        pdfPreviewPayload = "${note.controlNumber}.pdf" to bytes
                                    }
                                }
                            )
                        }
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            }
        }
    }

    if (showCreateLoanDialog && company != null) {
        WorkerLoanCreateDialog(
            activeCompany = company,
            companies = snapshot.companies,
            allWorkers = snapshot.allWorkers,
            allClients = snapshot.allClients,
            allTransportTrips = snapshot.allTransportTrips,
            onDismiss = { showCreateLoanDialog = false },
            onSave = { worker, hiringCompName, borrowingComp, duration, targetClient, start, end, notes ->
                onSaveWorkerLoan(null, worker, hiringCompName, borrowingComp, duration, targetClient, start, end, notes)
                showCreateLoanDialog = false
            }
        )
    }

    if (showCreateStockDialog && company != null) {
        InterCompanyStockRequestDialog(
            requestingCompany = company,
            companies = snapshot.companies,
            allProducts = snapshot.allProducts,
            onDismiss = { showCreateStockDialog = false },
            onSubmit = { sourceComp, items, notes ->
                onCreateStockRequest(company, sourceComp, items, notes)
                showCreateStockDialog = false
            }
        )
    }

    rejectingLoan?.let { loan ->
        var reason by remember(loan.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectingLoan = null },
            title = { Text("Rechazar Préstamo de ${loan.workerName}") },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Motivo del rechazo *") },
                    placeholder = { Text("Ej. Personal requerido en sede origen esta semana") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRejectWorkerLoan(loan.id, reason.trim())
                        rejectingLoan = null
                    },
                    enabled = reason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger)
                ) { Text("Rechazar") }
            },
            dismissButton = { TextButton(onClick = { rejectingLoan = null }) { Text("Cancelar") } }
        )
    }

    rejectingRequest?.let { req ->
        var reason by remember(req.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectingRequest = null },
            title = { Text("Rechazar Solicitud ${req.requestCode}") },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Motivo del rechazo *") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRejectStockRequest(req.id, reason.trim())
                        rejectingRequest = null
                    },
                    enabled = reason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger)
                ) { Text("Rechazar") }
            },
            dismissButton = { TextButton(onClick = { rejectingRequest = null }) { Text("Cancelar") } }
        )
    }

    pdfPreviewPayload?.let { (fileName, bytes) ->
        PdfPreviewDialog(
            documentTitle = "Nota Interna — ${fileName.removeSuffix(".pdf")}",
            fileName = fileName,
            pdfBytes = bytes,
            onDismiss = { pdfPreviewPayload = null },
            onNotify = onNotify
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkerLoanCard(
    loan: WorkerLoan,
    activeCompanyId: String,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onFinish: () -> Unit,
    onDelete: () -> Unit
) {
    val st = loan.statusEnum()
    val active = st == WorkerLoanStatus.ACTIVO
    val pending = st == WorkerLoanStatus.PENDIENTE
    val isReceivedHere = loan.borrowingCompanyId == activeCompanyId
    val (stBg, stFg) = when (st) {
        WorkerLoanStatus.PENDIENTE -> kalpeColors.warningContainer to kalpeColors.warning
        WorkerLoanStatus.ACTIVO -> kalpeColors.successContainer to kalpeColors.success
        WorkerLoanStatus.RECHAZADO -> kalpeColors.dangerContainer to kalpeColors.danger
        WorkerLoanStatus.FINALIZADO -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    ElevatedCard(modifier = Modifier.fillMaxWidth().testTag("worker_loan_card_${loan.id}")) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatusPill(
                            label = if (isReceivedHere) "Recibido en préstamo" else "Cedido en préstamo",
                            containerColor = if (isReceivedHere) kalpeColors.slateContainer else kalpeColors.warningContainer,
                            contentColor = if (isReceivedHere) kalpeColors.slate else kalpeColors.warning
                        )
                        StatusPill(
                            label = loan.durationEnum().label,
                            containerColor = kalpeColors.navyContainer,
                            contentColor = kalpeColors.navy
                        )
                    }
                    Text(loan.workerName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${loan.workerRole.ifBlank { "Operario" }} • C.I.: ${loan.workerCedula.ifBlank { "-" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    label = st.label,
                    containerColor = stBg,
                    contentColor = stFg
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Contratante (Nómina): ${loan.hiringCompanyName}  ->  Operando en: ${loan.borrowingCompanyName}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = kalpeColors.navy
                    )
                    if (loan.targetClientName.isNotBlank()) {
                        Text("Servicio / Cliente destino: ${loan.targetClientName}", style = MaterialTheme.typography.labelSmall)
                    }
                    val dateRange = if (loan.indefiniteLoan || loan.durationEnum() == WorkerLoanDuration.INDEFINIDO) {
                        "Desde ${loan.startDate.ifBlank { "hoy" }} • Indefinido"
                    } else {
                        "Del ${loan.startDate.ifBlank { "-" }} al ${loan.endDate.ifBlank { "Por definir" }}"
                    }
                    Text(dateRange, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (loan.approvedBy.isNotBlank()) {
                        val verb = if (st == WorkerLoanStatus.RECHAZADO) "Rechazado por" else "Aprobado por"
                        Text(
                            text = "$verb: ${loan.approvedBy}${if (loan.approvedAt.isNotBlank()) " (${loan.approvedAt})" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (st == WorkerLoanStatus.RECHAZADO) kalpeColors.danger else kalpeColors.success,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (loan.rejectionReason.isNotBlank()) {
                        Text(
                            text = "Motivo rechazo: ${loan.rejectionReason}",
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.danger
                        )
                    }
                    if (loan.notes.isNotBlank()) {
                        Text("Obs: ${loan.notes}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if (pending) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onApprove,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                        modifier = Modifier.weight(1f).testTag("approve_worker_loan_${loan.id}")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Aceptar Préstamo")
                    }
                    OutlinedButton(
                        onClick = onReject,
                        modifier = Modifier.testTag("reject_worker_loan_${loan.id}")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = kalpeColors.danger, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Rechazar", color = kalpeColors.danger)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar préstamo", tint = kalpeColors.danger)
                    }
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    if (active) {
                        OutlinedButton(onClick = onFinish, modifier = Modifier.testTag("finish_worker_loan_${loan.id}")) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Finalizar Préstamo")
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar préstamo", tint = kalpeColors.danger)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InterCompanyStockRequestCard(
    req: InterCompanyStockRequest,
    activeCompanyId: String,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onViewInternalNotePdf: () -> Unit
) {
    val st = req.statusEnum()
    val (bg, fg) = when (st) {
        InterCompanyRequestStatus.PENDIENTE -> kalpeColors.warningContainer to kalpeColors.warning
        InterCompanyRequestStatus.APROBADA, InterCompanyRequestStatus.DESPACHADA -> kalpeColors.successContainer to kalpeColors.success
        InterCompanyRequestStatus.RECHAZADA -> kalpeColors.dangerContainer to kalpeColors.danger
    }
    val items = remember(req.items) { req.parsedItems() }

    ElevatedCard(modifier = Modifier.fillMaxWidth().testTag("inter_company_req_card_${req.id}")) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatusPill(label = req.requestCode, containerColor = kalpeColors.navyContainer, contentColor = kalpeColors.navy)
                        if (req.linkedDeliveryNoteCode.isNotBlank()) {
                            StatusPill(label = req.linkedDeliveryNoteCode, containerColor = kalpeColors.slateContainer, contentColor = kalpeColors.slate)
                        }
                    }
                    Text(
                        text = "${req.sourceCompanyName} -> ${req.requestingCompanyName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Solicita: ${req.requesterName.ifBlank { req.requestingCompanyName }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(label = st.label, containerColor = bg, contentColor = fg)
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    items.forEach { line ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${line.sku} • ${line.description}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.width(8.dp))
                            Text("${formatQty(line.quantity)} ${line.uom}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (req.notes.isNotBlank()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text("Notas: ${req.notes}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (st == InterCompanyRequestStatus.PENDIENTE) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onReject,
                        modifier = Modifier.weight(1f).testTag("reject_stock_req_${req.id}")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Rechazar")
                    }
                    Button(
                        onClick = onApprove,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                        modifier = Modifier.weight(1.4f).testTag("approve_stock_req_${req.id}")
                    ) {
                        Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (req.sourceCompanyId == activeCompanyId) "Aprobar y Nota Interna" else "Aprobar (${req.sourceCompanyName})")
                    }
                }
            } else if (st == InterCompanyRequestStatus.APROBADA || st == InterCompanyRequestStatus.DESPACHADA) {
                FilledTonalButton(
                    onClick = onViewInternalNotePdf,
                    modifier = Modifier.fillMaxWidth().testTag("pdf_stock_req_${req.id}")
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ver / Compartir Nota de Entrega Interna PDF")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkerLoanCreateDialog(
    activeCompany: Company,
    companies: List<Company>,
    allWorkers: List<Worker>,
    allClients: List<com.kalpe.app.data.model.ClientSite>,
    allTransportTrips: List<TransportTrip>,
    onDismiss: () -> Unit,
    onSave: (Worker, String, Company, WorkerLoanDuration, String, String, String, String) -> Unit
) {
    val siblingCompanies = remember(companies, activeCompany.id) {
        companies.filter { it.id != activeCompany.id }
    }
    val companiesById = remember(companies) { companies.associateBy { it.id } }

    // Strict isolation mode:
    // true = Borrow from OTHER companies (never show activeCompany's own staff!)
    // false = Lend activeCompany's staff to ANOTHER company
    var borrowMode by remember { mutableStateOf(siblingCompanies.isNotEmpty()) }
    var sourceCompanyFilterId by remember { mutableStateOf<String?>(null) }

    // Active drivers currently EN_RUTA / LLEGO / RETORNANDO cannot be loaned until trip completes
    val activeTripsByDriver = remember(allTransportTrips, companiesById) {
        allTransportTrips
            .filter { it.statusEnum().occupiesResources() }
            .associate { trip ->
                SearchUtils.normalize(trip.driverName) to
                    "${trip.tripCode} en ${companiesById[trip.companyId]?.shortName ?: "otra empresa"}"
            }
    }

    val eligibleWorkers = remember(allWorkers, activeCompany.id, borrowMode, sourceCompanyFilterId) {
        allWorkers.filter { w ->
            if (w.statusEnum() != WorkerStatus.ACTIVO) return@filter false
            if (borrowMode) {
                w.companyId != activeCompany.id &&
                    (sourceCompanyFilterId == null || w.companyId == sourceCompanyFilterId)
            } else {
                w.companyId == activeCompany.id
            }
        }.sortedBy { it.fullName }
    }

    var search by remember { mutableStateOf("") }
    var showWorkerPickerList by remember { mutableStateOf(true) }
    var selectedWorker by remember(borrowMode, eligibleWorkers) {
        mutableStateOf(eligibleWorkers.firstOrNull { SearchUtils.normalize(it.fullName) !in activeTripsByDriver } ?: eligibleWorkers.firstOrNull())
    }

    val availableDestinations = remember(companies, selectedWorker, borrowMode, activeCompany) {
        if (borrowMode) {
            listOf(activeCompany)
        } else {
            companies.filter { it.id != (selectedWorker?.companyId ?: activeCompany.id) }
        }
    }
    var borrowingCompany by remember(borrowMode, selectedWorker, availableDestinations) {
        mutableStateOf(
            if (borrowMode) activeCompany
            else availableDestinations.firstOrNull()
        )
    }
    var destCompanyMenu by remember { mutableStateOf(false) }

    var durationType by remember { mutableStateOf(WorkerLoanDuration.POR_SERVICIO) }
    var targetClientName by remember { mutableStateOf("") }
    var clientMenuExpanded by remember { mutableStateOf(false) }
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var startDate by remember { mutableStateOf(today) }
    var endDate by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    val filteredWorkers = remember(eligibleWorkers, search, companiesById) {
        eligibleWorkers.filter { w ->
            val compName = companiesById[w.companyId]?.shortName ?: w.companyName
            SearchUtils.matchesNormalized(search, w.fullName, w.role, w.cedula, w.workCenter, compName)
        }
    }
    val selectedWorkerActiveTrip = selectedWorker?.let { activeTripsByDriver[SearchUtils.normalize(it.fullName)] }
    val destClients = remember(allClients, borrowingCompany) {
        allClients.filter { it.companyId == borrowingCompany?.id }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Préstamo de Personal Entre Empresas") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Empresa activa: ${activeCompany.shortName}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = kalpeColors.navy
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = borrowMode,
                        onClick = {
                            borrowMode = true
                            search = ""
                            showWorkerPickerList = true
                        },
                        label = { Text("Pedir prestado a otra empresa") },
                        modifier = Modifier.testTag("loan_mode_borrow_chip")
                    )
                    FilterChip(
                        selected = !borrowMode,
                        onClick = {
                            borrowMode = false
                            sourceCompanyFilterId = null
                            search = ""
                            showWorkerPickerList = true
                        },
                        label = { Text("Ceder de ${activeCompany.shortName}") },
                        modifier = Modifier.testTag("loan_mode_lend_chip")
                    )
                }

                if (borrowMode && siblingCompanies.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = sourceCompanyFilterId == null,
                            onClick = { sourceCompanyFilterId = null },
                            label = { Text("Todas (${siblingCompanies.size})") }
                        )
                        siblingCompanies.forEach { sib ->
                            FilterChip(
                                selected = sourceCompanyFilterId == sib.id,
                                onClick = {
                                    sourceCompanyFilterId = if (sourceCompanyFilterId == sib.id) null else sib.id
                                },
                                label = { Text(sib.shortName) }
                            )
                        }
                    }
                }

                // Inline Searchable Worker Picker (matches Trabajadores search behavior!)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { showWorkerPickerList = !showWorkerPickerList },
                            modifier = Modifier.fillMaxWidth().testTag("loan_worker_picker_button")
                        ) {
                            val hiringName = selectedWorker?.let { companiesById[it.companyId]?.shortName ?: it.companyName } ?: "-"
                            Text(
                                text = selectedWorker?.let { "${it.fullName} • ${it.role} [$hiringName]" }
                                    ?: "Seleccionar Trabajador *",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                        }

                        if (showWorkerPickerList) {
                            OutlinedTextField(
                                value = search,
                                onValueChange = { search = it },
                                label = { Text("Buscar por nombre, cédula, cargo o empresa...") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                trailingIcon = {
                                    if (search.isNotBlank()) {
                                        IconButton(onClick = { search = "" }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Limpiar")
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("loan_worker_search_input")
                            )
                            if (filteredWorkers.isEmpty()) {
                                Text(
                                    text = if (borrowMode) {
                                        "No hay trabajadores activos disponibles en las otras empresas del proyecto."
                                    } else {
                                        "No hay trabajadores activos en ${activeCompany.shortName} que coincidan."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 185.dp)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    filteredWorkers.take(50).forEach { w ->
                                        val cName = companiesById[w.companyId]?.shortName ?: w.companyName.ifBlank { "Grupo" }
                                        val busyInfo = activeTripsByDriver[SearchUtils.normalize(w.fullName)]
                                        val isSel = selectedWorker?.id == w.id
                                        Surface(
                                            onClick = {
                                                selectedWorker = w
                                                showWorkerPickerList = false
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isSel) NavyContainer else MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(
                                                1.dp,
                                                if (isSel) NavyPrimary else MaterialTheme.colorScheme.outlineVariant
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(8.dp)) {
                                                Text(
                                                    text = "${w.fullName} • $cName",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${w.role.ifBlank { "Operario" }} • C.I. ${w.cedula}" +
                                                        if (busyInfo != null) " • EN RUTA ($busyInfo)" else "",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (busyInfo != null) CrimsonDanger else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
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

                if (selectedWorkerActiveTrip != null) {
                    Surface(shape = RoundedCornerShape(8.dp), color = kalpeColors.dangerContainer, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Este trabajador (Chofer) tiene una ruta activa ($selectedWorkerActiveTrip). No puede prestarse a otra empresa hasta completar o cerrar su recorrido.",
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.danger,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                if (!borrowMode) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { destCompanyMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Empresa Receptora: ${borrowingCompany?.shortName ?: "Seleccionar *"}")
                        }
                        DropdownMenu(expanded = destCompanyMenu, onDismissRequest = { destCompanyMenu = false }) {
                            availableDestinations.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text("${c.shortName} (${c.rif})") },
                                    onClick = {
                                        borrowingCompany = c
                                        destCompanyMenu = false
                                    }
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Empresa Receptora: ${activeCompany.shortName}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = kalpeColors.slate
                    )
                }

                Text("Modalidad del préstamo:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    WorkerLoanDuration.entries.forEach { dur ->
                        FilterChip(
                            selected = durationType == dur,
                            onClick = { durationType = dur },
                            label = { Text(dur.label) }
                        )
                    }
                }

                if (destClients.isNotEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { clientMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(targetClientName.ifBlank { "Servicio / Cliente destino (Opcional)" })
                        }
                        DropdownMenu(expanded = clientMenuExpanded, onDismissRequest = { clientMenuExpanded = false }) {
                            destClients.forEach { cl ->
                                DropdownMenuItem(
                                    text = { Text(cl.name) },
                                    onClick = {
                                        targetClientName = cl.name
                                        clientMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = targetClientName,
                    onValueChange = { targetClientName = it },
                    label = { Text("Cliente / Servicio asignado") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = startDate, onValueChange = { startDate = it }, label = { Text("Inicio") }, singleLine = true, modifier = Modifier.weight(1f))
                    if (durationType != WorkerLoanDuration.INDEFINIDO) {
                        OutlinedTextField(value = endDate, onValueChange = { endDate = it }, label = { Text("Fin estimado") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Motivo / Observaciones") }, maxLines = 2, modifier = Modifier.fillMaxWidth())

                Surface(shape = RoundedCornerShape(8.dp), color = kalpeColors.slateContainer.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Su ficha laboral y nómina siguen en ${selectedWorker?.let { companiesById[it.companyId]?.shortName } ?: "su empresa origen"} sin mezclar los inventarios.",
                        style = MaterialTheme.typography.labelSmall,
                        color = kalpeColors.slate,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val w = selectedWorker ?: return@Button
                    val b = borrowingCompany ?: return@Button
                    val hName = companiesById[w.companyId]?.shortName ?: w.companyName.ifBlank { "Grupo" }
                    onSave(w, hName, b, durationType, targetClientName, startDate, endDate, notes)
                },
                enabled = selectedWorker != null &&
                    borrowingCompany != null &&
                    selectedWorker?.companyId != borrowingCompany?.id &&
                    selectedWorkerActiveTrip == null &&
                    companies.size >= 2,
                modifier = Modifier.testTag("save_worker_loan_button")
            ) { Text("Registrar Préstamo") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun InterCompanyStockRequestDialog(
    requestingCompany: Company,
    companies: List<Company>,
    allProducts: List<com.kalpe.app.data.model.Product>,
    onDismiss: () -> Unit,
    onSubmit: (Company, List<ErpLineItem>, String) -> Unit
) {
    val siblingCompanies = remember(companies, requestingCompany.id) {
        companies.filter { it.id != requestingCompany.id }
    }
    var sourceCompany by remember { mutableStateOf(siblingCompanies.firstOrNull()) }
    var sourceMenuExpanded by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    val selectedQtys = remember { mutableStateMapOf<String, String>() }

    val availableProducts = remember(allProducts, sourceCompany, search) {
        val srcId = sourceCompany?.id ?: return@remember emptyList()
        allProducts.filter { p ->
            p.companyId == srcId && p.currentStock > 0.0 &&
                SearchUtils.matchesNormalized(search, p.sku, p.description, p.category, p.specs)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Solicitar Insumos a Empresa del Grupo") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Solicitante: ${requestingCompany.shortName}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = kalpeColors.navy
                )
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { sourceMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Pedir a: ${sourceCompany?.shortName ?: "Sin otra empresa en el proyecto"}")
                    }
                    DropdownMenu(expanded = sourceMenuExpanded, onDismissRequest = { sourceMenuExpanded = false }) {
                        siblingCompanies.forEach { c ->
                            DropdownMenuItem(
                                text = { Text("${c.shortName} (${c.rif})") },
                                onClick = {
                                    sourceCompany = c
                                    selectedQtys.clear()
                                    sourceMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Buscar producto con stock disponible") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (availableProducts.isEmpty()) {
                    Text(
                        text = "No hay productos con stock > 0 en ${sourceCompany?.shortName ?: "la empresa origen"}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    availableProducts.take(25).forEach { prod ->
                        val isSelected = selectedQtys.containsKey(prod.id)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (isSelected) NavyPrimary else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        if (checked) selectedQtys[prod.id] = "1"
                                        else selectedQtys.remove(prod.id)
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(prod.description, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${prod.sku} • Disponible: ${formatQty(prod.currentStock)} ${prod.uom}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (isSelected) {
                                    Spacer(Modifier.width(6.dp))
                                    OutlinedTextField(
                                        value = selectedQtys[prod.id] ?: "1",
                                        onValueChange = { selectedQtys[prod.id] = it },
                                        label = { Text("Cantidad") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.width(84.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Motivo / Urgencia de reposición") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            val builtItems = selectedQtys.mapNotNull { (prodId, rawQty) ->
                val prod = availableProducts.firstOrNull { it.id == prodId } ?: return@mapNotNull null
                val qty = rawQty.replace(',', '.').toDoubleOrNull()?.coerceIn(0.01, prod.currentStock) ?: return@mapNotNull null
                ErpLineItem(
                    productId = prod.id,
                    sku = prod.sku,
                    description = prod.description,
                    uom = prod.uom,
                    quantity = qty,
                    unitCostUsd = prod.averageCostUsd
                )
            }
            Button(
                onClick = {
                    val src = sourceCompany ?: return@Button
                    onSubmit(src, builtItems, notes)
                },
                enabled = sourceCompany != null && builtItems.isNotEmpty(),
                modifier = Modifier.testTag("submit_inter_company_request_button")
            ) { Text("Enviar Solicitud (${builtItems.size})") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
