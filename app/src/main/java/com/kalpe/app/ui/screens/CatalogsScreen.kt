package com.kalpe.app.ui.screens

import com.kalpe.app.ui.components.spotlightTarget

import com.kalpe.app.ui.theme.kalpeColors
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PriceChange
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import com.kalpe.app.data.exporter.ExportFormat
import com.kalpe.app.data.exporter.InventoryExcelExporter
import com.kalpe.app.data.exporter.StockUnifiedCategory
import com.kalpe.app.data.exporter.UniversalExporter
import com.kalpe.app.data.importer.ImportEntityType
import com.kalpe.app.data.market.MarketAvailability
import com.kalpe.app.data.market.MarketConnection
import com.kalpe.app.data.market.MarketPriceMode
import com.kalpe.app.data.market.MarketVendor
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.LogisticsMode
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.Supplier
import com.kalpe.app.data.model.SupplierPriceEntry
import com.kalpe.app.ui.screens.market.PublishProductToMarketDialog
import com.kalpe.app.data.pdf.ErpPdfGenerator
import com.kalpe.app.ui.components.CompanyLogoBadge
import com.kalpe.app.ui.components.DirectoryQuickActionRow
import com.kalpe.app.ui.components.ErpElevatedCard
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.ExportFormatDialog
import com.kalpe.app.ui.components.ExportPreviewDialog
import com.kalpe.app.ui.components.ExportPreviewPayload
import com.kalpe.app.ui.components.ExportPreviewSheet
import com.kalpe.app.ui.components.InventoryExportDialog
import com.kalpe.app.ui.components.KpiCard
import com.kalpe.app.ui.components.PdfPreviewDialog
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
import com.kalpe.app.data.model.SpecialInventoryStatus
import com.kalpe.app.data.model.SpecialServiceInventoryItem
import com.kalpe.app.data.util.GeoDistanceHelper
import com.kalpe.app.data.util.InventoryCorrelativeHelper
import com.kalpe.app.ui.components.CustomCategoriesManagerDialog
import com.kalpe.app.ui.components.ReturnableInventoryItemDialog
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot
import java.util.Locale

