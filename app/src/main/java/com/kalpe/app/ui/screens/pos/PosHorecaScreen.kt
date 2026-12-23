package com.kalpe.app.ui.screens.pos

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.distribution.PriceList
import com.kalpe.app.data.industrial.BomFormula
import com.kalpe.app.data.industrial.InventoryBatch
import com.kalpe.app.data.industrial.KalpeSystemModule
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.ErpUserRole
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.pdf.PosThermalPdfGenerator
import com.kalpe.app.data.pos.PosBusinessSubtype
import com.kalpe.app.data.pos.PosCalculator
import com.kalpe.app.data.pos.PosKdsItemStatus
import com.kalpe.app.data.pos.PosKdsStation
import com.kalpe.app.data.pos.PosOrder
import com.kalpe.app.data.pos.PosOrderChannel
import com.kalpe.app.data.pos.PosOrderItem
import com.kalpe.app.data.pos.PosOrderStatus
import com.kalpe.app.data.pos.PosShift
import com.kalpe.app.data.pos.PosShiftCloseSummary
import com.kalpe.app.data.pos.PosShiftStatus
import com.kalpe.app.data.pos.PosTable
import com.kalpe.app.ui.components.ErpElevatedCard
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.PdfPreviewDialog
import com.kalpe.app.ui.components.QrScannerDialog
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatBs
import com.kalpe.app.ui.components.formatQty
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.ui.theme.kalpeColors
import com.kalpe.app.viewmodel.PosViewModel
import java.util.Locale

private enum class PosScreenTab(val label: String) {
    CAJA("Caja Rápida"),
    MESAS_KDS("Mesas y KDS"),
    TICKETS("Tickets"),
    TURNO("Reporte X / Z")
}

