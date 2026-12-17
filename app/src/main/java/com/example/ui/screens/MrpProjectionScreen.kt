package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlaylistAddCheck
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
import com.example.data.importer.ImportEntityType
import com.example.data.model.ClientDotationItem
import com.example.data.model.ClientSite
import com.example.data.model.DotationFrequency
import com.example.data.model.MrpDemandRow
import com.example.data.model.Product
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

@Composable
fun MrpProjectionScreen(
    snapshot: ErpWorkspaceSnapshot,
    computeMrpRows: (ErpWorkspaceSnapshot, Int, Boolean) -> List<MrpDemandRow>,
    onSendToQuoter: (List<Pair<MrpDemandRow, Double>>) -> Unit,
    onSaveDotation: (String?, String, ClientSite, String, String, Double, DotationFrequency) -> Unit,
    onDeleteDotation: (String) -> Unit,
    onOpenImporter: (ImportEntityType) -> Unit
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Proyección MRP, 1 = Dotaciones Clientes
    var horizonMonths by remember { mutableIntStateOf(1) }
    var groupWide by remember { mutableStateOf(false) }
    var onlyDeficit by remember { mutableStateOf(true) }
    var showDotationDialog by remember { mutableStateOf(false) }

    val allRows = remember(snapshot, horizonMonths, groupWide) {
        computeMrpRows(snapshot, horizonMonths, groupWide)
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
                    onClick = { showDotationDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("add_dotation_fab")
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
            TabRow(selectedTabIndex = activeTab) {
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
                    // Horizon + Scope controls
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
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
                                        text = "${selectedPairs.size} ítems a cotizar (Horizonte $horizonMonths m)",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "Est. ${formatUsd(estimatedInvestmentUsd)} • ${formatBs(estimatedInvestmentUsd, bcv)}",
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
            clients = snapshot.clients,
            products = snapshot.products,
            onDismiss = { showDotationDialog = false },
            onSave = { client, product, qty, freq ->
                onSaveDotation(null, companyId, client, product.sku, product.description, qty, freq)
                showDotationDialog = false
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
                            containerColor = EmeraldContainer,
                            contentColor = EmeraldSuccess
                        )
                    } else {
                        StatusPill(
                            label = "Costo maestro: ${formatUsd(row.product.averageCostUsd)}",
                            containerColor = AmberContainer,
                            contentColor = AmberTertiary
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
                    text = "${dotation.productDescription.ifBlank { dotation.productSku }} • Cód. ${dotation.productSku}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(
                        label = "${formatQty(dotation.monthlyQuantity)} / ${dotation.frequencyEnum().label}",
                        containerColor = CyanContainer,
                        contentColor = CyanSecondary
                    )
                    if (dotation.frequencyEnum() != DotationFrequency.MENSUAL) {
                        StatusPill(
                            label = "Equiv. ${formatQty(dotation.effectiveMonthlyRate())}/mes",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar dotación", tint = CrimsonDanger)
            }
        }
    }
}

@Composable
private fun AddDotationDialog(
    clients: List<ClientSite>,
    products: List<Product>,
    onDismiss: () -> Unit,
    onSave: (ClientSite, Product, Double, DotationFrequency) -> Unit
) {
    var selectedClient by remember { mutableStateOf(clients.first()) }
    var clientExpanded by remember { mutableStateOf(false) }
    var selectedProduct by remember { mutableStateOf(products.first()) }
    var productExpanded by remember { mutableStateOf(false) }
    var qtyInput by remember { mutableStateOf("6") }
    var frequency by remember { mutableStateOf(DotationFrequency.MENSUAL) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva Dotación MRP") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = { clientExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Cliente: ${selectedClient.name}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                DropdownMenu(expanded = clientExpanded, onDismissRequest = { clientExpanded = false }) {
                    clients.forEach { cli ->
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
                    products.forEach { prod ->
                        DropdownMenuItem(
                            text = { Text("${prod.description} (${prod.sku})") },
                            onClick = { selectedProduct = prod; productExpanded = false }
                        )
                    }
                }

                OutlinedTextField(
                    value = qtyInput,
                    onValueChange = { qtyInput = it },
                    label = { Text("Cantidad por período (${selectedProduct.uom}) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Frecuencia", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DotationFrequency.entries) { f ->
                        FilterChip(
                            selected = frequency == f,
                            onClick = { frequency = f },
                            label = { Text(f.label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            val parsed = qtyInput.replace(',', '.').toDoubleOrNull() ?: 0.0
            Button(
                onClick = { onSave(selectedClient, selectedProduct, parsed, frequency) },
                enabled = parsed > 0.0
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
