package com.kalpe.app.ui.screens.industrial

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
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Warehouse
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import com.kalpe.app.data.industrial.BatchExpirySemaphore
import com.kalpe.app.data.industrial.BatchQaStatus
import com.kalpe.app.data.industrial.BatchSourceType
import com.kalpe.app.data.industrial.FefoBatchEngine
import com.kalpe.app.data.industrial.HazardCompatibility
import com.kalpe.app.data.industrial.InventoryBatch
import com.kalpe.app.data.industrial.UomConverter
import com.kalpe.app.data.industrial.Warehouse
import com.kalpe.app.data.industrial.WarehouseTransfer
import com.kalpe.app.data.industrial.WarehouseTransferItem
import com.kalpe.app.data.industrial.WarehouseTransferStatus
import com.kalpe.app.data.industrial.WarehouseType
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.pdf.IndustrialPdfGenerator
import com.kalpe.app.ui.components.ErpElevatedCard
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.KpiCard
import com.kalpe.app.ui.components.PdfPreviewDialog
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatQty
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.ui.theme.kalpeColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class WarehousesTab(val label: String) {
    WAREHOUSES("Almacenes"),
    BATCHES("Lotes FEFO"),
    TRANSFERS("Traslados"),
    UOM("Conversor UOM")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WarehousesBatchesScreen(
    company: Company?,
    products: List<Product>,
    warehouses: List<Warehouse>,
    batches: List<InventoryBatch>,
    transfers: List<WarehouseTransfer>,
    actorName: String,
    isBusy: Boolean,
    isSharedWorkspaceActive: Boolean,
    onSaveWarehouse: (
        existingId: String?,
        code: String,
        name: String,
        type: WarehouseType,
        compatibility: HazardCompatibility,
        temperatureControl: Boolean,
        minTempC: Double?,
        maxTempC: Double?,
        address: String
    ) -> Unit,
    onRegisterBatch: (
        warehouse: Warehouse,
        product: Product,
        batchCode: String,
        sourceType: BatchSourceType,
        sourceDocRef: String,
        manufactureDate: String,
        expirationDate: String,
        quantityInInputUom: Double,
        inputUom: String,
        unitCostPerInputUomUsd: Double,
        qaStatus: BatchQaStatus,
        storageTempC: Double?,
        notes: String
    ) -> Unit,
    onCreateTransfer: (
        fromWarehouse: Warehouse,
        toWarehouse: Warehouse,
        items: List<WarehouseTransferItem>,
        notes: String
    ) -> Unit,
    onCompleteTransfer: (WarehouseTransfer) -> Unit,
    onCancelTransfer: (WarehouseTransfer) -> Unit,
    onNotifyMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val todayIso = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var activeTab by remember { mutableStateOf(WarehousesTab.WAREHOUSES) }
    var selectedWarehouseIdFilter by remember { mutableStateOf<String?>(null) }
    var selectedQaFilter by remember { mutableStateOf<BatchQaStatus?>(null) }

    var showWarehouseDialog by remember { mutableStateOf(false) }
    var editingWarehouse by remember { mutableStateOf<Warehouse?>(null) }
    var showBatchDialog by remember { mutableStateOf(false) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var showFefoPdfPreview by remember { mutableStateOf(false) }

    val activeBatches = remember(batches) { batches.filter { it.availableQty > 0.0 } }
    val criticalCount = remember(activeBatches, todayIso) {
        activeBatches.count {
            val sem = FefoBatchEngine.evaluateSemaphore(it.expirationDate, todayIso)
            sem == BatchExpirySemaphore.VENCIDO || sem == BatchExpirySemaphore.CRITICO_30D
        }
    }
    val quarantineCount = remember(batches) {
        batches.count { it.qaEnum() == BatchQaStatus.CUARENTENA && it.availableQty > 0.0 }
    }

    Scaffold(
        floatingActionButton = {
            if (isSharedWorkspaceActive && activeTab != WarehousesTab.UOM) {
                FloatingActionButton(
                    onClick = {
                        when (activeTab) {
                            WarehousesTab.WAREHOUSES -> {
                                editingWarehouse = null
                                showWarehouseDialog = true
                            }
                            WarehousesTab.BATCHES -> {
                                if (warehouses.isEmpty() || products.isEmpty()) {
                                    onNotifyMessage("Registra al menos un almacén y un producto primero.")
                                } else {
                                    showBatchDialog = true
                                }
                            }
                            WarehousesTab.TRANSFERS -> {
                                if (warehouses.size < 2) {
                                    onNotifyMessage("Necesitas al menos 2 almacenes para realizar traslados.")
                                } else {
                                    showTransferDialog = true
                                }
                            }
                            WarehousesTab.UOM -> Unit
                        }
                    },
                    modifier = Modifier.testTag("warehouses_fab_add")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Crear registro en ${activeTab.label}"
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (!isSharedWorkspaceActive) {
                Surface(
                    color = kalpeColors.warningContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Multialmacén y Lotes FEFO requiere abrir un Espacio Corporativo en la nube.",
                        style = MaterialTheme.typography.labelMedium,
                        color = kalpeColors.warning,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }

            ScrollableTabRow(
                selectedTabIndex = activeTab.ordinal,
                edgePadding = 12.dp
            ) {
                WarehousesTab.entries.forEach { tab ->
                    Tab(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        text = { Text(tab.label) },
                        modifier = Modifier.testTag("wh_tab_${tab.name.lowercase(Locale.ROOT)}")
                    )
                }
            }

            when (activeTab) {
                WarehousesTab.WAREHOUSES -> {
                    LazyColumn(
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                KpiCard(
                                    title = "Almacenes",
                                    value = "${warehouses.size}",
                                    subtitle = "${warehouses.count { it.temperatureControl }} con frío",
                                    icon = Icons.Rounded.Warehouse,
                                    accentColor = kalpeColors.navy,
                                    modifier = Modifier.weight(1f)
                                )
                                KpiCard(
                                    title = "Lotes <=30d",
                                    value = "$criticalCount",
                                    subtitle = "$quarantineCount en QA",
                                    icon = Icons.Rounded.WarningAmber,
                                    accentColor = if (criticalCount > 0) kalpeColors.danger else kalpeColors.success,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        if (warehouses.isEmpty()) {
                            item {
                                ErpEmptyState(
                                    icon = Icons.Rounded.Warehouse,
                                    title = "Sin almacenes configurados",
                                    subtitle = "Crea tu CEDI, Planta, Materia Prima, Cuarentena o Camión Móvil con el botón +."
                                )
                            }
                        } else {
                            items(warehouses, key = { it.id }) { wh ->
                                val whBatchCount = activeBatches.count { it.warehouseId == wh.id }
                                val whValUsd = activeBatches.filter { it.warehouseId == wh.id }
                                    .sumOf { it.availableQty * it.unitCostUsd }
                                ErpElevatedCard(
                                    onClick = {
                                        editingWarehouse = wh
                                        showWarehouseDialog = true
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${wh.code} • ${wh.name}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = wh.typeEnum().label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            StatusPill(
                                                label = "$whBatchCount lotes",
                                                containerColor = kalpeColors.navyContainer,
                                                contentColor = kalpeColors.navy
                                            )
                                        }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            StatusPill(
                                                label = wh.compatibilityEnum().label,
                                                containerColor = kalpeColors.slateContainer,
                                                contentColor = kalpeColors.slate
                                            )
                                            if (wh.temperatureControl) {
                                                val range = listOfNotNull(wh.minTempC, wh.maxTempC)
                                                    .takeIf { it.size == 2 }
                                                    ?.let { "${it[0]}°C..${it[1]}°C" } ?: "Frío"
                                                StatusPill(
                                                    label = "Cadena Frío ($range)",
                                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                            StatusPill(
                                                label = "Valor: ${formatUsd(whValUsd)}",
                                                containerColor = kalpeColors.successContainer,
                                                contentColor = kalpeColors.success
                                            )
                                        }
                                        if (wh.address.isNotBlank()) {
                                            Text(
                                                text = wh.address,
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

                WarehousesTab.BATCHES -> {
                    val filteredBatches = remember(batches, selectedWarehouseIdFilter, selectedQaFilter) {
                        batches.filter { b ->
                            (selectedWarehouseIdFilter.isNullOrBlank() || b.warehouseId == selectedWarehouseIdFilter) &&
                                (selectedQaFilter == null || b.qaEnum() == selectedQaFilter)
                        }.sortedWith(
                            compareBy<InventoryBatch>(
                                { it.expirationDate.ifBlank { "9999-12-31" } },
                                { it.batchCode }
                            )
                        )
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Orden FEFO (Primero en Vencer, Primero en Salir)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilledTonalButton(
                                        onClick = { showFefoPdfPreview = true },
                                        enabled = batches.isNotEmpty(),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("fefo_picking_pdf_button")
                                    ) {
                                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Picking PDF")
                                    }
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    item {
                                        FilterChip(
                                            selected = selectedWarehouseIdFilter == null,
                                            onClick = { selectedWarehouseIdFilter = null },
                                            label = { Text("Todos Almacenes") }
                                        )
                                    }
                                    items(warehouses, key = { it.id }) { wh ->
                                        FilterChip(
                                            selected = selectedWarehouseIdFilter == wh.id,
                                            onClick = { selectedWarehouseIdFilter = wh.id },
                                            label = { Text(wh.code) }
                                        )
                                    }
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    item {
                                        FilterChip(
                                            selected = selectedQaFilter == null,
                                            onClick = { selectedQaFilter = null },
                                            label = { Text("Todo QA") }
                                        )
                                    }
                                    items(BatchQaStatus.entries) { st ->
                                        FilterChip(
                                            selected = selectedQaFilter == st,
                                            onClick = { selectedQaFilter = st },
                                            label = { Text(st.label) }
                                        )
                                    }
                                }
                            }
                        }
                        if (filteredBatches.isEmpty()) {
                            item {
                                ErpEmptyState(
                                    icon = Icons.Rounded.Inventory2,
                                    title = "Sin lotes en este filtro",
                                    subtitle = "Registra lotes de materia prima, compra o producto terminado con fecha de vencimiento y control QA."
                                )
                            }
                        } else {
                            items(filteredBatches, key = { it.id }) { batch ->
                                val sem = FefoBatchEngine.evaluateSemaphore(batch.expirationDate, todayIso)
                                val (semBg, semFg) = when (sem) {
                                    BatchExpirySemaphore.VENCIDO, BatchExpirySemaphore.CRITICO_30D ->
                                        kalpeColors.dangerContainer to kalpeColors.danger
                                    BatchExpirySemaphore.PREVENTIVO_90D ->
                                        kalpeColors.warningContainer to kalpeColors.warning
                                    BatchExpirySemaphore.VIGENTE ->
                                        kalpeColors.successContainer to kalpeColors.success
                                }
                                val (qaBg, qaFg) = when (batch.qaEnum()) {
                                    BatchQaStatus.APROBADO -> kalpeColors.successContainer to kalpeColors.success
                                    BatchQaStatus.CUARENTENA -> kalpeColors.warningContainer to kalpeColors.warning
                                    BatchQaStatus.RECHAZADO, BatchQaStatus.VENCIDO -> kalpeColors.dangerContainer to kalpeColors.danger
                                }
                                val prod = products.firstOrNull { it.id == batch.productId }
                                val baseUom = prod?.effectiveBaseUom() ?: "UND"
                                val salesPreview = if (prod != null && prod.salesUom.isNotBlank() && prod.salesToBaseFactor > 0.0) {
                                    " (${formatQty(UomConverter.fromBaseQty(batch.availableQty, prod.salesUom, prod))} ${prod.salesUom})"
                                } else ""
                                ErpElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Lote ${batch.batchCode} • ${batch.productSku}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = batch.productName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            StatusPill(batch.qaEnum().label, qaBg, qaFg)
                                        }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            StatusPill(
                                                label = if (batch.expirationDate.isNotBlank()) "Vence ${batch.expirationDate} (${sem.label})" else "Sin Vencimiento",
                                                containerColor = semBg,
                                                contentColor = semFg
                                            )
                                            StatusPill(
                                                label = batch.warehouseName.ifBlank { "Almacén" },
                                                containerColor = kalpeColors.slateContainer,
                                                contentColor = kalpeColors.slate
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Disp: ${formatQty(batch.availableQty)} $baseUom$salesPreview",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${formatUsd(batch.unitCostUsd)}/$baseUom",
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

                WarehousesTab.TRANSFERS -> {
                    LazyColumn(
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (transfers.isEmpty()) {
                            item {
                                ErpEmptyState(
                                    icon = Icons.Rounded.SwapHoriz,
                                    title = "Sin traslados registrados",
                                    subtitle = "Mueve lotes aprobados FEFO entre CEDI, Planta o Camiones Móviles con trazabilidad Kardex."
                                )
                            }
                        } else {
                            items(transfers, key = { it.id }) { tr ->
                                val st = tr.statusEnum()
                                val (bg, fg) = when (st) {
                                    WarehouseTransferStatus.EN_TRANSITO -> kalpeColors.warningContainer to kalpeColors.warning
                                    WarehouseTransferStatus.RECIBIDO -> kalpeColors.successContainer to kalpeColors.success
                                    WarehouseTransferStatus.CANCELADO -> kalpeColors.dangerContainer to kalpeColors.danger
                                }
                                ErpElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${tr.transferCode} • ${tr.transferDate}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = "${tr.fromWarehouseName} → ${tr.toWarehouseName}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            StatusPill(st.label, bg, fg)
                                        }
                                        tr.parsedItems().forEach { item ->
                                            Text(
                                                text = "• ${item.productSku} ${item.productName} | Lote ${item.batchCode} | ${formatQty(item.baseQuantity)} ${item.uom}",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        if (st == WarehouseTransferStatus.EN_TRANSITO) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = { onCompleteTransfer(tr) },
                                                    enabled = !isBusy,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                ) {
                                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Recibir en Destino")
                                                }
                                                OutlinedButton(
                                                    onClick = { onCancelTransfer(tr) },
                                                    enabled = !isBusy,
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Text("Anular")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                WarehousesTab.UOM -> {
                    UomQuickConverterTab(products = products)
                }
            }
        }
    }

    if (showWarehouseDialog) {
        WarehouseEditorDialog(
            existing = editingWarehouse,
            onDismiss = { showWarehouseDialog = false },
            onSave = { code, name, type, compat, tempCtrl, minT, maxT, addr ->
                onSaveWarehouse(editingWarehouse?.id, code, name, type, compat, tempCtrl, minT, maxT, addr)
                showWarehouseDialog = false
            }
        )
    }

    if (showBatchDialog) {
        RegisterBatchDialog(
            warehouses = warehouses,
            products = products,
            onDismiss = { showBatchDialog = false },
            onSave = { wh, prod, code, src, ref, mfg, exp, qty, uom, cost, qa, temp, notes ->
                onRegisterBatch(wh, prod, code, src, ref, mfg, exp, qty, uom, cost, qa, temp, notes)
                showBatchDialog = false
            }
        )
    }

    if (showTransferDialog) {
        CreateTransferDialog(
            warehouses = warehouses,
            products = products,
            batches = batches,
            onDismiss = { showTransferDialog = false },
            onSave = { from, to, items, notes ->
                onCreateTransfer(from, to, items, notes)
                showTransferDialog = false
            }
        )
    }

    if (showFefoPdfPreview && company != null) {
        PdfPreviewDialog(
            documentTitle = "Hoja de Picking FEFO",
            fileName = "Picking_FEFO_${company.shortName}.pdf",
            shareSubject = "Picking FEFO - ${company.shortName}",
            buildPdf = {
                IndustrialPdfGenerator.buildFefoPickingPdf(
                    company = company,
                    warehouses = warehouses,
                    batches = batches,
                    selectedWarehouseId = selectedWarehouseIdFilter,
                    context = context
                )
            },
            onNotify = onNotifyMessage,
            onDismiss = { showFefoPdfPreview = false }
        )
    }
}

@Composable
private fun UomQuickConverterTab(products: List<Product>) {
    var selectedProduct by remember(products) { mutableStateOf(products.firstOrNull()) }
    var productMenu by remember { mutableStateOf(false) }
    var selectedInputUom by remember(selectedProduct) {
        mutableStateOf(selectedProduct?.effectiveBaseUom() ?: "UND")
    }
    var qtyText by remember { mutableStateOf("1") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ErpElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Calculate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Calculadora Operativa de UOM y Peso", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                if (products.isEmpty()) {
                    Text("Agrega productos en Catálogos para convertir entre Compra, Base y Venta.")
                } else {
                    OutlinedButton(
                        onClick = { productMenu = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(selectedProduct?.let { "${it.sku} — ${it.description}" } ?: "Seleccionar producto")
                    }
                    DropdownMenu(expanded = productMenu, onDismissRequest = { productMenu = false }) {
                        products.take(40).forEach { p ->
                            DropdownMenuItem(
                                text = { Text("${p.sku} — ${p.description}") },
                                onClick = {
                                    selectedProduct = p
                                    selectedInputUom = p.effectiveBaseUom()
                                    productMenu = false
                                }
                            )
                        }
                    }

                    val prod = selectedProduct
                    if (prod != null) {
                        val uomOptions = listOfNotNull(
                            prod.effectiveBaseUom(),
                            prod.purchaseUom.takeIf { it.isNotBlank() },
                            prod.salesUom.takeIf { it.isNotBlank() }
                        ).distinct()
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            uomOptions.forEach { u ->
                                FilterChip(
                                    selected = selectedInputUom.equals(u, ignoreCase = true),
                                    onClick = { selectedInputUom = u },
                                    label = { Text(u) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it },
                            label = { Text("Cantidad en $selectedInputUom") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        val qty = qtyText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                        val baseQty = UomConverter.toBaseQty(qty, selectedInputUom, prod)
                        HorizontalDivider()
                        Text("Equivalente Base (${prod.effectiveBaseUom()}): ${formatQty(baseQty)} ${prod.effectiveBaseUom()}", fontWeight = FontWeight.Bold)
                        if (prod.purchaseUom.isNotBlank()) {
                            Text("En Compra (${prod.purchaseUom}): ${formatQty(UomConverter.fromBaseQty(baseQty, prod.purchaseUom, prod))} ${prod.purchaseUom}")
                        }
                        if (prod.salesUom.isNotBlank()) {
                            Text("En Venta (${prod.salesUom}): ${formatQty(UomConverter.fromBaseQty(baseQty, prod.salesUom, prod))} ${prod.salesUom}")
                        }
                        if (prod.unitWeightKg > 0.0) {
                            Text("Peso Logístico Estimado: ${formatQty(baseQty * prod.unitWeightKg)} kg", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WarehouseEditorDialog(
    existing: Warehouse?,
    onDismiss: () -> Unit,
    onSave: (String, String, WarehouseType, HazardCompatibility, Boolean, Double?, Double?, String) -> Unit
) {
    var code by remember { mutableStateOf(existing?.code ?: "ALM-01") }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var type by remember { mutableStateOf(existing?.typeEnum() ?: WarehouseType.CEDI) }
    var compat by remember { mutableStateOf(existing?.compatibilityEnum() ?: HazardCompatibility.GENERAL) }
    var tempCtrl by remember { mutableStateOf(existing?.temperatureControl ?: false) }
    var minT by remember { mutableStateOf(existing?.minTempC?.toString() ?: "2") }
    var maxT by remember { mutableStateOf(existing?.maxTempC?.toString() ?: "8") }
    var address by remember { mutableStateOf(existing?.address ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nuevo Almacén" else "Editar ${existing.code}") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(code, { code = it.uppercase(Locale.ROOT) }, label = { Text("Código *") }, singleLine = true, modifier = Modifier.weight(0.7f))
                    OutlinedTextField(name, { name = it }, label = { Text("Nombre *") }, singleLine = true, modifier = Modifier.weight(1.3f))
                }
                Text("Tipo de Almacén", style = MaterialTheme.typography.labelSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    WarehouseType.entries.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                    }
                }
                Text("Compatibilidad Química / Inocuidad", style = MaterialTheme.typography.labelSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    HazardCompatibility.entries.forEach { c ->
                        FilterChip(selected = compat == c, onClick = { compat = c }, label = { Text(c.label) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.AcUnit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Cadena de Frío / Temp. Controlada")
                    }
                    Switch(checked = tempCtrl, onCheckedChange = { tempCtrl = it })
                }
                if (tempCtrl) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(minT, { minT = it }, label = { Text("Mín °C") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(maxT, { maxT = it }, label = { Text("Máx °C") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                OutlinedTextField(address, { address = it }, label = { Text("Ubicación / Dirección") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        code, name, type, compat, tempCtrl,
                        if (tempCtrl) minT.replace(',', '.').toDoubleOrNull() else null,
                        if (tempCtrl) maxT.replace(',', '.').toDoubleOrNull() else null,
                        address
                    )
                },
                enabled = code.isNotBlank() && name.trim().length >= 2,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RegisterBatchDialog(
    warehouses: List<Warehouse>,
    products: List<Product>,
    onDismiss: () -> Unit,
    onSave: (
        Warehouse, Product, String, BatchSourceType, String, String, String,
        Double, String, Double, BatchQaStatus, Double?, String
    ) -> Unit
) {
    var wh by remember { mutableStateOf(warehouses.first()) }
    var whMenu by remember { mutableStateOf(false) }
    var prod by remember { mutableStateOf(products.first()) }
    var prodMenu by remember { mutableStateOf(false) }
    var batchCode by remember { mutableStateOf("L-${SimpleDateFormat("yyMMdd", Locale.US).format(Date())}-01") }
    var sourceType by remember { mutableStateOf(BatchSourceType.COMPRA) }
    var docRef by remember { mutableStateOf("") }
    var mfgDate by remember { mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())) }
    var expDate by remember { mutableStateOf("") }
    var inputUom by remember(prod) { mutableStateOf(prod.effectiveBaseUom()) }
    var qtyText by remember { mutableStateOf("10") }
    var costText by remember(prod) { mutableStateOf(prod.averageCostUsd.toString()) }
    var qaStatus by remember { mutableStateOf(BatchQaStatus.APROBADO) }
    var tempText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar Lote de Inventario") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { whMenu = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Almacén: ${wh.code} - ${wh.name}")
                }
                DropdownMenu(expanded = whMenu, onDismissRequest = { whMenu = false }) {
                    warehouses.forEach { w ->
                        DropdownMenuItem(text = { Text("${w.code} - ${w.name}") }, onClick = { wh = w; whMenu = false })
                    }
                }
                OutlinedButton(onClick = { prodMenu = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Producto: ${prod.sku} - ${prod.description}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                DropdownMenu(expanded = prodMenu, onDismissRequest = { prodMenu = false }) {
                    products.take(50).forEach { p ->
                        DropdownMenuItem(text = { Text("${p.sku} - ${p.description}") }, onClick = { prod = p; inputUom = p.effectiveBaseUom(); prodMenu = false })
                    }
                }
                OutlinedTextField(batchCode, { batchCode = it.uppercase(Locale.ROOT) }, label = { Text("Código de Lote *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                val uoms = listOfNotNull(prod.effectiveBaseUom(), prod.purchaseUom.takeIf { it.isNotBlank() }, prod.salesUom.takeIf { it.isNotBlank() }).distinct()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    uoms.forEach { u ->
                        FilterChip(selected = inputUom == u, onClick = { inputUom = u }, label = { Text(u) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(qtyText, { qtyText = it }, label = { Text("Cant. ($inputUom)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(costText, { costText = it }, label = { Text("Costo USD/$inputUom") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(mfgDate, { mfgDate = it }, label = { Text("Fab. YYYY-MM-DD") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(expDate, { expDate = it }, label = { Text("Vence YYYY-MM-DD") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(BatchQaStatus.APROBADO, BatchQaStatus.CUARENTENA).forEach { st ->
                        FilterChip(selected = qaStatus == st, onClick = { qaStatus = st }, label = { Text(st.label) })
                    }
                }
                OutlinedTextField(docRef, { docRef = it }, label = { Text("Doc. Referencia (OC / OP)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (wh.temperatureControl || prod.requiresColdChain) {
                    OutlinedTextField(tempText, { tempText = it }, label = { Text("Temperatura recepción °C") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(notes, { notes = it }, label = { Text("Notas") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            val q = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
            val c = costText.replace(',', '.').toDoubleOrNull() ?: 0.0
            Button(
                onClick = {
                    onSave(wh, prod, batchCode, sourceType, docRef, mfgDate, expDate, q, inputUom, c, qaStatus, tempText.replace(',', '.').toDoubleOrNull(), notes)
                },
                enabled = batchCode.isNotBlank() && q > 0.0,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("Registrar Lote") }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancelar") } }
    )
}

@Composable
private fun CreateTransferDialog(
    warehouses: List<Warehouse>,
    products: List<Product>,
    batches: List<InventoryBatch>,
    onDismiss: () -> Unit,
    onSave: (Warehouse, Warehouse, List<WarehouseTransferItem>, String) -> Unit
) {
    var fromWh by remember { mutableStateOf(warehouses.first()) }
    var toWh by remember { mutableStateOf(warehouses.getOrNull(1) ?: warehouses.first()) }
    var fromMenu by remember { mutableStateOf(false) }
    var toMenu by remember { mutableStateOf(false) }
    var prod by remember { mutableStateOf(products.firstOrNull()) }
    var prodMenu by remember { mutableStateOf(false) }
    var qtyText by remember { mutableStateOf("1") }
    var notes by remember { mutableStateOf("") }

    val availableFefo = remember(batches, fromWh.id, prod?.id) {
        if (prod == null) 0.0
        else FefoBatchEngine.sortAvailableFefo(
            batches = batches,
            productId = prod!!.id,
            warehouseId = fromWh.id,
            todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        ).sumOf { it.availableQty }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Traslado entre Almacenes (FEFO)") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { fromMenu = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Origen: ${fromWh.code} - ${fromWh.name}")
                }
                DropdownMenu(expanded = fromMenu, onDismissRequest = { fromMenu = false }) {
                    warehouses.forEach { w -> DropdownMenuItem(text = { Text("${w.code} - ${w.name}") }, onClick = { fromWh = w; fromMenu = false }) }
                }
                OutlinedButton(onClick = { toMenu = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Destino: ${toWh.code} - ${toWh.name}")
                }
                DropdownMenu(expanded = toMenu, onDismissRequest = { toMenu = false }) {
                    warehouses.forEach { w -> DropdownMenuItem(text = { Text("${w.code} - ${w.name}") }, onClick = { toWh = w; toMenu = false }) }
                }
                OutlinedButton(onClick = { prodMenu = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(prod?.let { "${it.sku} - ${it.description}" } ?: "Seleccionar producto")
                }
                DropdownMenu(expanded = prodMenu, onDismissRequest = { prodMenu = false }) {
                    products.take(50).forEach { p -> DropdownMenuItem(text = { Text("${p.sku} - ${p.description}") }, onClick = { prod = p; prodMenu = false }) }
                }
                if (prod != null) {
                    Text(
                        text = "Disponible FEFO en ${fromWh.code}: ${formatQty(availableFefo)} ${prod!!.effectiveBaseUom()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (availableFefo > 0) kalpeColors.success else kalpeColors.danger
                    )
                }
                OutlinedTextField(qtyText, { qtyText = it }, label = { Text("Cantidad Base (${prod?.effectiveBaseUom() ?: "UND"})") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text("Observaciones del traslado") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            val q = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
            Button(
                onClick = {
                    val p = prod ?: return@Button
                    onSave(
                        fromWh, toWh,
                        listOf(
                            WarehouseTransferItem(
                                productId = p.id,
                                productSku = p.sku,
                                productName = p.description,
                                uom = p.effectiveBaseUom(),
                                quantity = q,
                                baseQuantity = q
                            )
                        ),
                        notes
                    )
                },
                enabled = prod != null && fromWh.id != toWh.id && q > 0.0 && q <= availableFefo + 0.0001,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("Despachar Traslado") }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancelar") } }
    )
}