private data class ThermalPdfRequest(
    val title: String,
    val fileName: String,
    val bytes: ByteArray
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PosHorecaScreen(
    company: Company?,
    activeRole: ErpUserRole,
    bcvRate: Double,
    products: List<Product>,
    clients: List<ClientSite>,
    priceLists: List<PriceList>,
    boms: List<BomFormula>,
    batches: List<InventoryBatch>,
    shifts: List<PosShift>,
    orders: List<PosOrder>,
    tables: List<PosTable>,
    lastCompletedOrder: PosOrder?,
    lastCloseSummary: Pair<PosShift, PosShiftCloseSummary>?,
    isBusy: Boolean,
    posViewModel: PosViewModel,
    onNotifyMessage: (String) -> Unit
) {
    val activeCompany = company
    if (activeCompany == null) {
        ErpEmptyState(
            icon = Icons.Rounded.Payments,
            title = "Sin empresa activa",
            subtitle = "Selecciona o crea una empresa con perfil Comercio / HoReCa en Catálogos."
        )
        return
    }

    val cid = activeCompany.id
    val companyProducts = remember(products, cid) { products.filter { it.companyId == cid } }
    val productsById = remember(companyProducts) { companyProducts.associateBy { it.id } }
    val bomsByProductId = remember(boms, cid) {
        boms.filter { it.companyId == cid && it.active }.associateBy { it.outputProductId }
    }
    val companyShifts = remember(shifts, cid) { shifts.filter { it.companyId == cid } }
    val activeShift = remember(companyShifts) {
        companyShifts.firstOrNull { it.statusEnum() == PosShiftStatus.ABIERTA }
    }
    val companyOrders = remember(orders, cid) { orders.filter { it.companyId == cid } }
    val companyTables = remember(tables, cid) { tables.filter { it.companyId == cid } }
    val companyBatches = remember(batches, cid) { batches.filter { it.companyId == cid } }
    val companyClients = remember(clients, cid) { clients.filter { it.companyId == cid } }

    val canCharge = activeRole != ErpUserRole.MESERO
    val canVoid = activeRole == ErpUserRole.GERENCIA || activeRole == ErpUserRole.ADMINISTRACION
    val canManageTables = activeRole == ErpUserRole.GERENCIA || activeRole == ErpUserRole.ADMINISTRACION || activeRole == ErpUserRole.CAJERO
    val showReturnables = KalpeSystemModule.ENVASES_COMODATO.code in activeCompany.enabledModules
    val tablesEnabled = activeCompany.posEnableTablesAndKds

    val tabs = remember(tablesEnabled) {
        if (tablesEnabled) {
            listOf(PosScreenTab.CAJA, PosScreenTab.MESAS_KDS, PosScreenTab.TICKETS, PosScreenTab.TURNO)
        } else {
            listOf(PosScreenTab.CAJA, PosScreenTab.TICKETS, PosScreenTab.TURNO)
        }
    }
    var selectedTab by remember { mutableStateOf(PosScreenTab.CAJA) }
    LaunchedEffect(tablesEnabled) {
        if (!tablesEnabled && selectedTab == PosScreenTab.MESAS_KDS) {
            selectedTab = PosScreenTab.CAJA
        }
    }

    // Price resolver: PriceList (MOSTRADOR / DETAL / default) -> fallback 30% markup over cost (cost never shown to CAJERO/MESERO)
    val resolvedPrices = remember(companyProducts, priceLists, cid) {
        val activeLists = priceLists.filter { it.companyId == cid && it.active }
        val preferredList = activeLists.firstOrNull { it.channel.equals("DETAL", ignoreCase = true) }
            ?: activeLists.firstOrNull()
        val listMap = preferredList?.parsedItems()?.associateBy { it.productId }.orEmpty()
        companyProducts.associate { p ->
            val fromList = listMap[p.id]?.basePriceUsd?.takeIf { it > 0.0 }
            val fallback = if (p.averageCostUsd > 0.0) PosCalculator.round2(p.averageCostUsd * 1.30) else 1.0
            p.id to (fromList ?: fallback)
        }
    }

    // Cart & active order state
    val cartItems = remember { mutableStateListOf<PosOrderItem>() }
    var editingOrder by remember { mutableStateOf<PosOrder?>(null) }
    var selectedTable by remember { mutableStateOf<PosTable?>(null) }
    var orderChannel by remember { mutableStateOf(PosOrderChannel.MOSTRADOR) }
    var tipPercent by remember { mutableDoubleStateOf(0.0) }
    var ticketDiscountPercent by remember { mutableDoubleStateOf(0.0) }

    // Search & dialogs
    var searchQuery by remember { mutableStateOf("") }
    var categoryFilter by remember { mutableStateOf("Todas") }
    var showQrScanner by remember { mutableStateOf(false) }
    var showCheckoutDialog by remember { mutableStateOf(false) }
    var showSplitDialog by remember { mutableStateOf(false) }
    var editingCartIndex by remember { mutableIntStateOf(-1) }
    var showOpenShiftDialog by remember { mutableStateOf(false) }
    var closingShift by remember { mutableStateOf<PosShift?>(null) }
    var voidingOrder by remember { mutableStateOf<PosOrder?>(null) }
    var pdfRequest by remember { mutableStateOf<ThermalPdfRequest?>(null) }

    LaunchedEffect(lastCompletedOrder) {
        if (lastCompletedOrder != null) {
            pdfRequest = ThermalPdfRequest(
                title = "Ticket ${lastCompletedOrder.ticketCode} (${activeCompany.posThermalPaperWidthMm}mm)",
                fileName = "Ticket_${lastCompletedOrder.ticketCode}.pdf",
                bytes = PosThermalPdfGenerator.buildCustomerTicketPdf(activeCompany, lastCompletedOrder, isPrecheck = false)
            )
            posViewModel.clearLastCompletedOrder()
        }
    }

    LaunchedEffect(lastCloseSummary) {
        val pair = lastCloseSummary
        if (pair != null) {
            pdfRequest = ThermalPdfRequest(
                title = "Cierre Z ${pair.first.shiftCode} (${activeCompany.posThermalPaperWidthMm}mm)",
                fileName = "CierreZ_${pair.first.shiftCode}.pdf",
                bytes = PosThermalPdfGenerator.buildShiftCloseZPdf(activeCompany, pair.first, pair.second)
            )
            posViewModel.clearLastCloseSummary()
        }
    }

    val totals = remember(cartItems.toList(), ticketDiscountPercent, tipPercent, bcvRate) {
        PosCalculator.computeOrderTotals(cartItems.toList(), ticketDiscountPercent, tipPercent, bcvRate)
    }

    val categories = remember(companyProducts) {
        listOf("Todas") + companyProducts.map { it.category.ifBlank { "General" } }.distinct().sorted()
    }
    val filteredProducts = remember(companyProducts, searchQuery, categoryFilter) {
        val q = searchQuery.trim().lowercase(Locale.getDefault())
        companyProducts.filter { p ->
            val catMatch = categoryFilter == "Todas" || p.category.ifBlank { "General" } == categoryFilter
            val qMatch = q.isEmpty() ||
                p.description.lowercase(Locale.getDefault()).contains(q) ||
                p.sku.lowercase(Locale.getDefault()).contains(q)
            catMatch && qMatch
        }
    }

    fun addProductToCart(product: Product, qtyToAdd: Double = 1.0) {
        val price = resolvedPrices[product.id] ?: 1.0
        val idx = cartItems.indexOfFirst {
            it.productId == product.id && it.modifiers.isEmpty() && it.discountPercent == 0.0
        }
        val bom = bomsByProductId[product.id]
        val defaultStation = if (tablesEnabled) PosKdsStation.COCINA.code else PosKdsStation.CAJA.code
        if (idx >= 0) {
            val prev = cartItems[idx]
            val next = prev.copy(quantity = PosCalculator.round2(prev.quantity + qtyToAdd))
            cartItems[idx] = next.copy(lineTotalUsd = PosCalculator.computeLineNetUsd(next))
        } else {
            val item = PosOrderItem(
                productId = product.id,
                sku = product.sku,
                description = product.description,
                quantity = qtyToAdd,
                unitPriceUsd = price,
                ivaPercent = product.ivaPercent,
                station = defaultStation,
                kdsStatus = PosKdsItemStatus.PENDIENTE.code,
                bomId = bom?.id.orEmpty(),
                lineTotalUsd = PosCalculator.round2(price * qtyToAdd)
            )
            cartItems.add(item)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header strip
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "POS HoReCa • ${PosBusinessSubtype.fromCode(activeCompany.posBusinessSubtype).label}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "BCV: ${String.format(Locale.US, "%.2f", bcvRate)} Bs./$ • Papel ${activeCompany.posThermalPaperWidthMm}mm" +
                                if (activeCompany.posAutoDeductBom) " • Auto-BOM" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (activeShift != null) {
                        StatusPill(
                            label = "Caja: ${activeShift.shiftCode}",
                            containerColor = kalpeColors.successContainer,
                            contentColor = kalpeColors.success
                        )
                    } else if (canCharge) {
                        Button(
                            onClick = { showOpenShiftDialog = true },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("pos_header_open_shift")
                        ) {
                            Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Abrir Caja")
                        }
                    } else {
                        StatusPill(
                            label = "Caja Cerrada",
                            containerColor = kalpeColors.warningContainer,
                            contentColor = kalpeColors.warning
                        )
                    }
                }

                ScrollableTabRow(
                    selectedTabIndex = tabs.indexOf(selectedTab).coerceAtLeast(0),
                    edgePadding = 0.dp
                ) {
                    tabs.forEach { tab ->
                        Tab(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            text = { Text(tab.label, fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier.testTag("pos_tab_${tab.name.lowercase()}")
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        when (selectedTab) {
            PosScreenTab.CAJA -> {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    val isWide = maxWidth >= 720.dp
                    val catalogPane: @Composable (Modifier) -> Unit = { mod ->
                        Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Buscar plato, bebida o SKU...") },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("pos_product_search")
                                )
                                Surface(
                                    onClick = { showQrScanner = true },
                                    shape = RoundedCornerShape(12.dp),
                                    color = kalpeColors.navyContainer,
                                    modifier = Modifier.size(48.dp).testTag("pos_scan_barcode_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Escanear código de barras", tint = kalpeColors.navy)
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                categories.forEach { cat ->
                                    FilterChip(
                                        selected = categoryFilter == cat,
                                        onClick = { categoryFilter = cat },
                                        label = { Text(cat) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }

                            if (filteredProducts.isEmpty()) {
                                ErpEmptyState(
                                    icon = Icons.Rounded.Search,
                                    title = "Sin productos",
                                    subtitle = "No hay artículos que coincidan con tu búsqueda en esta empresa."
                                )
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(minSize = 148.dp),
                                    contentPadding = PaddingValues(bottom = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    items(filteredProducts, key = { it.id }) { prod ->
                                        val priceUsd = resolvedPrices[prod.id] ?: 1.0
                                        val hasBom = activeCompany.posAutoDeductBom && bomsByProductId.containsKey(prod.id)
                                        Surface(
                                            onClick = { addProductToCart(prod) },
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier.testTag("pos_prod_${prod.sku}")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = prod.sku,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontFamily = FontFamily.Monospace,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1
                                                    )
                                                    Text(
                                                        text = if (hasBom) "Receta" else "${formatQty(prod.currentStock)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = when {
                                                            hasBom -> kalpeColors.navy
                                                            prod.currentStock <= 0.0 -> kalpeColors.danger
                                                            else -> kalpeColors.success
                                                        }
                                                    )
                                                }
                                                Text(
                                                    text = prod.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${formatUsd(priceUsd)} • ${formatBs(priceUsd, bcvRate)}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = kalpeColors.navy
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val cartPane: @Composable (Modifier) -> Unit = { mod ->
                        ErpElevatedCard(modifier = mod) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = selectedTable?.let { "Cuenta: ${it.name}" }
                                                ?: editingOrder?.let { "Orden: ${it.ticketCode}" }
                                                ?: "Ticket Actual (${cartItems.size})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = PosOrder.NON_FISCAL_LEGEND,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = kalpeColors.warning,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (cartItems.isNotEmpty() || selectedTable != null || editingOrder != null) {
                                        IconButton(
                                            onClick = {
                                                cartItems.clear()
                                                editingOrder = null
                                                selectedTable = null
                                                tipPercent = 0.0
                                                ticketDiscountPercent = 0.0
                                            }
                                        ) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Limpiar ticket")
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PosOrderChannel.entries.forEach { ch ->
                                        FilterChip(
                                            selected = orderChannel == ch,
                                            onClick = { orderChannel = ch },
                                            label = { Text(ch.label) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                    }
                                }

                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (cartItems.isEmpty()) {
                                        item {
                                            Text(
                                                text = "Toca productos del catálogo o escanea el código de barras para agregar.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(vertical = 12.dp)
                                            )
                                        }
                                    } else {
                                        items(cartItems.size) { idx ->
                                            val item = cartItems[idx]
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { editingCartIndex = idx }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = item.description,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = buildString {
                                                                append("${formatUsd(item.unitPriceUsd)} c/u")
                                                                if (item.discountPercent > 0.0) append(" (-${item.discountPercent.toInt()}%)")
                                                                if (item.modifiers.isNotEmpty()) append(" • ${item.modifiers.joinToString(", ")}")
                                                            },
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            if (item.quantity <= 1.0) {
                                                                cartItems.removeAt(idx)
                                                            } else {
                                                                val next = item.copy(quantity = PosCalculator.round2(item.quantity - 1.0))
                                                                cartItems[idx] = next.copy(lineTotalUsd = PosCalculator.computeLineNetUsd(next))
                                                            }
                                                        }
                                                    ) {
                                                        Icon(Icons.Rounded.Remove, contentDescription = "Restar cantidad", modifier = Modifier.size(18.dp))
                                                    }
                                                    Text(
                                                        text = if (item.quantity % 1.0 == 0.0) item.quantity.toInt().toString() else formatQty(item.quantity),
                                                        fontWeight = FontWeight.Bold,
                                                        fontFamily = FontFamily.Monospace
                                                    )
                                                    IconButton(
                                                        onClick = {
                                                            val next = item.copy(quantity = PosCalculator.round2(item.quantity + 1.0))
                                                            cartItems[idx] = next.copy(lineTotalUsd = PosCalculator.computeLineNetUsd(next))
                                                        }
                                                    ) {
                                                        Icon(Icons.Rounded.Add, contentDescription = "Sumar cantidad", modifier = Modifier.size(18.dp))
                                                    }
                                                    Text(
                                                        text = formatUsd(item.lineTotalUsd),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        fontFamily = FontFamily.Monospace
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Propina:", style = MaterialTheme.typography.labelSmall)
                                    listOf(0.0, 5.0, 10.0).forEach { pct ->
                                        FilterChip(
                                            selected = tipPercent == pct,
                                            onClick = { tipPercent = pct },
                                            label = { Text("${pct.toInt()}%") },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                    }
                                }

                                HorizontalDivider()

                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Subtotal + IVA:", style = MaterialTheme.typography.labelSmall)
                                        Text(
                                            "${formatUsd(totals.subtotalUsd)} + ${formatUsd(totals.ivaUsd)}",
                                            fontFamily = FontFamily.Monospace,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("TOTAL:", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                formatUsd(totals.totalUsd),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontFamily = FontFamily.Monospace,
                                                color = kalpeColors.navy
                                            )
                                            Text(
                                                formatBs(totals.totalUsd, bcvRate),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontFamily = FontFamily.Monospace,
                                                color = kalpeColors.slate
                                            )
                                        }
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (cartItems.isNotEmpty()) {
                                        OutlinedButton(
                                            onClick = { showSplitDialog = true },
                                            modifier = Modifier.heightIn(min = 48.dp).testTag("pos_split_bill_button")
                                        ) {
                                            Icon(Icons.Rounded.CallSplit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Dividir")
                                        }
                                    }
                                    if (tablesEnabled || selectedTable != null) {
                                        OutlinedButton(
                                            onClick = {
                                                if (activeShift == null) {
                                                    onNotifyMessage("Abre un Turno de Caja primero.")
                                                } else {
                                                    posViewModel.sendOrUpdateTableOrder(
                                                        existingOrder = editingOrder,
                                                        companyId = cid,
                                                        shiftId = activeShift.id,
                                                        table = selectedTable,
                                                        orderChannel = if (selectedTable != null) PosOrderChannel.MESA else orderChannel,
                                                        customerName = editingOrder?.customerName ?: (selectedTable?.name ?: "Cliente Mesa"),
                                                        customerRif = editingOrder?.customerRif.orEmpty(),
                                                        items = cartItems.toList(),
                                                        ticketDiscountPercent = ticketDiscountPercent,
                                                        tipPercent = tipPercent,
                                                        bcvRate = bcvRate,
                                                        sendToKitchen = true
                                                    ) { saved ->
                                                        editingOrder = saved
                                                        pdfRequest = ThermalPdfRequest(
                                                            title = "Comanda ${saved.ticketCode}",
                                                            fileName = "Comanda_${saved.ticketCode}.pdf",
                                                            bytes = PosThermalPdfGenerator.buildKitchenCommandPdf(activeCompany, saved, null)
                                                        )
                                                    }
                                                }
                                            },
                                            enabled = !isBusy && cartItems.isNotEmpty(),
                                            modifier = Modifier.heightIn(min = 48.dp).testTag("pos_send_kds_button")
                                        ) {
                                            Icon(Icons.Rounded.Restaurant, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Comanda")
                                        }
                                    }
                                    if (canCharge) {
                                        Button(
                                            onClick = {
                                                if (activeShift == null) {
                                                    showOpenShiftDialog = true
                                                } else {
                                                    showCheckoutDialog = true
                                                }
                                            },
                                            enabled = !isBusy && cartItems.isNotEmpty(),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("pos_open_checkout_button")
                                        ) {
                                            Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (activeShift == null) "Abrir Caja" else "Cobrar")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isWide) {
                        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            catalogPane(Modifier.weight(1.35f).fillMaxHeight())
                            cartPane(Modifier.weight(1f).fillMaxHeight())
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            catalogPane(Modifier.weight(1.05f).fillMaxWidth())
                            cartPane(Modifier.weight(0.95f).fillMaxWidth())
                        }
                    }
                }
            }

            PosScreenTab.MESAS_KDS -> {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    PosTablesKdsTab(
                        tables = companyTables,
                        orders = companyOrders,
                        bcvRate = bcvRate,
                        canManageTables = canManageTables,
                        canCharge = canCharge,
                        onSelectTableForOrder = { tbl, activeOrd ->
                            selectedTable = tbl
                            editingOrder = activeOrd
                            orderChannel = PosOrderChannel.MESA
                            cartItems.clear()
                            if (activeOrd != null) {
                                cartItems.addAll(activeOrd.parsedItems())
                            }
                            selectedTab = PosScreenTab.CAJA
                        },
                        onMarkTablePorCobrar = posViewModel::markTablePorCobrar,
                        onSaveTable = { exId, code, name, zone, cap, notes ->
                            posViewModel.saveTable(exId, cid, code, name, zone, cap, notes)
                        },
                        onDeleteTable = posViewModel::deleteTable,
                        onAdvanceKdsItem = posViewModel::advanceKdsItemStatus,
                        onPrintPrecheckPdf = { ord ->
                            pdfRequest = ThermalPdfRequest(
                                title = "Precuenta ${ord.ticketCode}",
                                fileName = "Precuenta_${ord.ticketCode}.pdf",
                                bytes = PosThermalPdfGenerator.buildCustomerTicketPdf(activeCompany, ord, isPrecheck = true)
                            )
                        },
                        onPrintCommandPdf = { ord, st ->
                            pdfRequest = ThermalPdfRequest(
                                title = "Comanda ${ord.ticketCode}",
                                fileName = "Comanda_${ord.ticketCode}.pdf",
                                bytes = PosThermalPdfGenerator.buildKitchenCommandPdf(activeCompany, ord, st)
                            )
                        }
                    )
                }
            }

            PosScreenTab.TICKETS -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (companyOrders.isEmpty()) {
                        item {
                            ErpEmptyState(
                                icon = Icons.Rounded.Payments,
                                title = "Sin tickets registrados",
                                subtitle = "Los tickets cobrados, comandas abiertas y anulaciones aparecerán aquí."
                            )
                        }
                    } else {
                        items(companyOrders, key = { it.id }) { ord ->
                            val st = ord.statusEnum()
                            val (sBg, sFg) = when (st) {
                                PosOrderStatus.COBRADA -> kalpeColors.successContainer to kalpeColors.success
                                PosOrderStatus.ANULADA -> kalpeColors.dangerContainer to kalpeColors.danger
                                PosOrderStatus.EN_COCINA -> kalpeColors.warningContainer to kalpeColors.warning
                                PosOrderStatus.ABIERTA -> kalpeColors.navyContainer to kalpeColors.navy
                            }
                            ErpElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${ord.ticketCode} • ${ord.customerName}", fontWeight = FontWeight.Bold)
                                            Text(
                                                "${ord.channelEnum().label} ${if (ord.tableName.isNotBlank()) "(${ord.tableName}) " else ""}• ${ord.cashierName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        StatusPill(label = st.label, containerColor = sBg, contentColor = sFg)
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${formatUsd(ord.totalUsd)} (${formatBs(ord.totalUsd, ord.bcvRate)})",
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            OutlinedButton(
                                                onClick = {
                                                    pdfRequest = ThermalPdfRequest(
                                                        title = "Ticket ${ord.ticketCode} (${activeCompany.posThermalPaperWidthMm}mm)",
                                                        fileName = "Ticket_${ord.ticketCode}.pdf",
                                                        bytes = PosThermalPdfGenerator.buildCustomerTicketPdf(activeCompany, ord, isPrecheck = st != PosOrderStatus.COBRADA)
                                                    )
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Ticket")
                                            }
                                            if (canVoid && st == PosOrderStatus.COBRADA) {
                                                OutlinedButton(
                                                    onClick = { voidingOrder = ord },
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = kalpeColors.danger),
                                                    modifier = Modifier.heightIn(min = 48.dp).testTag("pos_void_btn_${ord.ticketCode}")
                                                ) { Text("Anular") }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            PosScreenTab.TURNO -> {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    PosShiftTabContent(
                        activeShift = activeShift,
                        shifts = companyShifts,
                        orders = companyOrders,
                        canOperateShift = canCharge,
                        onOpenShiftClick = { showOpenShiftDialog = true },
                        onCloseShiftClick = { closingShift = it },
                        onPrintCloseZPdf = { shift, summary ->
                            pdfRequest = ThermalPdfRequest(
                                title = "Cierre Z ${shift.shiftCode} (${activeCompany.posThermalPaperWidthMm}mm)",
                                fileName = "CierreZ_${shift.shiftCode}.pdf",
                                bytes = PosThermalPdfGenerator.buildShiftCloseZPdf(activeCompany, shift, summary)
                            )
                        }
                    )
                }
            }
        }
    }

    if (showQrScanner) {
        QrScannerDialog(
            title = "Escanear Código de Barras / SKU",
            subtitle = "Escanea el producto para agregarlo al carrito POS",
            onCodeScanned = { raw ->
                showQrScanner = false
                val clean = raw.trim().removePrefix("KALPE:SKU:").removePrefix("NEXUSERP:SKU:")
                val prod = companyProducts.firstOrNull { it.sku.equals(clean, ignoreCase = true) }
                if (prod != null) {
                    addProductToCart(prod)
                    onNotifyMessage("Agregado: ${prod.description}")
                } else {
                    searchQuery = clean
                    onNotifyMessage("No se encontró SKU exacto '$clean'; mostrando coincidencias.")
                }
            },
            onDismiss = { showQrScanner = false }
        )
    }

    if (editingCartIndex in cartItems.indices) {
        val current = cartItems[editingCartIndex]
        PosCartItemEditDialog(
            item = current,
            canEditUnitPrice = canVoid,
            showReturnablesOption = showReturnables,
            onDismiss = { editingCartIndex = -1 },
            onSave = { updated ->
                cartItems[editingCartIndex] = updated
                editingCartIndex = -1
            }
        )
    }

    if (showSplitDialog && cartItems.isNotEmpty()) {
        PosBillSplitDialog(
            items = cartItems.toList(),
            bcvRate = bcvRate,
            tipPercent = tipPercent,
            onDismiss = { showSplitDialog = false }
        )
    }

    if (showCheckoutDialog && activeShift != null) {
        PosCheckoutDialog(
            totals = totals,
            bcvRate = bcvRate,
            initialCustomerName = editingOrder?.customerName ?: selectedTable?.name ?: "Cliente Contado",
            initialCustomerRif = editingOrder?.customerRif.orEmpty(),
            clients = companyClients,
            isBusy = isBusy,
            onDismiss = { showCheckoutDialog = false },
            onConfirm = { payments, changeCurrency, creditClient, cName, cRif ->
                posViewModel.checkoutOrder(
                    company = activeCompany,
                    shift = activeShift,
                    existingOrder = editingOrder,
                    table = selectedTable,
                    orderChannel = if (selectedTable != null) PosOrderChannel.MESA else orderChannel,
                    customerName = cName,
                    customerRif = cRif,
                    creditClient = creditClient,
                    items = cartItems.toList(),
                    ticketDiscountPercent = ticketDiscountPercent,
                    tipPercent = tipPercent,
                    bcvRate = bcvRate,
                    payments = payments,
                    preferredChangeCurrency = changeCurrency,
                    productsById = productsById,
                    bomsByProductId = bomsByProductId,
                    allBatches = companyBatches,
                    returnableActive = showReturnables
                ) {
                    showCheckoutDialog = false
                    cartItems.clear()
                    editingOrder = null
                    selectedTable = null
                    tipPercent = 0.0
                    ticketDiscountPercent = 0.0
                }
            }
        )
    }

    if (showOpenShiftDialog) {
        PosOpenShiftDialog(
            bcvRate = bcvRate,
            isBusy = isBusy,
            onDismiss = { showOpenShiftDialog = false },
            onOpenShift = { reg, usd, bs, notes ->
                posViewModel.openShift(
                    companyId = cid,
                    registerName = reg,
                    bcvRate = bcvRate,
                    openingCashUsd = usd,
                    openingCashBs = bs,
                    notes = notes
                ) {
                    showOpenShiftDialog = false
                }
            }
        )
    }

    val targetClose = closingShift
    if (targetClose != null) {
        PosCloseShiftZDialog(
            shift = targetClose,
            shiftOrders = companyOrders.filter { it.shiftId == targetClose.id },
            isBusy = isBusy,
            onDismiss = { closingShift = null },
            onConfirmCloseZ = { declared, notes ->
                posViewModel.closeShiftZ(targetClose, declared, bcvRate, notes) {
                    closingShift = null
                }
            }
        )
    }

    val targetVoid = voidingOrder
    if (targetVoid != null) {
        PosVoidOrderDialog(
            order = targetVoid,
            isBusy = isBusy,
            onDismiss = { voidingOrder = null },
            onConfirmVoid = { reason ->
                posViewModel.voidPaidOrder(activeCompany, targetVoid, reason, productsById, bomsByProductId)
                voidingOrder = null
            }
        )
    }

    val activePdf = pdfRequest
    if (activePdf != null) {
        PdfPreviewDialog(
            documentTitle = activePdf.title,
            fileName = activePdf.fileName,
            pdfBytes = activePdf.bytes,
            onNotify = onNotifyMessage,
            onDismiss = { pdfRequest = null }
        )
    }
}
