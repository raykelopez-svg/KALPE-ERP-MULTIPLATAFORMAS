package com.kalpe.app.ui.screens

import com.kalpe.app.ui.components.spotlightTarget

import com.kalpe.app.ui.theme.kalpeColors
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.PendingActions
import androidx.compose.material.icons.rounded.PrecisionManufacturing
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ShoppingCartCheckout
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.importer.ImportEntityType
import com.kalpe.app.data.model.AttachedAiDocument
import com.kalpe.app.data.model.ExecutiveAiMode
import com.kalpe.app.data.model.InvoiceStatus
import com.kalpe.app.data.model.MachineryStatus
import com.kalpe.app.data.model.MaintenanceStatus
import com.kalpe.app.data.model.PdfTextOverrides
import com.kalpe.app.data.model.PurchaseStatus
import com.kalpe.app.data.model.UserEnergyLevel
import com.kalpe.app.data.pdf.ErpPdfGenerator
import com.kalpe.app.ui.components.CompanyLogoBadge
import com.kalpe.app.ui.components.DashboardChartsSection
import com.kalpe.app.ui.components.DashboardDailyAlertsBanner
import com.kalpe.app.ui.components.ExecutiveDepartmentKpiBoard
import com.kalpe.app.ui.components.InventoryExportDialog
import com.kalpe.app.ui.components.KpiCard
import com.kalpe.app.ui.components.PdfPreviewDialog
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatBs
import com.kalpe.app.ui.components.formatQty
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.ui.theme.AmberTertiary
import com.kalpe.app.ui.theme.CrimsonContainer
import com.kalpe.app.ui.theme.CrimsonDanger
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.ui.theme.NavyPrimary
import com.kalpe.app.ui.theme.NavyPrimaryDark
import com.kalpe.app.viewmodel.AiPanelState
import com.kalpe.app.viewmodel.ErpAlertItem
import com.kalpe.app.viewmodel.ErpDestination
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    snapshot: ErpWorkspaceSnapshot,
    aiState: AiPanelState,
    executiveAiMode: ExecutiveAiMode = ExecutiveAiMode.INTEGRAL_3_EN_1,
    executiveEnergyLevel: UserEnergyLevel = UserEnergyLevel.ESTABLE,
    attachedAiDocument: AttachedAiDocument? = null,
    allowedDestinations: Set<ErpDestination> = ErpDestination.entries.toSet(),
    onSelectAiMode: (ExecutiveAiMode) -> Unit = {},
    onSelectEnergyLevel: (UserEnergyLevel) -> Unit = {},
    onAttachAiDocumentUri: (Uri) -> Unit = {},
    onClearAiDocument: () -> Unit = {},
    onCancelAi: () -> Unit = {},
    onRequestAiBriefing: (customQuestion: String) -> Unit,
    onGenerateCriticalPurchase: () -> Unit,
    dailyAlerts: List<ErpAlertItem> = emptyList(),
    onOpenAlertsCenter: () -> Unit = {},
    onSelectAlert: (ErpAlertItem) -> Unit = {},
    onOpenImporter: (ImportEntityType) -> Unit,
    onNavigate: (ErpDestination) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    var showExportDialog by remember { mutableStateOf(false) }
    var showDossierPreview by remember { mutableStateOf(false) }
    var aiCustomQuestion by remember { mutableStateOf("") }

    val attachDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onAttachAiDocumentUri(uri)
    }

    val bcv = snapshot.settings.bcvRate
    val totalInventoryUsd = remember(snapshot.products) { snapshot.products.sumOf { it.totalValueUsd() } }
    val criticalProducts = remember(snapshot.products) { snapshot.products.filter { it.belowMinimum() } }
    val activeNotes = remember(snapshot.deliveryNotes) { snapshot.deliveryNotes.count { !it.voided() } }
    val pendingApprovals = remember(snapshot.purchaseRequests) { snapshot.purchaseRequests.count { it.status == PurchaseStatus.PENDIENTE.code } }
    val activeWorkers = remember(snapshot.workers) { snapshot.workers.count { it.isActive() } }
    val operationalMachines = remember(snapshot.machineryAssets) { snapshot.machineryAssets.count { it.statusEnum() == MachineryStatus.OPERATIVA } }
    val pendingMaint = remember(snapshot.maintenanceTasks) { snapshot.maintenanceTasks.count { it.statusEnum() == MaintenanceStatus.PENDIENTE } }
    val openInvoices = remember(snapshot.vendorInvoices) {
        snapshot.vendorInvoices.filter {
            it.status != InvoiceStatus.PAGADA.code && it.status != InvoiceStatus.ANULADA.code
        }
    }
    val cxpPendingUsd = remember(openInvoices) { openInvoices.sumOf { it.remainingUsd() } }
    val seniatRetainedUsd = remember(snapshot.vendorInvoices) {
        snapshot.vendorInvoices
            .filter { it.status != InvoiceStatus.ANULADA.code }
            .sumOf { it.withholdingUsd }
    }
    val currentAiText = when (aiState) {
        is AiPanelState.Success -> aiState.text
        is AiPanelState.Streaming -> aiState.text
        else -> ""
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Executive Company Banner
        item {
            val company = snapshot.activeCompany
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.horizontalGradient(listOf(NavyPrimaryDark, NavyPrimary, Color(0xFF1E4E79))),
                        shape = RoundedCornerShape(18.dp)
                    )
                    .padding(18.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (company != null) {
                            CompanyLogoBadge(
                                companyName = company.shortName.ifBlank { company.name },
                                size = 48.dp,
                                company = company
                            )
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = company?.name ?: "Sin empresa activa",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "RIF ${company?.rif ?: "-"} • ${company?.warehouseName ?: "Almacén"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFB6C8DF)
                            )
                        }
                        if (company != null) {
                            Spacer(Modifier.width(8.dp))
                            StatusPill(
                                label = if (company.withholdingAgent) "Retención IVA ${company.withholdingPercent}%" else "No Retiene IVA",
                                containerColor = Color.White.copy(alpha = 0.16f),
                                contentColor = Color.White
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.spotlightTarget("dashboard_quick_actions")
                    ) {
                        FilledTonalButton(
                            onClick = { onOpenImporter(ImportEntityType.PRODUCTS) },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = CyanSecondary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .testTag("quick_import_file_button")
                                .spotlightTarget("quick_import_file_button")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importar Archivo")
                        }
                        FilledTonalButton(
                            onClick = { showExportDialog = true },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = EmeraldSuccess,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.testTag("quick_export_excel_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Exportar")
                        }
                        if (ErpDestination.MRP in allowedDestinations) {
                            FilledTonalButton(
                                onClick = { onNavigate(ErpDestination.MRP) },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.18f),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.testTag("quick_mrp_button")
                            ) {
                                Icon(Icons.Rounded.Analytics, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Proyección MRP")
                            }
                        }
                        if (ErpDestination.DELIVERIES in allowedDestinations) {
                            FilledTonalButton(
                                onClick = { onNavigate(ErpDestination.DELIVERIES) },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.16f),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.testTag("quick_delivery_button")
                            ) {
                                Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Entregas")
                            }
                        }
                        if (ErpDestination.EPP in allowedDestinations) {
                            FilledTonalButton(
                                onClick = { onNavigate(ErpDestination.EPP) },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.16f),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.testTag("quick_epp_button")
                            ) {
                                Icon(Icons.Rounded.HealthAndSafety, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("EPP y Uniformes")
                            }
                        }
                        if (ErpDestination.MACHINERY in allowedDestinations) {
                            FilledTonalButton(
                                onClick = { onNavigate(ErpDestination.MACHINERY) },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.16f),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.testTag("quick_machinery_button")
                            ) {
                                Icon(Icons.Rounded.PrecisionManufacturing, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Maquinarias")
                            }
                        }
                        if (ErpDestination.FINANCE in allowedDestinations) {
                            FilledTonalButton(
                                onClick = { onNavigate(ErpDestination.FINANCE) },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.18f),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.testTag("quick_finance_button")
                            ) {
                                Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Administración y Contabilidad")
                            }
                        }
                    }
                }
            }
        }

        // Daily Operational Alerts & Pending Tasks Summary
        item {
            DashboardDailyAlertsBanner(
                alerts = dailyAlerts,
                onOpenAllAlerts = onOpenAlertsCenter,
                onSelectAlert = onSelectAlert
            )
        }

        // KPI Bento Grid (2x2)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KpiCard(
                        title = "Valor Inventario",
                        value = formatUsd(totalInventoryUsd),
                        subtitle = formatBs(totalInventoryUsd, bcv),
                        icon = Icons.Rounded.AccountBalanceWallet,
                        accentColor = kalpeColors.navy,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Stock Crítico",
                        value = "${criticalProducts.size} ítems",
                        subtitle = "De ${snapshot.products.size} códigos SKU",
                        icon = Icons.Rounded.WarningAmber,
                        accentColor = if (criticalProducts.isNotEmpty()) CrimsonDanger else EmeraldSuccess,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KpiCard(
                        title = "Notas Emitidas",
                        value = "$activeNotes",
                        subtitle = "${snapshot.clientDotations.size} dotaciones MRP",
                        icon = Icons.Rounded.LocalShipping,
                        accentColor = kalpeColors.slate,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Por Aprobar",
                        value = "$pendingApprovals órdenes",
                        subtitle = "${snapshot.supplierPrices.size} precios de proveedores",
                        icon = Icons.Rounded.PendingActions,
                        accentColor = kalpeColors.warning,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KpiCard(
                        title = "Personal EPP",
                        value = "$activeWorkers activos",
                        subtitle = "${snapshot.eppRecords.size} actas LOPCYMAT",
                        icon = Icons.Rounded.HealthAndSafety,
                        accentColor = kalpeColors.success,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Flota Equipos",
                        value = "$operationalMachines / ${snapshot.machineryAssets.size}",
                        subtitle = "$pendingMaint visitas pendientes",
                        icon = Icons.Rounded.PrecisionManufacturing,
                        accentColor = kalpeColors.navy,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KpiCard(
                        title = "Cuentas por Pagar",
                        value = formatUsd(cxpPendingUsd),
                        subtitle = "${openInvoices.size} facturas abiertas",
                        icon = Icons.Rounded.AccountBalance,
                        accentColor = if (cxpPendingUsd > 0.0) kalpeColors.danger else kalpeColors.success,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Retenciones SENIAT",
                        value = formatUsd(seniatRetainedUsd),
                        subtitle = formatBs(seniatRetainedUsd, bcv),
                        icon = Icons.Rounded.ReceiptLong,
                        accentColor = kalpeColors.slate,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Phase 6: Interactive Executive BI Charts
        item {
            DashboardChartsSection(snapshot = snapshot)
        }

        // Indicadores de Gestión y Eficiencia por Departamento (1:1 Multiplataforma)
        item {
            ExecutiveDepartmentKpiBoard(
                snapshot = snapshot,
                onNavigate = onNavigate,
                onNotify = onNotify
            )
        }

        // Unified 3-in-1 Gemini AI Executive Decision Advisor Card
        item {
            val isAiRunning = aiState is AiPanelState.Loading || aiState is AiPanelState.Streaming
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.2.dp, CyanSecondary.copy(alpha = 0.5f)),
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("executive_ai_advisor_card")
                    .spotlightTarget("executive_ai_advisor_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Asesor Gerencial IA 3-en-1",
                                tint = kalpeColors.slate,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Asesor Gerencial IA 3-en-1",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = executiveAiMode.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        if (isAiRunning) {
                            OutlinedButton(
                                onClick = onCancelAi,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = kalpeColors.danger),
                                modifier = Modifier.testTag("cancel_executive_ai_button")
                            ) {
                                Icon(Icons.Rounded.StopCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Cancelar")
                            }
                        } else {
                            FilledTonalButton(
                                onClick = { onRequestAiBriefing(aiCustomQuestion.trim()) },
                                modifier = Modifier.testTag("run_executive_ai_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Analizar")
                            }
                        }
                    }

                    // Mode Selector Chips (Integral, CEO Crítico, Energía, 5 Ideas)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ExecutiveAiMode.entries.forEach { mode ->
                            FilterChip(
                                selected = executiveAiMode == mode,
                                onClick = { onSelectAiMode(mode) },
                                label = { Text(mode.shortLabel) },
                                modifier = Modifier.testTag("ai_mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    // Energy Level selector when Integral or Enfoque de Energía is active
                    if (executiveAiMode == ExecutiveAiMode.INTEGRAL_3_EN_1 || executiveAiMode == ExecutiveAiMode.ENFOQUE_ENERGIA) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Tu nivel de energía hoy:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                UserEnergyLevel.entries.forEach { lvl ->
                                    FilterChip(
                                        selected = executiveEnergyLevel == lvl,
                                        onClick = { onSelectEnergyLevel(lvl) },
                                        label = { Text(lvl.label) },
                                        modifier = Modifier.testTag("ai_energy_${lvl.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    // Optional custom directive + document attachment
                    OutlinedTextField(
                        value = aiCustomQuestion,
                        onValueChange = { aiCustomQuestion = it },
                        label = { Text("Consulta, decisión o propuesta a auditar (opcional)") },
                        placeholder = { Text("Ej: ¿Conviene abrir nuevo servicio en Valencia o bajar stock?") },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_custom_question_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { attachDocLauncher.launch(arrayOf("*/*")) },
                            enabled = !isAiRunning,
                            modifier = Modifier.testTag("ai_attach_document_button")
                        ) {
                            Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Adjuntar Doc (PDF/Excel/Word/Img)")
                        }
                    }

                    if (attachedAiDocument != null) {
                        Surface(
                            color = kalpeColors.slateContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Adjunto: ${attachedAiDocument.fileName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = kalpeColors.navy,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = onClearAiDocument) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Quitar documento adjunto")
                                }
                            }
                        }
                    }

                    when (aiState) {
                        AiPanelState.Idle -> {
                            Text(
                                text = "Selecciona un modo (Integral 3-en-1, CEO Crítico, Energía o 5 Ideas), adjunta un documento si deseas y pulsa \"Analizar\" para auditar ${snapshot.activeCompany?.shortName ?: "tu empresa"}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AiPanelState.Loading -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text("Ejecutando ${executiveAiMode.label} sobre los datos reales...", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        is AiPanelState.Streaming -> {
                            Text(
                                text = aiState.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        is AiPanelState.Success -> {
                            Text(
                                text = aiState.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        is AiPanelState.Error -> {
                            Surface(
                                color = kalpeColors.dangerContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = aiState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = kalpeColors.danger
                                    )
                                    FilledTonalButton(
                                        onClick = { onRequestAiBriefing(aiCustomQuestion.trim()) },
                                        modifier = Modifier.testTag("retry_executive_ai_button")
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Reintentar Análisis")
                                    }
                                }
                            }
                        }
                    }

                    // Executive Dossier PDF with mandatory Visual Preview
                    val activeComp = snapshot.activeCompany
                    FilledTonalButton(
                        onClick = { showDossierPreview = true },
                        enabled = activeComp != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_executive_dossier_pdf_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Vista Previa, Imprimir o Compartir Dossier Gerencial PDF")
                    }
                }
            }
        }

        // Critical Stock Alerts Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Alertas de Stock Mínimo",
                    style = MaterialTheme.typography.titleMedium
                )
                if (criticalProducts.isNotEmpty()) {
                    Button(
                        onClick = {
                            onGenerateCriticalPurchase()
                            onNavigate(ErpDestination.PURCHASES)
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("auto_restock_button")
                    ) {
                        Icon(Icons.Rounded.ShoppingCartCheckout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Crear Solicitud")
                    }
                }
            }
        }

        if (criticalProducts.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = kalpeColors.successContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = kalpeColors.success)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Todos los productos de esta empresa están sobre su stock mínimo.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF065F46)
                        )
                    }
                }
            }
        } else {
            items(criticalProducts, key = { it.id }) { prod ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, CrimsonDanger.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = prod.description,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${prod.sku} • ${prod.category} • Costo ${formatUsd(prod.averageCostUsd)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusPill(
                            label = "${formatQty(prod.currentStock)} / Mín ${formatQty(prod.minStock)} ${prod.uom}",
                            containerColor = kalpeColors.dangerContainer,
                            contentColor = kalpeColors.danger
                        )
                    }
                }
            }
        }
    }

    if (showExportDialog) {
        InventoryExportDialog(
            snapshot = snapshot,
            onDismiss = { showExportDialog = false },
            onResultMessage = onNotify
        )
    }

    if (showDossierPreview && snapshot.activeCompany != null) {
        val activeComp = snapshot.activeCompany
        PdfPreviewDialog(
            documentTitle = "Vista Previa — Dossier Gerencial ${activeComp.shortName}",
            fileName = "Dossier_Gerencial_${activeComp.shortName}.pdf",
            shareSubject = "Dossier Gerencial Integral - ${activeComp.shortName}",
            initialOverrides = PdfTextOverrides(
                title = "DOSSIER GERENCIAL INTEGRAL",
                headerNote = activeComp.pdfHeaderNote,
                footerNote = activeComp.pdfFooterNote
            ),
            buildPdf = { _ ->
                ErpPdfGenerator.buildExecutiveDossierPdf(
                    company = activeComp,
                    bcvRate = bcv,
                    products = snapshot.products,
                    purchaseRequests = snapshot.purchaseRequests,
                    vendorInvoices = snapshot.vendorInvoices,
                    workers = snapshot.workers,
                    machineryAssets = snapshot.machineryAssets,
                    maintenanceTasks = snapshot.maintenanceTasks,
                    aiBriefingText = currentAiText,
                    context = context
                )
            },
            onDismiss = { showDossierPreview = false },
            onNotify = onNotify
        )
    }
}
