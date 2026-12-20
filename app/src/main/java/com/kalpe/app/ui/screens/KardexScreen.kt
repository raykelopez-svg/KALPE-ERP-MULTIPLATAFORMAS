package com.kalpe.app.ui.screens

import com.kalpe.app.ui.components.spotlightTarget

import com.kalpe.app.ui.theme.kalpeColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.KardexMovement
import com.kalpe.app.data.model.MovementType
import com.kalpe.app.data.model.Product
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatQty
import com.kalpe.app.ui.components.formatTimestamp
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.ui.theme.CrimsonContainer
import com.kalpe.app.ui.theme.CrimsonDanger
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot

private enum class KardexFilter(val label: String) {
    ALL("Todos"),
    INBOUND("Entradas"),
    OUTBOUND("Salidas")
}

@Composable
fun KardexScreen(
    snapshot: ErpWorkspaceSnapshot,
    onRecordAdjustment: (Product, MovementType, Double, String, String) -> Unit,
    hasMoreHistory: Boolean = false,
    isLoadingMoreHistory: Boolean = false,
    onLoadMoreHistory: () -> Unit = {}
) {
    var filter by remember { mutableStateOf(KardexFilter.ALL) }
    var showAdjustDialog by remember { mutableStateOf(false) }

    val filtered = remember(snapshot.kardex, filter) {
        snapshot.kardex.filter { mov ->
            val type = mov.movementEnum()
            when (filter) {
                KardexFilter.ALL -> true
                KardexFilter.INBOUND -> type.inbound
                KardexFilter.OUTBOUND -> !type.inbound
            }
        }
    }

    Scaffold(
        floatingActionButton = {
            if (snapshot.products.isNotEmpty()) {
                FloatingActionButton(
                    onClick = { showAdjustDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .testTag("kardex_adjust_fab")
                        .spotlightTarget("kardex_adjust_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Registrar ajuste de inventario")
                }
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
                modifier = Modifier.spotlightTarget("kardex_filters_bar")
            ) {
                items(KardexFilter.entries) { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        label = { Text(f.label) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filtered.isEmpty()) {
                    item {
                        ErpEmptyState(
                            icon = Icons.Rounded.History,
                            title = "Kardex sin movimientos",
                            subtitle = "Cada recepción de compra, nota de entrega o ajuste quedará auditado aquí de forma inmutable."
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { mov ->
                        KardexMovementCard(mov)
                    }
                    if (hasMoreHistory || isLoadingMoreHistory) {
                        item(key = "kardex_load_more_footer") {
                            OutlinedButton(
                                onClick = onLoadMoreHistory,
                                enabled = !isLoadingMoreHistory,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp)
                                    .testTag("kardex_load_more_button")
                            ) {
                                if (isLoadingMoreHistory) {
                                    androidx.compose.material3.CircularProgressIndicator(
                                        modifier = Modifier.height(18.dp).width(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Cargando historial...")
                                } else {
                                    Icon(Icons.Rounded.History, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Cargar 40 movimientos anteriores")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdjustDialog && snapshot.products.isNotEmpty()) {
        KardexAdjustmentDialog(
            products = snapshot.products,
            onDismiss = { showAdjustDialog = false },
            onConfirm = { prod, type, qty, docRef, notes ->
                onRecordAdjustment(prod, type, qty, docRef, notes)
                showAdjustDialog = false
            }
        )
    }
}

@Composable
private fun KardexMovementCard(mov: KardexMovement) {
    val type = mov.movementEnum()
    val inbound = type.inbound
    val tint = if (inbound) kalpeColors.success else kalpeColors.danger
    val container = if (inbound) EmeraldContainer else CrimsonContainer

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        imageVector = if (inbound) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                        contentDescription = type.label,
                        tint = tint
                    )
                    StatusPill(type.label, container, tint)
                }
                Text(mov.documentRef, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(6.dp))
            Text("${mov.productSku} — ${mov.productName}", style = MaterialTheme.typography.titleSmall)
            if (mov.notes.isNotBlank()) {
                Text(mov.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${if (inbound) "+" else "-"}${formatQty(mov.quantity)} • Saldo: ${formatQty(mov.resultingStock)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = tint
                )
                Text(
                    text = "${formatUsd(mov.unitCostUsd)} • ${formatTimestamp(mov.createdAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun KardexAdjustmentDialog(
    products: List<Product>,
    onDismiss: () -> Unit,
    onConfirm: (Product, MovementType, Double, String, String) -> Unit
) {
    var selectedProduct by remember { mutableStateOf(products.first()) }
    var productMenuExpanded by remember { mutableStateOf(false) }
    var selectedType by remember { mutableStateOf(MovementType.AJUSTE_POSITIVO) }
    var qtyText by remember { mutableStateOf("1") }
    var docRef by remember { mutableStateOf("AJ-2026") }
    var notes by remember { mutableStateOf("") }

    val adjustableTypes = listOf(
        MovementType.AJUSTE_POSITIVO,
        MovementType.AJUSTE_NEGATIVO,
        MovementType.RETORNO
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ajuste / Retorno de Inventario") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { productMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("${selectedProduct.sku} (${formatQty(selectedProduct.currentStock)} ${selectedProduct.uom})")
                }
                DropdownMenu(expanded = productMenuExpanded, onDismissRequest = { productMenuExpanded = false }) {
                    products.forEach { prod ->
                        DropdownMenuItem(
                            text = { Text("${prod.sku} — ${prod.description} (Disp: ${formatQty(prod.currentStock)})") },
                            onClick = { selectedProduct = prod; productMenuExpanded = false }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    adjustableTypes.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            label = {
                                Text(
                                    when (t) {
                                        MovementType.AJUSTE_POSITIVO -> "+ Ajuste"
                                        MovementType.AJUSTE_NEGATIVO -> "- Ajuste"
                                        else -> "Retorno"
                                    }
                                )
                            }
                        )
                    }
                }

                OutlinedTextField(qtyText, { qtyText = it }, label = { Text("Cantidad (${selectedProduct.uom}) *") }, singleLine = true)
                OutlinedTextField(docRef, { docRef = it }, label = { Text("Documento Referencia") }, singleLine = true)
                OutlinedTextField(notes, { notes = it }, label = { Text("Observación / Motivo") })
            }
        },
        confirmButton = {
            val qty = qtyText.toDoubleOrNull() ?: 0.0
            Button(
                onClick = { onConfirm(selectedProduct, selectedType, qty, docRef, notes) },
                enabled = qty > 0.0
            ) { Text("Registrar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
