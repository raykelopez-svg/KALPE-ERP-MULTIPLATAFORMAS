package com.kalpe.app.ui.screens.distribution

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PriceCheck
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.distribution.DispatchLoad
import com.kalpe.app.data.distribution.DispatchLoadItem
import com.kalpe.app.data.distribution.DispatchLoadStatus
import com.kalpe.app.data.distribution.DispatchLoadType
import com.kalpe.app.data.distribution.OrderMode
import com.kalpe.app.data.distribution.PriceList
import com.kalpe.app.data.distribution.PriceListItem
import com.kalpe.app.data.distribution.SalesChannel
import com.kalpe.app.data.distribution.SalesOrder
import com.kalpe.app.data.distribution.SalesOrderItem
import com.kalpe.app.data.distribution.SalesOrderStatus
import com.kalpe.app.data.industrial.Warehouse
import com.kalpe.app.data.model.ClientInvoice
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.CompanyFixedAsset
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.pdf.DistributionPdfGenerator
import com.kalpe.app.ui.theme.kalpeColors
import com.kalpe.app.ui.components.ErpElevatedCard
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.InteractiveRouteWebMap
import com.kalpe.app.ui.components.KpiCard
import com.kalpe.app.ui.components.MapRoutePin
import com.kalpe.app.ui.components.PdfPreviewDialog
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.ui.theme.kalpeColors
import java.util.Locale

