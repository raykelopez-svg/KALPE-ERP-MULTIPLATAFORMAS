package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.fiscal.SeniatFiscalExporter
import com.example.data.model.AccountingEntry
import com.example.data.model.AccountingEntryType
import com.example.data.model.Company
import com.example.data.model.ErpLineItem
import com.example.data.model.ErpUserRole
import com.example.data.model.InvoiceStatus
import com.example.data.model.InvoiceWorkflowStage
import com.example.data.model.PaymentInstrument
import com.example.data.model.Product
import com.example.data.model.SpecialService
import com.example.data.model.SpecialServiceStatus
import com.example.data.model.Supplier
import com.example.data.model.SupplierPriceEntry
import com.example.data.model.VendorInvoice
import com.example.data.network.BcvRateService
import com.example.data.pdf.ErpPdfGenerator
import java.io.File
import java.util.Locale
import com.example.ui.components.ErpEmptyState
import com.example.ui.components.KpiCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBs
import com.example.ui.components.formatUsd
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NavyPrimary
import com.example.viewmodel.ErpWorkspaceSnapshot

private enum class InvoiceFilter(val label: String) {
    ALL("Todas"),
    PENDIENTE("Pendientes"),
    ABONADA("Abonadas"),
    PAGADA("Pagadas")
}

