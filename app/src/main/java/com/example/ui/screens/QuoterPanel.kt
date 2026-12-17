package com.example.ui.screens

import android.content.Context
import android.net.Uri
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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.PriceCheck
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShoppingCartCheckout
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.LogisticsMode
import com.example.data.model.Product
import com.example.data.model.QuoteBatchMode
import com.example.data.model.QuoteDraftLine
import com.example.data.model.Supplier
import com.example.data.model.SupplierCorridorPlan
import com.example.data.model.SupplierPriceEntry
import com.example.data.pdf.ErpPdfGenerator
import com.example.data.pdf.QuoteExecutivePdfGenerator
import com.example.ui.components.ErpEmptyState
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
import com.example.viewmodel.ErpWorkspaceSnapshot
import com.example.viewmodel.QuoteAiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuoterPanel(
    snapshot: ErpWorkspaceSnapshot,
    draftLines: List<QuoteDraftLine>,
    corridorPlans: List<SupplierCorridorPlan>,
    quoteAiState: QuoteAiState,
    batchMode: QuoteBatchMode,
    batchTitle: String,
    respectMinOrder: Boolean,
    proximityWeight: Double,
    requesterName: String,
    onSetBatchMode: (QuoteBatchMode) -> Unit,
    onSetBatchTitle: (String) -> Unit,
    onSetRespectMinOrder: (Boolean) -> Unit,
    onSetProximityWeight: (Double) -> Unit,
    onAddProductsBatch: (List<Pair<Product, Double>>, String) -> Unit,
    onImportBatchUri: (Context, Uri) -> Unit,
    onLoadSampleSpotLot: () -> Unit,
    onUpdateQty: (String, Double) -> Unit,
    onAssignSupplier: (String, String, Double, String, Double) -> Unit,
    onAutoAssignLowest: () -> Unit,
    onRemoveLine: (String) -> Unit,
    onClearDraft: () -> Unit,
    onOptimizeWithAi: () -> Unit,
    onGenerateOrders: (titlePrefix: String, comparisonNotes: String, selectedSupplierReason: String) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    var showBatchPickerDialog by remember { mutableStateOf(false) }
    var showGenerateDialog by remember { mutableStateOf(false) }
    var showRoutePlannerDialog by remember { mutableStateOf(false) }
    val company = snapshot.activeCompany
    val bcv = snapshot.settings.bcvRate

    val pricesBySku = remember(snapshot.supplierPrices) {
        snapshot.supplierPrices.groupBy { it.productSku.trim().uppercase(Locale.ROOT) }
    }

    // Build unified selectable catalog: active company inventory + all SKUs available in master price matrix
    val selectableCatalog = remember(snapshot.products, snapshot.allProducts, snapshot.supplierPrices, company?.id) {
        val cid = company?.id.orEmpty()
        val bySku = linkedMapOf<String, Product>()
        snapshot.products.forEach { prod ->
            bySku[prod.sku.trim().uppercase(Locale.ROOT)] = prod
        }
        snapshot.allProducts.forEach { prod ->
            val key = prod.sku.trim().uppercase(Locale.ROOT)
            if (key !in bySku) bySku[key] = prod.copy(companyId = cid)
        }
        pricesBySku.forEach { (skuKey, offers) ->
            if (skuKey !in bySku && offers.isNotEmpty()) {
                val sample = offers.first()
                bySku[skuKey] = Product(
                    id = "spot_$skuKey",
                    companyId = cid,
                    sku = skuKey,
                    category = "Matriz Maestra",
                    description = sample.productDescription.ifBlank { "Artículo $skuKey" },
                    uom = sample.presentation.takeWhile { it.isLetter() }.ifBlank { "UND" },
                    ivaPercent = 16,
                    averageCostUsd = offers.minOfOrNull { it.netBasePriceUsd(16) } ?: 0.0
                )
            }
        }
        bySku.values.sortedBy { it.sku }
    }

    val importBatchLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportBatchUri(context, uri)
        }
    }

    val saveExecutivePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null && company != null && draftLines.isNotEmpty()) {
            runCatching {
                val aiOpt = (quoteAiState as? QuoteAiState.Success)?.optimization
                val bytes = QuoteExecutivePdfGenerator.buildManagementQuotationPdf(
                    context = context,
                    company = company,
                    batchTitle = batchTitle.ifBlank { batchMode.label },
                    requesterName = requesterName,
                    mode = batchMode,
                    lines = draftLines,
                    plans = corridorPlans,
                    allSuppliers = snapshot.suppliers,
                    allPrices = snapshot.supplierPrices,
                    bcvRate = bcv,
                    aiOptimization = aiOpt
                )
                ErpPdfGenerator.writeBytesToUri(context, uri, bytes).getOrThrow()
            }.onSuccess {
                onNotify("PDF Cotización General para Gerencia guardado.")
            }.onFailure { err ->
                onNotify(err.localizedMessage ?: "Error guardando PDF de Cotización General.")
            }
        }
    }

    val subtotalUsd = corridorPlans.sumOf { it.subtotalUsd }
    val ivaUsd = corridorPlans.sumOf { it.ivaUsd }
    val withholdingUsd = corridorPlans.sumOf { it.withholdingUsd }
    val transportRealUsd = corridorPlans.sumOf { it.freightUsd }
    val logisticsSavingsUsd = corridorPlans.sumOf { it.logisticsSavingsUsd }
    val grandTotalWithLogistics = subtotalUsd + ivaUsd + transportRealUsd
    val grandNetUsd = corridorPlans.sumOf { it.netPayableUsd }
    val marketSavingsUsd = draftLines.sumOf { it.marketSavingsUsd }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Batch Spot Quoter Header & Rules
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cotizador por Lotes (Puntual / MRP)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${company?.shortName ?: "Empresa"} • ${
                                    if (company?.withholdingAgent == true) "Agente Ret. IVA (${company.withholdingPercent}%)"
                                    else "NO Agente Ret. IVA (0%)"
                                }",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (company?.withholdingAgent == true) MaterialTheme.colorScheme.primary else AmberTertiary
                            )
                        }
                        StatusPill(
                            label = "${draftLines.size} ítem(s)",
                            containerColor = CyanContainer,
                            contentColor = CyanSecondary
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuoteBatchMode.entries.forEach { m ->
                            FilterChip(
                                selected = batchMode == m,
                                onClick = { onSetBatchMode(m) },
                                label = { Text(m.shortLabel) },
                                modifier = Modifier.testTag("quote_mode_${m.name.lowercase()}")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = batchTitle,
                        onValueChange = onSetBatchTitle,
                        label = { Text("Concepto / Nombre del Lote de Cotización") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quote_batch_title_input")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = respectMinOrder,
                            onClick = { onSetRespectMinOrder(!respectMinOrder) },
                            label = { Text(if (respectMinOrder) "Respeta Mínimo" else "Mínimo Libre") },
                            modifier = Modifier.testTag("quote_respect_min_chip")
                        )
                        listOf(0.0 to "Cercanía 0%", 0.05 to "Cercanía 5%", 0.10 to "Cercanía 10%").forEach { (w, lbl) ->
                            FilterChip(
                                selected = kotlin.math.abs(proximityWeight - w) < 0.005,
                                onClick = { onSetProximityWeight(w) },
                                label = { Text(lbl) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showBatchPickerDialog = true },
                            enabled = selectableCatalog.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quoter_add_product_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Añadir Ítems")
                        }
                        FilledTonalButton(
                            onClick = {
                                importBatchLauncher.launch(
                                    arrayOf(
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "application/vnd.ms-excel",
                                        "*/*"
                                    )
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quoter_import_batch_button")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Importar Lote")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onLoadSampleSpotLot,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quoter_load_sample_lot_button")
                        ) {
                            Icon(Icons.Rounded.PlaylistAddCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Lote Ejemplo (10)")
                        }
                        OutlinedButton(
                            onClick = onAutoAssignLowest,
                            enabled = draftLines.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quoter_auto_lowest_button")
                        ) {
                            Icon(Icons.Rounded.PriceCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Auto-Optimizar")
                        }
                    }
                }
            }
        }

        if (draftLines.isEmpty()) {
            item {
                ErpEmptyState(
                    icon = Icons.Rounded.ShoppingCartCheckout,
                    title = "Cotizador Puntual por Lotes vacío",
                    subtitle = "Añade uno o varios productos en lote, importa un archivo CSV/Excel de requerimientos, carga el Lote Ejemplo de 10 ítems o envía necesidades desde Proyección MRP."
                )
            }
        } else {
            // 5-Second Executive Summary Card + Management PDF CTA
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Resumen Gerencial del Lote (${corridorPlans.size} proveedor(es))",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SummaryMiniKpi(
                                title = "Total c/Logística",
                                value = formatUsd(grandTotalWithLogistics),
                                subtitle = formatBs(grandTotalWithLogistics, bcv),
                                modifier = Modifier.weight(1f)
                            )
                            SummaryMiniKpi(
                                title = "Neto a Pagar",
                                value = formatUsd(grandNetUsd),
                                subtitle = if (withholdingUsd > 0.01) "Ret. IVA -${formatUsd(withholdingUsd)}" else "Sin retención IVA",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SummaryMiniKpi(
                                title = "Transporte Real",
                                value = formatUsd(transportRealUsd),
                                subtitle = if (logisticsSavingsUsd > 0.01) "Ahorro ${formatUsd(logisticsSavingsUsd)}" else "Corredores Boleíta",
                                modifier = Modifier.weight(1f)
                            )
                            SummaryMiniKpi(
                                title = "Ahorro vs. Mercado",
                                value = formatUsd(marketSavingsUsd),
                                subtitle = "vs. promedio ofertas",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // General Management Quotation PDF Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                                    val slug = (company?.shortName ?: "EMPRESA").replace(" ", "_")
                                    saveExecutivePdfLauncher.launch("Cotizacion_General_${slug}_$stamp.pdf")
                                },
                                enabled = company != null,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_management_quote_pdf_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PDF Gerencia")
                            }
                            OutlinedButton(
                                onClick = {
                                    if (company != null) {
                                        runCatching {
                                            val aiOpt = (quoteAiState as? QuoteAiState.Success)?.optimization
                                            val bytes = QuoteExecutivePdfGenerator.buildManagementQuotationPdf(
                                                context = context,
                                                company = company,
                                                batchTitle = batchTitle.ifBlank { batchMode.label },
                                                requesterName = requesterName,
                                                mode = batchMode,
                                                lines = draftLines,
                                                plans = corridorPlans,
                                                allSuppliers = snapshot.suppliers,
                                                allPrices = snapshot.supplierPrices,
                                                bcvRate = bcv,
                                                aiOptimization = aiOpt
                                            )
                                            val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                                            val slug = company.shortName.replace(" ", "_")
                                            ErpPdfGenerator.sharePdf(
                                                context = context,
                                                fileName = "Cotizacion_General_${slug}_$stamp.pdf",
                                                pdfBytes = bytes,
                                                subject = "Cotización General Gerencia — ${company.shortName}"
                                            )
                                        }.onFailure { err ->
                                            onNotify(err.localizedMessage ?: "No se pudo compartir el PDF Gerencial.")
                                        }
                                    }
                                },
                                enabled = company != null,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("share_management_quote_pdf_button")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Compartir PDF")
                            }
                        }
                    }
                }
            }

            // Line Items with Side-by-Side Supplier Comparison
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Análisis Comparativo por Ítem (${draftLines.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    TextButton(onClick = onClearDraft) {
                        Text("Limpiar", color = CrimsonDanger)
                    }
                }
            }

            items(draftLines, key = { it.product.sku }) { line ->
                val offers = pricesBySku[line.product.sku.trim().uppercase(Locale.ROOT)].orEmpty()
                    .sortedBy { it.netBasePriceUsd(line.product.ivaPercent) }
                QuoteLineCard(
                    line = line,
                    offers = offers,
                    allSuppliers = snapshot.suppliers,
                    onUpdateQty = { newQty -> onUpdateQty(line.product.sku, newQty) },
                    onAssignSupplier = { supId, price, pres, pack ->
                        onAssignSupplier(line.product.sku, supId, price, pres, pack)
                    },
                    onRemove = { onRemoveLine(line.product.sku) }
                )
            }

            // PLAN_TRANSPORTE Section + Interactive Vehicle Route Planner
            item {
                HorizontalDivider()
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Route, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Plan de Transporte (${corridorPlans.size} OC)",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    FilledTonalButton(
                        onClick = { showRoutePlannerDialog = true },
                        modifier = Modifier.testTag("open_vehicle_route_planner_button")
                    ) {
                        Icon(Icons.Rounded.DirectionsCar, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ruta y Gastos")
                    }
                }
            }

            items(corridorPlans, key = { it.supplier.id }) { plan ->
                CorridorPlanCard(
                    plan = plan,
                    bcvRate = bcv,
                    onOpenMaps = { openGoogleMapsLocation(context, plan.supplier.mapsUrl, plan.supplier.address, plan.supplier.name) }
                )
            }

            // Gemini AI Quote Optimizer Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.2.dp, CyanSecondary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = CyanSecondary)
                                Spacer(Modifier.width(6.dp))
                                Text("Optimizador IA de Compras", style = MaterialTheme.typography.titleSmall, color = CyanSecondary)
                            }
                            FilledTonalButton(
                                onClick = onOptimizeWithAi,
                                enabled = quoteAiState !is QuoteAiState.Loading,
                                modifier = Modifier.testTag("optimize_quote_ai_button")
                            ) {
                                if (quoteAiState is QuoteAiState.Loading) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Optimizar IA")
                                }
                            }
                        }

                        when (quoteAiState) {
                            QuoteAiState.Idle -> {
                                Text(
                                    text = "Analiza con IA si conviene consolidar ítems para alcanzar Delivery Gratis, reducir viajes en corredores de Boleíta y optimizar flujo de caja SENIAT. El dictamen también se incluirá en el PDF Gerencial.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            QuoteAiState.Loading -> {
                                Text("Evaluando precios, mínimos de entrega y corredores...", style = MaterialTheme.typography.bodySmall)
                            }
                            is QuoteAiState.Error -> {
                                Text(quoteAiState.message, style = MaterialTheme.typography.bodySmall, color = CrimsonDanger)
                            }
                            is QuoteAiState.Success -> {
                                val opt = quoteAiState.optimization
                                if (opt.estimatedSavingsUsd > 0.0) {
                                    StatusPill(
                                        label = "Ahorro potencial: ${formatUsd(opt.estimatedSavingsUsd)}",
                                        containerColor = EmeraldContainer,
                                        contentColor = EmeraldSuccess
                                    )
                                }
                                Text(opt.executiveSummary, style = MaterialTheme.typography.bodyMedium)
                                opt.consolidationTips.forEach { tip ->
                                    Text("• $tip", style = MaterialTheme.typography.bodySmall)
                                }
                                opt.logisticsWarnings.forEach { warn ->
                                    Text("⚠ $warn", style = MaterialTheme.typography.labelSmall, color = AmberTertiary)
                                }
                            }
                        }
                    }
                }
            }

            // Final Batch Purchase Order CTA
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Desembolso Neto Total", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = "${formatUsd(grandNetUsd)} (${formatBs(grandNetUsd, bcv)})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Button(
                                onClick = { showGenerateDialog = true },
                                enabled = corridorPlans.isNotEmpty(),
                                modifier = Modifier.testTag("generate_quote_pos_button")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Generar ${corridorPlans.size} OC")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBatchPickerDialog && selectableCatalog.isNotEmpty()) {
        BatchSelectQuoteProductsDialog(
            catalog = selectableCatalog,
            pricesBySku = pricesBySku,
            alreadyInDraft = draftLines.map { it.product.sku.uppercase(Locale.ROOT) }.toSet(),
            onDismiss = { showBatchPickerDialog = false },
            onConfirmBatch = { picked, obs ->
                onAddProductsBatch(picked, obs)
                showBatchPickerDialog = false
            }
        )
    }

    if (showGenerateDialog) {
        val defaultComparison = remember(draftLines, pricesBySku, snapshot.suppliers) {
            val supById = snapshot.suppliers.associateBy { it.id }
            draftLines.take(10).joinToString(" | ") { line ->
                val skuKey = line.product.sku.trim().uppercase(Locale.ROOT)
                val offers = pricesBySku[skuKey].orEmpty().sortedBy { it.netBasePriceUsd(line.product.ivaPercent) }
                val chosenName = supById[line.selectedSupplierId]?.name?.take(14) ?: "Asig."
                val comp = offers.take(3).joinToString(" vs ") { off ->
                    val net = off.netBasePriceUsd(line.product.ivaPercent)
                    val mark = if (off.supplierId == line.selectedSupplierId) "★" else ""
                    "$mark${off.supplierName.take(12)} $${String.format(Locale.US, "%.2f", net)}"
                }
                "${line.product.sku}: ${comp.ifBlank { "$chosenName $${String.format(Locale.US, "%.2f", line.unitBasePriceUsd)}" }}"
            }
        }
        val defaultReason = remember(corridorPlans, marketSavingsUsd) {
            val freeNames = corridorPlans.filter { it.meetsFreeDelivery }.joinToString(", ") { it.supplier.name }
            buildString {
                append("Mejor costo neto en matriz comparativa")
                if (marketSavingsUsd > 0.01) append(" (ahorro ${formatUsd(marketSavingsUsd)} vs. promedio)")
                if (freeNames.isNotBlank()) append(" + Delivery gratis ($freeNames)")
                append(".")
            }
        }
        var titlePrefix by remember(batchTitle) {
            mutableStateOf(batchTitle.ifBlank { batchMode.label })
        }
        var comparisonNotes by remember(defaultComparison) { mutableStateOf(defaultComparison) }
        var selectedSupplierReason by remember(defaultReason) { mutableStateOf(defaultReason) }

        AlertDialog(
            onDismissRequest = { showGenerateDialog = false },
            title = { Text("Generar ${corridorPlans.size} Órdenes de Compra") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Se emitirá 1 OC pendiente de aprobación exclusiva de Gerencia General por cada proveedor adjudicado (${company?.shortName ?: "empresa"}).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = titlePrefix,
                        onValueChange = { titlePrefix = it },
                        label = { Text("Concepto de la compra *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = selectedSupplierReason,
                        onValueChange = { selectedSupplierReason = it },
                        label = { Text("Por qué se escoge al proveedor (para Gerencia) *") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quote_selected_supplier_reason_input")
                    )
                    OutlinedTextField(
                        value = comparisonNotes,
                        onValueChange = { comparisonNotes = it },
                        label = { Text("Comparativo de ofertas de proveedores") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quote_comparison_notes_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onGenerateOrders(titlePrefix, comparisonNotes.trim(), selectedSupplierReason.trim())
                        showGenerateDialog = false
                    },
                    enabled = titlePrefix.trim().length >= 2
                ) { Text("Enviar a Gerencia") }
            },
            dismissButton = { TextButton(onClick = { showGenerateDialog = false }) { Text("Cancelar") } }
        )
    }

    if (showRoutePlannerDialog && corridorPlans.isNotEmpty()) {
        VehicleRoutePlannerDialog(
            plans = corridorPlans,
            bcvRate = bcv,
            onDismiss = { showRoutePlannerDialog = false }
        )
    }
}

@Composable
private fun SummaryMiniKpi(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun QuoteLineCard(
    line: QuoteDraftLine,
    offers: List<SupplierPriceEntry>,
    allSuppliers: List<Supplier>,
    onUpdateQty: (Double) -> Unit,
    onAssignSupplier: (String, Double, String, Double) -> Unit,
    onRemove: () -> Unit
) {
    var qtyInput by remember(line.quantity) { mutableStateOf(formatQty(line.quantity)) }
    var manualSupExpanded by remember { mutableStateOf(false) }
    val lowestNet = offers.firstOrNull()?.netBasePriceUsd(line.product.ivaPercent)

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(line.product.sku, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        StatusPill(
                            label = if (line.isManualSelection) "MANUAL" else "AUTO",
                            containerColor = if (line.isManualSelection) AmberContainer else EmeraldContainer,
                            contentColor = if (line.isManualSelection) AmberTertiary else EmeraldSuccess
                        )
                    }
                    Text(line.product.description, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (line.observation.isNotBlank()) {
                        Text(
                            text = line.observation,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                OutlinedTextField(
                    value = qtyInput,
                    onValueChange = {
                        qtyInput = it
                        val v = it.replace(',', '.').toDoubleOrNull()
                        if (v != null && v > 0.0) onUpdateQty(v)
                    },
                    label = { Text(line.product.uom) },
                    singleLine = true,
                    modifier = Modifier.width(88.dp)
                )
                IconButton(onClick = onRemove) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Quitar línea", tint = CrimsonDanger)
                }
            }

            if (line.packsToBuy > 0) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = AmberContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Empaque ${line.presentation}: comprar ${line.packsToBuy} emp. = ${formatQty(line.realQuantity)} ${line.product.uom} real (excedente: ${formatQty(line.excessUnits)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberTertiary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }

            if (offers.isNotEmpty()) {
                Text("Ofertas de la matriz (${offers.size} proveedor(es), base neta sin IVA):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(offers, key = { it.id }) { offer ->
                        val net = offer.netBasePriceUsd(line.product.ivaPercent)
                        val isLowest = lowestNet != null && net <= lowestNet + 0.001
                        val isSelected = offer.supplierId == line.selectedSupplierId
                        val packLabel = if (offer.parsedPackUnits() > 1.0) " • ${offer.presentation}" else ""
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                onAssignSupplier(offer.supplierId, net, offer.presentation, offer.parsedPackUnits())
                            },
                            label = {
                                Text(
                                    text = "${if (isLowest) "★ " else ""}${offer.supplierName.take(16)} • ${formatUsd(net)}$packLabel",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
            } else {
                val chosenName = allSuppliers.firstOrNull { it.id == line.selectedSupplierId }?.name ?: "Seleccionar proveedor"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = { manualSupExpanded = true }) {
                        Text("Prov: ${chosenName.take(24)}")
                    }
                    DropdownMenu(expanded = manualSupExpanded, onDismissRequest = { manualSupExpanded = false }) {
                        allSuppliers.forEach { sup ->
                            DropdownMenuItem(
                                text = { Text(sup.name) },
                                onClick = {
                                    onAssignSupplier(sup.id, line.unitBasePriceUsd, line.product.uom, 1.0)
                                    manualSupExpanded = false
                                }
                            )
                        }
                    }
                    Text(
                        text = "${formatUsd(line.unitBasePriceUsd)} c/u",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (line.marketSavingsUsd > 0.01) {
                    StatusPill(
                        label = "Ahorro ${formatUsd(line.marketSavingsUsd)} vs. mercado",
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldSuccess
                    )
                } else {
                    Text("Subtotal + IVA", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    text = "${formatUsd(line.lineSubtotalUsd)} (+IVA ${formatUsd(line.lineTotalWithIvaUsd)})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun CorridorPlanCard(
    plan: SupplierCorridorPlan,
    bcvRate: Double,
    onOpenMaps: () -> Unit
) {
    val sup = plan.supplier
    val mode = sup.logisticsEnum()
    val progress = if (sup.minOrderUsd > 0.0) {
        (plan.subtotalUsd / sup.minOrderUsd).toFloat().coerceIn(0f, 1f)
    } else 1f

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            when {
                plan.meetsFreeDelivery -> EmeraldSuccess.copy(alpha = 0.55f)
                !plan.meetsMinOrder -> CrimsonDanger.copy(alpha = 0.5f)
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(sup.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${plan.lines.size} ítem(s) • Corredor: ${sup.corridor.ifBlank { "Sin corredor" }} (${formatQty(sup.distanceKm)} km, ${sup.travelMinutes} min)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onOpenMaps) {
                    Icon(Icons.Rounded.Map, contentDescription = "Ver proveedor en Google Maps", tint = CyanSecondary)
                }
                StatusPill(
                    label = when {
                        plan.meetsFreeDelivery -> "Delivery Gratis"
                        !plan.meetsMinOrder -> "Bajo Mínimo"
                        plan.logisticsSavingsUsd > 0.01 -> "Consolidado ${formatUsd(plan.freightUsd)}"
                        plan.freightUsd > 0.0 -> "Retiro ${formatUsd(plan.freightUsd)}"
                        else -> "Retiro Propio"
                    },
                    containerColor = when {
                        plan.meetsFreeDelivery -> EmeraldContainer
                        !plan.meetsMinOrder -> CrimsonContainer
                        else -> AmberContainer
                    },
                    contentColor = when {
                        plan.meetsFreeDelivery -> EmeraldSuccess
                        !plan.meetsMinOrder -> CrimsonDanger
                        else -> AmberTertiary
                    }
                )
            }

            if (sup.minOrderUsd > 0.0) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { progress },
                        color = if (plan.meetsMinOrder) EmeraldSuccess else AmberTertiary,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = if (mode == LogisticsMode.DELIVERY_GRATIS) {
                            "Base ${formatUsd(plan.subtotalUsd)} / Mínimo Delivery Gratis ${formatUsd(sup.minOrderUsd)}"
                        } else {
                            "Base ${formatUsd(plan.subtotalUsd)} / Pedido mínimo ${formatUsd(sup.minOrderUsd)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Base: ${formatUsd(plan.subtotalUsd)}", style = MaterialTheme.typography.labelSmall)
                        Text("IVA: ${formatUsd(plan.ivaUsd)}", style = MaterialTheme.typography.labelSmall)
                        Text("Ret: -${formatUsd(plan.withholdingUsd)}", style = MaterialTheme.typography.labelSmall)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(14.dp), tint = if (plan.meetsFreeDelivery) EmeraldSuccess else AmberTertiary)
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (plan.meetsFreeDelivery) "Delivery sin costo"
                                else if (plan.logisticsSavingsUsd > 0.01) "Transporte consolidado (ahorro ${formatUsd(plan.logisticsSavingsUsd)})"
                                else "Costo retiro / flete",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        Text(
                            text = if (plan.freightUsd > 0.0) "+${formatUsd(plan.freightUsd)}" else "$0.00",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (plan.meetsFreeDelivery) EmeraldSuccess else AmberTertiary
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Neto OC", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "${formatUsd(plan.netPayableUsd)} (${formatBs(plan.netPayableUsd, bcvRate)})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BatchSelectQuoteProductsDialog(
    catalog: List<Product>,
    pricesBySku: Map<String, List<SupplierPriceEntry>>,
    alreadyInDraft: Set<String>,
    onDismiss: () -> Unit,
    onConfirmBatch: (List<Pair<Product, Double>>, String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var batchObservation by remember { mutableStateOf("") }
    val selectedQtyBySku = remember { mutableStateMapOf<String, String>() }

    val filtered = remember(catalog, search) {
        val q = search.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) catalog.take(120)
        else catalog.filter {
            it.sku.lowercase(Locale.ROOT).contains(q) ||
                it.description.lowercase(Locale.ROOT).contains(q) ||
                it.category.lowercase(Locale.ROOT).contains(q)
        }.take(120)
    }

    val selectedCount = selectedQtyBySku.count { (_, txt) -> (txt.replace(',', '.').toDoubleOrNull() ?: 0.0) > 0.0 }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Seleccionar Ítems en Lote ($selectedCount)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Marca uno o varios artículos del catálogo maestro (${catalog.size} códigos) y define la cantidad a cotizar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    label = { Text("Buscar por código o descripción") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("batch_picker_search")
                )
                OutlinedTextField(
                    value = batchObservation,
                    onValueChange = { batchObservation = it },
                    label = { Text("Observación del lote (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 310.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.sku }) { prod ->
                        val skuKey = prod.sku.uppercase(Locale.ROOT)
                        val isChecked = skuKey in selectedQtyBySku
                        val offersCount = pricesBySku[skuKey]?.size ?: 0
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isChecked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        if (checked) selectedQtyBySku[skuKey] = "5"
                                        else selectedQtyBySku.remove(skuKey)
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = prod.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${prod.sku}${if (skuKey in alreadyInDraft) " (en lote)" else ""} • $offersCount oferta(s) • ${prod.uom}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isChecked) {
                                    OutlinedTextField(
                                        value = selectedQtyBySku[skuKey].orEmpty(),
                                        onValueChange = { selectedQtyBySku[skuKey] = it },
                                        label = { Text("Cant.") },
                                        singleLine = true,
                                        modifier = Modifier.width(78.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val catalogBySku = remember(catalog) { catalog.associateBy { it.sku.uppercase(Locale.ROOT) } }
            Button(
                onClick = {
                    val picked = selectedQtyBySku.mapNotNull { (sku, qtyStr) ->
                        val qty = qtyStr.replace(',', '.').toDoubleOrNull() ?: 0.0
                        val prod = catalogBySku[sku]
                        if (prod != null && qty > 0.0) prod to qty else null
                    }
                    onConfirmBatch(picked, batchObservation.trim())
                },
                enabled = selectedCount > 0,
                modifier = Modifier.testTag("batch_picker_confirm_button")
            ) {
                Text("Añadir $selectedCount al Lote")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
