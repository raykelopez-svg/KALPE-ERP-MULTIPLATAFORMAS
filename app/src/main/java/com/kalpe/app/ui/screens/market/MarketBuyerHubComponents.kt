package com.kalpe.app.ui.screens.market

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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.RequestQuote
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalpe.app.data.market.DEFAULT_MARKET_CATEGORIES
import com.kalpe.app.data.market.MarketConnection
import com.kalpe.app.data.market.MarketConnectionStatus
import com.kalpe.app.data.market.MarketOrder
import com.kalpe.app.data.market.MarketOrderStatus
import com.kalpe.app.data.market.MarketQuote
import com.kalpe.app.data.market.MarketRfq
import com.kalpe.app.data.market.MarketRfqItem
import com.kalpe.app.data.market.MarketRfqStatus
import com.kalpe.app.ui.components.ErpElevatedCard
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.StatusPill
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
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot
import com.kalpe.app.viewmodel.MarketViewModel
import java.util.Locale

data class MarketRfqDraftRequest(
    val sourceModule: String,
    val linkedSalesOpportunityId: String = "",
    val initialTitle: String = "",
    val initialCategory: String = "Materiales e Insumos",
    val initialNotes: String = "",
    val initialItems: List<MarketRfqItem> = emptyList()
)

private data class EditableRfqLine(
    var sku: String,
    var description: String,
    var uom: String,
    var qtyText: String,
    var notes: String
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateMarketRfqDialog(
    draft: MarketRfqDraftRequest,
    buyerConnections: List<MarketConnection>,
    defaultDeliveryZone: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        title: String,
        category: String,
        deliveryZone: String,
        requiredDate: String,
        notes: String,
        items: List<MarketRfqItem>,
        invitedConnections: List<MarketConnection>,
        isOpenMarket: Boolean
    ) -> Unit
) {
    var title by remember(draft) { mutableStateOf(draft.initialTitle) }
    var category by remember(draft) { mutableStateOf(draft.initialCategory.ifBlank { "Materiales e Insumos" }) }
    var deliveryZone by remember(draft, defaultDeliveryZone) { mutableStateOf(defaultDeliveryZone) }
    var requiredDate by remember(draft) { mutableStateOf("") }
    var notes by remember(draft) { mutableStateOf(draft.initialNotes) }
    var isOpenMarket by remember(draft) { mutableStateOf(buyerConnections.isEmpty()) }
    var selectedVendorIds by remember(draft, buyerConnections) {
        mutableStateOf(buyerConnections.filter { it.statusEnum() != MarketConnectionStatus.BLOQUEADO }.map { it.vendorId }.toSet())
    }

    val lines = remember(draft) {
        mutableStateListOf<EditableRfqLine>().apply {
            if (draft.initialItems.isNotEmpty()) {
                draft.initialItems.forEach { item ->
                    add(
                        EditableRfqLine(
                            sku = item.sku,
                            description = item.description,
                            uom = item.uom.ifBlank { "UND" },
                            qtyText = formatQty(item.quantity),
                            notes = ""
                        )
                    )
                }
            } else {
                add(EditableRfqLine("", "", "UND", "1", ""))
            }
        }
    }

    var newDesc by remember { mutableStateOf("") }
    var newSku by remember { mutableStateOf("") }
    var newUom by remember { mutableStateOf("UND") }
    var newQty by remember { mutableStateOf("1") }

    val activeConnections = remember(buyerConnections) {
        buyerConnections.filter { it.statusEnum() != MarketConnectionStatus.BLOQUEADO }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Nueva Licitación B2B (RFQ)")
                Text(
                    text = "Cotización a ciegas • Origen: ${draft.sourceModule}",
                    style = MaterialTheme.typography.labelSmall,
                    color = kalpeColors.slate
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Título de la licitación *") },
                    placeholder = { Text("Ej. Suministro de materiales eléctricos Q2") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rfq_title_input")
                )

                Text("Categoría", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DEFAULT_MARKET_CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = deliveryZone,
                        onValueChange = { deliveryZone = it },
                        label = { Text("Zona entrega") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                    OutlinedTextField(
                        value = requiredDate,
                        onValueChange = { requiredDate = it },
                        label = { Text("Fecha req.") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Especificaciones / condiciones") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = kalpeColors.navyContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Licitación Abierta al Market", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Permite que proveedores verificados del rubro coticen a ciegas.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isOpenMarket,
                            onCheckedChange = { isOpenMarket = it },
                            modifier = Modifier.testTag("rfq_open_market_switch")
                        )
                    }
                }

                if (activeConnections.isNotEmpty()) {
                    Text(
                        text = "Proveedores invitados (${selectedVendorIds.size}/${activeConnections.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        activeConnections.forEach { conn ->
                            val picked = conn.vendorId in selectedVendorIds
                            FilterChip(
                                selected = picked,
                                onClick = {
                                    selectedVendorIds = if (picked) selectedVendorIds - conn.vendorId else selectedVendorIds + conn.vendorId
                                },
                                label = { Text(conn.vendorName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }

                HorizontalDivider()
                Text("Ítems solicitados (${lines.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)

                lines.forEachIndexed { idx, line ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = line.description,
                                    onValueChange = { lines[idx] = line.copy(description = it) },
                                    label = { Text("Ítem #${idx + 1} *") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                if (lines.size > 1) {
                                    IconButton(onClick = { lines.removeAt(idx) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Quitar ítem", tint = kalpeColors.danger)
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = line.sku,
                                    onValueChange = { lines[idx] = line.copy(sku = it.uppercase()) },
                                    label = { Text("SKU") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = line.qtyText,
                                    onValueChange = { lines[idx] = line.copy(qtyText = it) },
                                    label = { Text("Cantidad") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(0.85f)
                                )
                                OutlinedTextField(
                                    value = line.uom,
                                    onValueChange = { lines[idx] = line.copy(uom = it.uppercase()) },
                                    label = { Text("Unidad de Medida") },
                                    singleLine = true,
                                    modifier = Modifier.weight(0.95f)
                                )
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newDesc,
                        onValueChange = { newDesc = it },
                        placeholder = { Text("Agregar otro ítem rápido...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = {
                            if (newDesc.isNotBlank()) {
                                lines.add(
                                    EditableRfqLine(
                                        sku = newSku.trim().uppercase(),
                                        description = newDesc.trim(),
                                        uom = newUom.ifBlank { "UND" },
                                        qtyText = newQty.ifBlank { "1" },
                                        notes = ""
                                    )
                                )
                                newDesc = ""
                                newSku = ""
                            } else {
                                lines.add(EditableRfqLine("", "", "UND", "1", ""))
                            }
                        },
                        modifier = Modifier.testTag("rfq_add_line_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ítem")
                    }
                }
            }
        },
        confirmButton = {
            val validItems = lines.mapNotNull { l ->
                val d = l.description.trim()
                val q = l.qtyText.replace(",", ".").toDoubleOrNull() ?: 0.0
                if (d.isNotBlank() && q > 0.0) {
                    MarketRfqItem(
                        sku = l.sku.trim(),
                        description = d,
                        uom = l.uom.trim().ifBlank { "UND" },
                        quantity = q
                    )
                } else null
            }
            val invited = activeConnections.filter { it.vendorId in selectedVendorIds }
            val canSubmit = title.trim().length >= 2 && validItems.isNotEmpty() && (isOpenMarket || invited.isNotEmpty())
            Button(
                onClick = {
                    onSubmit(
                        title.trim(),
                        category,
                        deliveryZone.trim(),
                        requiredDate.trim(),
                        notes.trim(),
                        validItems,
                        invited,
                        isOpenMarket
                    )
                },
                enabled = !isBusy && canSubmit,
                modifier = Modifier.testTag("confirm_create_rfq_button")
            ) {
                Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Publicar RFQ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.buyerRfqsSection(
    rfqs: List<MarketRfq>,
    isBusy: Boolean,
    onCreateNewRfq: () -> Unit,
    onCompareQuotes: (MarketRfq) -> Unit,
    onCancelRfq: (MarketRfq) -> Unit
) {
    item(key = "buyer_rfqs_header") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Mis Licitaciones (RFQ)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "Cotizaciones a ciegas: los proveedores nunca ven las ofertas de sus competidores.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onCreateNewRfq,
                enabled = !isBusy,
                modifier = Modifier.testTag("buyer_new_rfq_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Nueva RFQ")
            }
        }
    }

    if (rfqs.isEmpty()) {
        item(key = "buyer_rfqs_empty") {
            ErpEmptyState(
                icon = Icons.Rounded.RequestQuote,
                title = "Sin licitaciones RFQ publicadas",
                subtitle = "Crea una licitación aquí o envíala directamente desde el Cotizador de Compras o Ventas para comparar ofertas a ciegas."
            )
        }
    } else {
        items(rfqs, key = { "rfq_${it.id}" }) { rfq ->
            val st = rfq.statusEnum()
            val (bg, fg) = when (st) {
                MarketRfqStatus.ABIERTA -> kalpeColors.slateContainer to kalpeColors.slate
                MarketRfqStatus.EN_EVALUACION -> kalpeColors.warningContainer to kalpeColors.warning
                MarketRfqStatus.ADJUDICADA -> kalpeColors.successContainer to kalpeColors.success
                MarketRfqStatus.CANCELADA -> kalpeColors.dangerContainer to kalpeColors.danger
            }
            ErpElevatedCard(
                accentBorderColor = fg.copy(alpha = 0.4f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("buyer_rfq_card_${rfq.id}")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rfq.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "${rfq.rfqCode} • ${rfq.category} • ${rfq.items.size} ítem(s)",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(st.label, bg, fg)
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatusPill("Origen: ${rfq.sourceModule}", NavyContainer, NavyPrimary)
                        if (rfq.isOpenMarket) {
                            StatusPill("Mercado Abierto", EmeraldContainer, EmeraldSuccess)
                        }
                        if (rfq.invitedVendorIds.isNotEmpty()) {
                            StatusPill("${rfq.invitedVendorIds.size} invitado(s)", CyanContainer, CyanSecondary)
                        }
                        if (rfq.deliveryZone.isNotBlank()) {
                            StatusPill(rfq.deliveryZone, NavyContainer, NavyPrimary)
                        }
                    }

                    rfq.items.take(3).forEach { line ->
                        Text(
                            text = "• ${formatQty(line.quantity)} ${line.uom} ${line.description}",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (rfq.items.size > 3) {
                        Text(
                            text = "+ ${rfq.items.size - 3} ítem(s) más",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        if (st == MarketRfqStatus.ABIERTA) {
                            OutlinedButton(
                                onClick = { onCancelRfq(rfq) },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("cancel_rfq_${rfq.id}")
                            ) {
                                Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Cancelar")
                            }
                        }
                        Button(
                            onClick = { onCompareQuotes(rfq) },
                            modifier = Modifier.testTag("compare_rfq_${rfq.id}")
                        ) {
                            Icon(Icons.Rounded.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (st == MarketRfqStatus.ABIERTA) "Comparar Ofertas" else "Ver Matriz")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RfqComparisonMatrixDialog(
    rfq: MarketRfq,
    marketViewModel: MarketViewModel,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onAwardQuote: (winningQuote: MarketQuote, allQuotes: List<MarketQuote>, sendDirectOrder: Boolean) -> Unit
) {
    LaunchedEffect(rfq.id) {
        marketViewModel.observeQuotesForBuyerRfq(rfq.id)
    }
    DisposableEffect(rfq.id) {
        onDispose { marketViewModel.clearObservedRfqQuotes() }
    }

    val quotes by marketViewModel.activeRfqQuotes.collectAsStateWithLifecycle()
    val minTotal = remember(quotes) { quotes.minOfOrNull { it.totalUsd } }
    val minDays = remember(quotes) { quotes.minOfOrNull { it.deliveryDays } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Matriz Comparativa • ${rfq.rfqCode}")
                Text(
                    text = "${rfq.title} (${quotes.size} cotización(es) recibida(s))",
                    style = MaterialTheme.typography.labelSmall,
                    color = kalpeColors.slate
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (quotes.isEmpty()) {
                    ErpEmptyState(
                        icon = Icons.Rounded.CompareArrows,
                        title = "Esperando ofertas de proveedores",
                        subtitle = "Las cotizaciones enviadas a ciegas aparecerán aquí en tiempo real ordenadas de menor a mayor monto total."
                    )
                } else {
                    quotes.forEach { quote ->
                        val isLowest = minTotal != null && quote.totalUsd <= minTotal + 0.005
                        val isFastest = minDays != null && quote.deliveryDays == minDays
                        val isWinner = rfq.awardedVendorId == quote.vendorId || quote.status == "SELECCIONADA"
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                isWinner -> EmeraldContainer.copy(alpha = 0.55f)
                                isLowest -> EmeraldContainer.copy(alpha = 0.25f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            },
                            border = BorderStroke(
                                width = if (isWinner || isLowest) 1.5.dp else 1.dp,
                                color = if (isWinner || isLowest) EmeraldSuccess else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = quote.vendorName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = formatUsd(quote.totalUsd),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isLowest) kalpeColors.success else kalpeColors.navy
                                    )
                                }

                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (isWinner) StatusPill("Adjudicada", EmeraldContainer, EmeraldSuccess)
                                    if (isLowest) StatusPill("Mejor Precio", EmeraldContainer, EmeraldSuccess)
                                    if (isFastest) StatusPill("Entrega Rápida (${quote.deliveryDays}d)", CyanContainer, CyanSecondary)
                                    else StatusPill("Entrega ${quote.deliveryDays}d", NavyContainer, NavyPrimary)
                                    StatusPill(quote.paymentTerms.ifBlank { "Contado" }, NavyContainer, NavyPrimary)
                                    if (quote.freightUsd > 0.0) {
                                        StatusPill("Flete ${formatUsd(quote.freightUsd)}", AmberContainer, AmberTertiary)
                                    }
                                }

                                quote.items.forEach { qi ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${formatQty(qi.quantity)} ${qi.uom} ${qi.description}",
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "${formatUsd(qi.unitPriceUsd)} c/u",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                if (quote.notes.isNotBlank()) {
                                    Text(
                                        text = "Nota: ${quote.notes}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (rfq.statusEnum() == MarketRfqStatus.ABIERTA) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { onAwardQuote(quote, quotes, false) },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("award_to_pr_${quote.vendorId}")
                                        ) {
                                            Text("Solo a Compras", maxLines = 1)
                                        }
                                        Button(
                                            onClick = { onAwardQuote(quote, quotes, true) },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .weight(1.2f)
                                                .testTag("award_direct_order_${quote.vendorId}")
                                        ) {
                                            Icon(Icons.Rounded.Gavel, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Adjudicar y Ordenar", maxLines = 1)
                                        }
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

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.buyerOrdersSection(
    orders: List<MarketOrder>,
    isBusy: Boolean,
    onConfirmDeliveryClick: (MarketOrder) -> Unit,
    onCreateCxPClick: (MarketOrder) -> Unit,
    onCancelOrderClick: (MarketOrder) -> Unit
) {
    item(key = "buyer_orders_header") {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Órdenes B2B ERP-a-ERP", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = "Seguimiento en tiempo real desde envío hasta recepción física en Inventario, Kardex y Cuentas por Pagar.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (orders.isEmpty()) {
        item(key = "buyer_orders_empty") {
            ErpEmptyState(
                icon = Icons.Rounded.LocalShipping,
                title = "Sin órdenes B2B enviadas",
                subtitle = "Adjudica una licitación RFQ o despacha una Orden de Compra aprobada hacia un proveedor conectado en Kálpe Market."
            )
        }
    } else {
        items(orders, key = { "buyer_order_${it.id}" }) { order ->
            val st = order.statusEnum()
            val (bg, fg) = orderStatusColors(st)
            ErpElevatedCard(
                accentBorderColor = fg.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("buyer_order_card_${order.id}")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(order.vendorName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "${order.orderCode} • ${order.items.size} ítem(s) • ${order.paymentTerms}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatUsd(order.totalUsd),
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                color = kalpeColors.navy
                            )
                            StatusPill(st.label, bg, fg)
                        }
                    }

                    if (order.vendorInvoiceNumber.isNotBlank()) {
                        Surface(shape = RoundedCornerShape(8.dp), color = kalpeColors.successContainer.copy(alpha = 0.45f)) {
                            Text(
                                text = "Factura Proveedor: ${order.vendorInvoiceNumber}" +
                                    if (order.vendorControlNumber.isNotBlank()) " • Control: ${order.vendorControlNumber}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = kalpeColors.success,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    order.items.take(3).forEach { line ->
                        Text(
                            text = "• ${formatQty(line.qty)} ${line.uom} ${line.description} (${formatUsd(line.subtotalUsd)})",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (order.buyerRatingDeliveredOnTime != null) {
                        StatusPill(
                            label = if (order.buyerRatingDeliveredOnTime) "Calificado: Entregado a tiempo" else "Calificado: Con retraso",
                            containerColor = if (order.buyerRatingDeliveredOnTime) kalpeColors.successContainer else kalpeColors.warningContainer,
                            contentColor = if (order.buyerRatingDeliveredOnTime) kalpeColors.success else kalpeColors.warning
                        )
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (st == MarketOrderStatus.ENVIADA || st == MarketOrderStatus.ACEPTADA_PROVEEDOR) {
                            OutlinedButton(
                                onClick = { onCancelOrderClick(order) },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("buyer_cancel_order_${order.id}")
                            ) {
                                Text("Cancelar")
                            }
                        }
                        if (st == MarketOrderStatus.EN_DESPACHO || st == MarketOrderStatus.FACTURADA) {
                            Button(
                                onClick = { onConfirmDeliveryClick(order) },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("buyer_confirm_delivery_${order.id}")
                            ) {
                                Icon(Icons.Rounded.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Confirmar Recepción")
                            }
                        }
                        if (st == MarketOrderStatus.ENTREGADA || st == MarketOrderStatus.FACTURADA) {
                            FilledTonalButton(
                                onClick = { onCreateCxPClick(order) },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("buyer_post_cxp_${order.id}")
                            ) {
                                Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Cargar Factura")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BuyerConfirmDeliveryDialog(
    order: MarketOrder,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (deliveredOnTime: Boolean, postToInventory: Boolean, postToCxP: Boolean) -> Unit
) {
    var deliveredOnTime by remember(order.id) { mutableStateOf(true) }
    var postToInventory by remember(order.id) { mutableStateOf(true) }
    var postToCxP by remember(order.id) { mutableStateOf(order.vendorInvoiceNumber.isNotBlank()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Confirmar Recepción • ${order.orderCode}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Proveedor: ${order.vendorName} • Total: ${formatUsd(order.totalUsd)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { postToInventory = !postToInventory },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = postToInventory, onCheckedChange = { postToInventory = it })
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ingresar a Inventario y Kardex", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Actualiza el stock de los SKUs coincidentes con movimiento ENTRADA_COMPRA.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { postToCxP = !postToCxP },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = postToCxP, onCheckedChange = { postToCxP = it })
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Registrar Factura en Cuentas por Pagar", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (order.vendorInvoiceNumber.isNotBlank()) {
                                "Factura #${order.vendorInvoiceNumber} lista para Cuentas por Pagar."
                            } else {
                                "Creará factura preliminar pendiente por número definitivo."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("¿Entregado a tiempo y conforme?", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                        Text("Alimenta el Trust Score verificado del proveedor.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = deliveredOnTime, onCheckedChange = { deliveredOnTime = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(deliveredOnTime, postToInventory, postToCxP) },
                enabled = !isBusy,
                modifier = Modifier.testTag("confirm_delivery_submit_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Confirmar Recepción")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.buyerVipConnectionsSection(
    connections: List<MarketConnection>,
    snapshot: ErpWorkspaceSnapshot,
    isBusy: Boolean,
    onRequestVip: (MarketConnection) -> Unit,
    onSyncPrices: (MarketConnection) -> Unit
) {
    item(key = "buyer_vip_header") {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Conexiones VIP y Tarifas Negociadas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = "Solicita descuentos corporativos y días de crédito directos a tus proveedores conectados.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (connections.isEmpty()) {
        item(key = "buyer_vip_empty") {
            ErpEmptyState(
                icon = Icons.Rounded.Handshake,
                title = "Sin proveedores conectados",
                subtitle = "Usa la pestaña Explorar para agregar proveedores a tu ERP y luego solicitar condiciones VIP."
            )
        }
    } else {
        items(connections, key = { "conn_${it.id}" }) { conn ->
            val st = conn.statusEnum()
            val (bg, fg) = when (st) {
                MarketConnectionStatus.VIP_APROBADO -> kalpeColors.successContainer to kalpeColors.success
                MarketConnectionStatus.SOLICITUD_VIP -> kalpeColors.warningContainer to kalpeColors.warning
                MarketConnectionStatus.CONECTADO -> kalpeColors.slateContainer to kalpeColors.slate
                MarketConnectionStatus.BLOQUEADO -> kalpeColors.dangerContainer to kalpeColors.danger
            }
            val matchedSupplier = snapshot.suppliers.firstOrNull {
                it.id == conn.localSupplierId || it.name.equals(conn.vendorName, ignoreCase = true)
            }
            ErpElevatedCard(
                accentBorderColor = fg.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("buyer_vip_card_${conn.id}")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(conn.vendorName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (matchedSupplier != null) "Vinculado a ERP: ${matchedSupplier.name}" else "Conexión federada B2B",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(st.label, bg, fg)
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (conn.vipDiscountPercent > 0.0) {
                            StatusPill(
                                label = "Desc. VIP ${String.format(Locale.US, "%.1f", conn.vipDiscountPercent)}%",
                                containerColor = kalpeColors.successContainer,
                                contentColor = kalpeColors.success
                            )
                        }
                        if (conn.approvedCreditDays > 0) {
                            StatusPill("Crédito ${conn.approvedCreditDays} días", NavyContainer, NavyPrimary)
                        }
                        if (conn.customPrices.isNotEmpty()) {
                            StatusPill("${conn.customPrices.size} precio(s) pactado(s)", CyanContainer, CyanSecondary)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        if (st == MarketConnectionStatus.CONECTADO) {
                            OutlinedButton(
                                onClick = { onRequestVip(conn) },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("request_vip_${conn.id}")
                            ) {
                                Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Solicitar VIP")
                            }
                        }
                        if (matchedSupplier != null && st != MarketConnectionStatus.BLOQUEADO) {
                            FilledTonalButton(
                                onClick = { onSyncPrices(conn) },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("sync_vip_prices_${conn.id}")
                            ) {
                                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Sincronizar Precios")
                            }
                        }
                    }
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
fun orderStatusColors(status: MarketOrderStatus) = when (status) {
    MarketOrderStatus.ENVIADA -> kalpeColors.warningContainer to kalpeColors.warning
    MarketOrderStatus.ACEPTADA_PROVEEDOR -> kalpeColors.slateContainer to kalpeColors.slate
    MarketOrderStatus.EN_DESPACHO -> kalpeColors.navyContainer to kalpeColors.navy
    MarketOrderStatus.ENTREGADA -> kalpeColors.successContainer to kalpeColors.success
    MarketOrderStatus.FACTURADA -> kalpeColors.successContainer to kalpeColors.success
    MarketOrderStatus.RECHAZADA_PROVEEDOR, MarketOrderStatus.CANCELADA -> kalpeColors.dangerContainer to kalpeColors.danger
}
