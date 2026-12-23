package com.kalpe.app.ui.screens

import com.kalpe.app.ui.theme.kalpeColors
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.kalpe.app.ui.components.ErpLocationSelectorCard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.DirectoryContact
import com.kalpe.app.data.model.LogisticsMode
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.Supplier
import com.kalpe.app.data.model.SupplierPriceEntry
import com.kalpe.app.data.model.Worker
import com.kalpe.app.data.util.GeoDistanceHelper
import com.kalpe.app.ui.components.CompanyBrandHelper
import com.kalpe.app.ui.components.CompanyLogoBadge
import com.kalpe.app.ui.components.CorporateEmailsEditor
import com.kalpe.app.ui.components.DirectoryContactsEditor
import com.kalpe.app.ui.components.formatQty
import com.kalpe.app.ui.theme.CrimsonDanger
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.util.Locale

import com.kalpe.app.data.util.SearchUtils

data class ClientStructureInput(
    val name: String,
    val address: String,
    val contactName: String,
    val contactPhone: String,
    val dotationSummary: String,
    val mapsUrl: String,
    val active: Boolean,
    val latitude: Double,
    val longitude: Double,
    val assignedLeaderWorkerId: String,
    val assignedLeaderName: String,
    val assignedLeaderUid: String = "",
    val operatorCount: Int,
    val utilityCount: Int,
    val vacationerCount: Int,
    val uniformType: String,
    val eppFrequency: String,
    val eppProfileNotes: String,
    val workStartTime: String = "07:00",
    val workEndTime: String = "16:00",
    val workDaysPattern: String = "Lun-Vie",
    val isInterdiario: Boolean = false,
    val visitDurationMinutes: Int = 60,
    val rif: String = "",
    val legalName: String = "",
    val fiscalAddress: String = "",
    val corporateEmails: List<String> = emptyList(),
    val contacts: List<DirectoryContact> = emptyList(),
    val paymentTerms: String = "",
    val commercialNotes: String = "",
    val salesChannel: String = "",
    val priceListId: String = "",
    val routeZone: String = "",
    val visitDays: List<String> = emptyList(),
    val assignedSellerName: String = "",
    val creditLimitUsd: Double = 0.0,
    val creditDays: Int = 0,
    val currentBalanceUsd: Double = 0.0,
    val creditBlocked: Boolean = false
)

data class SupplierDirectoryInput(
    val name: String,
    val rif: String,
    val paymentTerms: String,
    val pricesIncludeIva: Boolean,
    val minOrderUsd: Double,
    val logisticsMode: LogisticsMode,
    val fixedFreightUsd: Double,
    val corridor: String,
    val distanceKm: Double,
    val travelMinutes: Int,
    val phone: String,
    val emails: List<String>,
    val address: String,
    val mapsUrl: String,
    val latitude: Double,
    val longitude: Double,
    val contactName: String = "",
    val whatsapp: String = "",
    val category: String = "",
    val bankDetails: String = "",
    val notes: String = "",
    val contacts: List<DirectoryContact> = emptyList()
)