/**
 * Administración y Contabilidad:
 * - Tab 0: Cuentas por Pagar (CxP)
 * - Tab 1: Portal SENIAT (Retenciones IVA PDF, TXT y Libro de Compras)
 * - Tab 2: Servicios Especiales (correlacionados con Notas de Entrega y Retorno)
 * - Tab 3: Contabilidad / Libro de Ingresos y Egresos (USD y Bs a tasa BCV)
 *
 * Equipo / Seguridad / Auditoría vive ahora en su módulo independiente (TeamAuditScreen).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FinancePayablesScreen(
    snapshot: ErpWorkspaceSnapshot,
    activeRole: ErpUserRole,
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
    onDeleteInvoice: (VendorInvoice) -> Unit,
    onSaveSpecialService: (
        existingId: String?,
        companyId: String,
        serviceCode: String,
        clientName: String,
        siteLocation: String,
        serviceDescription: String,
        scheduledDate: String,
        supervisorName: String,
        estimatedCostUsd: Double,
        billedAmountUsd: Double,
        status: SpecialServiceStatus,
        notes: String,
        assignedMachineryIds: List<String>,
        assignedMachinerySummary: String
    ) -> Unit,
    onUpdateSpecialServiceStatus: (String, SpecialServiceStatus) -> Unit,
    onDeleteSpecialService: (String) -> Unit,
    onOpenDeliveryNotesForService: () -> Unit,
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
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val company = snapshot.activeCompany
    val bcv = snapshot.settings.bcvRate

    var selectedTab by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf(InvoiceFilter.ALL) }
    var selectedPeriod by remember { mutableStateOf<String?>(null) }
    var accountingFilter by remember { mutableStateOf<AccountingEntryType?>(null) }

    var showCreateInvoiceDialog by remember { mutableStateOf(false) }
    var requestPayInvoice by remember { mutableStateOf<VendorInvoice?>(null) }
    var payingInvoice by remember { mutableStateOf<VendorInvoice?>(null) }
    var emailRetencionInvoice by remember { mutableStateOf<VendorInvoice?>(null) }
    var refundingInvoice by remember { mutableStateOf<VendorInvoice?>(null) }

    var showSpecialServiceDialog by remember { mutableStateOf(false) }
    var editingSpecialService by remember { mutableStateOf<SpecialService?>(null) }

    var showAccountingDialog by remember { mutableStateOf(false) }
    var editingAccounting by remember { mutableStateOf<AccountingEntry?>(null) }

    var pendingPdfBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingTextExportBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingTextExportLabel by remember { mutableStateOf("Archivo fiscal") }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val bytes = pendingPdfBytes
        pendingPdfBytes = null
        if (uri != null && bytes != null) {
            ErpPdfGenerator.writeBytesToUri(context, uri, bytes)
                .onSuccess { onNotify("Comprobante SENIAT guardado en PDF.") }
                .onFailure { onNotify(it.localizedMessage ?: "No se pudo guardar el PDF.") }
        }
    }

    val saveTextExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val bytes = pendingTextExportBytes
        pendingTextExportBytes = null
        if (uri != null && bytes != null) {
            ErpPdfGenerator.writeBytesToUri(context, uri, bytes)
                .onSuccess { onNotify("$pendingTextExportLabel guardado correctamente.") }
                .onFailure { onNotify(it.localizedMessage ?: "No se pudo guardar el archivo fiscal.") }
        }
    }

    val saveCsvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val bytes = pendingTextExportBytes
        pendingTextExportBytes = null
        if (uri != null && bytes != null) {
            ErpPdfGenerator.writeBytesToUri(context, uri, bytes)
                .onSuccess { onNotify("$pendingTextExportLabel guardado correctamente.") }
                .onFailure { onNotify(it.localizedMessage ?: "No se pudo guardar el CSV.") }
        }
    }

    val openInvoices = snapshot.vendorInvoices.filter { it.status != InvoiceStatus.PAGADA.code }
    val pendingBalanceUsd = openInvoices.sumOf { it.remainingUsd() }
    val totalRetainedUsd = snapshot.vendorInvoices.sumOf { it.withholdingUsd }
    val paidCount = snapshot.vendorInvoices.count { it.status == InvoiceStatus.PAGADA.code }

    Scaffold(
        floatingActionButton = {
            if (company != null) {
                when (selectedTab) {
                    0, 1 -> FloatingActionButton(
                        onClick = { showCreateInvoiceDialog = true },
                        containerColor = NavyPrimary,
                        contentColor = Color.White,
                        modifier = Modifier.testTag("add_vendor_invoice_fab")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Registrar Factura Proveedor")
                    }

                    2 -> FloatingActionButton(
                        onClick = {
                            editingSpecialService = null
                            showSpecialServiceDialog = true
                        },
                        containerColor = NavyPrimary,
                        contentColor = Color.White,
                        modifier = Modifier.testTag("add_special_service_finance_fab")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Nuevo Servicio Especial")
                    }

                    3 -> FloatingActionButton(
                        onClick = {
                            editingAccounting = null
                            showAccountingDialog = true
                        },
                        containerColor = NavyPrimary,
                        contentColor = Color.White,
                        modifier = Modifier.testTag("add_accounting_entry_fab")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Nuevo Asiento Contable")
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
            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 8.dp) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("CxP (${openInvoices.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                    text = { Text("Serv. Especiales (${snapshot.specialServices.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("finance_tab_special_services")
                )
                Tab(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    text = { Text("Contabilidad (${snapshot.accountingEntries.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("finance_tab_accounting")
                )
            }

            when (selectedTab) {
                0 -> {
                    val filtered = remember(snapshot.vendorInvoices, filter) {
                        when (filter) {
                            InvoiceFilter.ALL -> snapshot.vendorInvoices
                            InvoiceFilter.PENDIENTE -> snapshot.vendorInvoices.filter { it.statusEnum() == InvoiceStatus.PENDIENTE }
                            InvoiceFilter.ABONADA -> snapshot.vendorInvoices.filter { it.statusEnum() == InvoiceStatus.ABONADA }
                            InvoiceFilter.PAGADA -> snapshot.vendorInvoices.filter { it.statusEnum() == InvoiceStatus.PAGADA }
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
                                    title = "Saldo CxP Pendiente",
                                    value = formatUsd(pendingBalanceUsd),
                                    subtitle = formatBs(pendingBalanceUsd, bcv),
                                    icon = Icons.Rounded.AccountBalance,
                                    accentColor = if (pendingBalanceUsd > 0.0) CrimsonDanger else EmeraldSuccess,
                                    modifier = Modifier.weight(1f)
                                )
                                KpiCard(
                                    title = "IVA Retenido SENIAT",
                                    value = formatUsd(totalRetainedUsd),
                                    subtitle = "$paidCount pagadas • ${openInvoices.size} abiertas",
                                    icon = Icons.Rounded.ReceiptLong,
                                    accentColor = CyanSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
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
                                    onRequestPaymentClick = { requestPayInvoice = inv },
                                    onPayClick = { payingInvoice = inv },
                                    onSendRetencionClick = { emailRetencionInvoice = inv },
                                    onRefundClick = { refundingInvoice = inv },
                                    onSaveSeniatPdf = {
                                        if (company != null) {
                                            pendingPdfBytes = ErpPdfGenerator.buildSeniatWithholdingPdf(company, inv, context)
                                            savePdfLauncher.launch("Retencion_SENIAT_${inv.withholdingVoucherNo.ifBlank { inv.invoiceNumber }}.pdf")
                                        }
                                    },
                                    onShareSeniatPdf = {
                                        if (company != null) {
                                            val bytes = ErpPdfGenerator.buildSeniatWithholdingPdf(company, inv, context)
                                            ErpPdfGenerator.sharePdf(
                                                context = context,
                                                fileName = "Retencion_SENIAT_${inv.withholdingVoucherNo.ifBlank { inv.invoiceNumber }}.pdf",
                                                pdfBytes = bytes,
                                                subject = "Comprobante Retención IVA ${inv.withholdingVoucherNo} - ${inv.supplierName}"
                                            )
                                        }
                                    },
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
                                color = CyanContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.FactCheck, contentDescription = null, tint = CyanSecondary)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "Portal SENIAT TXT & Libro de Compras",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = NavyPrimary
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
                                        Button(
                                            onClick = {
                                                if (company != null) {
                                                    val (count, bytes) = SeniatFiscalExporter.buildSeniatIvaTxt(company, periodInvoices, selectedPeriod)
                                                    if (count == 0) {
                                                        onNotify("No hay retenciones IVA en el período seleccionado para generar el TXT.")
                                                    } else {
                                                        val periodTag = selectedPeriod ?: "TODOS"
                                                        pendingTextExportBytes = bytes
                                                        pendingTextExportLabel = "Archivo TXT SENIAT ($count reg.)"
                                                        saveTextExportLauncher.launch("Retenciones_IVA_SENIAT_${company.shortName}_$periodTag.txt")
                                                    }
                                                }
                                            },
                                            enabled = company != null && seniatInvoices.isNotEmpty(),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("export_seniat_txt_button")
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("TXT SENIAT")
                                        }
                                        IconButton(
                                            onClick = {
                                                if (company != null) {
                                                    val (count, bytes) = SeniatFiscalExporter.buildSeniatIvaTxt(company, periodInvoices, selectedPeriod)
                                                    if (count > 0) {
                                                        val periodTag = selectedPeriod ?: "TODOS"
                                                        SeniatFiscalExporter.shareFile(
                                                            context = context,
                                                            fileName = "Retenciones_IVA_SENIAT_${company.shortName}_$periodTag.txt",
                                                            mimeType = "text/plain",
                                                            bytes = bytes,
                                                            subject = "Retenciones IVA SENIAT ${company.shortName}"
                                                        )
                                                    }
                                                }
                                            },
                                            enabled = company != null && seniatInvoices.isNotEmpty(),
                                            modifier = Modifier.testTag("share_seniat_txt_button")
                                        ) {
                                            Icon(Icons.Rounded.Share, contentDescription = "Compartir TXT SENIAT")
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilledTonalButton(
                                            onClick = {
                                                if (company != null) {
                                                    val (count, bytes) = SeniatFiscalExporter.buildPurchaseBookCsv(company, periodInvoices, selectedPeriod)
                                                    val periodTag = selectedPeriod ?: "TODOS"
                                                    pendingTextExportBytes = bytes
                                                    pendingTextExportLabel = "Libro de Compras CSV ($count fact.)"
                                                    saveCsvExportLauncher.launch("Libro_Compras_${company.shortName}_$periodTag.csv")
                                                }
                                            },
                                            enabled = company != null && periodInvoices.isNotEmpty(),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("export_purchase_book_csv_button")
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Libro Compras CSV")
                                        }
                                        IconButton(
                                            onClick = {
                                                if (company != null) {
                                                    val (_, bytes) = SeniatFiscalExporter.buildPurchaseBookCsv(company, periodInvoices, selectedPeriod)
                                                    val periodTag = selectedPeriod ?: "TODOS"
                                                    SeniatFiscalExporter.shareFile(
                                                        context = context,
                                                        fileName = "Libro_Compras_${company.shortName}_$periodTag.csv",
                                                        mimeType = "text/csv",
                                                        bytes = bytes,
                                                        subject = "Libro de Compras ${company.shortName}"
                                                    )
                                                }
                                            },
                                            enabled = company != null && periodInvoices.isNotEmpty(),
                                            modifier = Modifier.testTag("share_purchase_book_csv_button")
                                        ) {
                                            Icon(Icons.Rounded.Share, contentDescription = "Compartir Libro de Compras CSV")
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
                                        if (company != null) {
                                            pendingPdfBytes = ErpPdfGenerator.buildSeniatWithholdingPdf(company, inv, context)
                                            savePdfLauncher.launch("Retencion_SENIAT_${inv.withholdingVoucherNo}.pdf")
                                        }
                                    },
                                    onSharePdf = {
                                        if (company != null) {
                                            val bytes = ErpPdfGenerator.buildSeniatWithholdingPdf(company, inv, context)
                                            ErpPdfGenerator.sharePdf(
                                                context = context,
                                                fileName = "Retencion_SENIAT_${inv.withholdingVoucherNo}.pdf",
                                                pdfBytes = bytes,
                                                subject = "Comprobante SENIAT ${inv.withholdingVoucherNo}"
                                            )
                                        }
                                    }
                                )
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                2 -> {
                    SpecialServicesTabContent(
                        services = snapshot.specialServices,
                        bcvRate = bcv,
                        linkedNotes = snapshot.deliveryNotes,
                        onEditService = { svc ->
                            editingSpecialService = svc
                            showSpecialServiceDialog = true
                        },
                        onUpdateStatus = onUpdateSpecialServiceStatus,
                        onDeleteService = onDeleteSpecialService,
                        onDispatchForService = {
                            onNotify("Abre Entregas y selecciona el Servicio Especial '${it.serviceCode}' para emitir la Nota de Entrega.")
                            onOpenDeliveryNotesForService()
                        },
                        onReturnForService = {
                            onNotify("Abre Entregas y selecciona 'Retorno' para el Servicio Especial '${it.serviceCode}'.")
                            onOpenDeliveryNotesForService()
                        }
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
                        Text("Esta factura no aplica retención IVA; se notificará el comprobante de pago.", style = MaterialTheme.typography.labelSmall, color = AmberTertiary)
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
                                        "Notificación de Pago y Retención IVA ${finalInv.withholdingVoucherNo} — Fact. ${finalInv.invoiceNumber} (${company.shortName})"
                                    } else {
                                        "Comprobante de Pago Fact. ${finalInv.invoiceNumber} — ${company.shortName}"
                                    }
                                )
                                putExtra(Intent.EXTRA_TEXT, body)
                                if (pdfFile != null) {
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                            }
                            context.startActivity(Intent.createChooser(intent, "Enviar comprobante a ${parsedEmails.size} correo(s)"))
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

    if (showSpecialServiceDialog && company != null) {
        SpecialServiceEditorDialog(
            company = company,
            existing = editingSpecialService,
            existingCount = snapshot.specialServices.size,
            availableMachinery = snapshot.machineryAssets,
            onDismiss = {
                showSpecialServiceDialog = false
                editingSpecialService = null
            },
            onSave = { id, code, client, site, desc, date, sup, cost, billed, status, notes, machIds, machSummary ->
                onSaveSpecialService(id, company.id, code, client, site, desc, date, sup, cost, billed, status, notes, machIds, machSummary)
                showSpecialServiceDialog = false
                editingSpecialService = null
            }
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

    val filtered = remember(entries, filter) {
        entries.filter { filter == null || it.typeEnum() == filter }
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
                    accentColor = EmeraldSuccess,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    title = "Egresos",
                    value = formatUsd(totalExpenseUsd),
                    subtitle = formatBs(totalExpenseUsd, bcvRate),
                    icon = Icons.Rounded.ArrowDownward,
                    accentColor = CrimsonDanger,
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
                accentColor = if (netBalanceUsd >= 0.0) NavyPrimary else CrimsonDanger,
                modifier = Modifier.fillMaxWidth()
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
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar asiento", tint = CrimsonDanger, modifier = Modifier.size(18.dp))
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
                        color = CyanSecondary,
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
    onRequestPaymentClick: () -> Unit,
    onPayClick: () -> Unit,
    onSendRetencionClick: () -> Unit,
    onRefundClick: () -> Unit,
    onSaveSeniatPdf: () -> Unit,
    onShareSeniatPdf: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val status = invoice.statusEnum()
    val stage = invoice.workflowStageEnum()
    val (pillBg, pillFg) = when (status) {
        InvoiceStatus.PAGADA -> EmeraldContainer to EmeraldSuccess
        InvoiceStatus.ABONADA -> AmberContainer to AmberTertiary
        InvoiceStatus.PENDIENTE -> CrimsonContainer to CrimsonDanger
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
                        text = "RIF ${invoice.supplierRif.ifBlank { "-" }} • Ctrl ${invoice.controlNumber.ifBlank { "-" }} • Vence ${invoice.dueDate}",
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
                    },
                    contentColor = when (stage) {
                        InvoiceWorkflowStage.RETENCION_ENVIADA -> EmeraldSuccess
                        InvoiceWorkflowStage.PAGADA_GERENCIA -> CyanSecondary
                        InvoiceWorkflowStage.SOLICITUD_PAGO_ADMIN -> AmberTertiary
                        InvoiceWorkflowStage.CARGADA_COMPRAS -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                if (invoice.paymentProofRef.isNotBlank()) {
                    StatusPill(
                        label = "Comp: ${invoice.paymentProofRef}",
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldSuccess
                    )
                }
                if (invoice.paymentBsAmount > 0.0) {
                    StatusPill(
                        label = "Bs. ${String.format(Locale.US, "%,.2f", invoice.paymentBsAmount)}",
                        containerColor = CyanContainer,
                        contentColor = CyanSecondary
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
                    Text(formatUsd(invoice.netPayableUsd), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = NavyPrimary)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Ret. SENIAT (${invoice.withholdingPercent}%)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatUsd(invoice.withholdingUsd), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = CyanSecondary)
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
                color = if (status == InvoiceStatus.PAGADA) EmeraldSuccess else CyanSecondary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Abonado: ${formatUsd(invoice.paidUsd)} • Equiv. Saldo: ${formatBs(invoice.remainingUsd(), bcvRate)}" +
                    if (invoice.lastPaymentRef.isNotBlank()) " • Últ.: ${invoice.lastPaymentRef}" else "",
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
                    color = EmeraldSuccess
                )
            }

            if (invoice.hasRefund()) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = AmberContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, AmberTertiary.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Reintegro registrado: ${formatUsd(invoice.refundUsd)} (Ref: ${invoice.refundRef.ifBlank { "-" }}) • ${invoice.refundReason}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberTertiary,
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
                OutlinedButton(
                    onClick = onRefundClick,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("refund_invoice_button_${invoice.id}")
                ) {
                    Icon(Icons.Rounded.CurrencyExchange, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Reintegro")
                }
                if (status == InvoiceStatus.PENDIENTE && invoice.paidUsd == 0.0) {
                    IconButton(onClick = onDeleteClick) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar factura", tint = CrimsonDanger)
                    }
                }

                if (status != InvoiceStatus.PAGADA) {
                    if (stage == InvoiceWorkflowStage.CARGADA_COMPRAS &&
                        (activeRole == ErpUserRole.ADMINISTRACION || activeRole == ErpUserRole.GERENCIA)
                    ) {
                        FilledTonalButton(
                            onClick = onRequestPaymentClick,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("submit_payment_request_${invoice.id}")
                        ) {
                            Text("Solicitar Pago (Bs.)")
                        }
                    }
                    if (activeRole.canPayInvoices) {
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
                    (activeRole == ErpUserRole.ADMINISTRACION || activeRole == ErpUserRole.GERENCIA)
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
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldSuccess, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ciclo Cerrado", style = MaterialTheme.typography.labelMedium, color = EmeraldSuccess, fontWeight = FontWeight.Bold)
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
                        color = NavyPrimary
                    )
                    Text(
                        "${invoice.supplierName} • RIF ${invoice.supplierRif.ifBlank { "-" }}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusPill(
                    label = "Ret. ${invoice.withholdingPercent}%",
                    containerColor = CyanContainer,
                    contentColor = CyanSecondary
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
                color = CyanSecondary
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
