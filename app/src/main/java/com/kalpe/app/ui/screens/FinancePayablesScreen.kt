package com.kalpe.app.ui.screens

import com.kalpe.app.ui.components.spotlightTarget

import com.kalpe.app.ui.theme.kalpeColors
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.content.Intent
import androidx.core.content.FileProvider
import com.kalpe.app.data.exporter.ExportFormat
import com.kalpe.app.data.exporter.UniversalExporter
import com.kalpe.app.data.fiscal.SeniatFiscalExporter
import com.kalpe.app.data.model.AccountingEntry
import com.kalpe.app.data.model.AccountingEntryType
import com.kalpe.app.data.model.ClientInvoice
import com.kalpe.app.data.model.ClientInvoiceStatus
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.CompanyFixedAsset
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.ErpUserRole
import com.kalpe.app.data.model.FixedAssetStatus
import com.kalpe.app.data.model.InvoiceStatus
import com.kalpe.app.data.model.InvoiceWorkflowStage
import com.kalpe.app.data.model.PaymentInstrument
import com.kalpe.app.data.model.PdfTextOverrides
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.SalesOpportunity
import com.kalpe.app.data.model.SalesStage
import com.kalpe.app.data.model.SupplierPriceEntry
import com.kalpe.app.data.model.VendorInvoice
import com.kalpe.app.data.model.Worker
import com.kalpe.app.data.network.BcvRateService
import com.kalpe.app.data.pdf.DepartmentPdfGenerator
import com.kalpe.app.data.pdf.ErpPdfGenerator
import com.kalpe.app.data.util.SearchUtils
import java.io.File
import java.util.Locale
import com.kalpe.app.ui.components.ErpEmptyState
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
import com.kalpe.app.ui.theme.NavyPrimary
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot

private enum class InvoiceFilter(val label: String) {
    ALL("Todas"),
    PENDIENTE("Pendientes"),
    ABONADA("Abonadas"),
    PAGADA("Pagadas"),
    ANULADA("Anuladas")
}

