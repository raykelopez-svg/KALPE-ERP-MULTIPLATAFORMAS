package com.kalpe.app.ui.screens.industrial

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PrecisionManufacturing
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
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
import com.kalpe.app.data.industrial.BatchQaStatus
import com.kalpe.app.data.industrial.BatchRecallReport
import com.kalpe.app.data.industrial.BomCostEngine
import com.kalpe.app.data.industrial.BomFormula
import com.kalpe.app.data.industrial.BomIngredient
import com.kalpe.app.data.industrial.InventoryBatch
import com.kalpe.app.data.industrial.MrpIngredientRequirement
import com.kalpe.app.data.industrial.ProductionOrder
import com.kalpe.app.data.industrial.ProductionOrderStatus
import com.kalpe.app.data.industrial.QaDecision
import com.kalpe.app.data.industrial.QaInspection
import com.kalpe.app.data.industrial.QaParameterMeasurement
import com.kalpe.app.data.industrial.Warehouse
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.KardexMovement
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.pdf.IndustrialPdfGenerator
import com.kalpe.app.ui.components.ErpElevatedCard
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.KpiCard
import com.kalpe.app.ui.components.PdfPreviewDialog
import com.kalpe.app.ui.components.QrScannerDialog
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatQty
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.ui.theme.kalpeColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ManufacturingTab(val label: String) {
    BOM("Fórmulas BOM"),
    ORDERS("Órdenes OP"),
    QA("Calidad QA & COA"),
    RECALL("Recall 360°")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManufacturingScreen(
    company: Company?,
    products: List<Product>,
    warehouses: List<Warehouse>,
    batches: List<InventoryBatch>,
    kardex: List<KardexMovement>,
    bomFormulas: List<BomFormula>,
    productionOrders: List<ProductionOrder>,
    qaInspections: List<QaInspection>,
    recallReport: BatchRecallReport?,
    actorName: String,
    isBusy: Boolean,
    isSharedWorkspaceActive: Boolean,
    onSaveBom: (
        existingId: String?,
        bomCode: String,
        version: Int,
        outputProduct: Product,
        outputQty: Double,
        outputUom: String,
        expectedYieldPercent: Double,
        estimatedLaborCostUsd: Double,
        estimatedOverheadCostUsd: Double,
        ingredients: List<BomIngredient>,
        processSteps: List<String>,
        safetyPpeNotes: String
    ) -> Unit,
    onCreateOrder: (
        bom: BomFormula,
        sourceWarehouseId: String,
        targetWarehouseId: String,
        plannedQty: Double,
        batchCode: String,
        expirationDate: String,
        assignedOperatorName: String,
        notes: String
    ) -> Unit,
    onGenerateShortagePr: (ProductionOrder, List<MrpIngredientRequirement>) -> Unit,
    onStartOrder: (ProductionOrder, BomFormula) -> Unit,
    onCompleteOrder: (
        order: ProductionOrder,
        bom: BomFormula,
        actualProducedQty: Double,
        scrapQty: Double,
        laborCostUsd: Double,
        overheadCostUsd: Double,
        deviationReason: String,
        sendToQuarantineQa: Boolean,
        targetWarehouseName: String,
        expirationDate: String
    ) -> Unit,
    onRecordQaInspection: (
        batch: InventoryBatch,
        inspectionCode: String,
        parameters: List<QaParameterMeasurement>,
        decision: QaDecision,
        coaUri: Uri?,
        notes: String,
        linkedOrder: ProductionOrder?
    ) -> Unit,
    onRunRecallQuery: (String) -> Unit,
    onNotifyMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val todayIso = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val productsById = remember(products) { products.associateBy { it.id } }
    val bomsById = remember(bomFormulas) { bomFormulas.associateBy { it.id } }
    val warehousesById = remember(warehouses) { warehouses.associateBy { it.id } }

    var activeTab by remember { mutableStateOf(ManufacturingTab.BOM) }
    var showBomDialog by remember { mutableStateOf(false) }
    var editingBom by remember { mutableStateOf<BomFormula?>(null) }
    var showCreateOrderDialog by remember { mutableStateOf(false) }
    var completingOrder by remember { mutableStateOf<ProductionOrder?>(null) }
    var inspectingBatch by remember { mutableStateOf<InventoryBatch?>(null) }
    var previewOrder by remember { mutableStateOf<ProductionOrder?>(null) }
    var recallQueryText by remember { mutableStateOf("") }
    var showRecallQrScanner by remember { mutableStateOf(false) }
    var showRecallPdfPreview by remember { mutableStateOf(false) }

    val quarantineBatches = remember(batches) {
        batches.filter { it.qaEnum() == BatchQaStatus.CUARENTENA && it.availableQty > 0.0 }
    }
    val inProcessCount = remember(productionOrders) {
        productionOrders.count { it.statusEnum() == ProductionOrderStatus.EN_PROCESO }
    }

    Scaffold(
        floatingActionButton = {
            when (activeTab) {
                ManufacturingTab.BOM -> FloatingActionButton(
                    onClick = { editingBom = null; showBomDialog = true },
                    modifier = Modifier.testTag("fab_new_bom")
                ) { Icon(Icons.Rounded.Add, contentDescription = "Nueva Fórmula BOM") }

                ManufacturingTab.ORDERS -> FloatingActionButton(
                    onClick = {
                        if (bomFormulas.isEmpty() || warehouses.isEmpty()) {
                            onNotifyMessage("Crea primero al menos una Fórmula BOM y un Almacén.")
                        } else {
                            showCreateOrderDialog = true
                        }
                    },
                    modifier = Modifier.testTag("fab_new_op")
                ) { Icon(Icons.Rounded.Add, contentDescription = "Planificar OP") }

                else -> Unit
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (!isSharedWorkspaceActive) {
                Surface(
                    color = kalpeColors.warningContainer,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "Activa o selecciona un Proyecto Colaborativo para operar Manufactura BOM y Calidad QA.",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = kalpeColors.warning
                    )
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    KpiCard(
                        title = "Fórmulas BOM",
                        value = bomFormulas.size.toString(),
                        subtitle = "${bomFormulas.count { it.active }} activas",
                        icon = Icons.Rounded.Science,
                        accentColor = kalpeColors.navy,
                        modifier = Modifier.width(155.dp)
                    )
                }
                item {
                    KpiCard(
                        title = "OPs en Proceso",
                        value = inProcessCount.toString(),
                        subtitle = "${productionOrders.size} totales",
                        icon = Icons.Rounded.PrecisionManufacturing,
                        accentColor = kalpeColors.slate,
                        modifier = Modifier.width(155.dp)
                    )
                }
                item {
                    KpiCard(
                        title = "Cuarentena QA",
                        value = quarantineBatches.size.toString(),
                        subtitle = "${qaInspections.size} inspecciones",
                        icon = Icons.Rounded.VerifiedUser,
                        accentColor = if (quarantineBatches.isNotEmpty()) kalpeColors.warning else kalpeColors.success,
                        modifier = Modifier.width(155.dp)
                    )
                }
            }

            ScrollableTabRow(selectedTabIndex = activeTab.ordinal, edgePadding = 12.dp) {
                ManufacturingTab.entries.forEach { tab ->
                    Tab(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        text = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("mfg_tab_${tab.name.lowercase()}")
                    )
                }
            }

            when (activeTab) {
                ManufacturingTab.BOM -> {
                    if (bomFormulas.isEmpty()) {
                        ErpEmptyState(
                            icon = Icons.Rounded.Science,
                            title = "Sin fórmulas BOM registradas",
                            subtitle = "Define formulaciones con conversión UOM, % merma, EPP requerido y detección automática de incompatibilidad química."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 90.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(bomFormulas, key = { it.id }) { bom ->
                                val ings = bom.parsedIngredients()
                                val warnings = BomCostEngine.detectChemicalIncompatibilities(ings, productsById)
                                val batchCost = BomCostEngine.calculateTheoreticalBatchCost(bom, productsById)
                                val unitCost = if (bom.outputQty > 0) batchCost / bom.outputQty else 0.0
                                ErpElevatedCard {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("${bom.bomCode} · v${bom.version}", style = MaterialTheme.typography.labelMedium, color = kalpeColors.slate, fontWeight = FontWeight.Bold)
                                                Text("${bom.outputSku} — ${bom.outputName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            }
                                            StatusPill(
                                                label = if (bom.active) "Activa" else "Inactiva",
                                                containerColor = if (bom.active) kalpeColors.successContainer else kalpeColors.slateContainer,
                                                contentColor = if (bom.active) kalpeColors.success else kalpeColors.slate
                                            )
                                        }
                                        Text(
                                            "Batch: ${formatQty(bom.outputQty)} ${bom.outputUom} • Rend. ${formatQty(bom.expectedYieldPercent)}% • Costo Teórico: ${formatUsd(batchCost)} (${formatUsd(unitCost)}/${bom.outputUom})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = kalpeColors.slate
                                        )
                                        if (warnings.isNotEmpty()) {
                                            Surface(color = kalpeColors.dangerContainer, shape = RoundedCornerShape(8.dp)) {
                                                Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = kalpeColors.danger)
                                                    Text(warnings.first(), style = MaterialTheme.typography.labelSmall, color = kalpeColors.danger, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OutlinedButton(
                                                onClick = { editingBom = bom; showBomDialog = true },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) { Text("Editar BOM") }
                                            if (warehouses.isNotEmpty()) {
                                                FilledTonalButton(
                                                    onClick = { showCreateOrderDialog = true },
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) { Text("Planificar OP") }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                ManufacturingTab.ORDERS -> {
                    if (productionOrders.isEmpty()) {
                        ErpEmptyState(
                            icon = Icons.Rounded.PrecisionManufacturing,
                            title = "Sin Órdenes de Producción",
                            subtitle = "Planifica una OP desde una fórmula BOM para validar MRP, consumir lotes vía FEFO y calcular el costo unitario real."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 90.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(productionOrders, key = { it.id }) { op ->
                                val bom = bomsById[op.bomId]
                                val reqs = remember(op, bom, productsById, batches) {
                                    if (bom != null && op.statusEnum() == ProductionOrderStatus.PLANIFICADA) {
                                        BomCostEngine.computeOrderRequirements(
                                            bom = bom,
                                            targetOrderQty = op.plannedQty,
                                            productsById = productsById,
                                            batches = batches,
                                            sourceWarehouseId = op.sourceWarehouseId,
                                            todayIso = todayIso
                                        )
                                    } else emptyList()
                                }
                                val shortages = reqs.filter { it.shortageBaseQty > 0.0001 }
                                val statusColor = when (op.statusEnum()) {
                                    ProductionOrderStatus.COMPLETADA -> kalpeColors.success to kalpeColors.successContainer
                                    ProductionOrderStatus.EN_PROCESO -> kalpeColors.slate to kalpeColors.slateContainer
                                    ProductionOrderStatus.EN_CUARENTENA_QA -> kalpeColors.warning to kalpeColors.warningContainer
                                    ProductionOrderStatus.CANCELADA -> kalpeColors.danger to kalpeColors.dangerContainer
                                    ProductionOrderStatus.PLANIFICADA -> kalpeColors.navy to kalpeColors.navyContainer
                                }
                                ErpElevatedCard {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("${op.orderCode} • Lote ${op.batchCode.ifBlank { "S/L" }}", style = MaterialTheme.typography.labelMedium, color = kalpeColors.navy, fontWeight = FontWeight.Bold)
                                                Text("${op.outputSku} — ${op.outputName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            }
                                            StatusPill(label = op.statusEnum().label, containerColor = statusColor.second, contentColor = statusColor.first)
                                        }
                                        Text(
                                            "Plan: ${formatQty(op.plannedQty)} • Real: ${formatQty(op.actualProducedQty)} • Merma: ${formatQty(op.scrapQty)} • Costo Unit: ${formatUsd(op.actualUnitCostUsd)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = kalpeColors.slate
                                        )
                                        if (shortages.isNotEmpty()) {
                                            Surface(color = kalpeColors.warningContainer, shape = RoundedCornerShape(8.dp)) {
                                                Text(
                                                    "Faltante MRP: " + shortages.joinToString(", ") { "${it.ingredient.productSku}: -${formatQty(it.shortageBaseQty)}" },
                                                    modifier = Modifier.padding(8.dp),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = kalpeColors.warning,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (op.statusEnum() == ProductionOrderStatus.PLANIFICADA && bom != null) {
                                                if (shortages.isNotEmpty()) {
                                                    OutlinedButton(
                                                        onClick = { onGenerateShortagePr(op, shortages) },
                                                        enabled = !isBusy,
                                                        modifier = Modifier.heightIn(min = 48.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.ShoppingCart, contentDescription = null)
                                                        Spacer(Modifier.width(6.dp))
                                                        Text("Solicitar Faltantes a Compras")
                                                    }
                                                }
                                                Button(
                                                    onClick = { onStartOrder(op, bom) },
                                                    enabled = !isBusy && shortages.isEmpty(),
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Iniciar OP (FEFO)")
                                                }
                                            }
                                            if (op.statusEnum() == ProductionOrderStatus.EN_PROCESO && bom != null) {
                                                Button(
                                                    onClick = { completingOrder = op },
                                                    enabled = !isBusy,
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Cerrar OP y Costeo")
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = { previewOrder = op },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                                                Spacer(Modifier.width(6.dp))
                                                Text("Vista Previa PDF")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                ManufacturingTab.QA -> {
                    LazyColumn(
                        contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 90.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text("Lotes en Cuarentena QA (${quarantineBatches.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        if (quarantineBatches.isEmpty()) {
                            item {
                                Surface(color = kalpeColors.successContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text("No hay lotes retenidos en cuarentena QA.", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall, color = kalpeColors.success)
                                }
                            }
                        } else {
                            items(quarantineBatches, key = { "q_${it.id}" }) { batch ->
                                ErpElevatedCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text("Lote ${batch.batchCode}", style = MaterialTheme.typography.labelMedium, color = kalpeColors.warning, fontWeight = FontWeight.Bold)
                                            Text("${batch.productSku} — ${batch.productName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text("${batch.warehouseName} • Cant: ${formatQty(batch.availableQty)}", style = MaterialTheme.typography.bodySmall, color = kalpeColors.slate)
                                        }
                                        Button(
                                            onClick = { inspectingBatch = batch },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) { Text("Inspeccionar") }
                                    }
                                }
                            }
                        }

                        item {
                            Spacer(Modifier.height(6.dp))
                            Text("Historial de Inspecciones QA y COA (${qaInspections.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        if (qaInspections.isEmpty()) {
                            item {
                                ErpEmptyState(
                                    icon = Icons.Rounded.VerifiedUser,
                                    title = "Sin dictámenes QA",
                                    subtitle = "Al cerrar una Orden de Producción en Cuarentena o recibir lotes de compra en QA podrás registrar aquí los análisis y subir el Certificado COA en PDF."
                                )
                            }
                        } else {
                            items(qaInspections, key = { it.id }) { qa ->
                                val dColor = when (qa.decisionEnum()) {
                                    QaDecision.APROBADO -> kalpeColors.success to kalpeColors.successContainer
                                    QaDecision.RETENIDO -> kalpeColors.warning to kalpeColors.warningContainer
                                    QaDecision.RECHAZADO -> kalpeColors.danger to kalpeColors.dangerContainer
                                }
                                ErpElevatedCard {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text("${qa.inspectionCode} • Lote ${qa.batchCode}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            StatusPill(label = qa.decision, containerColor = dColor.second, contentColor = dColor.first)
                                        }
                                        Text("${qa.productSku} — ${qa.productName} • Inspector: ${qa.inspectorName}", style = MaterialTheme.typography.bodySmall, color = kalpeColors.slate)
                                        if (qa.coaDocumentUrl.isNotBlank()) {
                                            TextButton(
                                                onClick = {
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(qa.coaDocumentUrl)))
                                                    }.onFailure { onNotifyMessage("No se pudo abrir el PDF COA.") }
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                                                Spacer(Modifier.width(6.dp))
                                                Text("Abrir Certificado COA (PDF)")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                ManufacturingTab.RECALL -> {
                    LazyColumn(
                        contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 90.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            ErpElevatedCard {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Trazabilidad y Recall 360° por Lote", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    OutlinedTextField(
                                        value = recallQueryText,
                                        onValueChange = { recallQueryText = it },
                                        label = { Text("Código de lote (MP o PT)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("recall_batch_input")
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Button(
                                            onClick = { onRunRecallQuery(recallQueryText) },
                                            enabled = recallQueryText.isNotBlank(),
                                            modifier = Modifier.heightIn(min = 48.dp).testTag("recall_search_btn")
                                        ) {
                                            Icon(Icons.Rounded.Search, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Auditar Lote")
                                        }
                                        OutlinedButton(
                                            onClick = { showRecallQrScanner = true },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Escanear QR")
                                        }
                                        if (recallReport != null && recallReport.queryBatchCode.isNotBlank()) {
                                            FilledTonalButton(
                                                onClick = { showRecallPdfPreview = true },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                                                Spacer(Modifier.width(6.dp))
                                                Text("Vista Previa PDF Recall")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (recallReport != null) {
                            item {
                                ErpElevatedCard {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Resultado Lote ${recallReport.queryBatchCode}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = kalpeColors.navy)
                                        Text("• Existencias actuales: ${recallReport.matchingBatches.size} lote(s)", style = MaterialTheme.typography.bodySmall)
                                        recallReport.matchingBatches.forEach { b ->
                                            Text("   - ${b.warehouseName}: ${formatQty(b.availableQty)} (${b.qaStatus})", style = MaterialTheme.typography.labelSmall, color = kalpeColors.slate)
                                        }
                                        Text("• Órdenes de Producción vinculadas: ${recallReport.matchingOrders.size}", style = MaterialTheme.typography.bodySmall)
                                        recallReport.matchingOrders.forEach { op ->
                                            Text("   - ${op.orderCode} (${op.status}): ${op.outputName} → Lote ${op.batchCode}", style = MaterialTheme.typography.labelSmall, color = kalpeColors.slate)
                                        }
                                        Text("• Inspecciones QA: ${recallReport.matchingQa.size}", style = MaterialTheme.typography.bodySmall)
                                        Text("• Movimientos Kardex / Despachos: ${recallReport.matchingKardex.size}", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBomDialog) {
        BomFormulaDialog(
            existing = editingBom,
            products = products,
            productsById = productsById,
            onDismiss = { showBomDialog = false },
            onSave = { id, code, ver, outP, qty, uom, yld, lab, ovh, ings, steps, ppe ->
                onSaveBom(id, code, ver, outP, qty, uom, yld, lab, ovh, ings, steps, ppe)
                showBomDialog = false
            }
        )
    }

    if (showCreateOrderDialog && bomFormulas.isNotEmpty() && warehouses.isNotEmpty()) {
        CreateProductionOrderDialog(
            boms = bomFormulas,
            warehouses = warehouses,
            defaultActor = actorName,
            onDismiss = { showCreateOrderDialog = false },
            onCreate = { bom, srcId, tgtId, qty, lot, exp, opName, notes ->
                onCreateOrder(bom, srcId, tgtId, qty, lot, exp, opName, notes)
                showCreateOrderDialog = false
            }
        )
    }

    val compOp = completingOrder
    val compBom = compOp?.let { bomsById[it.bomId] }
    if (compOp != null && compBom != null) {
        CompleteProductionOrderDialog(
            order = compOp,
            bom = compBom,
            targetWarehouseName = warehousesById[compOp.targetWarehouseId]?.name ?: "Almacén PT",
            onDismiss = { completingOrder = null },
            onComplete = { actual, scrap, lab, ovh, reason, toQa, tName, exp ->
                onCompleteOrder(compOp, compBom, actual, scrap, lab, ovh, reason, toQa, tName, exp)
                completingOrder = null
            }
        )
    }

    val qaBatch = inspectingBatch
    if (qaBatch != null) {
        val linkedOp = productionOrders.firstOrNull {
            it.id == qaBatch.sourceDocRef || it.orderCode == qaBatch.sourceDocRef || it.outputBatchId == qaBatch.id
        }
        QaInspectionDialog(
            batch = qaBatch,
            linkedOrder = linkedOp,
            onDismiss = { inspectingBatch = null },
            onSubmit = { code, params, dec, coaUri, notes ->
                onRecordQaInspection(qaBatch, code, params, dec, coaUri, notes, linkedOp)
                inspectingBatch = null
            }
        )
    }

    if (showRecallQrScanner) {
        QrScannerDialog(
            title = "Escanear Lote para Recall",
            subtitle = "Escanea el QR o código de barras del lote a auditar.",
            onCodeScanned = { raw ->
                val clean = raw.trim().substringAfterLast("|").ifBlank { raw.trim() }
                recallQueryText = clean
                showRecallQrScanner = false
                onRunRecallQuery(clean)
            },
            onDismiss = { showRecallQrScanner = false }
        )
    }

    val opPreview = previewOrder
    if (opPreview != null && company != null) {
        PdfPreviewDialog(
            documentTitle = "Orden de Producción ${opPreview.orderCode}",
            fileName = "${opPreview.orderCode}.pdf",
            buildPdf = {
                IndustrialPdfGenerator.buildManufacturingOrderPdf(
                    company = company,
                    order = opPreview,
                    bom = bomsById[opPreview.bomId],
                    context = context
                )
            },
            onNotify = onNotifyMessage,
            onDismiss = { previewOrder = null }
        )
    }

    if (showRecallPdfPreview && recallReport != null && company != null) {
        PdfPreviewDialog(
            documentTitle = "Recall 360° ${recallReport.queryBatchCode}",
            fileName = "RECALL_${recallReport.queryBatchCode}.pdf",
            buildPdf = {
                IndustrialPdfGenerator.buildRecallTraceabilityPdf(
                    company = company,
                    batchCode = recallReport.queryBatchCode,
                    matchingBatches = recallReport.matchingBatches,
                    relatedOrders = recallReport.matchingOrders,
                    relatedInspections = recallReport.matchingQa,
                    relatedKardex = recallReport.matchingKardex,
                    context = context
                )
            },
            onNotify = onNotifyMessage,
            onDismiss = { showRecallPdfPreview = false }
        )
    }
}
