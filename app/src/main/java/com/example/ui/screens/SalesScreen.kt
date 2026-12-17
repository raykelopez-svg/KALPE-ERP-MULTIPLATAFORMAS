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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.ShoppingCartCheckout
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Share
import com.example.data.exporter.ExportFormat
import com.example.data.exporter.UniversalExporter
import com.example.data.model.Company
import com.example.data.model.ErpLineItem
import com.example.data.model.NoteTemplateType
import com.example.data.model.PdfTextOverrides
import com.example.data.model.Product
import com.example.data.model.ProductRubro
import com.example.data.model.SalesOpportunity
import com.example.data.model.SalesOpportunityType
import com.example.data.model.SalesStage
import com.example.data.pdf.DepartmentPdfGenerator
import com.example.data.pdf.ErpPdfGenerator
import com.example.ui.components.ErpEmptyState
import com.example.ui.components.ExportFormatDialog
import com.example.ui.components.KpiCard
import com.example.ui.components.PdfPreviewDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBs
import com.example.ui.components.formatQty
import com.example.ui.components.formatUsd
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SalesScreen(
    snapshot: ErpWorkspaceSnapshot,
    onSaveOpportunity: (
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
        items: List<ErpLineItem>,
        linkedRfqId: String,
        linkedRfqCode: String
    ) -> Unit,
    onCreateSalesRfq: (Company, SalesOpportunity, List<ErpLineItem>, String) -> Unit = { _, _, _, _ -> },
    onExecuteWonAutomation: (Company, SalesOpportunity, ErpWorkspaceSnapshot) -> Unit = { _, _, _ -> },
    onDeleteOpportunity: (String) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val company = snapshot.activeCompany
    val bcv = snapshot.settings.bcvRate
    val productsById = remember(snapshot.products) { snapshot.products.associateBy { it.id } }
    val productsBySku = remember(snapshot.products) { snapshot.products.associateBy { it.sku.trim().uppercase(java.util.Locale.ROOT) } }
    val savedProposalTemplate = remember(snapshot.noteTemplates) {
        snapshot.noteTemplates.firstOrNull { it.typeEnum() == NoteTemplateType.PROPUESTA_VENTAS }
    }

    var stageFilter by remember { mutableStateOf<SalesStage?>(null) }
    var editingOpp by remember { mutableStateOf<SalesOpportunity?>(null) }
    var showDialog by remember { mutableStateOf(false) }
    var pdfOpp by remember { mutableStateOf<SalesOpportunity?>(null) }
    var rfqTarget by remember { mutableStateOf<Pair<SalesOpportunity, List<ErpLineItem>>?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    var pendingExportBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingExportLabel by remember { mutableStateOf("Historial Ventas") }
    val saveExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val bytes = pendingExportBytes
        pendingExportBytes = null
        if (uri != null && bytes != null) {
            ErpPdfGenerator.writeBytesToUri(context, uri, bytes)
                .onSuccess { onNotify("$pendingExportLabel guardado correctamente.") }
                .onFailure { onNotify(it.localizedMessage ?: "No se pudo guardar el historial.") }
        }
    }

    val opps = snapshot.salesOpportunities
    val filtered = remember(opps, stageFilter) {
        opps.filter { stageFilter == null || it.stageEnum() == stageFilter }
    }
    val weightedPipeline = opps.filter { it.stageEnum() != SalesStage.PERDIDO }.sumOf { it.weightedUsd() }
    val wonTotal = opps.filter { it.stageEnum() == SalesStage.GANADO }.sumOf { it.estimatedAmountUsd }

    Scaffold(
        floatingActionButton = {
            if (company != null) {
                FloatingActionButton(
                    onClick = {
                        editingOpp = null
                        showDialog = true
                    },
                    containerColor = NavyPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("sales_add_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Nueva oportunidad comercial")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("sales_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ventas, Inventario y Licitaciones",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${company?.shortName ?: "Empresa"} • Catálogo completo por rubro, Stock 0 a Compras y flujo post-cierre",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = { showExportDialog = true },
                        enabled = opps.isNotEmpty(),
                        modifier = Modifier.testTag("sales_export_history_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Historial")
                    }
                }
            }
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiCard(
                        title = "Pipeline Ponderado",
                        value = formatUsd(weightedPipeline),
                        subtitle = formatBs(weightedPipeline, bcv),
                        icon = Icons.Rounded.TrendingUp,
                        accentColor = CyanSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Negocios Ganados",
                        value = formatUsd(wonTotal),
                        subtitle = "${opps.count { it.stageEnum() == SalesStage.GANADO }} cierres exitosos",
                        icon = Icons.Rounded.Handshake,
                        accentColor = EmeraldSuccess,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(selected = stageFilter == null, onClick = { stageFilter = null }, label = { Text("Todas (${opps.size})") })
                    SalesStage.entries.forEach { st ->
                        FilterChip(
                            selected = stageFilter == st,
                            onClick = { stageFilter = if (stageFilter == st) null else st },
                            label = { Text(st.label) }
                        )
                    }
                }
            }
            if (filtered.isEmpty()) {
                item {
                    ErpEmptyState(
                        icon = Icons.Rounded.Handshake,
                        title = "Sin oportunidades en esta etapa",
                        subtitle = "Pulsa + para armar propuestas con ítems de inventario, solicitar faltantes a Compras (RFQ) y emitir PDF con vista previa."
                    )
                }
            } else {
                items(filtered, key = { it.id }) { opp ->
                    val oppItems = remember(opp.items) { opp.parsedItems() }
                    val missingItems = remember(oppItems, productsById, productsBySku) {
                        oppItems.filter { item ->
                            val catalogProduct = productsById[item.productId]
                                ?: productsBySku[item.sku.trim().uppercase(java.util.Locale.ROOT)]
                            item.productId.isBlank() || catalogProduct == null || catalogProduct.currentStock <= 0.0 || item.quantity > catalogProduct.currentStock
                        }
                    }
                    SalesOpportunityCard(
                        opportunity = opp,
                        items = oppItems,
                        missingItems = missingItems,
                        productsById = productsById,
                        productsBySku = productsBySku,
                        bcvRate = bcv,
                        onEdit = {
                            editingOpp = opp
                            showDialog = true
                        },
                        onRequestRfq = { rfqTarget = opp to missingItems },
                        onTriggerWonAutomation = {
                            if (company != null) onExecuteWonAutomation(company, opp, snapshot)
                        },
                        onPdf = { pdfOpp = opp },
                        onDelete = { onDeleteOpportunity(opp.id) }
                    )
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showDialog && company != null) {
        SalesOpportunityDialog(
            existing = editingOpp,
            existingCount = opps.size,
            products = snapshot.products,
            onDismiss = { showDialog = false },
            onSave = { id, code, client, contact, phone, type, stage, est, mrr, prob, close, scope, notes, items, rfqId, rfqCode ->
                onSaveOpportunity(id, company.id, code, client, contact, phone, type, stage, est, mrr, prob, close, scope, notes, items, rfqId, rfqCode)
                if (stage == SalesStage.GANADO && editingOpp != null && !editingOpp!!.billingNotified) {
                    val updatedOpp = editingOpp!!.copy(
                        proposalCode = code,
                        clientName = client,
                        contactName = contact,
                        contactPhone = phone,
                        opportunityType = type.code,
                        stage = stage.code,
                        estimatedAmountUsd = est,
                        monthlyRecurringUsd = mrr,
                        probabilityPercent = 100,
                        expectedCloseDate = close,
                        scopeDescription = scope,
                        notes = notes,
                        items = items.map { it.toMap() },
                        linkedRfqId = rfqId,
                        linkedRfqCode = rfqCode
                    )
                    onExecuteWonAutomation(company, updatedOpp, snapshot)
                }
                showDialog = false
            }
        )
    }

    if (showExportDialog && company != null) {
        fun buildSalesExport(format: ExportFormat): Pair<String, ByteArray> {
            val headers = listOf(
                "Código", "Cliente", "Contacto", "Modalidad", "Etapa", "Prob %",
                "Monto USD", "Bs. BCV", "Mensual USD", "Cierre Est.", "Ítems", "RFQ", "Flujo Post-Cierre"
            )
            val rows = opps.map { o ->
                val flowSummary = listOfNotNull(
                    if (o.billingNotified) "Admin" else null,
                    if (o.warehouseNotified) "Almacén" else null,
                    if (o.transportNotified) "Transp/Recep" else null,
                    if (o.recruitmentNotified) "RRHH" else null
                ).joinToString("+").ifBlank { "Pendiente" }
                listOf(
                    o.proposalCode,
                    o.clientName,
                    o.contactName,
                    o.typeEnum().label,
                    o.stageEnum().label,
                    "${o.probabilityPercent}%",
                    String.format(java.util.Locale.US, "%.2f", o.estimatedAmountUsd),
                    String.format(java.util.Locale.US, "%.2f", o.estimatedAmountUsd * bcv),
                    String.format(java.util.Locale.US, "%.2f", o.monthlyRecurringUsd),
                    o.expectedCloseDate,
                    "${o.parsedItems().size}",
                    o.linkedRfqCode.ifBlank { "-" },
                    flowSummary
                )
            }
            val bytes = UniversalExporter.buildExportBytes(
                format = format,
                title = "Historial Comercial y Licitaciones — ${company.shortName}",
                subtitle = "Tasa BCV: Bs. ${String.format(java.util.Locale.US, "%.2f", bcv)} • ${rows.size} oportunidades",
                company = company,
                headers = headers,
                rows = rows,
                context = context
            )
            val baseName = "Historial_Ventas_${company.shortName}".replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            return baseName to bytes
        }

        ExportFormatDialog(
            title = "Exportar Historial de Ventas",
            subtitle = "Genera el registro histórico de propuestas, licitaciones y cierres para presentación (${opps.size} registros).",
            onDismiss = { showExportDialog = false },
            onExportSave = { fmt ->
                showExportDialog = false
                val (base, bytes) = buildSalesExport(fmt)
                pendingExportBytes = bytes
                pendingExportLabel = "Historial Ventas (${fmt.label})"
                saveExportLauncher.launch("$base.${fmt.ext}")
            },
            onExportShare = { fmt ->
                showExportDialog = false
                val (base, bytes) = buildSalesExport(fmt)
                runCatching {
                    UniversalExporter.shareBytes(
                        context = context,
                        bytes = bytes,
                        fileBaseName = base,
                        format = fmt,
                        chooserTitle = "Compartir Historial de Ventas"
                    )
                }.onFailure { onNotify(it.localizedMessage ?: "No se pudo compartir.") }
            }
        )
    }

    rfqTarget?.let { (opp, missing) ->
        if (company != null) {
            var justification by remember(opp.id) {
                mutableStateOf("Solicitud desde Ventas (${opp.proposalCode} - ${opp.clientName}) para cotizar ítems no catalogados o con stock insuficiente y agregarlos al inventario.")
            }
            AlertDialog(
                onDismissRequest = { rfqTarget = null },
                title = { Text("Solicitar Cotización a Compras (RFQ)") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Se enviará una Solicitud de Cotización al módulo de Compras con ${missing.size} ítem(s) faltante(s) o sin stock suficiente:",
                            style = MaterialTheme.typography.bodySmall
                        )
                        missing.forEach { item ->
                            val statusTag = if (item.productId.isBlank()) "Fuera de catálogo" else "Stock insuficiente"
                            Text(
                                "• ${item.description.ifBlank { item.sku }} — Cant: ${formatQty(item.quantity)} ${item.uom} ($statusTag)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        OutlinedTextField(
                            value = justification,
                            onValueChange = { justification = it },
                            label = { Text("Justificación para Compras") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onCreateSalesRfq(company, opp, missing, justification.trim())
                            rfqTarget = null
                        },
                        modifier = Modifier.testTag("confirm_sales_rfq_button")
                    ) { Text("Enviar RFQ a Compras") }
                },
                dismissButton = { TextButton(onClick = { rfqTarget = null }) { Text("Cancelar") } }
            )
        }
    }

    pdfOpp?.let { opp ->
        if (company != null) {
            val baseOverrides = savedProposalTemplate?.toOverrides()
            PdfPreviewDialog(
                documentTitle = "Vista Previa — Propuesta ${opp.proposalCode}",
                fileName = "Propuesta_${opp.proposalCode}_${opp.clientName.take(20).replace(' ', '_')}.pdf",
                shareSubject = "Propuesta Comercial ${opp.proposalCode} — ${opp.clientName}",
                initialOverrides = PdfTextOverrides(
                    title = baseOverrides?.title?.ifBlank { "PROPUESTA COMERCIAL Y DE SERVICIOS" } ?: "PROPUESTA COMERCIAL Y DE SERVICIOS",
                    subtitle = "${opp.proposalCode} • ${opp.clientName}",
                    headerNote = baseOverrides?.headerNote?.ifBlank { company.pdfHeaderNote } ?: company.pdfHeaderNote,
                    introText = baseOverrides?.introText?.ifBlank {
                        "Por medio de la presente sometemos a su distinguida consideración nuestra propuesta técnica y económica para el servicio solicitado:"
                    } ?: "Por medio de la presente sometemos a su distinguida consideración nuestra propuesta técnica y económica para el servicio solicitado:",
                    observations = opp.notes.ifBlank { baseOverrides?.observations.orEmpty() },
                    footerNote = baseOverrides?.footerNote?.ifBlank {
                        company.pdfFooterNote.ifBlank { "${company.name} • Propuesta Comercial" }
                    } ?: company.pdfFooterNote.ifBlank { "${company.name} • Propuesta Comercial" }
                ),
                buildPdf = { overrides ->
                    DepartmentPdfGenerator.buildSalesProposalPdf(company, opp, bcv, context, overrides)
                },
                onDismiss = { pdfOpp = null },
                onNotify = onNotify
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SalesOpportunityCard(
    opportunity: SalesOpportunity,
    items: List<ErpLineItem>,
    missingItems: List<ErpLineItem>,
    productsById: Map<String, Product>,
    productsBySku: Map<String, Product>,
    bcvRate: Double,
    onEdit: () -> Unit,
    onRequestRfq: () -> Unit,
    onTriggerWonAutomation: () -> Unit,
    onPdf: () -> Unit,
    onDelete: () -> Unit
) {
    val st = opportunity.stageEnum()
    val (bg, fg) = when (st) {
        SalesStage.GANADO -> EmeraldContainer to EmeraldSuccess
        SalesStage.NEGOCIACION -> CyanContainer to CyanSecondary
        SalesStage.PERDIDO -> CrimsonContainer to CrimsonDanger
        else -> AmberContainer to AmberTertiary
    }
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatusPill(label = opportunity.proposalCode, containerColor = NavyContainer, contentColor = NavyPrimary)
                        StatusPill(label = opportunity.typeEnum().label, containerColor = CyanContainer, contentColor = CyanSecondary)
                        if (opportunity.linkedRfqCode.isNotBlank()) {
                            StatusPill(label = "RFQ ${opportunity.linkedRfqCode}", containerColor = EmeraldContainer, contentColor = EmeraldSuccess)
                        }
                    }
                    Text(opportunity.clientName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Contacto: ${opportunity.contactName.ifBlank { "-" }} • ${opportunity.contactPhone.ifBlank { "-" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(label = "${st.label} (${opportunity.probabilityPercent}%)", containerColor = bg, contentColor = fg)
            }
            if (opportunity.scopeDescription.isNotBlank()) {
                Text(opportunity.scopeDescription, style = MaterialTheme.typography.bodySmall)
            }

            if (items.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Ítems cotizados (${items.size}):",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        items.take(5).forEach { line ->
                            val prod = productsById[line.productId]
                                ?: productsBySku[line.sku.trim().uppercase(java.util.Locale.ROOT)]
                            val stockBadge = when {
                                line.productId.isBlank() || prod == null -> "Sin catalogar"
                                prod.currentStock <= 0.0 -> "Stock 0 -> Compras"
                                line.quantity > prod.currentStock -> "Stock: ${formatQty(prod.currentStock)}"
                                else -> "Stock OK"
                            }
                            val badgeColor = if (stockBadge == "Stock OK") EmeraldSuccess else AmberTertiary
                            val modeTag = if (line.operationMode.equals("ALQUILER", ignoreCase = true)) "ALQUILER" else "VENTA"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "[$modeTag] ${line.description.ifBlank { line.sku }} • ${formatQty(line.quantity)} ${line.uom}",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "$stockBadge • ${formatUsd(line.lineTotalUsd())}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        if (items.size > 5) {
                            Text("+ ${items.size - 5} ítems más", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            if (st == SalesStage.GANADO) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Automatización Post-Cierre (Servicio Ganado)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldSuccess
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            StatusPill(
                                label = if (opportunity.billingNotified) "Admin/Fact. ✓" else "Admin Pendiente",
                                containerColor = if (opportunity.billingNotified) EmeraldContainer else AmberContainer,
                                contentColor = if (opportunity.billingNotified) EmeraldSuccess else AmberTertiary
                            )
                            StatusPill(
                                label = if (opportunity.warehouseNotified) "Almacén/Compras ✓" else "Almacén Pend.",
                                containerColor = if (opportunity.warehouseNotified) EmeraldContainer else AmberContainer,
                                contentColor = if (opportunity.warehouseNotified) EmeraldSuccess else AmberTertiary
                            )
                            StatusPill(
                                label = if (opportunity.transportNotified) "Chofer/Recep. ✓" else "Ruta Pend.",
                                containerColor = if (opportunity.transportNotified) EmeraldContainer else AmberContainer,
                                contentColor = if (opportunity.transportNotified) EmeraldSuccess else AmberTertiary
                            )
                            if (opportunity.typeEnum() == SalesOpportunityType.SERVICIO_FIJO) {
                                StatusPill(
                                    label = if (opportunity.recruitmentNotified) "RRHH Búsqueda ✓" else "RRHH Verif.",
                                    containerColor = CyanContainer,
                                    contentColor = CyanSecondary
                                )
                            }
                        }
                        if (!opportunity.billingNotified || !opportunity.warehouseNotified || !opportunity.transportNotified) {
                            Button(
                                onClick = onTriggerWonAutomation,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sales_trigger_won_flow_${opportunity.id}")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Disparar Flujo: Admin, Compras/Almacén, Chofer y RRHH")
                            }
                        }
                    }
                }
            }

            if (missingItems.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AmberContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, AmberTertiary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AmberTertiary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${missingItems.size} ítem(s) en Stock 0 o fuera de catálogo.",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        FilledTonalButton(
                            onClick = onRequestRfq,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("sales_request_rfq_${opportunity.id}")
                        ) {
                            Icon(Icons.Rounded.ShoppingCartCheckout, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (opportunity.linkedRfqCode.isBlank()) "Solicitar RFQ" else "Re-enviar RFQ")
                        }
                    }
                }
            }

            Text(
                text = "Monto: ${formatUsd(opportunity.estimatedAmountUsd)} (${formatBs(opportunity.estimatedAmountUsd, bcvRate)})" +
                    if (opportunity.monthlyRecurringUsd > 0) " • Mensual: ${formatUsd(opportunity.monthlyRecurringUsd)}" else "",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = NavyPrimary
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = onPdf, modifier = Modifier.testTag("sales_pdf_${opportunity.id}")) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Vista Previa PDF")
                }
                OutlinedButton(onClick = onEdit, modifier = Modifier.testTag("sales_edit_${opportunity.id}")) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Editar")
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar oportunidad", tint = CrimsonDanger)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SalesOpportunityDialog(
    existing: SalesOpportunity?,
    existingCount: Int,
    products: List<Product>,
    onDismiss: () -> Unit,
    onSave: (
        String?, String, String, String, String,
        SalesOpportunityType, SalesStage, Double, Double, Int,
        String, String, String, List<ErpLineItem>, String, String
    ) -> Unit
) {
    var proposalCode by remember { mutableStateOf(existing?.proposalCode ?: "PROP-2026-%03d".format(existingCount + 1)) }
    var clientName by remember { mutableStateOf(existing?.clientName ?: "") }
    var contactName by remember { mutableStateOf(existing?.contactName ?: "") }
    var contactPhone by remember { mutableStateOf(existing?.contactPhone ?: "") }
    var type by remember { mutableStateOf(existing?.typeEnum() ?: SalesOpportunityType.SERVICIO_FIJO) }
    var stage by remember { mutableStateOf(existing?.stageEnum() ?: SalesStage.PROSPECTO) }
    var amountText by remember { mutableStateOf(existing?.estimatedAmountUsd?.takeIf { it > 0 }?.toString() ?: "") }
    var mrrText by remember { mutableStateOf(existing?.monthlyRecurringUsd?.takeIf { it > 0 }?.toString() ?: "") }
    var probText by remember { mutableStateOf((existing?.probabilityPercent ?: 50).toString()) }
    var closeDate by remember { mutableStateOf(existing?.expectedCloseDate ?: "") }
    var scope by remember { mutableStateOf(existing?.scopeDescription ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    val lineItems = remember {
        mutableStateListOf<ErpLineItem>().apply {
            existing?.parsedItems()?.let { addAll(it) }
        }
    }
    var showCatalogPicker by remember { mutableStateOf(false) }

    var showCustomItemForm by remember { mutableStateOf(false) }
    var customDesc by remember { mutableStateOf("") }
    var customUom by remember { mutableStateOf("UND") }
    var customQtyText by remember { mutableStateOf("1") }
    var customPriceText by remember { mutableStateOf("") }
    var customRubro by remember { mutableStateOf(ProductRubro.MATERIALES_LIMPIEZA) }
    var customOpMode by remember { mutableStateOf("VENTA") }

    fun syncTotalFromItems() {
        val sum = lineItems.sumOf { it.lineTotalUsd() }
        if (sum > 0.0) amountText = "%.2f".format(sum)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nueva Oportunidad / Propuesta" else "Editar ${existing.proposalCode}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = proposalCode, onValueChange = { proposalCode = it }, label = { Text("Código") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = closeDate, onValueChange = { closeDate = it }, label = { Text("Cierre Est.") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = clientName, onValueChange = { clientName = it }, label = { Text("Cliente / Prospecto *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = contactName, onValueChange = { contactName = it }, label = { Text("Contacto") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(value = contactPhone, onValueChange = { contactPhone = it }, label = { Text("Teléfono") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Text("Modalidad:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SalesOpportunityType.entries.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                    }
                }
                Text("Etapa:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SalesStage.entries.forEach { st ->
                        FilterChip(selected = stage == st, onClick = { stage = st }, label = { Text(st.label) })
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Inventory2, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ítems de Venta (${lineItems.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { showCustomItemForm = !showCustomItemForm }) {
                        Text(if (showCustomItemForm) "Ocultar manual" else "+ No catalogado")
                    }
                }

                FilledTonalButton(
                    onClick = { showCatalogPicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sales_open_full_catalog_button")
                ) {
                    Icon(Icons.Rounded.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Explorar Catálogo Completo (${products.size} ítems • 4 Rubros)")
                }

                if (showCustomItemForm) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AmberContainer.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Ítem fuera de catálogo (podrás enviar RFQ a Compras)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = AmberTertiary
                            )
                            OutlinedTextField(value = customDesc, onValueChange = { customDesc = it }, label = { Text("Descripción del producto / servicio *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                ProductRubro.entries.forEach { r ->
                                    FilterChip(
                                        selected = customRubro == r,
                                        onClick = {
                                            customRubro = r
                                            if (!r.allowsRental) customOpMode = "VENTA"
                                        },
                                        label = { Text(r.label) }
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = customOpMode == "VENTA", onClick = { customOpMode = "VENTA" }, label = { Text("Venta Fija") })
                                FilterChip(
                                    selected = customOpMode == "ALQUILER" && customRubro.allowsRental,
                                    onClick = { if (customRubro.allowsRental) customOpMode = "ALQUILER" },
                                    enabled = customRubro.allowsRental,
                                    label = { Text(if (customRubro.allowsRental) "Alquiler" else "Alquiler N/A") }
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(value = customQtyText, onValueChange = { customQtyText = it }, label = { Text("Cant.") }, singleLine = true, modifier = Modifier.weight(0.8f))
                                OutlinedTextField(value = customUom, onValueChange = { customUom = it }, label = { Text("Und.") }, singleLine = true, modifier = Modifier.weight(0.8f))
                                OutlinedTextField(value = customPriceText, onValueChange = { customPriceText = it }, label = { Text("Est. USD") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                            FilledTonalButton(
                                onClick = {
                                    if (customDesc.trim().length >= 2) {
                                        val qty = customQtyText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.1) ?: 1.0
                                        val price = customPriceText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                                        val finalMode = if (customRubro.allowsRental && customOpMode == "ALQUILER") "ALQUILER" else "VENTA"
                                        lineItems.add(
                                            ErpLineItem(
                                                productId = "",
                                                sku = "NEW-${lineItems.size + 1}",
                                                description = customDesc.trim(),
                                                uom = customUom.trim().ifBlank { "UND" },
                                                quantity = qty,
                                                unitCostUsd = price,
                                                rubro = customRubro.label,
                                                operationMode = finalMode
                                            )
                                        )
                                        customDesc = ""
                                        customQtyText = "1"
                                        customPriceText = ""
                                        showCustomItemForm = false
                                        syncTotalFromItems()
                                    }
                                },
                                enabled = customDesc.trim().length >= 2,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Agregar Ítem No Catalogado") }
                        }
                    }
                }

                lineItems.forEachIndexed { idx, line ->
                    val modeBadge = if (line.operationMode.equals("ALQUILER", ignoreCase = true)) "ALQUILER" else "VENTA"
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("[$modeBadge] ${line.description.ifBlank { line.sku }}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${formatQty(line.quantity)} ${line.uom} × ${formatUsd(line.unitCostUsd)} = ${formatUsd(line.lineTotalUsd())}" +
                                        (if (line.rubro.isNotBlank()) " • ${line.rubro}" else "") +
                                        if (line.productId.isBlank()) " • Requiere RFQ" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (line.productId.isBlank()) AmberTertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = {
                                lineItems.removeAt(idx)
                                syncTotalFromItems()
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Quitar ítem")
                            }
                        }
                    }
                }

                if (showCatalogPicker) {
                    SalesFullCatalogPickerDialog(
                        products = products,
                        onDismiss = { showCatalogPicker = false },
                        onAddLineItem = { item ->
                            lineItems.add(item)
                            syncTotalFromItems()
                            showCatalogPicker = false
                        }
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = amountText, onValueChange = { amountText = it }, label = { Text("Total USD") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = mrrText, onValueChange = { mrrText = it }, label = { Text("Mensual USD") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = probText, onValueChange = { probText = it.filter { c -> c.isDigit() }.take(3) }, label = { Text("Prob %") }, singleLine = true, modifier = Modifier.weight(0.75f))
                }
                OutlinedTextField(value = scope, onValueChange = { scope = it }, label = { Text("Alcance técnico y comercial") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Condiciones / Observaciones") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val computedSum = lineItems.sumOf { it.lineTotalUsd() }
                    val parsedAmount = amountText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: computedSum
                    onSave(
                        existing?.id,
                        proposalCode,
                        clientName,
                        contactName,
                        contactPhone,
                        type,
                        stage,
                        parsedAmount,
                        mrrText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                        probText.toIntOrNull()?.coerceIn(0, 100) ?: 50,
                        closeDate,
                        scope,
                        notes,
                        lineItems.toList(),
                        existing?.linkedRfqId.orEmpty(),
                        existing?.linkedRfqCode.orEmpty()
                    )
                },
                enabled = clientName.trim().length >= 2
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
