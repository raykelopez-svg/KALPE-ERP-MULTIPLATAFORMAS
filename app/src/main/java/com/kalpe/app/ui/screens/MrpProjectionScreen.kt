package com.kalpe.app.ui.screens

import com.kalpe.app.ui.components.spotlightTarget

import com.kalpe.app.ui.theme.kalpeColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingCartCheckout
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.importer.ImportEntityType
import com.kalpe.app.data.model.ClientDotationItem
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.DotationFrequency
import com.kalpe.app.data.model.MrpDemandRow
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.network.BcvRateService
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.ui.components.ErpEmptyState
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
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot
import java.util.Calendar
import java.util.Locale

@Composable
fun MrpProjectionScreen(
    snapshot: ErpWorkspaceSnapshot,
    computeMrpRows: (ErpWorkspaceSnapshot, Int, Boolean, String) -> List<MrpDemandRow>,
    onSendToQuoter: (List<Pair<MrpDemandRow, Double>>) -> Unit,
    onSaveDotation: (String?, String, ClientSite, String, String, Double, DotationFrequency, String) -> Unit,
    onDeleteDotation: (String) -> Unit,
    onOpenImporter: (ImportEntityType) -> Unit
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Proyección MRP, 1 = Dotaciones Clientes
    var horizonMonths by remember { mutableIntStateOf(1) }
    val initialCal = remember { Calendar.getInstance() }
    var targetYear by remember { mutableIntStateOf(initialCal.get(Calendar.YEAR)) }
    var targetMonth by remember { mutableIntStateOf(initialCal.get(Calendar.MONTH) + 1) }
    val targetYearMonth = remember(targetYear, targetMonth) {
        String.format(Locale.US, "%04d-%02d", targetYear, targetMonth)
    }
    var groupWide by remember { mutableStateOf(false) }
    var onlyDeficit by remember { mutableStateOf(true) }
    var showDotationDialog by remember { mutableStateOf(false) }
    var editingDotation by remember { mutableStateOf<ClientDotationItem?>(null) }

    val allRows = remember(snapshot, horizonMonths, groupWide, targetYearMonth) {
        computeMrpRows(snapshot, horizonMonths, groupWide, targetYearMonth)
    }
    val visibleRows = remember(allRows, onlyDeficit) {
        if (onlyDeficit) allRows.filter { it.suggestedBuyQty > 0.0 } else allRows
    }

    // Track user selection & quantity overrides keyed by Profit SKU
    val selectionOverrides = remember(horizonMonths, groupWide, snapshot.activeCompany?.id) {
        mutableStateMapOf<String, Boolean>()
    }
    val qtyOverrides = remember(horizonMonths, groupWide, snapshot.activeCompany?.id) {
        mutableStateMapOf<String, Double>()
    }

    val selectedPairs = visibleRows.mapNotNull { row ->
        val isChecked = selectionOverrides[row.product.sku] ?: (row.suggestedBuyQty > 0.0)
        val qty = qtyOverrides[row.product.sku] ?: row.suggestedBuyQty
        if (isChecked && qty > 0.0) row to qty else null
    }
    val estimatedInvestmentUsd = selectedPairs.sumOf { (row, qty) -> qty * row.estimatedUnitCostUsd }
    val bcv = snapshot.settings.bcvRate
    val companyId = snapshot.activeCompany?.id.orEmpty()

    Scaffold(
        floatingActionButton = {
            if (activeTab == 1 && snapshot.clients.isNotEmpty() && snapshot.products.isNotEmpty()) {
                FloatingActionButton(
                    onClick = { editingDotation = null; showDotationDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .testTag("add_dotation_fab")
                        .spotlightTarget("add_dotation_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Agregar dotación de cliente")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(
                selectedTabIndex = activeTab,
                modifier = Modifier.spotlightTarget("mrp_tabs_bar")
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Proyección MRP (${allRows.count { it.suggestedBuyQty > 0.0 }})") },
                    modifier = Modifier.testTag("mrp_tab_projection")
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Dotaciones (${snapshot.clientDotations.size})") },
                    modifier = Modifier.testTag("mrp_tab_dotations")
                )
            }

            if (activeTab == 0) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Target Month Selector + Cycle Explanation
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = {
                                    if (targetMonth <= 1) {
                                        targetYear -= 1; targetMonth = 12
                                    } else {
                                        targetMonth -= 1
                                    }
                                },
                                modifier = Modifier.testTag("mrp_prev_month")
                            ) {
                                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Mes anterior")
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "Mes base: $targetYearMonth (solo entregas que tocan)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (targetMonth >= 12) {
                                        targetYear += 1; targetMonth = 1
                                    } else {
                                        targetMonth += 1
                                    }
                                },
                                modifier = Modifier.testTag("mrp_next_month")
                            ) {
                                Icon(Icons.Rounded.ChevronRight, contentDescription = "Mes siguiente")
                            }
                        }
                    }

                    // Horizon + Scope controls
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(listOf(1, 2, 3, 6)) { m ->
                            FilterChip(
                                selected = horizonMonths == m,
                                onClick = { horizonMonths = m },
                                label = { Text("$m ${if (m == 1) "Mes" else "Meses"}") },
                                modifier = Modifier.testTag("mrp_horizon_$m")
                            )
                        }
                        item {
                            FilterChip(
                                selected = groupWide,
                                onClick = { groupWide = !groupWide },
                                label = { Text(if (groupWide) "Grupo Total" else snapshot.activeCompany?.shortName ?: "Empresa") },
                                modifier = Modifier.testTag("mrp_scope_toggle")
                            )
                        }
                        item {
                            FilterChip(
                                selected = onlyDeficit,
                                onClick = { onlyDeficit = !onlyDeficit },
                                label = { Text("Solo déficit") }
                            )
                        }
                    }

                    // Summary Action Strip
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "${selectedPairs.size} ítems a cotizar ($targetYearMonth + ${horizonMonths}m)",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "Estimado ${formatUsd(estimatedInvestmentUsd)} • ${formatBs(estimatedInvestmentUsd, bcv)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Button(
                                    onClick = { onSendToQuoter(selectedPairs) },
                                    enabled = selectedPairs.isNotEmpty(),
                                    modifier = Modifier.testTag("send_mrp_to_quoter_button")
                                ) {
                                    Icon(Icons.Rounded.ShoppingCartCheckout, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Cotizar")
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (visibleRows.isEmpty()) {
                            item {
                                ErpEmptyState(
                                    icon = Icons.Rounded.Analytics,
                                    title = "Sin déficit proyectado",
                                    subtitle = "Tu inventario actual cubre la demanda proyectada para $horizonMonths mes(es), o registra dotaciones por cliente en la pestaña Dotaciones."
                                )
                            }
                        } else {
                            items(visibleRows, key = { it.product.sku }) { row ->
                                val checked = selectionOverrides[row.product.sku] ?: (row.suggestedBuyQty > 0.0)
                                val qty = qtyOverrides[row.product.sku] ?: row.suggestedBuyQty
                                MrpDemandCard(
                                    row = row,
                                    checked = checked,
                                    buyQty = qty,
                                    onCheckedChange = { selectionOverrides[row.product.sku] = it },
                                    onQtyChange = { qtyOverrides[row.product.sku] = it }
                                )
                            }
                        }
                    }
                }
            } else {
                // Tab 1: Dotaciones por Cliente
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Consumo recurrente por sede (${snapshot.activeCompany?.shortName ?: ""})",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { onOpenImporter(ImportEntityType.CLIENT_DOTATIONS) },
                            modifier = Modifier.testTag("import_dotations_excel_button")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Excel")
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (snapshot.clientDotations.isEmpty()) {
                            item {
                                ErpEmptyState(
                                    icon = Icons.Rounded.PlaylistAddCheck,
                                    title = "Sin dotaciones estructuradas",
                                    subtitle = "Importa tu hoja Excel de dotaciones por cliente o agrega ítems con el botón + para alimentar el cálculo MRP."
                                )
                            }
                        } else {
                            items(snapshot.clientDotations, key = { it.id }) { dot ->
                                DotationItemCard(
                                    dotation = dot,
                                    onEdit = { editingDotation = dot; showDotationDialog = true },
                                    onDelete = { onDeleteDotation(dot.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDotationDialog && snapshot.clients.isNotEmpty() && snapshot.products.isNotEmpty()) {
        AddDotationDialog(
            existing = editingDotation,
            clients = snapshot.clients,
            products = snapshot.products,
            onDismiss = { showDotationDialog = false; editingDotation = null },
            onSave = { client, product, qty, freq, nextDate ->
                onSaveDotation(editingDotation?.id, companyId, client, product.sku, product.description, qty, freq, nextDate)
                showDotationDialog = false
                editingDotation = null
            }
        )
    }
}

@Composable
private fun MrpDemandCard(
    row: MrpDemandRow,
    checked: Boolean,
    buyQty: Double,
    onCheckedChange: (Boolean) -> Unit,
    onQtyChange: (Double) -> Unit
) {
    var qtyText by remember(buyQty) { mutableStateOf(formatQty(buyQty)) }
    val hasDeficit = row.suggestedBuyQty > 0.0

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (hasDeficit) CrimsonDanger.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = onCheckedChange
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(row.product.sku, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        StatusPill(row.product.category, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = row.product.description,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Demanda: ${formatQty(row.projectedDemand)} ${row.product.uom}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Stock: ${formatQty(row.product.currentStock)} (Mín ${formatQty(row.product.minStock)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (row.product.belowMinimum()) CrimsonDanger else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (row.clientBreakdown.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Sedes: " + row.clientBreakdown.take(3).joinToString(" • ") { "${it.first} (${formatQty(it.second)}/m)" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val best = row.bestSupplierPrice
                    if (best != null) {
                        StatusPill(
                            label = "Mejor: ${best.supplierName.take(18)} ${formatUsd(best.netBasePriceUsd(row.product.ivaPercent))}",
                            containerColor = kalpeColors.successContainer,
                            contentColor = kalpeColors.success
                        )
                    } else {
                        StatusPill(
                            label = "Costo maestro: ${formatUsd(row.product.averageCostUsd)}",
                            containerColor = kalpeColors.warningContainer,
                            contentColor = kalpeColors.warning
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = {
                        qtyText = it
                        val parsed = it.replace(',', '.').toDoubleOrNull()
                        if (parsed != null && parsed >= 0.0) onQtyChange(parsed)
                    },
                    label = { Text("Comprar") },
                    singleLine = true,
                    modifier = Modifier.width(104.dp)
                )
            }
        }
    }
}

@Composable
private fun DotationItemCard(
    dotation: ClientDotationItem,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(dotation.clientName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "${dotation.productDescription.ifBlank { dotation.productSku }} • Código ${dotation.productSku}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(
                        label = "${formatQty(dotation.monthlyQuantity)} / ${dotation.frequencyEnum().label}",
                        containerColor = kalpeColors.slateContainer,
                        contentColor = kalpeColors.slate
                    )
                    if (dotation.nextDeliveryDate.isNotBlank()) {
                        StatusPill(
                            label = "Entrega: ${dotation.nextDeliveryDate}",
                            containerColor = kalpeColors.successContainer,
                            contentColor = kalpeColors.success
                        )
                    } else if (dotation.frequencyEnum() != DotationFrequency.MENSUAL) {
                        StatusPill(
                            label = "Equiv. ${formatQty(dotation.effectiveMonthlyRate())}/mes",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Rounded.Edit, contentDescription = "Editar dotación", tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar dotación", tint = kalpeColors.danger)
            }
        }
    }
}

@Composable
private fun AddDotationDialog(
    existing: ClientDotationItem? = null,
    clients: List<ClientSite>,
    products: List<Product>,
    onDismiss: () -> Unit,
    onSave: (ClientSite, Product, Double, DotationFrequency, String) -> Unit
) {
    var selectedClient by remember {
        mutableStateOf(
            existing?.let { e -> clients.firstOrNull { it.id == e.clientId || it.name.equals(e.clientName, true) } }
                ?: clients.first()
        )
    }
    var clientExpanded by remember { mutableStateOf(false) }
    var clientSearch by remember { mutableStateOf("") }
    var selectedProduct by remember {
        mutableStateOf(
            existing?.let { e -> products.firstOrNull { it.sku.equals(e.productSku, true) } }
                ?: products.first()
        )
    }
    var productExpanded by remember { mutableStateOf(false) }
    var productSearch by remember { mutableStateOf("") }
    var qtyInput by remember { mutableStateOf(existing?.let { formatQty(it.monthlyQuantity) } ?: "6") }
    var frequency by remember { mutableStateOf(existing?.frequencyEnum() ?: DotationFrequency.MENSUAL) }
    var nextDeliveryDate by remember {
        mutableStateOf(existing?.nextDeliveryDate?.ifBlank { BcvRateService.todayIso() } ?: BcvRateService.todayIso())
    }
    val filteredClients = remember(clients, clientSearch) {
        clients.filter { SearchUtils.matchesNormalized(clientSearch, it.name, it.address, it.assignedLeaderName) }
    }
    val filteredProducts = remember(products, productSearch) {
        products.filter { SearchUtils.matchesNormalized(productSearch, it.description, it.sku, it.category, it.uom) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nueva Dotación MRP" else "Editar Dotación MRP") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = { clientExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Cliente: ${selectedClient.name}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                DropdownMenu(expanded = clientExpanded, onDismissRequest = { clientExpanded = false }) {
                    OutlinedTextField(
                        value = clientSearch,
                        onValueChange = { clientSearch = it },
                        placeholder = { Text("Buscar cliente o estructura...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    filteredClients.take(40).forEach { cli ->
                        DropdownMenuItem(
                            text = { Text(cli.name) },
                            onClick = { selectedClient = cli; clientExpanded = false }
                        )
                    }
                }

                OutlinedButton(onClick = { productExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("${selectedProduct.description} (${selectedProduct.sku})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                DropdownMenu(expanded = productExpanded, onDismissRequest = { productExpanded = false }) {
                    OutlinedTextField(
                        value = productSearch,
                        onValueChange = { productSearch = it },
                        placeholder = { Text("Buscar producto o SKU...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    filteredProducts.take(40).forEach { prod ->
                        DropdownMenuItem(
                            text = { Text("${prod.description} (${prod.sku})") },
                            onClick = { selectedProduct = prod; productExpanded = false }
                        )
                    }
                }

                OutlinedTextField(
                    value = qtyInput,
                    onValueChange = { qtyInput = it },
                    label = { Text("Cantidad por entrega (${selectedProduct.uom}) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Ciclo / Frecuencia de Entrega:", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DotationFrequency.entries) { f ->
                        FilterChip(
                            selected = frequency == f,
                            onClick = { frequency = f },
                            label = { Text(f.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = nextDeliveryDate,
                    onValueChange = { nextDeliveryDate = it.take(10) },
                    label = { Text("Fecha Base / Próxima Entrega (AAAA-MM-DD)") },
                    placeholder = { Text("Ej. 2026-12-01") },
                    supportingText = { Text("El MRP proyectará esta dotación solo en los meses donde corresponda su ciclo (${frequency.label}).") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dotation_next_delivery_date_input")
                )
            }
        },
        confirmButton = {
            val parsed = qtyInput.replace(',', '.').toDoubleOrNull() ?: 0.0
            Button(
                onClick = { onSave(selectedClient, selectedProduct, parsed, frequency, nextDeliveryDate.trim()) },
                enabled = parsed > 0.0
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
