package com.kalpe.app.ui.screens.pos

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.TableRestaurant
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.pos.PosKdsItemStatus
import com.kalpe.app.data.pos.PosKdsStation
import com.kalpe.app.data.pos.PosOrder
import com.kalpe.app.data.pos.PosOrderStatus
import com.kalpe.app.data.pos.PosTable
import com.kalpe.app.data.pos.PosTableStatus
import com.kalpe.app.data.pos.PosTableZone
import com.kalpe.app.ui.components.ErpElevatedCard
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatBs
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.ui.theme.kalpeColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PosTablesKdsTab(
    tables: List<PosTable>,
    orders: List<PosOrder>,
    bcvRate: Double,
    canManageTables: Boolean,
    canCharge: Boolean,
    onSelectTableForOrder: (PosTable, PosOrder?) -> Unit,
    onMarkTablePorCobrar: (PosTable) -> Unit,
    onSaveTable: (String?, String, String, PosTableZone, Int, String) -> Unit,
    onDeleteTable: (PosTable) -> Unit,
    onAdvanceKdsItem: (PosOrder, Int, PosKdsItemStatus) -> Unit,
    onPrintPrecheckPdf: (PosOrder) -> Unit,
    onPrintCommandPdf: (PosOrder, PosKdsStation?) -> Unit
) {
    var subMode by remember { mutableIntStateOf(0) } // 0 = Mesas, 1 = KDS Cocina/Barra
    var zoneFilter by remember { mutableStateOf<PosTableZone?>(null) }
    var stationFilter by remember { mutableStateOf<PosKdsStation?>(null) }
    var editingTable by remember { mutableStateOf<PosTable?>(null) }
    var showTableDialog by remember { mutableStateOf(false) }

    val activeKdsOrders = remember(orders) {
        orders
            .filter {
                it.statusEnum() == PosOrderStatus.ABIERTA || it.statusEnum() == PosOrderStatus.EN_COCINA
            }
            .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
    }

    val filteredTables = remember(tables, zoneFilter) {
        if (zoneFilter == null) tables else tables.filter { it.zoneEnum() == zoneFilter }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = subMode == 0,
                    onClick = { subMode = 0 },
                    leadingIcon = { Icon(Icons.Rounded.TableRestaurant, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Mesas (${tables.size})") },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("pos_subtab_tables")
                )
                FilterChip(
                    selected = subMode == 1,
                    onClick = { subMode = 1 },
                    leadingIcon = { Icon(Icons.Rounded.Restaurant, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("KDS Cocina (${activeKdsOrders.size})") },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("pos_subtab_kds")
                )
            }
            if (subMode == 0 && canManageTables) {
                Button(
                    onClick = {
                        editingTable = null
                        showTableDialog = true
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("pos_new_table_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Mesa")
                }
            }
        }

        if (subMode == 0) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = zoneFilter == null,
                    onClick = { zoneFilter = null },
                    label = { Text("Todas zonas") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                PosTableZone.entries.forEach { z ->
                    FilterChip(
                        selected = zoneFilter == z,
                        onClick = { zoneFilter = if (zoneFilter == z) null else z },
                        label = { Text(z.label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            if (filteredTables.isEmpty()) {
                ErpEmptyState(
                    icon = Icons.Rounded.TableRestaurant,
                    title = "Sin mesas configuradas",
                    subtitle = "Crea mesas por zona (Salón, Terraza, Barra, VIP) para gestionar cuentas abiertas y comandas."
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 185.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filteredTables, key = { it.id }) { table ->
                        val activeOrder = orders.firstOrNull { it.id == table.activeOrderId }
                        val st = table.statusEnum()
                        val (bgColor, fgColor) = when (st) {
                            PosTableStatus.LIBRE -> kalpeColors.successContainer to kalpeColors.success
                            PosTableStatus.OCUPADA -> kalpeColors.warningContainer to kalpeColors.warning
                            PosTableStatus.POR_COBRAR -> kalpeColors.dangerContainer to kalpeColors.danger
                            PosTableStatus.RESERVADA -> kalpeColors.navyContainer to kalpeColors.navy
                        }
                        val elapsedMin = activeOrder?.createdAt?.seconds?.let { sec ->
                            ((System.currentTimeMillis() / 1000L - sec) / 60L).coerceAtLeast(0L)
                        }

                        Surface(
                            onClick = { onSelectTableForOrder(table, activeOrder) },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.5.dp, fgColor.copy(alpha = 0.55f)),
                            modifier = Modifier.testTag("pos_table_card_${table.tableCode}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = table.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${table.tableCode} • ${table.zoneEnum().label} • ${table.capacity}p",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (canManageTables) {
                                        IconButton(
                                            onClick = {
                                                editingTable = table
                                                showTableDialog = true
                                            }
                                        ) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "Editar mesa ${table.name}", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }

                                StatusPill(
                                    label = st.label + if (elapsedMin != null) " • ${elapsedMin}m" else "",
                                    containerColor = bgColor,
                                    contentColor = fgColor
                                )

                                if (activeOrder != null) {
                                    Text(
                                        text = "${formatUsd(activeOrder.totalUsd)} (${formatBs(activeOrder.totalUsd, bcvRate)})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = { onPrintPrecheckPdf(activeOrder) },
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Precuenta", maxLines = 1)
                                        }
                                        if (canCharge && st == PosTableStatus.OCUPADA) {
                                            OutlinedButton(
                                                onClick = { onMarkTablePorCobrar(table) },
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) { Text("Por Cobrar", maxLines = 1) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = stationFilter == null,
                    onClick = { stationFilter = null },
                    label = { Text("Todas estaciones") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                PosKdsStation.entries.forEach { st ->
                    FilterChip(
                        selected = stationFilter == st,
                        onClick = { stationFilter = if (stationFilter == st) null else st },
                        label = { Text(st.label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            if (activeKdsOrders.isEmpty()) {
                ErpEmptyState(
                    icon = Icons.Rounded.Restaurant,
                    title = "Sin comandas pendientes",
                    subtitle = "Las órdenes enviadas a Cocina o Barra aparecerán aquí en tiempo real."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(activeKdsOrders, key = { it.id }) { order ->
                        val items = order.parsedItems().mapIndexedNotNull { idx, it ->
                            if (stationFilter == null || it.station == stationFilter?.code) idx to it else null
                        }
                        if (items.isNotEmpty()) {
                            val elapsedMin = order.createdAt?.seconds?.let { sec ->
                                ((System.currentTimeMillis() / 1000L - sec) / 60L).coerceAtLeast(0L)
                            } ?: 0L
                            val (timeBg, timeFg) = when {
                                elapsedMin >= 25L -> kalpeColors.dangerContainer to kalpeColors.danger
                                elapsedMin >= 15L -> kalpeColors.warningContainer to kalpeColors.warning
                                else -> kalpeColors.successContainer to kalpeColors.success
                            }

                            ErpElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${order.ticketCode} • ${order.tableName.ifBlank { order.channelEnum().label }}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Atiende: ${order.waiterName.ifBlank { order.cashierName }} • ${order.customerName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            StatusPill(label = "${elapsedMin} min", containerColor = timeBg, contentColor = timeFg)
                                            IconButton(onClick = { onPrintCommandPdf(order, stationFilter) }) {
                                                Icon(Icons.Rounded.Print, contentDescription = "Imprimir comanda ${order.ticketCode}")
                                            }
                                        }
                                    }

                                    HorizontalDivider()

                                    items.forEach { (itemIndex, item) ->
                                        val kdsState = PosKdsItemStatus.fromCode(item.kdsStatus)
                                        val (stBg, stFg) = when (kdsState) {
                                            PosKdsItemStatus.PENDIENTE -> kalpeColors.slateContainer to kalpeColors.slate
                                            PosKdsItemStatus.PREPARANDO -> kalpeColors.warningContainer to kalpeColors.warning
                                            PosKdsItemStatus.LISTO -> kalpeColors.successContainer to kalpeColors.success
                                            PosKdsItemStatus.ENTREGADO -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                Text(
                                                    text = "${item.quantity}x ${item.description}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                if (item.modifiers.isNotEmpty()) {
                                                    Text(
                                                        text = ">> ${item.modifiers.joinToString(" | ")}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = kalpeColors.danger
                                                    )
                                                }
                                            }
                                            Button(
                                                onClick = {
                                                    if (kdsState != PosKdsItemStatus.ENTREGADO) {
                                                        onAdvanceKdsItem(order, itemIndex, kdsState.nextStatus())
                                                    }
                                                },
                                                enabled = kdsState != PosKdsItemStatus.ENTREGADO,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = stBg,
                                                    contentColor = stFg
                                                ),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("kds_advance_${order.ticketCode}_$itemIndex")
                                            ) {
                                                Text(
                                                    text = if (kdsState == PosKdsItemStatus.ENTREGADO) "Entregado" else "${kdsState.label} ->",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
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

    if (showTableDialog) {
        PosTableEditorDialog(
            existing = editingTable,
            onDismiss = { showTableDialog = false },
            onSave = { code, name, zone, cap, notes ->
                onSaveTable(editingTable?.id, code, name, zone, cap, notes)
                showTableDialog = false
            },
            onDelete = if (editingTable != null && editingTable!!.statusEnum() == PosTableStatus.LIBRE) {
                {
                    onDeleteTable(editingTable!!)
                    showTableDialog = false
                }
            } else null
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PosTableEditorDialog(
    existing: PosTable?,
    onDismiss: () -> Unit,
    onSave: (String, String, PosTableZone, Int, String) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var code by remember { mutableStateOf(existing?.tableCode ?: "") }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var zone by remember { mutableStateOf(existing?.zoneEnum() ?: PosTableZone.SALON) }
    var capacity by remember { mutableStateOf((existing?.capacity ?: 4).toString()) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nueva Mesa / Barra" else "Editar ${existing.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = { Text("Código *") },
                        placeholder = { Text("M-01") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("pos_table_code_input")
                    )
                    OutlinedTextField(
                        value = capacity,
                        onValueChange = { capacity = it },
                        label = { Text("Puestos") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre visible *") },
                    placeholder = { Text("Mesa 1 - Ventana") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pos_table_name_input")
                )
                Text("Zona:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PosTableZone.entries.forEach { z ->
                        FilterChip(
                            selected = zone == z,
                            onClick = { zone = z },
                            label = { Text(z.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notas (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = kalpeColors.danger)
                        Spacer(Modifier.width(6.dp))
                        Text("Eliminar Mesa", color = kalpeColors.danger)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cap = (capacity.toIntOrNull() ?: 4).coerceIn(1, 50)
                    onSave(code.trim().uppercase(), name.trim(), zone, cap, notes.trim())
                },
                enabled = code.trim().isNotEmpty() && name.trim().isNotEmpty(),
                modifier = Modifier.heightIn(min = 48.dp).testTag("pos_save_table_button")
            ) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancelar") }
        }
    )
}
