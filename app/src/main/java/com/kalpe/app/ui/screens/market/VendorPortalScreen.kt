package com.kalpe.app.ui.screens.market

import com.kalpe.app.ui.theme.kalpeColors
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalpe.app.data.industrial.IndustryProfileResolver
import com.kalpe.app.data.industrial.KalpeSystemModule
import com.kalpe.app.data.market.DEFAULT_MARKET_CATEGORIES
import com.kalpe.app.data.market.MarketAvailability
import com.kalpe.app.data.market.MarketConnection
import com.kalpe.app.data.market.MarketConnectionStatus
import com.kalpe.app.data.market.MarketItemType
import com.kalpe.app.data.market.MarketListing
import com.kalpe.app.data.market.MarketLogisticsMode
import com.kalpe.app.data.market.MarketOrder
import com.kalpe.app.data.market.MarketOrderStatus
import com.kalpe.app.data.market.MarketPriceMode
import com.kalpe.app.data.market.MarketRfq
import com.kalpe.app.data.market.MarketTierPrice
import com.kalpe.app.data.market.MarketVendor
import com.kalpe.app.data.market.MarketVendorType
import com.kalpe.app.data.market.MarketVerifiedStatus
import com.kalpe.app.data.model.SharedWorkspace
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.ui.components.ErpElevatedCard
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.ErpLocationSelectorCard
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
import com.kalpe.app.viewmodel.MarketViewModel

private enum class VendorPortalTab(val label: String) {
    CATALOG("Mi Catálogo"),
    RFQS("Solicitudes RFQ"),
    ORDERS("Pedidos B2B"),
    VIP("Clientes VIP"),
    PROFILE("Perfil Comercial")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VendorPortalScreen(
    marketViewModel: MarketViewModel,
    availableWorkspaces: List<SharedWorkspace>,
    userEmail: String,
    isStandalone: Boolean,
    onNavigateBack: () -> Unit
) {
    BackHandler(onBack = onNavigateBack)

    val myVendors by marketViewModel.myVendors.collectAsStateWithLifecycle()
    val activeVendorId by marketViewModel.activeVendorId.collectAsStateWithLifecycle()
    val myListings by marketViewModel.myListings.collectAsStateWithLifecycle()
    val vendorRfqs by marketViewModel.vendorRfqs.collectAsStateWithLifecycle()
    val vendorOrders by marketViewModel.vendorOrders.collectAsStateWithLifecycle()
    val vendorConnections by marketViewModel.vendorConnections.collectAsStateWithLifecycle()
    val isBusy by marketViewModel.isBusy.collectAsStateWithLifecycle()
    val snackbarMessage by marketViewModel.snackbarMessage.collectAsStateWithLifecycle()

    val activeVendor = remember(myVendors, activeVendorId) {
        myVendors.firstOrNull { it.id == activeVendorId } ?: myVendors.firstOrNull()
    }
    val linkedDsdWorkspace = remember(activeVendor, availableWorkspaces) {
        val linkedId = activeVendor?.linkedWorkspaceId?.trim().orEmpty()
        val ws = availableWorkspaces.firstOrNull { it.id == linkedId }
        if (ws != null && KalpeSystemModule.DISTRIBUCION_DSD.code in IndustryProfileResolver.resolveEnabledModules(null, ws)) {
            ws
        } else {
            null
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            marketViewModel.clearSnackbar()
        }
    }

    var activeTab by remember { mutableStateOf(VendorPortalTab.CATALOG) }
    var creatingNewVendor by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var editingListing by remember { mutableStateOf<MarketListing?>(null) }
    var showListingDialog by remember { mutableStateOf(false) }
    var deletingListing by remember { mutableStateOf<MarketListing?>(null) }
    var quotingRfq by remember { mutableStateOf<MarketRfq?>(null) }
    var invoicingOrder by remember { mutableStateOf<MarketOrder?>(null) }
    var configuringConnection by remember { mutableStateOf<MarketConnection?>(null) }

    val importPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val v = activeVendor
        if (uri != null && v != null) {
            marketViewModel.importListingsFromSpreadsheetUri(v, uri)
        }
    }