internal fun openGoogleMapsLocation(context: Context, mapsUrl: String, address: String, label: String) {
    com.kalpe.app.data.util.GeoDistanceHelper.openGoogleMapsLocation(
        context = context,
        mapsUrl = mapsUrl,
        address = address.ifBlank { label }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProductEditorDialog(
    existing: Product?,
    existingProducts: List<Product> = emptyList(),
    customCategories: List<String> = emptyList(),
    onUploadMsdsPdf: (suspend (Uri) -> Result<String>)? = null,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Int, Double, Double, Double, String, com.kalpe.app.data.industrial.ProductIndustrialExtra?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allCategoryDefs = remember(customCategories) {
        com.kalpe.app.data.util.InventoryCorrelativeHelper.allStockCategories(customCategories)
    }
    var category by remember { mutableStateOf(existing?.category?.ifBlank { "Productos y Materiales" } ?: "Productos y Materiales") }
    var skuManuallyEdited by remember { mutableStateOf(existing != null) }
    var sku by remember {
        mutableStateOf(
            existing?.sku?.takeIf { it.isNotBlank() }
                ?: com.kalpe.app.data.util.InventoryCorrelativeHelper.suggestNextSku("Productos y Materiales", existingProducts, customCategories)
        )
    }
    var desc by remember { mutableStateOf(existing?.description ?: "") }
    var uom by remember { mutableStateOf(existing?.uom ?: "UND") }
    var iva16 by remember { mutableStateOf((existing?.ivaPercent ?: 16) == 16) }
    var cost by remember { mutableStateOf(existing?.averageCostUsd?.toString() ?: "") }
    var minStock by remember { mutableStateOf(existing?.minStock?.toString() ?: "10") }
    var initStock by remember { mutableStateOf(existing?.currentStock?.toString() ?: "0") }
    var specs by remember { mutableStateOf(existing?.specs ?: "") }
    var sizeHint by remember { mutableStateOf("") }

    var showIndustrialSection by remember {
        mutableStateOf(
            existing != null && (
                existing.itemClass.isNotBlank() ||
                    existing.purchaseUom.isNotBlank() ||
                    existing.salesUom.isNotBlank() ||
                    existing.requiresBatchControl ||
                    existing.requiresColdChain ||
                    existing.msdsUrl.isNotBlank() ||
                    existing.hazardClass.isNotBlank()
                )
        )
    }
    var itemClass by remember { mutableStateOf(existing?.itemClass ?: "") }
    var baseUom by remember { mutableStateOf(existing?.baseUom ?: "") }
    var purchaseUom by remember { mutableStateOf(existing?.purchaseUom ?: "") }
    var purchaseFactor by remember { mutableStateOf((existing?.purchaseToBaseFactor ?: 1.0).toString()) }
    var salesUom by remember { mutableStateOf(existing?.salesUom ?: "") }
    var salesFactor by remember { mutableStateOf((existing?.salesToBaseFactor ?: 1.0).toString()) }
    var unitWeightKg by remember { mutableStateOf((existing?.unitWeightKg ?: 0.0).toString()) }
    var requiresBatch by remember { mutableStateOf(existing?.requiresBatchControl ?: false) }
    var requiresColdChain by remember { mutableStateOf(existing?.requiresColdChain ?: false) }
    var hazardClass by remember { mutableStateOf(existing?.hazardClass ?: "") }
    var sanitaryRegNo by remember { mutableStateOf(existing?.sanitaryRegNo ?: "") }
    var msdsUrl by remember { mutableStateOf(existing?.msdsUrl ?: "") }
    var isUploadingMsds by remember { mutableStateOf(false) }

    val msdsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && onUploadMsdsPdf != null) {
            scope.launch {
                isUploadingMsds = true
                onUploadMsdsPdf(uri).onSuccess { url ->
                    msdsUrl = url
                }
                isUploadingMsds = false
            }
        }
    }

    val isUniformCat = category.contains("uniforme", ignoreCase = true) ||
        category.contains("UNIFN", ignoreCase = true) ||
        category.contains("UNIFU", ignoreCase = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nuevo Artículo de Inventario" else "Editar Artículo de Inventario") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(desc, { desc = it }, label = { Text("Descripción *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = sku,
                        onValueChange = {
                            sku = it.uppercase(Locale.ROOT)
                            skuManuallyEdited = true
                        },
                        label = { Text("Código SKU * (Automático)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    if (existing == null) {
                        TextButton(
                            onClick = {
                                sku = com.kalpe.app.data.util.InventoryCorrelativeHelper.suggestNextSku(category, existingProducts, customCategories)
                                skuManuallyEdited = false
                            }
                        ) {
                            Text("Automático")
                        }
                    }
                }
                Text("Clasificación / Almacén (genera prefijo automático)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    allCategoryDefs.forEach { def ->
                        val stored = when (def.prefix) {
                            "UNIFN" -> "Uniformes Nuevos"
                            "UNIFU" -> "Uniformes Usados"
                            "OFI" -> "Oficina"
                            else -> def.name
                        }
                        FilterChip(
                            selected = category.equals(stored, ignoreCase = true) || category.equals(def.name, ignoreCase = true),
                            onClick = {
                                category = stored
                                if (!skuManuallyEdited && existing == null) {
                                    sku = com.kalpe.app.data.util.InventoryCorrelativeHelper.suggestNextSku(stored, existingProducts, customCategories)
                                }
                            },
                            label = { Text("${def.prefix} • ${def.name}", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("product_cat_chip_${def.prefix.lowercase(Locale.ROOT)}")
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = { nextCat ->
                            category = nextCat.take(60)
                            if (!skuManuallyEdited && existing == null && nextCat.trim().length >= 2) {
                                sku = com.kalpe.app.data.util.InventoryCorrelativeHelper.suggestNextSku(nextCat, existingProducts, customCategories)
                            }
                        },
                        label = { Text("Rubro o Categoría") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(uom, { uom = it }, label = { Text("Unidad") }, singleLine = true, modifier = Modifier.weight(0.7f))
                }
                if (isUniformCat) {
                    OutlinedTextField(
                        value = sizeHint,
                        onValueChange = { sizeHint = it },
                        label = { Text("Talla o Condición (ejemplo: Talla L)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(cost, { cost = it }, label = { Text("Costo USD") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(minStock, { minStock = it }, label = { Text("Stock Mínimo") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                if (existing == null) {
                    OutlinedTextField(initStock, { initStock = it }, label = { Text("Stock Inicial") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(specs, { specs = it }, label = { Text("Especificaciones, Talla o Estado") }, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = iva16, onCheckedChange = { iva16 = it })
                    Text("Aplica IVA 16%")
                }

                OutlinedButton(
                    onClick = { showIndustrialSection = !showIndustrialSection },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Control Industrial, UOM y Seguridad", modifier = Modifier.weight(1f))
                    Icon(if (showIndustrialSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                }
                if (showIndustrialSection) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("INSUMO", "MATERIA_PRIMA", "SEMI_ELABORADO", "PRODUCTO_TERMINADO", "ENVASE_RETORNABLE").forEach { cls ->
                            FilterChip(selected = itemClass == cls, onClick = { itemClass = if (itemClass == cls) "" else cls }, label = { Text(cls, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                    OutlinedTextField(baseUom, { baseUom = it.uppercase(Locale.ROOT) }, label = { Text("UOM Base (ej. KG, L, ML)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(purchaseUom, { purchaseUom = it.uppercase(Locale.ROOT) }, label = { Text("UOM Compra") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(purchaseFactor, { purchaseFactor = it }, label = { Text("Factor Base") }, singleLine = true, modifier = Modifier.weight(0.8f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(salesUom, { salesUom = it.uppercase(Locale.ROOT) }, label = { Text("UOM Venta") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(salesFactor, { salesFactor = it }, label = { Text("Factor Base") }, singleLine = true, modifier = Modifier.weight(0.8f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(unitWeightKg, { unitWeightKg = it }, label = { Text("Peso kg/UOM Base") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(sanitaryRegNo, { sanitaryRegNo = it }, label = { Text("Reg. Sanitario") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("GENERAL", "ACIDOS", "ALCALINOS_CLORADOS", "INFLAMABLES", "OXIDANTES", "ALIMENTOS").forEach { haz ->
                            FilterChip(selected = hazardClass == haz, onClick = { hazardClass = if (hazardClass == haz) "" else haz }, label = { Text("Riesgo: $haz", style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = requiresBatch, onCheckedChange = { requiresBatch = it })
                        Text("Control obligatorio por Lote / FEFO")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = requiresColdChain, onCheckedChange = { requiresColdChain = it })
                        Text("Requiere Cadena de Frío")
                    }
                    if (onUploadMsdsPdf != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = { msdsLauncher.launch(arrayOf("application/pdf")) },
                                enabled = !isUploadingMsds,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text(if (isUploadingMsds) "Subiendo MSDS..." else if (msdsUrl.isNotBlank()) "Cambiar Hoja MSDS PDF" else "Subir Hoja MSDS (PDF)")
                            }
                            if (msdsUrl.isNotBlank()) {
                                TextButton(onClick = {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(msdsUrl))) }
                                }) { Text("Ver") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val tag = when {
                        category.contains("usad", ignoreCase = true) || category.contains("UNIFU", ignoreCase = true) -> "USADO"
                        category.contains("uniforme", ignoreCase = true) || category.contains("UNIFN", ignoreCase = true) -> "NUEVO"
                        else -> ""
                    }
                    val mergedSpecs = buildList {
                        if (tag.isNotBlank() && !specs.contains(tag, ignoreCase = true)) add(tag)
                        if (sizeHint.isNotBlank() && !specs.contains(sizeHint.trim(), ignoreCase = true)) add(sizeHint.trim())
                        if (specs.isNotBlank()) add(specs.trim())
                    }.joinToString(" | ").take(200)
                    val extra = if (showIndustrialSection || existing?.requiresBatchControl == true || existing?.msdsUrl?.isNotBlank() == true) {
                        com.kalpe.app.data.industrial.ProductIndustrialExtra(
                            itemClass = itemClass,
                            baseUom = baseUom,
                            purchaseUom = purchaseUom,
                            purchaseToBaseFactor = purchaseFactor.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0001) ?: 1.0,
                            salesUom = salesUom,
                            salesToBaseFactor = salesFactor.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0001) ?: 1.0,
                            unitWeightKg = unitWeightKg.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                            requiresBatchControl = requiresBatch,
                            requiresColdChain = requiresColdChain,
                            msdsUrl = msdsUrl,
                            hazardClass = hazardClass,
                            sanitaryRegNo = sanitaryRegNo
                        )
                    } else null
                    onSave(
                        sku, category.trim().take(60).ifBlank { "Productos y Materiales" }, desc, uom,
                        if (iva16) 16 else 0,
                        cost.replace(',', '.').toDoubleOrNull() ?: 0.0,
                        minStock.replace(',', '.').toDoubleOrNull() ?: 0.0,
                        initStock.replace(',', '.').toDoubleOrNull() ?: 0.0,
                        mergedSpecs,
                        extra
                    )
                },
                enabled = sku.isNotBlank() && desc.trim().length >= 2 && !isUploadingMsds
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
internal fun SupplierPriceEditorDialog(
    existing: SupplierPriceEntry?,
    products: List<Product>,
    suppliers: List<Supplier>,
    onDismiss: () -> Unit,
    onSave: (String, String, Supplier, Double, Boolean, String, String) -> Unit
) {
    var sku by remember { mutableStateOf(existing?.productSku ?: products.firstOrNull()?.sku.orEmpty()) }
    var desc by remember { mutableStateOf(existing?.productDescription ?: products.firstOrNull()?.description.orEmpty()) }
    var selectedSupplier by remember {
        mutableStateOf(suppliers.firstOrNull { it.id == existing?.supplierId } ?: suppliers.first())
    }
    var productSearch by remember { mutableStateOf("") }
    var prodMenuExpanded by remember { mutableStateOf(false) }
    var supMenuExpanded by remember { mutableStateOf(false) }
    var priceText by remember { mutableStateOf(existing?.unitPriceUsd?.toString() ?: "") }
    var includesIva by remember { mutableStateOf(existing?.includesIva ?: selectedSupplier.pricesIncludeIva) }
    var presentation by remember { mutableStateOf(existing?.presentation ?: products.firstOrNull()?.uom ?: "UND") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    val matchingProducts = remember(products, productSearch) {
        products.filter {
            SearchUtils.matchesNormalized(productSearch, it.description, it.sku, it.category)
        }.take(40)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nuevo Precio Proveedor" else "Editar Precio Proveedor") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (products.isNotEmpty()) {
                    OutlinedTextField(
                        value = productSearch,
                        onValueChange = { productSearch = it },
                        label = { Text("Filtrar producto por descripción") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(onClick = { prodMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (desc.isNotBlank()) "$desc ($sku)" else "Seleccionar producto...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    DropdownMenu(expanded = prodMenuExpanded, onDismissRequest = { prodMenuExpanded = false }) {
                        matchingProducts.forEach { prod ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(prod.description, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("Código ${prod.sku} • ${prod.uom}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                },
                                onClick = {
                                    sku = prod.sku
                                    desc = prod.description
                                    presentation = prod.uom
                                    prodMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(desc, { desc = it }, label = { Text("Descripción del Producto *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(sku, { sku = it }, label = { Text("Código SKU *") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                OutlinedButton(onClick = { supMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Proveedor: ${selectedSupplier.name}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                DropdownMenu(expanded = supMenuExpanded, onDismissRequest = { supMenuExpanded = false }) {
                    suppliers.forEach { sup ->
                        DropdownMenuItem(
                            text = { Text(sup.name) },
                            onClick = {
                                selectedSupplier = sup
                                includesIva = sup.pricesIncludeIva
                                supMenuExpanded = false
                            }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(priceText, { priceText = it }, label = { Text("Precio USD *") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(presentation, { presentation = it }, label = { Text("Presentación") }, singleLine = true, modifier = Modifier.weight(0.8f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = includesIva, onCheckedChange = { includesIva = it })
                    Text("El precio ya incluye IVA 16%")
                }
                OutlinedTextField(notes, { notes = it }, label = { Text("Notas / Vigencia") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            val parsedPrice = priceText.replace(',', '.').toDoubleOrNull()
            Button(
                onClick = { onSave(sku, desc, selectedSupplier, parsedPrice ?: 0.0, includesIva, presentation, notes) },
                enabled = sku.isNotBlank() && parsedPrice != null && parsedPrice >= 0.0
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SupplierEditorDialog(
    existing: Supplier?,
    onDismiss: () -> Unit,
    onSave: (SupplierDirectoryInput) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var rif by remember { mutableStateOf(existing?.rif ?: "J-") }
    var category by remember { mutableStateOf(existing?.category ?: "") }
    var terms by remember { mutableStateOf(existing?.paymentTerms ?: "Contado") }
    var incIva by remember { mutableStateOf(existing?.pricesIncludeIva ?: false) }
    var minOrd by remember { mutableStateOf(existing?.minOrderUsd?.toString() ?: "150") }
    var mode by remember { mutableStateOf(existing?.logisticsEnum() ?: LogisticsMode.DELIVERY_GRATIS) }
    var freight by remember { mutableStateOf(existing?.fixedFreightUsd?.toString() ?: "0") }
    var corridor by remember { mutableStateOf(existing?.corridor ?: "") }
    var km by remember { mutableStateOf(existing?.distanceKm?.toString() ?: "10") }
    var mins by remember { mutableStateOf(existing?.travelMinutes?.toString() ?: "30") }
    var contactName by remember { mutableStateOf(existing?.contactName ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var whatsapp by remember { mutableStateOf(existing?.whatsapp ?: "") }
    var bankDetails by remember { mutableStateOf(existing?.bankDetails ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var emailsList by remember(existing?.id) {
        mutableStateOf(existing?.allEmails() ?: emptyList())
    }
    var contactsList by remember(existing?.id) {
        mutableStateOf(existing?.parsedContacts() ?: emptyList())
    }
    var address by remember { mutableStateOf(existing?.address ?: "") }
    var mapsUrl by remember { mutableStateOf(existing?.mapsUrl ?: "") }
    var pickedLat by remember { mutableStateOf(existing?.latitude ?: 0.0) }
    var pickedLng by remember { mutableStateOf(existing?.longitude ?: 0.0) }
    val resolvedGeo = remember(name, address, mapsUrl, pickedLat, pickedLng) {
        GeoDistanceHelper.resolveCoordinates(
            explicitLat = pickedLat,
            explicitLng = pickedLng,
            mapsUrl = mapsUrl,
            address = address,
            name = name
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nuevo Proveedor" else "Editar Proveedor") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(name, { name = it }, label = { Text("Razón Social *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(rif, { rif = it }, label = { Text("RIF *") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(terms, { terms = it }, label = { Text("Condición pago") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Categoría / Rubro (Ej. Químicos, EPP, Ferretería)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("supplier_category_input")
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Dirección escrita") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = mapsUrl,
                    onValueChange = { mapsUrl = it },
                    label = { Text("Enlace Google Maps o lat,lng (opcional)") },
                    placeholder = { Text("https://maps.google.com/... o 10.49,-66.85") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                ErpLocationSelectorCard(
                    address = address,
                    mapsUrl = mapsUrl,
                    latitude = resolvedGeo.latitude,
                    longitude = resolvedGeo.longitude,
                    entityName = name.ifBlank { "Proveedor" },
                    onUpdateLocation = { newAddr, newUrl, lat, lng ->
                        if (newAddr != null) address = newAddr
                        mapsUrl = newUrl
                        pickedLat = lat
                        pickedLng = lng
                    }
                )
                if (mapsUrl.isNotBlank() || address.isNotBlank() || name.isNotBlank()) {
                    TextButton(
                        onClick = {
                            GeoDistanceHelper.openGoogleMapsLocation(
                                context = context,
                                mapsUrl = mapsUrl,
                                address = address.ifBlank { "${name.ifBlank { "Proveedor" }}, Venezuela" },
                                lat = resolvedGeo.latitude,
                                lng = resolvedGeo.longitude
                            )
                        }
                    ) {
                        Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Abrir en Google Maps")
                    }
                }
                HorizontalDivider()
                Text("Cartera Comercial y Contactos", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = kalpeColors.navy)
                OutlinedTextField(
                    value = contactName,
                    onValueChange = { contactName = it },
                    label = { Text("Encargado principal (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("supplier_contact_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(phone, { phone = it }, label = { Text("Teléfono") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(whatsapp, { whatsapp = it }, label = { Text("WhatsApp") }, singleLine = true, modifier = Modifier.weight(1f).testTag("supplier_whatsapp_input"))
                }
                CorporateEmailsEditor(
                    title = "Correos del Proveedor (pagos, retenciones y pedidos)",
                    emails = emailsList,
                    onEmailsChange = { emailsList = it },
                    testTagPrefix = "supplier_email"
                )
                DirectoryContactsEditor(
                    title = "Encargados del Proveedor",
                    contacts = contactsList,
                    onContactsChange = { contactsList = it },
                    testTagPrefix = "supplier_contact"
                )
                OutlinedTextField(
                    value = bankDetails,
                    onValueChange = { bankDetails = it },
                    label = { Text("Datos bancarios / Pago móvil (opcional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("supplier_bank_input")
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones comerciales (opcional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("supplier_notes_input")
                )
                HorizontalDivider()
                Text("Modalidad Logística", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LogisticsMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = { Text(m.label.substringBefore(" ")) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(minOrd, { minOrd = it }, label = { Text("Mínimo ($)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(freight, { freight = it }, label = { Text("Flete ($)") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(corridor, { corridor = it }, label = { Text("Corredor Vial") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(km, { km = it }, label = { Text("Dist. km") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(mins, { mins = it }, label = { Text("Tiempo min") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = incIva, onCheckedChange = { incIva = it })
                    Text("Precios incluyen IVA")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val primaryFromList = contactsList.firstOrNull { it.isPrimary } ?: contactsList.firstOrNull()
                    val finalEmails = (emailsList + contactsList.map { it.email })
                        .map { it.trim().lowercase(Locale.ROOT) }
                        .filter { it.contains("@") }
                        .distinct()
                    onSave(
                        SupplierDirectoryInput(
                            name = name.trim(),
                            rif = rif.trim(),
                            paymentTerms = terms.trim(),
                            pricesIncludeIva = incIva,
                            minOrderUsd = minOrd.replace(',', '.').toDoubleOrNull() ?: 0.0,
                            logisticsMode = mode,
                            fixedFreightUsd = freight.replace(',', '.').toDoubleOrNull() ?: 0.0,
                            corridor = corridor.trim(),
                            distanceKm = km.replace(',', '.').toDoubleOrNull() ?: 0.0,
                            travelMinutes = mins.toIntOrNull() ?: 0,
                            phone = phone.trim().ifBlank { primaryFromList?.phone.orEmpty() },
                            emails = finalEmails,
                            address = address.trim(),
                            mapsUrl = mapsUrl.trim(),
                            latitude = resolvedGeo.latitude,
                            longitude = resolvedGeo.longitude,
                            contactName = contactName.trim().ifBlank { primaryFromList?.name.orEmpty() },
                            whatsapp = whatsapp.trim().ifBlank { phone.trim() },
                            category = category.trim(),
                            bankDetails = bankDetails.trim(),
                            notes = notes.trim(),
                            contacts = contactsList
                        )
                    )
                },
                enabled = name.trim().length >= 2 && rif.trim().length >= 4
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClientEditorDialog(
    existing: ClientSite?,
    products: List<Product>,
    workers: List<Worker> = emptyList(),
    workspaceMembers: List<com.kalpe.app.data.model.WorkspaceMember> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (ClientStructureInput) -> Unit
) {
    val context = LocalContext.current
    val productsBySku = remember(products) { products.associateBy { it.sku.trim().uppercase(Locale.ROOT) } }
    // Strict Leader filter: exclude Operario, Operario de Mantenimiento, Operario Integral, Utility, Vacacionista
    val activeLeaders = remember(workers) {
        workers.filter { it.isActive() && it.isLeaderOrSupervisor() }.sortedBy { it.fullName }
    }

    var name by remember { mutableStateOf(existing?.name ?: "") }
    var address by remember { mutableStateOf(existing?.address ?: "") }
    var mapsUrl by remember { mutableStateOf(existing?.mapsUrl ?: "") }
    var pickedLat by remember { mutableStateOf(existing?.latitude ?: 0.0) }
    var pickedLng by remember { mutableStateOf(existing?.longitude ?: 0.0) }
    var contact by remember { mutableStateOf(existing?.contactName ?: "") }
    var phone by remember { mutableStateOf(existing?.contactPhone ?: "") }
    var rif by remember { mutableStateOf(existing?.rif ?: "") }
    var legalName by remember { mutableStateOf(existing?.legalName ?: "") }
    var fiscalAddress by remember { mutableStateOf(existing?.fiscalAddress ?: "") }
    var paymentTerms by remember { mutableStateOf(existing?.paymentTerms ?: "") }
    var commercialNotes by remember { mutableStateOf(existing?.commercialNotes ?: "") }
    var showDsdCredit by remember {
        mutableStateOf(
            !existing?.salesChannel.isNullOrBlank() ||
                !existing?.routeZone.isNullOrBlank() ||
                (existing?.creditLimitUsd ?: 0.0) > 0.0
        )
    }
    var salesChannel by remember { mutableStateOf(existing?.salesChannel ?: "") }
    var routeZone by remember { mutableStateOf(existing?.routeZone ?: "") }
    var visitDaysCsv by remember { mutableStateOf(existing?.visitDays?.joinToString(", ") ?: "") }
    var assignedSellerName by remember { mutableStateOf(existing?.assignedSellerName ?: "") }
    var creditLimitText by remember { mutableStateOf((existing?.creditLimitUsd ?: 0.0).takeIf { it > 0 }?.toString() ?: "") }
    var creditDaysText by remember { mutableStateOf((existing?.creditDays ?: 0).takeIf { it > 0 }?.toString() ?: "") }
    var creditBlocked by remember { mutableStateOf(existing?.creditBlocked ?: false) }
    var corporateEmails by remember(existing?.id) {
        mutableStateOf(existing?.allCorporateEmails() ?: emptyList())
    }
    var directoryContacts by remember(existing?.id) {
        mutableStateOf(existing?.parsedContacts() ?: emptyList())
    }
    var active by remember { mutableStateOf(existing?.active ?: true) }

    // Estructura fields: Hired Project Leader, headcounts, shift schedule, uniform & EPP profile
    var selectedLeader by remember {
        mutableStateOf(
            activeLeaders.firstOrNull {
                (existing?.assignedLeaderWorkerId?.isNotBlank() == true && it.id == existing.assignedLeaderWorkerId) ||
                    (existing?.assignedLeaderName?.isNotBlank() == true && it.fullName.equals(existing.assignedLeaderName, ignoreCase = true))
            }
        )
    }
    var leaderNameManual by remember { mutableStateOf(existing?.assignedLeaderName ?: "") }
    var assignedLeaderUid by remember { mutableStateOf(existing?.assignedLeaderUid ?: "") }
    var showLeaderPicker by remember { mutableStateOf(false) }
    var showLeaderAccountPicker by remember { mutableStateOf(false) }
    var leaderSearch by remember { mutableStateOf("") }

    var operatorCountText by remember { mutableStateOf((existing?.operatorCount ?: 0).takeIf { it > 0 }?.toString() ?: "") }
    var utilityCountText by remember { mutableStateOf((existing?.utilityCount ?: 0).takeIf { it > 0 }?.toString() ?: "") }
    var vacationerCountText by remember { mutableStateOf((existing?.vacationerCount ?: 0).takeIf { it > 0 }?.toString() ?: "") }
    var uniformType by remember { mutableStateOf(existing?.uniformType?.ifBlank { "Camisa + Pantalón + Botas" } ?: "Camisa + Pantalón + Botas") }
    var eppFrequency by remember { mutableStateOf(existing?.eppFrequency?.ifBlank { "Semestral" } ?: "Semestral") }
    var eppProfileNotes by remember { mutableStateOf(existing?.eppProfileNotes ?: "") }

    var workStartTime by remember { mutableStateOf(existing?.workStartTime?.ifBlank { "07:00" } ?: "07:00") }
    var workEndTime by remember { mutableStateOf(existing?.workEndTime?.ifBlank { "16:00" } ?: "16:00") }
    var workDaysPattern by remember { mutableStateOf(existing?.workDaysPattern?.ifBlank { "Lun-Vie" } ?: "Lun-Vie") }
    var isInterdiario by remember { mutableStateOf(existing?.isInterdiario ?: false) }
    var visitDurationText by remember { mutableStateOf((existing?.visitDurationMinutes ?: 60).takeIf { it > 0 }?.toString() ?: "60") }

    // Live GPS coordinates parsed from Maps URL / explicit coordinates (never fabricated)
    val resolvedGeo = remember(name, address, mapsUrl, pickedLat, pickedLng) {
        GeoDistanceHelper.resolveCoordinates(
            explicitLat = pickedLat,
            explicitLng = pickedLng,
            mapsUrl = mapsUrl,
            address = address,
            name = name
        )
    }

    // Parse existing dotationSummary ("SKU:QTY, ...") into structured list with descriptions
    val dotationLines = remember(existing?.id) {
        mutableStateListOf<Pair<String, Double>>().apply {
            val raw = existing?.dotationSummary.orEmpty()
            if (raw.contains(":")) {
                raw.split(',').forEach { token ->
                    val parts = token.trim().split(':')
                    if (parts.size == 2) {
                        val sku = parts[0].trim().uppercase(Locale.ROOT)
                        val qty = parts[1].trim().replace(',', '.').toDoubleOrNull()
                        if (sku.isNotBlank() && qty != null && qty > 0.0) {
                            add(sku to qty)
                        }
                    }
                }
            }
        }
    }
    var prodSearch by remember { mutableStateOf("") }
    var selectedProd by remember { mutableStateOf(products.firstOrNull()) }
    var prodDropdown by remember { mutableStateOf(false) }
    var qtyInput by remember { mutableStateOf("1") }

    val filteredProducts = remember(products, prodSearch) {
        products.filter {
            SearchUtils.matchesNormalized(prodSearch, it.description, it.sku, it.category)
        }.take(40)
    }
    val filteredLeaders = remember(activeLeaders, leaderSearch) {
        activeLeaders.filter {
            SearchUtils.matchesNormalized(leaderSearch, it.fullName, it.cedula, it.role, it.workCenter)
        }
    }

    val frequencyOptions = remember { listOf("Trimestral", "Semestral", "Anual", "Según Desgaste") }
    val uniformPresets = remember {
        listOf(
            "Camisa + Pantalón + Botas",
            "Franela + Jean + Botas",
            "Braga Industrial + Botas",
            "Bata / Limpieza Clínica"
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nueva Estructura (Cliente)" else "Editar Estructura") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre de la Estructura / Cliente *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(address, { address = it }, label = { Text("Dirección escrita (zona / avenida / torre)") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = mapsUrl,
                    onValueChange = { mapsUrl = it },
                    label = { Text("Enlace Google Maps o coordenadas") },
                    placeholder = { Text("https://maps.google.com/...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                ErpLocationSelectorCard(
                    address = address,
                    mapsUrl = mapsUrl,
                    latitude = resolvedGeo.latitude,
                    longitude = resolvedGeo.longitude,
                    entityName = name.ifBlank { "Estructura" },
                    onUpdateLocation = { newAddr, newUrl, lat, lng ->
                        if (newAddr != null) address = newAddr
                        mapsUrl = newUrl
                        pickedLat = lat
                        pickedLng = lng
                    }
                )
                if (mapsUrl.isNotBlank() || address.isNotBlank() || name.isNotBlank()) {
                    TextButton(onClick = { openGoogleMapsLocation(context, mapsUrl, address, name) }) {
                        Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Abrir en Google Maps")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(contact, { contact = it }, label = { Text("Contacto principal") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(phone, { phone = it }, label = { Text("Teléfono / WhatsApp") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                HorizontalDivider()
                Text("Cartera Comercial del Cliente", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = kalpeColors.navy)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rif,
                        onValueChange = { rif = it },
                        label = { Text("RIF (opcional)") },
                        placeholder = { Text("J-00000000-0") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("client_rif_input")
                    )
                    OutlinedTextField(
                        value = paymentTerms,
                        onValueChange = { paymentTerms = it },
                        label = { Text("Condición de pago") },
                        placeholder = { Text("Ej. Crédito 15 días") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("client_payment_terms_input")
                    )
                }
                OutlinedTextField(
                    value = legalName,
                    onValueChange = { legalName = it },
                    label = { Text("Razón social (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("client_legal_name_input")
                )
                OutlinedTextField(
                    value = fiscalAddress,
                    onValueChange = { fiscalAddress = it },
                    label = { Text("Dirección fiscal (si difiere de la sede)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("client_fiscal_address_input")
                )
                CorporateEmailsEditor(
                    title = "Correos Corporativos del Cliente",
                    emails = corporateEmails,
                    onEmailsChange = { corporateEmails = it },
                    testTagPrefix = "client_corp_email"
                )
                DirectoryContactsEditor(
                    title = "Encargados del Cliente",
                    contacts = directoryContacts,
                    onContactsChange = { directoryContacts = it },
                    testTagPrefix = "client_contact"
                )
                OutlinedTextField(
                    value = commercialNotes,
                    onValueChange = { commercialNotes = it },
                    label = { Text("Notas comerciales / facturación (opcional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("client_commercial_notes_input")
                )
                OutlinedButton(
                    onClick = { showDsdCredit = !showDsdCredit },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text(
                        text = if (showDsdCredit) "Ocultar Ruta DSD y Crédito" else "Distribución DSD y Crédito (Opcional)",
                        modifier = Modifier.weight(1f)
                    )
                    Icon(if (showDsdCredit) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                }
                if (showDsdCredit) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(salesChannel, { salesChannel = it }, label = { Text("Canal (DETAL/MAYORISTA/HORECA)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(routeZone, { routeZone = it }, label = { Text("Zona / Ruta") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(assignedSellerName, { assignedSellerName = it }, label = { Text("Vendedor asignado") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(visitDaysCsv, { visitDaysCsv = it }, label = { Text("Días visita (LUN,MIE)") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(creditLimitText, { creditLimitText = it }, label = { Text("Límite Crédito USD") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(creditDaysText, { creditDaysText = it }, label = { Text("Días Crédito") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Crédito bloqueado manualmente", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = creditBlocked, onCheckedChange = { creditBlocked = it })
                    }
                }

                HorizontalDivider()
                Text("Personal y Líder de Proyecto Asignado", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                if (activeLeaders.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { showLeaderPicker = !showLeaderPicker },
                                modifier = Modifier.fillMaxWidth().testTag("client_leader_dropdown")
                            ) {
                                Text(
                                    text = selectedLeader?.let { "${it.fullName} (${it.role})" }
                                        ?: leaderNameManual.ifBlank { "Seleccionar Líder / Supervisor (${activeLeaders.size})..." },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                            }
                            if (showLeaderPicker) {
                                OutlinedTextField(
                                    value = leaderSearch,
                                    onValueChange = { leaderSearch = it },
                                    placeholder = { Text("Buscar líder o supervisor...") },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 150.dp)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            selectedLeader = null
                                            leaderNameManual = ""
                                            showLeaderPicker = false
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Sin líder asignado", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                                    }
                                    filteredLeaders.take(40).forEach { worker ->
                                        Surface(
                                            onClick = {
                                                selectedLeader = worker
                                                leaderNameManual = worker.fullName
                                                showLeaderPicker = false
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (selectedLeader?.id == worker.id) CyanContainer else MaterialTheme.colorScheme.surface,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(8.dp)) {
                                                Text(worker.fullName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    "${worker.role} • ${worker.formattedShift()}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (workspaceMembers.isNotEmpty()) {
                                val boundMember = workspaceMembers.firstOrNull { it.uid == assignedLeaderUid }
                                OutlinedButton(
                                    onClick = { showLeaderAccountPicker = !showLeaderAccountPicker },
                                    modifier = Modifier.fillMaxWidth().testTag("client_leader_uid_dropdown")
                                ) {
                                    Text(
                                        text = boundMember?.let { "Usuario ERP: ${it.displayName.ifBlank { it.email }}" }
                                            ?: "Vincular Cuenta ERP del Líder (acceso estricto)...",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                                }
                                if (showLeaderAccountPicker) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().heightIn(max = 130.dp).verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Surface(
                                            onClick = { assignedLeaderUid = ""; showLeaderAccountPicker = false },
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Sin cuenta ERP vinculada", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                                        }
                                        workspaceMembers.forEach { member ->
                                            Surface(
                                                onClick = {
                                                    assignedLeaderUid = member.uid
                                                    if (leaderNameManual.isBlank() && member.displayName.isNotBlank()) {
                                                        leaderNameManual = member.displayName
                                                    }
                                                    showLeaderAccountPicker = false
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (assignedLeaderUid == member.uid) CyanContainer else MaterialTheme.colorScheme.surface,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.padding(8.dp)) {
                                                    Text(member.displayName.ifBlank { member.email }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                                    Text("${member.roleCode} • ${member.email}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = leaderNameManual,
                        onValueChange = { leaderNameManual = it },
                        label = { Text("Nombre del Líder asignado") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = operatorCountText,
                        onValueChange = { operatorCountText = it.filter(Char::isDigit) },
                        label = { Text("Operarios") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = utilityCountText,
                        onValueChange = { utilityCountText = it.filter(Char::isDigit) },
                        label = { Text("Utilities") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = vacationerCountText,
                        onValueChange = { vacationerCountText = it.filter(Char::isDigit) },
                        label = { Text("Vacac.") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider()
                Text("Horario del Servicio y Visita de Liderazgo", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = workStartTime == "07:00" && workEndTime == "16:00",
                        onClick = { workStartTime = "07:00"; workEndTime = "16:00" },
                        label = { Text("07:00 - 16:00") }
                    )
                    FilterChip(
                        selected = workStartTime == "08:00" && workEndTime == "17:00",
                        onClick = { workStartTime = "08:00"; workEndTime = "17:00" },
                        label = { Text("08:00 - 17:00") }
                    )
                    FilterChip(
                        selected = !isInterdiario && workDaysPattern == "Lun-Vie",
                        onClick = { isInterdiario = false; workDaysPattern = "Lun-Vie" },
                        label = { Text("Lun-Vie") }
                    )
                    FilterChip(
                        selected = isInterdiario,
                        onClick = {
                            isInterdiario = !isInterdiario
                            if (isInterdiario) workDaysPattern = "Interdiario" else if (workDaysPattern == "Interdiario") workDaysPattern = "Lun-Vie"
                        },
                        label = { Text("Servicio Interdiario") }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = workStartTime,
                        onValueChange = { workStartTime = it },
                        label = { Text("Entrada") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = workEndTime,
                        onValueChange = { workEndTime = it },
                        label = { Text("Salida") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = visitDurationText,
                        onValueChange = { visitDurationText = it.filter(Char::isDigit).take(3) },
                        label = { Text("Visita (min)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = workDaysPattern,
                    onValueChange = { workDaysPattern = it },
                    label = { Text("Días de atención (ej. Lun-Vie, Lun/Mié/Vie)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider()
                Text("Perfil de Uniformes y EPP (Enlazado a EPP)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    uniformPresets.forEach { preset ->
                        FilterChip(
                            selected = uniformType.equals(preset, ignoreCase = true),
                            onClick = { uniformType = preset },
                            label = { Text(preset, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
                OutlinedTextField(
                    value = uniformType,
                    onValueChange = { uniformType = it },
                    label = { Text("Tipo de Uniforme por Operario / Utility / Vacacionista") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Frecuencia de dotación EPP / Uniformes", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    frequencyOptions.forEach { freq ->
                        FilterChip(
                            selected = eppFrequency.equals(freq, ignoreCase = true),
                            onClick = { eppFrequency = freq },
                            label = { Text(freq) }
                        )
                    }
                }
                OutlinedTextField(
                    value = eppProfileNotes,
                    onValueChange = { eppProfileNotes = it },
                    label = { Text("Reglas EPP / calzado / guantes / lentes del servicio") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                // Active / Inactive service toggle
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Estado del Servicio", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (active) "Servicio Activo (recibe entregas regulares)" else "Servicio Inactivo (permite notas de retorno de cierre)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = active,
                            onCheckedChange = { active = it },
                            modifier = Modifier.testTag("client_active_switch")
                        )
                    }
                }

                HorizontalDivider()
                Text("Dotación Mensual de Insumos (por descripción)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                if (products.isNotEmpty()) {
                    OutlinedTextField(
                        value = prodSearch,
                        onValueChange = { prodSearch = it },
                        label = { Text("Buscar producto por descripción") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(onClick = { prodDropdown = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = selectedProd?.let { "${it.description} (${it.uom})" } ?: "Seleccionar producto...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    DropdownMenu(expanded = prodDropdown, onDismissRequest = { prodDropdown = false }) {
                        filteredProducts.forEach { prod ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(prod.description, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("Código ${prod.sku} • ${prod.uom}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                },
                                onClick = {
                                    selectedProd = prod
                                    prodDropdown = false
                                }
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = qtyInput,
                            onValueChange = { qtyInput = it },
                            label = { Text("Cantidad") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val p = selectedProd ?: return@Button
                                val q = qtyInput.replace(',', '.').toDoubleOrNull() ?: 0.0
                                if (q > 0.0) {
                                    val key = p.sku.trim().uppercase(Locale.ROOT)
                                    val idx = dotationLines.indexOfFirst { it.first == key }
                                    if (idx >= 0) dotationLines[idx] = key to q
                                    else dotationLines.add(key to q)
                                    qtyInput = "1"
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Agregar")
                        }
                    }
                }
                if (dotationLines.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        dotationLines.forEachIndexed { idx, (sku, qty) ->
                            val prod = productsBySku[sku]
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = prod?.description ?: sku,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Cantidad ${formatQty(qty)} ${prod?.uom ?: "UND"} • Código $sku",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { dotationLines.removeAt(idx) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Quitar producto", tint = kalpeColors.danger)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val encodedDotation = dotationLines.joinToString(", ") { (sku, qty) ->
                        val cleanQty = if (qty % 1.0 == 0.0) qty.toInt().toString() else String.format(Locale.US, "%.2f", qty)
                        "$sku:$cleanQty"
                    }
                    val primaryFromList = directoryContacts.firstOrNull { it.isPrimary } ?: directoryContacts.firstOrNull()
                    val finalEmails = (corporateEmails + directoryContacts.map { it.email })
                        .map { it.trim().lowercase(Locale.ROOT) }
                        .filter { it.contains("@") }
                        .distinct()
                    onSave(
                        ClientStructureInput(
                            name = name.trim(),
                            address = address.trim(),
                            contactName = contact.trim().ifBlank { primaryFromList?.name.orEmpty() },
                            contactPhone = phone.trim().ifBlank { primaryFromList?.phone.orEmpty() },
                            dotationSummary = encodedDotation,
                            mapsUrl = mapsUrl.trim(),
                            active = active,
                            latitude = resolvedGeo.latitude,
                            longitude = resolvedGeo.longitude,
                            assignedLeaderWorkerId = selectedLeader?.id.orEmpty(),
                            assignedLeaderName = selectedLeader?.fullName ?: leaderNameManual.trim(),
                            assignedLeaderUid = assignedLeaderUid.trim(),
                            operatorCount = operatorCountText.toIntOrNull() ?: 0,
                            utilityCount = utilityCountText.toIntOrNull() ?: 0,
                            vacationerCount = vacationerCountText.toIntOrNull() ?: 0,
                            uniformType = uniformType.trim(),
                            eppFrequency = eppFrequency.trim(),
                            eppProfileNotes = eppProfileNotes.trim(),
                            workStartTime = workStartTime.trim().ifBlank { "07:00" },
                            workEndTime = workEndTime.trim().ifBlank { "16:00" },
                            workDaysPattern = workDaysPattern.trim().ifBlank { if (isInterdiario) "Interdiario" else "Lun-Vie" },
                            isInterdiario = isInterdiario,
                            visitDurationMinutes = visitDurationText.toIntOrNull()?.coerceIn(15, 480) ?: 60,
                            rif = rif.trim(),
                            legalName = legalName.trim(),
                            fiscalAddress = fiscalAddress.trim(),
                            corporateEmails = finalEmails,
                            contacts = directoryContacts,
                            paymentTerms = paymentTerms.trim(),
                            commercialNotes = commercialNotes.trim(),
                            salesChannel = salesChannel.trim(),
                            priceListId = existing?.priceListId.orEmpty(),
                            routeZone = routeZone.trim(),
                            visitDays = visitDaysCsv.split(',', ';').map { it.trim().uppercase(Locale.ROOT) }.filter { it.isNotEmpty() },
                            assignedSellerName = assignedSellerName.trim(),
                            creditLimitUsd = creditLimitText.replace(',', '.').toDoubleOrNull() ?: 0.0,
                            creditDays = creditDaysText.toIntOrNull() ?: 0,
                            currentBalanceUsd = existing?.currentBalanceUsd ?: 0.0,
                            creditBlocked = creditBlocked
                        )
                    )
                },
                enabled = name.trim().length >= 2
            ) { Text("Guardar Estructura") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompanyCreateDialog(
    existing: Company? = null,
    onDismiss: () -> Unit,
    onCreate: (
        name: String,
        shortName: String,
        rif: String,
        fiscalAddress: String,
        mapsUrl: String,
        withholdingAgent: Boolean,
        withholdingPercent: Int,
        warehouseName: String,
        prefixOc: String,
        prefixNe: String,
        customLogoBase64: String,
        pdfHeaderNote: String,
        pdfFooterNote: String,
        pdfDeliveryIntro: String,
        pdfMachineryIntro: String,
        industryProfile: String?,
        enabledModules: List<String>?,
        posBusinessSubtype: String?,
        posEnableTablesAndKds: Boolean?,
        posAutoDeductBom: Boolean?,
        posAllowNegativeStockOverride: Boolean?,
        posThermalPaperWidthMm: Int?
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var shortName by remember(existing?.id) { mutableStateOf(existing?.shortName ?: "") }
    var rif by remember(existing?.id) { mutableStateOf(existing?.rif ?: "J-") }
    var address by remember(existing?.id) { mutableStateOf(existing?.fiscalAddress ?: "") }
    var mapsUrl by remember(existing?.id) { mutableStateOf(existing?.mapsUrl ?: "") }
    var pickedLat by remember(existing?.id) { mutableStateOf(existing?.latitude ?: 0.0) }
    var pickedLng by remember(existing?.id) { mutableStateOf(existing?.longitude ?: 0.0) }
    val compGeo = remember(name, address, mapsUrl, pickedLat, pickedLng) {
        GeoDistanceHelper.resolveCoordinates(pickedLat, pickedLng, mapsUrl, address, shortName.ifBlank { name })
    }
    var agent by remember(existing?.id) { mutableStateOf(existing?.withholdingAgent ?: true) }
    var pct100 by remember(existing?.id) { mutableStateOf((existing?.withholdingPercent ?: 75) == 100) }
    var warehouse by remember(existing?.id) { mutableStateOf(existing?.warehouseName ?: "Almacén Principal") }
    var prefixOc by remember(existing?.id) { mutableStateOf(existing?.prefixOc ?: "OC") }
    var prefixNe by remember(existing?.id) { mutableStateOf(existing?.prefixNe ?: "NE") }

    var customLogoBase64 by remember(existing?.id) { mutableStateOf(existing?.customLogoBase64 ?: "") }
    var isEncodingLogo by remember { mutableStateOf(false) }

    var showTemplates by remember { mutableStateOf(false) }
    var pdfHeaderNote by remember(existing?.id) { mutableStateOf(existing?.pdfHeaderNote ?: "") }
    var pdfDeliveryIntro by remember(existing?.id) { mutableStateOf(existing?.pdfDeliveryIntro ?: "") }
    var pdfMachineryIntro by remember(existing?.id) { mutableStateOf(existing?.pdfMachineryIntro ?: "") }
    var pdfFooterNote by remember(existing?.id) { mutableStateOf(existing?.pdfFooterNote ?: "") }
    var showIndustryConfig by remember { mutableStateOf(false) }
    var industryProfile by remember(existing?.id) {
        mutableStateOf(
            com.kalpe.app.data.industrial.IndustryProfile.fromCode(existing?.industryProfile)
        )
    }
    var enabledModules by remember(existing?.id) {
        mutableStateOf(
            existing?.enabledModules?.takeIf { it.isNotEmpty() }?.toSet()
                ?: industryProfile.defaultModules.toSet()
        )
    }
    var posSubtype by remember(existing?.id) {
        mutableStateOf(
            com.kalpe.app.data.pos.PosBusinessSubtype.fromCode(existing?.posBusinessSubtype)
        )
    }
    var posEnableTablesAndKds by remember(existing?.id) {
        mutableStateOf(existing?.posEnableTablesAndKds ?: false)
    }
    var posAutoDeductBom by remember(existing?.id) {
        mutableStateOf(existing?.posAutoDeductBom ?: false)
    }
    var posAllowNegativeStockOverride by remember(existing?.id) {
        mutableStateOf(existing?.posAllowNegativeStockOverride ?: false)
    }
    var posThermalPaperWidthMm by remember(existing?.id) {
        mutableStateOf(if (existing?.posThermalPaperWidthMm == 58) 58 else 80)
    }

    // Google Play compliant zero-permission Photo Picker!
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isEncodingLogo = true
                val encoded = withContext(Dispatchers.IO) {
                    CompanyBrandHelper.encodeUriToLogoBase64(context, uri)
                }
                if (!encoded.isNullOrBlank()) {
                    customLogoBase64 = encoded
                }
                isEncodingLogo = false
            }
        }
    }

    val previewCompany = remember(shortName, name, customLogoBase64) {
        Company(
            id = existing?.id.orEmpty(),
            name = name,
            shortName = shortName.ifBlank { name },
            customLogoBase64 = customLogoBase64
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nueva Empresa" else "Editar Empresa (${existing.shortName})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Logo picker card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CompanyLogoBadge(
                            companyName = shortName.ifBlank { name.ifBlank { "EMP" } },
                            size = 56.dp,
                            company = previewCompany
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Logo Corporativo (1:1 Cuadrado)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (customLogoBase64.isNotBlank()) {
                                    "Logo ajustado a ${CompanyBrandHelper.RECOMMENDED_LOGO_DIMENSION_LABEL} activo en barra superior, tarjetas y PDFs."
                                } else {
                                    "Dimensión recomendada: ${CompanyBrandHelper.RECOMMENDED_LOGO_DIMENSION_LABEL}. Se centrará automáticamente sin deformarse."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    enabled = !isEncodingLogo,
                                    modifier = Modifier.testTag("pick_company_logo_button")
                                ) {
                                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isEncodingLogo) "Cargando..." else if (customLogoBase64.isNotBlank()) "Cambiar Logo" else "Insertar Logo")
                                }
                                if (customLogoBase64.isNotBlank()) {
                                    IconButton(onClick = { customLogoBase64 = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Quitar logo personalizado", tint = kalpeColors.danger)
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(name, { name = it }, label = { Text("Razón Social *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(shortName, { shortName = it }, label = { Text("Alias corto *") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(rif, { rif = it }, label = { Text("RIF *") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(address, { address = it }, label = { Text("Domicilio Fiscal / Dirección Almacén") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = mapsUrl,
                    onValueChange = { mapsUrl = it },
                    label = { Text("Enlace Google Maps o coordenadas de la Empresa") },
                    placeholder = { Text("https://maps.app.goo.gl/... o lat,lng") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                ErpLocationSelectorCard(
                    address = address,
                    mapsUrl = mapsUrl,
                    latitude = compGeo.latitude,
                    longitude = compGeo.longitude,
                    entityName = shortName.ifBlank { name.ifBlank { "Empresa" } },
                    onUpdateLocation = { newAddr, newUrl, lat, lng ->
                        if (newAddr != null) address = newAddr
                        mapsUrl = newUrl
                        pickedLat = lat
                        pickedLng = lng
                    }
                )
                if (mapsUrl.isNotBlank() || address.isNotBlank()) {
                    TextButton(
                        onClick = { openGoogleMapsLocation(context, mapsUrl, address, shortName.ifBlank { name }) }
                    ) {
                        Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Verificar ubicación en Google Maps")
                    }
                }
                OutlinedTextField(warehouse, { warehouse = it }, label = { Text("Almacén Principal") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(prefixOc, { prefixOc = it }, label = { Text("Prefijo de Orden") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(prefixNe, { prefixNe = it }, label = { Text("Prefijo NE") }, singleLine = true, modifier = Modifier.weight(1f))
                }

                // SENIAT Withholding agent section
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = agent,
                                onCheckedChange = { agent = it },
                                modifier = Modifier.testTag("company_withholding_checkbox")
                            )
                            Column {
                                Text("Agente de Retención IVA (SENIAT)", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (agent) {
                                        "Contribuyente Especial — Retiene IVA en compras"
                                    } else {
                                        "Contribuyente Ordinario — NO retiene IVA (0%)"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (agent) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !pct100,
                                    onClick = { pct100 = false },
                                    label = { Text("Retención 75%") },
                                    modifier = Modifier.testTag("company_ret_75_chip")
                                )
                                FilterChip(
                                    selected = pct100,
                                    onClick = { pct100 = true },
                                    label = { Text("Retención 100%") },
                                    modifier = Modifier.testTag("company_ret_100_chip")
                                )
                            }
                        }
                    }
                }

                // Expandable per-company PDF templates section
                OutlinedButton(
                    onClick = { showTemplates = !showTemplates },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("toggle_company_pdf_templates")
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Plantillas de Texto para PDFs", modifier = Modifier.weight(1f))
                    Icon(
                        imageVector = if (showTemplates) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null
                    )
                }
                if (showTemplates) {
                    OutlinedTextField(
                        value = pdfHeaderNote,
                        onValueChange = { pdfHeaderNote = it },
                        label = { Text("Encabezado / Lema corporativo en PDFs") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pdfDeliveryIntro,
                        onValueChange = { pdfDeliveryIntro = it },
                        label = { Text("Redacción en Notas de Entrega / Retorno") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pdfMachineryIntro,
                        onValueChange = { pdfMachineryIntro = it },
                        label = { Text("Redacción en Notas de Maquinarias") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pdfFooterNote,
                        onValueChange = { pdfFooterNote = it },
                        label = { Text("Pie de página predeterminado") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedButton(
                    onClick = { showIndustryConfig = !showIndustryConfig },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Perfil de Industria (${industryProfile.label})", modifier = Modifier.weight(1f))
                    Icon(if (showIndustryConfig) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                }
                if (showIndustryConfig) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        com.kalpe.app.data.industrial.IndustryProfile.entries.forEach { prof ->
                            FilterChip(
                                selected = industryProfile == prof,
                                onClick = {
                                    industryProfile = prof
                                    enabledModules = prof.defaultModules.toSet()
                                    if (prof == com.kalpe.app.data.industrial.IndustryProfile.COMERCIO_HORECA &&
                                        existing?.posBusinessSubtype.isNullOrBlank()
                                    ) {
                                        posSubtype = com.kalpe.app.data.pos.PosBusinessSubtype.CAFETERIA_RESTAURANTE
                                        enabledModules = posSubtype.defaultModules.toSet()
                                        posEnableTablesAndKds = posSubtype.enableTablesAndKds
                                        posAutoDeductBom = posSubtype.autoDeductBom
                                    }
                                },
                                label = { Text(prof.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    if (industryProfile == com.kalpe.app.data.industrial.IndustryProfile.COMERCIO_HORECA ||
                        com.kalpe.app.data.industrial.KalpeSystemModule.POS_HORECA.code in enabledModules
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    "Sub-Preset Rápido HoReCa y POS",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    com.kalpe.app.data.pos.PosBusinessSubtype.entries.forEach { sub ->
                                        FilterChip(
                                            selected = posSubtype == sub,
                                            onClick = {
                                                posSubtype = sub
                                                enabledModules = sub.defaultModules.toSet()
                                                posEnableTablesAndKds = sub.enableTablesAndKds
                                                posAutoDeductBom = sub.autoDeductBom
                                            },
                                            label = { Text(sub.label, style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.testTag("pos_subpreset_${sub.code.lowercase()}")
                                        )
                                    }
                                }
                                Text(
                                    posSubtype.summary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Checkbox(
                                        checked = posEnableTablesAndKds,
                                        onCheckedChange = { posEnableTablesAndKds = it },
                                        modifier = Modifier.testTag("pos_cfg_tables_kds_checkbox")
                                    )
                                    Text("Mapa de Mesas y KDS Cocina/Barra", style = MaterialTheme.typography.labelSmall)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Checkbox(
                                        checked = posAutoDeductBom,
                                        onCheckedChange = { posAutoDeductBom = it },
                                        modifier = Modifier.testTag("pos_cfg_auto_bom_checkbox")
                                    )
                                    Text("Descontar recetas BOM automáticamente al vender", style = MaterialTheme.typography.labelSmall)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Checkbox(
                                        checked = posAllowNegativeStockOverride,
                                        onCheckedChange = { posAllowNegativeStockOverride = it },
                                        modifier = Modifier.testTag("pos_cfg_negative_stock_checkbox")
                                    )
                                    Text("Permitir venta con stock negativo (Solo emergencia)", style = MaterialTheme.typography.labelSmall)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("Papel térmico:", style = MaterialTheme.typography.labelSmall)
                                    FilterChip(
                                        selected = posThermalPaperWidthMm == 58,
                                        onClick = { posThermalPaperWidthMm = 58 },
                                        label = { Text("58 mm") },
                                        modifier = Modifier.testTag("pos_cfg_paper_58")
                                    )
                                    FilterChip(
                                        selected = posThermalPaperWidthMm == 80,
                                        onClick = { posThermalPaperWidthMm = 80 },
                                        label = { Text("80 mm") },
                                        modifier = Modifier.testTag("pos_cfg_paper_80")
                                    )
                                }
                            }
                        }
                    }
                    com.kalpe.app.data.industrial.KalpeSystemModule.entries.forEach { mod ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Checkbox(
                                checked = mod.code in enabledModules,
                                onCheckedChange = { c ->
                                    enabledModules = if (c) enabledModules + mod.code else enabledModules - mod.code
                                }
                            )
                            Text(mod.label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val effectivePct = if (!agent) 0 else if (pct100) 100 else 75
                    val profileToSave = if (showIndustryConfig || existing?.industryProfile?.isNotBlank() == true) industryProfile.code else null
                    val modulesToSave = if (showIndustryConfig || existing?.enabledModules?.isNotEmpty() == true) enabledModules.toList() else null
                    val isPosRelevant = profileToSave == com.kalpe.app.data.industrial.IndustryProfile.COMERCIO_HORECA.code ||
                        com.kalpe.app.data.industrial.KalpeSystemModule.POS_HORECA.code in enabledModules ||
                        existing?.posBusinessSubtype?.isNotBlank() == true
                    onCreate(
                        name, shortName, rif, address, mapsUrl, agent, effectivePct, warehouse, prefixOc, prefixNe,
                        customLogoBase64, pdfHeaderNote, pdfFooterNote, pdfDeliveryIntro, pdfMachineryIntro,
                        profileToSave, modulesToSave,
                        if (isPosRelevant) posSubtype.code else null,
                        if (isPosRelevant) posEnableTablesAndKds else null,
                        if (isPosRelevant) posAutoDeductBom else null,
                        if (isPosRelevant) posAllowNegativeStockOverride else null,
                        if (isPosRelevant) posThermalPaperWidthMm else null
                    )
                },
                enabled = name.trim().length >= 2 && shortName.trim().length >= 2 && rif.trim().length >= 4 && !isEncodingLogo,
                modifier = Modifier.testTag("save_company_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (existing == null) "Crear Empresa" else "Guardar Cambios")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
