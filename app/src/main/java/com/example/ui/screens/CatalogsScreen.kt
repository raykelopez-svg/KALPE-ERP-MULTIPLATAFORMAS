package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.UploadFile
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
import com.example.data.exporter.ExportFormat
import com.example.data.exporter.UniversalExporter
import com.example.data.importer.ImportEntityType
import com.example.data.model.ClientSite
import com.example.data.model.Company
import com.example.data.model.LogisticsMode
import com.example.data.model.Product
import com.example.data.model.Supplier
import com.example.data.model.SupplierPriceEntry
import com.example.data.pdf.ErpPdfGenerator
import com.example.ui.components.CompanyLogoBadge
import com.example.ui.components.ErpEmptyState
import com.example.ui.components.ExportFormatDialog
import com.example.ui.components.InventoryExportDialog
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
import com.example.data.util.GeoDistanceHelper
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.viewmodel.ErpWorkspaceSnapshot
import java.util.Locale

private enum class CatalogSubTab(val label: String) {
    PRODUCTS("Productos"),
    PRICES("Precios Prov."),
    SUPPLIERS("Proveedores"),
    CLIENTS("Estructuras"),
    COMPANIES("Empresas")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CatalogsScreen(
    snapshot: ErpWorkspaceSnapshot,
    onSaveProduct: (String?, String, String, String, String, String, Int, Double, Double, Double, String) -> Unit,
    onSaveSupplier: (String?, String, String, String, Boolean, Double, LogisticsMode, Double, String, Double, Int, String, List<String>, String, String) -> Unit,
    onSaveClient: (String?, String, ClientStructureInput) -> Unit,
    onSaveSupplierPrice: (String?, String, String, Supplier, Double, Boolean, String, String) -> Unit,
    onDeleteSupplierPrice: (String) -> Unit,
    onCreateCompany: (String, String, String, String, Boolean, Int, String, String, String, String, String, String, String, String) -> Unit,
    onUpdateCompany: (String, String, String, String, String, Boolean, Int, String, String, String, String?, String?, String?, String?, String?) -> Unit =
        { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onSelectCompany: (String) -> Unit,
    onOpenImporter: (ImportEntityType) -> Unit,
    onNotifyMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(CatalogSubTab.PRODUCTS) }
    var searchQuery by remember { mutableStateOf("") }

    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var showProductDialog by remember { mutableStateOf(false) }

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
    var pendingExportBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingExportLabel by remember { mutableStateOf("Archivo") }
    val saveExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val bytes = pendingExportBytes
        pendingExportBytes = null
        if (uri != null && bytes != null) {
            ErpPdfGenerator.writeBytesToUri(context, uri, bytes)
                .onSuccess { onNotifyMessage("$pendingExportLabel guardado correctamente.") }
                .onFailure { onNotifyMessage(it.localizedMessage ?: "No se pudo guardar el archivo.") }
        }
    }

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

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    when (activeTab) {
                        CatalogSubTab.PRODUCTS -> { editingProduct = null; showProductDialog = true }
                        CatalogSubTab.PRICES -> {
                            if (snapshot.suppliers.isNotEmpty()) {
                                editingPrice = null
                                showPriceDialog = true
                            } else {
                                onNotifyMessage("Registra al menos un proveedor primero.")
                            }
                        }
                        CatalogSubTab.SUPPLIERS -> { editingSupplier = null; showSupplierDialog = true }
                        CatalogSubTab.CLIENTS -> { editingClient = null; showClientDialog = true }
                        CatalogSubTab.COMPANIES -> { editingCompany = null; showCompanyDialog = true }
                    }
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("catalog_add_fab")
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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(CatalogSubTab.entries) { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab; searchQuery = "" },
                        label = { Text(tab.label) },
                        modifier = Modifier.testTag("catalog_tab_${tab.name.lowercase()}")
                    )
                }
            }

            // Action bar ABOVE the search bar across ALL 5 catalog tabs
            val entityForTab = when (activeTab) {
                CatalogSubTab.PRODUCTS -> ImportEntityType.PRODUCTS
                CatalogSubTab.PRICES -> ImportEntityType.SUPPLIER_PRICES
                CatalogSubTab.SUPPLIERS -> ImportEntityType.SUPPLIERS
                CatalogSubTab.CLIENTS -> ImportEntityType.CLIENT_DOTATIONS
                CatalogSubTab.COMPANIES -> ImportEntityType.PRODUCTS
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (activeTab != CatalogSubTab.COMPANIES) {
                    OutlinedButton(
                        onClick = { onOpenImporter(entityForTab) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_excel_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = "Importar archivo", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Importar")
                    }
                }
                FilledTonalButton(
                    onClick = { showUniversalExportDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_catalog_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = "Exportar ${activeTab.label}", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Exportar")
                }
                if (activeTab == CatalogSubTab.PRODUCTS) {
                    OutlinedButton(
                        onClick = { showSeparatedInventoryExcelDialog = true },
                        modifier = Modifier.testTag("export_separated_inventories_button")
                    ) {
                        Icon(Icons.Rounded.TableChart, contentDescription = "Exportar por empresa", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Por Empresa")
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
            )

            Spacer(Modifier.height(8.dp))

            val q = searchQuery.trim().lowercase(Locale.ROOT)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (activeTab) {
                    CatalogSubTab.PRODUCTS -> {
                        val filtered = snapshot.products.filter {
                            q.isEmpty() || it.description.lowercase(Locale.ROOT).contains(q) ||
                                it.sku.lowercase(Locale.ROOT).contains(q) ||
                                it.category.lowercase(Locale.ROOT).contains(q)
                        }
                        if (filtered.isEmpty()) {
                            item {
                                ErpEmptyState(
                                    icon = Icons.Rounded.Inventory2,
                                    title = "Sin productos encontrados",
                                    subtitle = "Agrega productos con + o importa archivos Excel, CSV, TXT o JSON."
                                )
                            }
                        } else {
                            items(filtered, key = { it.id }) { prod ->
                                ProductCard(
                                    product = prod,
                                    bcvRate = bcv,
                                    onEdit = { editingProduct = prod; showProductDialog = true }
                                )
                            }
                        }
                    }

                    CatalogSubTab.PRICES -> {
                        val filtered = snapshot.supplierPrices.filter {
                            q.isEmpty() || it.productDescription.lowercase(Locale.ROOT).contains(q) ||
                                it.productSku.lowercase(Locale.ROOT).contains(q) ||
                                it.supplierName.lowercase(Locale.ROOT).contains(q)
                        }
                        if (filtered.isEmpty()) {
                            item {
                                ErpEmptyState(
                                    icon = Icons.Rounded.PriceChange,
                                    title = "Sin matriz de precios por proveedor",
                                    subtitle = "Importa precios en Excel, CSV, TXT o JSON o agrega uno con +."
                                )
                            }
                        } else {
                            items(filtered, key = { it.id }) { entry ->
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
                    }

                    CatalogSubTab.SUPPLIERS -> {
                        val filtered = snapshot.suppliers.filter {
                            q.isEmpty() || it.name.lowercase(Locale.ROOT).contains(q) ||
                                it.rif.lowercase(Locale.ROOT).contains(q) ||
                                it.corridor.lowercase(Locale.ROOT).contains(q) ||
                                it.address.lowercase(Locale.ROOT).contains(q)
                        }
                        if (filtered.isEmpty()) {
                            item {
                                ErpEmptyState(
                                    icon = Icons.Rounded.LocalShipping,
                                    title = "Sin proveedores",
                                    subtitle = "Registra proveedores con dirección, enlace Google Maps y corredor vial."
                                )
                            }
                        } else {
                            items(filtered, key = { it.id }) { sup ->
                                SupplierCard(
                                    supplier = sup,
                                    onEdit = { editingSupplier = sup; showSupplierDialog = true },
                                    onOpenMaps = { openGoogleMapsLocation(context, sup.mapsUrl, sup.address, sup.name) }
                                )
                            }
                        }
                    }

                    CatalogSubTab.CLIENTS -> {
                        val filtered = snapshot.clients.filter {
                            q.isEmpty() || it.name.lowercase(Locale.ROOT).contains(q) ||
                                it.address.lowercase(Locale.ROOT).contains(q) ||
                                it.contactName.lowercase(Locale.ROOT).contains(q)
                        }
                        if (filtered.isEmpty()) {
                            item {
                                ErpEmptyState(
                                    icon = Icons.Rounded.LocationCity,
                                    title = "Sin estructuras de clientes",
                                    subtitle = "Agrega estructuras con dirección, líder asignado, plantilla de operarios/utilities/vacacionistas y perfil de uniformes."
                                )
                            }
                        } else {
                            items(filtered, key = { it.id }) { client ->
                                ClientCard(
                                    client = client,
                                    productsBySku = productsBySku,
                                    onEdit = { editingClient = client; showClientDialog = true },
                                    onOpenMaps = { openGoogleMapsLocation(context, client.mapsUrl, client.address, client.name) }
                                )
                            }
                        }
                    }

                    CatalogSubTab.COMPANIES -> {
                        val filtered = snapshot.companies.filter {
                            q.isEmpty() || it.name.lowercase(Locale.ROOT).contains(q) ||
                                it.shortName.lowercase(Locale.ROOT).contains(q) ||
                                it.rif.lowercase(Locale.ROOT).contains(q)
                        }
                        items(filtered, key = { it.id }) { comp ->
                            CompanyCard(
                                company = comp,
                                active = comp.id == companyId,
                                onActivate = { onSelectCompany(comp.id) },
                                onEdit = { editingCompany = comp; showCompanyDialog = true }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showProductDialog) {
        ProductEditorDialog(
            existing = editingProduct,
            onDismiss = { showProductDialog = false },
            onSave = { sku, cat, desc, uom, iva, cost, minStk, initStk, specs ->
                onSaveProduct(editingProduct?.id, companyId, sku, cat, desc, uom, iva, cost, minStk, initStk, specs)
                showProductDialog = false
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
            onSave = { name, rif, terms, incIva, minOrd, mode, freight, corridor, km, mins, phone, emails, addr, maps ->
                onSaveSupplier(editingSupplier?.id, name, rif, terms, incIva, minOrd, mode, freight, corridor, km, mins, phone, emails, addr, maps)
                showSupplierDialog = false
            }
        )
    }

    if (showClientDialog) {
        ClientEditorDialog(
            existing = editingClient,
            products = snapshot.products,
            workers = snapshot.workers,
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
            onCreate = { name, short, rif, addr, agent, pct, wh, pOc, pNe, logoB64, hNote, fNote, dIntro, mIntro ->
                val target = editingCompany
                if (target == null) {
                    onCreateCompany(name, short, rif, addr, agent, pct, wh, pOc, pNe, logoB64, hNote, fNote, dIntro, mIntro)
                } else {
                    onUpdateCompany(target.id, name, short, rif, addr, agent, pct, wh, pOc, pNe, logoB64, hNote, fNote, dIntro, mIntro)
                }
                showCompanyDialog = false
                editingCompany = null
            }
        )
    }

    if (showUniversalExportDialog) {
        fun buildCatalogExport(format: ExportFormat): Pair<String, ByteArray> {
            val (headers, rows) = when (activeTab) {
                CatalogSubTab.PRODUCTS -> UniversalExporter.productsTable(snapshot.products)
                CatalogSubTab.PRICES -> UniversalExporter.supplierPricesTable(snapshot.supplierPrices)
                CatalogSubTab.SUPPLIERS -> UniversalExporter.suppliersTable(snapshot.suppliers)
                CatalogSubTab.CLIENTS -> UniversalExporter.clientsTable(snapshot.clients)
                CatalogSubTab.COMPANIES -> UniversalExporter.companiesTable(snapshot.companies)
            }
            val title = "${activeTab.label} — $companyShort"
            val subtitle = "Tasa BCV: Bs. ${String.format(Locale.US, "%.2f", bcv)} • ${rows.size} registros"
            val bytes = UniversalExporter.buildExportBytes(
                format = format,
                title = title,
                subtitle = subtitle,
                company = snapshot.activeCompany,
                headers = headers,
                rows = rows,
                context = context
            )
            val baseName = "${activeTab.name}_${companyShort}".replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            return baseName to bytes
        }

        ExportFormatDialog(
            title = "Exportar ${activeTab.label}",
            subtitle = "Elige el formato de exportación para $companyShort (${activeTab.label}):",
            onDismiss = { showUniversalExportDialog = false },
            onExportSave = { format ->
                showUniversalExportDialog = false
                val (baseName, bytes) = buildCatalogExport(format)
                pendingExportBytes = bytes
                pendingExportLabel = "${activeTab.label} (${format.label})"
                saveExportLauncher.launch("$baseName.${format.ext}")
            },
            onExportShare = { format ->
                showUniversalExportDialog = false
                val (baseName, bytes) = buildCatalogExport(format)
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

    if (showSeparatedInventoryExcelDialog) {
        InventoryExportDialog(
            snapshot = snapshot,
            onDismiss = { showSeparatedInventoryExcelDialog = false },
            onResultMessage = onNotifyMessage
        )
    }
}

@Composable
private fun ProductCard(product: Product, bcvRate: Double, onEdit: () -> Unit) {
    val critical = product.belowMinimum()
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (critical) CrimsonDanger.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(product.sku, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        StatusPill(product.category, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                        if (product.ivaPercent == 0) {
                            StatusPill("Exento", CyanContainer, CyanSecondary)
                        }
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Editar producto")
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
                    containerColor = if (critical) CrimsonContainer else EmeraldContainer,
                    contentColor = if (critical) CrimsonDanger else EmeraldSuccess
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
                            containerColor = CyanContainer,
                            contentColor = CyanSecondary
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
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar precio", tint = CrimsonDanger)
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
    onEdit: () -> Unit,
    onOpenMaps: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(supplier.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("${supplier.rif} • ${supplier.paymentTerms} • ${supplier.phone}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (supplier.address.isNotBlank()) {
                        Text(supplier.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (supplier.allEmails().isNotEmpty()) {
                        Text(
                            text = "Correos (${supplier.allEmails().size}): ${supplier.allEmails().joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (supplier.mapsUrl.isNotBlank() || supplier.address.isNotBlank()) {
                    IconButton(onClick = onOpenMaps) {
                        Icon(Icons.Rounded.Map, contentDescription = "Abrir proveedor en Google Maps", tint = CyanSecondary)
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Editar proveedor")
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val mode = supplier.logisticsEnum()
                StatusPill(
                    label = when (mode) {
                        LogisticsMode.DELIVERY_GRATIS -> "Delivery Gratis ≥ ${formatUsd(supplier.minOrderUsd)}"
                        LogisticsMode.FLETE_FIJO -> "Flete ${formatUsd(supplier.fixedFreightUsd)}"
                        LogisticsMode.RETIRO_PROPIO -> "Retiro Propio"
                    },
                    containerColor = if (mode == LogisticsMode.DELIVERY_GRATIS) EmeraldContainer else AmberContainer,
                    contentColor = if (mode == LogisticsMode.DELIVERY_GRATIS) EmeraldSuccess else AmberTertiary
                )
                if (supplier.corridor.isNotBlank()) {
                    StatusPill(
                        label = "${supplier.corridor} (${formatQty(supplier.distanceKm)} km)",
                        containerColor = CyanContainer,
                        contentColor = CyanSecondary
                    )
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
    onOpenMaps: () -> Unit
) {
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
    val routeMetrics = remember(client.id, client.latitude, client.longitude, client.mapsUrl, client.address, client.name) {
        val pt = GeoDistanceHelper.resolveCoordinates(
            explicitLat = client.latitude,
            explicitLng = client.longitude,
            mapsUrl = client.mapsUrl,
            address = client.address,
            name = client.name
        )
        GeoDistanceHelper.calculateRoute(GeoDistanceHelper.DEFAULT_BASE_POINT, pt)
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (client.active) MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
            else CrimsonDanger.copy(alpha = 0.35f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(client.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
                        StatusPill(
                            label = if (client.active) "Activa" else "Inactiva",
                            containerColor = if (client.active) EmeraldContainer else CrimsonContainer,
                            contentColor = if (client.active) EmeraldSuccess else CrimsonDanger
                        )
                    }
                    Text(
                        text = listOf(client.address, client.contactName, client.contactPhone)
                            .filter { it.isNotBlank() }.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (client.mapsUrl.isNotBlank() || client.address.isNotBlank()) {
                    IconButton(onClick = onOpenMaps) {
                        Icon(Icons.Rounded.Map, contentDescription = "Abrir estructura en Google Maps", tint = CyanSecondary)
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Editar estructura")
                }
            }

            // Estructura operational badges: Leader, Headcount, Uniform/EPP frequency, Distance
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (client.assignedLeaderName.isNotBlank()) {
                    StatusPill(
                        label = "Líder: ${client.assignedLeaderName}",
                        containerColor = NavyContainer,
                        contentColor = NavyPrimary
                    )
                }
                if (client.totalStaffCount() > 0) {
                    StatusPill(
                        label = "${client.operatorCount} Op • ${client.utilityCount} Ut • ${client.vacationerCount} Vac",
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldSuccess
                    )
                }
                if (client.eppFrequency.isNotBlank()) {
                    StatusPill(
                        label = "EPP: ${client.eppFrequency}",
                        containerColor = AmberContainer,
                        contentColor = AmberTertiary
                    )
                }
                StatusPill(
                    label = "${routeMetrics.distanceKm} km (~${routeMetrics.estimatedMinutes}m)",
                    containerColor = CyanContainer,
                    contentColor = CyanSecondary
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
    onActivate: () -> Unit,
    onEdit: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (active) 1.5.dp else 1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    StatusPill("Activa", EmeraldContainer, EmeraldSuccess)
                } else {
                    TextButton(onClick = onActivate) { Text("Activar") }
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("edit_company_${company.id}")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Editar empresa ${company.shortName}")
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
                        "Agente Ret. IVA (${company.withholdingPercent}%)"
                    } else {
                        "NO Agente de Retención (0%)"
                    },
                    containerColor = if (company.withholdingAgent) CyanContainer else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (company.withholdingAgent) CyanSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Prefijos: ${company.prefixOc} / ${company.prefixNe}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
