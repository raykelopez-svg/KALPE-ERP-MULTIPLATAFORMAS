package com.kalpe.app.ui.screens.distribution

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.distribution.DispatchLoad
import com.kalpe.app.data.distribution.DispatchLoadItem
import com.kalpe.app.data.distribution.DispatchLoadType
import com.kalpe.app.data.distribution.DistributionCalculator
import com.kalpe.app.data.distribution.OrderMode
import com.kalpe.app.data.distribution.PriceList
import com.kalpe.app.data.distribution.PriceListItem
import com.kalpe.app.data.distribution.PromoRule
import com.kalpe.app.data.distribution.SalesChannel
import com.kalpe.app.data.distribution.SalesOrder
import com.kalpe.app.data.distribution.SalesOrderItem
import com.kalpe.app.data.distribution.SalesOrderStatus
import com.kalpe.app.data.industrial.Warehouse
import com.kalpe.app.data.model.ClientInvoice
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.CompanyFixedAsset
import com.kalpe.app.data.model.Product
import com.kalpe.app.ui.components.formatQty
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.ui.theme.kalpeColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PriceListDialog(
    initial: PriceList?,
    products: List<Product>,
    onDismiss: () -> Unit,
    onSave: (name: String, channel: SalesChannel, currency: String, items: List<PriceListItem>, active: Boolean) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var channel by remember { mutableStateOf(initial?.channelEnum() ?: SalesChannel.MAYORISTA) }
    var currency by remember { mutableStateOf(initial?.currency ?: "USD") }
    var active by remember { mutableStateOf(initial?.active ?: true) }
    var items by remember { mutableStateOf(initial?.parsedItems().orEmpty()) }
    var selectedProduct by remember { mutableStateOf(products.firstOrNull()) }
    var basePriceText by remember { mutableStateOf("") }
    var minPromoQtyText by remember { mutableStateOf("12") }
    var promoPriceText by remember { mutableStateOf("") }
    var bonusQtyText by remember { mutableStateOf("1") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nueva Lista de Precios" else "Editar ${initial.name}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre de Tarifa *") },
                    placeholder = { Text("Ej: Mayorista Carabobo / Bodegas") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pricelist_name_input")
                )
                Text("Canal Comercial", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SalesChannel.entries.forEach { ch ->
                        FilterChip(
                            selected = channel == ch,
                            onClick = { channel = ch },
                            label = { Text(ch.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("USD", "VES").forEach { cur ->
                            FilterChip(
                                selected = currency == cur,
                                onClick = { currency = cur },
                                label = { Text(cur) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Activa", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.width(6.dp))
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }

                HorizontalDivider()
                Text("Agregar SKU con Escala / Bonificación (ej: 12+1)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    products.take(10).forEach { prod ->
                        FilterChip(
                            selected = selectedProduct?.id == prod.id,
                            onClick = {
                                selectedProduct = prod
                                if (basePriceText.isBlank() && prod.averageCostUsd > 0) {
                                    basePriceText = String.format(Locale.US, "%.2f", prod.averageCostUsd * 1.35)
                                }
                            },
                            label = { Text(prod.sku) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = basePriceText,
                        onValueChange = { basePriceText = it },
                        label = { Text("Precio Base ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minPromoQtyText,
                        onValueChange = { minPromoQtyText = it },
                        label = { Text("Escala >=") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = promoPriceText,
                        onValueChange = { promoPriceText = it },
                        label = { Text("Precio Escala") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = bonusQtyText,
                        onValueChange = { bonusQtyText = it },
                        label = { Text("Bonif. (+Und)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }
                OutlinedButton(
                    onClick = {
                        val prod = selectedProduct ?: return@OutlinedButton
                        val baseP = basePriceText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: (prod.averageCostUsd * 1.3)
                        val minQ = minPromoQtyText.toDoubleOrNull() ?: 0.0
                        val promoP = promoPriceText.toDoubleOrNull() ?: baseP
                        val bonusQ = bonusQtyText.toDoubleOrNull() ?: 0.0
                        val rules = if (minQ > 0.0 && (promoP != baseP || bonusQ > 0.0)) {
                            listOf(PromoRule(minQty = minQ, unitPriceUsd = promoP, bonusQty = bonusQ))
                        } else emptyList()
                        val entry = PriceListItem(
                            productId = prod.id,
                            productSku = prod.sku,
                            productName = prod.description,
                            salesUom = prod.salesUom.ifBlank { prod.uom },
                            basePriceUsd = baseP,
                            promoRules = rules
                        )
                        items = items.filterNot { it.productId == prod.id } + entry
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Añadir / Actualizar Producto en Tarifa")
                }

                items.forEach { it ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${it.productSku} — ${it.productName}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                val promoTxt = it.promoRules.firstOrNull()?.let { r ->
                                    " | >=${r.minQty.toInt()}: ${formatUsd(r.unitPriceUsd)} (+${r.bonusQty.toInt()} bonif.)"
                                }.orEmpty()
                                Text("Base: ${formatUsd(it.basePriceUsd)} / ${it.salesUom}$promoTxt", style = MaterialTheme.typography.labelSmall)
                            }
                            IconButton(onClick = { items = items.filterNot { x -> x.productId == it.productId } }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Quitar ítem")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, channel, currency, items, active) },
                enabled = name.trim().length >= 2 && items.isNotEmpty(),
                modifier = Modifier.testTag("pricelist_save_button")
            ) {
                Text("Guardar Lista")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateSalesOrderDialog(
    clients: List<ClientSite>,
    products: List<Product>,
    priceLists: List<PriceList>,
    clientInvoices: List<ClientInvoice>,
    activeRoleCode: String,
    onDismiss: () -> Unit,
    onCreate: (
        client: ClientSite,
        priceListId: String,
        orderMode: OrderMode,
        items: List<SalesOrderItem>,
        paymentType: String,
        deliveryDate: String,
        notes: String,
        creditOverride: Boolean
    ) -> Unit
) {
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var selectedClient by remember { mutableStateOf(clients.firstOrNull()) }
    var orderMode by remember { mutableStateOf(OrderMode.PREVENTA) }
    var paymentType by remember { mutableStateOf("CREDITO") }
    var deliveryDate by remember { mutableStateOf(today) }
    var notes by remember { mutableStateOf("") }
    var creditOverride by remember { mutableStateOf(false) }

    val activePriceList = remember(selectedClient, priceLists) {
        priceLists.firstOrNull { it.id == selectedClient?.priceListId && it.active }
            ?: priceLists.firstOrNull { it.channel == selectedClient?.salesChannel && it.active }
            ?: priceLists.firstOrNull { it.active }
    }

    var selectedProduct by remember { mutableStateOf(products.firstOrNull()) }
    var qtyText by remember { mutableStateOf("12") }
    var orderItems by remember { mutableStateOf<List<SalesOrderItem>>(emptyList()) }

    val subtotal = orderItems.sumOf { it.lineTotalUsd }
    val iva = orderItems.sumOf { it.lineTotalUsd * (it.ivaPercent / 100.0) }
    val total = subtotal + iva

    val creditCheck = remember(selectedClient, clientInvoices, total, paymentType, creditOverride) {
        selectedClient?.let {
            DistributionCalculator.checkClientCredit(
                client = it,
                clientInvoices = clientInvoices,
                newOrderTotalUsd = total,
                todayIso = today,
                isCashOrder = paymentType == "CONTADO",
                creditOverrideApproved = creditOverride
            )
        }
    }
    val canOverride = activeRoleCode.uppercase(Locale.ROOT) in setOf("GERENCIA", "ADMINISTRACION")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuevo Pedido / Preventa DSD") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Cliente en Ruta", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    clients.take(10).forEach { c ->
                        FilterChip(
                            selected = selectedClient?.id == c.id,
                            onClick = { selectedClient = c },
                            label = { Text(c.name.take(20)) }
                        )
                    }
                }
                if (activePriceList != null) {
                    Text("Tarifa aplicada: ${activePriceList.name} (${activePriceList.channelEnum().label})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(OrderMode.PREVENTA, OrderMode.AUTOVENTA).forEach { m ->
                        FilterChip(selected = orderMode == m, onClick = { orderMode = m }, label = { Text(m.label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("CONTADO", "CREDITO").forEach { pt ->
                        FilterChip(selected = paymentType == pt, onClick = { paymentType = pt }, label = { Text(pt) })
                    }
                }

                if (creditCheck != null && !creditCheck.allowed) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.width(6.dp))
                                Text(creditCheck.blockedReason, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.Bold)
                            }
                            if (canOverride) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = creditOverride, onCheckedChange = { creditOverride = it })
                                    Text("Desbloquear excepción (Gerencia/Admin)", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text("Agregar Ítems al Pedido", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    products.take(10).forEach { p ->
                        FilterChip(selected = selectedProduct?.id == p.id, onClick = { selectedProduct = p }, label = { Text(p.sku) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text("Cant.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val prod = selectedProduct ?: return@Button
                            val qty = qtyText.toDoubleOrNull()?.coerceAtLeast(0.1) ?: return@Button
                            val listItem = activePriceList?.parsedItems()?.firstOrNull { it.productId == prod.id }
                            val fallback = if (prod.averageCostUsd > 0) prod.averageCostUsd * 1.3 else 1.0
                            val resolved = DistributionCalculator.resolvePriceForQty(listItem, qty, fallback)
                            val line = SalesOrderItem(
                                productId = prod.id,
                                productSku = prod.sku,
                                productName = prod.description,
                                uom = listItem?.salesUom ?: prod.salesUom.ifBlank { prod.uom },
                                quantity = qty,
                                bonusQty = resolved.bonusQty,
                                unitPriceUsd = resolved.unitPriceUsd,
                                ivaPercent = prod.ivaPercent,
                                lineTotalUsd = qty * resolved.unitPriceUsd
                            )
                            orderItems = orderItems.filterNot { it.productId == prod.id } + line
                        }
                    ) {
                        Text("Añadir")
                    }
                }

                orderItems.forEach { line ->
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${line.productSku} x ${formatQty(line.quantity)} ${line.uom}" + if (line.bonusQty > 0) " (+${line.bonusQty.toInt()} bonif.)" else "", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Text("Unit: ${formatUsd(line.unitPriceUsd)} • Subtotal: ${formatUsd(line.lineTotalUsd)}", style = MaterialTheme.typography.labelSmall)
                        }
                        IconButton(onClick = { orderItems = orderItems.filterNot { it.productId == line.productId } }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Quitar producto")
                        }
                    }
                }

                OutlinedTextField(
                    value = deliveryDate,
                    onValueChange = { deliveryDate = it },
                    label = { Text("Fecha Entrega (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones de Ruta") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Total Pedido (IVA incl.): ${formatUsd(total)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cli = selectedClient ?: return@Button
                    onCreate(cli, activePriceList?.id.orEmpty(), orderMode, orderItems, paymentType, deliveryDate, notes, creditOverride)
                },
                enabled = selectedClient != null && orderItems.isNotEmpty() && (creditCheck?.allowed == true || creditOverride),
                modifier = Modifier.testTag("sales_order_save_button")
            ) {
                Text("Confirmar Pedido")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateDispatchLoadDialog(
    warehouses: List<Warehouse>,
    vehicles: List<CompanyFixedAsset>,
    pendingOrders: List<SalesOrder>,
    productsById: Map<String, Product>,
    onDismiss: () -> Unit,
    onDispatch: (
        warehouse: Warehouse,
        loadType: DispatchLoadType,
        driverName: String,
        sellerName: String,
        vehiclePlate: String,
        vehicleName: String,
        maxCapacityKg: Double,
        selectedOrders: List<SalesOrder>,
        lines: List<DispatchLoadItem>,
        notes: String
    ) -> Unit
) {
    var selectedWh by remember { mutableStateOf(warehouses.firstOrNull { it.active } ?: warehouses.firstOrNull()) }
    var loadType by remember { mutableStateOf(DispatchLoadType.DESPACHO_PREVENTA) }
    val fleet = remember(vehicles) { vehicles.filter { it.vehiclePlate.isNotBlank() || it.category.contains("Veh", ignoreCase = true) } }
    var selectedVehicle by remember { mutableStateOf(fleet.firstOrNull()) }
    var driverName by remember { mutableStateOf(selectedVehicle?.defaultDriverName ?: "") }
    var sellerName by remember { mutableStateOf("") }
    var vehiclePlate by remember { mutableStateOf(selectedVehicle?.vehiclePlate ?: "") }
    var vehicleName by remember { mutableStateOf(selectedVehicle?.name ?: "Camión Reparto") }
    var maxCapacityText by remember { mutableStateOf("3500") }
    var notes by remember { mutableStateOf("") }
    var selectedOrderIds by remember { mutableStateOf(pendingOrders.take(5).map { it.id }.toSet()) }

    val selectedOrders = remember(pendingOrders, selectedOrderIds) {
        pendingOrders.filter { it.id in selectedOrderIds }
    }
    val consolidatedLines = remember(selectedOrders, productsById) {
        val grouped = linkedMapOf<String, DispatchLoadItem>()
        selectedOrders.forEach { ord ->
            ord.parsedItems().forEach { item ->
                val totalNeeded = item.quantity + item.bonusQty
                val existing = grouped[item.productId]
                val prod = productsById[item.productId]
                if (existing == null) {
                    grouped[item.productId] = DispatchLoadItem(
                        productId = item.productId,
                        productSku = item.productSku,
                        productName = item.productName,
                        uom = item.uom,
                        loadedQty = totalNeeded,
                        unitWeightKg = prod?.unitWeightKg ?: 0.0,
                        unitPriceUsd = item.unitPriceUsd
                    )
                } else {
                    grouped[item.productId] = existing.copy(loadedQty = existing.loadedQty + totalNeeded)
                }
            }
        }
        grouped.values.toList()
    }
    val totalWeightKg = remember(consolidatedLines, productsById) {
        DistributionCalculator.calculateLoadWeightKg(consolidatedLines, productsById)
    }
    val maxCapKg = maxCapacityText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val overweight = maxCapKg > 0.0 && totalWeightKg > maxCapKg + 0.05

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Consolidar Carga de Camión DSD") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Almacén de Salida", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    warehouses.forEach { wh ->
                        FilterChip(selected = selectedWh?.id == wh.id, onClick = { selectedWh = wh }, label = { Text(wh.name) })
                    }
                }
                if (fleet.isNotEmpty()) {
                    Text("Unidad de Flota", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        fleet.forEach { veh ->
                            FilterChip(
                                selected = selectedVehicle?.id == veh.id,
                                onClick = {
                                    selectedVehicle = veh
                                    vehiclePlate = veh.vehiclePlate
                                    vehicleName = veh.name
                                    if (veh.defaultDriverName.isNotBlank()) driverName = veh.defaultDriverName
                                },
                                label = { Text("${veh.name} (${veh.vehiclePlate})") }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = driverName, onValueChange = { driverName = it }, label = { Text("Chofer *") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = vehiclePlate, onValueChange = { vehiclePlate = it }, label = { Text("Placa *") }, singleLine = true, modifier = Modifier.weight(0.7f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = sellerName, onValueChange = { sellerName = it }, label = { Text("Vendedor Ruta") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        value = maxCapacityText,
                        onValueChange = { maxCapacityText = it },
                        label = { Text("Cap. Máx (kg)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }

                Text("Pedidos Confirmados a Consolidar (${selectedOrders.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                if (pendingOrders.isEmpty()) {
                    Text("No hay pedidos CONFIRMADO pendientes de despacho.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    pendingOrders.forEach { ord ->
                        val checked = ord.id in selectedOrderIds
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedOrderIds = if (it) selectedOrderIds + ord.id else selectedOrderIds - ord.id
                                }
                            )
                            Text("${ord.orderCode} • ${ord.clientName} (${formatUsd(ord.totalUsd)})", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (overweight) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, if (overweight) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            "Peso Consolidado: ${String.format(Locale.US, "%.1f", totalWeightKg)} kg / ${String.format(Locale.US, "%.0f", maxCapKg)} kg",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (overweight) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text("${consolidatedLines.size} SKU(s) consolidados con picking FEFO automático.", style = MaterialTheme.typography.labelSmall)
                    }
                }

                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notas de Despacho") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val wh = selectedWh ?: return@Button
                    onDispatch(wh, loadType, driverName, sellerName, vehiclePlate, vehicleName, maxCapKg, selectedOrders, consolidatedLines, notes)
                },
                enabled = selectedWh != null && driverName.isNotBlank() && vehiclePlate.isNotBlank() && consolidatedLines.isNotEmpty() && !overweight,
                modifier = Modifier.testTag("dispatch_load_confirm_button")
            ) {
                Text("Despachar Camión")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettleDispatchLoadDialog(
    load: DispatchLoad,
    linkedOrders: List<SalesOrder>,
    clients: List<ClientSite>,
    onDismiss: () -> Unit,
    onSettle: (
        settledItems: List<DispatchLoadItem>,
        cashUsd: Double,
        transferUsd: Double,
        posUsd: Double,
        creditUsd: Double,
        returnableClient: ClientSite?,
        returnableSku: String,
        returnableName: String,
        deliveredContainers: Int,
        collectedContainers: Int,
        depositUsd: Double,
        notes: String
    ) -> Unit
) {
    var items by remember { mutableStateOf(load.parsedItems()) }
    var cashText by remember { mutableStateOf("0") }
    var transferText by remember { mutableStateOf("0") }
    var posText by remember { mutableStateOf("0") }
    val defaultCredit = remember(linkedOrders) {
        linkedOrders.filter { !it.paymentType.equals("CONTADO", ignoreCase = true) }.sumOf { it.totalUsd }
    }
    var creditText by remember { mutableStateOf(String.format(Locale.US, "%.2f", defaultCredit)) }
    var notes by remember { mutableStateOf("") }
    var includeReturnables by remember { mutableStateOf(false) }
    var retClient by remember { mutableStateOf(clients.firstOrNull { c -> linkedOrders.any { it.clientId == c.id } } ?: clients.firstOrNull()) }
    var retSku by remember { mutableStateOf("ENV-GAV24") }
    var retName by remember { mutableStateOf("Gavera Plástica Retornable") }
    var retDelivText by remember { mutableStateOf("0") }
    var retCollText by remember { mutableStateOf("0") }
    var retDepText by remember { mutableStateOf("5") }

    val breakdown = remember(items, cashText, transferText, posText, creditText) {
        DistributionCalculator.calculateSettlement(
            items = items,
            cashCollectedUsd = cashText.toDoubleOrNull() ?: 0.0,
            transferCollectedUsd = transferText.toDoubleOrNull() ?: 0.0,
            posCollectedUsd = posText.toDoubleOrNull() ?: 0.0,
            creditAssignedUsd = creditText.toDoubleOrNull() ?: 0.0
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Liquidar Carga ${load.loadCode}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("1. Conteo Físico Retorno vs Dañado", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                items.forEachIndexed { idx, item ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${item.productSku} — ${item.productName} (Cargado: ${formatQty(item.loadedQty)} ${item.uom})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = if (item.returnedGoodQty == 0.0) "" else item.returnedGoodQty.toString(),
                                    onValueChange = { raw ->
                                        val v = (raw.toDoubleOrNull() ?: 0.0).coerceIn(0.0, item.loadedQty)
                                        items = items.toMutableList().also { it[idx] = item.copy(returnedGoodQty = v) }
                                    },
                                    label = { Text("Retorno Bueno") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = if (item.damagedQty == 0.0) "" else item.damagedQty.toString(),
                                    onValueChange = { raw ->
                                        val v = (raw.toDoubleOrNull() ?: 0.0).coerceIn(0.0, (item.loadedQty - item.returnedGoodQty).coerceAtLeast(0.0))
                                        items = items.toMutableList().also { it[idx] = item.copy(damagedQty = v) }
                                    },
                                    label = { Text("Dañado/Merma") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            val sold = (item.loadedQty - item.returnedGoodQty - item.damagedQty).coerceAtLeast(0.0)
                            Text("Entregado neto: ${formatQty(sold)} ${item.uom} • Facturable: ${formatUsd(sold * item.unitPriceUsd)}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                HorizontalDivider()
                Text("2. Cuadre de Cobranza (Efectivo, Transf, POS, Crédito)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = cashText, onValueChange = { cashText = it }, label = { Text("Efectivo $") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = transferText, onValueChange = { transferText = it }, label = { Text("Transf. $") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = posText, onValueChange = { posText = it }, label = { Text("POS / Zelle $") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = creditText, onValueChange = { creditText = it }, label = { Text("Crédito $") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (breakdown.balanced) kalpeColors.successContainer else MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Facturable Neto: ${formatUsd(breakdown.expectedBillableUsd)} | Declarado: ${formatUsd(breakdown.totalCollectedAndCreditUsd)}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text("Diferencia de Caja: ${formatUsd(breakdown.cashDifferenceUsd)}", style = MaterialTheme.typography.labelSmall)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = includeReturnables, onCheckedChange = { includeReturnables = it })
                    Text("Registrar entrega/retorno de envases retornables", style = MaterialTheme.typography.labelMedium)
                }
                if (includeReturnables) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        clients.take(6).forEach { c ->
                            FilterChip(selected = retClient?.id == c.id, onClick = { retClient = c }, label = { Text(c.name.take(18)) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = retSku, onValueChange = { retSku = it }, label = { Text("SKU Envase") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = retDepText, onValueChange = { retDepText = it }, label = { Text("Depósito $") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(0.7f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = retDelivText, onValueChange = { retDelivText = it }, label = { Text("Entregados (+)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = retCollText, onValueChange = { retCollText = it }, label = { Text("Recogidos (-)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Observaciones de Cierre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSettle(
                        items,
                        cashText.toDoubleOrNull() ?: 0.0,
                        transferText.toDoubleOrNull() ?: 0.0,
                        posText.toDoubleOrNull() ?: 0.0,
                        creditText.toDoubleOrNull() ?: 0.0,
                        if (includeReturnables) retClient else null,
                        retSku,
                        retName,
                        retDelivText.toIntOrNull() ?: 0,
                        retCollText.toIntOrNull() ?: 0,
                        retDepText.toDoubleOrNull() ?: 0.0,
                        notes
                    )
                },
                modifier = Modifier.testTag("dispatch_settle_confirm_button")
            ) {
                Text("Cerrar y Liquidar Ruta")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
