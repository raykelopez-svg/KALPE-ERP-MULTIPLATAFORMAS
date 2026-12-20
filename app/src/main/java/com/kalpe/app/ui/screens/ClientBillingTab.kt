package com.kalpe.app.ui.screens

import com.kalpe.app.ui.theme.kalpeColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.ClientInvoice
import com.kalpe.app.data.model.ClientInvoiceStatus
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.PaymentInstrument
import com.kalpe.app.data.model.SalesOpportunity
import com.kalpe.app.data.model.SalesStage
import com.kalpe.app.data.network.BcvRateService
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.KpiCard
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatBs
import com.kalpe.app.ui.components.formatQty
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.ui.theme.AmberContainer
import com.kalpe.app.ui.theme.AmberTertiary
import com.kalpe.app.ui.theme.CrimsonContainer
import com.kalpe.app.ui.theme.CrimsonDanger
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.ui.theme.NavyPrimary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClientBillingTabContent(
    clientInvoices: List<ClientInvoice>,
    salesOpportunities: List<SalesOpportunity>,
    bcvRate: Double,
    onBillWonOpportunity: (SalesOpportunity) -> Unit,
    onCreateStandalone: () -> Unit,
    onCollect: (ClientInvoice) -> Unit,
    onPreviewPdf: (ClientInvoice) -> Unit,
    onVoid: (ClientInvoice) -> Unit,
    onDelete: (ClientInvoice) -> Unit
) {
    var statusFilter by remember { mutableStateOf<ClientInvoiceStatus?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val activeInvoices = remember(clientInvoices) {
        clientInvoices.filter { it.statusEnum() != ClientInvoiceStatus.ANULADA }
    }
    val totalBilledUsd = activeInvoices.sumOf { it.totalUsd }
    val pendingReceivableUsd = activeInvoices.sumOf { it.remainingUsd() }
    val totalCollectedUsd = activeInvoices.sumOf { it.collectedUsd }

    val pendingWonSales = remember(salesOpportunities, clientInvoices, searchQuery) {
        val billedOppIds = clientInvoices
            .filter { it.statusEnum() != ClientInvoiceStatus.ANULADA && it.salesOpportunityId.isNotBlank() }
            .map { it.salesOpportunityId }
            .toSet()
        salesOpportunities.filter { opp ->
            opp.stageEnum() == SalesStage.GANADO && opp.id !in billedOppIds &&
                SearchUtils.matchesNormalized(searchQuery, opp.proposalCode, opp.clientName, opp.scopeDescription)
        }
    }

    val filtered = remember(clientInvoices, statusFilter, searchQuery) {
        clientInvoices.filter { inv ->
            (statusFilter == null || inv.statusEnum() == statusFilter) &&
                SearchUtils.matchesNormalized(searchQuery, inv.invoiceNumber, inv.controlNumber, inv.clientName, inv.clientRif, inv.salesProposalCode, inv.notes)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar factura, cliente, RIF o propuesta...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("client_billing_search_input")
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiCard(
                    title = "Total Facturado",
                    value = formatUsd(totalBilledUsd),
                    subtitle = "Cobrado: ${formatUsd(totalCollectedUsd)}",
                    icon = Icons.Rounded.TrendingUp,
                    accentColor = kalpeColors.navy,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    title = "Cuentas por Cobrar",
                    value = formatUsd(pendingReceivableUsd),
                    subtitle = formatBs(pendingReceivableUsd, bcvRate),
                    icon = Icons.Rounded.AccountBalanceWallet,
                    accentColor = if (pendingReceivableUsd > 0.0) kalpeColors.warning else kalpeColors.success,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (pendingWonSales.isNotEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = kalpeColors.successContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Ventas Aprobadas / Ganadas por Facturar (${pendingWonSales.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = kalpeColors.navy
                        )
                        pendingWonSales.forEach { opp ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${opp.proposalCode} • ${opp.clientName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${opp.typeEnum().label} • ${formatUsd(opp.estimatedAmountUsd)} (${formatBs(opp.estimatedAmountUsd, bcvRate)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { onBillWonOpportunity(opp) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("bill_won_sale_${opp.id}")
                                ) {
                                    Text("Facturar", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text("Todas (${clientInvoices.size})") }
                    )
                    ClientInvoiceStatus.entries.forEach { st ->
                        FilterChip(
                            selected = statusFilter == st,
                            onClick = { statusFilter = st },
                            label = { Text(st.label) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = onCreateStandalone,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("create_standalone_client_invoice_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Directa")
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                ErpEmptyState(
                    icon = Icons.Rounded.ReceiptLong,
                    title = "Sin facturas emitidas a clientes",
                    subtitle = "Emite facturas desde una propuesta ganada de Ventas o directamente desde Administración usando el botón +."
                )
            }
        } else {
            items(filtered, key = { it.id }) { inv ->
                ClientInvoiceCard(
                    invoice = inv,
                    bcvRate = bcvRate,
                    onCollect = { onCollect(inv) },
                    onPreviewPdf = { onPreviewPdf(inv) },
                    onVoid = { onVoid(inv) },
                    onDelete = { onDelete(inv) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClientInvoiceCard(
    invoice: ClientInvoice,
    bcvRate: Double,
    onCollect: () -> Unit,
    onPreviewPdf: () -> Unit,
    onVoid: () -> Unit,
    onDelete: () -> Unit
) {
    val status = invoice.statusEnum()
    val (bg, fg) = when (status) {
        ClientInvoiceStatus.EMITIDA -> kalpeColors.warningContainer to kalpeColors.warning
        ClientInvoiceStatus.ABONADA -> kalpeColors.slateContainer to kalpeColors.slate
        ClientInvoiceStatus.COBRADA -> kalpeColors.successContainer to kalpeColors.success
        ClientInvoiceStatus.ANULADA -> kalpeColors.dangerContainer to kalpeColors.danger
    }
    val progress = if (invoice.totalUsd > 0.0) {
        (invoice.collectedUsd / invoice.totalUsd).toFloat().coerceIn(0f, 1f)
    } else 1f
    val effRate = invoice.bcvRate.takeIf { it > 0.0 } ?: bcvRate

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${invoice.invoiceNumber} • ${invoice.clientName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Control ${invoice.controlNumber} • RIF ${invoice.clientRif.ifBlank { "-" }} • Vence ${invoice.dueDate}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(status.label, bg, fg)
            }

            if (invoice.salesProposalCode.isNotBlank()) {
                StatusPill("Origen Ventas: ${invoice.salesProposalCode}", EmeraldContainer, EmeraldSuccess)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Subtotal + IVA (${invoice.ivaPercent}%)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${formatUsd(invoice.subtotalUsd)} + ${formatUsd(invoice.ivaUsd)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Total Factura", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatUsd(invoice.totalUsd), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = kalpeColors.navy)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Saldo por Cobrar", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        formatUsd(invoice.remainingUsd()),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (invoice.remainingUsd() > 0.01 && status != ClientInvoiceStatus.ANULADA) CrimsonDanger else EmeraldSuccess
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = if (status == ClientInvoiceStatus.COBRADA) kalpeColors.success else kalpeColors.slate
            )
            Text(
                text = "Cobrado: ${formatUsd(invoice.collectedUsd)} • Equiv. Total: ${formatBs(invoice.totalUsd, effRate)}" +
                    if (invoice.paymentRef.isNotBlank()) " • Ref: ${invoice.paymentRef}" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider()
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onPreviewPdf,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("client_invoice_pdf_${invoice.id}")
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Vista Previa PDF")
                }
                if (status != ClientInvoiceStatus.COBRADA && status != ClientInvoiceStatus.ANULADA) {
                    Button(
                        onClick = onCollect,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("collect_client_invoice_${invoice.id}")
                    ) {
                        Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cobrar / Abonar")
                    }
                    IconButton(onClick = onVoid) {
                        Icon(Icons.Rounded.Block, contentDescription = "Anular factura", tint = kalpeColors.danger)
                    }
                }
                if (status == ClientInvoiceStatus.EMITIDA && invoice.collectedUsd == 0.0) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar factura", tint = kalpeColors.danger)
                    }
                }
            }
        }
    }
}

@Composable
fun ClientInvoiceCreateDialog(
    company: Company,
    wonOpportunities: List<SalesOpportunity>,
    initialOpportunity: SalesOpportunity?,
    clients: List<ClientSite>,
    bcvRate: Double,
    onDismiss: () -> Unit,
    onCreate: (
        salesOpportunityId: String,
        salesProposalCode: String,
        clientName: String,
        clientRif: String,
        issueDate: String,
        dueDate: String,
        items: List<ErpLineItem>,
        subtotalOverrideUsd: Double?,
        applyIva: Boolean,
        notes: String
    ) -> Unit
) {
    val today = remember { BcvRateService.todayIso() }
    val plus15 = remember {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, 15) }
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    var selectedOpp by remember { mutableStateOf(initialOpportunity) }
    var oppMenuOpen by remember { mutableStateOf(false) }
    var oppSearch by remember { mutableStateOf("") }
    var clientMenuOpen by remember { mutableStateOf(false) }
    var clientSearch by remember { mutableStateOf("") }
    val filteredOpps = remember(wonOpportunities, oppSearch) {
        wonOpportunities.filter { SearchUtils.matchesNormalized(oppSearch, it.proposalCode, it.clientName, it.scopeDescription) }
    }
    val filteredClients = remember(clients, clientSearch) {
        clients.filter { SearchUtils.matchesNormalized(clientSearch, it.name, it.address, it.assignedLeaderName) }
    }

    var clientName by remember { mutableStateOf(initialOpportunity?.clientName.orEmpty()) }
    var clientRif by remember { mutableStateOf("") }
    var issueDate by remember { mutableStateOf(today) }
    var dueDate by remember { mutableStateOf(plus15) }
    var applyIva by remember { mutableStateOf(true) }
    var notes by remember { mutableStateOf(initialOpportunity?.notes.orEmpty()) }

    val lineItems = remember {
        mutableStateListOf<ErpLineItem>().apply {
            if (initialOpportunity != null) {
                addAll(initialOpportunity.parsedItems())
            }
        }
    }
    var subtotalOverrideText by remember {
        mutableStateOf(
            if (initialOpportunity != null && initialOpportunity.parsedItems().isEmpty() && initialOpportunity.estimatedAmountUsd > 0.0) {
                initialOpportunity.estimatedAmountUsd.toString()
            } else ""
        )
    }
    var newLineDesc by remember { mutableStateOf("") }
    var newLineQty by remember { mutableStateOf("1") }
    var newLinePrice by remember { mutableStateOf("") }

    val itemsSubtotal = lineItems.sumOf { it.lineTotalWithDepreciationUsd() }
    val effectiveSubtotal = subtotalOverrideText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 } ?: itemsSubtotal
    val ivaUsd = if (applyIva) effectiveSubtotal * 0.16 else 0.0
    val totalUsd = effectiveSubtotal + ivaUsd

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Emitir Factura a Cliente (${company.shortName})") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (wonOpportunities.isNotEmpty()) {
                    OutlinedButton(onClick = { oppMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = selectedOpp?.let { "Desde Venta: ${it.proposalCode} (${it.clientName})" }
                                ?: "Facturación Directa (o elegir Venta Ganada)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    DropdownMenu(expanded = oppMenuOpen, onDismissRequest = { oppMenuOpen = false }) {
                        OutlinedTextField(
                            value = oppSearch,
                            onValueChange = { oppSearch = it },
                            placeholder = { Text("Buscar propuesta ganada...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        DropdownMenuItem(
                            text = { Text("Facturación Directa (Independiente de Ventas)") },
                            onClick = {
                                selectedOpp = null
                                lineItems.clear()
                                oppMenuOpen = false
                            }
                        )
                        filteredOpps.take(40).forEach { opp ->
                            DropdownMenuItem(
                                text = { Text("${opp.proposalCode} • ${opp.clientName} (${formatUsd(opp.estimatedAmountUsd)})") },
                                onClick = {
                                    selectedOpp = opp
                                    clientName = opp.clientName
                                    if (notes.isBlank()) notes = opp.notes
                                    lineItems.clear()
                                    val parsed = opp.parsedItems()
                                    lineItems.addAll(parsed)
                                    subtotalOverrideText = if (parsed.isEmpty() && opp.estimatedAmountUsd > 0.0) {
                                        opp.estimatedAmountUsd.toString()
                                    } else ""
                                    oppMenuOpen = false
                                }
                            )
                        }
                    }
                }

                if (clients.isNotEmpty()) {
                    OutlinedButton(onClick = { clientMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Elegir Cliente de Catálogo (${clients.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(expanded = clientMenuOpen, onDismissRequest = { clientMenuOpen = false }) {
                        OutlinedTextField(
                            value = clientSearch,
                            onValueChange = { clientSearch = it },
                            placeholder = { Text("Buscar cliente...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        filteredClients.take(40).forEach { c ->
                            DropdownMenuItem(
                                text = { Text(c.name) },
                                onClick = {
                                    clientName = c.name
                                    clientMenuOpen = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = clientName,
                    onValueChange = { clientName = it },
                    label = { Text("Razón Social / Cliente *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("client_invoice_name_input")
                )
                OutlinedTextField(
                    value = clientRif,
                    onValueChange = { clientRif = it },
                    label = { Text("RIF / Cédula del Cliente") },
                    placeholder = { Text("J-00000000-0") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = issueDate,
                        onValueChange = { issueDate = it },
                        label = { Text("Emisión") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dueDate,
                        onValueChange = { dueDate = it },
                        label = { Text("Vencimiento") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider()
                Text("Conceptos / Líneas de Factura (${lineItems.size}):", style = MaterialTheme.typography.labelLarge)
                lineItems.forEachIndexed { idx, item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.description.ifBlank { item.sku }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text(
                                "${formatQty(item.quantity)} ${item.uom} x ${formatUsd(item.unitCostUsd)}" +
                                    if (item.rentalDepreciationUsd > 0.0) " + Depreciación ${formatUsd(item.rentalDepreciationUsd)}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(formatUsd(item.lineTotalWithDepreciationUsd()), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { lineItems.removeAt(idx) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Quitar concepto", tint = kalpeColors.danger)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newLineDesc,
                        onValueChange = { newLineDesc = it },
                        label = { Text("Concepto") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                    OutlinedTextField(
                        value = newLineQty,
                        onValueChange = { newLineQty = it },
                        label = { Text("Cantidad") },
                        singleLine = true,
                        modifier = Modifier.weight(0.6f)
                    )
                    OutlinedTextField(
                        value = newLinePrice,
                        onValueChange = { newLinePrice = it },
                        label = { Text("USD") },
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                    FilledTonalButton(
                        onClick = {
                            val d = newLineDesc.trim()
                            val q = newLineQty.replace(',', '.').toDoubleOrNull() ?: 1.0
                            val p = newLinePrice.replace(',', '.').toDoubleOrNull() ?: 0.0
                            if (d.length >= 2 && q > 0.0 && p > 0.0) {
                                lineItems.add(
                                    ErpLineItem(
                                        sku = "SRV-${lineItems.size + 1}",
                                        description = d,
                                        uom = "SRV",
                                        quantity = q,
                                        unitCostUsd = p
                                    )
                                )
                                newLineDesc = ""
                                newLineQty = "1"
                                newLinePrice = ""
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                    ) { Text("+") }
                }

                OutlinedTextField(
                    value = subtotalOverrideText,
                    onValueChange = { subtotalOverrideText = it },
                    label = { Text("Monto Subtotal directo USD (opcional si no hay líneas)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("client_invoice_subtotal_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Aplicar IVA 16%", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Switch(checked = applyIva, onCheckedChange = { applyIva = it })
                }

                Surface(
                    color = kalpeColors.slateContainer.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Base: ${formatUsd(effectiveSubtotal)} • IVA: ${formatUsd(ivaUsd)}", style = MaterialTheme.typography.labelSmall)
                        Text(
                            "Total a Facturar: ${formatUsd(totalUsd)} (${formatBs(totalUsd, bcvRate)})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = kalpeColors.navy
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones / Condiciones de crédito") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val subOv = subtotalOverrideText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
            Button(
                onClick = {
                    onCreate(
                        selectedOpp?.id.orEmpty(),
                        selectedOpp?.proposalCode.orEmpty(),
                        clientName,
                        clientRif,
                        issueDate,
                        dueDate,
                        lineItems.toList(),
                        subOv,
                        applyIva,
                        notes
                    )
                },
                enabled = clientName.trim().length >= 2 && totalUsd > 0.0,
                modifier = Modifier.testTag("confirm_create_client_invoice_button")
            ) {
                Text("Emitir Factura")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClientInvoiceCollectionDialog(
    invoice: ClientInvoice,
    bcvRate: Double,
    onDismiss: () -> Unit,
    onConfirm: (
        amountUsd: Double,
        paymentMethod: PaymentInstrument,
        paymentRef: String,
        notes: String
    ) -> Unit
) {
    var amountText by remember(invoice.id) { mutableStateOf(String.format(Locale.US, "%.2f", invoice.remainingUsd())) }
    var method by remember { mutableStateOf(PaymentInstrument.TRANSFERENCIA) }
    var paymentRef by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    val parsedAmount = amountText.replace(',', '.').toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cobrar Factura ${invoice.invoiceNumber}") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "${invoice.clientName} • Saldo: ${formatUsd(invoice.remainingUsd())} (${formatBs(invoice.remainingUsd(), bcvRate)})",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Monto recibido USD *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("client_invoice_collect_amount")
                )
                Text("Instrumento de cobro:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaymentInstrument.entries.forEach { pm ->
                        FilterChip(
                            selected = method == pm,
                            onClick = { method = pm },
                            label = { Text(pm.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = paymentRef,
                    onValueChange = { paymentRef = it },
                    label = { Text("Referencia / N° Transferencia *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones del cobro") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(parsedAmount, method, paymentRef, notes) },
                enabled = parsedAmount > 0.0 && paymentRef.trim().length >= 2,
                modifier = Modifier.testTag("confirm_collect_client_invoice_button")
            ) {
                Text("Registrar Cobro (+Ingreso)")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
