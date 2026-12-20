package com.kalpe.app.ui.screens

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Recycling
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.SpecialServiceInventoryItem
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.theme.AmberContainer
import com.kalpe.app.ui.theme.AmberTertiary
import com.kalpe.app.ui.theme.CrimsonContainer
import com.kalpe.app.ui.theme.CrimsonDanger
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess

private sealed class UnifiedCatalogItem(val key: String) {
    data class MainProduct(val product: Product) : UnifiedCatalogItem("main_${product.id}")
    data class ReturnableItem(val item: SpecialServiceInventoryItem) : UnifiedCatalogItem("ret_${item.id}")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnifiedNoteItemSelectorDialog(
    products: List<Product>,
    specialItems: List<SpecialServiceInventoryItem>,
    onAddProduct: (Product, Double) -> Unit,
    onAddSpecialItem: (SpecialServiceInventoryItem, Double) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var poolFilter by remember { mutableStateOf("ALL") } // ALL | MAIN | RETURNABLE
    var selectedItem by remember { mutableStateOf<UnifiedCatalogItem?>(null) }
    var qtyText by remember { mutableStateOf("1") }
    var inlineError by remember { mutableStateOf<String?>(null) }
    var addedCount by remember { mutableStateOf(0) }

    val allItems = remember(products, specialItems) {
        buildList {
            products.sortedBy { it.description.lowercase() }.forEach { add(UnifiedCatalogItem.MainProduct(it)) }
            specialItems.sortedBy { it.name.lowercase() }.forEach { add(UnifiedCatalogItem.ReturnableItem(it)) }
        }
    }

    val filtered = remember(allItems, query, poolFilter) {
        allItems.filter { entry ->
            val matchesPool = when (poolFilter) {
                "MAIN" -> entry is UnifiedCatalogItem.MainProduct
                "RETURNABLE" -> entry is UnifiedCatalogItem.ReturnableItem
                else -> true
            }
            if (!matchesPool) return@filter false
            if (query.isBlank()) return@filter true
            when (entry) {
                is UnifiedCatalogItem.MainProduct -> SearchUtils.matchesNormalized(
                    query,
                    entry.product.description,
                    entry.product.sku,
                    entry.product.category,
                    entry.product.uom
                )
                is UnifiedCatalogItem.ReturnableItem -> SearchUtils.matchesNormalized(
                    query,
                    entry.item.name,
                    entry.item.code,
                    entry.item.category,
                    entry.item.uom
                )
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp)
                .imePadding()
                .testTag("unified_note_item_selector_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Seleccionar Artículo",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (addedCount > 0) "$addedCount artículo(s) agregado(s) a la nota"
                            else "${filtered.size} artículo(s) disponible(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cerrar selector")
                    }
                }

                // Single clean search + compact filter chips
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Buscar por nombre, código, SKU o categoría...") },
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
                            .testTag("unified_note_selector_search")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = poolFilter == "ALL",
                            onClick = { poolFilter = "ALL" },
                            label = { Text("Todos (${allItems.size})") }
                        )
                        FilterChip(
                            selected = poolFilter == "MAIN",
                            onClick = { poolFilter = "MAIN" },
                            leadingIcon = {
                                Icon(Icons.Rounded.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("Principal (${products.size})") }
                        )
                        FilterChip(
                            selected = poolFilter == "RETURNABLE",
                            onClick = { poolFilter = "RETURNABLE" },
                            leadingIcon = {
                                Icon(Icons.Rounded.Recycling, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("Retornable (${specialItems.size})") }
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Single clean list
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 160.dp, max = 380.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (filtered.isEmpty()) {
                        item {
                            Text(
                                text = "No se encontraron artículos con ese filtro.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 20.dp)
                            )
                        }
                    } else {
                        items(filtered, key = { it.key }) { entry ->
                            val isSelected = selectedItem?.key == entry.key
                            val (title, subtitle, availText, isLowOrEmpty) = when (entry) {
                                is UnifiedCatalogItem.MainProduct -> {
                                    val p = entry.product
                                    val ok = p.currentStock > 0.0
                                    QuadRowData(
                                        title = p.description.ifBlank { p.sku },
                                        subtitle = "Inventario Principal • SKU ${p.sku} • ${p.category}",
                                        badge = "${trimQty(p.currentStock)} ${p.uom}",
                                        ok = ok
                                    )
                                }
                                is UnifiedCatalogItem.ReturnableItem -> {
                                    val s = entry.item
                                    val ok = s.availableQuantity > 0.0
                                    QuadRowData(
                                        title = s.name,
                                        subtitle = "Inventario Retornable • Código ${s.code} • ${s.category}",
                                        badge = "${trimQty(s.availableQuantity)}/${trimQty(s.totalQuantity)} ${s.uom}",
                                        ok = ok
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedItem = entry
                                        qtyText = "1"
                                        inlineError = null
                                    }
                                    .testTag("unified_item_row_${entry.key}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    StatusPill(
                                        label = availText,
                                        containerColor = if (isLowOrEmpty) EmeraldContainer else when (entry) {
                                            is UnifiedCatalogItem.MainProduct -> CrimsonContainer
                                            is UnifiedCatalogItem.ReturnableItem -> AmberContainer
                                        },
                                        contentColor = if (isLowOrEmpty) EmeraldSuccess else when (entry) {
                                            is UnifiedCatalogItem.MainProduct -> CrimsonDanger
                                            is UnifiedCatalogItem.ReturnableItem -> AmberTertiary
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Sticky action bar pinned immediately when an item is selected
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val current = selectedItem
                if (current != null) {
                    val (selTitle, maxAvail, uom) = when (current) {
                        is UnifiedCatalogItem.MainProduct -> Triple(
                            current.product.description.ifBlank { current.product.sku },
                            current.product.currentStock,
                            current.product.uom
                        )
                        is UnifiedCatalogItem.ReturnableItem -> Triple(
                            current.item.name,
                            current.item.availableQuantity,
                            current.item.uom
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = selTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Disponible: ${trimQty(maxAvail)} $uom",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        val v = (qtyText.replace(',', '.').toDoubleOrNull() ?: 1.0) - 1.0
                                        qtyText = trimQty(v.coerceAtLeast(1.0))
                                        inlineError = null
                                    }
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Disminuir cantidad")
                                }
                                OutlinedTextField(
                                    value = qtyText,
                                    onValueChange = {
                                        qtyText = it
                                        inlineError = null
                                    },
                                    label = { Text("Cantidad") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .width(96.dp)
                                        .testTag("unified_note_selector_qty")
                                )
                                IconButton(
                                    onClick = {
                                        val v = (qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0) + 1.0
                                        qtyText = trimQty(if (maxAvail > 0) v.coerceAtMost(maxAvail) else v)
                                        inlineError = null
                                    }
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Aumentar cantidad")
                                }
                                Spacer(Modifier.weight(1f))
                                Button(
                                    onClick = {
                                        val qty = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
                                        when {
                                            qty <= 0.0 -> inlineError = "Ingresa una cantidad mayor a 0."
                                            qty > maxAvail -> inlineError = "Solo hay ${trimQty(maxAvail)} $uom disponible(s)."
                                            current is UnifiedCatalogItem.MainProduct -> {
                                                onAddProduct(current.product, qty)
                                                addedCount++
                                                selectedItem = null
                                                qtyText = "1"
                                                inlineError = null
                                            }
                                            current is UnifiedCatalogItem.ReturnableItem -> {
                                                onAddSpecialItem(current.item, qty)
                                                addedCount++
                                                selectedItem = null
                                                qtyText = "1"
                                                inlineError = null
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("unified_note_selector_add_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Agregar")
                                }
                            }

                            inlineError?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = kalpeColors.danger
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Toca un artículo para indicar cantidad y agregarlo.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismiss) {
                            Text(if (addedCount > 0) "Listo" else "Cerrar")
                        }
                    }
                }
            }
        }
    }
}

private data class QuadRowData(
    val title: String,
    val subtitle: String,
    val badge: String,
    val ok: Boolean
)

private fun trimQty(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString() else "%.2f".format(value)