enum class CatalogSubTab(val label: String) {
    PRODUCTS("Inventario General"),
    RETURNABLE("Inventario Retornable"),
    SUPPLIERS("Proveedores y Precios"),
    CLIENTS("Estructuras"),
    COMPANIES("Empresas")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CatalogsScreen(
    snapshot: ErpWorkspaceSnapshot,
    initialTab: CatalogSubTab? = null,
    onConsumeInitialTab: () -> Unit = {},
    onSaveProduct: (String?, String, String, String, String, String, Int, Double, Double, Double, String, com.kalpe.app.data.industrial.ProductIndustrialExtra?) -> Unit,
    onSaveSupplier: (String?, SupplierDirectoryInput) -> Unit,
    onSaveClient: (String?, String, ClientStructureInput) -> Unit,
    onSaveSupplierPrice: (String?, String, String, Supplier, Double, Boolean, String, String) -> Unit,
    onDeleteSupplierPrice: (String) -> Unit,
    onCreateCompany: (String, String, String, String, String, Boolean, Int, String, String, String, String, String, String, String, String, String?, List<String>?, String?, Boolean?, Boolean?, Boolean?, Int?) -> Unit,
    onUpdateCompany: (String, String, String, String, String, String, Boolean, Int, String, String, String, String?, String?, String?, String?, String?, String?, List<String>?, String?, Boolean?, Boolean?, Boolean?, Int?) -> Unit =
        { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onUploadProductMsdsPdf: (suspend (android.net.Uri) -> Result<String>)? = null,
    onSelectCompany: (String) -> Unit,
    activeCompanyInviteCode: String? = null,
    onOpenCompanyAccessCodes: () -> Unit = {},
    onSaveSpecialServiceInventoryItem: (String?, String, String, String, String, String, Double, Double, Double, SpecialInventoryStatus, String) -> Unit =
        { _, _, _, _, _, _, _, _, _, _, _ -> },
    onDeleteSpecialServiceInventoryItem: (String) -> Unit = {},
    onUpdateCustomStockCategories: (List<String>) -> Unit = {},
    onOpenImporter: (ImportEntityType) -> Unit,
    linkedMarketVendor: MarketVendor? = null,
    marketBuyerConnections: List<MarketConnection> = emptyList(),
    marketVendorLatestListingMillis: Map<String, Long> = emptyMap(),
    marketIsBusy: Boolean = false,
    onOpenMarketExplorer: () -> Unit = {},
    onPublishProductToMarket: (Product, Double, Boolean, MarketPriceMode, MarketAvailability, String) -> Unit = { _, _, _, _, _, _ -> },
    onSyncMarketConnection: (MarketConnection, Supplier) -> Unit = { _, _ -> },
    workspaceMembers: List<com.kalpe.app.data.model.WorkspaceMember> = emptyList(),
    onOpenMachinery: () -> Unit = {},
    onNotifyMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(initialTab ?: CatalogSubTab.PRODUCTS) }
    var suppliersViewMode by remember { mutableStateOf(0) } // 0 = Cartera Proveedores, 1 = Precios de Proveedores
    androidx.compose.runtime.LaunchedEffect(initialTab) {
        if (initialTab != null) {
            activeTab = initialTab
            onConsumeInitialTab()
        }
    }
    var searchQuery by remember { mutableStateOf("") }
    var stockCategoryFilter by remember { mutableStateOf(StockUnifiedCategory.ALL) }
    var returnableStatusFilter by remember { mutableStateOf<SpecialInventoryStatus?>(null) }

    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var showProductDialog by remember { mutableStateOf(false) }
    var publishingProduct by remember { mutableStateOf<Product?>(null) }
    var showCustomCategoriesDialog by remember { mutableStateOf(false) }

    var editingReturnable by remember { mutableStateOf<SpecialServiceInventoryItem?>(null) }
    var showReturnableDialog by remember { mutableStateOf(false) }
    var openReturnableAfterProductSave by remember { mutableStateOf(false) }

    var editingPrice by remember { mutableStateOf<SupplierPriceEntry?>(null) }
    var showPriceDialog by remember { mutableStateOf(false) }

    var editingSupplier by remember { mutableStateOf<Supplier?>(null) }
    var showSupplierDialog by remember { mutableStateOf(false) }

    var editingClient by remember { mutableStateOf<ClientSite?>(null) }
    var showClientDialog by remember { mutableStateOf(false) }

    var editingCompany by remember { mutableStateOf<Company?>(null) }
    var showCompanyDialog by remember { mutableStateOf(false) }

    var showUniversalExportDialog by remember { mutableStateOf(false) }
    var showSeparatedInventoryExcelDialog by remember { mutableStateOf(false) }
    var exportPreviewPayload by remember { mutableStateOf<ExportPreviewPayload?>(null) }
    var pdfTablePreview by remember { mutableStateOf<Triple<String, String, Pair<List<String>, List<List<String>>>>?>(null) }

    val companyId = snapshot.activeCompany?.id.orEmpty()
    val companyShort = snapshot.activeCompany?.shortName ?: "Empresa"
    val bcv = snapshot.settings.bcvRate
    val productsBySku = remember(snapshot.products) {
        snapshot.products.associateBy { it.sku.trim().uppercase(Locale.ROOT) }
    }

    val lowestNetBySku = remember(snapshot.supplierPrices) {
        snapshot.supplierPrices
            .groupBy { it.productSku.trim().uppercase(Locale.ROOT) }
            .mapValues { (_, list) -> list.minOfOrNull { it.netBasePriceUsd() } ?: 0.0 }
    }
    val classifiedProducts = remember(snapshot.products) {
        snapshot.products.map { it to InventoryExcelExporter.classifyStockCategory(it) }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    when (activeTab) {
                        CatalogSubTab.PRODUCTS -> { editingProduct = null; showProductDialog = true }
                        CatalogSubTab.RETURNABLE -> { editingReturnable = null; showReturnableDialog = true }
                        CatalogSubTab.SUPPLIERS -> {
                            if (suppliersViewMode == 1) {
                                if (snapshot.suppliers.isNotEmpty()) {
                                    editingPrice = null
                                    showPriceDialog = true
                                } else {
                                    onNotifyMessage("Registra al menos un proveedor primero.")
                                }
                            } else {
                                editingSupplier = null
                                showSupplierDialog = true
                            }
                        }
                        CatalogSubTab.CLIENTS -> { editingClient = null; showClientDialog = true }
                        CatalogSubTab.COMPANIES -> { editingCompany = null; showCompanyDialog = true }
                    }
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .testTag("catalog_add_fab")
                    .spotlightTarget("catalog_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Agregar registro")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.spotlightTarget("catalog_tabs_bar")
            ) {
                items(CatalogSubTab.entries) { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab; searchQuery = "" },
                        label = {
                            val labelText = if (tab == CatalogSubTab.RETURNABLE) {
                                "${tab.label} (${snapshot.specialServiceInventory.size})"
                            } else tab.label
                            Text(labelText)
                        },
                        modifier = Modifier.testTag("catalog_tab_${tab.name.lowercase()}")
                    )
                }
            }

            // Action bar ABOVE the search bar across ALL catalog tabs
            val entityForTab = when (activeTab) {
                CatalogSubTab.PRODUCTS -> ImportEntityType.PRODUCTS
                CatalogSubTab.RETURNABLE -> ImportEntityType.PRODUCTS
                CatalogSubTab.SUPPLIERS -> if (suppliersViewMode == 1) ImportEntityType.SUPPLIER_PRICES else ImportEntityType.SUPPLIERS
                CatalogSubTab.CLIENTS -> ImportEntityType.CLIENT_DOTATIONS
                CatalogSubTab.COMPANIES -> ImportEntityType.PRODUCTS
            }

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (activeTab != CatalogSubTab.COMPANIES && activeTab != CatalogSubTab.RETURNABLE) {
                    OutlinedButton(
                        onClick = { onOpenImporter(entityForTab) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("import_excel_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = "Importar archivo", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Importar", maxLines = 1, softWrap = false)
                    }
                }
                if (activeTab == CatalogSubTab.RETURNABLE) {
                    FilledTonalButton(
                        onClick = { editingReturnable = null; showReturnableDialog = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("add_returnable_item_top_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Ingresar retornable", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ingresar Retornable", maxLines = 1, softWrap = false)
                    }
                }
                FilledTonalButton(
                    onClick = { showUniversalExportDialog = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("export_catalog_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = "Exportar ${activeTab.label}", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Exportar", maxLines = 1, softWrap = false)
                }
                if (activeTab == CatalogSubTab.PRODUCTS) {
                    OutlinedButton(
                        onClick = { showCustomCategoriesDialog = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("manage_stock_categories_button")
                    ) {
                        Text("Categorías", maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = { showSeparatedInventoryExcelDialog = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("export_separated_inventories_button")
                    ) {
                        Icon(Icons.Rounded.TableChart, contentDescription = "Exportar inventarios separados por hoja", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Excel por Hojas", maxLines = 1, softWrap = false)
                    }
                }
                if (activeTab == CatalogSubTab.SUPPLIERS) {
                    FilledTonalButton(
                        onClick = onOpenMarketExplorer,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("catalog_suppliers_open_market_button")
                    ) {
                        Icon(Icons.Rounded.Storefront, contentDescription = "Explorar Kálpe Market", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Kálpe Market", maxLines = 1, softWrap = false)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Search bar cleanly BELOW Importar / Exportar buttons
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar en ${activeTab.label.lowercase()}...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("catalog_search_input")
                    .spotlightTarget("catalog_search_input")
            )

            Spacer(Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (activeTab) {
                    CatalogSubTab.PRODUCTS -> {
                        val filteredByCat = if (stockCategoryFilter == StockUnifiedCategory.ALL) {
                            classifiedProducts.map { it.first }
                        } else {
                            classifiedProducts.filter { it.second == stockCategoryFilter }.map { it.first }
                        }
                        val filtered = filteredByCat.filter {
                            SearchUtils.matchesNormalized(searchQuery, it.description, it.sku, it.category, it.specs)
                        }
                        val filteredMachinery = if (stockCategoryFilter == StockUnifiedCategory.MAQUINARIA) {
                            snapshot.machineryAssets.filter { m ->
                                SearchUtils.matchesNormalized(
                                    searchQuery,
                                    m.code,
                                    m.previousCode,
                                    m.category,
                                    m.description,
                                    m.model,
                                    m.currentLocation,
                                    m.status,
                                    m.observations
                                )
                            }
                        } else {
                            emptyList()
                        }
                        val lowStockCount = filteredByCat.count { it.belowMinimum() }
                        val totalValUsd = filteredByCat.sumOf { it.currentStock * it.averageCostUsd }

                        item(key = "stock_kpis_and_filters") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    KpiCard(
                                        title = if (stockCategoryFilter == StockUnifiedCategory.MAQUINARIA) "Flota + Stock" else "Artículos",
                                        value = "${filteredByCat.size + filteredMachinery.size}",
                                        subtitle = "Filtrados",
                                        icon = Icons.Rounded.Inventory2,
                                        accentColor = kalpeColors.navy,
                                        modifier = Modifier.weight(1f)
                                    )
                                    KpiCard(
                                        title = "Bajo Mínimo",
                                        value = "$lowStockCount",
                                        subtitle = "Alerta",
                                        icon = Icons.Rounded.WarningAmber,
                                        accentColor = if (lowStockCount > 0) kalpeColors.danger else kalpeColors.success,
                                        modifier = Modifier.weight(1f)
                                    )
                                    KpiCard(
                                        title = "Valor USD",
                                        value = formatUsd(totalValUsd),
                                        subtitle = "Existencia",
                                        icon = Icons.Rounded.AttachMoney,
                                        accentColor = kalpeColors.slate,
                                        modifier = Modifier.weight(1.25f)
                                    )
                                }
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    contentPadding = PaddingValues(vertical = 2.dp)
                                ) {
                                    items(StockUnifiedCategory.entries) { cat ->
                                        val count = when (cat) {
                                            StockUnifiedCategory.ALL -> classifiedProducts.size
                                            StockUnifiedCategory.MAQUINARIA ->
                                                classifiedProducts.count { it.second == cat } + snapshot.machineryAssets.size
                                            else -> classifiedProducts.count { it.second == cat }
                                        }
                                        FilterChip(
                                            selected = stockCategoryFilter == cat,
                                            onClick = { stockCategoryFilter = cat },
                                            label = { Text("${cat.label} ($count)", maxLines = 1) },
                                            modifier = Modifier.testTag("stock_filter_${cat.name.lowercase(Locale.ROOT)}")
                                        )
                                    }
                                }
                            }
                        }

                        if (stockCategoryFilter == StockUnifiedCategory.MAQUINARIA) {
                            item(key = "connected_machinery_fleet_banner") {
                                val opCount = snapshot.machineryAssets.count { it.statusEnum() == com.kalpe.app.data.model.MachineryStatus.OPERATIVA }
                                val repCount = snapshot.machineryAssets.count { it.statusEnum() == com.kalpe.app.data.model.MachineryStatus.POR_REPARAR }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = kalpeColors.navyContainer.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, kalpeColors.navy.copy(alpha = 0.25f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Flota de Maquinarias Conectada (${filteredMachinery.size})",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "$opCount operativas · $repCount por reparar · Sincronizada con Maquinarias",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        FilledTonalButton(
                                            onClick = onOpenMachinery,
                                            modifier = Modifier.testTag("catalog_open_machinery_button")
                                        ) {
                                            Text("Abrir Flota")
                                        }
                                    }
                                }
                            }

                            items(filteredMachinery, key = { "mach_${it.id}" }) { asset ->
                                val st = asset.statusEnum()
                                val stColors = when (st) {
                                    com.kalpe.app.data.model.MachineryStatus.OPERATIVA -> kalpeColors.successContainer to kalpeColors.success
                                    com.kalpe.app.data.model.MachineryStatus.POR_REPARAR -> kalpeColors.warningContainer to kalpeColors.warning
                                    com.kalpe.app.data.model.MachineryStatus.SIN_REPARACION -> kalpeColors.dangerContainer to kalpeColors.danger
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
                                                    text = buildString {
                                                        append(asset.code)
                                                        if (asset.previousCode.isNotBlank()) append(" · Ant: ${asset.previousCode}")
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = asset.description.ifBlank { asset.category },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            StatusPill(
                                                label = st.label,
                                                containerColor = stColors.first,
                                                contentColor = stColors.second
                                            )
                                        }
                                        Text(
                                            text = "${asset.category}${if (asset.model.isNotBlank()) " · ${asset.model}" else ""} · Cant: ${formatQty(asset.quantity)} · Ubicación: ${asset.currentLocation.ifBlank { "ALMACÉN PRINCIPAL" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (asset.observations.isNotBlank()) {
                                            Text(
                                                text = asset.observations,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (filtered.isEmpty() && filteredMachinery.isEmpty()) {
                            item {
                                ErpEmptyState(
                                    icon = Icons.Rounded.Inventory2,
                                    title = "Sin artículos en este filtro",
                                    subtitle = "Agrega productos y materiales, Uniformes Nuevos, Uniformes Usados, EPP u Oficina con el botón + o importa archivos Excel/CSV."
                                )
                            }
                        } else {
                            items(filtered, key = { it.id }) { prod ->
                                ProductCard(
                                    product = prod,
                                    bcvRate = bcv,
                                    canPublishToMarket = linkedMarketVendor != null,
                                    onPublishToMarket = { publishingProduct = prod },
                                    onEdit = { editingProduct = prod; showProductDialog = true }
                                )
                            }
                        }
                    }

                    CatalogSubTab.RETURNABLE -> {
                        val allReturnables = snapshot.specialServiceInventory
                        val filteredRet = allReturnables.filter { item ->
                            val matchesStatus = returnableStatusFilter == null || item.statusEnum() == returnableStatusFilter
                            val matchesQ = SearchUtils.matchesNormalized(searchQuery, item.code, item.name, item.category, item.notes)
                            matchesStatus && matchesQ
                        }
                        val totalUnits = allReturnables.sumOf { it.totalQuantity }
                        val availUnits = allReturnables.sumOf { it.availableQuantity }
                        val inUseUnits = (totalUnits - availUnits).coerceAtLeast(0.0)
                        val totalPoolValUsd = allReturnables.sumOf { it.totalQuantity * it.unitValueUsd }

                        item(key = "returnable_kpis_and_filters") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    KpiCard(
                                        title = "Disponibles",
                                        value = formatQty(availUnits),
                                        subtitle = "de ${formatQty(totalUnits)} unidades",
                                        icon = Icons.Rounded.Inventory2,
                                        accentColor = kalpeColors.success,
                                        modifier = Modifier.weight(1f)
                                    )
                                    KpiCard(
                                        title = "En Servicio",
                                        value = formatQty(inUseUnits),
                                        subtitle = "${allReturnables.size} artículos",
                                        icon = Icons.Rounded.LocalShipping,
                                        accentColor = if (inUseUnits > 0.0) kalpeColors.warning else kalpeColors.slate,
                                        modifier = Modifier.weight(1f)
                                    )
                                    KpiCard(
                                        title = "Valor Total",
                                        value = formatUsd(totalPoolValUsd),
                                        subtitle = "Retornable",
                                        icon = Icons.Rounded.AttachMoney,
                                        accentColor = kalpeColors.navy,
                                        modifier = Modifier.weight(1.1f)
                                    )
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    item {
                                        FilterChip(
                                            selected = returnableStatusFilter == null,
                                            onClick = { returnableStatusFilter = null },
                                            label = { Text("Todos (${allReturnables.size})") }
                                        )
                                    }
                                    items(SpecialInventoryStatus.entries) { st ->
                                        val c = allReturnables.count { it.statusEnum() == st }
                                        FilterChip(
                                            selected = returnableStatusFilter == st,
                                            onClick = { returnableStatusFilter = st },
                                            label = { Text("${st.label} ($c)") }
                                        )
                                    }
                                }
                            }
                        }

                        if (filteredRet.isEmpty()) {
                            item {
                                ErpEmptyState(
                                    icon = Icons.Rounded.Inventory2,
                                    title = "Inventario Retornable vacío",
                                    subtitle = "Ingresa aquí herramientas, andamios y artículos reutilizables previamente registrados en Inventario General, o mediante Notas de Retorno de entregas previas."
                                )
                            }
                        } else {
                            items(filteredRet, key = { it.id }) { item ->
                                val st = item.statusEnum()
                                val stColors = when (st) {
                                    SpecialInventoryStatus.DISPONIBLE -> kalpeColors.successContainer to kalpeColors.success
                                    SpecialInventoryStatus.EN_SERVICIO -> kalpeColors.warningContainer to kalpeColors.warning
                                    SpecialInventoryStatus.EN_REVISION -> kalpeColors.dangerContainer to kalpeColors.danger
                                }
                                ErpElevatedCard(
                                    accentBorderColor = stColors.second.copy(alpha = 0.4f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text(item.code, style = MaterialTheme.typography.labelMedium, color = kalpeColors.navy, fontWeight = FontWeight.Bold)
                                                    StatusPill(st.label, stColors.first, stColors.second)
                                                    StatusPill(item.category.ifBlank { "Reutilizable" }, CyanContainer, CyanSecondary)
                                                }
                                            }
                                            IconButton(onClick = { editingReturnable = item; showReturnableDialog = true }) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Editar ${item.name}")
                                            }
                                            IconButton(onClick = { onDeleteSpecialServiceInventoryItem(item.id) }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar ${item.name}", tint = kalpeColors.danger)
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Disponible: ${formatQty(item.availableQuantity)} / ${formatQty(item.totalQuantity)} ${item.uom}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (item.availableQuantity > 0.0) kalpeColors.success else kalpeColors.warning
                                            )
                                            Text(
                                                text = "Referencia: ${formatUsd(item.unitValueUsd)} / ${item.uom}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (item.notes.isNotBlank()) {
                                            Text(
                                                text = item.notes,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    CatalogSubTab.SUPPLIERS -> {
                        item(key = "suppliers_prices_subtoggle") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = suppliersViewMode == 0,
                                    onClick = { suppliersViewMode = 0; searchQuery = "" },
                                    label = { Text("Cartera (${snapshot.suppliers.size})") },
                                    modifier = Modifier.testTag("suppliers_subtab_directory")
                                )
                                FilterChip(
                                    selected = suppliersViewMode == 1,
                                    onClick = { suppliersViewMode = 1; searchQuery = "" },
                                    label = { Text("Precios de Proveedores (${snapshot.supplierPrices.size})") },
                                    modifier = Modifier.testTag("suppliers_subtab_prices")
                                )
                            }
                        }
                        if (suppliersViewMode == 1) {
                            val filteredPrices = snapshot.supplierPrices.filter {
                                SearchUtils.matchesNormalized(searchQuery, it.productDescription, it.productSku, it.supplierName, it.presentation)
                            }
                            if (filteredPrices.isEmpty()) {
                                item {
                                    ErpEmptyState(
                                        icon = Icons.Rounded.PriceChange,
                                        title = "Sin matriz de precios por proveedor",
                                        subtitle = "Importa precios en Excel, CSV, TXT o JSON o agrega uno con +."
                                    )
                                }
                            } else {
                                items(filteredPrices, key = { it.id }) { entry ->
                                    val isBest = (lowestNetBySku[entry.productSku.trim().uppercase(Locale.ROOT)] ?: Double.MAX_VALUE) >= entry.netBasePriceUsd() - 0.001
                                    SupplierPriceCard(
                                        entry = entry,
                                        isLowestForSku = isBest,
                                        bcvRate = bcv,
                                        onEdit = { editingPrice = entry; showPriceDialog = true },
                                        onDelete = { onDeleteSupplierPrice(entry.id) }
                                    )
                                }
                            }
                        } else {
                            val filtered = snapshot.suppliers.filter { sup ->
                                val contactFields = sup.parsedContacts().flatMap { listOf(it.name, it.role, it.phone, it.email) }
                                SearchUtils.matchesNormalized(
                                    searchQuery,
                                    sup.name, sup.rif, sup.category, sup.contactName,
                                    sup.corridor, sup.address, sup.phone, sup.whatsapp,
                                    sup.paymentTerms,
                                    *sup.allEmails().toTypedArray(),
                                    *contactFields.toTypedArray()
                                )
                            }
                            if (filtered.isEmpty()) {
                                item {
                                    ErpEmptyState(
                                        icon = Icons.Rounded.LocalShipping,
                                        title = "Sin proveedores",
                                        subtitle = "Registra proveedores con RIF, rubro, encargados, correos corporativos y ubicación en Maps."
                                    )
                                }
                            } else {
                                items(filtered, key = { it.id }) { sup ->
                                    val marketConn = remember(marketBuyerConnections, sup.id) {
                                        marketBuyerConnections.firstOrNull { it.localSupplierId == sup.id }
                                    }
                                    val hasMarketUpdates = remember(marketConn, marketVendorLatestListingMillis) {
                                        val c = marketConn ?: return@remember false
                                        val latest = marketVendorLatestListingMillis[c.vendorId] ?: 0L
                                        latest > c.lastSyncedAtMillis
                                    }
                                    SupplierCard(
                                        supplier = sup,
                                        marketConnection = marketConn,
                                        hasMarketUpdates = hasMarketUpdates,
                                        marketIsBusy = marketIsBusy,
                                        onSyncMarket = {
                                            if (marketConn != null) {
                                                onSyncMarketConnection(marketConn, sup)
                                            }
                                        },
                                        onEdit = { editingSupplier = sup; showSupplierDialog = true },
                                        onOpenMaps = {
                                            GeoDistanceHelper.openGoogleMapsLocation(
                                                context = context,
                                                mapsUrl = sup.mapsUrl,
                                                address = sup.address.ifBlank { "${sup.name}, Caracas, Venezuela" },
                                                lat = sup.latitude,
                                                lng = sup.longitude
                                            )
                                        },
                                        onNotify = onNotifyMessage
                                    )
                                }
                            }
                        }
                    }

                    CatalogSubTab.CLIENTS -> {
                        val filtered = snapshot.clients.filter { cli ->
                            val contactFields = cli.parsedContacts().flatMap { listOf(it.name, it.role, it.phone, it.email) }
                            SearchUtils.matchesNormalized(
                                searchQuery,
                                cli.name, cli.legalName, cli.rif, cli.address, cli.fiscalAddress,
                                cli.contactName, cli.assignedLeaderName, cli.contactPhone,
                                cli.paymentTerms,
                                *cli.allCorporateEmails().toTypedArray(),
                                *contactFields.toTypedArray()
                            )
                        }
                        if (filtered.isEmpty()) {
                            item {
                                ErpEmptyState(
                                    icon = Icons.Rounded.LocationCity,
                                    title = "Sin estructuras de clientes",
                                    subtitle = "Agrega estructuras con RIF, correos corporativos, encargados, líder asignado, plantilla y perfil de uniformes."
                                )
                            }
                        } else {
                            items(filtered, key = { it.id }) { client ->
                                ClientCard(
                                    client = client,
                                    productsBySku = productsBySku,
                                    onEdit = { editingClient = client; showClientDialog = true },
                                    onOpenMaps = {
                                        GeoDistanceHelper.openGoogleMapsLocation(
                                            context = context,
                                            mapsUrl = client.mapsUrl,
                                            address = client.address.ifBlank { "${client.name}, Venezuela" },
                                            lat = client.latitude,
                                            lng = client.longitude
                                        )
                                    },
                                    onNotify = onNotifyMessage
                                )
                            }
                        }
                    }

                    CatalogSubTab.COMPANIES -> {
                        val filtered = snapshot.companies.filter {
                            SearchUtils.matchesNormalized(searchQuery, it.name, it.shortName, it.rif, it.fiscalAddress)
                        }
                        val activeCompList = filtered.filter { it.id == companyId }
                        val otherCompList = filtered.filter { it.id != companyId }
                        if (activeCompList.isNotEmpty()) {
                            item(key = "active_company_section_header") {
                                Text(
                                    text = "Empresa Activa",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            items(activeCompList, key = { it.id }) { comp ->
                                CompanyCard(
                                    company = comp,
                                    active = true,
                                    activeAccessCode = activeCompanyInviteCode,
                                    onOpenAccessCodes = onOpenCompanyAccessCodes,
                                    onActivate = { onSelectCompany(comp.id) },
                                    onEdit = { editingCompany = comp; showCompanyDialog = true },
                                    onOpenMaps = {
                                        GeoDistanceHelper.openGoogleMapsLocation(
                                            context = context,
                                            mapsUrl = comp.mapsUrl,
                                            address = comp.fiscalAddress,
                                            lat = comp.latitude,
                                            lng = comp.longitude
                                        )
                                    }
                                )
                            }
                        }
                        if (otherCompList.isNotEmpty()) {
                            item(key = "other_companies_section_header") {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(top = 6.dp)
                                ) {
                                    Text(
                                        text = "Otras Empresas del Proyecto (${otherCompList.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Sus datos y códigos están aislados. Al pulsar Activar se pedirá confirmación antes de cambiar.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            items(otherCompList, key = { it.id }) { comp ->
                                CompanyCard(
                                    company = comp,
                                    active = false,
                                    activeAccessCode = null,
                                    onOpenAccessCodes = {},
                                    onActivate = { onSelectCompany(comp.id) },
                                    onEdit = { editingCompany = comp; showCompanyDialog = true },
                                    onOpenMaps = {
                                        GeoDistanceHelper.openGoogleMapsLocation(
                                            context = context,
                                            mapsUrl = comp.mapsUrl,
                                            address = comp.fiscalAddress,
                                            lat = comp.latitude,
                                            lng = comp.longitude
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

    if (showProductDialog) {
        ProductEditorDialog(
            existing = editingProduct,
            existingProducts = snapshot.products,
            customCategories = snapshot.settings.customStockCategories,
            onUploadMsdsPdf = onUploadProductMsdsPdf,
            onDismiss = {
                showProductDialog = false
                openReturnableAfterProductSave = false
            },
            onSave = { sku, cat, desc, uom, iva, cost, minStk, initStk, specs, indExtra ->
                onSaveProduct(editingProduct?.id, companyId, sku, cat, desc, uom, iva, cost, minStk, initStk, specs, indExtra)
                showProductDialog = false
                if (openReturnableAfterProductSave) {
                    openReturnableAfterProductSave = false
                    editingReturnable = null
                    showReturnableDialog = true
                    onNotifyMessage("Artículo registrado en Inventario. Ya puedes seleccionarlo en Inventario Retornable.")
                }
            }
        )
    }

    if (showCustomCategoriesDialog) {
        CustomCategoriesManagerDialog(
            title = "Categorías de Inventario General",
            subtitle = "Crea, edita o elimina categorías personalizadas con prefijo propio para generar correlativos SKU automáticos.",
            baseCategories = InventoryCorrelativeHelper.BASE_STOCK_CATEGORIES,
            initialCustomRaw = snapshot.settings.customStockCategories,
            onDismiss = { showCustomCategoriesDialog = false },
            onSave = { nextList ->
                onUpdateCustomStockCategories(nextList)
                showCustomCategoriesDialog = false
            }
        )
    }

    if (showReturnableDialog) {
        ReturnableInventoryItemDialog(
            existing = editingReturnable,
            existingItems = snapshot.specialServiceInventory,
            registeredProducts = snapshot.products,
            onRegisterNewProductInCatalog = {
                showReturnableDialog = false
                editingProduct = null
                openReturnableAfterProductSave = true
                showProductDialog = true
            },
            onDismiss = {
                showReturnableDialog = false
                editingReturnable = null
            },
            onSave = { id, code, name, cat, uom, tot, avail, unitVal, st, notes ->
                onSaveSpecialServiceInventoryItem(id, companyId, code, name, cat, uom, tot, avail, unitVal, st, notes)
                showReturnableDialog = false
                editingReturnable = null
            }
        )
    }

    if (showPriceDialog && snapshot.suppliers.isNotEmpty()) {
        SupplierPriceEditorDialog(
            existing = editingPrice,
            products = snapshot.products,
            suppliers = snapshot.suppliers,
            onDismiss = { showPriceDialog = false },
            onSave = { sku, desc, sup, price, incIva, pres, notes ->
                onSaveSupplierPrice(editingPrice?.id, sku, desc, sup, price, incIva, pres, notes)
                showPriceDialog = false
            }
        )
    }

    if (showSupplierDialog) {
        SupplierEditorDialog(
            existing = editingSupplier,
            onDismiss = { showSupplierDialog = false },
            onSave = { payload ->
                onSaveSupplier(editingSupplier?.id, payload)
                showSupplierDialog = false
            }
        )
    }

    if (showClientDialog) {
        ClientEditorDialog(
            existing = editingClient,
            products = snapshot.products,
            workers = snapshot.workers,
            workspaceMembers = workspaceMembers,
            onDismiss = { showClientDialog = false },
            onSave = { payload ->
                onSaveClient(editingClient?.id, companyId, payload)
                showClientDialog = false
            }
        )
    }

    if (showCompanyDialog) {
        CompanyCreateDialog(
            existing = editingCompany,
            onDismiss = {
                showCompanyDialog = false
                editingCompany = null
            },
            onCreate = { name, short, rif, addr, mapsUrl, agent, pct, wh, pOc, pNe, logoB64, hNote, fNote, dIntro, mIntro, prof, mods, posSub, posKds, posBom, posNeg, posPaper ->
                val target = editingCompany
                if (target == null) {
                    onCreateCompany(name, short, rif, addr, mapsUrl, agent, pct, wh, pOc, pNe, logoB64, hNote, fNote, dIntro, mIntro, prof, mods, posSub, posKds, posBom, posNeg, posPaper)
                } else {
                    onUpdateCompany(target.id, name, short, rif, addr, mapsUrl, agent, pct, wh, pOc, pNe, logoB64, hNote, fNote, dIntro, mIntro, prof, mods, posSub, posKds, posBom, posNeg, posPaper)
                }
                showCompanyDialog = false
                editingCompany = null
            }
        )
    }

    if (showUniversalExportDialog) {
        val exportProducts = if (stockCategoryFilter == StockUnifiedCategory.ALL) {
            snapshot.products
        } else {
            snapshot.products.filter { InventoryExcelExporter.classifyStockCategory(it) == stockCategoryFilter }
        }
        val (headers, rows) = when (activeTab) {
            CatalogSubTab.PRODUCTS -> UniversalExporter.productsTable(exportProducts)
            CatalogSubTab.RETURNABLE -> listOf("Código", "Nombre", "Categoría", "Unidad de Medida", "Disponible", "Total", "Valor USD", "Estado", "Notas") to
                snapshot.specialServiceInventory.map {
                    listOf(
                        it.code, it.name, it.category, it.uom,
                        formatQty(it.availableQuantity), formatQty(it.totalQuantity),
                        String.format(Locale.US, "%.2f", it.unitValueUsd),
                        it.statusEnum().label, it.notes
                    )
                }
            CatalogSubTab.SUPPLIERS -> if (suppliersViewMode == 1) {
                UniversalExporter.supplierPricesTable(snapshot.supplierPrices)
            } else {
                UniversalExporter.suppliersTable(snapshot.suppliers)
            }
            CatalogSubTab.CLIENTS -> UniversalExporter.clientsTable(snapshot.clients)
            CatalogSubTab.COMPANIES -> UniversalExporter.companiesTable(snapshot.companies)
        }
        val catLabel = if (activeTab == CatalogSubTab.PRODUCTS && stockCategoryFilter != StockUnifiedCategory.ALL) " (${stockCategoryFilter.label})" else ""
        val title = "${activeTab.label}$catLabel — $companyShort"
        val subtitle = "Tasa BCV: Bs. ${String.format(Locale.US, "%.2f", bcv)} • ${rows.size} registros"
        val baseName = "${activeTab.name}_${if (activeTab == CatalogSubTab.PRODUCTS) stockCategoryFilter.name else ""}_${companyShort}".replace(Regex("[^a-zA-Z0-9_\\-]"), "_")

        ExportFormatDialog(
            title = "Exportar ${activeTab.label}",
            subtitle = "Elige el formato para previsualizar $companyShort (${activeTab.label}) antes de guardar o compartir:",
            onDismiss = { showUniversalExportDialog = false },
            onPreview = { format ->
                showUniversalExportDialog = false
                if (format == com.kalpe.app.data.exporter.ExportFormat.PDF) {
                    pdfTablePreview = Triple(title, baseName, headers to rows)
                } else {
                    val bytes = UniversalExporter.buildExportBytes(
                        format = format,
                        title = title,
                        subtitle = subtitle,
                        company = snapshot.activeCompany,
                        headers = headers,
                        rows = rows,
                        context = context
                    )
                    exportPreviewPayload = ExportPreviewPayload(
                        title = title,
                        subtitle = subtitle,
                        fileName = "$baseName.${format.ext}",
                        mimeType = format.mimeType,
                        bytes = bytes,
                        sheets = listOf(ExportPreviewSheet(activeTab.label, headers, rows)),
                        rawTextPreview = if (format == com.kalpe.app.data.exporter.ExportFormat.JSON || format == com.kalpe.app.data.exporter.ExportFormat.TXT) {
                            bytes.toString(Charsets.UTF_8).take(14_000)
                        } else null,
                        onShare = {
                            runCatching {
                                UniversalExporter.shareBytes(
                                    context = context,
                                    bytes = bytes,
                                    fileBaseName = baseName,
                                    format = format,
                                    chooserTitle = "Compartir ${activeTab.label}"
                                )
                            }.onFailure { err ->
                                onNotifyMessage(err.localizedMessage ?: "No se pudo compartir el archivo.")
                            }
                        }
                    )
                }
            }
        )
    }

    exportPreviewPayload?.let { payload ->
        ExportPreviewDialog(
            title = payload.title,
            subtitle = payload.subtitle,
            fileName = payload.fileName,
            mimeType = payload.mimeType,
            bytes = payload.bytes,
            sheets = payload.sheets,
            rawTextPreview = payload.rawTextPreview,
            onShare = payload.onShare,
            onNotify = onNotifyMessage,
            onDismiss = { exportPreviewPayload = null }
        )
    }

    pdfTablePreview?.let { (docTitle, baseName, table) ->
        val comp = snapshot.activeCompany
        PdfPreviewDialog(
            documentTitle = docTitle,
            fileName = "$baseName.pdf",
            shareSubject = docTitle,
            initialOverrides = com.kalpe.app.data.model.PdfTextOverrides(
                title = docTitle,
                subtitle = "Tasa BCV: Bs. ${String.format(Locale.US, "%.2f", bcv)} • ${table.second.size} registros",
                headerNote = comp?.pdfHeaderNote.orEmpty(),
                footerNote = comp?.pdfFooterNote.orEmpty()
            ),
            buildPdf = { ov ->
                com.kalpe.app.data.pdf.DepartmentPdfGenerator.buildGenericTablePdf(
                    title = ov?.title?.ifBlank { docTitle } ?: docTitle,
                    subtitle = ov?.subtitle?.ifBlank { "${table.second.size} registros" } ?: "${table.second.size} registros",
                    company = comp,
                    headers = table.first,
                    rows = table.second,
                    context = context,
                    overrides = ov
                )
            },
            onNotify = onNotifyMessage,
            onDismiss = { pdfTablePreview = null }
        )
    }

    if (showSeparatedInventoryExcelDialog) {
        InventoryExportDialog(
            snapshot = snapshot,
            onDismiss = { showSeparatedInventoryExcelDialog = false },
            onResultMessage = onNotifyMessage
        )
    }

    val pubProd = publishingProduct
    if (pubProd != null && linkedMarketVendor != null) {
        PublishProductToMarketDialog(
            product = pubProd,
            vendor = linkedMarketVendor,
            isBusy = marketIsBusy,
            onDismiss = { publishingProduct = null },
            onPublish = { priceUsd, incIva, mode, avail, validUntil ->
                onPublishProductToMarket(pubProd, priceUsd, incIva, mode, avail, validUntil)
                publishingProduct = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProductCard(
    product: Product,
    bcvRate: Double,
    canPublishToMarket: Boolean = false,
    onPublishToMarket: () -> Unit = {},
    onEdit: () -> Unit
) {
    val critical = product.belowMinimum()
    val stockCat = remember(product) { InventoryExcelExporter.classifyStockCategory(product) }
    val catColors = when (stockCat) {
        StockUnifiedCategory.UNIFORMES_UN24 -> kalpeColors.slateContainer to kalpeColors.slate
        StockUnifiedCategory.UNIFORMES_UM24 -> kalpeColors.warningContainer to kalpeColors.warning
        StockUnifiedCategory.EPP -> kalpeColors.navyContainer to kalpeColors.navy
        StockUnifiedCategory.OFICINA -> kalpeColors.successContainer to kalpeColors.success
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    ErpElevatedCard(
        accentBorderColor = if (critical) CrimsonDanger.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = product.description,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(product.sku, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        StatusPill(product.category.ifBlank { stockCat.storedCategory }, catColors.first, catColors.second)
                        if (product.ivaPercent == 0) {
                            StatusPill("Exento", CyanContainer, CyanSecondary)
                        }
                        if (product.requiresBatchControl) {
                            StatusPill("Lote FEFO", kalpeColors.navyContainer, kalpeColors.navy)
                        }
                        if (product.requiresColdChain) {
                            StatusPill("Frío", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                        if (product.msdsUrl.isNotBlank()) {
                            StatusPill("MSDS PDF", kalpeColors.successContainer, kalpeColors.success)
                        }
                    }
                }
                if (canPublishToMarket) {
                    IconButton(
                        onClick = onPublishToMarket,
                        modifier = Modifier.testTag("publish_product_market_${product.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storefront,
                            contentDescription = "Publicar ${product.description} en Kálpe Market",
                            tint = kalpeColors.slate
                        )
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Editar ítem")
                }
            }
            if (product.specs.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(product.specs, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${formatUsd(product.averageCostUsd)} / ${product.uom}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = formatBs(product.averageCostUsd, bcvRate),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    label = "Stock: ${formatQty(product.currentStock)} ${product.uom} (Mín ${formatQty(product.minStock)})",
                    containerColor = if (critical) kalpeColors.dangerContainer else kalpeColors.successContainer,
                    contentColor = if (critical) kalpeColors.danger else kalpeColors.success
                )
            }
        }
    }
}

@Composable
private fun SupplierPriceCard(
    entry: SupplierPriceEntry,
    isLowestForSku: Boolean,
    bcvRate: Double,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val netBase = entry.netBasePriceUsd()
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (isLowestForSku) EmeraldSuccess.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.productDescription.ifBlank { entry.productSku },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(entry.productSku, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        if (isLowestForSku) {
                            StatusPill("Mejor Precio", EmeraldContainer, EmeraldSuccess)
                        }
                        StatusPill(
                            label = if (entry.includesIva) "Inc. IVA" else "+ IVA",
                            containerColor = kalpeColors.slateContainer,
                            contentColor = kalpeColors.slate
                        )
                    }
                    Text(
                        text = "Proveedor: ${entry.supplierName} • ${entry.presentation}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Editar precio")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar precio", tint = kalpeColors.danger)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Base neta: ${formatUsd(netBase)} (${formatBs(netBase, bcvRate)})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Lista: ${formatUsd(entry.unitPriceUsd)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SupplierCard(
    supplier: Supplier,
    marketConnection: MarketConnection? = null,
    hasMarketUpdates: Boolean = false,
    marketIsBusy: Boolean = false,
    onSyncMarket: () -> Unit = {},
    onEdit: () -> Unit,
    onOpenMaps: () -> Unit,
    onNotify: (String) -> Unit = {}
) {
    val parsedContacts = remember(supplier.contacts) { supplier.parsedContacts() }
    val allEmails = remember(supplier.emails, supplier.contacts) { supplier.allEmails() }
    val primaryContact = remember(supplier.contactName, supplier.contacts) { supplier.primaryContactName() }
    val primaryPhone = remember(supplier.phone, supplier.whatsapp, supplier.contacts) { supplier.primaryPhone() }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (hasMarketUpdates) kalpeColors.warning.copy(alpha = 0.55f)
            else if (marketConnection != null) kalpeColors.success.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(supplier.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = listOf(supplier.rif, supplier.paymentTerms, primaryPhone).filter { it.isNotBlank() }.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (primaryContact.isNotBlank() || parsedContacts.isNotEmpty()) {
                        val extra = if (parsedContacts.size > 1) " (+${parsedContacts.size - 1} más)" else ""
                        Text(
                            text = "Encargado: ${primaryContact.ifBlank { parsedContacts.first().name }}$extra",
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.navy,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (supplier.address.isNotBlank()) {
                        Text(supplier.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (allEmails.isNotEmpty()) {
                        Text(
                            text = "Correos (${allEmails.size}): ${allEmails.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.slate,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (supplier.bankDetails.isNotBlank()) {
                        Text(
                            text = "Banco: ${supplier.bankDetails}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Editar proveedor")
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (supplier.category.isNotBlank()) {
                    StatusPill(
                        label = supplier.category,
                        containerColor = kalpeColors.navyContainer,
                        contentColor = kalpeColors.navy
                    )
                }
                val mode = supplier.logisticsEnum()
                StatusPill(
                    label = when (mode) {
                        LogisticsMode.DELIVERY_GRATIS -> "Delivery Gratis ≥ ${formatUsd(supplier.minOrderUsd)}"
                        LogisticsMode.FLETE_FIJO -> "Flete ${formatUsd(supplier.fixedFreightUsd)}"
                        LogisticsMode.RETIRO_PROPIO -> "Retiro Propio"
                    },
                    containerColor = if (mode == LogisticsMode.DELIVERY_GRATIS) kalpeColors.successContainer else kalpeColors.warningContainer,
                    contentColor = if (mode == LogisticsMode.DELIVERY_GRATIS) kalpeColors.success else kalpeColors.warning
                )
                if (supplier.corridor.isNotBlank()) {
                    StatusPill(
                        label = "${supplier.corridor} (${formatQty(supplier.distanceKm)} km)",
                        containerColor = kalpeColors.slateContainer,
                        contentColor = kalpeColors.slate
                    )
                }
                if (marketConnection != null) {
                    StatusPill(
                        label = "Kálpe Market",
                        containerColor = kalpeColors.successContainer,
                        contentColor = kalpeColors.success
                    )
                }
                if (hasMarketUpdates) {
                    StatusPill(
                        label = "Precios actualizados en Market",
                        containerColor = kalpeColors.warningContainer,
                        contentColor = kalpeColors.warning
                    )
                }
            }
            DirectoryQuickActionRow(
                phone = primaryPhone,
                whatsapp = supplier.whatsapp.ifBlank { primaryPhone },
                emails = allEmails,
                rif = supplier.rif,
                mapsUrl = supplier.mapsUrl,
                address = supplier.address.ifBlank { "${supplier.name}, Venezuela" },
                entityLabel = supplier.name,
                onNotify = onNotify
            )
            if (marketConnection != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    FilledTonalButton(
                        onClick = onSyncMarket,
                        enabled = !marketIsBusy,
                        modifier = Modifier.testTag("sync_supplier_market_${supplier.id}")
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (hasMarketUpdates) "Sincronizar precios nuevos" else "Sincronizar precios Market")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClientCard(
    client: ClientSite,
    productsBySku: Map<String, Product>,
    onEdit: () -> Unit,
    onOpenMaps: () -> Unit,
    onNotify: (String) -> Unit = {}
) {
    val parsedContacts = remember(client.contacts) { client.parsedContacts() }
    val allEmails = remember(client.corporateEmails, client.contacts) { client.allCorporateEmails() }
    val primaryContact = remember(client.contactName, client.contacts) { client.primaryContactName() }
    val primaryPhone = remember(client.contactPhone, client.contacts) { client.primaryPhone() }
    val readableDotation = remember(client.dotationSummary, productsBySku) {
        if (client.dotationSummary.isBlank()) ""
        else if (!client.dotationSummary.contains(":")) client.dotationSummary
        else client.dotationSummary.split(',').mapNotNull { token ->
            val parts = token.trim().split(':')
            if (parts.size == 2) {
                val sku = parts[0].trim().uppercase(Locale.ROOT)
                val qty = parts[1].trim()
                val desc = productsBySku[sku]?.description ?: sku
                "$desc (x$qty)"
            } else token.trim().takeIf { it.isNotBlank() }
        }.joinToString(" • ")
    }
    val resolvedPt = remember(client.id, client.latitude, client.longitude, client.mapsUrl, client.address, client.name) {
        GeoDistanceHelper.resolveCoordinates(
            explicitLat = client.latitude,
            explicitLng = client.longitude,
            mapsUrl = client.mapsUrl,
            address = client.address,
            name = client.name
        )
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (client.active) MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
            else kalpeColors.danger.copy(alpha = 0.35f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(client.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
                        StatusPill(
                            label = if (client.active) "Activa" else "Inactiva",
                            containerColor = if (client.active) kalpeColors.successContainer else kalpeColors.dangerContainer,
                            contentColor = if (client.active) kalpeColors.success else kalpeColors.danger
                        )
                    }
                    if (client.legalName.isNotBlank() || client.rif.isNotBlank()) {
                        Text(
                            text = listOf(client.legalName, client.rif.takeIf { it.isNotBlank() }?.let { "RIF $it" }.orEmpty())
                                .filter { it.isNotBlank() }.joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.navy,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = listOf(client.address, primaryContact, primaryPhone)
                            .filter { it.isNotBlank() }.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (parsedContacts.size > 1) {
                        Text(
                            text = "Encargados (${parsedContacts.size}): ${parsedContacts.joinToString(", ") { c -> if (c.role.isNotBlank()) "${c.name} (${c.role})" else c.name }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (allEmails.isNotEmpty()) {
                        Text(
                            text = "Correos (${allEmails.size}): ${allEmails.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.slate,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Editar estructura")
                }
            }
            if (client.paymentTerms.isNotBlank()) {
                StatusPill(
                    label = "Condición: ${client.paymentTerms}",
                    containerColor = kalpeColors.slateContainer,
                    contentColor = kalpeColors.slate
                )
            }
            DirectoryQuickActionRow(
                phone = primaryPhone,
                emails = allEmails,
                rif = client.rif,
                mapsUrl = client.mapsUrl,
                address = client.address.ifBlank { client.fiscalAddress.ifBlank { "${client.name}, Venezuela" } },
                entityLabel = client.name,
                onNotify = onNotify
            )

            // Estructura operational badges: Leader, Headcount, Uniform/EPP frequency, Distance
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (client.assignedLeaderName.isNotBlank()) {
                    StatusPill(
                        label = "Líder: ${client.assignedLeaderName}",
                        containerColor = kalpeColors.navyContainer,
                        contentColor = kalpeColors.navy
                    )
                }
                if (client.totalStaffCount() > 0) {
                    StatusPill(
                        label = "${client.operatorCount} Op • ${client.utilityCount} Ut • ${client.vacationerCount} Vac",
                        containerColor = kalpeColors.successContainer,
                        contentColor = kalpeColors.success
                    )
                }
                if (client.eppFrequency.isNotBlank()) {
                    StatusPill(
                        label = "EPP: ${client.eppFrequency}",
                        containerColor = kalpeColors.warningContainer,
                        contentColor = kalpeColors.warning
                    )
                }
                if (resolvedPt.hasValidCoords()) {
                    StatusPill(
                        label = "GPS verificado",
                        containerColor = kalpeColors.slateContainer,
                        contentColor = kalpeColors.slate
                    )
                } else if (client.mapsUrl.isNotBlank()) {
                    StatusPill(
                        label = "Pin Maps guardado",
                        containerColor = kalpeColors.slateContainer,
                        contentColor = kalpeColors.slate
                    )
                }
                StatusPill(
                    label = "${client.workStartTime}-${client.workEndTime} • ${if (client.isInterdiario) "Interdiario" else client.workDaysPattern}",
                    containerColor = kalpeColors.navyContainer.copy(alpha = 0.7f),
                    contentColor = kalpeColors.navy
                )
            }

            if (client.uniformType.isNotBlank()) {
                Text(
                    text = "Uniforme: ${client.uniformType}" + if (client.eppProfileNotes.isNotBlank()) " • ${client.eppProfileNotes}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (readableDotation.isNotBlank()) {
                Text(
                    text = "Dotación: $readableDotation",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CompanyCard(
    company: Company,
    active: Boolean,
    activeAccessCode: String? = null,
    onOpenAccessCodes: () -> Unit = {},
    onActivate: () -> Unit,
    onEdit: () -> Unit,
    onOpenMaps: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (active) 1.5.dp else 1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CompanyLogoBadge(
                    companyName = company.shortName.ifBlank { company.name },
                    size = 42.dp,
                    company = company
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(company.shortName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(company.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("RIF ${company.rif} • ${company.warehouseName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (active) {
                    StatusPill("Activa", kalpeColors.successContainer, kalpeColors.success)
                } else {
                    TextButton(
                        onClick = onActivate,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("activate_company_${company.id}")
                    ) { Text("Activar") }
                }
                if (company.mapsUrl.isNotBlank() || company.fiscalAddress.isNotBlank() || GeoDistanceHelper.hasValidCoords(company.latitude, company.longitude)) {
                    IconButton(onClick = onOpenMaps) {
                        Icon(Icons.Rounded.Map, contentDescription = "Abrir empresa en Google Maps", tint = kalpeColors.slate)
                    }
                }
                if (active) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("edit_company_${company.id}")
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Editar empresa ${company.shortName}")
                    }
                }
            }
            if (company.fiscalAddress.isNotBlank()) {
                Text(
                    text = company.fiscalAddress,
                    style = MaterialTheme.typography.labelSmall,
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
                StatusPill(
                    label = if (company.withholdingAgent) {
                        "Agente de Retención IVA (${company.withholdingPercent}%)"
                    } else {
                        "NO Agente de Retención (0%)"
                    },
                    containerColor = if (company.withholdingAgent) kalpeColors.slateContainer else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (company.withholdingAgent) kalpeColors.slate else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Prefijos: ${company.prefixOc} / ${company.prefixNe}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (active) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        label = if (!activeAccessCode.isNullOrBlank()) {
                            "Código: $activeAccessCode"
                        } else {
                            "Sin código de acceso"
                        },
                        containerColor = if (!activeAccessCode.isNullOrBlank()) kalpeColors.successContainer else kalpeColors.warningContainer,
                        contentColor = if (!activeAccessCode.isNullOrBlank()) kalpeColors.success else kalpeColors.warning
                    )
                    FilledTonalButton(
                        onClick = onOpenAccessCodes,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("active_company_access_code_button")
                    ) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Código y QR")
                    }
                }
            }
        }
    }
}
