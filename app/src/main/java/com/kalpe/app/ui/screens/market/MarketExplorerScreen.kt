package com.kalpe.app.ui.screens.market

import com.kalpe.app.ui.components.spotlightTarget

import com.kalpe.app.ui.theme.kalpeColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddBusiness
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalpe.app.data.market.DEFAULT_MARKET_CATEGORIES
import com.kalpe.app.data.market.MarketAvailability
import com.kalpe.app.data.market.MarketConnection
import com.kalpe.app.data.market.MarketItemType
import com.kalpe.app.data.market.MarketListing
import com.kalpe.app.data.market.MarketLogisticsMode
import com.kalpe.app.data.market.MarketOrder
import com.kalpe.app.data.market.MarketPriceMode
import com.kalpe.app.data.market.MarketRfq
import com.kalpe.app.data.market.MarketVendor
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.util.GeoDistanceHelper
import com.kalpe.app.data.util.GeoPoint
import com.kalpe.app.ui.components.ErpElevatedCard
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.StatusPill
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
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import com.kalpe.app.ui.theme.NavyPrimaryDark
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot
import com.kalpe.app.viewmodel.MarketExplorerSort
import com.kalpe.app.viewmodel.MarketViewModel
import java.util.Locale

private enum class MarketBuyerHubTab(val label: String) {
    EXPLORE("Explorar"),
    RFQS("Licitaciones"),
    ORDERS("Órdenes B2B"),
    VIP("Conexiones VIP")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MarketExplorerScreen(
    snapshot: ErpWorkspaceSnapshot,
    buyerWorkspaceId: String,
    isPersonalWorkspace: Boolean,
    actorName: String = "Usuario",
    actorRoleCode: String = "GERENCIA",
    marketViewModel: MarketViewModel,
    onOpenVendorPortal: () -> Unit,
    onNotify: (String) -> Unit
) {
    val explorerState by marketViewModel.explorerState.collectAsStateWithLifecycle()
    val buyerConnections by marketViewModel.buyerConnections.collectAsStateWithLifecycle()
    val buyerRfqs by marketViewModel.buyerRfqs.collectAsStateWithLifecycle()
    val buyerOrders by marketViewModel.buyerOrders.collectAsStateWithLifecycle()
    val myVendors by marketViewModel.myVendors.collectAsStateWithLifecycle()
    val isBusy by marketViewModel.isBusy.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        marketViewModel.ensureExplorerLoaded()
    }

    var activeTab by remember { mutableStateOf(MarketBuyerHubTab.EXPLORE) }
    var showCreateRfqDialog by remember { mutableStateOf(false) }
    var comparingRfq by remember { mutableStateOf<MarketRfq?>(null) }
    var confirmingOrder by remember { mutableStateOf<MarketOrder?>(null) }
    var cancellingOrder by remember { mutableStateOf<MarketOrder?>(null) }
    var cancelOrderReason by remember { mutableStateOf("") }

    val activeCompany = snapshot.activeCompany
    val buyerOrigin = remember(activeCompany?.latitude, activeCompany?.longitude, activeCompany?.mapsUrl, activeCompany?.fiscalAddress) {
        if (activeCompany != null) {
            GeoDistanceHelper.resolveCoordinates(
                explicitLat = activeCompany.latitude,
                explicitLng = activeCompany.longitude,
                mapsUrl = activeCompany.mapsUrl,
                address = activeCompany.fiscalAddress,
                name = activeCompany.shortName
            )
        } else {
            GeoPoint(0.0, 0.0)
        }
    }

    val connectionsByVendorId = remember(buyerConnections) {
        buyerConnections.associateBy { it.vendorId }
    }

    var connectTargetVendor by remember { mutableStateOf<MarketVendor?>(null) }
    var connectInitialListingId by remember { mutableStateOf<String?>(null) }

    val distanceByVendorId = remember(explorerState.vendorsById, buyerOrigin) {
        explorerState.vendorsById.mapValues { (_, vendor) ->
            val vPt = GeoDistanceHelper.resolveCoordinates(
                explicitLat = vendor.latitude,
                explicitLng = vendor.longitude,
                mapsUrl = vendor.mapsUrl,
                address = vendor.address,
                name = vendor.companyName
            )
            val route = GeoDistanceHelper.calculateRoute(buyerOrigin, vPt)
            if (route.hasDistanceEstimate()) route.distanceKm else null
        }
    }