/**
 * Administración y Contabilidad:
 * - Tab 0: Cuentas por Pagar (CxP)
 * - Tab 1: Portal SENIAT (Retenciones IVA PDF, TXT y Libro de Compras)
 * - Tab 2: Facturación a Clientes (Ventas aprobadas / Facturación independiente y CxC)
 * - Tab 3: Contabilidad / Libro de Ingresos y Egresos (USD y Bs a tasa BCV)
 *
 * Equipo / Seguridad / Auditoría vive ahora en su módulo independiente (TeamAuditScreen).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FinancePayablesScreen(
    snapshot: ErpWorkspaceSnapshot,
    activeRole: ErpUserRole,
    canPayInvoices: Boolean = activeRole.canPayInvoices,
    onCreateInvoice: (
        company: Company,
        purchaseRequestId: String,
        purchaseRequestCode: String,
        supplierId: String,
        supplierName: String,
        supplierRif: String,
        invoiceNumber: String,
        controlNumber: String,
        issueDate: String,
        dueDate: String,
        subtotalUsd: Double,
        applyIva: Boolean,
        withholdingPercentOverride: Int?,
        bcvRate: Double,
        notes: String,
        existingInvoiceCount: Int,
        editableLineItems: List<ErpLineItem>,
        products: List<Product>,
        existingPrices: List<SupplierPriceEntry>
    ) -> Unit,
    onSubmitPaymentRequest: (VendorInvoice, Double, String) -> Unit = { _, _, _ -> },
    onRegisterPayment: (VendorInvoice, Double, String, String, String, String, Double) -> Unit,
    onMarkRetencionSent: (VendorInvoice, String, List<String>) -> Unit = { _, _, _ -> },
    onRegisterRefund: (VendorInvoice, Double, String, String) -> Unit = { _, _, _, _ -> },
    onVoidInvoice: (VendorInvoice, String) -> Unit = { _, _ -> },
    onDeleteInvoice: (VendorInvoice) -> Unit,
    onCreateClientInvoice: (
        company: Company,
        salesOpportunityId: String,
        salesProposalCode: String,
        clientName: String,
        clientRif: String,
        issueDate: String,
        dueDate: String,
        items: List<ErpLineItem>,
        subtotalOverrideUsd: Double?,
        applyIva: Boolean,
        bcvRate: Double,
        notes: String,
        existingInvoiceCount: Int
    ) -> Unit,
    onRegisterClientInvoiceCollection: (
        invoice: ClientInvoice,
        amountUsd: Double,
        paymentMethod: PaymentInstrument,
        paymentRef: String,
        notes: String,
        bcvRate: Double
    ) -> Unit,
    onVoidClientInvoice: (ClientInvoice, String) -> Unit,
    onDeleteClientInvoice: (ClientInvoice) -> Unit,
    onSaveAccountingEntry: (
        existingId: String?,
        companyId: String,
        entryDate: String,
        entryType: AccountingEntryType,
        category: String,
        concept: String,
        documentRef: String,
        paymentMethod: PaymentInstrument,
        amountUsd: Double,
        bcvRate: Double,
        linkedServiceId: String,
        notes: String
    ) -> Unit,
    onDeleteAccountingEntry: (String) -> Unit,
    onSaveFixedAsset: (
        existingId: String?,
        companyId: String,
        assetCode: String,
        name: String,
        category: String,
        locationArea: String,
        assignedResponsible: String,
        brandModelSerial: String,
        acquisitionDate: String,
        acquisitionCostUsd: Double,
        status: FixedAssetStatus,
        notes: String,
        vehiclePlate: String,
        vehicleType: String,
        vehicleBrand: String,
        vehicleModel: String,
        vehicleYear: String,
        vehicleColor: String,
        defaultDriverName: String,
        currentOdometerKm: Double,
        insuranceExpiryDate: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onDeleteFixedAsset: (String) -> Unit = {},
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val company = snapshot.activeCompany
    val bcv = snapshot.settings.bcvRate

    var selectedTab by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf(InvoiceFilter.ALL) }
    var invoiceSearch by remember { mutableStateOf("") }
    var selectedPeriod by remember { mutableStateOf<String?>(null) }
    var accountingFilter by remember { mutableStateOf<AccountingEntryType?>(null) }

    var showCreateInvoiceDialog by remember { mutableStateOf(false) }
    var requestPayInvoice by remember { mutableStateOf<VendorInvoice?>(null) }
    var payingInvoice by remember { mutableStateOf<VendorInvoice?>(null) }
    var emailRetencionInvoice by remember { mutableStateOf<VendorInvoice?>(null) }
    var refundingInvoice by remember { mutableStateOf<VendorInvoice?>(null) }
    var voidVendorInvoiceTarget by remember { mutableStateOf<VendorInvoice?>(null) }

    var showClientInvoiceDialog by remember { mutableStateOf(false) }
    var presetSalesOppForInvoice by remember { mutableStateOf<SalesOpportunity?>(null) }
    var collectingClientInvoice by remember { mutableStateOf<ClientInvoice?>(null) }
    var previewClientInvoice by remember { mutableStateOf<ClientInvoice?>(null) }
    var voidClientInvoiceTarget by remember { mutableStateOf<ClientInvoice?>(null) }

    var showAccountingDialog by remember { mutableStateOf(false) }
    var editingAccounting by remember { mutableStateOf<AccountingEntry?>(null) }

    var showFixedAssetDialog by remember { mutableStateOf(false) }
    var editingFixedAsset by remember { mutableStateOf<CompanyFixedAsset?>(null) }
    var deleteFixedAssetTarget by remember { mutableStateOf<CompanyFixedAsset?>(null) }
    var showFixedAssetsExportDialog by remember { mutableStateOf(false) }
    var fixedAssetsPdfPreview by remember { mutableStateOf<Triple<String, String, Pair<List<String>, List<List<String>>>>?>(null) }

    var seniatPdfPreviewInvoice by remember { mutableStateOf<VendorInvoice?>(null) }
    var exportPreviewPayload by remember { mutableStateOf<ExportPreviewPayload?>(null) }

    val openInvoices = snapshot.vendorInvoices.filter {
        it.status != InvoiceStatus.PAGADA.code && it.status != InvoiceStatus.ANULADA.code
    }
    val pendingBalanceUsd = openInvoices.sumOf { it.remainingUsd() }
    val totalRetainedUsd = snapshot.vendorInvoices
        .filter { it.status != InvoiceStatus.ANULADA.code }
        .sumOf { it.withholdingUsd }
    val paidCount = snapshot.vendorInvoices.count { it.status == InvoiceStatus.PAGADA.code }

    Scaffold(
        floatingActionButton = {
            if (company != null) {
                when (selectedTab) {
                    0, 1 -> FloatingActionButton(
                        onClick = { showCreateInvoiceDialog = true },
                        containerColor = NavyPrimary,
                        contentColor = Color.White,
                        modifier = Modifier
                            .testTag("add_vendor_invoice_fab")
                            .spotlightTarget("finance_add_fab")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Registrar Factura Proveedor")
                    }

                    2 -> FloatingActionButton(
                        onClick = {
                            presetSalesOppForInvoice = null
                            showClientInvoiceDialog = true
                        },
                        containerColor = NavyPrimary,
                        contentColor = Color.White,
                        modifier = Modifier
                            .testTag("add_client_invoice_fab")
                            .spotlightTarget("finance_add_fab")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Emitir Factura a Cliente")
                    }

                    3 -> FloatingActionButton(
                        onClick = {
                            editingAccounting = null
                            showAccountingDialog = true
                        },
                        containerColor = NavyPrimary,
                        contentColor = Color.White,
                        modifier = Modifier
                            .testTag("add_accounting_entry_fab")
                            .spotlightTarget("finance_add_fab")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Nuevo Asiento Contable")
                    }

                    4 -> FloatingActionButton(
                        onClick = {
                            editingFixedAsset = null
                            showFixedAssetDialog = true
                        },
                        containerColor = NavyPrimary,
                        contentColor = Color.White,
                        modifier = Modifier
                            .testTag("add_fixed_asset_fab")
                            .spotlightTarget("finance_add_fab")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Registrar Mobiliario o Equipo")
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 8.dp,
                modifier = Modifier.spotlightTarget("finance_tabs_bar")
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Cuentas por Pagar (${openInvoices.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("finance_tab_cxp")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("SENIAT", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("finance_tab_seniat")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Facturación a Clientes (${snapshot.clientInvoices.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("finance_tab_client_billing")
                )
                Tab(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    text = { Text("Libro Contable (${snapshot.accountingEntries.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("finance_tab_accounting")
                )
                Tab(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    text = { Text("Mobiliario y Equipos (${snapshot.companyFixedAssets.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("finance_tab_fixed_assets")
                )
            }

            when (selectedTab) {
                0 -> {
                    val filtered = remember(snapshot.vendorInvoices, filter, invoiceSearch) {
                        val byStatus = when (filter) {
                            InvoiceFilter.ALL -> snapshot.vendorInvoices
                            InvoiceFilter.PENDIENTE -> snapshot.vendorInvoices.filter { it.statusEnum() == InvoiceStatus.PENDIENTE }
                            InvoiceFilter.ABONADA -> snapshot.vendorInvoices.filter { it.statusEnum() == InvoiceStatus.ABONADA }
                            InvoiceFilter.PAGADA -> snapshot.vendorInvoices.filter { it.statusEnum() == InvoiceStatus.PAGADA }
                            InvoiceFilter.ANULADA -> snapshot.vendorInvoices.filter { it.statusEnum() == InvoiceStatus.ANULADA }
                        }
                        byStatus.filter { inv ->
                            SearchUtils.matchesNormalized(
                                invoiceSearch,
                                inv.invoiceNumber,
                                inv.controlNumber,
                                inv.supplierName,
                                inv.supplierRif,
                                inv.purchaseRequestCode,
                                inv.notes,
                                inv.withholdingVoucherNo
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                KpiCard(
                                    title = "Saldo Cuentas por Pagar",
                                    value = formatUsd(pendingBalanceUsd),
                                    subtitle = formatBs(pendingBalanceUsd, bcv),
                                    icon = Icons.Rounded.AccountBalance,
                                    accentColor = if (pendingBalanceUsd > 0.0) kalpeColors.danger else kalpeColors.success,
                                    modifier = Modifier.weight(1f)
                                )
                                KpiCard(
                                    title = "IVA Retenido SENIAT",
                                    value = formatUsd(totalRetainedUsd),
                                    subtitle = "$paidCount pagadas • ${openInvoices.size} abiertas",
                                    icon = Icons.Rounded.ReceiptLong,
                                    accentColor = kalpeColors.slate,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        item {
                            OutlinedTextField(
                                value = invoiceSearch,
                                onValueChange = { invoiceSearch = it },
                                placeholder = { Text("Buscar factura, proveedor, RIF, orden de compra o comprobante...") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (invoiceSearch.isNotBlank()) {
                                        IconButton(onClick = { invoiceSearch = "" }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda")
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("finance_cxp_search_input")
                            )
                        }

                        item {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                InvoiceFilter.entries.forEach { f ->
                                    FilterChip(
                                        selected = filter == f,
                                        onClick = { filter = f },
                                        label = { Text(f.label) }
                                    )
                                }
                            }
                        }

                        if (filtered.isEmpty()) {
                            item {
                                ErpEmptyState(
                                    icon = Icons.Rounded.ReceiptLong,
                                    title = "Sin facturas en este filtro",
                                    subtitle = "Pulsa el botón + para registrar una factura de proveedor o vincularla a una Orden de Compra."
                                )
                            }
                        } else {
                            items(filtered, key = { it.id }) { inv ->
                                VendorInvoiceCard(
                                    invoice = inv,
                                    bcvRate = bcv,
                                    activeRole = activeRole,
                                    canPayInvoices = canPayInvoices,
                                    onRequestPaymentClick = { requestPayInvoice = inv },
                                    onPayClick = { payingInvoice = inv },
                                    onSendRetencionClick = { emailRetencionInvoice = inv },
                                    onRefundClick = { refundingInvoice = inv },
                                    onSaveSeniatPdf = {
                                        if (company != null) seniatPdfPreviewInvoice = inv
                                    },
                                    onShareSeniatPdf = {
                                        if (company != null) seniatPdfPreviewInvoice = inv
                                    },
                                    onVoidClick = { voidVendorInvoiceTarget = inv },
                                    onDeleteClick = { onDeleteInvoice(inv) }
                                )
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                1 -> {
                    val availablePeriods = remember(snapshot.vendorInvoices) {
                        snapshot.vendorInvoices
                            .mapNotNull { inv -> inv.issueDate.take(7).takeIf { it.length == 7 && it[4] == '-' } }
                            .distinct()
                            .sortedDescending()
                    }
                    val periodInvoices = remember(snapshot.vendorInvoices, selectedPeriod) {
                        if (selectedPeriod == null) snapshot.vendorInvoices
                        else snapshot.vendorInvoices.filter { it.issueDate.startsWith(selectedPeriod!!) }
                    }
                    val seniatInvoices = remember(periodInvoices) {
                        periodInvoices.filter { it.hasSeniatWithholding() }
                    }
                    val periodRetainedUsd = seniatInvoices.sumOf { it.withholdingUsd }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = kalpeColors.slateContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.FactCheck, contentDescription = null, tint = kalpeColors.slate)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "Portal SENIAT TXT & Libro de Compras",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = kalpeColors.navy
                                        )
                                    }
                                    Text(
                                        "IVA Retenido (${selectedPeriod ?: "Todos los períodos"}): ${formatUsd(periodRetainedUsd)} (${formatBs(periodRetainedUsd, bcv)}) en ${seniatInvoices.size} comprobantes • ${periodInvoices.size} facturas.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (availablePeriods.isNotEmpty()) {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            FilterChip(
                                                selected = selectedPeriod == null,
                                                onClick = { selectedPeriod = null },
                                                label = { Text("Todos") }
                                            )
                                            availablePeriods.forEach { ym ->
                                                FilterChip(
                                                    selected = selectedPeriod == ym,
                                                    onClick = { selectedPeriod = ym },
                                                    label = { Text(ym) }
                                                )
                                            }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        fun openSeniatTxtPreview() {
                                            val comp = company ?: return
                                            val (count, bytes) = SeniatFiscalExporter.buildSeniatIvaTxt(comp, periodInvoices, selectedPeriod)
                                            if (count == 0) {
                                                onNotify("No hay retenciones IVA en el período seleccionado para generar el TXT.")
                                                return
                                            }
                                            val periodTag = selectedPeriod ?: "TODOS"
                                            val fileName = "Retenciones_IVA_SENIAT_${comp.shortName}_$periodTag.txt"
                                            val (h, r) = SeniatFiscalExporter.buildSeniatTxtPreviewTable(comp, periodInvoices, selectedPeriod)
                                            exportPreviewPayload = ExportPreviewPayload(
                                                title = "Archivo TXT SENIAT ($count retenciones)",
                                                subtitle = "Providencia 0049 • Período: $periodTag",
                                                fileName = fileName,
                                                mimeType = "text/plain",
                                                bytes = bytes,
                                                sheets = listOf(ExportPreviewSheet("SENIAT TXT", h, r)),
                                                onShare = {
                                                    SeniatFiscalExporter.shareFile(
                                                        context = context,
                                                        fileName = fileName,
                                                        mimeType = "text/plain",
                                                        bytes = bytes,
                                                        subject = "Retenciones IVA SENIAT ${comp.shortName}"
                                                    )
                                                }
                                            )
                                        }
                                        Button(
                                            onClick = { openSeniatTxtPreview() },
                                            enabled = company != null && seniatInvoices.isNotEmpty(),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("export_seniat_txt_button")
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Vista Previa TXT SENIAT")
                                        }
                                        IconButton(
                                            onClick = { openSeniatTxtPreview() },
                                            enabled = company != null && seniatInvoices.isNotEmpty(),
                                            modifier = Modifier.testTag("share_seniat_txt_button")
                                        ) {
                                            Icon(Icons.Rounded.Share, contentDescription = "Vista previa y compartir TXT SENIAT")
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        fun openPurchaseBookPreview() {
                                            val comp = company ?: return
                                            val (count, bytes) = SeniatFiscalExporter.buildPurchaseBookCsv(comp, periodInvoices, selectedPeriod)
                                            val periodTag = selectedPeriod ?: "TODOS"
                                            val fileName = "Libro_Compras_${comp.shortName}_$periodTag.csv"
                                            val (h, r) = SeniatFiscalExporter.buildPurchaseBookPreviewTable(periodInvoices, selectedPeriod)
                                            exportPreviewPayload = ExportPreviewPayload(
                                                title = "Libro de Compras CSV ($count facturas)",
                                                subtitle = "Período: $periodTag • ${comp.shortName}",
                                                fileName = fileName,
                                                mimeType = "text/csv",
                                                bytes = bytes,
                                                sheets = listOf(ExportPreviewSheet("Libro de Compras", h, r)),
                                                onShare = {
                                                    SeniatFiscalExporter.shareFile(
                                                        context = context,
                                                        fileName = fileName,
                                                        mimeType = "text/csv",
                                                        bytes = bytes,
                                                        subject = "Libro de Compras ${comp.shortName}"
                                                    )
                                                }
                                            )
                                        }
                                        FilledTonalButton(
                                            onClick = { openPurchaseBookPreview() },
                                            enabled = company != null && periodInvoices.isNotEmpty(),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("export_purchase_book_csv_button")
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Vista Previa Libro CSV")
                                        }
                                        IconButton(
                                            onClick = { openPurchaseBookPreview() },
                                            enabled = company != null && periodInvoices.isNotEmpty(),
                                            modifier = Modifier.testTag("share_purchase_book_csv_button")
                                        ) {
                                            Icon(Icons.Rounded.Share, contentDescription = "Vista previa y compartir Libro de Compras CSV")
                                        }
                                    }
                                }
                            }
                        }

                        if (seniatInvoices.isEmpty()) {
                            item {
                                ErpEmptyState(
                                    icon = Icons.Rounded.PictureAsPdf,
                                    title = "Sin comprobantes de retención",
                                    subtitle = "Registra una factura con IVA y retención 75% o 100% para generar el Comprobante SENIAT oficial en PDF y TXT."
                                )
                            }
                        } else {
                            items(seniatInvoices, key = { it.id }) { inv ->
                                SeniatVoucherCard(
                                    invoice = inv,
                                    onSavePdf = {
                                        if (company != null) seniatPdfPreviewInvoice = inv
                                    },
                                    onSharePdf = {
                                        if (company != null) seniatPdfPreviewInvoice = inv
                                    }
                                )
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                2 -> {
                    ClientBillingTabContent(
                        clientInvoices = snapshot.clientInvoices,
                        salesOpportunities = snapshot.salesOpportunities,
                        bcvRate = bcv,
                        onBillWonOpportunity = { opp ->
                            presetSalesOppForInvoice = opp
                            showClientInvoiceDialog = true
                        },
                        onCreateStandalone = {
                            presetSalesOppForInvoice = null
                            showClientInvoiceDialog = true
                        },
                        onCollect = { inv -> collectingClientInvoice = inv },
                        onPreviewPdf = { inv -> previewClientInvoice = inv },
                        onVoid = { inv -> voidClientInvoiceTarget = inv },
                        onDelete = onDeleteClientInvoice
                    )
                }

                3 -> {
                    AccountingLedgerTabContent(
                        entries = snapshot.accountingEntries,
                        bcvRate = bcv,
                        filter = accountingFilter,
                        onFilterChange = { accountingFilter = it },
                        onEdit = { entry ->
                            editingAccounting = entry
                            showAccountingDialog = true
                        },
                        onDelete = onDeleteAccountingEntry
                    )
                }

                4 -> {
                    FixedAssetsTabContent(
                        assets = snapshot.companyFixedAssets,
                        bcvRate = bcv,
                        onAdd = {
                            editingFixedAsset = null
                            showFixedAssetDialog = true
                        },
                        onEdit = { asset ->
                            editingFixedAsset = asset
                            showFixedAssetDialog = true
                        },
                        onDelete = { asset -> deleteFixedAssetTarget = asset },
                        onExport = { showFixedAssetsExportDialog = true }
                    )
                }
            }
        }
    }

    if (showCreateInvoiceDialog && company != null) {
        VendorInvoiceCreateDialog(
            company = company,
            suppliers = snapshot.suppliers,
            purchaseRequests = snapshot.purchaseRequests,
            bcvRate = bcv,
            existingInvoiceCount = snapshot.vendorInvoices.size,
            onDismiss = { showCreateInvoiceDialog = false },
            onSave = { prId, prCode, supId, supName, supRif, invNo, ctrlNo, issue, due, sub, iva, whPct, notes, editedLines ->
                onCreateInvoice(
                    company, prId, prCode, supId, supName, supRif, invNo, ctrlNo,
                    issue, due, sub, iva, whPct, bcv, notes, snapshot.vendorInvoices.size,
                    editedLines, snapshot.products, snapshot.supplierPrices
                )
                showCreateInvoiceDialog = false
            }
        )
    }

    val targetReqPay = requestPayInvoice
    if (targetReqPay != null) {
        val effBcv = targetReqPay.bcvRate.takeIf { it > 0.0 } ?: bcv
        var bsText by remember(targetReqPay.id) {
            mutableStateOf(String.format(Locale.US, "%.2f", targetReqPay.remainingUsd() * effBcv))
        }
        var reqNotes by remember(targetReqPay.id) {
            mutableStateOf("Solicitud de pago en Bs. enviada por Administración a Gerencia (${targetReqPay.invoiceNumber}).")
        }
        AlertDialog(
            onDismissRequest = { requestPayInvoice = null },
            title = { Text("Solicitud de Pago a Gerencia") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${targetReqPay.invoiceNumber} • ${targetReqPay.supplierName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = buildString {
                            append("Neto a pagar: ${formatUsd(targetReqPay.remainingUsd())}")
                            if (targetReqPay.hasSeniatWithholding()) {
                                append(" (Retención IVA ${targetReqPay.withholdingPercent}% aplicada: -${formatUsd(targetReqPay.withholdingUsd)})")
                            } else {
                                append(" (Sin retención IVA)")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = bsText,
                        onValueChange = { bsText = it },
                        label = { Text("Monto solicitado en Bs. (BCV ${String.format(Locale.US, "%.2f", effBcv)}) *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reqNotes,
                        onValueChange = { reqNotes = it },
                        label = { Text("Instrucciones de pago / Datos bancarios proveedor") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                val bsVal = bsText.replace(',', '.').toDoubleOrNull() ?: (targetReqPay.remainingUsd() * effBcv)
                Button(
                    onClick = {
                        onSubmitPaymentRequest(targetReqPay, bsVal, reqNotes.trim())
                        requestPayInvoice = null
                    },
                    enabled = bsVal > 0.0
                ) { Text("Enviar a Gerencia") }
            },
            dismissButton = { TextButton(onClick = { requestPayInvoice = null }) { Text("Cancelar") } }
        )
    }

    val targetPay = payingInvoice
    if (targetPay != null) {
        InvoicePaymentDialog(
            invoice = targetPay,
            bcvRate = bcv,
            onDismiss = { payingInvoice = null },
            onConfirmPayment = { amt, method, ref, notes, proofRef, bsAmt ->
                onRegisterPayment(targetPay, amt, method, ref, notes, proofRef, bsAmt)
                payingInvoice = null
            }
        )
    }

    val targetEmailRet = emailRetencionInvoice
    if (targetEmailRet != null && company != null) {
        val supObj = snapshot.suppliers.firstOrNull {
            it.id == targetEmailRet.supplierId || it.name.equals(targetEmailRet.supplierName, ignoreCase = true)
        }
        var emailsInput by remember(targetEmailRet.id) {
            mutableStateOf(supObj?.allEmails()?.joinToString(", ").orEmpty())
        }
        var voucherInput by remember(targetEmailRet.id) {
            mutableStateOf(targetEmailRet.withholdingVoucherNo)
        }
        AlertDialog(
            onDismissRequest = { emailRetencionInvoice = null },
            title = { Text("Emitir Retención y Notificar Proveedor") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${targetEmailRet.invoiceNumber} • ${targetEmailRet.supplierName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Pago registrado: Bs. ${String.format(Locale.US, "%,.2f", targetEmailRet.paymentBsAmount.takeIf { it > 0 } ?: (targetEmailRet.paidUsd * targetEmailRet.bcvRate))} • Comprobante: ${targetEmailRet.paymentProofRef.ifBlank { targetEmailRet.lastPaymentRef }}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (targetEmailRet.hasSeniatWithholding()) {
                        OutlinedTextField(
                            value = voucherInput,
                            onValueChange = { voucherInput = it },
                            label = { Text("N° Comprobante Retención SENIAT") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text("Esta factura no aplica retención IVA; se notificará el comprobante de pago.", style = MaterialTheme.typography.labelSmall, color = kalpeColors.warning)
                    }
                    OutlinedTextField(
                        value = emailsInput,
                        onValueChange = { emailsInput = it },
                        label = { Text("Correos destinatarios del proveedor (separados por coma) *") },
                        placeholder = { Text("cobranzas@proveedor.com, admin@proveedor.com") },
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("retencion_emails_input")
                    )
                }
            },
            confirmButton = {
                val parsedEmails = emailsInput.split(',', ';', ' ', '\n')
                    .map { it.trim() }
                    .filter { it.contains("@") }
                    .distinct()
                Button(
                    onClick = {
                        val finalInv = targetEmailRet.copy(withholdingVoucherNo = voucherInput.trim())
                        runCatching {
                            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                            val pdfBytes = if (finalInv.hasSeniatWithholding()) {
                                ErpPdfGenerator.buildSeniatWithholdingPdf(company, finalInv, context)
                            } else null
                            val pdfFile = if (pdfBytes != null) {
                                File(dir, "Retencion_SENIAT_${finalInv.withholdingVoucherNo.ifBlank { finalInv.invoiceNumber }}.pdf").apply {
                                    writeBytes(pdfBytes)
                                }
                            } else null
                            val bsFmt = String.format(Locale.US, "%,.2f", finalInv.paymentBsAmount.takeIf { it > 0.0 } ?: (finalInv.paidUsd * finalInv.bcvRate))
                            val body = buildString {
                                appendLine("Estimados ${finalInv.supplierName},")
                                appendLine()
                                appendLine("Por medio de la presente, ${company.name} (RIF ${company.rif}) le notifica el pago de la factura N° ${finalInv.invoiceNumber}:")
                                appendLine("• Monto pagado: Bs. $bsFmt (${formatUsd(finalInv.paidUsd)})")
                                appendLine("• Comprobante / Referencia: ${finalInv.paymentProofRef.ifBlank { finalInv.lastPaymentRef }}")
                                if (finalInv.hasSeniatWithholding()) {
                                    appendLine("• Comprobante de Retención IVA SENIAT (${finalInv.withholdingPercent}%): ${finalInv.withholdingVoucherNo} por ${formatUsd(finalInv.withholdingUsd)} adjunto en PDF.")
                                }
                                appendLine()
                                appendLine("Saludos cordiales,")
                                appendLine("Administración — ${company.shortName}")
                            }
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = if (pdfFile != null) "application/pdf" else "message/rfc822"
                                putExtra(Intent.EXTRA_EMAIL, parsedEmails.toTypedArray())
                                putExtra(
                                    Intent.EXTRA_SUBJECT,
                                    if (finalInv.hasSeniatWithholding()) {
                                        "Notificación de Pago y Retención IVA ${finalInv.withholdingVoucherNo} — Factura ${finalInv.invoiceNumber} (${company.shortName})"
                                    } else {
                                        "Comprobante de Pago Factura ${finalInv.invoiceNumber} — ${company.shortName}"
                                    }
                                )
                                putExtra(Intent.EXTRA_TEXT, body)
                                if (pdfFile != null) {
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                            }
                            val chooser = Intent.createChooser(intent, "Enviar comprobante a ${parsedEmails.size} correo(s)").apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(chooser)
                        }
                        onMarkRetencionSent(finalInv, voucherInput.trim(), parsedEmails)
                        emailRetencionInvoice = null
                    },
                    enabled = parsedEmails.isNotEmpty(),
                    modifier = Modifier.testTag("confirm_send_retencion_email_button")
                ) {
                    Text("Enviar Correo (${parsedEmails.size})")
                }
            },
            dismissButton = { TextButton(onClick = { emailRetencionInvoice = null }) { Text("Cancelar") } }
        )
    }

    val targetRefund = refundingInvoice
    if (targetRefund != null) {
        InvoiceRefundDialog(
            invoice = targetRefund,
            bcvRate = bcv,
            onDismiss = { refundingInvoice = null },
            onConfirmRefund = { amt, ref, reason ->
                onRegisterRefund(targetRefund, amt, ref, reason)
                refundingInvoice = null
            }
        )
    }

    if (showClientInvoiceDialog && company != null) {
        val wonOpportunities = remember(snapshot.salesOpportunities) {
            snapshot.salesOpportunities.filter { it.stageEnum() == SalesStage.GANADO }
        }
        ClientInvoiceCreateDialog(
            company = company,
            wonOpportunities = wonOpportunities,
            initialOpportunity = presetSalesOppForInvoice,
            clients = snapshot.clients,
            bcvRate = bcv,
            onDismiss = {
                showClientInvoiceDialog = false
                presetSalesOppForInvoice = null
            },
            onCreate = { oppId, oppCode, cName, cRif, issue, due, items, subOverride, applyIva, notes ->
                onCreateClientInvoice(
                    company,
                    oppId,
                    oppCode,
                    cName,
                    cRif,
                    issue,
                    due,
                    items,
                    subOverride,
                    applyIva,
                    bcv,
                    notes,
                    snapshot.clientInvoices.size
                )
                showClientInvoiceDialog = false
                presetSalesOppForInvoice = null
            }
        )
    }

    val targetCollect = collectingClientInvoice
    if (targetCollect != null) {
        ClientInvoiceCollectionDialog(
            invoice = targetCollect,
            bcvRate = bcv,
            onDismiss = { collectingClientInvoice = null },
            onConfirm = { amtUsd, method, ref, notes ->
                onRegisterClientInvoiceCollection(targetCollect, amtUsd, method, ref, notes, bcv)
                collectingClientInvoice = null
            }
        )
    }

    val targetPreview = previewClientInvoice
    if (targetPreview != null && company != null) {
        PdfPreviewDialog(
            documentTitle = "Factura ${targetPreview.invoiceNumber} — ${targetPreview.clientName}",
            fileName = "${targetPreview.invoiceNumber}.pdf",
            shareSubject = "Factura Comercial ${targetPreview.invoiceNumber} — ${company.shortName}",
            buildPdf = { ov ->
                DepartmentPdfGenerator.buildClientInvoicePdf(company, targetPreview, bcv, context, ov)
            },
            onNotify = onNotify,
            onDismiss = { previewClientInvoice = null }
        )
    }

    val targetVoidClient = voidClientInvoiceTarget
    if (targetVoidClient != null) {
        var voidReason by remember(targetVoidClient.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { voidClientInvoiceTarget = null },
            title = { Text("Anular Factura ${targetVoidClient.invoiceNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Cliente: ${targetVoidClient.clientName} • Total: ${formatUsd(targetVoidClient.totalUsd)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = voidReason,
                        onValueChange = { voidReason = it },
                        label = { Text("Motivo de anulación *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onVoidClientInvoice(targetVoidClient, voidReason.trim())
                        voidClientInvoiceTarget = null
                    },
                    enabled = voidReason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger)
                ) { Text("Anular Factura") }
            },
            dismissButton = { TextButton(onClick = { voidClientInvoiceTarget = null }) { Text("Cancelar") } }
        )
    }

    val targetVoidVendor = voidVendorInvoiceTarget
    if (targetVoidVendor != null) {
        var voidReason by remember(targetVoidVendor.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { voidVendorInvoiceTarget = null },
            title = { Text("Anular Factura ${targetVoidVendor.invoiceNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Proveedor: ${targetVoidVendor.supplierName} • Neto: ${formatUsd(targetVoidVendor.netPayableUsd)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (targetVoidVendor.paidUsd > 0.0) {
                        Text(
                            text = "Esta factura registra pagos por ${formatUsd(targetVoidVendor.paidUsd)}. Al anularla se generará automáticamente un asiento de reversión en Contabilidad.",
                            style = MaterialTheme.typography.bodySmall,
                            color = kalpeColors.warning
                        )
                    }
                    OutlinedTextField(
                        value = voidReason,
                        onValueChange = { voidReason = it },
                        label = { Text("Motivo de anulación *") },
                        supportingText = { Text("Mínimo 3 caracteres") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vendor_invoice_void_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onVoidInvoice(targetVoidVendor, voidReason.trim())
                        voidVendorInvoiceTarget = null
                    },
                    enabled = voidReason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger),
                    modifier = Modifier.testTag("confirm_void_vendor_invoice_button")
                ) { Text("Anular Factura") }
            },
            dismissButton = { TextButton(onClick = { voidVendorInvoiceTarget = null }) { Text("Cancelar") } }
        )
    }

    if (showAccountingDialog && company != null) {
        AccountingEntryEditorDialog(
            existing = editingAccounting,
            bcvRate = bcv,
            onDismiss = {
                showAccountingDialog = false
                editingAccounting = null
            },
            onSave = { date, type, cat, concept, ref, method, amtUsd, notes ->
                onSaveAccountingEntry(
                    editingAccounting?.id,
                    company.id,
                    date,
                    type,
                    cat,
                    concept,
                    ref,
                    method,
                    amtUsd,
                    bcv,
                    editingAccounting?.linkedServiceId ?: "",
                    notes
                )
                showAccountingDialog = false
                editingAccounting = null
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

    val previewSeniatInv = seniatPdfPreviewInvoice
    if (previewSeniatInv != null && company != null) {
        val voucherRef = previewSeniatInv.withholdingVoucherNo.ifBlank { previewSeniatInv.invoiceNumber }
        PdfPreviewDialog(
            documentTitle = "Comprobante SENIAT — $voucherRef",
            fileName = "Retencion_SENIAT_$voucherRef.pdf",
            shareSubject = "Comprobante Retención IVA $voucherRef - ${previewSeniatInv.supplierName}",
            initialOverrides = null,
            buildPdf = { _ -> ErpPdfGenerator.buildSeniatWithholdingPdf(company, previewSeniatInv, context) },
            onNotify = onNotify,
            onDismiss = { seniatPdfPreviewInvoice = null }
        )
    }

    if (showFixedAssetDialog && company != null) {
        FixedAssetEditorDialog(
            existing = editingFixedAsset,
            existingAssets = snapshot.companyFixedAssets,
            workers = snapshot.workers,
            bcvRate = bcv,
            onDismiss = {
                showFixedAssetDialog = false
                editingFixedAsset = null
            },
            onSave = { code, name, cat, location, responsible, brandSerial, acqDate, costUsd, status, notes, vPlate, vType, vBrand, vModel, vYear, vColor, vDriver, vOdo, vIns ->
                onSaveFixedAsset(
                    editingFixedAsset?.id,
                    company.id,
                    code,
                    name,
                    cat,
                    location,
                    responsible,
                    brandSerial,
                    acqDate,
                    costUsd,
                    status,
                    notes,
                    vPlate,
                    vType,
                    vBrand,
                    vModel,
                    vYear,
                    vColor,
                    vDriver,
                    vOdo,
                    vIns
                )
                showFixedAssetDialog = false
                editingFixedAsset = null
            }
        )
    }

    val targetDeleteAsset = deleteFixedAssetTarget
    if (targetDeleteAsset != null) {
        AlertDialog(
            onDismissRequest = { deleteFixedAssetTarget = null },
            title = { Text("Eliminar Activo Fijo") },
            text = {
                Text("¿Deseas eliminar ${targetDeleteAsset.assetCode} — ${targetDeleteAsset.name} del registro contable de mobiliario y equipos?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteFixedAsset(targetDeleteAsset.id)
                        deleteFixedAssetTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger),
                    modifier = Modifier.testTag("confirm_delete_fixed_asset_button")
                ) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { deleteFixedAssetTarget = null }) { Text("Cancelar") } }
        )
    }

    if (showFixedAssetsExportDialog && company != null) {
        val assets = snapshot.companyFixedAssets
        val headers = listOf(
            "Código", "Nombre / Descripción", "Categoría", "Marca / Modelo / Serial",
            "Ubicación / Área", "Responsable", "Fecha Adquisición", "Valor USD", "Valor Bolívares BCV", "Estado", "Observaciones"
        )
        val rows = assets.map { a ->
            listOf(
                a.assetCode,
                a.name,
                a.category,
                a.brandModelSerial.ifBlank { "-" },
                a.locationArea,
                a.assignedResponsible.ifBlank { "Sin asignar" },
                a.acquisitionDate.ifBlank { "-" },
                String.format(Locale.US, "%.2f", a.acquisitionCostUsd),
                String.format(Locale.US, "%.2f", a.costBs(bcv)),
                a.statusEnum().label,
                a.notes.ifBlank { "-" }
            )
        }
        val title = "Inventario Contable de Mobiliario y Equipos — ${company.shortName}"
        val totalValUsd = assets.sumOf { it.acquisitionCostUsd }
        val subtitle = "Tasa BCV: Bs. ${String.format(Locale.US, "%.2f", bcv)} • ${assets.size} bienes • Valor total: ${formatUsd(totalValUsd)}"
        val baseName = "Mobiliario_y_Equipos_${company.shortName}".replace(Regex("[^a-zA-Z0-9_\\-]"), "_")

        ExportFormatDialog(
            title = "Exportar Mobiliario y Equipos",
            subtitle = "Previsualiza el inventario patrimonial (${assets.size} bienes) antes de guardar o compartir:",
            onDismiss = { showFixedAssetsExportDialog = false },
            onPreview = { fmt ->
                showFixedAssetsExportDialog = false
                if (fmt == ExportFormat.PDF) {
                    fixedAssetsPdfPreview = Triple(title, baseName, headers to rows)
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
                        sheets = listOf(ExportPreviewSheet("Mobiliario y Equipos", headers, rows)),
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
                                    chooserTitle = "Compartir Inventario de Mobiliario y Equipos"
                                )
                            }.onFailure { onNotify(it.localizedMessage ?: "No se pudo compartir.") }
                        }
                    )
                }
            }
        )
    }

    fixedAssetsPdfPreview?.let { (docTitle, baseName, table) ->
        if (company != null) {
            PdfPreviewDialog(
                documentTitle = docTitle,
                fileName = "$baseName.pdf",
                shareSubject = docTitle,
                initialOverrides = PdfTextOverrides(
                    title = docTitle,
                    subtitle = "Tasa BCV: Bs. ${String.format(Locale.US, "%.2f", bcv)} • ${table.second.size} bienes registrados",
                    headerNote = company.pdfHeaderNote,
                    footerNote = company.pdfFooterNote
                ),
                buildPdf = { ov ->
                    DepartmentPdfGenerator.buildGenericTablePdf(
                        title = ov?.title?.ifBlank { docTitle } ?: docTitle,
                        subtitle = ov?.subtitle?.ifBlank { "${table.second.size} bienes" } ?: "${table.second.size} bienes",
                        company = company,
                        headers = table.first,
                        rows = table.second,
                        context = context,
                        overrides = ov
                    )
                },
                onNotify = onNotify,
                onDismiss = { fixedAssetsPdfPreview = null }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountingLedgerTabContent(
    entries: List<AccountingEntry>,
    bcvRate: Double,
    filter: AccountingEntryType?,
    onFilterChange: (AccountingEntryType?) -> Unit,
    onEdit: (AccountingEntry) -> Unit,
    onDelete: (String) -> Unit
) {
    val totalIncomeUsd = entries.filter { it.isIncome() }.sumOf { it.amountUsd }
    val totalExpenseUsd = entries.filter { !it.isIncome() }.sumOf { it.amountUsd }
    val netBalanceUsd = totalIncomeUsd - totalExpenseUsd
    var searchQuery by remember { mutableStateOf("") }

    val filtered = remember(entries, filter, searchQuery) {
        entries.filter {
            (filter == null || it.typeEnum() == filter) &&
                SearchUtils.matchesNormalized(searchQuery, it.concept, it.category, it.documentRef, it.notes)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiCard(
                    title = "Ingresos",
                    value = formatUsd(totalIncomeUsd),
                    subtitle = formatBs(totalIncomeUsd, bcvRate),
                    icon = Icons.Rounded.ArrowUpward,
                    accentColor = kalpeColors.success,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    title = "Egresos",
                    value = formatUsd(totalExpenseUsd),
                    subtitle = formatBs(totalExpenseUsd, bcvRate),
                    icon = Icons.Rounded.ArrowDownward,
                    accentColor = kalpeColors.danger,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            KpiCard(
                title = "Balance Neto Contable",
                value = formatUsd(netBalanceUsd),
                subtitle = "Equiv. ${formatBs(netBalanceUsd, bcvRate)} • ${entries.size} asientos registrados",
                icon = Icons.Rounded.AccountBalanceWallet,
                accentColor = if (netBalanceUsd >= 0.0) kalpeColors.navy else kalpeColors.danger,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar asiento por concepto, categoría o referencia...") },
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
                    .testTag("finance_accounting_search_input")
            )
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filter == null,
                    onClick = { onFilterChange(null) },
                    label = { Text("Todos (${entries.size})") }
                )
                AccountingEntryType.entries.forEach { t ->
                    FilterChip(
                        selected = filter == t,
                        onClick = { onFilterChange(t) },
                        label = { Text(t.label) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                ErpEmptyState(
                    icon = Icons.Rounded.AccountBalanceWallet,
                    title = "Sin asientos contables",
                    subtitle = "Pulsa + para registrar ingresos de clientes, egresos operativos, nómina, fletes o impuestos en USD y Bolívares."
                )
            }
        } else {
            items(filtered, key = { it.id }) { entry ->
                val isIncome = entry.isIncome()
                val accent = if (isIncome) EmeraldSuccess else CrimsonDanger
                val bg = if (isIncome) EmeraldContainer else CrimsonContainer
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                StatusPill(entry.typeEnum().label, bg, accent)
                                StatusPill(entry.category.ifBlank { "General" }, CyanContainer, NavyPrimary)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { onEdit(entry) }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Editar asiento", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDelete(entry.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar asiento", tint = kalpeColors.danger, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Text(entry.concept, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${entry.entryDate} • ${PaymentInstrument.fromCode(entry.paymentMethod).label}" +
                                    if (entry.documentRef.isNotBlank()) " • Ref: ${entry.documentRef}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${if (isIncome) "+" else "-"}${formatUsd(entry.amountUsd)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                                Text(
                                    text = formatBs(entry.amountUsd, entry.bcvRate.takeIf { it > 0.0 } ?: bcvRate),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (entry.notes.isNotBlank()) {
                            Text(
                                text = entry.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountingEntryEditorDialog(
    existing: AccountingEntry?,
    bcvRate: Double,
    onDismiss: () -> Unit,
    onSave: (
        entryDate: String,
        entryType: AccountingEntryType,
        category: String,
        concept: String,
        documentRef: String,
        paymentMethod: PaymentInstrument,
        amountUsd: Double,
        notes: String
    ) -> Unit
) {
    val today = remember { BcvRateService.todayIso() }
    var entryDate by remember { mutableStateOf(existing?.entryDate?.ifBlank { today } ?: today) }
    var entryType by remember { mutableStateOf(existing?.typeEnum() ?: AccountingEntryType.INGRESO) }
    var category by remember { mutableStateOf(existing?.category ?: "Servicios") }
    var concept by remember { mutableStateOf(existing?.concept ?: "") }
    var documentRef by remember { mutableStateOf(existing?.documentRef ?: "") }
    var paymentMethod by remember { mutableStateOf(PaymentInstrument.fromCode(existing?.paymentMethod)) }
    var amountText by remember { mutableStateOf(existing?.amountUsd?.takeIf { it > 0.0 }?.toString() ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    val parsedAmount = amountText.replace(',', '.').toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nuevo Asiento Contable" else "Editar Asiento Contable") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Tipo de movimiento:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccountingEntryType.entries.forEach { t ->
                        FilterChip(
                            selected = entryType == t,
                            onClick = { entryType = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = concept,
                    onValueChange = { concept = it },
                    label = { Text("Concepto / Descripción *") },
                    placeholder = { Text("Ej. Cobro factura servicio mensual / Pago flete") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("accounting_concept_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Monto USD *") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("accounting_amount_input")
                    )
                    OutlinedTextField(
                        value = entryDate,
                        onValueChange = { entryDate = it },
                        label = { Text("Fecha") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (parsedAmount > 0.0) {
                    Text(
                        text = "Equivalente BCV: ${formatBs(parsedAmount, bcvRate)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = kalpeColors.slate,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Rubro / Categoría") },
                    placeholder = { Text("Servicios, Nómina, Compras, Impuestos, Flete...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Instrumento de pago:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaymentInstrument.entries.forEach { pm ->
                        FilterChip(
                            selected = paymentMethod == pm,
                            onClick = { paymentMethod = pm },
                            label = { Text(pm.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = documentRef,
                    onValueChange = { documentRef = it },
                    label = { Text("Referencia / N° Comprobante o Factura") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(entryDate, entryType, category, concept, documentRef, paymentMethod, parsedAmount, notes)
                },
                enabled = concept.trim().length >= 2 && parsedAmount > 0.0,
                modifier = Modifier.testTag("save_accounting_entry_button")
            ) {
                Text("Guardar Asiento")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VendorInvoiceCard(
    invoice: VendorInvoice,
    bcvRate: Double,
    activeRole: ErpUserRole,
    canPayInvoices: Boolean = activeRole.canPayInvoices,
    onRequestPaymentClick: () -> Unit,
    onPayClick: () -> Unit,
    onSendRetencionClick: () -> Unit,
    onRefundClick: () -> Unit,
    onSaveSeniatPdf: () -> Unit,
    onShareSeniatPdf: () -> Unit,
    onVoidClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val status = invoice.statusEnum()
    val stage = invoice.workflowStageEnum()
    val (pillBg, pillFg) = when (status) {
        InvoiceStatus.PAGADA -> kalpeColors.successContainer to kalpeColors.success
        InvoiceStatus.ABONADA -> kalpeColors.warningContainer to kalpeColors.warning
        InvoiceStatus.PENDIENTE -> kalpeColors.dangerContainer to kalpeColors.danger
        InvoiceStatus.ANULADA -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    val progress = if (invoice.netPayableUsd > 0.0) {
        (invoice.paidUsd / invoice.netPayableUsd).toFloat().coerceIn(0f, 1f)
    } else 1f

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${invoice.invoiceNumber}  •  ${invoice.supplierName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "RIF ${invoice.supplierRif.ifBlank { "-" }} • Control ${invoice.controlNumber.ifBlank { "-" }} • Vence ${invoice.dueDate}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(label = status.label, containerColor = pillBg, contentColor = pillFg)
            }

            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusPill(
                    label = stage.label,
                    containerColor = when (stage) {
                        InvoiceWorkflowStage.RETENCION_ENVIADA -> EmeraldContainer
                        InvoiceWorkflowStage.PAGADA_GERENCIA -> CyanContainer
                        InvoiceWorkflowStage.SOLICITUD_PAGO_ADMIN -> AmberContainer
                        InvoiceWorkflowStage.CARGADA_COMPRAS -> MaterialTheme.colorScheme.surfaceVariant
                        InvoiceWorkflowStage.ANULADA -> CrimsonContainer
                    },
                    contentColor = when (stage) {
                        InvoiceWorkflowStage.RETENCION_ENVIADA -> EmeraldSuccess
                        InvoiceWorkflowStage.PAGADA_GERENCIA -> CyanSecondary
                        InvoiceWorkflowStage.SOLICITUD_PAGO_ADMIN -> AmberTertiary
                        InvoiceWorkflowStage.CARGADA_COMPRAS -> MaterialTheme.colorScheme.onSurfaceVariant
                        InvoiceWorkflowStage.ANULADA -> CrimsonDanger
                    }
                )
                if (invoice.paymentProofRef.isNotBlank()) {
                    StatusPill(
                        label = "Comprobante: ${invoice.paymentProofRef}",
                        containerColor = kalpeColors.successContainer,
                        contentColor = kalpeColors.success
                    )
                }
                if (invoice.paymentBsAmount > 0.0) {
                    StatusPill(
                        label = "Bs. ${String.format(Locale.US, "%,.2f", invoice.paymentBsAmount)}",
                        containerColor = kalpeColors.slateContainer,
                        contentColor = kalpeColors.slate
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Neto a Pagar", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatUsd(invoice.netPayableUsd), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = kalpeColors.navy)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Retención SENIAT (${invoice.withholdingPercent}%)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatUsd(invoice.withholdingUsd), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = kalpeColors.slate)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Saldo Pendiente", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        formatUsd(invoice.remainingUsd()),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (invoice.remainingUsd() > 0.0) CrimsonDanger else EmeraldSuccess
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = if (status == InvoiceStatus.PAGADA) kalpeColors.success else kalpeColors.slate
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Abonado: ${formatUsd(invoice.paidUsd)} • Equivalente Saldo: ${formatBs(invoice.remainingUsd(), bcvRate)}" +
                    if (invoice.lastPaymentRef.isNotBlank()) " • Última Referencia: ${invoice.lastPaymentRef}" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (invoice.sentToEmails.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Notificada (${invoice.retencionSentAt}): ${invoice.sentToEmails.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = kalpeColors.success
                )
            }

            if (invoice.hasRefund()) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = kalpeColors.warningContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, AmberTertiary.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Reintegro registrado: ${formatUsd(invoice.refundUsd)} (Ref: ${invoice.refundRef.ifBlank { "-" }}) • ${invoice.refundReason}",
                        style = MaterialTheme.typography.labelSmall,
                        color = kalpeColors.warning,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }

            if (status == InvoiceStatus.ANULADA && invoice.voidReason.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = kalpeColors.dangerContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, CrimsonDanger.copy(alpha = 0.35f)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Anulada — Motivo: ${invoice.voidReason}",
                        style = MaterialTheme.typography.labelSmall,
                        color = kalpeColors.danger,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (invoice.hasSeniatWithholding()) {
                    OutlinedButton(
                        onClick = onSaveSeniatPdf,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("save_seniat_pdf_${invoice.id}")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("SENIAT")
                    }
                    IconButton(onClick = onShareSeniatPdf) {
                        Icon(Icons.Rounded.Share, contentDescription = "Compartir Comprobante SENIAT")
                    }
                }
                if (status != InvoiceStatus.ANULADA) {
                    OutlinedButton(
                        onClick = onRefundClick,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("refund_invoice_button_${invoice.id}")
                    ) {
                        Icon(Icons.Rounded.CurrencyExchange, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Reintegro")
                    }
                    if (canPayInvoices || activeRole == ErpUserRole.ADMINISTRACION || activeRole == ErpUserRole.GERENCIA) {
                        OutlinedButton(
                            onClick = onVoidClick,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("void_invoice_button_${invoice.id}")
                        ) {
                            Text("Anular", color = kalpeColors.danger)
                        }
                    }
                }
                if (status == InvoiceStatus.PENDIENTE && invoice.paidUsd == 0.0) {
                    IconButton(onClick = onDeleteClick) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar factura", tint = kalpeColors.danger)
                    }
                }

                if (status == InvoiceStatus.ANULADA) {
                    Text(
                        text = "Factura Anulada",
                        style = MaterialTheme.typography.labelMedium,
                        color = kalpeColors.danger,
                        fontWeight = FontWeight.Bold
                    )
                } else if (status != InvoiceStatus.PAGADA) {
                    if (stage == InvoiceWorkflowStage.CARGADA_COMPRAS &&
                        (canPayInvoices || activeRole == ErpUserRole.ADMINISTRACION || activeRole == ErpUserRole.GERENCIA)
                    ) {
                        FilledTonalButton(
                            onClick = onRequestPaymentClick,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("submit_payment_request_${invoice.id}")
                        ) {
                            Text("Solicitar Pago (Bolívares)")
                        }
                    }
                    if (canPayInvoices) {
                        Button(
                            onClick = onPayClick,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("pay_invoice_button_${invoice.id}")
                        ) {
                            Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Pagar + Comprobante")
                        }
                    }
                } else if (stage != InvoiceWorkflowStage.RETENCION_ENVIADA &&
                    (canPayInvoices || activeRole == ErpUserRole.ADMINISTRACION || activeRole == ErpUserRole.GERENCIA)
                ) {
                    Button(
                        onClick = onSendRetencionClick,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("send_retencion_email_${invoice.id}")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retención y Correo")
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = kalpeColors.success, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ciclo Cerrado", style = MaterialTheme.typography.labelMedium, color = kalpeColors.success, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SeniatVoucherCard(
    invoice: VendorInvoice,
    onSavePdf: () -> Unit,
    onSharePdf: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Comprobante N° ${invoice.withholdingVoucherNo}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = kalpeColors.navy
                    )
                    Text(
                        "${invoice.supplierName} • RIF ${invoice.supplierRif.ifBlank { "-" }}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusPill(
                    label = "Retención ${invoice.withholdingPercent}%",
                    containerColor = kalpeColors.slateContainer,
                    contentColor = kalpeColors.slate
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Factura ${invoice.invoiceNumber} (${invoice.issueDate}) • Base ${formatUsd(invoice.subtotalUsd)} • IVA ${formatUsd(invoice.ivaUsd)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "IVA Retenido: ${formatUsd(invoice.withholdingUsd)}  (${formatBs(invoice.withholdingUsd, invoice.bcvRate)})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = kalpeColors.slate
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onSavePdf,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Guardar PDF")
                }
                OutlinedButton(
                    onClick = onSharePdf,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Compartir")
                }
            }
        }
    }
}

private val FIXED_ASSET_CATEGORIES = listOf(
    "Mobiliario de Oficina",
    "Equipos de Computación",
    "Equipos de Oficina",
    "Equipos Operativos",
    "Infraestructura y Redes",
    "Vehículos de Empresa"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FixedAssetsTabContent(
    assets: List<CompanyFixedAsset>,
    bcvRate: Double,
    onAdd: () -> Unit,
    onEdit: (CompanyFixedAsset) -> Unit,
    onDelete: (CompanyFixedAsset) -> Unit,
    onExport: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<FixedAssetStatus?>(null) }
    var categoryFilter by remember { mutableStateOf<String?>(null) }

    val availableCategories = remember(assets) {
        (FIXED_ASSET_CATEGORIES + assets.map { it.category }.filter { it.isNotBlank() }).distinct()
    }
    val filtered = remember(assets, searchQuery, statusFilter, categoryFilter) {
        assets.filter { a ->
            (statusFilter == null || a.statusEnum() == statusFilter) &&
                (categoryFilter == null || a.category.equals(categoryFilter, ignoreCase = true)) &&
                SearchUtils.matchesNormalized(
                    searchQuery,
                    a.assetCode,
                    a.name,
                    a.category,
                    a.locationArea,
                    a.assignedResponsible,
                    a.brandModelSerial,
                    a.notes
                )
        }
    }

    val totalValueUsd = assets.filter { it.statusEnum() != FixedAssetStatus.DESINCORPORADO }.sumOf { it.acquisitionCostUsd }
    val maintenanceCount = assets.count { it.statusEnum() == FixedAssetStatus.EN_MANTENIMIENTO }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("fixed_assets_tab_content"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 88.dp),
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
                        text = "Mobiliario y Equipos de la Empresa",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Control contable y patrimonial por código, categoría, ubicación y estado",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onExport,
                    enabled = assets.isNotEmpty(),
                    modifier = Modifier.testTag("export_fixed_assets_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Exportar")
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiCard(
                    title = "Activos Registrados",
                    value = assets.size.toString(),
                    subtitle = "$maintenanceCount en mantenimiento",
                    icon = Icons.Rounded.AccountBalance,
                    accentColor = kalpeColors.navy,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    title = "Valor Patrimonial USD",
                    value = formatUsd(totalValueUsd),
                    subtitle = formatBs(totalValueUsd, bcvRate),
                    icon = Icons.Rounded.AccountBalanceWallet,
                    accentColor = kalpeColors.success,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar por código, nombre, serial, ubicación o responsable...") },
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
                    .testTag("fixed_assets_search_input")
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text("Todos los estados (${assets.size})") }
                    )
                    FixedAssetStatus.entries.forEach { st ->
                        FilterChip(
                            selected = statusFilter == st,
                            onClick = { statusFilter = if (statusFilter == st) null else st },
                            label = { Text(st.label) }
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = categoryFilter == null,
                        onClick = { categoryFilter = null },
                        label = { Text("Todas las categorías") }
                    )
                    availableCategories.forEach { cat ->
                        FilterChip(
                            selected = categoryFilter.equals(cat, ignoreCase = true),
                            onClick = { categoryFilter = if (categoryFilter.equals(cat, ignoreCase = true)) null else cat },
                            label = { Text(cat) }
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ErpEmptyState(
                        icon = Icons.Rounded.AccountBalance,
                        title = "Sin mobiliario ni equipos registrados",
                        subtitle = "Pulsa el botón para registrar escritorios, computadoras, impresoras, aires acondicionados o mobiliario corporativo con su código y valor."
                    )
                    Button(
                        onClick = onAdd,
                        modifier = Modifier.testTag("empty_add_fixed_asset_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Registrar Bien o Equipo")
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { asset ->
                val st = asset.statusEnum()
                val (pillBg, pillFg) = when (st) {
                    FixedAssetStatus.OPERATIVO -> kalpeColors.successContainer to kalpeColors.success
                    FixedAssetStatus.EN_MANTENIMIENTO -> kalpeColors.warningContainer to kalpeColors.warning
                    FixedAssetStatus.EN_RESGUARDO -> kalpeColors.slateContainer to kalpeColors.slate
                    FixedAssetStatus.DESINCORPORADO -> kalpeColors.dangerContainer to kalpeColors.danger
                }
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fixed_asset_card_${asset.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                StatusPill(asset.assetCode, CyanContainer, NavyPrimary)
                                StatusPill(asset.category, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                                StatusPill(st.label, pillBg, pillFg)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onEdit(asset) },
                                    modifier = Modifier.testTag("edit_fixed_asset_${asset.id}")
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Editar activo fijo", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onDelete(asset) },
                                    modifier = Modifier.testTag("delete_fixed_asset_${asset.id}")
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar activo fijo", tint = kalpeColors.danger, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Text(asset.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        if (asset.brandModelSerial.isNotBlank()) {
                            Text(
                                text = "Marca / Modelo / Serial: ${asset.brandModelSerial}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Ubicación: ${asset.locationArea}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Responsable: ${asset.assignedResponsible.ifBlank { "Por asignar" }}" +
                                        if (asset.acquisitionDate.isNotBlank()) " • Adquirido: ${asset.acquisitionDate}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = formatUsd(asset.acquisitionCostUsd),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = kalpeColors.navy
                                )
                                Text(
                                    text = formatBs(asset.acquisitionCostUsd, bcvRate),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (asset.notes.isNotBlank()) {
                            Text(
                                text = "Observaciones: ${asset.notes}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FixedAssetEditorDialog(
    existing: CompanyFixedAsset?,
    existingAssets: List<CompanyFixedAsset>,
    workers: List<Worker>,
    bcvRate: Double,
    onDismiss: () -> Unit,
    onSave: (
        assetCode: String,
        name: String,
        category: String,
        locationArea: String,
        assignedResponsible: String,
        brandModelSerial: String,
        acquisitionDate: String,
        acquisitionCostUsd: Double,
        status: FixedAssetStatus,
        notes: String,
        vehiclePlate: String,
        vehicleType: String,
        vehicleBrand: String,
        vehicleModel: String,
        vehicleYear: String,
        vehicleColor: String,
        defaultDriverName: String,
        currentOdometerKm: Double,
        insuranceExpiryDate: String
    ) -> Unit
) {
    val today = remember { BcvRateService.todayIso() }
    var category by remember { mutableStateOf(existing?.category?.ifBlank { "Mobiliario de Oficina" } ?: "Mobiliario de Oficina") }
    fun suggestedCodeFor(cat: String): String {
        val prefix = when {
            cat.contains("veh", ignoreCase = true) || cat.contains("flota", ignoreCase = true) -> "VEH"
            cat.contains("equipo", ignoreCase = true) || cat.contains("comput", ignoreCase = true) -> "EQP"
            else -> "MOB"
        }
        val nextNum = existingAssets.count { it.assetCode.startsWith("$prefix-", ignoreCase = true) } + 1
        return String.format(Locale.US, "%s-%03d", prefix, nextNum)
    }
    var assetCode by remember { mutableStateOf(existing?.assetCode?.ifBlank { suggestedCodeFor(category) } ?: suggestedCodeFor(category)) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var brandModelSerial by remember { mutableStateOf(existing?.brandModelSerial ?: "") }
    var locationArea by remember { mutableStateOf(existing?.locationArea?.ifBlank { "Oficina Principal" } ?: "Oficina Principal") }
    var assignedResponsible by remember { mutableStateOf(existing?.assignedResponsible ?: "") }
    var acquisitionDate by remember { mutableStateOf(existing?.acquisitionDate?.ifBlank { today } ?: today) }
    var costText by remember { mutableStateOf(existing?.acquisitionCostUsd?.takeIf { it > 0.0 }?.let { String.format(Locale.US, "%.2f", it) } ?: "") }
    var status by remember { mutableStateOf(existing?.statusEnum() ?: FixedAssetStatus.OPERATIVO) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var showResponsibleMenu by remember { mutableStateOf(false) }

    // Vehicle-specific fields (when category is Vehículos de Empresa)
    var vehiclePlate by remember { mutableStateOf(existing?.vehiclePlate ?: "") }
    var vehicleType by remember { mutableStateOf(existing?.vehicleType?.ifBlank { "Camioneta / Carga" } ?: "Camioneta / Carga") }
    var vehicleBrand by remember { mutableStateOf(existing?.vehicleBrand ?: "") }
    var vehicleModel by remember { mutableStateOf(existing?.vehicleModel ?: "") }
    var vehicleYear by remember { mutableStateOf(existing?.vehicleYear?.takeIf { it > 0 }?.toString() ?: "") }
    var vehicleColor by remember { mutableStateOf(existing?.vehicleColor ?: "") }
    var defaultDriverName by remember { mutableStateOf(existing?.defaultDriverName ?: "") }
    var odometerText by remember { mutableStateOf(existing?.currentOdometerKm?.takeIf { it > 0.0 }?.toString() ?: "") }
    var insuranceExpiryDate by remember { mutableStateOf(existing?.insuranceExpiryDate ?: "") }

    val isVehicleCategory = category.contains("veh", ignoreCase = true) || category.contains("flota", ignoreCase = true)
    val parsedCost = costText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val parsedOdo = odometerText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Registrar Mobiliario o Equipo" else "Editar ${existing.assetCode}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Categoría Contable:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FIXED_ASSET_CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = category.equals(cat, ignoreCase = true),
                            onClick = {
                                category = cat
                                if (existing == null) {
                                    assetCode = suggestedCodeFor(cat)
                                }
                            },
                            label = { Text(cat) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = assetCode,
                        onValueChange = { assetCode = it },
                        label = { Text("Código *") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.9f)
                            .testTag("fixed_asset_code_input")
                    )
                    OutlinedTextField(
                        value = acquisitionDate,
                        onValueChange = { acquisitionDate = it },
                        label = { Text("Fecha Adquisición") },
                        singleLine = true,
                        modifier = Modifier.weight(1.1f)
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre o Descripción del Bien *") },
                    placeholder = { Text("Ej. Escritorio Ejecutivo / Laptop Administrativa") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fixed_asset_name_input")
                )
                OutlinedTextField(
                    value = brandModelSerial,
                    onValueChange = { brandModelSerial = it },
                    label = { Text("Marca, Modelo y Serial") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = locationArea,
                    onValueChange = { locationArea = it },
                    label = { Text("Ubicación Física / Área *") },
                    placeholder = { Text("Oficina Principal, Almacén Central, Recepción...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fixed_asset_location_input")
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = assignedResponsible,
                        onValueChange = { assignedResponsible = it },
                        label = { Text("Responsable Asignado") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    if (workers.isNotEmpty()) {
                        androidx.compose.foundation.layout.Box {
                            OutlinedButton(onClick = { showResponsibleMenu = true }) {
                                Text("Personal")
                            }
                            DropdownMenu(
                                expanded = showResponsibleMenu,
                                onDismissRequest = { showResponsibleMenu = false }
                            ) {
                                workers.take(25).forEach { w ->
                                    DropdownMenuItem(
                                        text = { Text("${w.fullName} (${w.role})") },
                                        onClick = {
                                            assignedResponsible = w.fullName
                                            showResponsibleMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = costText,
                    onValueChange = { costText = it },
                    label = { Text("Valor de Adquisición USD") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fixed_asset_cost_input")
                )
                if (parsedCost > 0.0) {
                    Text(
                        text = "Equivalente según tasa BCV: ${formatBs(parsedCost, bcvRate)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = kalpeColors.slate,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text("Estado Operativo:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FixedAssetStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st.label) }
                        )
                    }
                }
                if (isVehicleCategory) {
                    HorizontalDivider()
                    Text("Datos del Vehículo (Disponible en Transporte)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = kalpeColors.navy)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = vehiclePlate,
                            onValueChange = { vehiclePlate = it.uppercase() },
                            label = { Text("Placa *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("fixed_asset_vehicle_plate_input")
                        )
                        OutlinedTextField(
                            value = vehicleType,
                            onValueChange = { vehicleType = it },
                            label = { Text("Tipo") },
                            placeholder = { Text("Camión / Van / Moto") },
                            singleLine = true,
                            modifier = Modifier.weight(1.1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = vehicleBrand, onValueChange = { vehicleBrand = it }, label = { Text("Marca") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = vehicleModel, onValueChange = { vehicleModel = it }, label = { Text("Modelo") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = vehicleYear, onValueChange = { vehicleYear = it }, label = { Text("Año") }, singleLine = true, modifier = Modifier.weight(0.8f))
                        OutlinedTextField(value = vehicleColor, onValueChange = { vehicleColor = it }, label = { Text("Color") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    }
                    OutlinedTextField(
                        value = defaultDriverName,
                        onValueChange = { defaultDriverName = it },
                        label = { Text("Chofer Habitual") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = odometerText, onValueChange = { odometerText = it }, label = { Text("Odómetro (km)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = insuranceExpiryDate, onValueChange = { insuranceExpiryDate = it }, label = { Text("Venc. Seguro/RCV") }, placeholder = { Text("AAAA-MM-DD") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones / Garantía / Condición") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        assetCode,
                        name,
                        category,
                        locationArea,
                        assignedResponsible,
                        brandModelSerial,
                        acquisitionDate,
                        parsedCost,
                        status,
                        notes,
                        if (isVehicleCategory) vehiclePlate.trim() else "",
                        if (isVehicleCategory) vehicleType.trim() else "",
                        if (isVehicleCategory) vehicleBrand.trim() else "",
                        if (isVehicleCategory) vehicleModel.trim() else "",
                        if (isVehicleCategory) vehicleYear.trim() else "",
                        if (isVehicleCategory) vehicleColor.trim() else "",
                        if (isVehicleCategory) defaultDriverName.trim() else "",
                        if (isVehicleCategory) parsedOdo else 0.0,
                        if (isVehicleCategory) insuranceExpiryDate.trim() else ""
                    )
                },
                enabled = assetCode.trim().length >= 2 && name.trim().length >= 2 && locationArea.trim().isNotBlank(),
                modifier = Modifier.testTag("save_fixed_asset_button")
            ) {
                Text("Guardar Activo")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

