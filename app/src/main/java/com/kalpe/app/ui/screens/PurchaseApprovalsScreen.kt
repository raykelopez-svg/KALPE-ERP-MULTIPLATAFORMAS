package com.kalpe.app.ui.screens

import com.kalpe.app.ui.components.spotlightTarget

import com.kalpe.app.ui.theme.kalpeColors
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Inventory
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShoppingCartCheckout
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import com.kalpe.app.data.market.MarketConnection
import com.kalpe.app.data.market.MarketConnectionStatus
import com.kalpe.app.data.market.MarketOrder
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.ErpUserRole
import com.kalpe.app.data.model.PaymentInstrument
import com.kalpe.app.data.model.PdfTextOverrides
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.PurchaseRequest
import com.kalpe.app.data.model.PurchaseStatus
import com.kalpe.app.data.model.PurchaseUrgency
import com.kalpe.app.data.model.QuoteBatchMode
import com.kalpe.app.data.model.QuoteDraftDocument
import com.kalpe.app.data.model.QuoteDraftLine
import com.kalpe.app.data.model.QuoteDraftStatus
import com.kalpe.app.data.model.SalesQuoteRequestItem
import com.kalpe.app.data.model.Supplier
import com.kalpe.app.data.model.SupplierCorridorPlan
import com.kalpe.app.data.model.NoteTemplateType
import com.kalpe.app.data.pdf.ErpPdfGenerator
import com.kalpe.app.data.util.SearchUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.PdfPreviewDialog
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatBs
import com.kalpe.app.ui.components.formatQty
import com.kalpe.app.ui.components.formatTimestamp
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.ui.theme.AmberContainer
import com.kalpe.app.ui.theme.AmberTertiary
import com.kalpe.app.ui.theme.CrimsonContainer
import com.kalpe.app.ui.theme.CrimsonDanger
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot
import com.kalpe.app.viewmodel.QuoteAiState