    val displayedItems = remember(
        explorerState.items,
        explorerState.vendorsById,
        explorerState.onlyFreeDelivery,
        explorerState.sortMode,
        distanceByVendorId
    ) {
        val deliveryFiltered = if (explorerState.onlyFreeDelivery) {
            explorerState.items.filter { item ->
                explorerState.vendorsById[item.vendorId]?.logisticsEnum() == MarketLogisticsMode.DELIVERY_GRATIS
            }
        } else {
            explorerState.items
        }
        when (explorerState.sortMode) {
            MarketExplorerSort.RELEVANCE -> deliveryFiltered
            MarketExplorerSort.LOWEST_PRICE -> deliveryFiltered.sortedWith(
                compareBy<MarketListing> { it.priceModeEnum() != MarketPriceMode.PRECIO_FIJO }
                    .thenBy { if (it.publicPriceUsd > 0.0) it.publicPriceUsd else Double.MAX_VALUE }
            )
            MarketExplorerSort.NEAREST_KM -> deliveryFiltered.sortedBy { item ->
                distanceByVendorId[item.vendorId] ?: Double.MAX_VALUE
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("market_explorer_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "market_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFF0E141D), NavyPrimaryDark, Color(0xFF1F344D))
                        ),
                        shape = RoundedCornerShape(18.dp)
                    )
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Kálpe Market B2B",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Red federada de proveedores, precios verificados y sincronización directa con tu ERP.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCBD5E1)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.14f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Storefront,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(24.dp)
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill(
                            label = "${buyerConnections.size} proveedor(es) conectado(s)",
                            containerColor = Color.White.copy(alpha = 0.16f),
                            contentColor = Color.White
                        )
                        FilledTonalButton(
                            onClick = onOpenVendorPortal,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .testTag("explorer_open_vendor_portal_button")
                                .spotlightTarget("explorer_open_vendor_portal_button")
                        ) {
                            Icon(Icons.Rounded.Storefront, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (myVendors.isNotEmpty()) "Mi Portal Proveedor" else "Vender en Market")
                        }
                    }
                }
            }
        }

        item(key = "market_hub_tabs") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.spotlightTarget("market_tabs_bar")
            ) {
                items(MarketBuyerHubTab.entries) { tab ->
                    val badgeCount = when (tab) {
                        MarketBuyerHubTab.EXPLORE -> null
                        MarketBuyerHubTab.RFQS -> buyerRfqs.size
                        MarketBuyerHubTab.ORDERS -> buyerOrders.size
                        MarketBuyerHubTab.VIP -> buyerConnections.size
                    }
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = {
                            Text(if (badgeCount != null) "${tab.label} ($badgeCount)" else tab.label)
                        },
                        modifier = Modifier.testTag("market_buyer_tab_${tab.name.lowercase()}")
                    )
                }
            }
        }

        when (activeTab) {
            MarketBuyerHubTab.EXPLORE -> {
        item(key = "market_search_and_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = explorerState.query,
                        onValueChange = marketViewModel::updateExplorerQuery,
                        placeholder = { Text("Buscar insumo, SKU, servicio o proveedor...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { marketViewModel.searchExplorer(reset = true) }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("market_explorer_search_input")
                            .spotlightTarget("market_explorer_search_input")
                    )
                    Button(
                        onClick = { marketViewModel.searchExplorer(reset = true) },
                        enabled = !explorerState.isLoading,
                        modifier = Modifier.testTag("market_explorer_search_button")
                    ) {
                        Text("Buscar")
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = explorerState.selectedItemType == null,
                            onClick = { marketViewModel.setExplorerFilters(itemType = null) },
                            label = { Text("Todos") }
                        )
                    }
                    items(MarketItemType.entries) { t ->
                        FilterChip(
                            selected = explorerState.selectedItemType == t,
                            onClick = {
                                marketViewModel.setExplorerFilters(
                                    itemType = if (explorerState.selectedItemType == t) null else t
                                )
                            },
                            label = { Text(t.label) }
                        )
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = explorerState.selectedCategory == null,
                            onClick = { marketViewModel.setExplorerFilters(category = null) },
                            label = { Text("Todas Categorías") }
                        )
                    }
                    items(DEFAULT_MARKET_CATEGORIES) { cat ->
                        FilterChip(
                            selected = explorerState.selectedCategory == cat,
                            onClick = {
                                marketViewModel.setExplorerFilters(
                                    category = if (explorerState.selectedCategory == cat) null else cat
                                )
                            },
                            label = { Text(cat) }
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = explorerState.onlyFixedPrice,
                        onClick = { marketViewModel.setExplorerFilters(onlyFixedPrice = !explorerState.onlyFixedPrice) },
                        label = { Text("Con Precio Fijo") }
                    )
                    FilterChip(
                        selected = explorerState.onlyFreeDelivery,
                        onClick = {
                            marketViewModel.setExplorerFilters(
                                onlyFreeDelivery = !explorerState.onlyFreeDelivery,
                                triggerReload = false
                            )
                        },
                        label = { Text("Delivery Gratis") }
                    )
                    FilterChip(
                        selected = explorerState.onlyVerified,
                        onClick = { marketViewModel.setExplorerFilters(onlyVerified = !explorerState.onlyVerified) },
                        label = { Text("Verificados") }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(MarketExplorerSort.entries) { sort ->
                            FilterChip(
                                selected = explorerState.sortMode == sort,
                                onClick = { marketViewModel.setExplorerFilters(sortMode = sort, triggerReload = false) },
                                label = { Text(sort.label) }
                            )
                        }
                    }
                    IconButton(
                        onClick = { marketViewModel.searchExplorer(reset = true) },
                        enabled = !explorerState.isLoading
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar catálogo")
                    }
                }
            }
        }

        if (explorerState.errorMessage != null) {
            item(key = "market_error") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = kalpeColors.dangerContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = explorerState.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = kalpeColors.danger,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        if (explorerState.isLoading) {
            item(key = "market_loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator()
                        Text("Consultando proveedores en Kálpe Market...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        } else if (displayedItems.isEmpty()) {
            item(key = "market_empty") {
                ErpEmptyState(
                    icon = Icons.Rounded.Storefront,
                    title = "Sin publicaciones que coincidan",
                    subtitle = "Prueba limpiando filtros o abre tu Portal de Proveedor para publicar tu primer catálogo B2B."
                )
            }
        } else {
            items(displayedItems, key = { it.id }) { listing ->
                val vendor = explorerState.vendorsById[listing.vendorId]
                val conn = connectionsByVendorId[listing.vendorId]
                val distanceKm = distanceByVendorId[listing.vendorId]
                MarketExplorerListingCard(
                    listing = listing,
                    vendor = vendor,
                    connection = conn,
                    distanceKm = distanceKm,
                    isBusy = isBusy,
                    onConnectOrSync = {
                        val resolvedVendor = vendor ?: MarketVendor(
                            id = listing.vendorId,
                            ownerUid = listing.ownerUid,
                            companyName = listing.vendorName.ifBlank { "Proveedor B2B" }
                        )
                        connectTargetVendor = resolvedVendor
                        connectInitialListingId = listing.id
                    }
                )
            }

            if (explorerState.hasMore) {
                item(key = "market_load_more") {
                    OutlinedButton(
                        onClick = { marketViewModel.searchExplorer(reset = false) },
                        enabled = !explorerState.isLoadingMore,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("market_load_more_button")
                    ) {
                        if (explorerState.isLoadingMore) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Cargar más resultados (30 por página)")
                    }
                }
            }
        }
            }

            MarketBuyerHubTab.RFQS -> {
                buyerRfqsSection(
                    rfqs = buyerRfqs,
                    isBusy = isBusy,
                    onCreateNewRfq = { showCreateRfqDialog = true },
                    onCompareQuotes = { comparingRfq = it },
                    onCancelRfq = { rfq ->
                        marketViewModel.cancelMarketRfq(rfq.id) { msg -> onNotify(msg) }
                    }
                )
            }

            MarketBuyerHubTab.ORDERS -> {
                buyerOrdersSection(
                    orders = buyerOrders,
                    isBusy = isBusy,
                    onConfirmDeliveryClick = { confirmingOrder = it },
                    onCreateCxPClick = { order ->
                        val company = snapshot.activeCompany
                        if (company != null) {
                            marketViewModel.buyerCreateCxPInvoiceFromOrder(
                                buyerWorkspaceId = buyerWorkspaceId,
                                isPersonalWorkspace = isPersonalWorkspace,
                                company = company,
                                order = order,
                                existingSuppliers = snapshot.suppliers,
                                bcvRate = snapshot.settings.bcvRate,
                                onComplete = onNotify
                            )
                        } else {
                            onNotify("Selecciona una empresa activa para registrar la factura en Cuentas por Pagar.")
                        }
                    },
                    onCancelOrderClick = {
                        cancelOrderReason = ""
                        cancellingOrder = it
                    }
                )
            }

            MarketBuyerHubTab.VIP -> {
                buyerVipConnectionsSection(
                    connections = buyerConnections,
                    snapshot = snapshot,
                    isBusy = isBusy,
                    onRequestVip = { conn ->
                        marketViewModel.requestVipForConnection(conn.id, onComplete = onNotify)
                    },
                    onSyncPrices = { conn ->
                        val sup = snapshot.suppliers.firstOrNull {
                            it.id == conn.localSupplierId || it.name.equals(conn.vendorName, ignoreCase = true)
                        }
                        if (sup != null) {
                            marketViewModel.syncConnectionPricesToErp(
                                buyerWorkspaceId = buyerWorkspaceId,
                                isPersonalWorkspace = isPersonalWorkspace,
                                connection = conn,
                                localSupplier = sup,
                                onComplete = onNotify
                            )
                        }
                    }
                )
            }
        }
    }

    if (showCreateRfqDialog) {
        CreateMarketRfqDialog(
            draft = MarketRfqDraftRequest(sourceModule = "COMPRAS"),
            buyerConnections = buyerConnections,
            defaultDeliveryZone = snapshot.activeCompany?.fiscalAddress.orEmpty(),
            isBusy = isBusy,
            onDismiss = { showCreateRfqDialog = false },
            onSubmit = { title, category, zone, reqDate, notes, items, invited, openMarket ->
                marketViewModel.createMarketRfq(
                    buyerWorkspaceId = buyerWorkspaceId,
                    buyerName = snapshot.activeCompany?.name ?: "Mi Empresa",
                    sourceModule = "COMPRAS",
                    title = title,
                    category = category,
                    deliveryZone = zone,
                    requiredDate = reqDate,
                    notes = notes,
                    items = items,
                    invitedConnections = invited,
                    isOpenMarket = openMarket,
                    onComplete = { msg ->
                        showCreateRfqDialog = false
                        onNotify(msg)
                    }
                )
            }
        )
    }

    comparingRfq?.let { rfq ->
        RfqComparisonMatrixDialog(
            rfq = rfq,
            marketViewModel = marketViewModel,
            isBusy = isBusy,
            onDismiss = { comparingRfq = null },
            onAwardQuote = { winner, allQuotes, sendDirectOrder ->
                marketViewModel.awardMarketRfq(
                    buyerWorkspaceId = buyerWorkspaceId,
                    isPersonalWorkspace = isPersonalWorkspace,
                    company = snapshot.activeCompany,
                    requesterName = actorName.ifBlank { "Compras" },
                    rfq = rfq,
                    winningQuote = winner,
                    allQuotes = allQuotes,
                    sendDirectMarketOrder = sendDirectOrder,
                    onComplete = { msg ->
                        comparingRfq = null
                        if (sendDirectOrder) activeTab = MarketBuyerHubTab.ORDERS
                        onNotify(msg)
                    }
                )
            }
        )
    }

    confirmingOrder?.let { order ->
        BuyerConfirmDeliveryDialog(
            order = order,
            isBusy = isBusy,
            onDismiss = { confirmingOrder = null },
            onConfirm = { deliveredOnTime, postToInventory, postToCxP ->
                marketViewModel.buyerConfirmOrderDelivery(
                    buyerWorkspaceId = buyerWorkspaceId,
                    isPersonalWorkspace = isPersonalWorkspace,
                    company = snapshot.activeCompany,
                    actorName = actorName.ifBlank { "Almacén" },
                    actorRoleCode = actorRoleCode.ifBlank { "GERENCIA" },
                    order = order,
                    deliveredOnTime = deliveredOnTime,
                    existingProducts = snapshot.products,
                    existingSuppliers = snapshot.suppliers,
                    bcvRate = snapshot.settings.bcvRate,
                    postToInventory = postToInventory,
                    postToCxP = postToCxP,
                    onComplete = { msg ->
                        confirmingOrder = null
                        onNotify(msg)
                    }
                )
            }
        )
    }

    cancellingOrder?.let { order ->
        AlertDialog(
            onDismissRequest = { cancellingOrder = null },
            title = { Text("Cancelar Orden ${order.orderCode}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "¿Deseas cancelar la orden enviada a '${order.vendorName}'?",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = cancelOrderReason,
                        onValueChange = { cancelOrderReason = it },
                        label = { Text("Motivo (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        marketViewModel.buyerCancelOrder(order.id, cancelOrderReason) { msg ->
                            cancellingOrder = null
                            onNotify(msg)
                        }
                    },
                    enabled = !isBusy
                ) {
                    Text("Cancelar Orden")
                }
            },
            dismissButton = {
                TextButton(onClick = { cancellingOrder = null }) { Text("Volver") }
            }
        )
    }

    connectTargetVendor?.let { vendor ->
        ConnectVendorImportDialog(
            vendor = vendor,
            initialListingId = connectInitialListingId,
            existingConnection = connectionsByVendorId[vendor.id],
            marketViewModel = marketViewModel,
            isBusy = isBusy,
            onDismiss = {
                connectTargetVendor = null
                connectInitialListingId = null
            },
            onConfirmImport = { selectedListings ->
                marketViewModel.connectVendorAndImportToErp(
                    buyerWorkspaceId = buyerWorkspaceId,
                    isPersonalWorkspace = isPersonalWorkspace,
                    buyerName = snapshot.activeCompany?.name ?: "Mi Empresa",
                    vendor = vendor,
                    selectedListings = selectedListings,
                    existingSuppliers = snapshot.suppliers,
                    onComplete = { msg ->
                        connectTargetVendor = null
                        connectInitialListingId = null
                        onNotify(msg)
                    }
                )
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MarketExplorerListingCard(
    listing: MarketListing,
    vendor: MarketVendor?,
    connection: MarketConnection?,
    distanceKm: Double?,
    isBusy: Boolean,
    onConnectOrSync: () -> Unit
) {
    val stale = listing.isPriceStale15Days()
    val (effectivePrice, isVip) = listing.effectivePriceFor(connection)
    val avail = listing.availabilityEnum()
    val isConnected = connection != null

    ErpElevatedCard(
        accentBorderColor = if (isConnected) EmeraldSuccess.copy(alpha = 0.45f) else NavyPrimary.copy(alpha = 0.25f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("market_listing_card_${listing.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = listing.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${listing.sku} • ${listing.category} • ${listing.itemTypeEnum().label}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (listing.priceModeEnum() == MarketPriceMode.PRECIO_FIJO) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formatUsd(effectivePrice),
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isVip) kalpeColors.success else kalpeColors.navy
                        )
                        Text(
                            text = "/ ${listing.uom} " + if (listing.includesIva) "(Inc. IVA)" else "(+ IVA)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    StatusPill("Solo Cotizar", CyanContainer, CyanSecondary)
                }
            }

            if (listing.description.isNotBlank()) {
                Text(
                    text = listing.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = vendor?.companyName ?: listing.vendorName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (vendor?.isVerified() == true || listing.vendorVerified) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = "Proveedor Verificado",
                            tint = kalpeColors.success,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                if (distanceKm != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = kalpeColors.slate,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${String.format(Locale.US, "%.1f", distanceKm)} km",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = kalpeColors.slate
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StatusPill(
                    label = avail.label,
                    containerColor = when (avail) {
                        MarketAvailability.EN_STOCK -> EmeraldContainer
                        MarketAvailability.BAJO_PEDIDO -> AmberContainer
                        MarketAvailability.AGOTADO -> CrimsonContainer
                    },
                    contentColor = when (avail) {
                        MarketAvailability.EN_STOCK -> EmeraldSuccess
                        MarketAvailability.BAJO_PEDIDO -> AmberTertiary
                        MarketAvailability.AGOTADO -> CrimsonDanger
                    }
                )
                if (vendor != null) {
                    StatusPill("Trust ${vendor.trustScore}", NavyContainer, NavyPrimary)
                    StatusPill(
                        label = vendor.logisticsEnum().label,
                        containerColor = if (vendor.logisticsEnum() == MarketLogisticsMode.DELIVERY_GRATIS) EmeraldContainer else CyanContainer,
                        contentColor = if (vendor.logisticsEnum() == MarketLogisticsMode.DELIVERY_GRATIS) EmeraldSuccess else CyanSecondary
                    )
                }
                if (isVip) {
                    StatusPill("Tarifa VIP", EmeraldContainer, EmeraldSuccess)
                }
                if (listing.priceValidUntil.isNotBlank()) {
                    StatusPill("Vig. ${listing.priceValidUntil}", CyanContainer, CyanSecondary)
                }
                if (stale) {
                    StatusPill("Precio > 15 días", AmberContainer, AmberTertiary)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                if (isConnected) {
                    FilledTonalButton(
                        onClick = onConnectOrSync,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("sync_vendor_button_${listing.id}")
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Conectado • Sincronizar")
                    }
                } else {
                    Button(
                        onClick = onConnectOrSync,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("connect_vendor_button_${listing.id}")
                    ) {
                        Icon(Icons.Rounded.AddBusiness, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Agregar a mis Proveedores")
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectVendorImportDialog(
    vendor: MarketVendor,
    initialListingId: String?,
    existingConnection: MarketConnection?,
    marketViewModel: MarketViewModel,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirmImport: (List<MarketListing>) -> Unit
) {
    var loading by remember(vendor.id) { mutableStateOf(true) }
    var listings by remember(vendor.id) { mutableStateOf<List<MarketListing>>(emptyList()) }
    var selectedIds by remember(vendor.id) { mutableStateOf<Set<String>>(emptySet()) }
    var errorMsg by remember(vendor.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(vendor.id) {
        loading = true
        marketViewModel.fetchVendorListingsForImport(vendor.id) { res ->
            loading = false
            res.onSuccess { fetched ->
                val fixed = fetched.filter { it.priceModeEnum() == MarketPriceMode.PRECIO_FIJO && it.publicPriceUsd > 0.0 }
                listings = fixed
                selectedIds = if (fixed.isNotEmpty()) {
                    fixed.map { it.id }.toSet()
                } else {
                    initialListingId?.let { setOf(it) } ?: emptySet()
                }
            }.onFailure { err ->
                errorMsg = err.message ?: "No se pudieron cargar los precios del proveedor."
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(if (existingConnection == null) "Agregar Proveedor al ERP" else "Sincronizar Precios desde Market")
                Text(
                    text = "${vendor.companyName} (${vendor.rif.ifBlank { "B2B" }})",
                    style = MaterialTheme.typography.labelSmall,
                    color = kalpeColors.slate
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Se creará o actualizará este proveedor en tu ERP y se importarán los ítems marcados a tu matriz de Precios de Proveedores con etiqueta [Market Sync].",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (loading) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Cargando catálogo del proveedor...", style = MaterialTheme.typography.bodySmall)
                    }
                } else if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), color = kalpeColors.danger, style = MaterialTheme.typography.bodySmall)
                } else if (listings.isEmpty()) {
                    Surface(shape = RoundedCornerShape(10.dp), color = kalpeColors.warningContainer.copy(alpha = 0.45f)) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = kalpeColors.warning, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Este proveedor solo tiene ítems 'Solo Cotizar'. Puedes conectarlo ahora para solicitarle cotizaciones.",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Precios fijos (${selectedIds.size}/${listings.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = {
                                selectedIds = if (selectedIds.size == listings.size) emptySet()
                                else listings.map { it.id }.toSet()
                            }
                        ) {
                            Text(if (selectedIds.size == listings.size) "Desmarcar" else "Todos")
                        }
                    }
                    HorizontalDivider()
                    listings.forEach { item ->
                        val checked = item.id in selectedIds
                        val (effPrice, isVip) = item.effectivePriceFor(existingConnection)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedIds = if (checked) selectedIds - item.id else selectedIds + item.id
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedIds = if (it) selectedIds + item.id else selectedIds - item.id
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.sku} • ${formatUsd(effPrice)} / ${item.uom}" +
                                        (if (item.includesIva) " (Inc. IVA)" else " (+ IVA)") +
                                        (if (isVip) " • VIP" else ""),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (isVip) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chosen = listings.filter { it.id in selectedIds }
                    onConfirmImport(chosen)
                },
                enabled = !loading && !isBusy,
                modifier = Modifier.testTag("confirm_connect_vendor_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (existingConnection == null) "Conectar e Importar" else "Sincronizar (${selectedIds.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

/**
 * Clean ERP-to-Market publish dialog for CatalogsScreen (Products tab).
 * Never exposes internal averageCostUsd or exact stock quantities to Kálpe Market.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PublishProductToMarketDialog(
    product: Product,
    vendor: MarketVendor,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onPublish: (
        publicPriceUsd: Double,
        includesIva: Boolean,
        priceMode: MarketPriceMode,
        availability: MarketAvailability,
        priceValidUntil: String
    ) -> Unit
) {
    val suggestedPrice = remember(product.id, product.averageCostUsd) {
        if (product.averageCostUsd > 0.0) String.format(Locale.US, "%.2f", product.averageCostUsd * 1.30) else ""
    }
    var priceMode by remember(product.id) { mutableStateOf(MarketPriceMode.PRECIO_FIJO) }
    var priceText by remember(product.id) { mutableStateOf(suggestedPrice) }
    var marginPercentText by remember(product.id) { mutableStateOf("30") }
    var includesIva by remember(product.id) { mutableStateOf(false) }
    var availability by remember(product.id) {
        mutableStateOf(if (product.currentStock > 0.0) MarketAvailability.EN_STOCK else MarketAvailability.BAJO_PEDIDO)
    }
    var priceValidUntil by remember(product.id) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Publicar en Kálpe Market") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(shape = RoundedCornerShape(10.dp), color = kalpeColors.successContainer.copy(alpha = 0.45f)) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(product.description, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "SKU: ${product.sku} • Proveedor: ${vendor.companyName}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "Privacidad ERP: tu costo interno (${formatUsd(product.averageCostUsd)}) y stock exacto (${formatQty(product.currentStock)}) NUNCA se envían al Market.",
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.success
                        )
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MarketPriceMode.entries.forEach { pm ->
                        FilterChip(selected = priceMode == pm, onClick = { priceMode = pm }, label = { Text(pm.label) })
                    }
                }

                if (priceMode == MarketPriceMode.PRECIO_FIJO) {
                    if (product.averageCostUsd > 0.0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = marginPercentText,
                                onValueChange = { raw ->
                                    marginPercentText = raw
                                    val pct = raw.replace(",", ".").toDoubleOrNull()
                                    if (pct != null && pct >= 0.0) {
                                        priceText = String.format(Locale.US, "%.2f", product.averageCostUsd * (1.0 + pct / 100.0))
                                    }
                                },
                                label = { Text("Margen % (local)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = priceText,
                                onValueChange = { priceText = it },
                                label = { Text("Precio Público USD *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1.2f)
                                    .testTag("publish_market_price_input")
                            )
                        }
                    } else {
                        OutlinedTextField(
                            value = priceText,
                            onValueChange = { priceText = it },
                            label = { Text("Precio Público USD *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("publish_market_price_input")
                        )
                    }
                    FilterChip(
                        selected = includesIva,
                        onClick = { includesIva = !includesIva },
                        label = { Text(if (includesIva) "Precio Incluye IVA" else "Precio + IVA") }
                    )
                }

                Text("Disponibilidad Pública", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MarketAvailability.entries.forEach { av ->
                        FilterChip(selected = availability == av, onClick = { availability = av }, label = { Text(av.label) })
                    }
                }

                OutlinedTextField(
                    value = priceValidUntil,
                    onValueChange = { priceValidUntil = it },
                    label = { Text("Vigencia del precio (opcional, YYYY-MM-DD)") },
                    placeholder = { Text("2026-12-31") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val parsedPrice = priceText.replace(",", ".").toDoubleOrNull() ?: 0.0
            val valid = priceMode == MarketPriceMode.SOLO_COTIZAR || parsedPrice > 0.0
            Button(
                onClick = { onPublish(parsedPrice, includesIva, priceMode, availability, priceValidUntil) },
                enabled = !isBusy && valid,
                modifier = Modifier.testTag("confirm_publish_market_button")
            ) {
                Text("Publicar en Market")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