private enum class DsdTab(val label: String) {
    PRICE_LISTS("Listas Precios"),
    PRESALES("Preventa / Pedidos"),
    LOADS("Carga Camión"),
    SETTLEMENT("Liquidación Ruta")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DistributionDsdScreen(
    company: Company?,
    clients: List<ClientSite>,
    products: List<Product>,
    warehouses: List<Warehouse>,
    vehicles: List<CompanyFixedAsset>,
    clientInvoices: List<ClientInvoice>,
    priceLists: List<PriceList>,
    salesOrders: List<SalesOrder>,
    dispatchLoads: List<DispatchLoad>,
    activeRoleCode: String,
    isBusy: Boolean,
    isSharedWorkspaceActive: Boolean,
    onSavePriceList: (existingId: String?, name: String, channel: SalesChannel, currency: String, items: List<PriceListItem>, active: Boolean) -> Unit,
    onCreateSalesOrder: (client: ClientSite, priceListId: String, mode: OrderMode, items: List<SalesOrderItem>, paymentType: String, deliveryDate: String, notes: String, creditOverride: Boolean) -> Unit,
    onUpdateOrderStatus: (orderId: String, status: SalesOrderStatus) -> Unit,
    onCreateDispatchLoad: (warehouse: Warehouse, loadType: DispatchLoadType, driverName: String, sellerName: String, vehiclePlate: String, vehicleName: String, maxCapKg: Double, selectedOrders: List<SalesOrder>, lines: List<DispatchLoadItem>, notes: String) -> Unit,
    onMarkLoadPendingSettlement: (DispatchLoad) -> Unit,
    onSettleDispatchLoad: (load: DispatchLoad, settledItems: List<DispatchLoadItem>, linkedOrders: List<SalesOrder>, cashUsd: Double, transferUsd: Double, posUsd: Double, creditUsd: Double, retClient: ClientSite?, retSku: String, retName: String, retDeliv: Int, retColl: Int, retDeposit: Double, notes: String) -> Unit,
    onNotifyMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val cid = company?.id.orEmpty()
    val compPriceLists = remember(priceLists, cid) { priceLists.filter { it.companyId == cid } }
    val compOrders = remember(salesOrders, cid) { salesOrders.filter { it.companyId == cid } }
    val compLoads = remember(dispatchLoads, cid) { dispatchLoads.filter { it.companyId == cid } }
    val compClients = remember(clients, cid) { clients.filter { it.companyId == cid } }
    val compProducts = remember(products, cid) { products.filter { it.companyId == cid } }
    val productsById = remember(compProducts) { compProducts.associateBy { it.id } }
    val clientsById = remember(compClients) { compClients.associateBy { it.id } }
    val compWarehouses = remember(warehouses, cid) { warehouses.filter { it.companyId == cid } }

    var activeTab by remember { mutableStateOf(DsdTab.PRESALES) }
    var editingPriceList by remember { mutableStateOf<PriceList?>(null) }
    var showNewPriceListDialog by remember { mutableStateOf(false) }
    var showNewOrderDialog by remember { mutableStateOf(false) }
    var showNewLoadDialog by remember { mutableStateOf(false) }
    var settlingLoad by remember { mutableStateOf<DispatchLoad?>(null) }
    var previewPickingLoad by remember { mutableStateOf<DispatchLoad?>(null) }
    var previewSettlementLoad by remember { mutableStateOf<DispatchLoad?>(null) }

    val confirmedPendingOrders = remember(compOrders) {
        compOrders.filter { it.statusEnum() == SalesOrderStatus.CONFIRMADO }
    }
    val openLoadsCount = compLoads.count {
        it.statusEnum() == DispatchLoadStatus.EN_RUTA || it.statusEnum() == DispatchLoadStatus.PENDIENTE_LIQUIDACION
    }

    val routeMapPins = remember(company, compClients, confirmedPendingOrders, compLoads) {
        val pins = mutableListOf<MapRoutePin>()
        if (company != null && (company.latitude != 0.0 || company.longitude != 0.0)) {
            pins += MapRoutePin(company.shortName.ifBlank { company.name }, company.latitude, company.longitude, "ORIGIN", 0)
        }
        val activeClientIds = (confirmedPendingOrders.map { it.clientId } +
            compOrders.filter { it.statusEnum() == SalesOrderStatus.EN_RUTA }.map { it.clientId }).distinct()
        activeClientIds.forEachIndexed { idx, clientId ->
            val cli = clientsById[clientId]
            if (cli != null && (cli.latitude != 0.0 || cli.longitude != 0.0)) {
                pins += MapRoutePin(cli.name, cli.latitude, cli.longitude, "STOP", idx + 1)
            }
        }
        pins
    }

    Scaffold(
        floatingActionButton = {
            if (isSharedWorkspaceActive) {
                FloatingActionButton(
                    onClick = {
                        when (activeTab) {
                            DsdTab.PRICE_LISTS -> showNewPriceListDialog = true
                            DsdTab.PRESALES -> showNewOrderDialog = true
                            DsdTab.LOADS -> showNewLoadDialog = true
                            DsdTab.SETTLEMENT -> {
                                val nextToSettle = compLoads.firstOrNull { !it.isLocked() }
                                if (nextToSettle != null) settlingLoad = nextToSettle
                                else onNotifyMessage("No hay cargas abiertas por liquidar.")
                            }
                        }
                    },
                    modifier = Modifier.testTag("dsd_primary_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Nueva operación DSD")
                }
            }
        }
    ) { innerPad ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPad)) {
            ScrollableTabRow(selectedTabIndex = activeTab.ordinal, edgePadding = 12.dp) {
                DsdTab.entries.forEach { tab ->
                    Tab(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        text = { Text(tab.label, maxLines = 1) },
                        modifier = Modifier.testTag("dsd_tab_${tab.name.lowercase()}")
                    )
                }
            }

            if (!isSharedWorkspaceActive) {
                ErpEmptyState(
                    icon = Icons.Rounded.LocalShipping,
                    title = "Espacio Corporativo requerido",
                    subtitle = "Abre un Espacio Corporativo para operar rutas DSD, preventas y liquidaciones."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            KpiCard(
                                title = "Listas Activas",
                                value = "${compPriceLists.count { it.active }}",
                                subtitle = "Canales comerciales",
                                icon = Icons.Rounded.PriceCheck,
                                accentColor = kalpeColors.navy,
                                modifier = Modifier.weight(1f)
                            )
                            KpiCard(
                                title = "Preventas por Cargar",
                                value = "${confirmedPendingOrders.size}",
                                subtitle = formatUsd(confirmedPendingOrders.sumOf { it.totalUsd }),
                                icon = Icons.Rounded.ReceiptLong,
                                accentColor = kalpeColors.slate,
                                modifier = Modifier.weight(1f)
                            )
                            KpiCard(
                                title = "Cargas en Ruta",
                                value = "$openLoadsCount",
                                subtitle = "Pend. liquidación",
                                icon = Icons.Rounded.LocalShipping,
                                accentColor = kalpeColors.warning,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    when (activeTab) {
                        DsdTab.PRICE_LISTS -> {
                            item {
                                Button(
                                    onClick = { showNewPriceListDialog = true },
                                    modifier = Modifier.fillMaxWidth().testTag("dsd_new_pricelist_btn")
                                ) {
                                    Icon(Icons.Rounded.PriceCheck, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Crear Lista de Precios / Escala")
                                }
                            }
                            if (compPriceLists.isEmpty()) {
                                item {
                                    ErpEmptyState(
                                        icon = Icons.Rounded.PriceCheck,
                                        title = "Sin listas de precios",
                                        subtitle = "Crea tarifas Mayorista, Detal, Supermercado o Institucional con escalas 12+1."
                                    )
                                }
                            } else {
                                items(compPriceLists, key = { it.id }) { pl ->
                                    ErpElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(pl.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                    Text("${pl.channelEnum().label} • ${pl.currency} • ${pl.parsedItems().size} SKU(s)", style = MaterialTheme.typography.bodySmall)
                                                }
                                                StatusPill(
                                                    label = if (pl.active) "Activa" else "Inactiva",
                                                    containerColor = if (pl.active) kalpeColors.successContainer else MaterialTheme.colorScheme.surfaceVariant,
                                                    contentColor = if (pl.active) kalpeColors.success else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            OutlinedButton(onClick = { editingPriceList = pl }) {
                                                Text("Editar Precios y Bonificaciones")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        DsdTab.PRESALES -> {
                            if (routeMapPins.isNotEmpty()) {
                                item {
                                    ErpElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Rounded.Route, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                Spacer(Modifier.width(6.dp))
                                                Text("Mapa de Paradas DSD (${routeMapPins.size} puntos)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                            }
                                            InteractiveRouteWebMap(
                                                pins = routeMapPins,
                                                modifier = Modifier.fillMaxWidth(),
                                                height = 200.dp
                                            )
                                        }
                                    }
                                }
                            }
                            if (compOrders.isEmpty()) {
                                item {
                                    ErpEmptyState(
                                        icon = Icons.Rounded.ReceiptLong,
                                        title = "Sin preventas registradas",
                                        subtitle = "Crea pedidos con control de crédito y precios por canal comercial."
                                    )
                                }
                            } else {
                                items(compOrders, key = { it.id }) { ord ->
                                    ErpElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("${ord.orderCode} • ${ord.clientName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                    Text("${ord.modeEnum().label} • ${ord.paymentType} • Zona: ${ord.routeZone.ifBlank { "General" }}", style = MaterialTheme.typography.bodySmall)
                                                }
                                                StatusPill(
                                                    label = ord.statusEnum().label,
                                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                            Text("Total: ${formatUsd(ord.totalUsd)} • Ítems: ${ord.parsedItems().size}" + if (ord.creditOverrideApproved) " • Autorizado por Gerencia" else "", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                            if (ord.statusEnum() == SalesOrderStatus.CONFIRMADO) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    FilledTonalButton(onClick = { showNewLoadDialog = true }) {
                                                        Text("Consolidar en Camión")
                                                    }
                                                    OutlinedButton(onClick = { onUpdateOrderStatus(ord.id, SalesOrderStatus.CANCELADO) }) {
                                                        Text("Cancelar")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        DsdTab.LOADS -> {
                            item {
                                Button(
                                    onClick = { showNewLoadDialog = true },
                                    enabled = !isBusy,
                                    modifier = Modifier.fillMaxWidth().testTag("dsd_new_load_btn")
                                ) {
                                    Icon(Icons.Rounded.LocalShipping, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Consolidar Nueva Carga de Camión")
                                }
                            }
                            if (compLoads.isEmpty()) {
                                item {
                                    ErpEmptyState(
                                        icon = Icons.Rounded.LocalShipping,
                                        title = "Sin cargas despachadas",
                                        subtitle = "Consolida pedidos confirmados y asigna el camión con picking FEFO y control de peso en kg."
                                    )
                                }
                            } else {
                                items(compLoads, key = { it.id }) { load ->
                                    ErpElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("${load.loadCode} • ${load.vehicleName} (${load.vehiclePlate})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                    Text("Chofer: ${load.driverName} • Peso: ${String.format(Locale.US, "%.1f", load.totalLoadedKg)} / ${String.format(Locale.US, "%.0f", load.maxCapacityKg)} kg", style = MaterialTheme.typography.bodySmall)
                                                }
                                                StatusPill(
                                                    label = load.statusEnum().label,
                                                    containerColor = if (load.isLocked()) kalpeColors.successContainer else MaterialTheme.colorScheme.tertiaryContainer,
                                                    contentColor = if (load.isLocked()) kalpeColors.success else MaterialTheme.colorScheme.onTertiaryContainer
                                                )
                                            }
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                OutlinedButton(onClick = { previewPickingLoad = load }) {
                                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Picking Carga PDF")
                                                }
                                                if (load.statusEnum() == DispatchLoadStatus.EN_RUTA) {
                                                    FilledTonalButton(onClick = { onMarkLoadPendingSettlement(load) }) {
                                                        Text("Pasar a Liquidación")
                                                    }
                                                }
                                                if (!load.isLocked()) {
                                                    Button(onClick = { settlingLoad = load }) {
                                                        Text("Liquidar Ahora")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        DsdTab.SETTLEMENT -> {
                            if (compLoads.isEmpty()) {
                                item {
                                    ErpEmptyState(
                                        icon = Icons.Rounded.ReceiptLong,
                                        title = "Sin rutas para liquidar",
                                        subtitle = "Despacha una carga en camión para conciliar retornos buenos, averías y cuadre de caja."
                                    )
                                }
                            } else {
                                items(compLoads, key = { it.id }) { load ->
                                    ErpElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("${load.loadCode} — ${load.driverName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                    Text(
                                                        if (load.isLocked()) {
                                                            "Liquidada el ${load.settlementDate} • Efectivo: ${formatUsd(load.cashCollectedUsd)} • Crédito: ${formatUsd(load.creditAssignedUsd)} • Dif: ${formatUsd(load.differenceUsd)}"
                                                        } else {
                                                            "${load.parsedItems().size} SKU(s) en ruta • Pendiente conciliación de retorno y caja"
                                                        },
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                }
                                                if (load.isLocked()) {
                                                    Icon(Icons.Rounded.Lock, contentDescription = "Carga cerrada e inmutable", tint = kalpeColors.success)
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                if (!load.isLocked()) {
                                                    Button(onClick = { settlingLoad = load }, enabled = !isBusy) {
                                                        Text("Conciliar y Liquidar")
                                                    }
                                                }
                                                OutlinedButton(onClick = { previewSettlementLoad = load }) {
                                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Acta Liquidación PDF")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewPriceListDialog || editingPriceList != null) {
        PriceListDialog(
            initial = editingPriceList,
            products = compProducts,
            onDismiss = {
                showNewPriceListDialog = false
                editingPriceList = null
            },
            onSave = { name, channel, currency, items, active ->
                onSavePriceList(editingPriceList?.id, name, channel, currency, items, active)
                showNewPriceListDialog = false
                editingPriceList = null
            }
        )
    }

    if (showNewOrderDialog) {
        CreateSalesOrderDialog(
            clients = compClients,
            products = compProducts,
            priceLists = compPriceLists,
            clientInvoices = clientInvoices.filter { it.companyId == cid },
            activeRoleCode = activeRoleCode,
            onDismiss = { showNewOrderDialog = false },
            onCreate = { client, plId, mode, items, payType, date, notes, override ->
                onCreateSalesOrder(client, plId, mode, items, payType, date, notes, override)
                showNewOrderDialog = false
            }
        )
    }

    if (showNewLoadDialog) {
        CreateDispatchLoadDialog(
            warehouses = compWarehouses,
            vehicles = vehicles.filter { it.companyId == cid },
            pendingOrders = confirmedPendingOrders,
            productsById = productsById,
            onDismiss = { showNewLoadDialog = false },
            onDispatch = { wh, type, drv, sel, plate, vehName, maxKg, ords, lines, notes ->
                onCreateDispatchLoad(wh, type, drv, sel, plate, vehName, maxKg, ords, lines, notes)
                showNewLoadDialog = false
            }
        )
    }

    val activeSettle = settlingLoad
    if (activeSettle != null) {
        val linked = compOrders.filter { it.id in activeSettle.salesOrderIds || it.dispatchLoadId == activeSettle.id }
        SettleDispatchLoadDialog(
            load = activeSettle,
            linkedOrders = linked,
            clients = compClients,
            onDismiss = { settlingLoad = null },
            onSettle = { items, cash, transf, pos, cred, rCli, rSku, rName, rDel, rCol, rDep, notes ->
                onSettleDispatchLoad(activeSettle, items, linked, cash, transf, pos, cred, rCli, rSku, rName, rDel, rCol, rDep, notes)
                settlingLoad = null
            }
        )
    }

    val pickPdfLoad = previewPickingLoad
    if (pickPdfLoad != null && company != null) {
        val linked = compOrders.filter { it.id in pickPdfLoad.salesOrderIds || it.dispatchLoadId == pickPdfLoad.id }
        PdfPreviewDialog(
            documentTitle = "Picking Carga ${pickPdfLoad.loadCode}",
            fileName = "PICKING_${pickPdfLoad.loadCode}.pdf",
            buildPdf = { DistributionPdfGenerator.buildConsolidatedLoadPickingPdf(company, pickPdfLoad, linked, context) },
            onNotify = onNotifyMessage,
            onDismiss = { previewPickingLoad = null }
        )
    }

    val settlePdfLoad = previewSettlementLoad
    if (settlePdfLoad != null && company != null) {
        val linked = compOrders.filter { it.id in settlePdfLoad.salesOrderIds || it.dispatchLoadId == settlePdfLoad.id }
        PdfPreviewDialog(
            documentTitle = "Acta Liquidación ${settlePdfLoad.loadCode}",
            fileName = "LIQUIDACION_${settlePdfLoad.loadCode}.pdf",
            buildPdf = { DistributionPdfGenerator.buildDsdSettlementActaPdf(company, settlePdfLoad, linked, context) },
            onNotify = onNotifyMessage,
            onDismiss = { previewSettlementLoad = null }
        )
    }
}
