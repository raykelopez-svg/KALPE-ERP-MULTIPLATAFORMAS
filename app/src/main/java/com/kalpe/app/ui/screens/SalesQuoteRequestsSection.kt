package com.kalpe.app.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RequestQuote
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.SalesQuoteRequest
import com.kalpe.app.data.model.SalesQuoteRequestItem
import com.kalpe.app.data.model.SalesQuoteSupplierOffer
import com.kalpe.app.data.model.Supplier
import com.kalpe.app.data.network.BcvRateService
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatQty
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.ui.theme.kalpeColors
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot
import java.util.Locale

/**
 * Tab inside Purchases (`PurchaseApprovalsScreen`) where Purchases responds to Sales quote requests
 * with comparative supplier costs ONLY (no sale price or client margin in Purchases).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PurchasesSalesQuotesTab(
    snapshot: ErpWorkspaceSnapshot,
    responderName: String,
    onSaveSalesQuoteRequest: (
        existingId: String?,
        companyId: String,
        requestCode: String,
        salesOpportunityId: String,
        salesProposalCode: String,
        clientName: String,
        requestDate: String,
        status: String,
        items: List<SalesQuoteRequestItem>,
        notes: String,
        purchasesNotes: String,
        respondedByName: String
    ) -> Unit,
    onDeleteSalesQuoteRequest: (String) -> Unit
) {
    val company = snapshot.activeCompany
    var filterStatus by remember { mutableStateOf<String?>(null) }
    var respondingTarget by remember { mutableStateOf<SalesQuoteRequest?>(null) }

    val requests = snapshot.salesQuoteRequests
    val filtered = remember(requests, filterStatus) {
        if (filterStatus == null) requests else requests.filter { it.status.equals(filterStatus, ignoreCase = true) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("purchases_sales_quotes_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Solicitudes de Cotización desde Ventas",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Ventas solicita búsqueda de costos de ítems sin codificar o faltantes. Compras carga únicamente ofertas de costo de proveedores (sin precio de venta) y devuelve el comparativo a Ventas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(selected = filterStatus == null, onClick = { filterStatus = null }, label = { Text("Todas (${requests.size})") })
                FilterChip(
                    selected = filterStatus == "PENDIENTE_COMPRAS",
                    onClick = { filterStatus = if (filterStatus == "PENDIENTE_COMPRAS") null else "PENDIENTE_COMPRAS" },
                    label = { Text("Pendientes (${requests.count { it.status == "PENDIENTE_COMPRAS" }})") }
                )
                FilterChip(
                    selected = filterStatus == "COTIZADO_PARA_VENTAS",
                    onClick = { filterStatus = if (filterStatus == "COTIZADO_PARA_VENTAS") null else "COTIZADO_PARA_VENTAS" },
                    label = { Text("Cotizadas (${requests.count { it.status == "COTIZADO_PARA_VENTAS" }})") }
                )
                FilterChip(
                    selected = filterStatus == "SELECCIONADO_VENTAS",
                    onClick = { filterStatus = if (filterStatus == "SELECCIONADO_VENTAS") null else "SELECCIONADO_VENTAS" },
                    label = { Text("Aplicadas (${requests.count { it.status == "SELECCIONADO_VENTAS" }})") }
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                ErpEmptyState(
                    icon = Icons.Rounded.RequestQuote,
                    title = "Sin solicitudes desde Ventas",
                    subtitle = "Cuando Ventas solicite cotizar un producto sin codificar o sin stock, aparecerá aquí para que Compras cargue proveedores y costos."
                )
            }
        } else {
            items(filtered, key = { it.id }) { req ->
                val parsedItems = remember(req.items) { req.parsedItems() }
                val (stBg, stFg, stLabel) = when (req.status.uppercase(Locale.ROOT)) {
                    "COTIZADO_PARA_VENTAS" -> Triple(kalpeColors.successContainer, kalpeColors.success, "Cotizado para Ventas")
                    "SELECCIONADO_VENTAS" -> Triple(kalpeColors.slateContainer, kalpeColors.slate, "Aplicado en Ventas")
                    else -> Triple(kalpeColors.warningContainer, kalpeColors.warning, "Pendiente Compras")
                }
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${req.requestCode.ifBlank { "SOL-VTA" }} • ${req.clientName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Solicitó: ${req.requestedByName.ifBlank { "Ventas" }} • ${req.requestDate}" +
                                        if (req.effectiveProposalCode().isNotBlank()) " • Prop. ${req.effectiveProposalCode()}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(stLabel, stBg, stFg)
                        }
                        if (req.notes.isNotBlank()) {
                            Text("Notas Ventas: ${req.notes}", style = MaterialTheme.typography.bodySmall)
                        }
                        parsedItems.forEach { item ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            item.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            "${formatQty(item.quantity)} ${item.uom}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (item.specs.isNotBlank()) {
                                        Text(
                                            "Especificaciones: ${item.specs}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (item.uncataloged) {
                                        Text(
                                            "Sin codificar (codificación corresponde solo a Almacén)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = kalpeColors.warning
                                        )
                                    }
                                    if (item.offers.isNotEmpty()) {
                                        item.offers.forEach { off ->
                                            Text(
                                                "• ${off.supplierName}: ${formatUsd(off.unitCostUsd)} ${if (off.includesIva) "(IVA inc.)" else "+ IVA"}" +
                                                    if (off.deliveryDays > 0) " • ${off.deliveryDays}d" else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = kalpeColors.success,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (req.purchasesNotes.isNotBlank()) {
                            Text(
                                "Respuesta Compras (${req.respondedByName.ifBlank { "Compras" }}): ${req.purchasesNotes}",
                                style = MaterialTheme.typography.labelSmall,
                                color = kalpeColors.navy
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { respondingTarget = req },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("respond_sales_quote_${req.id}")
                            ) {
                                Icon(Icons.Rounded.Storefront, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (req.status == "PENDIENTE_COMPRAS") "Cargar Costos Proveedores" else "Editar Ofertas")
                            }
                            IconButton(onClick = { onDeleteSalesQuoteRequest(req.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar solicitud", tint = kalpeColors.danger)
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(64.dp)) }
    }

    val target = respondingTarget
    if (target != null && company != null) {
        RespondSalesQuoteDialog(
            request = target,
            suppliers = snapshot.suppliers,
            onDismiss = { respondingTarget = null },
            onSubmit = { updatedItems, purchasesNotes ->
                onSaveSalesQuoteRequest(
                    target.id,
                    target.companyId.ifBlank { company.id },
                    target.requestCode,
                    target.effectiveProposalId(),
                    target.effectiveProposalCode(),
                    target.clientName,
                    target.requestDate.ifBlank { BcvRateService.todayIso() },
                    "COTIZADO_PARA_VENTAS",
                    updatedItems,
                    target.notes,
                    purchasesNotes,
                    responderName
                )
                respondingTarget = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RespondSalesQuoteDialog(
    request: SalesQuoteRequest,
    suppliers: List<Supplier>,
    onDismiss: () -> Unit,
    onSubmit: (List<SalesQuoteRequestItem>, String) -> Unit
) {
    val editableItems = remember(request.id) {
        mutableStateListOf<SalesQuoteRequestItem>().apply { addAll(request.parsedItems()) }
    }
    var purchasesNotes by remember(request.id) { mutableStateOf(request.purchasesNotes) }
    var addingOfferForIdx by remember { mutableStateOf<Int?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cotizar para Ventas — ${request.requestCode}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Carga únicamente costos reales de proveedores (sin precio de venta). Ventas evaluará los proveedores y aplicará su margen comercial.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                editableItems.forEachIndexed { idx, item ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "${item.description} (${formatQty(item.quantity)} ${item.uom})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            if (item.specs.isNotBlank()) {
                                Text("Especificaciones: ${item.specs}", style = MaterialTheme.typography.labelSmall)
                            }
                            if (item.offers.isEmpty()) {
                                Text("Sin ofertas de proveedores cargadas todavía.", style = MaterialTheme.typography.labelSmall, color = kalpeColors.warning)
                            } else {
                                item.offers.forEachIndexed { offIdx, off ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "${off.supplierName} • ${formatUsd(off.unitCostUsd)} ${if (off.includesIva) "(IVA inc.)" else "+ IVA"}" +
                                                if (off.deliveryDays > 0) " • ${off.deliveryDays}d" else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(onClick = {
                                            val nextOffers = item.offers.toMutableList().apply { removeAt(offIdx) }
                                            editableItems[idx] = item.copy(offers = nextOffers)
                                        }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Quitar oferta", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                            FilledTonalButton(
                                onClick = { addingOfferForIdx = idx },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Añadir Oferta de Proveedor")
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = purchasesNotes,
                    onValueChange = { purchasesNotes = it },
                    label = { Text("Observaciones de Compras (tiempos, condiciones)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(editableItems.toList(), purchasesNotes.trim()) },
                enabled = editableItems.any { it.offers.isNotEmpty() },
                modifier = Modifier.testTag("submit_purchases_quote_to_sales_button")
            ) {
                Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Devolver Costos a Ventas")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )

    addingOfferForIdx?.let { itemIdx ->
        val item = editableItems.getOrNull(itemIdx)
        if (item != null) {
            var selectedSupId by remember { mutableStateOf("") }
            var supName by remember { mutableStateOf("") }
            var costText by remember { mutableStateOf("") }
            var includesIva by remember { mutableStateOf(false) }
            var deliveryDaysText by remember { mutableStateOf("2") }
            var offerNotes by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { addingOfferForIdx = null },
                title = { Text("Oferta de Proveedor") },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(item.description, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        if (suppliers.isNotEmpty()) {
                            Text("Seleccionar proveedor registrado:", style = MaterialTheme.typography.labelSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                suppliers.take(12).forEach { sup ->
                                    FilterChip(
                                        selected = selectedSupId == sup.id,
                                        onClick = {
                                            selectedSupId = sup.id
                                            supName = sup.name
                                            includesIva = sup.pricesIncludeIva
                                        },
                                        label = { Text(sup.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = supName,
                            onValueChange = {
                                supName = it
                                if (suppliers.none { s -> s.id == selectedSupId && s.name == it }) selectedSupId = ""
                            },
                            label = { Text("Nombre del Proveedor *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = costText,
                                onValueChange = { costText = it },
                                label = { Text("Costo Unit. USD *") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f)
                            )
                            OutlinedTextField(
                                value = deliveryDaysText,
                                onValueChange = { deliveryDaysText = it.filter { c -> c.isDigit() }.take(3) },
                                label = { Text("Entrega (días)") },
                                singleLine = true,
                                modifier = Modifier.weight(0.8f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("¿Precio incluye IVA (16%)?", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = includesIva, onCheckedChange = { includesIva = it })
                        }
                        OutlinedTextField(
                            value = offerNotes,
                            onValueChange = { offerNotes = it },
                            label = { Text("Notas (marca, presentación, validez)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    val parsedCost = costText.replace(',', '.').toDoubleOrNull() ?: 0.0
                    Button(
                        onClick = {
                            val newOffer = SalesQuoteSupplierOffer(
                                supplierId = selectedSupId,
                                supplierName = supName.trim(),
                                unitCostUsd = parsedCost,
                                includesIva = includesIva,
                                deliveryDays = deliveryDaysText.toIntOrNull() ?: 0,
                                notes = offerNotes.trim()
                            )
                            editableItems[itemIdx] = item.copy(offers = item.offers + newOffer)
                            addingOfferForIdx = null
                        },
                        enabled = supName.trim().length >= 2 && parsedCost > 0.0
                    ) { Text("Añadir Oferta") }
                },
                dismissButton = { TextButton(onClick = { addingOfferForIdx = null }) { Text("Cancelar") } }
            )
        }
    }
}

/**
 * Dialog in Sales (`SalesScreen`) to review quotes returned by Purchases (`COTIZADO_PARA_VENTAS`),
 * pick the winning supplier per item, and import them into a Sales Proposal without altering
 * master supplier prices.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SalesQuoteResponsesDialog(
    requests: List<SalesQuoteRequest>,
    onDismiss: () -> Unit,
    onApplySelectedToProposal: (SalesQuoteRequest, List<ErpLineItem>, List<SalesQuoteRequestItem>) -> Unit,
    onDeleteRequest: (String) -> Unit
) {
    var evaluatingReq by remember { mutableStateOf<SalesQuoteRequest?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cotizaciones de Compras (${requests.size})") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Evalúa las ofertas de proveedores enviadas por Compras, elige qué proveedor usar como base para cada ítem e impórtalos a tu propuesta comercial.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (requests.isEmpty()) {
                    Text(
                        "No tienes solicitudes enviadas a Compras todavía.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    requests.forEach { req ->
                        val items = req.parsedItems()
                        val hasOffers = items.any { it.offers.isNotEmpty() }
                        val (bg, fg, label) = when (req.status.uppercase(Locale.ROOT)) {
                            "COTIZADO_PARA_VENTAS" -> Triple(kalpeColors.successContainer, kalpeColors.success, "Listo p/ Evaluar")
                            "SELECCIONADO_VENTAS" -> Triple(kalpeColors.slateContainer, kalpeColors.slate, "Aplicado")
                            else -> Triple(kalpeColors.warningContainer, kalpeColors.warning, "En Compras")
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${req.requestCode} • ${req.clientName}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                        Text("${items.size} ítem(s) • ${req.requestDate}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    StatusPill(label, bg, fg)
                                }
                                if (req.purchasesNotes.isNotBlank()) {
                                    Text("Compras: ${req.purchasesNotes}", style = MaterialTheme.typography.labelSmall, color = kalpeColors.navy)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (hasOffers) {
                                        Button(
                                            onClick = { evaluatingReq = req },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Evaluar y Aplicar")
                                        }
                                    }
                                    OutlinedButton(onClick = { onDeleteRequest(req.id) }) {
                                        Text("Borrar", color = kalpeColors.danger)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )

    evaluatingReq?.let { req ->
        val itemsState = remember(req.id) {
            mutableStateListOf<SalesQuoteRequestItem>().apply {
                req.parsedItems().forEach { it ->
                    val cheapest = it.offers.minByOrNull { o -> o.unitCostUsd }
                    val preselected = if (it.selectedSupplierName.isNotBlank()) it
                    else if (cheapest != null) it.copy(
                        selectedSupplierId = cheapest.supplierId,
                        selectedSupplierName = cheapest.supplierName,
                        selectedUnitCostUsd = cheapest.unitCostUsd
                    ) else it
                    add(preselected)
                }
            }
        }
        AlertDialog(
            onDismissRequest = { evaluatingReq = null },
            title = { Text("Elegir Proveedor — ${req.requestCode}") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Selecciona el proveedor base para cada ítem. Esto fija la referencia de compra para que Compras sepa dónde adquirirlo; luego podrás incrementar tu precio de venta al cliente sin alterar el costo del proveedor.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    itemsState.forEachIndexed { idx, item ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${item.description} (${formatQty(item.quantity)} ${item.uom})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                if (item.specs.isNotBlank()) {
                                    Text(item.specs, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    item.offers.forEach { off ->
                                        val isPicked = item.selectedSupplierName == off.supplierName &&
                                            kotlin.math.abs(item.selectedUnitCostUsd - off.unitCostUsd) < 0.005
                                        FilterChip(
                                            selected = isPicked,
                                            onClick = {
                                                itemsState[idx] = item.copy(
                                                    selectedSupplierId = off.supplierId,
                                                    selectedSupplierName = off.supplierName,
                                                    selectedUnitCostUsd = off.unitCostUsd
                                                )
                                            },
                                            label = { Text("${off.supplierName} (${formatUsd(off.unitCostUsd)})") }
                                        )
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
                        val importedLines = itemsState.map { it ->
                            ErpLineItem(
                                productId = "",
                                sku = if (it.uncataloged) "SIN_CODIFICAR" else it.sku,
                                description = it.description,
                                specs = it.specs,
                                uom = it.uom,
                                quantity = it.quantity,
                                unitCostUsd = it.selectedUnitCostUsd,
                                selectedSupplierId = it.selectedSupplierId,
                                selectedSupplierName = it.selectedSupplierName,
                                isUncoded = it.uncataloged
                            )
                        }
                        onApplySelectedToProposal(req, importedLines, itemsState.toList())
                        evaluatingReq = null
                    },
                    modifier = Modifier.testTag("confirm_apply_purchases_quote_to_sales")
                ) { Text("Importar a Propuesta") }
            },
            dismissButton = { TextButton(onClick = { evaluatingReq = null }) { Text("Cancelar") } }
        )
    }
}
