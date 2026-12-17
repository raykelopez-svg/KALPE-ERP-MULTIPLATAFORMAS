package com.example.ui.screens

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
import com.example.data.model.Company
import com.example.data.model.DeliveryNote
import com.example.data.model.DeliveryNoteScope
import com.example.data.model.DeliveryNoteType
import com.example.data.model.ErpLineItem
import com.example.data.model.InterCompanyRequestStatus
import com.example.data.model.InterCompanyStockRequest
import com.example.data.model.ServiceModality
import com.example.data.model.Worker
import com.example.data.model.WorkerLoan
import com.example.data.model.WorkerLoanDuration
import com.example.data.model.WorkerLoanStatus
import com.example.data.model.WorkerStatus
import com.example.data.pdf.ErpPdfGenerator
import com.example.ui.components.ErpEmptyState
import com.example.ui.components.KpiCard
import com.example.ui.components.PdfPreviewDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.formatQty
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.viewmodel.ErpWorkspaceSnapshot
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
    var rejectingRequest by remember { mutableStateOf<InterCompanyStockRequest?>(null) }
    var pdfPreviewPayload by remember { mutableStateOf<Pair<String, ByteArray>?>(null) }

    var loanFilter by remember { mutableStateOf("TODOS") }
    var stockFilter by remember { mutableStateOf("TODOS") }

    val activeLoans = snapshot.workerLoans.count { it.isCurrentlyActive() }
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
                    modifier = Modifier.testTag("group_loans_add_fab")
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
                        accentColor = NavyPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Pedidos Stock Grupo",
                        value = pendingStockReqs.toString(),
                        subtitle = "${snapshot.interCompanyRequests.size} solicitudes totales",
                        icon = Icons.Rounded.SwapHoriz,
                        accentColor = CyanSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            PrimaryTabRow(selectedTabIndex = selectedTab) {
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
                val filteredLoans = remember(snapshot.workerLoans, loanFilter, company?.id) {
                    snapshot.workerLoans.filter { loan ->
                        when (loanFilter) {
                            "RECIBIDOS" -> loan.borrowingCompanyId == company?.id
                            "PRESTADOS" -> loan.hiringCompanyId == company?.id
                            "ACTIVOS" -> loan.isCurrentlyActive()
                            else -> true
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("TODOS" to "Todos", "ACTIVOS" to "Activos", "RECIBIDOS" to "Recibidos aquí", "PRESTADOS" to "Prestados desde aquí").forEach { (key, lbl) ->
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
                                subtitle = "Comparte choferes, líderes, backup u operarios entre empresas del grupo conservando la nómina en su empresa contratante."
                            )
                        }
                    } else {
                        items(filteredLoans, key = { it.id }) { loan ->
                            WorkerLoanCard(
                                loan = loan,
                                activeCompanyId = company?.id.orEmpty(),
                                onFinish = { onFinishWorkerLoan(loan.id) },
                                onDelete = { onDeleteWorkerLoan(loan.id) }
                            )
                        }
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            } else {
                val filteredReqs = remember(snapshot.interCompanyRequests, stockFilter, company?.id) {
                    snapshot.interCompanyRequests.filter { req ->
                        when (stockFilter) {
                            "POR_APROBAR" -> req.sourceCompanyId == company?.id && req.statusEnum() == InterCompanyRequestStatus.PENDIENTE
                            "MIS_PEDIDOS" -> req.requestingCompanyId == company?.id
                            else -> true
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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
    onFinish: () -> Unit,
    onDelete: () -> Unit
) {
    val active = loan.isCurrentlyActive()
    val isReceivedHere = loan.borrowingCompanyId == activeCompanyId
    ElevatedCard(modifier = Modifier.fillMaxWidth().testTag("worker_loan_card_${loan.id}")) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatusPill(
                            label = if (isReceivedHere) "Recibido en préstamo" else "Cedido en préstamo",
                            containerColor = if (isReceivedHere) CyanContainer else AmberContainer,
                            contentColor = if (isReceivedHere) CyanSecondary else AmberTertiary
                        )
                        StatusPill(
                            label = loan.durationEnum().label,
                            containerColor = NavyContainer,
                            contentColor = NavyPrimary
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
                    label = loan.statusEnum().label,
                    containerColor = if (active) EmeraldContainer else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (active) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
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
                        color = NavyPrimary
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
                    if (loan.notes.isNotBlank()) {
                        Text("Obs: ${loan.notes}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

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
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar préstamo", tint = CrimsonDanger)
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
        InterCompanyRequestStatus.PENDIENTE -> AmberContainer to AmberTertiary
        InterCompanyRequestStatus.APROBADA, InterCompanyRequestStatus.DESPACHADA -> EmeraldContainer to EmeraldSuccess
        InterCompanyRequestStatus.RECHAZADA -> CrimsonContainer to CrimsonDanger
    }
    val items = remember(req.items) { req.parsedItems() }

    ElevatedCard(modifier = Modifier.fillMaxWidth().testTag("inter_company_req_card_${req.id}")) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatusPill(label = req.requestCode, containerColor = NavyContainer, contentColor = NavyPrimary)
                        if (req.linkedDeliveryNoteCode.isNotBlank()) {
                            StatusPill(label = req.linkedDeliveryNoteCode, containerColor = CyanContainer, contentColor = CyanSecondary)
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
    allClients: List<com.example.data.model.ClientSite>,
    onDismiss: () -> Unit,
    onSave: (Worker, String, Company, WorkerLoanDuration, String, String, String, String) -> Unit
) {
    val activeWorkers = remember(allWorkers) { allWorkers.filter { it.statusEnum() == WorkerStatus.ACTIVO } }
    val companiesById = remember(companies) { companies.associateBy { it.id } }
    var search by remember { mutableStateOf("") }
    var workerMenuExpanded by remember { mutableStateOf(false) }
    var selectedWorker by remember { mutableStateOf(activeWorkers.firstOrNull()) }

    val availableDestinations = remember(companies, selectedWorker) {
        companies.filter { it.id != selectedWorker?.companyId }
    }
    var borrowingCompany by remember(selectedWorker, availableDestinations) {
        mutableStateOf(availableDestinations.firstOrNull { it.id == activeCompany.id } ?: availableDestinations.firstOrNull())
    }
    var destCompanyMenu by remember { mutableStateOf(false) }

    var durationType by remember { mutableStateOf(WorkerLoanDuration.POR_SERVICIO) }
    var targetClientName by remember { mutableStateOf("") }
    var clientMenuExpanded by remember { mutableStateOf(false) }
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var startDate by remember { mutableStateOf(today) }
    var endDate by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    val filteredWorkers = remember(activeWorkers, search) {
        val q = search.trim()
        if (q.isBlank()) activeWorkers else activeWorkers.filter {
            it.fullName.contains(q, true) || it.role.contains(q, true) || it.cedula.contains(q, true)
        }
    }
    val destClients = remember(allClients, borrowingCompany) {
        allClients.filter { it.companyId == borrowingCompany?.id }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Prestar Personal Entre Empresas") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Buscar trabajador (Chofer, Líder, Backup...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Box(modifier = Modifier.fillMaxWidth()) {
                    val hiringName = selectedWorker?.let { companiesById[it.companyId]?.shortName ?: "Grupo" } ?: "-"
                    OutlinedButton(onClick = { workerMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(selectedWorker?.let { "${it.fullName} • ${it.role} [$hiringName]" } ?: "Seleccionar Trabajador *")
                    }
                    DropdownMenu(expanded = workerMenuExpanded, onDismissRequest = { workerMenuExpanded = false }) {
                        filteredWorkers.take(35).forEach { w ->
                            val cName = companiesById[w.companyId]?.shortName ?: "Grupo"
                            DropdownMenuItem(
                                text = { Text("${w.fullName} • ${w.role} [$cName]") },
                                onClick = {
                                    selectedWorker = w
                                    workerMenuExpanded = false
                                }
                            )
                        }
                    }
                }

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

                Surface(shape = RoundedCornerShape(8.dp), color = CyanContainer.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Su ficha laboral y nómina siguen en ${selectedWorker?.let { companiesById[it.companyId]?.shortName } ?: "su empresa origen"}.",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanSecondary,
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
                    val hName = companiesById[w.companyId]?.shortName ?: "Grupo"
                    onSave(w, hName, b, durationType, targetClientName, startDate, endDate, notes)
                },
                enabled = selectedWorker != null && borrowingCompany != null && companies.size >= 2,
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
    allProducts: List<com.example.data.model.Product>,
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
        val q = search.trim()
        allProducts.filter { p ->
            p.companyId == srcId && p.currentStock > 0.0 && (
                q.isBlank() || p.sku.contains(q, true) || p.description.contains(q, true)
                )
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
                    color = NavyPrimary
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
                                    Text("${prod.sku} • Disp: ${formatQty(prod.currentStock)} ${prod.uom}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (isSelected) {
                                    Spacer(Modifier.width(6.dp))
                                    OutlinedTextField(
                                        value = selectedQtys[prod.id] ?: "1",
                                        onValueChange = { selectedQtys[prod.id] = it },
                                        label = { Text("Cant.") },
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
