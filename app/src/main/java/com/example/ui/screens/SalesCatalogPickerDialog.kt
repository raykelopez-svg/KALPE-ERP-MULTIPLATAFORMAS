package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.data.model.ErpLineItem
import com.example.data.model.Product
import com.example.data.model.ProductRubro
import com.example.ui.components.StatusPill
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
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SalesFullCatalogPickerDialog(
    products: List<Product>,
    onDismiss: () -> Unit,
    onAddLineItem: (ErpLineItem) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var selectedRubro by remember { mutableStateOf<ProductRubro?>(null) }
    var pickedProduct by remember { mutableStateOf<Product?>(null) }
    var qtyText by remember { mutableStateOf("1") }
    var priceText by remember { mutableStateOf("") }
    var operationMode by remember { mutableStateOf("VENTA") }

    val classifiedProducts = remember(products) {
        products.map { it to ProductRubro.classifyProduct(it) }
    }

    val filtered = remember(classifiedProducts, search, selectedRubro) {
        val q = search.trim().lowercase(Locale.ROOT)
        classifiedProducts.filter { (prod, rubro) ->
            val matchRubro = selectedRubro == null || rubro == selectedRubro
            val matchQuery = q.isEmpty() ||
                prod.description.lowercase(Locale.ROOT).contains(q) ||
                prod.sku.lowercase(Locale.ROOT).contains(q) ||
                prod.category.lowercase(Locale.ROOT).contains(q)
            matchRubro && matchQuery
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catálogo Completo por Rubro (${products.size})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Se muestran todos los ítems del inventario (incluyendo Stock 0 para solicitar cotización a Compras).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    label = { Text("Buscar por nombre, SKU o categoría") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sales_catalog_search_input")
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = selectedRubro == null,
                        onClick = { selectedRubro = null },
                        label = { Text("Todos (${products.size})") }
                    )
                    ProductRubro.entries.forEach { rubro ->
                        val count = classifiedProducts.count { it.second == rubro }
                        FilterChip(
                            selected = selectedRubro == rubro,
                            onClick = { selectedRubro = if (selectedRubro == rubro) null else rubro },
                            label = { Text("${rubro.label} ($count)") }
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.first.id }) { (prod, rubro) ->
                        val isPicked = pickedProduct?.id == prod.id
                        val zeroStock = prod.currentStock <= 0.0
                        Surface(
                            onClick = {
                                pickedProduct = prod
                                priceText = if (prod.averageCostUsd > 0.0) {
                                    String.format(Locale.US, "%.2f", prod.averageCostUsd * 1.30)
                                } else ""
                                if (!rubro.allowsRental) {
                                    operationMode = "VENTA"
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isPicked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(
                                width = if (isPicked) 1.5.dp else 1.dp,
                                color = if (isPicked) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = prod.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    StatusPill(
                                        label = rubro.label,
                                        containerColor = CyanContainer,
                                        contentColor = CyanSecondary
                                    )
                                    StatusPill(
                                        label = if (zeroStock) "Stock: 0 • Solicitar Compras" else "Stock: ${formatQty(prod.currentStock)} ${prod.uom}",
                                        containerColor = if (zeroStock) AmberContainer else EmeraldContainer,
                                        contentColor = if (zeroStock) AmberTertiary else EmeraldSuccess
                                    )
                                    if (!rubro.allowsRental) {
                                        StatusPill(
                                            label = "Solo Venta Fija",
                                            containerColor = CrimsonContainer,
                                            contentColor = CrimsonDanger
                                        )
                                    }
                                }
                                Text(
                                    text = "${prod.sku} • Costo ref: ${formatUsd(prod.averageCostUsd)} / ${prod.uom}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                pickedProduct?.let { prod ->
                    val rubro = ProductRubro.classifyProduct(prod)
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
                                text = "Configurar: ${prod.description}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = qtyText,
                                    onValueChange = { qtyText = it },
                                    label = { Text("Cant. (${prod.uom})") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = priceText,
                                    onValueChange = { priceText = it },
                                    label = { Text("Precio Venta USD") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = operationMode == "VENTA",
                                    onClick = { operationMode = "VENTA" },
                                    label = { Text("Venta Fija") }
                                )
                                FilterChip(
                                    selected = operationMode == "ALQUILER" && rubro.allowsRental,
                                    onClick = {
                                        if (rubro.allowsRental) operationMode = "ALQUILER"
                                    },
                                    enabled = rubro.allowsRental,
                                    label = {
                                        Text(
                                            if (rubro.allowsRental) "Alquiler"
                                            else "Alquiler (No aplica)"
                                        )
                                    }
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
                    val prod = pickedProduct ?: return@Button
                    val rubro = ProductRubro.classifyProduct(prod)
                    val finalMode = if (rubro.allowsRental && operationMode == "ALQUILER") "ALQUILER" else "VENTA"
                    val qty = qtyText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.1) ?: 1.0
                    val price = priceText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: prod.averageCostUsd
                    onAddLineItem(
                        ErpLineItem(
                            productId = prod.id,
                            sku = prod.sku,
                            description = prod.description,
                            uom = prod.uom,
                            quantity = qty,
                            unitCostUsd = price,
                            rubro = rubro.label,
                            operationMode = finalMode
                        )
                    )
                },
                enabled = pickedProduct != null,
                modifier = Modifier.testTag("sales_catalog_add_selected_button")
            ) {
                Text("Agregar Ítem")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}