@Composable
fun PurchaseApprovalsScreen(
    snapshot: ErpWorkspaceSnapshot,
    selectedSubTab: Int,
    onSelectSubTab: (Int) -> Unit,
    analyzingRequestId: String?,
    quoteDraftLines: List<QuoteDraftLine>,
    corridorPlans: List<SupplierCorridorPlan>,
    quoteAiState: QuoteAiState,
    quoteBatchMode: QuoteBatchMode,
    quoteBatchTitle: String,
    quoteRespectMinOrder: Boolean,
    quoteProximityWeight: Double,
    requesterName: String,
    onSetQuoteBatchMode: (QuoteBatchMode) -> Unit,
    onSetQuoteBatchTitle: (String) -> Unit,
    onSetQuoteRespectMinOrder: (Boolean) -> Unit,
    onSetQuoteProximityWeight: (Double) -> Unit,
    onCreateRequest: (Company, String, Supplier?, PurchaseUrgency, String, List<Pair<Product, Double>>) -> Unit,
    onAutoGenerateCritical: () -> Unit,
    onAnalyzeWithAi: (PurchaseRequest) -> Unit,
    onDecideRequest: (PurchaseRequest, Boolean, String) -> Unit,
    onReceiveRequest: (PurchaseRequest, Map<String, Product>) -> Unit,
    onAddQuoteProductsBatch: (List<Pair<Product, Double>>, String) -> Unit,
    onImportQuoteBatchUri: (Context, Uri) -> Unit,
    onLoadLowStock: () -> Unit,
    onUpdateQuoteQty: (String, Double) -> Unit,
    onAssignQuoteSupplier: (String, String, Double, String, Double) -> Unit,
    onAssignQuoteSupplierAndSavePrice: (String, Supplier, Double, Boolean, String, Double, Boolean) -> Unit = { _, _, _, _, _, _, _ -> },
    onAssignAllQuoteLinesToSupplier: (Supplier) -> Unit = {},
    onAutoAssignLowest: () -> Unit,
    onRemoveQuoteLine: (String) -> Unit,
    onClearQuoteDraft: () -> Unit,
    onOptimizeQuoteWithAi: () -> Unit,
    onGenerateQuoteOrders: (String, String, String) -> Unit,
    onRecordPaymentAndRefund: (PurchaseRequest, PaymentInstrument?, String, String, String, Double, Double, String, String, String) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    activeRole: ErpUserRole = ErpUserRole.GERENCIA,
    canApprovePurchases: Boolean = activeRole == ErpUserRole.GERENCIA,
    canReceivePurchases: Boolean = activeRole.canReceivePurchases,
    canPayPurchaseOrders: Boolean = activeRole == ErpUserRole.GERENCIA || activeRole == ErpUserRole.ADMINISTRACION || activeRole == ErpUserRole.COMPRAS,
    activeQuoteDraftId: String? = null,
    activeQuoteCode: String = "",
    activeQuoteStatus: QuoteDraftStatus = QuoteDraftStatus.EN_PROCESO,
    activeQuoteObservation: String = "",
    onSetActiveQuoteObservation: (String) -> Unit = {},
    onStartNewQuote: () -> Unit = {},
    onSaveQuoteDraft: (QuoteDraftStatus) -> Unit = {},
    onLoadQuoteDraft: (QuoteDraftDocument) -> Unit = {},
    onDecideQuoteDraft: (QuoteDraftDocument, Boolean, String) -> Unit = { _, _, _ -> },
    onReopenQuoteDraft: (QuoteDraftDocument, String) -> Unit = { _, _ -> },
    onCancelQuoteDraft: (String?, String, String) -> Unit = { _, _, _ -> },
    onDuplicateQuoteDraft: (QuoteDraftDocument) -> Unit = {},
    onDeleteQuoteDraft: (QuoteDraftDocument) -> Unit = {},
    onGerenciaEditRequest: (PurchaseRequest, Company, String, Supplier?, PurchaseUrgency, String, List<ErpLineItem>, String) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onGerenciaDeleteRequest: (PurchaseRequest, String) -> Unit = { _, _ -> },
    onQuickCatalogProduct: (companyId: String, sku: String, description: String, category: String, uom: String, unitCostUsd: Double) -> Unit = { _, _, _, _, _, _ -> },
    onSendQuoteToSales: (clientName: String, marginPercent: Double, quoteTitle: String) -> Unit = { _, _, _ -> },
    marketBuyerConnections: List<MarketConnection> = emptyList(),
    marketBuyerOrders: List<MarketOrder> = emptyList(),
    onSendOrderToMarket: (PurchaseRequest, MarketConnection) -> Unit = { _, _ -> },
    onOpenMarketRfqFromQuoter: (() -> Unit)? = null,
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
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    var statusFilter by remember { mutableStateOf<PurchaseStatus?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var decisionTarget by remember { mutableStateOf<Pair<PurchaseRequest, Boolean>?>(null) }
    var paymentTarget by remember { mutableStateOf<Pair<PurchaseRequest, Boolean>?>(null) } // Boolean = focusRefund
    var gerenciaEditTarget by remember { mutableStateOf<PurchaseRequest?>(null) }
    var gerenciaDeleteTarget by remember { mutableStateOf<PurchaseRequest?>(null) }
    var pdfEditorTarget by remember { mutableStateOf<Pair<PurchaseRequest, Boolean>?>(null) } // Boolean = isShare
    var pdfSaveRequest by remember { mutableStateOf<PurchaseRequest?>(null) }
    var pdfSaveOverrides by remember { mutableStateOf<PdfTextOverrides?>(null) }
    var catalogItemTarget by remember { mutableStateOf<ErpLineItem?>(null) }

    val company = snapshot.activeCompany
    val bcv = snapshot.settings.bcvRate
    val suppliersById = remember(snapshot.suppliers) { snapshot.suppliers.associateBy { it.id } }
    val productsById = remember(snapshot.products) { snapshot.products.associateBy { it.id } }
    val productsBySku = remember(snapshot.products) { snapshot.products.associateBy { it.sku.uppercase() } }
    val savedPoTemplate = remember(snapshot.noteTemplates) {
        snapshot.noteTemplates.firstOrNull { it.typeEnum() == NoteTemplateType.ORDEN_COMPRA }
    }

    val savePoPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val req = pdfSaveRequest
        if (uri != null && req != null && company != null) {
            runCatching {
                val sup = suppliersById[req.supplierId]
                val bytes = ErpPdfGenerator.buildPurchaseOrderPdf(company, req, sup, bcv, context, pdfSaveOverrides)
                ErpPdfGenerator.writeBytesToUri(context, uri, bytes).getOrThrow()
            }.onSuccess {
                onNotify("PDF oficial ${req.requestCode}.pdf guardado.")
            }.onFailure { err ->
                onNotify(err.localizedMessage ?: "Error guardando PDF de Orden de Compra.")
            }
        }
        pdfSaveRequest = null
    }

    val filtered = remember(snapshot.purchaseRequests, statusFilter, searchQuery) {
        snapshot.purchaseRequests.filter { req ->
            (statusFilter == null || req.status == statusFilter!!.code) &&
                SearchUtils.matchesNormalized(searchQuery, req.requestCode, req.title, req.supplierName, req.requesterName, req.justification, req.aiRecommendation)
        }
    }

    val criticalCount = snapshot.products.count { it.belowMinimum() }
    val existingPendingCritical = remember(snapshot.purchaseRequests, company?.id) {
        snapshot.purchaseRequests.firstOrNull { req ->
            req.companyId == company?.id &&
                req.status == PurchaseStatus.PENDIENTE.code &&
                req.title.startsWith("Reposición automática stock crítico", ignoreCase = true)
        }
    }

    Scaffold(
        floatingActionButton = {
            if (selectedSubTab == 0 && company != null && snapshot.products.isNotEmpty()) {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .testTag("create_purchase_fab")
                        .spotlightTarget("purchases_add_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Nueva solicitud de compra")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val pendingSalesQuotes = snapshot.salesQuoteRequests.count { it.status == "PENDIENTE_COMPRAS" }
            val safeSubTab = selectedSubTab.coerceIn(0, 2)
            TabRow(
                selectedTabIndex = safeSubTab,
                modifier = Modifier.spotlightTarget("purchases_tabs_bar")
            ) {
                Tab(
                    selected = safeSubTab == 0,
                    onClick = { onSelectSubTab(0) },
                    text = { Text("Órdenes (${snapshot.purchaseRequests.size})", maxLines = 1) },
                    modifier = Modifier.testTag("purchases_tab_orders")
                )
                Tab(
                    selected = safeSubTab == 1,
                    onClick = { onSelectSubTab(1) },
                    text = {
                        val badge = if (quoteDraftLines.isNotEmpty()) " (${quoteDraftLines.size})" else ""
                        Text("Cotizador$badge", maxLines = 1)
                    },
                    modifier = Modifier.testTag("purchases_tab_quoter")
                )
                Tab(
                    selected = safeSubTab == 2,
                    onClick = { onSelectSubTab(2) },
                    text = {
                        val badge = if (pendingSalesQuotes > 0) " ($pendingSalesQuotes)" else if (snapshot.salesQuoteRequests.isNotEmpty()) " (${snapshot.salesQuoteRequests.size})" else ""
                        Text("Sol. Ventas$badge", maxLines = 1)
                    },
                    modifier = Modifier.testTag("purchases_tab_sales_quotes")
                )
            }

            if (safeSubTab == 2) {
                PurchasesSalesQuotesTab(
                    snapshot = snapshot,
                    responderName = requesterName,
                    onSaveSalesQuoteRequest = onSaveSalesQuoteRequest,
                    onDeleteSalesQuoteRequest = onDeleteSalesQuoteRequest
                )
            } else if (safeSubTab == 1) {
                QuoterPanel(
                    snapshot = snapshot,
                    draftLines = quoteDraftLines,
                    corridorPlans = corridorPlans,
                    quoteAiState = quoteAiState,
                    batchMode = quoteBatchMode,
                    batchTitle = quoteBatchTitle,
                    respectMinOrder = quoteRespectMinOrder,
                    proximityWeight = quoteProximityWeight,
                    requesterName = requesterName,
                    onSetBatchMode = onSetQuoteBatchMode,
                    onSetBatchTitle = onSetQuoteBatchTitle,
                    onSetRespectMinOrder = onSetQuoteRespectMinOrder,
                    onSetProximityWeight = onSetQuoteProximityWeight,
                    onAddProductsBatch = onAddQuoteProductsBatch,
                    onImportBatchUri = onImportQuoteBatchUri,
                    onLoadLowStock = onLoadLowStock,
                    onUpdateQty = onUpdateQuoteQty,
                    onAssignSupplier = onAssignQuoteSupplier,
                    onAssignSupplierAndSavePrice = onAssignQuoteSupplierAndSavePrice,
                    onAssignAllToSupplier = onAssignAllQuoteLinesToSupplier,
                    onAutoAssignLowest = onAutoAssignLowest,
                    onRemoveLine = onRemoveQuoteLine,
                    onClearDraft = onClearQuoteDraft,
                    onOptimizeWithAi = onOptimizeQuoteWithAi,
                    onGenerateOrders = onGenerateQuoteOrders,
                    onSendToSales = onSendQuoteToSales,
                    onOpenMarketRfqFromQuoter = onOpenMarketRfqFromQuoter,
                    activeQuoteDraftId = activeQuoteDraftId,
                    activeQuoteCode = activeQuoteCode,
                    activeQuoteStatus = activeQuoteStatus,
                    activeQuoteObservation = activeQuoteObservation,
                    canApprovePurchases = canApprovePurchases,
                    onSetActiveQuoteObservation = onSetActiveQuoteObservation,
                    onStartNewQuote = onStartNewQuote,
                    onSaveQuoteDraft = onSaveQuoteDraft,
                    onLoadQuoteDraft = onLoadQuoteDraft,
                    onDecideQuoteDraft = onDecideQuoteDraft,
                    onReopenQuoteDraft = onReopenQuoteDraft,
                    onCancelQuoteDraft = onCancelQuoteDraft,
                    onDuplicateQuoteDraft = onDuplicateQuoteDraft,
                    onDeleteQuoteDraft = onDeleteQuoteDraft,
                    onNotify = onNotify
                )
            } else {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Buscar orden por código, proveedor, título o solicitante...") },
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
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("purchases_search_input")
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = statusFilter == null,
                            onClick = { statusFilter = null },
                            label = { Text("Todas (${snapshot.purchaseRequests.size})") }
                        )
                    }
                    items(PurchaseStatus.entries) { st ->
                        FilterChip(
                            selected = statusFilter == st,
                            onClick = { statusFilter = st },
                            label = { Text(st.label) }
                        )
                    }
                }

                if (criticalCount > 0) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = kalpeColors.warningContainer.copy(alpha = 0.7f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = kalpeColors.warning)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "$criticalCount producto(s) bajo stock mínimo.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            FilledTonalButton(
                                onClick = onAutoGenerateCritical,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("generate_critical_oc_button")
                            ) {
                                Text(if (existingPendingCritical != null) "Ya solicitada" else "Automática")
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (filtered.isEmpty()) {
                        item {
                            ErpEmptyState(
                                icon = Icons.Rounded.ShoppingCartCheckout,
                                title = "Sin solicitudes de compra",
                                subtitle = "Genera órdenes desde el Cotizador MRP o crea una solicitud manual para evaluarla con IA y descargar su PDF oficial."
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { req ->
                            val uncataloged = remember(req.items, productsById, productsBySku) {
                                req.parsedItems().filter { line ->
                                    (line.productId.isBlank() || productsById[line.productId] == null) &&
                                        productsBySku[line.sku.uppercase()] == null
                                }
                            }
                            val matchedMarketConn = remember(req.supplierId, req.supplierName, marketBuyerConnections) {
                                marketBuyerConnections.firstOrNull { conn ->
                                    conn.statusEnum() != MarketConnectionStatus.BLOQUEADO && (
                                        (req.supplierId.isNotBlank() && conn.localSupplierId == req.supplierId) ||
                                            conn.vendorName.equals(req.supplierName, ignoreCase = true)
                                    )
                                }
                            }
                            val existingMarketOrder = remember(req.id, marketBuyerOrders) {
                                marketBuyerOrders.firstOrNull { it.buyerPurchaseRequestId == req.id }
                            }
                            PurchaseRequestCard(
                                request = req,
                                bcvRate = bcv,
                                analyzing = analyzingRequestId == req.id,
                                uncatalogedItems = uncataloged,
                                onCatalogItem = { line -> catalogItemTarget = line },
                                onAnalyzeAi = { onAnalyzeWithAi(req) },
                                onApprove = { decisionTarget = req to true },
                                onReject = { decisionTarget = req to false },
                                onReceive = { onReceiveRequest(req, snapshot.allProducts.associateBy { it.id }) },
                                onEditPayment = { paymentTarget = req to false },
                                onEditRefund = { paymentTarget = req to true },
                                isGerencia = canApprovePurchases,
                                canReceivePurchases = canReceivePurchases,
                                canPayPurchaseOrders = canPayPurchaseOrders,
                                onGerenciaEdit = { gerenciaEditTarget = req },
                                onGerenciaDelete = { gerenciaDeleteTarget = req },
                                onSharePdf = { pdfEditorTarget = req to true },
                                onSavePdf = {
                                    pdfSaveRequest = req
                                    pdfSaveOverrides = (savedPoTemplate?.toOverrides() ?: PdfTextOverrides()).mergedWith(
                                        fallbackTitle = "ORDEN DE COMPRA",
                                        fallbackHeaderNote = company?.pdfHeaderNote.orEmpty(),
                                        fallbackFooterNote = company?.pdfFooterNote.orEmpty()
                                    )
                                    savePoPdfLauncher.launch("${req.requestCode}.pdf")
                                },
                                matchedMarketConnection = matchedMarketConn,
                                existingMarketOrder = existingMarketOrder,
                                onSendToMarket = {
                                    if (matchedMarketConn != null) onSendOrderToMarket(req, matchedMarketConn)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog && company != null) {
        CreatePurchaseRequestDialog(
            company = company,
            products = snapshot.products,
            suppliers = snapshot.suppliers,
            bcvRate = bcv,
            onDismiss = { showCreateDialog = false },
            onCreate = { title, sup, urgency, just, items ->
                onCreateRequest(company, title, sup, urgency, just, items)
                showCreateDialog = false
            }
        )
    }

    if (decisionTarget != null) {
        val (req, approve) = decisionTarget!!
        PurchaseDecisionDialog(
            request = req,
            approve = approve,
            onDismiss = { decisionTarget = null },
            onConfirm = { notes ->
                onDecideRequest(req, approve, notes)
                decisionTarget = null
            }
        )
    }

    if (paymentTarget != null) {
        val (req, focusRefund) = paymentTarget!!
        PurchasePaymentRefundDialog(
            request = req,
            bcvRate = bcv,
            initialFocusRefund = focusRefund,
            onDismiss = { paymentTarget = null },
            onSave = { method, ref, bank, date, paidAmt, refundAmt, refundRef, refundReason, refundDate ->
                onRecordPaymentAndRefund(req, method, ref, bank, date, paidAmt, refundAmt, refundRef, refundReason, refundDate)
                paymentTarget = null
            }
        )
    }

    val editReq = gerenciaEditTarget
    if (editReq != null && company != null) {
        GerenciaEditPurchaseDialog(
            request = editReq,
            company = company,
            suppliers = snapshot.suppliers,
            bcvRate = bcv,
            onDismiss = { gerenciaEditTarget = null },
            onSave = { title, sup, urg, just, items, reason ->
                onGerenciaEditRequest(editReq, company, title, sup, urg, just, items, reason)
                gerenciaEditTarget = null
            }
        )
    }

    val delReq = gerenciaDeleteTarget
    if (delReq != null) {
        GerenciaDeletePurchaseDialog(
            request = delReq,
            onDismiss = { gerenciaDeleteTarget = null },
            onConfirmDelete = { reason ->
                onGerenciaDeleteRequest(delReq, reason)
                gerenciaDeleteTarget = null
            }
        )
    }

    val pdfTarget = pdfEditorTarget
    if (pdfTarget != null && company != null) {
        val (req, _) = pdfTarget
        val initialOverrides = (savedPoTemplate?.toOverrides() ?: PdfTextOverrides()).mergedWith(
            fallbackTitle = "ORDEN DE COMPRA",
            fallbackHeaderNote = company.pdfHeaderNote,
            fallbackFooterNote = company.pdfFooterNote
        )
        PdfPreviewDialog(
            documentTitle = "Vista Previa Orden de Compra — ${req.requestCode}",
            fileName = "${req.requestCode}.pdf",
            shareSubject = "Orden de Compra ${req.requestCode}",
            initialOverrides = initialOverrides,
            buildPdf = { overrides ->
                val sup = suppliersById[req.supplierId]
                ErpPdfGenerator.buildPurchaseOrderPdf(company, req, sup, bcv, context, overrides)
            },
            onDismiss = { pdfEditorTarget = null },
            onNotify = onNotify
        )
    }

    val pendingCatalogLine = catalogItemTarget
    if (pendingCatalogLine != null && company != null) {
        var sku by remember(pendingCatalogLine) { mutableStateOf(pendingCatalogLine.sku.ifBlank { "CAT-${System.currentTimeMillis() % 10000}" }) }
        var desc by remember(pendingCatalogLine) { mutableStateOf(pendingCatalogLine.description) }
        var category by remember(pendingCatalogLine) { mutableStateOf("Suministro Comercial / RFQ") }
        var uom by remember(pendingCatalogLine) { mutableStateOf(pendingCatalogLine.uom.ifBlank { "UND" }) }
        var costText by remember(pendingCatalogLine) {
            mutableStateOf(pendingCatalogLine.unitCostUsd.takeIf { it > 0 }?.toString() ?: "")
        }
        AlertDialog(
            onDismissRequest = { catalogItemTarget = null },
            title = { Text("Agregar Ítem al Catálogo e Inventario") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Este ítem vino de una cotización/RFQ de Ventas y aún no está en el catálogo de ${company.shortName}.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("Código / SKU *") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = uom, onValueChange = { uom = it }, label = { Text("Unidad") }, singleLine = true, modifier = Modifier.weight(0.75f))
                    }
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Descripción *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Categoría") }, singleLine = true, modifier = Modifier.weight(1.2f))
                        OutlinedTextField(value = costText, onValueChange = { costText = it }, label = { Text("Costo USD") }, singleLine = true, modifier = Modifier.weight(0.9f))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onQuickCatalogProduct(
                            company.id,
                            sku.trim(),
                            desc.trim(),
                            category.trim().ifBlank { "General" },
                            uom.trim().ifBlank { "UND" },
                            costText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                        )
                        catalogItemTarget = null
                    },
                    enabled = sku.trim().isNotBlank() && desc.trim().length >= 2,
                    modifier = Modifier.testTag("confirm_quick_catalog_button")
                ) { Text("Catalogar Ítem") }
            },
            dismissButton = { TextButton(onClick = { catalogItemTarget = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun PurchaseRequestCard(
    request: PurchaseRequest,
    bcvRate: Double,
    analyzing: Boolean,
    uncatalogedItems: List<ErpLineItem> = emptyList(),
    onCatalogItem: (ErpLineItem) -> Unit = {},
    onAnalyzeAi: () -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onReceive: () -> Unit,
    onEditPayment: () -> Unit,
    onEditRefund: () -> Unit,
    isGerencia: Boolean,
    canReceivePurchases: Boolean = true,
    canPayPurchaseOrders: Boolean = true,
    onGerenciaEdit: () -> Unit,
    onGerenciaDelete: () -> Unit,
    onSharePdf: () -> Unit,
    onSavePdf: () -> Unit,
    matchedMarketConnection: MarketConnection? = null,
    existingMarketOrder: MarketOrder? = null,
    onSendToMarket: () -> Unit = {}
) {
    val status = request.statusEnum()
    val urgency = request.urgencyEnum()
    val items = remember(request.items) { request.parsedItems() }
    val uncatalogedKeys = remember(uncatalogedItems) {
        uncatalogedItems.map { "${it.productId}|${it.sku.trim().uppercase(Locale.ROOT)}|${it.description.trim().uppercase(Locale.ROOT)}" }.toSet()
    }
    var showAllItems by remember(request.id) { mutableStateOf(false) }

    val (statusBg, statusFg) = when (status) {
        PurchaseStatus.PENDIENTE -> kalpeColors.warningContainer to kalpeColors.warning
        PurchaseStatus.APROBADA -> kalpeColors.slateContainer to kalpeColors.slate
        PurchaseStatus.RECIBIDA -> kalpeColors.successContainer to kalpeColors.success
        PurchaseStatus.RECHAZADA -> kalpeColors.dangerContainer to kalpeColors.danger
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(request.requestCode, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    StatusPill(
                        label = urgency.label,
                        containerColor = if (urgency == PurchaseUrgency.CRITICA || urgency == PurchaseUrgency.ALTA) CrimsonContainer else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (urgency == PurchaseUrgency.CRITICA || urgency == PurchaseUrgency.ALTA) CrimsonDanger else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(status.label, statusBg, statusFg)
            }

            Spacer(Modifier.height(6.dp))
            Text(request.title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Proveedor: ${request.supplierName.ifBlank { "Por asignar" }} • ${formatTimestamp(request.createdAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (request.justification.isNotBlank() && !request.justification.trim().equals(request.title.trim(), ignoreCase = true)) {
                Spacer(Modifier.height(4.dp))
                Text(request.justification, style = MaterialTheme.typography.bodySmall)
            }

            Spacer(Modifier.height(8.dp))
            val visibleItems = if (showAllItems) items else items.take(4)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                visibleItems.forEach { item ->
                    val itemKey = "${item.productId}|${item.sku.trim().uppercase(Locale.ROOT)}|${item.description.trim().uppercase(Locale.ROOT)}"
                    val isUncataloged = itemKey in uncatalogedKeys
                    val displayLabel = item.description.ifBlank { item.sku }
                    val showSkuSuffix = item.sku.isNotBlank() && !displayLabel.contains(item.sku, ignoreCase = true)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (showSkuSuffix) "$displayLabel (${item.sku})" else displayLabel,
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (isUncataloged) {
                                Text(
                                    text = "Fuera de catálogo",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = kalpeColors.warning,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "${formatQty(item.quantity)} ${item.uom} (${formatUsd(item.lineTotalUsd())})",
                                style = MaterialTheme.typography.labelSmall
                            )
                            if (isUncataloged) {
                                FilledTonalButton(
                                    onClick = { onCatalogItem(item) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("catalog_rfq_item_${request.id}_${item.sku}")
                                ) {
                                    Icon(Icons.Rounded.Inventory, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Catalogar")
                                }
                            }
                        }
                    }
                }
            }
            if (items.size > 4) {
                TextButton(
                    onClick = { showAllItems = !showAllItems },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = if (showAllItems) {
                            "Mostrar menos"
                        } else {
                            val extraUncat = if (uncatalogedItems.isNotEmpty()) " (${uncatalogedItems.size} fuera de catálogo)" else ""
                            "+ Ver ${items.size - 4} ítems adicionales$extraUncat"
                        },
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Subtotal: ${formatUsd(request.subtotalUsd)}", style = MaterialTheme.typography.labelSmall)
                        Text("IVA: ${formatUsd(request.ivaUsd)}", style = MaterialTheme.typography.labelSmall)
                        Text("Retención SENIAT: -${formatUsd(request.withholdingUsd)}", style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Neto a Pagar", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${formatUsd(request.totalUsd)} (${formatBs(request.totalUsd, bcvRate)})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Comparative supplier matrix & rationale for Gerencia
            if (request.comparisonNotes.isNotBlank() || request.selectedSupplierReason.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Comparativo de Proveedores y Selección",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        if (request.selectedSupplierReason.isNotBlank()) {
                            Text(
                                text = "Motivo de elección: ${request.selectedSupplierReason}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (request.comparisonNotes.isNotBlank()) {
                            val compEntries = request.comparisonNotes.split(" | ").map { it.trim() }.filter { it.isNotBlank() }
                            if (compEntries.size > 1) {
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    compEntries.take(6).forEach { entry ->
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = entry,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    if (compEntries.size > 6) {
                                        Text(
                                            text = "+ ${compEntries.size - 6} ítem(s) comparados adicionales",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = request.comparisonNotes,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Gemini AI Decision Card
            if (request.aiRecommendation.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = kalpeColors.slateContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = kalpeColors.slate, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Dictamen IA", style = MaterialTheme.typography.titleSmall, color = kalpeColors.slate)
                            }
                            StatusPill("Puntaje ${request.aiDecisionScore}/100", EmeraldContainer, EmeraldSuccess)
                        }
                        if (request.aiRecommendedSupplier.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Proveedor óptimo: ${request.aiRecommendedSupplier}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(request.aiRecommendation, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if (request.hasPaymentInfo()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = kalpeColors.successContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.35f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val methodLabel = if (request.paymentMethod.isNotBlank()) {
                            PaymentInstrument.fromCode(request.paymentMethod).label
                        } else "Pago Proveedor"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Pago: $methodLabel",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = kalpeColors.success
                            )
                            if (request.paidAmountUsd > 0.0) {
                                Text(
                                    text = formatUsd(request.paidAmountUsd),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = kalpeColors.success
                                )
                            }
                        }
                        Text(
                            text = buildString {
                                if (request.paymentReference.isNotBlank()) append("Ref: #${request.paymentReference}")
                                if (request.paymentBank.isNotBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append(request.paymentBank)
                                }
                                if (request.paymentDate.isNotBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append(request.paymentDate)
                                }
                            }.ifBlank { "Pago registrado" },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            if (request.hasRefund()) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = kalpeColors.warningContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, AmberTertiary.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Reintegro de Dinero",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = kalpeColors.warning
                            )
                            Text(
                                text = "+${formatUsd(request.refundAmountUsd)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = kalpeColors.warning
                            )
                        }
                        Text(
                            text = buildString {
                                if (request.refundReference.isNotBlank()) append("Ref: #${request.refundReference}")
                                if (request.refundDate.isNotBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append(request.refundDate)
                                }
                                if (request.refundReason.isNotBlank()) {
                                    if (isNotEmpty()) append(" — ")
                                    append(request.refundReason)
                                }
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            if (request.approverNotes.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Nota de aprobación: ${request.approverNotes}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Payment Reference & Refund buttons (when not rejected and role allows)
            if (status != PurchaseStatus.RECHAZADA && canPayPurchaseOrders) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onEditPayment,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("purchase_payment_ref_${request.id}")
                    ) {
                        Icon(Icons.Rounded.CreditCard, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (request.hasPaymentInfo()) "Editar Pago" else "Ref. Pago")
                    }
                    OutlinedButton(
                        onClick = onEditRefund,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("purchase_refund_${request.id}")
                    ) {
                        Icon(Icons.Rounded.CurrencyExchange, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (request.hasRefund()) "Editar Reintegro" else "Reintegro")
                    }
                }
            }

            // Official OC PDF export bar (available in all statuses)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onSavePdf,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_po_pdf_${request.id}")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Guardar PDF")
                }
                OutlinedButton(
                    onClick = onSharePdf,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("share_po_pdf_${request.id}")
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Compartir Orden")
                }
            }

            Spacer(Modifier.height(10.dp))
            when (status) {
                PurchaseStatus.PENDIENTE -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = onAnalyzeAi,
                            enabled = !analyzing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("analyze_purchase_ai_${request.id}")
                        ) {
                            if (analyzing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Evaluando proveedores y logística con IA...")
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (request.aiRecommendation.isBlank()) "Evaluar con IA para Decisión" else "Re-evaluar con IA")
                            }
                        }
                        if (isGerencia) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onApprove,
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("approve_purchase_${request.id}")
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Aprobar (Gerencia)")
                                }
                                OutlinedButton(
                                    onClick = onReject,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = kalpeColors.danger),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("reject_purchase_${request.id}")
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Rechazar")
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = kalpeColors.warningContainer.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Solo Gerencia General puede aprobar o rechazar Órdenes de Compra.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = kalpeColors.warning,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                PurchaseStatus.APROBADA -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (existingMarketOrder != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = kalpeColors.successContainer.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Enviada a Kálpe Market: ${existingMarketOrder.orderCode} • ${existingMarketOrder.statusEnum().label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = kalpeColors.success,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        } else if (matchedMarketConnection != null) {
                            FilledTonalButton(
                                onClick = onSendToMarket,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("send_po_to_market_${request.id}")
                            ) {
                                Icon(Icons.Rounded.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Enviar Orden a Kálpe Market (${matchedMarketConnection.vendorName})")
                            }
                        }
                        if (canReceivePurchases) {
                            Button(
                                onClick = onReceive,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("receive_purchase_${request.id}")
                            ) {
                                Icon(Icons.Rounded.Inventory, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Recibir Mercancía e Ingresar al Kardex")
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Recepción al Kardex restringida a Gerencia, Almacén o Administración.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                else -> Unit
            }

            if (isGerencia) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onGerenciaEdit,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gerencia_edit_oc_${request.id}")
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Editar Orden")
                    }
                    OutlinedButton(
                        onClick = onGerenciaDelete,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = kalpeColors.danger),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gerencia_delete_oc_${request.id}")
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Eliminar Orden")
                    }
                }
            }
        }
    }
}

@Composable
private fun CreatePurchaseRequestDialog(
    company: Company,
    products: List<Product>,
    suppliers: List<Supplier>,
    bcvRate: Double,
    onDismiss: () -> Unit,
    onCreate: (String, Supplier?, PurchaseUrgency, String, List<Pair<Product, Double>>) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var selectedSupplier by remember { mutableStateOf(suppliers.firstOrNull()) }
    var supExpanded by remember { mutableStateOf(false) }
    var supSearch by remember { mutableStateOf("") }
    var urgency by remember { mutableStateOf(PurchaseUrgency.ALTA) }
    var justification by remember { mutableStateOf("") }

    var selectedProduct by remember { mutableStateOf(products.first()) }
    var prodExpanded by remember { mutableStateOf(false) }
    var prodSearch by remember { mutableStateOf("") }
    var qtyText by remember { mutableStateOf("10") }
    val lines = remember { mutableStateListOf<Pair<Product, Double>>() }

    val filteredSuppliers = remember(suppliers, supSearch) {
        suppliers.filter { SearchUtils.matchesNormalized(supSearch, it.name, it.rif, it.corridor, it.paymentTerms) }
    }
    val filteredProducts = remember(products, prodSearch) {
        products.filter { SearchUtils.matchesNormalized(prodSearch, it.description, it.sku, it.category, it.uom) }
    }

    val subtotal = lines.sumOf { (p, q) -> p.averageCostUsd * q }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva Solicitud (${company.prefixOc}-2026-${"%04d".format(company.nextOcNumber)})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(title, { title = it }, label = { Text("Título de la solicitud *") }, singleLine = true)
                OutlinedTextField(justification, { justification = it }, label = { Text("Justificación operativa") })

                if (suppliers.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { supExpanded = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("purchase_select_supplier_button")
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Proveedor: ${selectedSupplier?.name ?: "Buscar y seleccionar"}")
                    }
                    if (supExpanded) {
                        com.kalpe.app.ui.components.ErpSearchableSelectorDialog(
                            title = "Seleccionar Proveedor",
                            searchPlaceholder = "Buscar por nombre, RIF o zona...",
                            items = suppliers,
                            selectedKey = selectedSupplier?.id,
                            keyOf = { it.id },
                            titleOf = { it.name },
                            subtitleOf = { "${it.paymentTerms} • ${it.corridor.ifBlank { it.address.take(36) }}" },
                            badgeOf = { s ->
                                s.rif.takeIf { it.isNotBlank() }?.let {
                                    it to (com.kalpe.app.ui.theme.NavyContainer to com.kalpe.app.ui.theme.NavyPrimary)
                                }
                            },
                            searchTokensOf = { listOf(it.name, it.rif, it.corridor, it.paymentTerms, it.address) },
                            onSelect = { sup ->
                                selectedSupplier = sup
                                supExpanded = false
                            },
                            onDismiss = { supExpanded = false }
                        )
                    }
                }

                Text("Urgencia", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PurchaseUrgency.entries.forEach { u ->
                        FilterChip(
                            selected = urgency == u,
                            onClick = { urgency = u },
                            label = { Text(u.label) }
                        )
                    }
                }

                HorizontalDivider()
                OutlinedButton(
                    onClick = { prodExpanded = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("purchase_select_product_button")
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${selectedProduct.description} (${formatUsd(selectedProduct.averageCostUsd)})")
                }
                if (prodExpanded) {
                    com.kalpe.app.ui.components.ErpSearchableSelectorDialog(
                        title = "Seleccionar Producto",
                        searchPlaceholder = "Buscar por SKU, descripción o categoría...",
                        items = products,
                        selectedKey = selectedProduct.id,
                        keyOf = { it.id },
                        titleOf = { it.description },
                        subtitleOf = { "${it.sku} • ${it.category} • Stock: ${formatQty(it.currentStock)} ${it.uom}" },
                        badgeOf = { prod ->
                            formatUsd(prod.averageCostUsd) to (com.kalpe.app.ui.theme.CyanContainer to com.kalpe.app.ui.theme.CyanSecondary)
                        },
                        searchTokensOf = { listOf(it.description, it.sku, it.category, it.uom) },
                        onSelect = { prod ->
                            selectedProduct = prod
                            prodExpanded = false
                        },
                        onDismiss = { prodExpanded = false }
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(qtyText, { qtyText = it }, label = { Text("Cantidad") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(onClick = {
                        val qty = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
                        if (qty > 0.0) {
                            lines.removeAll { it.first.id == selectedProduct.id }
                            lines.add(selectedProduct to qty)
                        }
                    }) { Text("+ Ítem") }
                }

                lines.forEach { (prod, qty) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${prod.description} x ${formatQty(qty)} ${prod.uom}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = { lines.removeAll { it.first.id == prod.id } }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Quitar")
                        }
                    }
                }

                if (lines.isNotEmpty()) {
                    Text(
                        "Subtotal estimado: ${formatUsd(subtotal)} (${formatBs(subtotal, bcvRate)})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title, selectedSupplier, urgency, justification, lines.toList()) },
                enabled = title.trim().length >= 2 && lines.isNotEmpty()
            ) { Text("Crear Solicitud") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun PurchaseDecisionDialog(
    request: PurchaseRequest,
    approve: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var notes by remember {
        mutableStateOf(if (approve) "Aprobado por Gerencia" else "")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (approve) "Aprobar ${request.requestCode}" else "Rechazar ${request.requestCode}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (approve) "Esta solicitud pasará a estado APROBADA lista para recepción en almacén."
                    else "Esta solicitud se cerrará definitivamente como RECHAZADA.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones de Gerencia") }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(notes) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (approve) EmeraldSuccess else CrimsonDanger
                )
            ) { Text(if (approve) "Confirmar Aprobación" else "Confirmar Rechazo") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PurchasePaymentRefundDialog(
    request: PurchaseRequest,
    bcvRate: Double,
    initialFocusRefund: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        paymentMethod: PaymentInstrument?,
        paymentReference: String,
        paymentBank: String,
        paymentDate: String,
        paidAmountUsd: Double,
        refundAmountUsd: Double,
        refundReference: String,
        refundReason: String,
        refundDate: String
    ) -> Unit
) {
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var method by remember {
        mutableStateOf(
            if (request.paymentMethod.isNotBlank()) PaymentInstrument.fromCode(request.paymentMethod)
            else PaymentInstrument.TRANSFERENCIA
        )
    }
    var paymentRef by remember { mutableStateOf(request.paymentReference) }
    var paymentBank by remember { mutableStateOf(request.paymentBank) }
    var paymentDate by remember { mutableStateOf(request.paymentDate.ifBlank { today }) }
    var paidAmountText by remember {
        mutableStateOf(
            if (request.paidAmountUsd > 0.0) String.format(Locale.US, "%.2f", request.paidAmountUsd)
            else String.format(Locale.US, "%.2f", request.totalUsd)
        )
    }

    var refundAmountText by remember {
        mutableStateOf(if (request.refundAmountUsd > 0.0) String.format(Locale.US, "%.2f", request.refundAmountUsd) else "")
    }
    var refundRef by remember { mutableStateOf(request.refundReference) }
    var refundReason by remember { mutableStateOf(request.refundReason) }
    var refundDate by remember { mutableStateOf(request.refundDate.ifBlank { today }) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initialFocusRefund) "Reintegro de Dinero — ${request.requestCode}"
                else "Pago al Proveedor y Reintegro — ${request.requestCode}"
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${request.supplierName} • Total: ${formatUsd(request.totalUsd)} (${formatBs(request.totalUsd, bcvRate)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text("1. Forma de Pago al Proveedor", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaymentInstrument.entries.forEach { inst ->
                        FilterChip(
                            selected = method == inst,
                            onClick = { method = inst },
                            label = { Text(inst.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = paymentRef,
                    onValueChange = { paymentRef = it },
                    label = { Text("N° Referencia / Comprobante / Lote Tarjeta") },
                    placeholder = { Text("Ej. 00489210 / Pago Móvil / POS #441") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("oc_payment_reference_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = paymentBank,
                        onValueChange = { paymentBank = it },
                        label = { Text("Banco / Tarjeta") },
                        placeholder = { Text("Banesco / Mercantil / TDD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = paymentDate,
                        onValueChange = { paymentDate = it },
                        label = { Text("Fecha Pago") },
                        singleLine = true,
                        modifier = Modifier.weight(0.85f)
                    )
                }
                OutlinedTextField(
                    value = paidAmountText,
                    onValueChange = { paidAmountText = it },
                    label = { Text("Monto Pagado (USD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Text("2. Reintegro de Plata (Devolución / Nota de Crédito)", style = MaterialTheme.typography.titleSmall, color = kalpeColors.warning)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = refundAmountText,
                        onValueChange = { refundAmountText = it },
                        label = { Text("Monto Reintegro USD") },
                        placeholder = { Text("0.00") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("oc_refund_amount_input")
                    )
                    OutlinedTextField(
                        value = refundDate,
                        onValueChange = { refundDate = it },
                        label = { Text("Fecha Reint.") },
                        singleLine = true,
                        modifier = Modifier.weight(0.85f)
                    )
                }
                OutlinedTextField(
                    value = refundRef,
                    onValueChange = { refundRef = it },
                    label = { Text("Referencia del Reintegro / Transferencia") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = refundReason,
                    onValueChange = { refundReason = it },
                    label = { Text("Motivo del Reintegro") },
                    placeholder = { Text("Ej. Sobrante facturado, producto devuelto, descuento posterior") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val paid = paidAmountText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    val refund = refundAmountText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    onSave(
                        method,
                        paymentRef,
                        paymentBank,
                        paymentDate,
                        paid,
                        refund,
                        refundRef,
                        refundReason,
                        if (refund > 0.0 || refundRef.isNotBlank()) refundDate else ""
                    )
                },
                modifier = Modifier.testTag("save_oc_payment_refund_button")
            ) {
                Text("Guardar Registro")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

