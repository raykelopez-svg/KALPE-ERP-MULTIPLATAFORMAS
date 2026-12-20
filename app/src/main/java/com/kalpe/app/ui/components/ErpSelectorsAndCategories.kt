package com.kalpe.app.ui.components

import com.kalpe.app.ui.theme.kalpeColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.SpecialInventoryStatus
import com.kalpe.app.data.model.SpecialServiceInventoryItem
import com.kalpe.app.data.util.InventoryCorrelativeHelper
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import java.util.Locale

/**
 * Reusable searchable selector dialog modeled on the Dispatch UX:
 * Instant normalized search, rich 2-line rows with status/metric badge, and single-tap pick.
 */
@Composable
fun <T> ErpSearchableSelectorDialog(
    title: String,
    items: List<T>,
    selectedKey: String? = null,
    keyOf: (T) -> String,
    titleOf: (T) -> String,
    subtitleOf: (T) -> String = { "" },
    badgeOf: (T) -> Pair<String, Pair<Color, Color>>? = { null },
    searchTokensOf: (T) -> List<String> = { listOf(titleOf(it), subtitleOf(it)) },
    emptyMessage: String = "No hay elementos disponibles.",
    searchPlaceholder: String = "Buscar por nombre, código o detalle...",
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(items, query) {
        if (query.isBlank()) items
        else items.filter { item ->
            val tokens = searchTokensOf(item)
            SearchUtils.matchesNormalized(query, *tokens.toTypedArray())
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(searchPlaceholder) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotBlank()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("erp_searchable_selector_input")
                )
                Text(
                    text = "${filtered.size} de ${items.size} disponibles",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (filtered.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = emptyMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { keyOf(it) }) { item ->
                            val isSelected = selectedKey != null && keyOf(item) == selectedKey
                            val badge = badgeOf(item)
                            val sub = subtitleOf(item)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelect(item)
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = titleOf(item),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (sub.isNotBlank()) {
                                            Text(
                                                text = sub,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (badge != null) {
                                        StatusPill(
                                            label = badge.first,
                                            containerColor = badge.second.first,
                                            contentColor = badge.second.second
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = "Seleccionado",
                                            tint = kalpeColors.success,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}

/**
 * Editable dialog to create, rename/edit, and delete custom categories ("PREFIX|Name")
 * for either Inventario Stock or Maquinaria.
 */
@Composable
fun CustomCategoriesManagerDialog(
    title: String,
    subtitle: String,
    baseCategories: List<InventoryCorrelativeHelper.CategoryDef>,
    initialCustomRaw: List<String>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit
) {
    val entries = remember(initialCustomRaw) {
        mutableStateListOf<InventoryCorrelativeHelper.CategoryDef>().apply {
            addAll(initialCustomRaw.mapNotNull(InventoryCorrelativeHelper::parseCustomEntry))
        }
    }
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var nameInput by remember { mutableStateOf("") }
    var prefixInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Category, contentDescription = null, tint = kalpeColors.navy)
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = prefixInput,
                        onValueChange = { prefixInput = it.filter { ch -> ch.isLetterOrDigit() }.uppercase(Locale.ROOT).take(6) },
                        label = { Text("Prefijo") },
                        placeholder = { Text("EJ: QUI") },
                        singleLine = true,
                        modifier = Modifier.width(96.dp).testTag("custom_cat_prefix_input")
                    )
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it.take(55) },
                        label = { Text("Nombre de categoría") },
                        placeholder = { Text("Ej. Químicos Concentrados") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("custom_cat_name_input")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            val cleanName = nameInput.trim()
                            if (cleanName.length >= 2) {
                                val def = InventoryCorrelativeHelper.CategoryDef(
                                    prefix = InventoryCorrelativeHelper.sanitizePrefix(prefixInput, cleanName),
                                    name = cleanName,
                                    isCustom = true
                                )
                                val idx = editingIndex
                                if (idx != null && idx in entries.indices) {
                                    entries[idx] = def
                                    editingIndex = null
                                } else if (entries.none { it.name.equals(cleanName, ignoreCase = true) }) {
                                    entries.add(def)
                                }
                                nameInput = ""
                                prefixInput = ""
                            }
                        },
                        enabled = nameInput.trim().length >= 2,
                        modifier = Modifier.weight(1f).testTag("add_custom_category_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (editingIndex != null) "Actualizar Categoría" else "Agregar Categoría")
                    }
                    if (editingIndex != null) {
                        TextButton(onClick = {
                            editingIndex = null
                            nameInput = ""
                            prefixInput = ""
                        }) { Text("Cancelar") }
                    }
                }

                HorizontalDivider()

                Text(
                    text = "Categorías personalizadas (${entries.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = kalpeColors.navy
                )
                if (entries.isEmpty()) {
                    Text(
                        text = "Aún no has creado categorías personalizadas. Puedes agregar las que necesites para generar correlativos automáticos.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    entries.forEachIndexed { idx, def ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatusPill(def.prefix, CyanContainer, CyanSecondary)
                                Text(
                                    text = def.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                IconButton(
                                    onClick = {
                                        editingIndex = idx
                                        prefixInput = def.prefix
                                        nameInput = def.name
                                    }
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Editar categoría ${def.name}", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        if (editingIndex == idx) editingIndex = null
                                        entries.removeAt(idx)
                                    }
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar categoría ${def.name}", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text(
                    text = "Categorías base del sistema (${baseCategories.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                baseCategories.forEach { base ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = base.prefix,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = kalpeColors.navy
                        )
                        Text(
                            text = base.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(entries.map { it.encoded() }) },
                modifier = Modifier.testTag("save_custom_categories_button")
            ) {
                Text("Guardar Cambios")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}

/**
 * Reusable dialog to register/edit stock in Inventario Retornable.
 * Manual additions must pick a pre-registered item (existing returnable or master catalog product),
 * or jump to register a new item in Inventario first.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReturnableInventoryItemDialog(
    existing: SpecialServiceInventoryItem?,
    existingItems: List<SpecialServiceInventoryItem>,
    registeredProducts: List<Product> = emptyList(),
    onRegisterNewProductInCatalog: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        code: String,
        name: String,
        category: String,
        uom: String,
        totalQty: Double,
        availableQty: Double,
        unitValueUsd: Double,
        conditionStatus: SpecialInventoryStatus,
        notes: String
    ) -> Unit
) {
    var selectedExistingReturnable by remember { mutableStateOf(existing) }
    var selectedCatalogProduct by remember { mutableStateOf<Product?>(null) }
    var showCatalogPicker by remember { mutableStateOf(false) }
    var showExistingReturnablePicker by remember { mutableStateOf(false) }

    var code by remember(existing) { mutableStateOf(existing?.code.orEmpty()) }
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var category by remember(existing) { mutableStateOf(existing?.category?.ifBlank { "Reutilizable" } ?: "Reutilizable") }
    var uom by remember(existing) { mutableStateOf(existing?.uom?.ifBlank { "UND" } ?: "UND") }
    var totalText by remember(existing) { mutableStateOf(existing?.totalQuantity?.let { formatQty(it) } ?: "1") }
    var availText by remember(existing) { mutableStateOf(existing?.availableQuantity?.let { formatQty(it) } ?: "1") }
    var addQtyText by remember { mutableStateOf("1") }
    var valueText by remember(existing) { mutableStateOf(existing?.unitValueUsd?.let { String.format(Locale.US, "%.2f", it) } ?: "0") }
    var status by remember(existing) { mutableStateOf(existing?.statusEnum() ?: SpecialInventoryStatus.DISPONIBLE) }
    var notes by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }

    val quickCats = listOf("Reutilizable", "Herramienta", "Andamio o Escalera", "Accesorio Limpieza", "EPP Especial")
    val isAddingManualMode = existing == null
    val isIncrementingExisting = isAddingManualMode && selectedExistingReturnable != null
    val hasRegisteredSelection = !isAddingManualMode || selectedExistingReturnable != null || selectedCatalogProduct != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existing == null) "Ingresar a Inventario Retornable" else "Editar ${existing.code}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isAddingManualMode) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = kalpeColors.slateContainer.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "1. Seleccionar artículo previamente registrado *",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = kalpeColors.navy
                            )
                            Text(
                                text = "Para ingresar unidades manualmente, elige un artículo del Inventario General o un Retornable existente.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = { showCatalogPicker = true },
                                enabled = registeredProducts.isNotEmpty(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("pick_catalog_product_for_returnable_btn")
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = selectedCatalogProduct?.let { "Catálogo: ${it.sku} • ${it.description}" }
                                        ?: "Elegir de Productos y Materiales (${registeredProducts.size})",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (existingItems.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { showExistingReturnablePicker = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("pick_existing_returnable_btn")
                                ) {
                                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = selectedExistingReturnable?.let { "Retornable: ${it.code} • ${it.name}" }
                                            ?: "Sumar stock a Retornable existente (${existingItems.size})",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (onRegisterNewProductInCatalog != null) {
                                FilledTonalButton(
                                    onClick = onRegisterNewProductInCatalog,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("register_new_item_for_returnable_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Registrar nuevo artículo en Inventario", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                if (hasRegisteredSelection) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = code,
                            onValueChange = { if (!isAddingManualMode) code = it.uppercase(Locale.ROOT).take(32) },
                            readOnly = isAddingManualMode,
                            label = { Text("Código *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("returnable_code_input")
                        )
                        OutlinedTextField(
                            value = uom,
                            onValueChange = { if (!isIncrementingExisting) uom = it.uppercase(Locale.ROOT).take(16) },
                            readOnly = isIncrementingExisting,
                            label = { Text("Unidad de Medida") },
                            singleLine = true,
                            modifier = Modifier.weight(0.95f)
                        )
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = { if (!isAddingManualMode) name = it.take(150) },
                        readOnly = isAddingManualMode,
                        label = { Text("Nombre del artículo reutilizable *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("returnable_name_input")
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        quickCats.forEach { c ->
                            FilterChip(
                                selected = category.equals(c, ignoreCase = true),
                                onClick = { category = c },
                                label = { Text(c, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    if (isIncrementingExisting) {
                        val base = selectedExistingReturnable!!
                        val addVal = addQtyText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = kalpeColors.successContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Stock actual: ${formatQty(base.availableQuantity)} disponibles de ${formatQty(base.totalQuantity)} ${base.uom}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = kalpeColors.success,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Nuevo total tras ingreso: ${formatQty(base.availableQuantity + addVal)} / ${formatQty(base.totalQuantity + addVal)} ${base.uom}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = kalpeColors.navy
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = addQtyText,
                                onValueChange = { addQtyText = it },
                                label = { Text("Cantidad a ingresar *") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("returnable_add_qty_input")
                            )
                            OutlinedTextField(
                                value = valueText,
                                onValueChange = { valueText = it },
                                label = { Text("Valor USD") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = totalText,
                                onValueChange = {
                                    totalText = it
                                    if (existing == null) availText = it
                                },
                                label = { Text("Cantidad Total") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = availText,
                                onValueChange = { availText = it },
                                label = { Text("Disponible") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = valueText,
                                onValueChange = { valueText = it },
                                label = { Text("Valor USD") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SpecialInventoryStatus.entries.forEach { st ->
                            FilterChip(
                                selected = status == st,
                                onClick = { status = st },
                                label = { Text(st.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it.take(280) },
                        label = { Text("Observaciones y Estado") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            val base = selectedExistingReturnable
            val addQty = addQtyText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val totalQty = if (isIncrementingExisting && base != null) {
                base.totalQuantity + addQty
            } else {
                totalText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            }
            val availQty = if (isIncrementingExisting && base != null) {
                (base.availableQuantity + addQty).coerceIn(0.0, totalQty)
            } else {
                (availText.replace(',', '.').toDoubleOrNull() ?: totalQty).coerceIn(0.0, totalQty.coerceAtLeast(0.0))
            }
            val unitVal = valueText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val saveTargetId = existing?.id ?: base?.id
            val canSave = hasRegisteredSelection &&
                code.trim().length >= 2 &&
                name.trim().length >= 2 &&
                totalQty > 0.0 &&
                (!isIncrementingExisting || addQty > 0.0)
            Button(
                onClick = {
                    onSave(saveTargetId, code, name, category, uom, totalQty, availQty, unitVal, status, notes)
                },
                enabled = canSave,
                modifier = Modifier.testTag("save_returnable_item_button")
            ) {
                Text(if (isIncrementingExisting) "Ingresar Unidades" else "Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )

    if (showCatalogPicker) {
        val scCatalog = kalpeColors
        ErpSearchableSelectorDialog(
            title = "Seleccionar Artículo de Inventario",
            searchPlaceholder = "Buscar por código, descripción o categoría...",
            items = registeredProducts,
            selectedKey = selectedCatalogProduct?.id,
            keyOf = { it.id },
            titleOf = { it.description },
            subtitleOf = { "Código ${it.sku} • ${it.category}" },
            badgeOf = { prod ->
                "Stock: ${formatQty(prod.currentStock)} ${prod.uom}" to (scCatalog.successContainer to scCatalog.success)
            },
            searchTokensOf = { listOf(it.description, it.sku, it.category, it.uom) },
            onSelect = { prod ->
                val matchedExisting = existingItems.firstOrNull {
                    it.code.equals(prod.sku, ignoreCase = true) || it.name.equals(prod.description, ignoreCase = true)
                }
                if (matchedExisting != null) {
                    selectedExistingReturnable = matchedExisting
                    selectedCatalogProduct = null
                    code = matchedExisting.code
                    name = matchedExisting.name
                    category = matchedExisting.category.ifBlank { "Reutilizable" }
                    uom = matchedExisting.uom.ifBlank { "UND" }
                    valueText = String.format(Locale.US, "%.2f", matchedExisting.unitValueUsd)
                    status = matchedExisting.statusEnum()
                    notes = matchedExisting.notes
                } else {
                    selectedExistingReturnable = null
                    selectedCatalogProduct = prod
                    code = prod.sku.ifBlank { InventoryCorrelativeHelper.suggestNextReturnableCode(existingItems) }
                    name = prod.description
                    category = prod.category.ifBlank { "Reutilizable" }
                    uom = prod.uom.ifBlank { "UND" }
                    valueText = String.format(Locale.US, "%.2f", prod.averageCostUsd)
                    totalText = "1"
                    availText = "1"
                    status = SpecialInventoryStatus.DISPONIBLE
                    notes = prod.specs
                }
                showCatalogPicker = false
            },
            onDismiss = { showCatalogPicker = false }
        )
    }

    if (showExistingReturnablePicker) {
        val scRet = kalpeColors
        ErpSearchableSelectorDialog(
            title = "Seleccionar Retornable Registrado",
            searchPlaceholder = "Buscar por código, nombre o categoría...",
            items = existingItems,
            selectedKey = selectedExistingReturnable?.id,
            keyOf = { it.id },
            titleOf = { it.name },
            subtitleOf = { "Código ${it.code} • ${it.category}" },
            badgeOf = { s ->
                "Disp: ${formatQty(s.availableQuantity)}/${formatQty(s.totalQuantity)} ${s.uom}" to (scRet.slateContainer to scRet.slate)
            },
            searchTokensOf = { listOf(it.name, it.code, it.category, it.uom) },
            onSelect = { item ->
                selectedCatalogProduct = null
                selectedExistingReturnable = item
                code = item.code
                name = item.name
                category = item.category.ifBlank { "Reutilizable" }
                uom = item.uom.ifBlank { "UND" }
                valueText = String.format(Locale.US, "%.2f", item.unitValueUsd)
                status = item.statusEnum()
                notes = item.notes
                showExistingReturnablePicker = false
            },
            onDismiss = { showExistingReturnablePicker = false }
        )
    }
}