    Scaffold(
        contentWindowInsets = if (isStandalone) WindowInsets.safeDrawing else WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("vendor_portal_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Volver"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Portal de Proveedores",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Kálpe Market B2B",
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.slate
                        )
                    }
                },
                actions = {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 16.dp)
                                .size(22.dp),
                            strokeWidth = 2.5.dp
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (activeVendor == null || creatingNewVendor) {
                VendorProfileFormContent(
                    existing = null,
                    availableWorkspaces = availableWorkspaces,
                    defaultEmail = userEmail,
                    isBusy = isBusy,
                    canCancel = activeVendor != null,
                    onCancel = { creatingNewVendor = false },
                    onSave = { form ->
                        marketViewModel.saveVendorProfile(
                            existing = null,
                            companyName = form.companyName,
                            rif = form.rif,
                            vendorType = form.vendorType,
                            categories = form.categories,
                            description = form.description,
                            phone = form.phone,
                            emails = form.emails,
                            address = form.address,
                            mapsUrl = form.mapsUrl,
                            latitude = form.latitude,
                            longitude = form.longitude,
                            coverageZones = form.coverageZones,
                            logisticsMode = form.logisticsMode,
                            minOrderUsd = form.minOrderUsd,
                            fixedFreightUsd = form.fixedFreightUsd,
                            paymentTerms = form.paymentTerms,
                            linkedWorkspaceId = form.linkedWorkspaceId,
                            active = form.active,
                            termsAccepted = form.termsAccepted,
                            onSaved = {
                                creatingNewVendor = false
                                activeTab = VendorPortalTab.CATALOG
                            }
                        )
                    }
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "vendor_hero") {
                        VendorHeroSummaryCard(
                            vendor = activeVendor,
                            allVendors = myVendors,
                            listingsCount = myListings.size,
                            onSelectVendor = marketViewModel::selectActiveVendor,
                            onCreateAnotherVendor = { creatingNewVendor = true }
                        )
                    }

                    item(key = "vendor_tabs") {
                        val pendingVip = vendorConnections.count { it.statusEnum() == MarketConnectionStatus.SOLICITUD_VIP }
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(VendorPortalTab.entries) { tab ->
                                val label = when (tab) {
                                    VendorPortalTab.CATALOG -> "${tab.label} (${myListings.size})"
                                    VendorPortalTab.RFQS -> "${tab.label} (${vendorRfqs.size})"
                                    VendorPortalTab.ORDERS -> "${tab.label} (${vendorOrders.size})"
                                    VendorPortalTab.VIP -> if (pendingVip > 0) "${tab.label} ($pendingVip!)" else "${tab.label} (${vendorConnections.size})"
                                    VendorPortalTab.PROFILE -> tab.label
                                }
                                FilterChip(
                                    selected = activeTab == tab,
                                    onClick = { activeTab = tab },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("vendor_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }

                    when (activeTab) {
                        VendorPortalTab.CATALOG -> {
                            item(key = "catalog_actions") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                editingListing = null
                                                showListingDialog = true
                                            },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("vendor_add_listing_button")
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Publicar Ítem")
                                        }
                                        FilledTonalButton(
                                            onClick = {
                                                importPickerLauncher.launch(
                                                    arrayOf(
                                                        "text/csv",
                                                        "text/comma-separated-values",
                                                        "text/plain",
                                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                        "application/vnd.ms-excel",
                                                        "*/*"
                                                    )
                                                )
                                            },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("vendor_import_csv_button")
                                        ) {
                                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Excel / CSV")
                                        }
                                    }
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        placeholder = { Text("Buscar por SKU, título o categoría...") },
                                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("vendor_catalog_search_input")
                                    )
                                }
                            }

                            val filtered = myListings.filter {
                                SearchUtils.matchesNormalized(searchQuery, it.sku, it.title, it.category, it.description)
                            }
                            if (filtered.isEmpty()) {
                                item(key = "empty_listings") {
                                    ErpEmptyState(
                                        icon = Icons.Rounded.Inventory2,
                                        title = if (myListings.isEmpty()) "Aún no tienes ítems publicados" else "Sin resultados para tu búsqueda",
                                        subtitle = "Publica productos, servicios o alquiler de maquinaria manualmente o sube tu lista de precios en Excel/CSV."
                                    )
                                }
                            } else {
                                items(filtered, key = { it.id }) { listing ->
                                    VendorListingCard(
                                        listing = listing,
                                        onEdit = {
                                            editingListing = listing
                                            showListingDialog = true
                                        },
                                        onDelete = { deletingListing = listing }
                                    )
                                }
                            }
                        }

                        VendorPortalTab.RFQS -> {
                            vendorRfqsTabContent(
                                rfqs = vendorRfqs,
                                vendor = activeVendor,
                                currentUid = marketViewModel.currentUserId,
                                isBusy = isBusy,
                                onQuoteRfq = { quotingRfq = it }
                            )
                        }

                        VendorPortalTab.ORDERS -> {
                            val activeVendorOrders = vendorOrders.filter { it.vendorId == activeVendor.id || myVendors.size == 1 }
                            vendorOrdersTabContent(
                                orders = activeVendorOrders,
                                isBusy = isBusy,
                                canConvertToDsd = linkedDsdWorkspace != null,
                                onConvertToDsd = { order ->
                                    linkedDsdWorkspace?.let { ws ->
                                        marketViewModel.convertOrderToDsd(order, ws.id)
                                    }
                                },
                                onAcceptOrder = { order ->
                                    marketViewModel.vendorTransitionOrderStatus(order.id, MarketOrderStatus.ACEPTADA_PROVEEDOR)
                                },
                                onRejectOrder = { order ->
                                    marketViewModel.vendorTransitionOrderStatus(order.id, MarketOrderStatus.RECHAZADA_PROVEEDOR)
                                },
                                onDispatchOrder = { order ->
                                    marketViewModel.vendorTransitionOrderStatus(order.id, MarketOrderStatus.EN_DESPACHO)
                                },
                                onInvoiceOrder = { order -> invoicingOrder = order },
                                onRateBuyerPayment = { order, paidOnTime ->
                                    marketViewModel.vendorRateBuyerPayment(order.id, paidOnTime)
                                }
                            )
                        }

                        VendorPortalTab.VIP -> {
                            val activeVendorConns = vendorConnections.filter { it.vendorId == activeVendor.id || myVendors.size == 1 }
                            vendorVipClientsTabContent(
                                connections = activeVendorConns,
                                isBusy = isBusy,
                                onConfigureConnection = { configuringConnection = it }
                            )
                        }

                        VendorPortalTab.PROFILE -> {
                            item(key = "profile_editor") {
                                VendorProfileFormEmbedded(
                                    existing = activeVendor,
                                    availableWorkspaces = availableWorkspaces,
                                    defaultEmail = userEmail,
                                    isBusy = isBusy,
                                    onSave = { form ->
                                        marketViewModel.saveVendorProfile(
                                            existing = activeVendor,
                                            companyName = form.companyName,
                                            rif = form.rif,
                                            vendorType = form.vendorType,
                                            categories = form.categories,
                                            description = form.description,
                                            phone = form.phone,
                                            emails = form.emails,
                                            address = form.address,
                                            mapsUrl = form.mapsUrl,
                                            latitude = form.latitude,
                                            longitude = form.longitude,
                                            coverageZones = form.coverageZones,
                                            logisticsMode = form.logisticsMode,
                                            minOrderUsd = form.minOrderUsd,
                                            fixedFreightUsd = form.fixedFreightUsd,
                                            paymentTerms = form.paymentTerms,
                                            linkedWorkspaceId = form.linkedWorkspaceId,
                                            active = form.active,
                                            termsAccepted = true
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showListingDialog && activeVendor != null) {
        MarketListingEditorDialog(
            vendor = activeVendor,
            existing = editingListing,
            isBusy = isBusy,
            onDismiss = { showListingDialog = false },
            onConfirm = { itemType, sku, title, desc, cat, uom, mode, price, incIva, minQty, avail, validUntil, active, salesUom, tiers, reqRet, retSku ->
                marketViewModel.saveListing(
                    vendor = activeVendor,
                    existing = editingListing,
                    itemType = itemType,
                    sku = sku,
                    title = title,
                    description = desc,
                    category = cat,
                    uom = uom,
                    priceMode = mode,
                    publicPriceUsd = price,
                    includesIva = incIva,
                    minQty = minQty,
                    availability = avail,
                    coverageZones = activeVendor.coverageZones,
                    priceValidUntil = validUntil,
                    active = active,
                    salesUom = salesUom,
                    tierPricing = tiers,
                    requiresReturnableContainer = reqRet,
                    returnableContainerSku = retSku,
                    onSuccess = { showListingDialog = false }
                )
            }
        )
    }

    deletingListing?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingListing = null },
            title = { Text("Eliminar publicación") },
            text = { Text("¿Deseas retirar '${target.title}' (${target.sku}) del catálogo público de Kálpe Market?") },
            confirmButton = {
                Button(
                    onClick = {
                        marketViewModel.deleteListing(target)
                        deletingListing = null
                    },
                    modifier = Modifier.testTag("confirm_delete_listing_button")
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingListing = null }) { Text("Cancelar") }
            }
        )
    }

    if (quotingRfq != null && activeVendor != null) {
        val targetRfq = quotingRfq!!
        VendorBlindQuoteDialog(
            rfq = targetRfq,
            vendor = activeVendor,
            marketViewModel = marketViewModel,
            isBusy = isBusy,
            onDismiss = { quotingRfq = null },
            onSubmit = { items, freightUsd, deliveryDays, paymentTerms, validUntil, notes ->
                marketViewModel.submitVendorQuote(
                    rfq = targetRfq,
                    vendor = activeVendor,
                    items = items,
                    freightUsd = freightUsd,
                    deliveryDays = deliveryDays,
                    paymentTerms = paymentTerms,
                    validUntil = validUntil,
                    notes = notes,
                    onSuccess = { quotingRfq = null }
                )
            }
        )
    }

    invoicingOrder?.let { targetOrder ->
        VendorInvoiceOrderDialog(
            order = targetOrder,
            isBusy = isBusy,
            onDismiss = { invoicingOrder = null },
            onSubmit = { invNum, ctrlNum ->
                marketViewModel.vendorTransitionOrderStatus(
                    orderId = targetOrder.id,
                    newStatus = MarketOrderStatus.FACTURADA,
                    vendorInvoiceNumber = invNum,
                    vendorControlNumber = ctrlNum,
                    onSuccess = { invoicingOrder = null }
                )
            }
        )
    }

    if (configuringConnection != null && activeVendor != null) {
        val targetConn = configuringConnection!!
        VendorConfigureVipDialog(
            connection = targetConn,
            vendorName = activeVendor.companyName,
            myListings = myListings,
            isBusy = isBusy,
            onDismiss = { configuringConnection = null },
            onSave = { status, discount, customPrices, creditDays ->
                marketViewModel.updateConnectionByVendor(
                    connectionId = targetConn.id,
                    vendorName = activeVendor.companyName,
                    status = status,
                    vipDiscountPercent = discount,
                    customPrices = customPrices,
                    approvedCreditDays = creditDays,
                    onComplete = { configuringConnection = null }
                )
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VendorHeroSummaryCard(
    vendor: MarketVendor,
    allVendors: List<MarketVendor>,
    listingsCount: Int,
    onSelectVendor: (String) -> Unit,
    onCreateAnotherVendor: () -> Unit
) {
    val verified = vendor.verifiedEnum()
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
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
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = vendor.companyName,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (verified == MarketVerifiedStatus.VERIFICADO) {
                                Icon(
                                    imageVector = Icons.Rounded.Verified,
                                    contentDescription = "Proveedor Verificado",
                                    tint = kalpeColors.success,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = "${vendor.rif} • ${vendor.vendorTypeEnum().label}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFFB6C8DF)
                        )
                    }
                }
                StatusPill(
                    label = verified.label,
                    containerColor = when (verified) {
                        MarketVerifiedStatus.VERIFICADO -> EmeraldContainer
                        MarketVerifiedStatus.PENDIENTE -> AmberContainer
                        MarketVerifiedStatus.SUSPENDIDO -> CrimsonContainer
                    },
                    contentColor = when (verified) {
                        MarketVerifiedStatus.VERIFICADO -> EmeraldSuccess
                        MarketVerifiedStatus.PENDIENTE -> AmberTertiary
                        MarketVerifiedStatus.SUSPENDIDO -> CrimsonDanger
                    }
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill("Trust ${vendor.trustScore}/1000", Color.White.copy(alpha = 0.15f), Color.White)
                StatusPill("$listingsCount ítem(s)", Color.White.copy(alpha = 0.15f), Color.White)
                StatusPill("${vendor.onTimeRatePercent}% puntualidad", Color.White.copy(alpha = 0.15f), Color.White)
                StatusPill("Plan ${vendor.planTier}", CyanSecondary.copy(alpha = 0.35f), Color.White)
            }

            if (allVendors.size > 1) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    allVendors.forEach { v ->
                        FilterChip(
                            selected = v.id == vendor.id,
                            onClick = { onSelectVendor(v.id) },
                            label = { Text(v.companyName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (vendor.linkedWorkspaceId.isNotBlank()) {
                        "Vinculado a tu ERP • Publica ítems sin exponer costos"
                    } else {
                        "Perfil independiente gratuito en Kálpe Market"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFCBD5E1),
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onCreateAnotherVendor) {
                    Text("+ Otra Razón Social", color = Color(0xFFB6C8DF))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VendorListingCard(
    listing: MarketListing,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val stale = listing.isPriceStale15Days()
    val avail = listing.availabilityEnum()
    val availColors = when (avail) {
        MarketAvailability.EN_STOCK -> kalpeColors.successContainer to kalpeColors.success
        MarketAvailability.BAJO_PEDIDO -> kalpeColors.warningContainer to kalpeColors.warning
        MarketAvailability.AGOTADO -> kalpeColors.dangerContainer to kalpeColors.danger
    }

    ErpElevatedCard(
        accentBorderColor = if (!listing.active) CrimsonDanger.copy(alpha = 0.35f) else NavyPrimary.copy(alpha = 0.25f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vendor_listing_card_${listing.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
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
                IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_listing_${listing.id}")) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Editar ${listing.title}")
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_listing_${listing.id}")) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar ${listing.title}", tint = kalpeColors.danger)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (listing.priceModeEnum() == MarketPriceMode.PRECIO_FIJO) {
                    Text(
                        text = "${formatUsd(listing.publicPriceUsd)} / ${listing.uom}" + if (listing.includesIva) " (Inc. IVA)" else " (+ IVA)",
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = kalpeColors.navy
                    )
                } else {
                    StatusPill("Solo Cotizar", CyanContainer, CyanSecondary)
                }
                StatusPill(avail.label, availColors.first, availColors.second)
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusPill("Mínimo ${formatQty(listing.minQty)} ${listing.uom}", NavyContainer, NavyPrimary)
                if (!listing.active) {
                    StatusPill("Pausado", CrimsonContainer, CrimsonDanger)
                }
                if (listing.priceValidUntil.isNotBlank()) {
                    StatusPill("Vigencia ${listing.priceValidUntil}", CyanContainer, CyanSecondary)
                }
                if (stale) {
                    StatusPill("Precio > 15 días (Actualizar)", AmberContainer, AmberTertiary)
                }
                if (listing.sourceProductId.isNotBlank()) {
                    StatusPill("Vinculado ERP", EmeraldContainer, EmeraldSuccess)
                }
                if (listing.salesUom.isNotBlank()) {
                    StatusPill("Venta ${listing.salesUom}", CyanContainer, CyanSecondary)
                }
                if (listing.tierPricing.isNotEmpty()) {
                    StatusPill("${listing.tierPricing.size} escala(s) mayor", NavyContainer, NavyPrimary)
                }
                if (listing.requiresReturnableContainer) {
                    StatusPill(
                        label = "Envase ${listing.returnableContainerSku.ifBlank { "Retornable" }}",
                        containerColor = AmberContainer,
                        contentColor = AmberTertiary
                    )
                }
            }
        }
    }
}

private data class VendorProfileFormState(
    val companyName: String,
    val rif: String,
    val vendorType: MarketVendorType,
    val categories: List<String>,
    val description: String,
    val phone: String,
    val emails: List<String>,
    val address: String,
    val mapsUrl: String,
    val latitude: Double,
    val longitude: Double,
    val coverageZones: List<String>,
    val logisticsMode: MarketLogisticsMode,
    val minOrderUsd: Double,
    val fixedFreightUsd: Double,
    val paymentTerms: String,
    val linkedWorkspaceId: String,
    val active: Boolean,
    val termsAccepted: Boolean
)

@Composable
private fun VendorProfileFormContent(
    existing: MarketVendor?,
    availableWorkspaces: List<SharedWorkspace>,
    defaultEmail: String,
    isBusy: Boolean,
    canCancel: Boolean,
    onCancel: () -> Unit,
    onSave: (VendorProfileFormState) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = kalpeColors.navyContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, NavyPrimary.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Activa tu Perfil de Proveedor B2B Gratuito",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = kalpeColors.navy
                )
                Text(
                    text = "Publica tus productos, servicios o alquiler de maquinaria para que empresas en Kálpe te encuentren, sincronicen tus precios y te envíen solicitudes de cotización.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        VendorProfileFormEmbedded(
            existing = existing,
            availableWorkspaces = availableWorkspaces,
            defaultEmail = defaultEmail,
            isBusy = isBusy,
            canCancel = canCancel,
            onCancel = onCancel,
            onSave = onSave
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VendorProfileFormEmbedded(
    existing: MarketVendor?,
    availableWorkspaces: List<SharedWorkspace>,
    defaultEmail: String,
    isBusy: Boolean,
    canCancel: Boolean = false,
    onCancel: () -> Unit = {},
    onSave: (VendorProfileFormState) -> Unit
) {
    var companyName by remember(existing?.id) { mutableStateOf(existing?.companyName.orEmpty()) }
    var rif by remember(existing?.id) { mutableStateOf(existing?.rif.orEmpty()) }
    var vendorType by remember(existing?.id) { mutableStateOf(existing?.vendorTypeEnum() ?: MarketVendorType.PRODUCTOS) }
    var selectedCategories by remember(existing?.id) {
        mutableStateOf(existing?.categories?.ifEmpty { listOf("Materiales e Insumos") } ?: listOf("Materiales e Insumos"))
    }
    var description by remember(existing?.id) { mutableStateOf(existing?.description.orEmpty()) }
    var phone by remember(existing?.id) { mutableStateOf(existing?.phone.orEmpty()) }
    var emailsText by remember(existing?.id) {
        mutableStateOf(existing?.emails?.joinToString(", ") ?: defaultEmail)
    }
    var address by remember(existing?.id) { mutableStateOf(existing?.address.orEmpty()) }
    var mapsUrl by remember(existing?.id) { mutableStateOf(existing?.mapsUrl.orEmpty()) }
    var latitude by remember(existing?.id) { mutableStateOf(existing?.latitude ?: 0.0) }
    var longitude by remember(existing?.id) { mutableStateOf(existing?.longitude ?: 0.0) }
    var zonesText by remember(existing?.id) {
        mutableStateOf(existing?.coverageZones?.joinToString(", ") ?: "Gran Caracas")
    }
    var logisticsMode by remember(existing?.id) { mutableStateOf(existing?.logisticsEnum() ?: MarketLogisticsMode.DELIVERY_GRATIS) }
    var minOrderText by remember(existing?.id) { mutableStateOf(if ((existing?.minOrderUsd ?: 0.0) > 0.0) existing!!.minOrderUsd.toString() else "") }
    var freightText by remember(existing?.id) { mutableStateOf(if ((existing?.fixedFreightUsd ?: 0.0) > 0.0) existing!!.fixedFreightUsd.toString() else "") }
    var paymentTerms by remember(existing?.id) { mutableStateOf(existing?.paymentTerms?.ifBlank { "Contado" } ?: "Contado") }
    var linkedWorkspaceId by remember(existing?.id) { mutableStateOf(existing?.linkedWorkspaceId.orEmpty()) }
    var active by remember(existing?.id) { mutableStateOf(existing?.active ?: true) }
    var termsAccepted by remember(existing?.id) { mutableStateOf(existing != null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = companyName,
            onValueChange = { companyName = it },
            label = { Text("Razón Social / Nombre Comercial *") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("vendor_company_name_input")
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = rif,
                onValueChange = { rif = it.uppercase() },
                label = { Text("RIF / ID Fiscal *") },
                placeholder = { Text("J-12345678-9") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("vendor_rif_input")
            )
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Teléfono / WhatsApp") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        Text("Tipo de Proveedor", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            MarketVendorType.entries.forEach { t ->
                FilterChip(
                    selected = vendorType == t,
                    onClick = { vendorType = t },
                    label = { Text(t.label) }
                )
            }
        }

        Text("Categorías B2B", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            DEFAULT_MARKET_CATEGORIES.forEach { cat ->
                val picked = cat in selectedCategories
                FilterChip(
                    selected = picked,
                    onClick = {
                        selectedCategories = if (picked) {
                            (selectedCategories - cat).ifEmpty { listOf(cat) }
                        } else {
                            selectedCategories + cat
                        }
                    },
                    label = { Text(cat) }
                )
            }
        }

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Descripción comercial (especialidades, marcas, capacidad)") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = emailsText,
            onValueChange = { emailsText = it },
            label = { Text("Correos de pedidos y retenciones (separados por coma)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text("Dirección física o almacén de despacho") },
            modifier = Modifier.fillMaxWidth()
        )

        ErpLocationSelectorCard(
            address = address,
            mapsUrl = mapsUrl,
            latitude = latitude,
            longitude = longitude,
            entityName = companyName.ifBlank { "Proveedor" },
            onUpdateLocation = { newAddr, newUrl, newLat, newLng ->
                if (!newAddr.isNullOrBlank()) address = newAddr
                mapsUrl = newUrl
                latitude = newLat
                longitude = newLng
            }
        )

        OutlinedTextField(
            value = zonesText,
            onValueChange = { zonesText = it },
            label = { Text("Zonas de cobertura (separadas por coma)") },
            placeholder = { Text("Gran Caracas, Miranda, Valencia") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Text("Modalidad Logística", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            MarketLogisticsMode.entries.forEach { lm ->
                FilterChip(
                    selected = logisticsMode == lm,
                    onClick = { logisticsMode = lm },
                    label = { Text(lm.label) }
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = minOrderText,
                onValueChange = { minOrderText = it },
                label = { Text("Pedido Mínimo USD") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = freightText,
                onValueChange = { freightText = it },
                label = { Text("Flete Fijo USD") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = paymentTerms,
            onValueChange = { paymentTerms = it },
            label = { Text("Condiciones de pago (Ej. Contado, Crédito 15d)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (availableWorkspaces.isNotEmpty()) {
            Text("Vincular con tu Espacio ERP (opcional)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(
                    selected = linkedWorkspaceId.isBlank(),
                    onClick = { linkedWorkspaceId = "" },
                    label = { Text("Sin vincular (Solo Portal)") }
                )
                availableWorkspaces.forEach { ws ->
                    FilterChip(
                        selected = linkedWorkspaceId == ws.id,
                        onClick = { linkedWorkspaceId = ws.id },
                        label = { Text(ws.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }

        if (existing != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Perfil visible en Kálpe Market", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = active, onCheckedChange = { active = it })
            }
        } else {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = kalpeColors.warningContainer.copy(alpha = 0.4f),
                border = BorderStroke(1.dp, AmberTertiary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = termsAccepted,
                        onCheckedChange = { termsAccepted = it },
                        modifier = Modifier.testTag("vendor_accept_terms_checkbox")
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Acepto los Términos de Intermediación Tecnológica de Kálpe Market: Kálpe actúa como plataforma de conexión B2B; la facturación, despacho, impuestos y garantías corresponden directamente a las empresas participantes.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (canCancel) {
                OutlinedButton(
                    onClick = onCancel,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancelar")
                }
            }
            Button(
                onClick = {
                    val emails = emailsText.split(",", ";").map { it.trim() }.filter { it.isNotBlank() }
                    val zones = zonesText.split(",", ";").map { it.trim() }.filter { it.isNotBlank() }
                    onSave(
                        VendorProfileFormState(
                            companyName = companyName,
                            rif = rif,
                            vendorType = vendorType,
                            categories = selectedCategories,
                            description = description,
                            phone = phone,
                            emails = emails,
                            address = address,
                            mapsUrl = mapsUrl,
                            latitude = latitude,
                            longitude = longitude,
                            coverageZones = zones,
                            logisticsMode = logisticsMode,
                            minOrderUsd = minOrderText.replace(",", ".").toDoubleOrNull() ?: 0.0,
                            fixedFreightUsd = freightText.replace(",", ".").toDoubleOrNull() ?: 0.0,
                            paymentTerms = paymentTerms,
                            linkedWorkspaceId = linkedWorkspaceId,
                            active = active,
                            termsAccepted = termsAccepted
                        )
                    )
                },
                enabled = !isBusy && companyName.trim().length >= 2 && rif.trim().length >= 4 && (existing != null || termsAccepted),
                modifier = Modifier
                    .weight(1.4f)
                    .testTag("vendor_save_profile_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (existing == null) "Activar Perfil en Kálpe Market" else "Guardar Cambios")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MarketListingEditorDialog(
    vendor: MarketVendor,
    existing: MarketListing?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (
        itemType: MarketItemType,
        sku: String,
        title: String,
        description: String,
        category: String,
        uom: String,
        priceMode: MarketPriceMode,
        publicPriceUsd: Double,
        includesIva: Boolean,
        minQty: Double,
        availability: MarketAvailability,
        priceValidUntil: String,
        active: Boolean,
        salesUom: String,
        tierPricing: List<MarketTierPrice>,
        requiresReturnableContainer: Boolean,
        returnableContainerSku: String
    ) -> Unit
) {
    var itemType by remember(existing?.id) { mutableStateOf(existing?.itemTypeEnum() ?: MarketItemType.PRODUCTO) }
    var sku by remember(existing?.id) { mutableStateOf(existing?.sku.orEmpty()) }
    var title by remember(existing?.id) { mutableStateOf(existing?.title.orEmpty()) }
    var description by remember(existing?.id) { mutableStateOf(existing?.description.orEmpty()) }
    var category by remember(existing?.id) {
        mutableStateOf(existing?.category?.ifBlank { vendor.categories.firstOrNull() ?: "Materiales e Insumos" } ?: "Materiales e Insumos")
    }
    var uom by remember(existing?.id) { mutableStateOf(existing?.uom?.ifBlank { "UND" } ?: "UND") }
    var priceMode by remember(existing?.id) { mutableStateOf(existing?.priceModeEnum() ?: MarketPriceMode.PRECIO_FIJO) }
    var priceText by remember(existing?.id) { mutableStateOf(if ((existing?.publicPriceUsd ?: 0.0) > 0.0) existing!!.publicPriceUsd.toString() else "") }
    var includesIva by remember(existing?.id) { mutableStateOf(existing?.includesIva ?: false) }
    var minQtyText by remember(existing?.id) { mutableStateOf((existing?.minQty ?: 1.0).toString()) }
    var availability by remember(existing?.id) { mutableStateOf(existing?.availabilityEnum() ?: MarketAvailability.EN_STOCK) }
    var priceValidUntil by remember(existing?.id) { mutableStateOf(existing?.priceValidUntil.orEmpty()) }
    var active by remember(existing?.id) { mutableStateOf(existing?.active ?: true) }
    var salesUom by remember(existing?.id) { mutableStateOf(existing?.salesUom.orEmpty()) }
    var tiersText by remember(existing?.id) {
        mutableStateOf(
            existing?.tierPricing?.joinToString(", ") {
                "${formatQty(it.minQty)}:${String.format(java.util.Locale.US, "%.2f", it.unitPriceUsd)}"
            }.orEmpty()
        )
    }
    var requiresReturnableContainer by remember(existing?.id) { mutableStateOf(existing?.requiresReturnableContainer ?: false) }
    var returnableContainerSku by remember(existing?.id) { mutableStateOf(existing?.returnableContainerSku.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nueva Publicación B2B" else "Editar Publicación") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Tipo de oferta", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MarketItemType.entries.forEach { t ->
                        FilterChip(selected = itemType == t, onClick = { itemType = t }, label = { Text(t.label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sku,
                        onValueChange = { sku = it.uppercase() },
                        label = { Text("SKU / Código *") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("listing_sku_input")
                    )
                    OutlinedTextField(
                        value = uom,
                        onValueChange = { uom = it.uppercase() },
                        label = { Text("Unidad de Medida") },
                        placeholder = { Text("Unidad / Galón / Día") },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Título comercial *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("listing_title_input")
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Categoría") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Especificaciones / alcance") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Modalidad de Precio", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MarketPriceMode.entries.forEach { pm ->
                        FilterChip(selected = priceMode == pm, onClick = { priceMode = pm }, label = { Text(pm.label) })
                    }
                }

                if (priceMode == MarketPriceMode.PRECIO_FIJO) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = priceText,
                            onValueChange = { priceText = it },
                            label = { Text("Precio Público USD *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("listing_price_input")
                        )
                        FilterChip(
                            selected = includesIva,
                            onClick = { includesIva = !includesIva },
                            label = { Text(if (includesIva) "Inc. IVA" else "+ IVA") }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minQtyText,
                        onValueChange = { minQtyText = it },
                        label = { Text("Cantidad Mínima") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
                    OutlinedTextField(
                        value = priceValidUntil,
                        onValueChange = { priceValidUntil = it },
                        label = { Text("Vigencia (YYYY-MM-DD)") },
                        placeholder = { Text("2026-12-31") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = salesUom,
                        onValueChange = { salesUom = it.uppercase() },
                        label = { Text("UOM Venta B2B (opc.)") },
                        placeholder = { Text("CAJA / BULTO / TAMBOR") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = tiersText,
                        onValueChange = { tiersText = it },
                        label = { Text("Escalas (min:precio)") },
                        placeholder = { Text("10:42, 50:38") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Requiere envase retornable", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = requiresReturnableContainer, onCheckedChange = { requiresReturnableContainer = it })
                }
                if (requiresReturnableContainer) {
                    OutlinedTextField(
                        value = returnableContainerSku,
                        onValueChange = { returnableContainerSku = it.uppercase() },
                        label = { Text("SKU del Envase Retornable") },
                        placeholder = { Text("ENV-BOT-19L / CESTA-24") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text("Disponibilidad", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MarketAvailability.entries.forEach { av ->
                        FilterChip(selected = availability == av, onClick = { availability = av }, label = { Text(av.label) })
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Publicación activa", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = active, onCheckedChange = { active = it })
                }
            }
        },
        confirmButton = {
            val parsedPrice = priceText.replace(",", ".").toDoubleOrNull() ?: 0.0
            val parsedTiers = tiersText.split(",", ";").mapNotNull { chunk ->
                val parts = chunk.split(":")
                if (parts.size != 2) return@mapNotNull null
                val mq = parts[0].trim().replace(",", ".").toDoubleOrNull() ?: return@mapNotNull null
                val up = parts[1].trim().replace(",", ".").toDoubleOrNull() ?: return@mapNotNull null
                if (mq >= 1.0 && up > 0.0) MarketTierPrice(minQty = mq, unitPriceUsd = up) else null
            }
            val valid = sku.trim().isNotBlank() && title.trim().length >= 2 &&
                (priceMode == MarketPriceMode.SOLO_COTIZAR || parsedPrice > 0.0)
            Button(
                onClick = {
                    onConfirm(
                        itemType,
                        sku,
                        title,
                        description,
                        category,
                        uom,
                        priceMode,
                        parsedPrice,
                        includesIva,
                        minQtyText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.01) ?: 1.0,
                        availability,
                        priceValidUntil,
                        active,
                        salesUom,
                        parsedTiers,
                        requiresReturnableContainer,
                        returnableContainerSku
                    )
                },
                enabled = !isBusy && valid,
                modifier = Modifier.testTag("listing_save_confirm_button")
            ) {
                Text(if (existing == null) "Publicar" else "Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
