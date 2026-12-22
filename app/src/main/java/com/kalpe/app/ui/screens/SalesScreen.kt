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
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import com.kalpe.app.data.exporter.ExportFormat
import com.kalpe.app.data.exporter.UniversalExporter
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.DirectoryContact
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.NoteTemplateType
import com.kalpe.app.data.model.PdfTextOverrides
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.ProductRubro
import com.kalpe.app.data.model.SalesOpportunity
import com.kalpe.app.data.model.SalesOpportunityType
import com.kalpe.app.data.model.SalesQuoteRequest
import com.kalpe.app.data.model.SalesQuoteRequestItem
import com.kalpe.app.data.model.SalesStage
import com.kalpe.app.data.model.Supplier
import com.kalpe.app.data.network.BcvRateService
import com.kalpe.app.data.pdf.DepartmentPdfGenerator
import com.kalpe.app.data.pdf.ErpPdfGenerator
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.ui.components.CorporateEmailsEditor
import com.kalpe.app.ui.components.DirectoryContactsEditor
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.ErpSearchableSelectorDialog
import com.kalpe.app.ui.components.ExportFormatDialog
import com.kalpe.app.ui.components.ExportPreviewDialog
import com.kalpe.app.ui.components.ExportPreviewPayload
import com.kalpe.app.ui.components.ExportPreviewSheet
import com.kalpe.app.ui.components.KpiCard
import com.kalpe.app.ui.components.PdfPreviewDialog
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
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot

