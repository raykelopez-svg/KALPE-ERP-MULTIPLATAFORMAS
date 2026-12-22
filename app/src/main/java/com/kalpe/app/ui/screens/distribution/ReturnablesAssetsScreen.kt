package com.kalpe.app.ui.screens.distribution

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Inventory
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.distribution.ComodatoAsset
import com.kalpe.app.data.distribution.ComodatoStatus
import com.kalpe.app.ui.theme.kalpeColors
import com.kalpe.app.data.distribution.ContainerMovement
import com.kalpe.app.data.distribution.ContainerMovementType
import com.kalpe.app.data.distribution.ReturnableContainerAccount
import com.kalpe.app.data.distribution.SalesOrder
import com.kalpe.app.data.distribution.SalesOrderStatus
import com.kalpe.app.data.model.ClientInvoice
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.InvoiceStatus
import com.kalpe.app.data.pdf.DistributionPdfGenerator
import com.kalpe.app.ui.components.ErpElevatedCard
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.KpiCard
import com.kalpe.app.ui.components.PdfPreviewDialog
import com.kalpe.app.ui.components.QrScannerDialog
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.ui.theme.kalpeColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ReturnablesTab(val label: String) {
    CONTAINERS("Envases Retornables"),
    COMODATOS("Equipos en Comodato")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReturnablesAssetsScreen(
    company: Company?,
    clients: List<ClientSite>,
    salesOrders: List<SalesOrder>,
    clientInvoices: List<ClientInvoice>,
    returnableAccounts: List<ReturnableContainerAccount>,
    containerMovements: List<ContainerMovement>,
    comodatoAssets: List<ComodatoAsset>,
    isBusy: Boolean,
    isSharedWorkspaceActive: Boolean,
    onRecordContainerMovement: (
        client: ClientSite,
        sku: String,
        name: String,
        type: ContainerMovementType,
        qty: Int,
        depositUsd: Double,
        docRef: String,
        notes: String
    ) -> Unit,
    onSaveComodato: (
        existingId: String?,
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
    ) -> Unit,
    onUploadAuditPhoto: suspend (assetCode: String, uri: Uri) -> Result<String>,
    onScheduleMaintenance: (asset: ComodatoAsset, technicianName: String, scheduledDate: String, notes: String) -> Unit,
    onNotifyMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val cid = company?.id.orEmpty()
    val compClients = remember(clients, cid) { clients.filter { it.companyId == cid } }
    val compAccounts = remember(returnableAccounts, cid) { returnableAccounts.filter { it.companyId == cid } }
    val compMovements = remember(containerMovements, cid) { containerMovements.filter { it.companyId == cid } }
    val compComodatos = remember(comodatoAssets, cid) { comodatoAssets.filter { it.companyId == cid } }
    val currentMonthPrefix = remember { SimpleDateFormat("yyyy-MM", Locale.US).format(Date()) }

    var activeTab by remember { mutableStateOf(ReturnablesTab.CONTAINERS) }
    var searchQuery by remember { mutableStateOf("") }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showComodatoDialog by remember { mutableStateOf(false) }
    var editingComodato by remember { mutableStateOf<ComodatoAsset?>(null) }
    var showQrScanner by remember { mutableStateOf(false) }
    var previewStatementClient by remember { mutableStateOf<ClientSite?>(null) }

    val filteredComodatos = remember(compComodatos, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) compComodatos
        else compComodatos.filter {
            it.assetCode.lowercase(Locale.ROOT).contains(q) ||
                it.assetName.lowercase(Locale.ROOT).contains(q) ||
                it.clientName.lowercase(Locale.ROOT).contains(q)
        }
    }

    val totalContainersOut = compAccounts.sumOf { it.balanceQty.coerceAtLeast(0) }
    val totalGuaranteeUsd = compAccounts.sumOf { it.depositLiabilityUsd() }

    Scaffold(
        floatingActionButton = {
            if (isSharedWorkspaceActive) {
                FloatingActionButton(
                    onClick = {
                        if (activeTab == ReturnablesTab.CONTAINERS) showMoveDialog = true
                        else {
                            editingComodato = null
                            showComodatoDialog = true
                        }
                    },
                    modifier = Modifier.testTag("returnables_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Nuevo registro")
                }
            }
        }
    ) { innerPad ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPad)) {
            ScrollableTabRow(selectedTabIndex = activeTab.ordinal, edgePadding = 12.dp) {
                ReturnablesTab.entries.forEach { tab ->
                    Tab(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        text = { Text(tab.label, maxLines = 1) },
                        modifier = Modifier.testTag("ret_tab_${tab.name.lowercase()}")
                    )
                }
            }

            if (!isSharedWorkspaceActive) {
                ErpEmptyState(
                    icon = Icons.Rounded.SwapHoriz,
                    title = "Espacio Corporativo requerido",
                    subtitle = "Abre un Espacio Corporativo para controlar envases retornables y equipos en comodato."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            KpiCard(
                                title = "Envases en Calle",
                                value = "$totalContainersOut und",
                                subtitle = "Garantía: ${formatUsd(totalGuaranteeUsd)}",
                                icon = Icons.Rounded.Inventory,
                                accentColor = kalpeColors.navy,
                                modifier = Modifier.weight(1f)
                            )
                            KpiCard(
                                title = "Comodatos Activos",
                                value = "${compComodatos.count { it.statusEnum() == ComodatoStatus.INSTALADO }}",
                                subtitle = "${compComodatos.size} equipos totales",
                                icon = Icons.Rounded.Kitchen,
                                accentColor = kalpeColors.success,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    when (activeTab) {
                        ReturnablesTab.CONTAINERS -> {
                            item {
                                Button(
                                    onClick = { showMoveDialog = true },
                                    enabled = !isBusy,
                                    modifier = Modifier.fillMaxWidth().testTag("ret_new_movement_btn")
                                ) {
                                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Registrar Entrega / Retorno / Depósito")
                                }
                            }
                            if (compAccounts.isEmpty()) {
                                item {
                                    ErpEmptyState(
                                        icon = Icons.Rounded.Inventory,
                                        title = "Sin saldos de envases",
                                        subtitle = "Registra entregas de botellones, gaveras o tambores para llevar Kardex entero por cliente."
                                    )
                                }
                            } else {
                                items(compAccounts, key = { it.id }) { acc ->
                                    val cli = compClients.firstOrNull { it.id == acc.clientId }
                                    ErpElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(acc.clientName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                    Text("${acc.containerSku} — ${acc.containerName}", style = MaterialTheme.typography.bodySmall)
                                                }
                                                StatusPill(
                                                    label = "${acc.balanceQty} und",
                                                    containerColor = if (acc.balanceQty > 0) MaterialTheme.colorScheme.tertiaryContainer else kalpeColors.successContainer,
                                                    contentColor = if (acc.balanceQty > 0) MaterialTheme.colorScheme.onTertiaryContainer else kalpeColors.success
                                                )
                                            }
                                            Text("Depósito unit.: ${formatUsd(acc.unitDepositUsd)} • Garantía pendiente: ${formatUsd(acc.depositLiabilityUsd())}", style = MaterialTheme.typography.labelMedium)
                                            if (cli != null) {
                                                OutlinedButton(onClick = { previewStatementClient = cli }) {
                                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Estado de Cuenta PDF")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (compMovements.isNotEmpty()) {
                                item {
                                    Text("Historial Inmutable de Movimientos (${compMovements.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                }
                                items(compMovements.take(20), key = { it.id }) { mov ->
                                    ErpElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("${mov.clientName} • ${mov.containerSku}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                                Text("${mov.typeEnum().label} | Ref: ${mov.documentRef.ifBlank { "-" }}", style = MaterialTheme.typography.labelSmall)
                                            }
                                            Text("${mov.quantity} und", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        ReturnablesTab.COMODATOS -> {
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        label = { Text("Buscar por código o cliente") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { showQrScanner = true }) {
                                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Escanear QR comodato")
                                    }
                                }
                            }
                            item {
                                Button(
                                    onClick = {
                                        editingComodato = null
                                        showComodatoDialog = true
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("comodato_new_btn")
                                ) {
                                    Icon(Icons.Rounded.Kitchen, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Registrar Equipo en Comodato")
                                }
                            }
                            if (filteredComodatos.isEmpty()) {
                                item {
                                    ErpEmptyState(
                                        icon = Icons.Rounded.Kitchen,
                                        title = "Sin equipos en comodato",
                                        subtitle = "Asigna neveras, dispensadores o dosificadores con meta de compra mensual y auditoría."
                                    )
                                }
                            } else {
                                items(filteredComodatos, key = { it.id }) { asset ->
                                    val monthlyOrdersUsd = salesOrders
                                        .filter {
                                            it.companyId == cid && it.clientId == asset.clientId &&
                                                it.deliveryDate.startsWith(currentMonthPrefix) &&
                                                it.statusEnum() != SalesOrderStatus.CANCELADO
                                        }
                                        .sumOf { it.totalUsd }
                                    val monthlyInvoicesUsd = clientInvoices
                                        .filter {
                                            it.companyId == cid &&
                                                it.clientName.equals(asset.clientName, ignoreCase = true) &&
                                                it.issueDate.startsWith(currentMonthPrefix) &&
                                                it.statusEnum() != com.kalpe.app.data.model.ClientInvoiceStatus.ANULADA
                                        }
                                        .sumOf { it.totalUsd }
                                    val actualPurchaseUsd = maxOf(monthlyOrdersUsd, monthlyInvoicesUsd)
                                    val progress = if (asset.minMonthlyPurchaseUsd > 0.0) {
                                        (actualPurchaseUsd / asset.minMonthlyPurchaseUsd).toFloat().coerceIn(0f, 1f)
                                    } else 1f
                                    val underGoal = asset.minMonthlyPurchaseUsd > 0.0 && actualPurchaseUsd < asset.minMonthlyPurchaseUsd

                                    ErpElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("${asset.assetCode} — ${asset.assetName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                    Text("Cliente: ${asset.clientName} • Serial: ${asset.serialNumber.ifBlank { "-" }}", style = MaterialTheme.typography.bodySmall)
                                                }
                                                StatusPill(
                                                    label = asset.statusEnum().label,
                                                    containerColor = if (underGoal) MaterialTheme.colorScheme.errorContainer else kalpeColors.successContainer,
                                                    contentColor = if (underGoal) MaterialTheme.colorScheme.error else kalpeColors.success
                                                )
                                            }
                                            if (asset.minMonthlyPurchaseUsd > 0.0) {
                                                Text(
                                                    "Consumo Mes ($currentMonthPrefix): ${formatUsd(actualPurchaseUsd)} / Meta: ${formatUsd(asset.minMonthlyPurchaseUsd)}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (underGoal) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                                )
                                                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                                            }
                                            if (asset.photoAuditUrl.isNotBlank()) {
                                                Text("Auditoría fotográfica adjunta (${asset.lastAuditDate.ifBlank { "vigente" }})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                            }
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                OutlinedButton(onClick = {
                                                    editingComodato = asset
                                                    showComodatoDialog = true
                                                }) {
                                                    Text("Editar / Auditar")
                                                }
                                                FilledTonalButton(
                                                    onClick = {
                                                        onScheduleMaintenance(
                                                            asset,
                                                            "Técnico de Campo",
                                                            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
                                                            "Visita preventiva comodato ${asset.assetCode}"
                                                        )
                                                    },
                                                    enabled = !isBusy
                                                ) {
                                                    Icon(Icons.Rounded.Build, contentDescription = null)
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Programar Mantenimiento")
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
    }

    if (showMoveDialog) {
        RecordContainerMovementDialog(
            clients = compClients,
            onDismiss = { showMoveDialog = false },
            onSubmit = { cli, sku, name, type, qty, dep, ref, notes ->
                onRecordContainerMovement(cli, sku, name, type, qty, dep, ref, notes)
                showMoveDialog = false
            }
        )
    }

    if (showComodatoDialog) {
        ComodatoAssetDialog(
            initial = editingComodato,
            clients = compClients,
            onUploadAuditPhoto = onUploadAuditPhoto,
            onDismiss = {
                showComodatoDialog = false
                editingComodato = null
            },
            onSave = { code, name, serial, cli, instDate, minUsd, status, auditDate, photoUrl, notes ->
                onSaveComodato(editingComodato?.id, code, name, serial, cli, instDate, minUsd, status, auditDate, photoUrl, notes)
                showComodatoDialog = false
                editingComodato = null
            }
        )
    }

    if (showQrScanner) {
        QrScannerDialog(
            title = "Escanear QR Comodato",
            subtitle = "Escanea la etiqueta del equipo o cliente.",
            onCodeScanned = { raw ->
                searchQuery = raw.trim().substringAfterLast("|").ifBlank { raw.trim() }
                showQrScanner = false
            },
            onDismiss = { showQrScanner = false }
        )
    }

    val pdfCli = previewStatementClient
    if (pdfCli != null && company != null) {
        PdfPreviewDialog(
            documentTitle = "Estado de Envases — ${pdfCli.name}",
            fileName = "ENVASES_${pdfCli.name.take(18).replace(" ", "_")}.pdf",
            buildPdf = {
                DistributionPdfGenerator.buildReturnablesStatementPdf(
                    company = company,
                    client = pdfCli,
                    accounts = compAccounts.filter { it.clientId == pdfCli.id },
                    movements = compMovements.filter { it.clientId == pdfCli.id },
                    comodatos = compComodatos.filter { it.clientId == pdfCli.id },
                    context = context
                )
            },
            onNotify = onNotifyMessage,
            onDismiss = { previewStatementClient = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecordContainerMovementDialog(
    clients: List<ClientSite>,
    onDismiss: () -> Unit,
    onSubmit: (ClientSite, String, String, ContainerMovementType, Int, Double, String, String) -> Unit
) {
    var selectedClient by remember { mutableStateOf(clients.firstOrNull()) }
    var sku by remember { mutableStateOf("ENV-GAV24") }
    var name by remember { mutableStateOf("Gavera / Botellón Retornable") }
    var moveType by remember { mutableStateOf(ContainerMovementType.ENTREGA_LLENO) }
    var qtyText by remember { mutableStateOf("10") }
    var depositText by remember { mutableStateOf("5.00") }
    var docRef by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Movimiento de Envases Retornables") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Cliente", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    clients.take(8).forEach { c ->
                        FilterChip(selected = selectedClient?.id == c.id, onClick = { selectedClient = c }, label = { Text(c.name.take(18)) })
                    }
                }
                Text("Tipo de Movimiento", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ContainerMovementType.entries.forEach { t ->
                        FilterChip(selected = moveType == t, onClick = { moveType = t }, label = { Text(t.label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("SKU Envase *") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = qtyText, onValueChange = { qtyText = it }, label = { Text("Cant. (Entero) *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(0.8f))
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Descripción Envase *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = depositText, onValueChange = { depositText = it }, label = { Text("Depósito Unit. $") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = docRef, onValueChange = { docRef = it }, label = { Text("Ref. Documento") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Observaciones") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cli = selectedClient ?: return@Button
                    val qty = qtyText.toIntOrNull()?.coerceAtLeast(1) ?: return@Button
                    onSubmit(cli, sku, name, moveType, qty, depositText.toDoubleOrNull() ?: 0.0, docRef, notes)
                },
                enabled = selectedClient != null && sku.isNotBlank() && (qtyText.toIntOrNull() ?: 0) > 0,
                modifier = Modifier.testTag("ret_move_confirm_btn")
            ) {
                Text("Registrar Movimiento")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComodatoAssetDialog(
    initial: ComodatoAsset?,
    clients: List<ClientSite>,
    onUploadAuditPhoto: suspend (assetCode: String, uri: Uri) -> Result<String>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, ClientSite, String, Double, ComodatoStatus, String, String, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var code by remember { mutableStateOf(initial?.assetCode ?: "COM-${today.take(4)}-001") }
    var name by remember { mutableStateOf(initial?.assetName ?: "Nevera Exhibidora 2 Puertas") }
    var serial by remember { mutableStateOf(initial?.serialNumber ?: "") }
    var selectedClient by remember { mutableStateOf(clients.firstOrNull { it.id == initial?.clientId } ?: clients.firstOrNull()) }
    var installedDate by remember { mutableStateOf(initial?.installedDate?.ifBlank { today } ?: today) }
    var minUsdText by remember { mutableStateOf((initial?.minMonthlyPurchaseUsd ?: 500.0).toString()) }
    var status by remember { mutableStateOf(initial?.statusEnum() ?: ComodatoStatus.INSTALADO) }
    var auditDate by remember { mutableStateOf(initial?.lastAuditDate ?: today) }
    var photoUrl by remember { mutableStateOf(initial?.photoAuditUrl ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var uploading by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                uploading = true
                onUploadAuditPhoto(code, uri).onSuccess { url -> photoUrl = url }
                uploading = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nuevo Equipo en Comodato" else "Editar Comodato ${initial.assetCode}") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Código *") }, singleLine = true, modifier = Modifier.weight(0.9f))
                    OutlinedTextField(value = serial, onValueChange = { serial = it }, label = { Text("Serial") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Descripción del Equipo *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Cliente Asignado", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    clients.take(8).forEach { c ->
                        FilterChip(selected = selectedClient?.id == c.id, onClick = { selectedClient = c }, label = { Text(c.name.take(18)) })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ComodatoStatus.entries.forEach { st ->
                        FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = minUsdText, onValueChange = { minUsdText = it }, label = { Text("Meta Compra/Mes $") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = installedDate, onValueChange = { installedDate = it }, label = { Text("Instalación") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedButton(
                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = !uploading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (uploading) "Subiendo evidencia..." else if (photoUrl.isBlank()) "Adjuntar Foto de Auditoría" else "Foto Auditada Cargada ✓")
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notas") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cli = selectedClient ?: return@Button
                    onSave(code, name, serial, cli, installedDate, minUsdText.toDoubleOrNull() ?: 0.0, status, auditDate, photoUrl, notes)
                },
                enabled = selectedClient != null && code.isNotBlank() && name.trim().length >= 2 && !uploading,
                modifier = Modifier.testTag("comodato_save_btn")
            ) {
                Text("Guardar Comodato")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