data class SalesClientDirectoryInput(
    val clientId: String = "",
    val clientRif: String = "",
    val clientLegalName: String = "",
    val clientAddress: String = "",
    val clientMapsUrl: String = "",
    val corporateEmails: List<String> = emptyList(),
    val contacts: List<DirectoryContact> = emptyList(),
    val paymentTerms: String = "",
    val syncToClientDirectory: Boolean = true,
    val selectedSupplierId: String = "",
    val linkedQuoteRequestId: String = "",
    val linkedQuoteRequestCode: String = ""
)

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
        linkedRfqCode: String,
        costBaseUsd: Double,
        marginPercent: Double,
        pricingMode: String,
        linkedQuoteTitle: String,
        selectedSupplierName: String,
        clientDirectory: SalesClientDirectoryInput
    ) -> Unit,
    onCreateSalesRfq: (Company, SalesOpportunity, List<ErpLineItem>, String) -> Unit = { _, _, _, _ -> },
    onExecuteWonAutomation: (Company, SalesOpportunity, ErpWorkspaceSnapshot) -> Unit = { _, _, _ -> },
    onOpenMarketRfqFromOpportunity: ((SalesOpportunity) -> Unit)? = null,
    onSaveSalesQuoteRequest: (
        existingId: String?,
        companyId: String,
        requestCode: String,
        salesOpportunityId: String,
        salesProposalCode: String,
        clientName: String,
        requestDate: String,
        status: String,
        items: List<SalesQuoteRequestItem>,
        notes: String,
        purchasesNotes: String,
        respondedByName: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onDeleteSalesQuoteRequest: (String) -> Unit = {},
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
    var searchQuery by remember { mutableStateOf("") }
    var editingOpp by remember { mutableStateOf<SalesOpportunity?>(null) }
    var showDialog by remember { mutableStateOf(false) }
    var showQuoteResponsesDialog by remember { mutableStateOf(false) }
    var prefillFromQuote by remember { mutableStateOf<Pair<SalesQuoteRequest, List<ErpLineItem>>?>(null) }
    var pdfOpp by remember { mutableStateOf<SalesOpportunity?>(null) }
    var rfqTarget by remember { mutableStateOf<Pair<SalesOpportunity, List<ErpLineItem>>?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    var exportPreviewPayload by remember { mutableStateOf<ExportPreviewPayload?>(null) }
    var pdfTablePreview by remember { mutableStateOf<Triple<String, String, Pair<List<String>, List<List<String>>>>?>(null) }

    val opps = snapshot.salesOpportunities
    val readyQuotesFromPurchases = remember(snapshot.salesQuoteRequests) {
        snapshot.salesQuoteRequests.count { it.status == "COTIZADO_PARA_VENTAS" }
    }
    val filtered = remember(opps, stageFilter, searchQuery) {
        opps.filter {
            (stageFilter == null || it.stageEnum() == stageFilter) &&
                SearchUtils.matchesNormalized(searchQuery, it.proposalCode, it.clientName, it.contactName, it.scopeDescription, it.notes, it.linkedRfqCode)
        }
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
                    modifier = Modifier
                        .testTag("sales_add_fab")
                        .spotlightTarget("sales_add_fab")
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
                        modifier = Modifier
                            .testTag("sales_export_history_button")
                            .spotlightTarget("sales_export_history_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Historial")
                    }
                }
            }
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (readyQuotesFromPurchases > 0) kalpeColors.successContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(
                        1.dp,
                        if (readyQuotesFromPurchases > 0) EmeraldSuccess.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (readyQuotesFromPurchases > 0) {
                                    "$readyQuotesFromPurchases cotización(es) devueltas por Compras"
                                } else {
                                    "Solicitudes de Cotización a Compras (${snapshot.salesQuoteRequests.size})"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (readyQuotesFromPurchases > 0) kalpeColors.success else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "Evalúa precios de proveedores y selecciona tu proveedor base sin alterar los precios maestros.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = { showQuoteResponsesDialog = true },
                            modifier = Modifier.testTag("sales_open_quote_responses_button")
                        ) {
                            Text("Ver (${snapshot.salesQuoteRequests.size})")
                        }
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
                        accentColor = kalpeColors.slate,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Negocios Ganados",
                        value = formatUsd(wonTotal),
                        subtitle = "${opps.count { it.stageEnum() == SalesStage.GANADO }} cierres exitosos",
                        icon = Icons.Rounded.Handshake,
                        accentColor = kalpeColors.success,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Buscar por cliente, código, contacto o alcance...") },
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
                        .testTag("sales_search_input")
                        .spotlightTarget("sales_search_input")
                )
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
                        onApproveSale = {
                            if (company != null) {
                                val approvedOpp = opp.copy(
                                    stage = SalesStage.GANADO.code,
                                    probabilityPercent = 100
                                )
                                onExecuteWonAutomation(company, approvedOpp, snapshot)
                            }
                        },
                        onRequestRfq = {
                            val targetRfqItems = missingItems.ifEmpty { oppItems }.ifEmpty {
                                listOf(
                                    ErpLineItem(
                                        productId = "",
                                        sku = opp.proposalCode.ifBlank { "SERVICIO" },
                                        description = opp.scopeDescription.ifBlank {
                                            "Requerimiento comercial ${opp.proposalCode} para ${opp.clientName}"
                                        }.take(140),
                                        uom = "SERVICIO",
                                        quantity = 1.0,
                                        unitCostUsd = opp.effectiveCostUsd()
                                    )
                                )
                            }
                            rfqTarget = opp to targetRfqItems
                        },
                        onTriggerWonAutomation = {
                            if (company != null) onExecuteWonAutomation(company, opp, snapshot)
                        },
                        onLaunchMarketRfq = if (onOpenMarketRfqFromOpportunity != null) {
                            { onOpenMarketRfqFromOpportunity(opp) }
                        } else null,
                        onPdf = { pdfOpp = opp },
                        onDelete = { onDeleteOpportunity(opp.id) }
                    )
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showQuoteResponsesDialog && company != null) {
        SalesQuoteResponsesDialog(
            requests = snapshot.salesQuoteRequests,
            onDismiss = { showQuoteResponsesDialog = false },
            onApplySelectedToProposal = { req, importedLines, updatedItems ->
                onSaveSalesQuoteRequest(
                    req.id,
                    req.companyId.ifBlank { company.id },
                    req.requestCode,
                    req.effectiveProposalId(),
                    req.effectiveProposalCode(),
                    req.clientName,
                    req.requestDate,
                    "SELECCIONADO_VENTAS",
                    updatedItems,
                    req.notes,
                    req.purchasesNotes,
                    req.respondedByName
                )
                showQuoteResponsesDialog = false
                editingOpp = snapshot.salesOpportunities.firstOrNull { it.id == req.effectiveProposalId() }
                prefillFromQuote = req to importedLines
                showDialog = true
            },
            onDeleteRequest = onDeleteSalesQuoteRequest
        )
    }

    if (showDialog && company != null) {
        SalesOpportunityDialog(
            existing = editingOpp,
            prefillFromQuote = prefillFromQuote,
            existingCount = opps.size,
            existingQuoteRequestCount = snapshot.salesQuoteRequests.size,
            products = snapshot.products,
            clients = snapshot.clients,
            suppliers = snapshot.suppliers,
            supplierPrices = snapshot.supplierPrices,
            bcvRate = bcv,
            onRequestQuoteFromPurchases = { reqCode, oppId, propCode, cliName, reqItems, reqNotes ->
                onSaveSalesQuoteRequest(
                    null,
                    company.id,
                    reqCode,
                    oppId,
                    propCode,
                    cliName,
                    BcvRateService.todayIso(),
                    "PENDIENTE_COMPRAS",
                    reqItems,
                    reqNotes,
                    "",
                    ""
                )
            },
            onDismiss = {
                showDialog = false
                prefillFromQuote = null
            },
            onSave = { id, code, client, contact, phone, type, stage, est, mrr, prob, close, scope, notes, items, rfqId, rfqCode, costBase, marginPct, pricingMode, linkedQuote, supName, clientDir ->
                onSaveOpportunity(
                    id, company.id, code, client, contact, phone, type, stage, est, mrr, prob, close, scope, notes, items,
                    rfqId, rfqCode, costBase, marginPct, pricingMode, linkedQuote, supName, clientDir
                )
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
                        linkedRfqCode = rfqCode,
                        costBaseUsd = costBase,
                        marginPercent = marginPct,
                        pricingMode = pricingMode,
                        linkedQuoteTitle = linkedQuote,
                        selectedSupplierId = clientDir.selectedSupplierId,
                        selectedSupplierName = supName,
                        linkedQuoteRequestId = clientDir.linkedQuoteRequestId,
                        linkedQuoteRequestCode = clientDir.linkedQuoteRequestCode,
                        clientId = clientDir.clientId,
                        clientRif = clientDir.clientRif,
                        clientLegalName = clientDir.clientLegalName,
                        clientAddress = clientDir.clientAddress,
                        clientMapsUrl = clientDir.clientMapsUrl,
                        corporateEmails = clientDir.corporateEmails,
                        contacts = clientDir.contacts.map { it.toMap() },
                        paymentTerms = clientDir.paymentTerms
                    )
                    onExecuteWonAutomation(company, updatedOpp, snapshot)
                }
                showDialog = false
                prefillFromQuote = null
            }
        )
    }

    if (showExportDialog && company != null) {
        val headers = listOf(
            "Código", "Cliente", "Contacto", "Modalidad", "Etapa", "Probabilidad %",
            "Monto USD", "Bolívares BCV", "Mensual USD", "Cierre Estimado", "Ítems", "Solicitud RFQ", "Flujo Post-Cierre"
        )
        val rows = opps.map { o ->
            val flowSummary = listOfNotNull(
                if (o.billingNotified) "Administración" else null,
                if (o.warehouseNotified) "Almacén" else null,
                if (o.transportNotified) "Transporte y Recepción" else null,
                if (o.recruitmentNotified) "Talento Humano" else null
            ).joinToString(" + ").ifBlank { "Pendiente" }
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
        val title = "Historial Comercial y Licitaciones — ${company.shortName}"
        val subtitle = "Tasa BCV: Bs. ${String.format(java.util.Locale.US, "%.2f", bcv)} • ${rows.size} oportunidades"
        val baseName = "Historial_Ventas_${company.shortName}".replace(Regex("[^a-zA-Z0-9_\\-]"), "_")

        ExportFormatDialog(
            title = "Exportar Historial de Ventas",
            subtitle = "Previsualiza el registro histórico (${opps.size} registros) antes de guardar o compartir:",
            onDismiss = { showExportDialog = false },
            onPreview = { fmt ->
                showExportDialog = false
                if (fmt == ExportFormat.PDF) {
                    pdfTablePreview = Triple(title, baseName, headers to rows)
                } else {
                    val bytes = UniversalExporter.buildExportBytes(
                        format = fmt,
                        title = title,
                        subtitle = subtitle,
                        company = company,
                        headers = headers,
                        rows = rows,
                        context = context
                    )
                    exportPreviewPayload = ExportPreviewPayload(
                        title = title,
                        subtitle = subtitle,
                        fileName = "$baseName.${fmt.ext}",
                        mimeType = fmt.mimeType,
                        bytes = bytes,
                        sheets = listOf(ExportPreviewSheet("Historial Ventas", headers, rows)),
                        rawTextPreview = if (fmt == ExportFormat.JSON || fmt == ExportFormat.TXT) {
                            bytes.toString(Charsets.UTF_8).take(14_000)
                        } else null,
                        onShare = {
                            runCatching {
                                UniversalExporter.shareBytes(
                                    context = context,
                                    bytes = bytes,
                                    fileBaseName = baseName,
                                    format = fmt,
                                    chooserTitle = "Compartir Historial de Ventas"
                                )
                            }.onFailure { onNotify(it.localizedMessage ?: "No se pudo compartir.") }
                        }
                    )
                }
            }
        )
    }

    exportPreviewPayload?.let { payload ->
        ExportPreviewDialog(
            title = payload.title,
            subtitle = payload.subtitle,
            fileName = payload.fileName,
            mimeType = payload.mimeType,
            bytes = payload.bytes,
            sheets = payload.sheets,
            rawTextPreview = payload.rawTextPreview,
            onShare = payload.onShare,
            onNotify = onNotify,
            onDismiss = { exportPreviewPayload = null }
        )
    }

    pdfTablePreview?.let { (docTitle, baseName, table) ->
        if (company != null) {
            PdfPreviewDialog(
                documentTitle = docTitle,
                fileName = "$baseName.pdf",
                shareSubject = docTitle,
                initialOverrides = PdfTextOverrides(
                    title = docTitle,
                    subtitle = "Tasa BCV: Bs. ${String.format(java.util.Locale.US, "%.2f", bcv)} • ${table.second.size} oportunidades",
                    headerNote = company.pdfHeaderNote,
                    footerNote = company.pdfFooterNote
                ),
                buildPdf = { ov ->
                    DepartmentPdfGenerator.buildGenericTablePdf(
                        title = ov?.title?.ifBlank { docTitle } ?: docTitle,
                        subtitle = ov?.subtitle?.ifBlank { "${table.second.size} oportunidades" } ?: "${table.second.size} oportunidades",
                        company = company,
                        headers = table.first,
                        rows = table.second,
                        context = context,
                        overrides = ov
                    )
                },
                onNotify = onNotify,
                onDismiss = { pdfTablePreview = null }
            )
        }
    }

    rfqTarget?.let { (opp, targetItems) ->
        if (company != null) {
            var justification by remember(opp.id) {
                mutableStateOf(
                    "Solicitud desde Ventas (${opp.proposalCode} - ${opp.clientName}) para cotizar o licitar ${targetItems.size} ítem(s) con proveedores."
                )
            }
            AlertDialog(
                onDismissRequest = { rfqTarget = null },
                title = { Text("Enviar a Solicitud de Cotización") },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Elige si deseas enviar estos ${targetItems.size} ítem(s) al departamento de Compras interno o publicarlos como licitación en Kálpe Market:",
                            style = MaterialTheme.typography.bodySmall
                        )
                        targetItems.take(8).forEach { item ->
                            val statusTag = when {
                                item.productId.isBlank() -> "Fuera de catálogo"
                                else -> "Disponible para cotizar"
                            }
                            Text(
                                "• ${item.description.ifBlank { item.sku }} — Cantidad: ${formatQty(item.quantity)} ${item.uom} ($statusTag)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (targetItems.size > 8) {
                            Text(
                                "• y ${targetItems.size - 8} ítem(s) adicionales...",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedTextField(
                            value = justification,
                            onValueChange = { justification = it },
                            label = { Text("Justificación u observaciones para cotización") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (onOpenMarketRfqFromOpportunity != null) {
                            FilledTonalButton(
                                onClick = {
                                    rfqTarget = null
                                    onOpenMarketRfqFromOpportunity(opp)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sales_rfq_dialog_market_button")
                            ) {
                                Icon(Icons.Rounded.ShoppingCartCheckout, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Publicar Licitación en Kálpe Market")
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onCreateSalesRfq(company, opp, targetItems, justification.trim())
                            rfqTarget = null
                        },
                        modifier = Modifier.testTag("confirm_sales_rfq_button")
                    ) { Text("Enviar a Compras (Interno)") }
                },
                dismissButton = { TextButton(onClick = { rfqTarget = null }) { Text("Cancelar") } }
            )
        }
    }

    pdfOpp?.let { opp ->
        if (company != null) {
            val initialOverrides = (savedProposalTemplate?.toOverrides() ?: PdfTextOverrides()).mergedWith(
                fallbackTitle = "PROPUESTA COMERCIAL Y DE SERVICIOS",
                fallbackSubtitle = "${opp.proposalCode} • ${opp.clientName}",
                fallbackHeaderNote = company.pdfHeaderNote,
                fallbackIntroText = "Por medio de la presente sometemos a su distinguida consideración nuestra propuesta técnica y económica para el servicio solicitado:",
                fallbackFooterNote = company.pdfFooterNote.ifBlank { "${company.name} • Propuesta Comercial" }
            ).let { base ->
                if (opp.notes.isNotBlank()) base.copy(observations = opp.notes) else base
            }
            PdfPreviewDialog(
                documentTitle = "Vista Previa — Propuesta ${opp.proposalCode}",
                fileName = "Propuesta_${opp.proposalCode}_${opp.clientName.take(20).replace(' ', '_')}.pdf",
                shareSubject = "Propuesta Comercial ${opp.proposalCode} — ${opp.clientName}",
                initialOverrides = initialOverrides,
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
    onApproveSale: () -> Unit,
    onRequestRfq: () -> Unit,
    onTriggerWonAutomation: () -> Unit,
    onLaunchMarketRfq: (() -> Unit)? = null,
    onPdf: () -> Unit,
    onDelete: () -> Unit
) {
    val st = opportunity.stageEnum()
    val (bg, fg) = when (st) {
        SalesStage.GANADO -> kalpeColors.successContainer to kalpeColors.success
        SalesStage.NEGOCIACION -> kalpeColors.slateContainer to kalpeColors.slate
        SalesStage.PERDIDO -> kalpeColors.dangerContainer to kalpeColors.danger
        else -> kalpeColors.warningContainer to kalpeColors.warning
    }
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatusPill(label = opportunity.proposalCode, containerColor = kalpeColors.navyContainer, contentColor = kalpeColors.navy)
                        StatusPill(label = opportunity.typeEnum().label, containerColor = kalpeColors.slateContainer, contentColor = kalpeColors.slate)
                        if (opportunity.linkedRfqCode.isNotBlank()) {
                            StatusPill(label = "Solicitud ${opportunity.linkedRfqCode}", containerColor = kalpeColors.successContainer, contentColor = kalpeColors.success)
                        }
                        if (opportunity.linkedQuoteTitle.isNotBlank()) {
                            StatusPill(label = "Desde Compras", containerColor = kalpeColors.slateContainer, contentColor = kalpeColors.slate)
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
            if (opportunity.linkedQuoteTitle.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = kalpeColors.slateContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Orden enviada por Compras (${opportunity.linkedQuoteTitle}). Puedes editar ítems y montos, aprobar la venta o enviarla a solicitud de cotización.",
                        style = MaterialTheme.typography.labelSmall,
                        color = kalpeColors.navy,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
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
                                prod.currentStock <= 0.0 -> "Sin existencia en almacén"
                                line.quantity > prod.currentStock -> "Existencia: ${formatQty(prod.currentStock)}"
                                else -> "Disponible"
                            }
                            val badgeColor = if (stockBadge == "Disponible") EmeraldSuccess else AmberTertiary
                            val modeTag = if (line.operationMode.equals("ALQUILER", ignoreCase = true)) "ALQUILER" else "VENTA"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "[$modeTag] ${line.description.ifBlank { line.sku }} • ${formatQty(line.quantity)} ${line.uom}" +
                                        if (line.rentalDepreciationUsd > 0.0) " (+Depreciación: ${formatUsd(line.rentalDepreciationUsd)})" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "$stockBadge • ${formatUsd(line.lineTotalWithDepreciationUsd())}",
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
                    color = kalpeColors.successContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Automatización Post-Cierre (Servicio Ganado)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = kalpeColors.success
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            StatusPill(
                                label = if (opportunity.billingNotified) "Administración y Facturación Listo" else "Administración Pendiente",
                                containerColor = if (opportunity.billingNotified) kalpeColors.successContainer else kalpeColors.warningContainer,
                                contentColor = if (opportunity.billingNotified) kalpeColors.success else kalpeColors.warning
                            )
                            StatusPill(
                                label = if (opportunity.warehouseNotified) "Almacén y Compras Listo" else "Almacén Pendiente",
                                containerColor = if (opportunity.warehouseNotified) kalpeColors.successContainer else kalpeColors.warningContainer,
                                contentColor = if (opportunity.warehouseNotified) kalpeColors.success else kalpeColors.warning
                            )
                            StatusPill(
                                label = if (opportunity.transportNotified) "Chofer y Recepción Listo" else "Ruta Pendiente",
                                containerColor = if (opportunity.transportNotified) kalpeColors.successContainer else kalpeColors.warningContainer,
                                contentColor = if (opportunity.transportNotified) kalpeColors.success else kalpeColors.warning
                            )
                            if (opportunity.typeEnum() == SalesOpportunityType.SERVICIO_FIJO) {
                                StatusPill(
                                    label = if (opportunity.recruitmentNotified) "Talento Humano en Búsqueda" else "Talento Humano por Verificar",
                                    containerColor = kalpeColors.slateContainer,
                                    contentColor = kalpeColors.slate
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
                                Text("Activar Flujo: Administración, Compras, Almacén, Chofer y Talento Humano")
                            }
                        }
                    }
                }
            }

            if (missingItems.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = kalpeColors.warningContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, AmberTertiary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = kalpeColors.warning, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${missingItems.size} ítem(s) sin existencia o fuera de catálogo.",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        FilledTonalButton(
                            onClick = onRequestRfq,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("sales_request_rfq_${opportunity.id}")
                        ) {
                            Icon(Icons.Rounded.ShoppingCartCheckout, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (opportunity.linkedRfqCode.isBlank()) "Enviar a Solicitud" else "Reenviar Solicitud")
                        }
                    }
                }
            }

            val effCost = opportunity.effectiveCostUsd()
            if (effCost > 0.0) {
                val profit = opportunity.profitUsd()
                val realMargin = opportunity.effectiveMarginPercent()
                val isLoss = profit < -0.01
                val isLowMargin = !isLoss && realMargin < 15.0
                val mBg = when {
                    isLoss -> CrimsonContainer.copy(alpha = 0.7f)
                    isLowMargin -> AmberContainer.copy(alpha = 0.65f)
                    else -> EmeraldContainer.copy(alpha = 0.55f)
                }
                val mFg = when {
                    isLoss -> CrimsonDanger
                    isLowMargin -> AmberTertiary
                    else -> EmeraldSuccess
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = mBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Costo Base: ${formatUsd(effCost)}" +
                                    if (opportunity.selectedSupplierName.isNotBlank()) " • ${opportunity.selectedSupplierName.take(24)}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (isLoss) {
                                    "Pérdida ${formatUsd(profit)} (${String.format(java.util.Locale.US, "%.1f", realMargin)}%)"
                                } else {
                                    "Ganancia: +${formatUsd(profit)} • Margen: ${String.format(java.util.Locale.US, "%.1f", realMargin)}%"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = mFg
                            )
                        }
                        StatusPill(
                            label = if (opportunity.pricingMode == "MANUAL_PRICE") "Manual" else "Automático %",
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            contentColor = kalpeColors.navy
                        )
                    }
                }
            }

            Text(
                text = "Precio Venta: ${formatUsd(opportunity.estimatedAmountUsd)} (${formatBs(opportunity.estimatedAmountUsd, bcvRate)})" +
                    if (opportunity.monthlyRecurringUsd > 0) " • Mensual: ${formatUsd(opportunity.monthlyRecurringUsd)}" else "",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = kalpeColors.navy
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (st != SalesStage.GANADO) {
                    Button(
                        onClick = onApproveSale,
                        modifier = Modifier.testTag("sales_approve_${opportunity.id}")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Aprobar Venta")
                    }
                }
                OutlinedButton(onClick = onEdit, modifier = Modifier.testTag("sales_edit_${opportunity.id}")) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Editar")
                }
                if (st != SalesStage.PERDIDO) {
                    FilledTonalButton(
                        onClick = onRequestRfq,
                        modifier = Modifier.testTag("sales_send_rfq_action_${opportunity.id}")
                    ) {
                        Icon(Icons.Rounded.ShoppingCartCheckout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Enviar a Solicitud RFQ")
                    }
                }
                FilledTonalButton(onClick = onPdf, modifier = Modifier.testTag("sales_pdf_${opportunity.id}")) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Vista Previa PDF")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar oportunidad", tint = kalpeColors.danger)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SalesOpportunityDialog(
    existing: SalesOpportunity?,
    prefillFromQuote: Pair<SalesQuoteRequest, List<ErpLineItem>>? = null,
    existingCount: Int,
    existingQuoteRequestCount: Int = 0,
    products: List<Product>,
    clients: List<ClientSite> = emptyList(),
    suppliers: List<Supplier> = emptyList(),
    supplierPrices: List<com.kalpe.app.data.model.SupplierPriceEntry> = emptyList(),
    bcvRate: Double = 1.0,
    onRequestQuoteFromPurchases: (
        requestCode: String,
        salesOpportunityId: String,
        salesProposalCode: String,
        clientName: String,
        items: List<SalesQuoteRequestItem>,
        notes: String
    ) -> Unit = { _, _, _, _, _, _ -> },
    onDismiss: () -> Unit,
    onSave: (
        String?, String, String, String, String,
        SalesOpportunityType, SalesStage, Double, Double, Int,
        String, String, String, List<ErpLineItem>, String, String,
        Double, Double, String, String, String, SalesClientDirectoryInput
    ) -> Unit
) {
    var proposalCode by remember { mutableStateOf(existing?.proposalCode ?: "PROP-2026-%03d".format(existingCount + 1)) }
    var linkedClientId by remember { mutableStateOf(existing?.clientId ?: "") }
    var clientName by remember { mutableStateOf(existing?.clientName?.ifBlank { prefillFromQuote?.first?.clientName.orEmpty() } ?: prefillFromQuote?.first?.clientName.orEmpty()) }
    var clientRif by remember { mutableStateOf(existing?.clientRif ?: "") }
    var clientLegalName by remember { mutableStateOf(existing?.clientLegalName ?: "") }
    var clientAddress by remember { mutableStateOf(existing?.clientAddress ?: "") }
    var clientMapsUrl by remember { mutableStateOf(existing?.clientMapsUrl ?: "") }
    var clientPaymentTerms by remember { mutableStateOf(existing?.paymentTerms ?: "") }
    var corporateEmails by remember(existing?.id) {
        mutableStateOf(existing?.allCorporateEmails() ?: emptyList())
    }
    var directoryContacts by remember(existing?.id) {
        mutableStateOf(existing?.parsedContacts() ?: emptyList())
    }
    var syncToClientDirectory by remember { mutableStateOf(true) }
    var contactName by remember { mutableStateOf(existing?.contactName ?: "") }
    var contactPhone by remember { mutableStateOf(existing?.contactPhone ?: "") }
    var type by remember { mutableStateOf(existing?.typeEnum() ?: SalesOpportunityType.SERVICIO_FIJO) }
    var stage by remember { mutableStateOf(existing?.stageEnum() ?: SalesStage.PROSPECTO) }
    var pricingMode by remember { mutableStateOf(existing?.pricingMode?.ifBlank { "AUTO_MARGIN" } ?: "AUTO_MARGIN") }
    var costBaseText by remember {
        mutableStateOf(
            existing?.effectiveCostUsd()?.takeIf { it > 0.0 }?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: ""
        )
    }
    var marginText by remember {
        mutableStateOf(
            String.format(java.util.Locale.US, "%.1f", existing?.effectiveMarginPercent() ?: 30.0)
        )
    }
    var amountText by remember { mutableStateOf(existing?.estimatedAmountUsd?.takeIf { it > 0 }?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: "") }
    var mrrText by remember { mutableStateOf(existing?.monthlyRecurringUsd?.takeIf { it > 0 }?.toString() ?: "") }
    var probText by remember { mutableStateOf((existing?.probabilityPercent ?: 50).toString()) }
    var closeDate by remember { mutableStateOf(existing?.expectedCloseDate ?: "") }
    var scope by remember { mutableStateOf(existing?.scopeDescription ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var selectedSupplierId by remember {
        mutableStateOf(
            existing?.selectedSupplierId?.ifBlank { prefillFromQuote?.second?.firstOrNull { it.selectedSupplierId.isNotBlank() }?.selectedSupplierId.orEmpty() }
                ?: prefillFromQuote?.second?.firstOrNull { it.selectedSupplierId.isNotBlank() }?.selectedSupplierId.orEmpty()
        )
    }
    var selectedSupplierName by remember {
        mutableStateOf(
            existing?.selectedSupplierName?.ifBlank {
                prefillFromQuote?.second?.map { it.selectedSupplierName }?.filter { it.isNotBlank() }?.distinct()?.joinToString(", ").orEmpty()
            } ?: prefillFromQuote?.second?.map { it.selectedSupplierName }?.filter { it.isNotBlank() }?.distinct()?.joinToString(", ").orEmpty()
        )
    }
    val linkedQuoteReqId = prefillFromQuote?.first?.id ?: existing?.linkedQuoteRequestId.orEmpty()
    val linkedQuoteReqCode = prefillFromQuote?.first?.requestCode ?: existing?.linkedQuoteRequestCode.orEmpty()
    val pricesBySku = remember(supplierPrices) {
        supplierPrices.groupBy { it.productSku.trim().uppercase(java.util.Locale.ROOT) }
    }

    val lineItems = remember {
        mutableStateListOf<ErpLineItem>().apply {
            existing?.parsedItems()?.let { addAll(it) }
            prefillFromQuote?.second?.let { imported ->
                imported.forEach { imp ->
                    if (none { it.description.equals(imp.description, ignoreCase = true) && it.selectedSupplierName == imp.selectedSupplierName }) {
                        add(imp)
                    }
                }
            }
        }
    }
    var showCatalogPicker by remember { mutableStateOf(false) }
    var showFixedClientPicker by remember { mutableStateOf(false) }
    var editingLineIndex by remember { mutableStateOf<Int?>(null) }

    var showCustomItemForm by remember { mutableStateOf(false) }
    var customDesc by remember { mutableStateOf("") }
    var customSpecs by remember { mutableStateOf("") }
    var customUom by remember { mutableStateOf("UND") }
    var customQtyText by remember { mutableStateOf("1") }
    var customPriceText by remember { mutableStateOf("") }
    var customRubro by remember { mutableStateOf(ProductRubro.MATERIALES_LIMPIEZA) }
    var customOpMode by remember { mutableStateOf("VENTA") }
    var customIncludeDep by remember { mutableStateOf(false) }
    var customAcqValText by remember { mutableStateOf("") }
    var customCyclesText by remember { mutableStateOf("180") }
    var customRentalDaysText by remember { mutableStateOf("30") }
    var customDepPctText by remember { mutableStateOf("") }

    fun syncTotalFromItems() {
        val sumCost = lineItems.sumOf { it.lineTotalWithDepreciationUsd() }
        val hasLineOverrides = lineItems.any { it.saleUnitUsd > 0.0 }
        if (sumCost > 0.0 || hasLineOverrides) {
            costBaseText = String.format(java.util.Locale.US, "%.2f", sumCost)
            if (hasLineOverrides) {
                val sumSale = lineItems.sumOf { line ->
                    val m = marginText.replace(',', '.').toDoubleOrNull() ?: 30.0
                    val u = if (line.saleUnitUsd > 0.0) line.saleUnitUsd else line.unitCostUsd * (1.0 + m / 100.0)
                    (u * line.quantity) + line.rentalDepreciationUsd
                }
                pricingMode = "MANUAL_PRICE"
                amountText = String.format(java.util.Locale.US, "%.2f", sumSale)
                if (sumCost > 0.0) {
                    marginText = String.format(java.util.Locale.US, "%.1f", ((sumSale - sumCost) / sumCost) * 100.0)
                }
            } else if (pricingMode == "AUTO_MARGIN") {
                val m = marginText.replace(',', '.').toDoubleOrNull() ?: 30.0
                amountText = String.format(java.util.Locale.US, "%.2f", sumCost * (1.0 + m / 100.0))
            }
        }
        val names = lineItems.map { it.selectedSupplierName }.filter { it.isNotBlank() }.distinct()
        if (names.isNotEmpty()) {
            selectedSupplierName = names.joinToString(", ")
            val firstId = lineItems.firstOrNull { it.selectedSupplierId.isNotBlank() }?.selectedSupplierId.orEmpty()
            if (firstId.isNotBlank()) selectedSupplierId = firstId
        }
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
                if (existing?.linkedQuoteTitle?.isNotBlank() == true) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = kalpeColors.slateContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Orden recibida desde Compras: ${existing.linkedQuoteTitle}. Puedes modificar descripciones, cantidades, costos unitarios y margen comercial antes de aprobar o enviar a solicitud.",
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.navy,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = proposalCode, onValueChange = { proposalCode = it }, label = { Text("Código") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = closeDate, onValueChange = { closeDate = it }, label = { Text("Cierre Estimado") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                if (clients.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = { showFixedClientPicker = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sales_pick_fixed_client_button")
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Seleccionar Cliente de Servicio Fijo (${clients.size})")
                    }
                }
                OutlinedTextField(value = clientName, onValueChange = { clientName = it }, label = { Text("Cliente / Prospecto *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = contactName, onValueChange = { contactName = it }, label = { Text("Contacto principal") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(value = contactPhone, onValueChange = { contactPhone = it }, label = { Text("Teléfono / WhatsApp") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = clientRif,
                        onValueChange = { clientRif = it },
                        label = { Text("RIF (opcional)") },
                        placeholder = { Text("J-00000000-0") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("sales_client_rif_input")
                    )
                    OutlinedTextField(
                        value = clientPaymentTerms,
                        onValueChange = { clientPaymentTerms = it },
                        label = { Text("Condición pago") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("sales_client_payment_terms_input")
                    )
                }
                OutlinedTextField(
                    value = clientLegalName,
                    onValueChange = { clientLegalName = it },
                    label = { Text("Razón social (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sales_client_legal_name_input")
                )
                OutlinedTextField(
                    value = clientAddress,
                    onValueChange = { clientAddress = it },
                    label = { Text("Dirección del cliente / sede") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("sales_client_address_input")
                )
                OutlinedTextField(
                    value = clientMapsUrl,
                    onValueChange = { clientMapsUrl = it },
                    label = { Text("Enlace Google Maps (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                CorporateEmailsEditor(
                    title = "Correos Corporativos del Cliente",
                    emails = corporateEmails,
                    onEmailsChange = { corporateEmails = it },
                    testTagPrefix = "sales_corp_email"
                )
                DirectoryContactsEditor(
                    title = "Encargados del Cliente",
                    contacts = directoryContacts,
                    onContactsChange = { directoryContacts = it },
                    testTagPrefix = "sales_contact"
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = kalpeColors.slateContainer.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Sincronizar con Cartera de Clientes", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Crea o actualiza los datos comerciales sin sobrescribir personal, líder ni EPP existentes.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        androidx.compose.material3.Switch(
                            checked = syncToClientDirectory,
                            onCheckedChange = { syncToClientDirectory = it },
                            modifier = Modifier.testTag("sales_sync_client_directory_switch")
                        )
                    }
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
                        Icon(Icons.Rounded.Inventory2, contentDescription = null, tint = kalpeColors.navy, modifier = Modifier.size(16.dp))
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
                        color = kalpeColors.warningContainer.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Ítem sin codificar (Solo Descripción y Especificaciones — la codificación corresponde a Almacén)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = kalpeColors.warning
                            )
                            OutlinedTextField(value = customDesc, onValueChange = { customDesc = it }, label = { Text("Descripción del producto / servicio *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = customSpecs, onValueChange = { customSpecs = it }, label = { Text("Especificaciones técnicas (marca, medidas, capacidad)") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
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
                                    onClick = {
                                        if (customRubro.allowsRental) {
                                            customOpMode = "ALQUILER"
                                            customIncludeDep = true
                                        }
                                    },
                                    enabled = customRubro.allowsRental,
                                    label = { Text(if (customRubro.allowsRental) "Alquiler" else "Alquiler No Aplica") }
                                )
                                FilterChip(
                                    selected = (customOpMode == "ALQUILER" && customRubro.allowsRental) || customIncludeDep,
                                    onClick = { customIncludeDep = !customIncludeDep },
                                    label = { Text("Depreciación de Maquinaria") }
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(value = customQtyText, onValueChange = { customQtyText = it }, label = { Text("Cantidad") }, singleLine = true, modifier = Modifier.weight(0.8f))
                                OutlinedTextField(value = customUom, onValueChange = { customUom = it }, label = { Text("Unidad") }, singleLine = true, modifier = Modifier.weight(0.8f))
                                OutlinedTextField(
                                    value = customPriceText,
                                    onValueChange = { customPriceText = it },
                                    label = { Text(if (customOpMode == "ALQUILER") "Material USD" else "Ref. USD (opc.)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            val showCustomDep = (customRubro.allowsRental && customOpMode == "ALQUILER") || customIncludeDep
                            if (showCustomDep) {
                                val cQty = customQtyText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.1) ?: 1.0
                                val cAcq = customAcqValText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                                val cCycles = customCyclesText.toIntOrNull()?.coerceAtLeast(1) ?: 180
                                val cDays = customRentalDaysText.toIntOrNull()?.coerceAtLeast(1) ?: 30
                                val cPct = customDepPctText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                                val cLiveDep = ErpLineItem.calculateRentalDepreciation(cAcq, cCycles, cDays, cPct, cQty)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(value = customAcqValText, onValueChange = { customAcqValText = it }, label = { Text("Valor Equipo USD") }, singleLine = true, modifier = Modifier.weight(1.1f))
                                    OutlinedTextField(value = customCyclesText, onValueChange = { customCyclesText = it.filter { c -> c.isDigit() } }, label = { Text("Vida Útil (días)") }, singleLine = true, modifier = Modifier.weight(0.9f))
                                    OutlinedTextField(value = customRentalDaysText, onValueChange = { customRentalDaysText = it.filter { c -> c.isDigit() } }, label = { Text("Días Alquiler") }, singleLine = true, modifier = Modifier.weight(0.8f))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(value = customDepPctText, onValueChange = { customDepPctText = it }, label = { Text("% Depreciación") }, singleLine = true, modifier = Modifier.weight(1f))
                                    Text(
                                        "Depreciación: ${formatUsd(cLiveDep)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = kalpeColors.success,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            FilledTonalButton(
                                onClick = {
                                    if (customDesc.trim().length >= 2) {
                                        val qty = customQtyText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.1) ?: 1.0
                                        val price = customPriceText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                                        val finalMode = if (customRubro.allowsRental && customOpMode == "ALQUILER") "ALQUILER" else "VENTA"
                                        val includeDep = (finalMode == "ALQUILER") || customIncludeDep
                                        val acqVal = if (includeDep) customAcqValText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0 else 0.0
                                        val cyclesVal = if (includeDep && acqVal > 0.0) customCyclesText.toIntOrNull()?.coerceAtLeast(1) ?: 180 else 0
                                        val daysVal = if (includeDep && acqVal > 0.0) customRentalDaysText.toIntOrNull()?.coerceAtLeast(1) ?: 30 else 0
                                        val depPctVal = if (includeDep && acqVal > 0.0) customDepPctText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0 else 0.0
                                        val depUsd = if (includeDep && acqVal > 0.0) {
                                            ErpLineItem.calculateRentalDepreciation(acqVal, cyclesVal, daysVal, depPctVal, qty)
                                        } else 0.0
                                        lineItems.add(
                                            ErpLineItem(
                                                productId = "",
                                                sku = "SIN_CODIFICAR",
                                                description = customDesc.trim(),
                                                specs = customSpecs.trim(),
                                                uom = customUom.trim().ifBlank { "UND" },
                                                quantity = qty,
                                                unitCostUsd = price,
                                                rubro = customRubro.label,
                                                operationMode = finalMode,
                                                acquisitionValueUsd = acqVal,
                                                usefulLifeCycles = cyclesVal,
                                                rentalDays = daysVal,
                                                depreciationPercent = depPctVal,
                                                rentalDepreciationUsd = depUsd,
                                                isUncoded = true
                                            )
                                        )
                                        customDesc = ""
                                        customSpecs = ""
                                        customQtyText = "1"
                                        customPriceText = ""
                                        customAcqValText = ""
                                        customDepPctText = ""
                                        customIncludeDep = false
                                        showCustomItemForm = false
                                        syncTotalFromItems()
                                    }
                                },
                                enabled = customDesc.trim().length >= 2,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Agregar Ítem Sin Codificar") }
                        }
                    }
                }

                val uncodedOrZeroItems = lineItems.filter { it.isUncoded || it.productId.isBlank() || it.unitCostUsd <= 0.0 }
                if (uncodedOrZeroItems.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            val reqCode = "SOL-VTA-${existingQuoteRequestCount + 1}"
                            val reqItems = uncodedOrZeroItems.mapIndexed { i, it ->
                                SalesQuoteRequestItem(
                                    tempId = "itm_${System.currentTimeMillis()}_$i",
                                    sku = "SIN_CODIFICAR",
                                    description = it.description.ifBlank { it.sku },
                                    specs = it.specs,
                                    uom = it.uom,
                                    quantity = it.quantity,
                                    uncataloged = it.isUncoded || it.productId.isBlank()
                                )
                            }
                            onRequestQuoteFromPurchases(
                                reqCode,
                                existing?.id.orEmpty(),
                                proposalCode,
                                clientName.trim().ifBlank { "Prospecto Comercial" },
                                reqItems,
                                "Solicitud desde propuesta $proposalCode (${type.label}). Buscar proveedores y devolver costos para evaluación de Ventas."
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sales_send_uncoded_to_purchases_button")
                    ) {
                        Icon(Icons.Rounded.ShoppingCartCheckout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Solicitar Cotización a Compras (${uncodedOrZeroItems.size} ítem(s))")
                    }
                }

                lineItems.forEachIndexed { idx, line ->
                    val modeBadge = if (line.operationMode.equals("ALQUILER", ignoreCase = true)) "ALQUILER" else "VENTA"
                    val skuOffers = pricesBySku[line.sku.trim().uppercase(java.util.Locale.ROOT)].orEmpty()
                        .sortedBy { it.netBasePriceUsd(16) }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("[$modeBadge] ${line.description.ifBlank { line.sku }}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    if (line.specs.isNotBlank()) {
                                        Text("Especificaciones: ${line.specs}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        "${formatQty(line.quantity)} ${line.uom} × Costo ${formatUsd(line.unitCostUsd)}" +
                                            (if (line.saleUnitUsd > 0.0) " → Venta ${formatUsd(line.saleUnitUsd)} (manual)" else "") +
                                            (if (line.rentalDepreciationUsd > 0.0) " + Dep. ${formatUsd(line.rentalDepreciationUsd)}" else "") +
                                            (if (line.selectedSupplierName.isNotBlank()) " • Prov: ${line.selectedSupplierName}" else "") +
                                            if (line.isUncoded || line.productId.isBlank()) " • Sin codificar" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (line.saleUnitUsd > 0.0) kalpeColors.success else if (line.productId.isBlank()) kalpeColors.warning else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { editingLineIndex = idx },
                                    modifier = Modifier.testTag("sales_edit_line_$idx")
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Editar ítem")
                                }
                                IconButton(
                                    onClick = {
                                        val nextQ = (line.quantity - 1.0).coerceAtLeast(1.0)
                                        lineItems[idx] = line.copy(quantity = nextQ)
                                        syncTotalFromItems()
                                    }
                                ) { Text("−", fontWeight = FontWeight.Bold) }
                                IconButton(
                                    onClick = {
                                        lineItems[idx] = line.copy(quantity = line.quantity + 1.0)
                                        syncTotalFromItems()
                                    }
                                ) { Text("+", fontWeight = FontWeight.Bold) }
                                IconButton(onClick = {
                                    lineItems.removeAt(idx)
                                    syncTotalFromItems()
                                }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Quitar ítem")
                                }
                            }
                            if (skuOffers.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    skuOffers.take(4).forEach { offer ->
                                        val net = offer.netBasePriceUsd(16)
                                        val active = (line.selectedSupplierId.isNotBlank() && line.selectedSupplierId == offer.supplierId) ||
                                            (line.selectedSupplierName.equals(offer.supplierName, ignoreCase = true) && kotlin.math.abs(line.unitCostUsd - net) < 0.01)
                                        FilterChip(
                                            selected = active,
                                            onClick = {
                                                lineItems[idx] = line.copy(
                                                    unitCostUsd = net,
                                                    selectedSupplierId = offer.supplierId,
                                                    selectedSupplierName = offer.supplierName
                                                )
                                                selectedSupplierId = offer.supplierId
                                                selectedSupplierName = offer.supplierName
                                                syncTotalFromItems()
                                            },
                                            label = { Text("${offer.supplierName.take(16)} ${formatUsd(net)}", style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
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

                if (showFixedClientPicker) {
                    ErpSearchableSelectorDialog(
                        title = "Clientes de Servicio Fijo",
                        items = clients.sortedByDescending { it.active },
                        keyOf = { it.id },
                        titleOf = { it.name },
                        subtitleOf = { c ->
                            listOfNotNull(
                                c.contactName.takeIf { it.isNotBlank() }?.let { "Contacto: $it" },
                                c.address.takeIf { it.isNotBlank() }
                            ).joinToString(" • ").ifBlank { c.workDaysPattern }
                        },
                        badgeOf = { c ->
                            val label = if (c.active) "Activo • ${c.totalStaffCount()} personas" else "Inactivo"
                            val colors = if (c.active) com.kalpe.app.ui.theme.EmeraldContainer to com.kalpe.app.ui.theme.EmeraldSuccess else com.kalpe.app.ui.theme.CrimsonContainer to com.kalpe.app.ui.theme.CrimsonDanger
                            label to colors
                        },
                        searchTokensOf = { c ->
                            listOf(c.name, c.legalName, c.rif, c.contactName, c.contactPhone, c.address) + c.allCorporateEmails()
                        },
                        emptyMessage = "No hay clientes de servicio fijo registrados aún.",
                        searchPlaceholder = "Buscar cliente fijo, RIF o contacto...",
                        onSelect = { c ->
                            linkedClientId = c.id
                            clientName = c.name
                            clientRif = c.rif
                            clientLegalName = c.legalName
                            clientAddress = c.address.ifBlank { c.fiscalAddress }
                            clientMapsUrl = c.mapsUrl
                            clientPaymentTerms = c.paymentTerms
                            corporateEmails = c.allCorporateEmails()
                            directoryContacts = c.parsedContacts()
                            if (c.primaryContactName().isNotBlank()) contactName = c.primaryContactName()
                            if (c.primaryPhone().isNotBlank()) contactPhone = c.primaryPhone()
                            type = SalesOpportunityType.SERVICIO_FIJO
                            if (scope.isBlank()) {
                                scope = "Cotización adicional de servicio o suministros para cliente fijo: ${c.name}"
                            }
                            showFixedClientPicker = false
                        },
                        onDismiss = { showFixedClientPicker = false }
                    )
                }

                editingLineIndex?.let { editIdx ->
                    val targetLine = lineItems.getOrNull(editIdx)
                    if (targetLine != null) {
                        var editDesc by remember(editIdx, targetLine) { mutableStateOf(targetLine.description) }
                        var editSpecs by remember(editIdx, targetLine) { mutableStateOf(targetLine.specs) }
                        var editQty by remember(editIdx, targetLine) { mutableStateOf(formatQty(targetLine.quantity)) }
                        var editUom by remember(editIdx, targetLine) { mutableStateOf(targetLine.uom) }
                        var editCostPrice by remember(editIdx, targetLine) {
                            mutableStateOf(String.format(java.util.Locale.US, "%.2f", targetLine.unitCostUsd))
                        }
                        var editSalePrice by remember(editIdx, targetLine) {
                            mutableStateOf(targetLine.saleUnitUsd.takeIf { it > 0.0 }?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: "")
                        }
                        var editSupId by remember(editIdx, targetLine) { mutableStateOf(targetLine.selectedSupplierId) }
                        var editSupName by remember(editIdx, targetLine) { mutableStateOf(targetLine.selectedSupplierName) }
                        var editMode by remember(editIdx, targetLine) {
                            mutableStateOf(if (targetLine.operationMode.equals("ALQUILER", ignoreCase = true)) "ALQUILER" else "VENTA")
                        }
                        AlertDialog(
                            onDismissRequest = { editingLineIndex = null },
                            title = { Text("Editar Ítem y Precio de Venta (Aislado)") },
                            text = {
                                Column(
                                    modifier = Modifier.verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = editDesc,
                                        onValueChange = { editDesc = it },
                                        label = { Text("Descripción *") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = editSpecs,
                                        onValueChange = { editSpecs = it },
                                        label = { Text("Especificaciones técnicas") },
                                        maxLines = 2,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = editQty,
                                            onValueChange = { editQty = it },
                                            label = { Text("Cantidad") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = editUom,
                                            onValueChange = { editUom = it },
                                            label = { Text("Unidad") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (suppliers.isNotEmpty()) {
                                        Text("Proveedor de Referencia (Compras sabrá dónde adquirirlo):", style = MaterialTheme.typography.labelSmall)
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            suppliers.take(10).forEach { sup ->
                                                FilterChip(
                                                    selected = editSupId == sup.id || editSupName.equals(sup.name, ignoreCase = true),
                                                    onClick = {
                                                        editSupId = sup.id
                                                        editSupName = sup.name
                                                    },
                                                    label = { Text(sup.name.take(18)) }
                                                )
                                            }
                                        }
                                    }
                                    OutlinedTextField(
                                        value = editSupName,
                                        onValueChange = { editSupName = it },
                                        label = { Text("Proveedor Referencia") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = editCostPrice,
                                            onValueChange = { editCostPrice = it },
                                            label = { Text("Costo Base USD") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = editSalePrice,
                                            onValueChange = { editSalePrice = it },
                                            label = { Text("Precio Venta USD") },
                                            placeholder = { Text("Automático") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Text(
                                        "Incrementar el Precio Venta USD aquí es interno para esta propuesta y NO altera los precios maestros de proveedores ni del catálogo.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = kalpeColors.success
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(selected = editMode == "VENTA", onClick = { editMode = "VENTA" }, label = { Text("Venta") })
                                        FilterChip(selected = editMode == "ALQUILER", onClick = { editMode = "ALQUILER" }, label = { Text("Alquiler") })
                                    }
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        val nextQty = editQty.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.01) ?: targetLine.quantity
                                        val nextCost = editCostPrice.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: targetLine.unitCostUsd
                                        val nextSale = editSalePrice.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                                        lineItems[editIdx] = targetLine.copy(
                                            description = editDesc.trim().ifBlank { targetLine.description },
                                            specs = editSpecs.trim(),
                                            quantity = nextQty,
                                            uom = editUom.trim().ifBlank { targetLine.uom },
                                            unitCostUsd = nextCost,
                                            saleUnitUsd = nextSale,
                                            manualPriceOverride = nextSale > 0.0,
                                            selectedSupplierId = editSupId,
                                            selectedSupplierName = editSupName.trim(),
                                            operationMode = editMode
                                        )
                                        syncTotalFromItems()
                                        editingLineIndex = null
                                    },
                                    enabled = editDesc.trim().length >= 2,
                                    modifier = Modifier.testTag("sales_save_edited_line_button")
                                ) { Text("Aplicar Cambios") }
                            },
                            dismissButton = { TextButton(onClick = { editingLineIndex = null }) { Text("Cancelar") } }
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                // Motor de Precio de Venta vs Costo de Compra
                val liveCost = costBaseText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0)
                    ?: lineItems.sumOf { it.lineTotalWithDepreciationUsd() }
                val liveSale = if (pricingMode == "AUTO_MARGIN") {
                    val m = marginText.replace(',', '.').toDoubleOrNull() ?: 0.0
                    if (liveCost > 0.0) liveCost * (1.0 + m / 100.0)
                    else amountText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                } else {
                    amountText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                }
                val liveProfit = liveSale - liveCost
                val liveRealMargin = if (liveCost > 0.0) ((liveSale - liveCost) / liveCost) * 100.0 else (marginText.replace(',', '.').toDoubleOrNull() ?: 0.0)

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Motor de Precio de Venta vs. Costo de Compra",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = kalpeColors.navy
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = pricingMode == "AUTO_MARGIN",
                                onClick = {
                                    pricingMode = "AUTO_MARGIN"
                                    val c = costBaseText.replace(',', '.').toDoubleOrNull() ?: 0.0
                                    val m = marginText.replace(',', '.').toDoubleOrNull() ?: 30.0
                                    if (c > 0.0) amountText = String.format(java.util.Locale.US, "%.2f", c * (1.0 + m / 100.0))
                                },
                                label = { Text("Automático (% Ganancia)") },
                                modifier = Modifier.testTag("sales_pricing_auto_chip")
                            )
                            FilterChip(
                                selected = pricingMode == "MANUAL_PRICE",
                                onClick = { pricingMode = "MANUAL_PRICE" },
                                label = { Text("Precio Manual Cliente") },
                                modifier = Modifier.testTag("sales_pricing_manual_chip")
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = costBaseText,
                                onValueChange = { next ->
                                    costBaseText = next
                                    if (pricingMode == "AUTO_MARGIN") {
                                        val c = next.replace(',', '.').toDoubleOrNull() ?: 0.0
                                        val m = marginText.replace(',', '.').toDoubleOrNull() ?: 30.0
                                        if (c > 0.0) amountText = String.format(java.util.Locale.US, "%.2f", c * (1.0 + m / 100.0))
                                    }
                                },
                                label = { Text("Costo Base USD") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            if (pricingMode == "AUTO_MARGIN") {
                                OutlinedTextField(
                                    value = marginText,
                                    onValueChange = { next ->
                                        marginText = next
                                        val c = costBaseText.replace(',', '.').toDoubleOrNull() ?: 0.0
                                        val m = next.replace(',', '.').toDoubleOrNull() ?: 0.0
                                        if (c > 0.0) amountText = String.format(java.util.Locale.US, "%.2f", c * (1.0 + m / 100.0))
                                    },
                                    label = { Text("% Ganancia") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .testTag("sales_margin_percent_input")
                                )
                            } else {
                                OutlinedTextField(
                                    value = amountText,
                                    onValueChange = { next ->
                                        amountText = next
                                        val c = costBaseText.replace(',', '.').toDoubleOrNull() ?: 0.0
                                        val s = next.replace(',', '.').toDoubleOrNull() ?: 0.0
                                        if (c > 0.0) {
                                            marginText = String.format(java.util.Locale.US, "%.1f", ((s - c) / c) * 100.0)
                                        }
                                    },
                                    label = { Text("Precio Venta USD") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sales_manual_price_input")
                                )
                            }
                        }
                        if (pricingMode == "AUTO_MARGIN") {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("15", "25", "35", "50").forEach { pct ->
                                    FilterChip(
                                        selected = marginText.trim().removeSuffix(".0") == pct,
                                        onClick = {
                                            marginText = pct
                                            val c = costBaseText.replace(',', '.').toDoubleOrNull() ?: 0.0
                                            if (c > 0.0) amountText = String.format(java.util.Locale.US, "%.2f", c * (1.0 + pct.toDouble() / 100.0))
                                        },
                                        label = { Text("$pct%") }
                                    )
                                }
                            }
                        }
                        val isBelowCost = liveCost > 0.0 && liveProfit < -0.01
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isBelowCost) kalpeColors.dangerContainer else kalpeColors.successContainer.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Precio Cliente: ${formatUsd(liveSale)} (${formatBs(liveSale, bcvRate)})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isBelowCost) kalpeColors.danger else kalpeColors.navy
                                )
                                Text(
                                    text = if (isBelowCost) {
                                        "⚠ Precio por debajo del costo base (pérdida de ${formatUsd(kotlin.math.abs(liveProfit))} • ${String.format(java.util.Locale.US, "%.1f", liveRealMargin)}%)"
                                    } else {
                                        "Ganancia Real: +${formatUsd(liveProfit)} • Margen Real: ${String.format(java.util.Locale.US, "%.1f", liveRealMargin)}%"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isBelowCost) kalpeColors.danger else kalpeColors.success
                                )
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = mrrText, onValueChange = { mrrText = it }, label = { Text("Mensualidad USD") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = probText, onValueChange = { probText = it.filter { c -> c.isDigit() }.take(3) }, label = { Text("Probabilidad %") }, singleLine = true, modifier = Modifier.weight(0.75f))
                }
                OutlinedTextField(value = scope, onValueChange = { scope = it }, label = { Text("Alcance técnico y comercial") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Condiciones / Observaciones") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val computedCost = costBaseText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0)
                        ?: lineItems.sumOf { it.lineTotalWithDepreciationUsd() }
                    val finalMargin = marginText.replace(',', '.').toDoubleOrNull() ?: 30.0
                    val finalSale = if (pricingMode == "AUTO_MARGIN" && computedCost > 0.0) {
                        computedCost * (1.0 + finalMargin / 100.0)
                    } else {
                        amountText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: computedCost
                    }
                    val realComputedMargin = if (computedCost > 0.0) ((finalSale - computedCost) / computedCost) * 100.0 else finalMargin
                    val primaryContact = directoryContacts.firstOrNull { it.isPrimary } ?: directoryContacts.firstOrNull()
                    val finalEmails = (corporateEmails + directoryContacts.map { it.email })
                        .map { it.trim().lowercase(java.util.Locale.ROOT) }
                        .filter { it.contains("@") }
                        .distinct()
                    onSave(
                        existing?.id,
                        proposalCode,
                        clientName.trim(),
                        contactName.trim().ifBlank { primaryContact?.name.orEmpty() },
                        contactPhone.trim().ifBlank { primaryContact?.phone.orEmpty() },
                        type,
                        stage,
                        finalSale,
                        mrrText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                        probText.toIntOrNull()?.coerceIn(0, 100) ?: 50,
                        closeDate,
                        scope,
                        notes,
                        lineItems.toList(),
                        existing?.linkedRfqId.orEmpty(),
                        existing?.linkedRfqCode.orEmpty(),
                        computedCost,
                        realComputedMargin,
                        pricingMode,
                        existing?.linkedQuoteTitle.orEmpty(),
                        selectedSupplierName,
                        SalesClientDirectoryInput(
                            clientId = linkedClientId,
                            clientRif = clientRif.trim(),
                            clientLegalName = clientLegalName.trim(),
                            clientAddress = clientAddress.trim(),
                            clientMapsUrl = clientMapsUrl.trim(),
                            corporateEmails = finalEmails,
                            contacts = directoryContacts,
                            paymentTerms = clientPaymentTerms.trim(),
                            syncToClientDirectory = syncToClientDirectory,
                            selectedSupplierId = selectedSupplierId,
                            linkedQuoteRequestId = linkedQuoteReqId,
                            linkedQuoteRequestCode = linkedQuoteReqCode
                        )
                    )
                },
                enabled = clientName.trim().length >= 2
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
