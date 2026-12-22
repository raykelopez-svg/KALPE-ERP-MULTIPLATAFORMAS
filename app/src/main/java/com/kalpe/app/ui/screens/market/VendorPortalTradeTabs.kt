package com.kalpe.app.ui.screens.market

import com.kalpe.app.ui.theme.kalpeColors
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.RequestQuote
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.market.MarketConnection
import com.kalpe.app.data.market.MarketConnectionStatus
import com.kalpe.app.data.market.MarketListing
import com.kalpe.app.data.market.MarketOrder
import com.kalpe.app.data.market.MarketOrderStatus
import com.kalpe.app.data.market.MarketQuoteItem
import com.kalpe.app.data.market.MarketRfq
import com.kalpe.app.data.market.MarketRfqStatus
import com.kalpe.app.data.market.MarketVendor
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
import com.kalpe.app.viewmodel.MarketViewModel
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.vendorRfqsTabContent(
    rfqs: List<MarketRfq>,
    vendor: MarketVendor,
    currentUid: String,
    isBusy: Boolean,
    onQuoteRfq: (MarketRfq) -> Unit
) {
    item(key = "vendor_rfqs_header") {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Solicitudes de Cotización (RFQ)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = "Licitación a ciegas: tus precios son 100% confidenciales y solo visibles para la empresa compradora.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (rfqs.isEmpty()) {
        item(key = "vendor_rfqs_empty") {
            ErpEmptyState(
                icon = Icons.Rounded.RequestQuote,
                title = "Sin solicitudes RFQ activas",
                subtitle = "Cuando un comprador te invite a cotizar o publique una licitación abierta en Kálpe Market aparecerá aquí."
            )
        }
    } else {
        items(rfqs, key = { "v_rfq_${it.id}" }) { rfq ->
            val st = rfq.statusEnum()
            val isInvited = currentUid in rfq.invitedVendorOwnerUids || vendor.id in rfq.invitedVendorIds
            val isAwardedToMe = rfq.awardedVendorId == vendor.id
            ErpElevatedCard(
                accentBorderColor = if (isAwardedToMe) EmeraldSuccess else NavyPrimary.copy(alpha = 0.3f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vendor_rfq_card_${rfq.id}")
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
                                text = "${rfq.rfqCode} • ${rfq.buyerName} • ${rfq.items.size} ítem(s)",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            label = if (isAwardedToMe) "Ganada" else st.label,
                            containerColor = when {
                                isAwardedToMe -> EmeraldContainer
                                st == MarketRfqStatus.ABIERTA -> CyanContainer
                                else -> AmberContainer
                            },
                            contentColor = when {
                                isAwardedToMe -> EmeraldSuccess
                                st == MarketRfqStatus.ABIERTA -> CyanSecondary
                                else -> AmberTertiary
                            }
                        )
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatusPill(
                            label = if (isInvited) "Invitación Directa" else "Mercado Abierto",
                            containerColor = if (isInvited) kalpeColors.navyContainer else kalpeColors.successContainer,
                            contentColor = if (isInvited) kalpeColors.navy else kalpeColors.success
                        )
                        StatusPill(rfq.category, CyanContainer, CyanSecondary)
                        if (rfq.deliveryZone.isNotBlank()) {
                            StatusPill(rfq.deliveryZone, NavyContainer, NavyPrimary)
                        }
                        if (rfq.requiredDate.isNotBlank()) {
                            StatusPill("Requerido ${rfq.requiredDate}", AmberContainer, AmberTertiary)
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
                        Text("+ ${rfq.items.size - 3} ítem(s) más", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    if (st == MarketRfqStatus.ABIERTA) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Button(
                                onClick = { onQuoteRfq(rfq) },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("vendor_quote_rfq_${rfq.id}")
                            ) {
                                Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Cotizar a Ciegas")
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class QuoteLineInput(
    val sku: String,
    val description: String,
    val uom: String,
    val quantity: Double,
    val unitPriceText: String,
    val includesIva: Boolean
)

@Composable
fun VendorBlindQuoteDialog(
    rfq: MarketRfq,
    vendor: MarketVendor,
    marketViewModel: MarketViewModel,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        items: List<MarketQuoteItem>,
        freightUsd: Double,
        deliveryDays: Int,
        paymentTerms: String,
        validUntil: String,
        notes: String
    ) -> Unit
) {
    var loadingPrevious by remember(rfq.id, vendor.id) { mutableStateOf(true) }
    val lines = remember(rfq.id) {
        mutableStateListOf<QuoteLineInput>().apply {
            rfq.items.forEach { item ->
                add(
                    QuoteLineInput(
                        sku = item.sku,
                        description = item.description,
                        uom = item.uom,
                        quantity = item.quantity,
                        unitPriceText = "",
                        includesIva = false
                    )
                )
            }
        }
    }
    var freightText by remember(rfq.id) { mutableStateOf(if (vendor.fixedFreightUsd > 0.0) vendor.fixedFreightUsd.toString() else "0") }
    var deliveryDaysText by remember(rfq.id) { mutableStateOf("2") }
    var paymentTerms by remember(rfq.id) { mutableStateOf(vendor.paymentTerms.ifBlank { "Contado" }) }
    var validUntil by remember(rfq.id) { mutableStateOf("") }
    var notes by remember(rfq.id) { mutableStateOf("") }

    LaunchedEffect(rfq.id, vendor.id) {
        loadingPrevious = true
        marketViewModel.fetchMyVendorQuoteForRfq(rfq.id, vendor.id) { res ->
            loadingPrevious = false
            res.getOrNull()?.let { prev ->
                freightText = prev.freightUsd.toString()
                deliveryDaysText = prev.deliveryDays.toString()
                paymentTerms = prev.paymentTerms
                validUntil = prev.validUntil
                notes = prev.notes
                prev.items.forEachIndexed { idx, qi ->
                    if (idx < lines.size) {
                        lines[idx] = lines[idx].copy(
                            unitPriceText = String.format(Locale.US, "%.2f", qi.unitPriceUsd),
                            includesIva = qi.includesIva
                        )
                    }
                }
            }
        }
    }

    val previewTotals = remember(lines.toList(), freightText) {
        var sub = 0.0
        var iva = 0.0
        lines.forEach { l ->
            val unit = l.unitPriceText.replace(",", ".").toDoubleOrNull() ?: 0.0
            val netUnit = if (l.includesIva) unit / 1.16 else unit
            val lineSub = netUnit * l.quantity
            sub += lineSub
            iva += lineSub * 0.16
        }
        val fr = freightText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        Triple(sub, iva, sub + iva + fr)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Cotizar a Ciegas • ${rfq.rfqCode}")
                Text(
                    text = "Comprador: ${rfq.buyerName} • Confidencial",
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
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (loadingPrevious) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Verificando tu oferta previa...", style = MaterialTheme.typography.bodySmall)
                    }
                }

                lines.forEachIndexed { idx, line ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "${formatQty(line.quantity)} ${line.uom} • ${line.description}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = line.unitPriceText,
                                    onValueChange = { lines[idx] = line.copy(unitPriceText = it) },
                                    label = { Text("Precio Unit. USD *") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("quote_line_price_$idx")
                                )
                                FilterChip(
                                    selected = line.includesIva,
                                    onClick = { lines[idx] = line.copy(includesIva = !line.includesIva) },
                                    label = { Text(if (line.includesIva) "Inc. IVA" else "+ IVA") }
                                )
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = freightText,
                        onValueChange = { freightText = it },
                        label = { Text("Flete USD") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = deliveryDaysText,
                        onValueChange = { deliveryDaysText = it },
                        label = { Text("Entrega (días)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = paymentTerms,
                        onValueChange = { paymentTerms = it },
                        label = { Text("Condición de pago") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                    OutlinedTextField(
                        value = validUntil,
                        onValueChange = { validUntil = it },
                        label = { Text("Vigencia") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notas / Garantía / Disponibilidad") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(shape = RoundedCornerShape(10.dp), color = kalpeColors.navyContainer.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Resumen Oferta", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = kalpeColors.navy)
                        Text(
                            text = "Subtotal: ${formatUsd(previewTotals.first)}  •  IVA: ${formatUsd(previewTotals.second)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "Total Oferta: ${formatUsd(previewTotals.third)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            color = kalpeColors.success
                        )
                    }
                }
            }
        },
        confirmButton = {
            val quoteItems = lines.map { l ->
                val price = l.unitPriceText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                MarketQuoteItem(
                    sku = l.sku,
                    description = l.description,
                    uom = l.uom,
                    quantity = l.quantity,
                    unitPriceUsd = price,
                    includesIva = l.includesIva,
                    subtotalUsd = price * l.quantity
                )
            }
            val valid = quoteItems.any { it.unitPriceUsd > 0.0 }
            Button(
                onClick = {
                    onSubmit(
                        quoteItems,
                        freightText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                        deliveryDaysText.toIntOrNull()?.coerceIn(0, 365) ?: 1,
                        paymentTerms.trim().ifBlank { "Contado" },
                        validUntil.trim(),
                        notes.trim()
                    )
                },
                enabled = !isBusy && !loadingPrevious && valid,
                modifier = Modifier.testTag("submit_blind_quote_button")
            ) {
                Text("Enviar Oferta")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.vendorOrdersTabContent(
    orders: List<MarketOrder>,
    isBusy: Boolean,
    canConvertToDsd: Boolean = false,
    onConvertToDsd: (MarketOrder) -> Unit = {},
    onAcceptOrder: (MarketOrder) -> Unit,
    onRejectOrder: (MarketOrder) -> Unit,
    onDispatchOrder: (MarketOrder) -> Unit,
    onInvoiceOrder: (MarketOrder) -> Unit,
    onRateBuyerPayment: (MarketOrder, Boolean) -> Unit
) {
    item(key = "vendor_orders_header") {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Pedidos Recibidos B2B", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = "Acepta órdenes, despacha con ubicación GPS del comprador y registra tu factura fiscal.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (orders.isEmpty()) {
        item(key = "vendor_orders_empty") {
            ErpEmptyState(
                icon = Icons.Rounded.LocalShipping,
                title = "Sin pedidos B2B recibidos",
                subtitle = "Cuando un comprador te adjudique una RFQ o emita una orden de compra desde su ERP aparecerá aquí."
            )
        }
    } else {
        items(orders, key = { "v_order_${it.id}" }) { order ->
            VendorOrderCard(
                order = order,
                isBusy = isBusy,
                canConvertToDsd = canConvertToDsd,
                onConvertToDsd = { onConvertToDsd(order) },
                onAcceptOrder = { onAcceptOrder(order) },
                onRejectOrder = { onRejectOrder(order) },
                onDispatchOrder = { onDispatchOrder(order) },
                onInvoiceOrder = { onInvoiceOrder(order) },
                onRateBuyerPayment = { paidOnTime -> onRateBuyerPayment(order, paidOnTime) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VendorOrderCard(
    order: MarketOrder,
    isBusy: Boolean,
    canConvertToDsd: Boolean,
    onConvertToDsd: () -> Unit,
    onAcceptOrder: () -> Unit,
    onRejectOrder: () -> Unit,
    onDispatchOrder: () -> Unit,
    onInvoiceOrder: () -> Unit,
    onRateBuyerPayment: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val st = order.statusEnum()
    val (bg, fg) = orderStatusColors(st)

    ErpElevatedCard(
        accentBorderColor = fg.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vendor_order_card_${order.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(order.buyerName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${order.orderCode} • ${order.buyerRif.ifBlank { "B2B" }} • ${order.paymentTerms}",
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

            if (order.deliveryAddress.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Entrega: ${order.deliveryAddress}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (order.deliveryMapsUrl.isNotBlank() || order.deliveryAddress.isNotBlank()) {
                        TextButton(
                            onClick = {
                                val uriStr = order.deliveryMapsUrl.ifBlank {
                                    "https://www.google.com/maps/search/?api=1&query=${Uri.encode(order.deliveryAddress)}"
                                }
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uriStr))) }
                            }
                        ) {
                            Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Mapa")
                        }
                    }
                }
            }

            order.items.take(4).forEach { line ->
                Text(
                    text = "• ${formatQty(line.qty)} ${line.uom} ${line.description} (${formatUsd(line.subtotalUsd)})",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (order.vendorInvoiceNumber.isNotBlank()) {
                StatusPill(
                    label = "Factura ${order.vendorInvoiceNumber}" +
                        if (order.vendorControlNumber.isNotBlank()) " • Control ${order.vendorControlNumber}" else "",
                    containerColor = kalpeColors.successContainer,
                    contentColor = kalpeColors.success
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                when (st) {
                    MarketOrderStatus.ENVIADA -> {
                        OutlinedButton(
                            onClick = onRejectOrder,
                            enabled = !isBusy,
                            modifier = Modifier.testTag("vendor_reject_order_${order.id}")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Rechazar")
                        }
                        Button(
                            onClick = onAcceptOrder,
                            enabled = !isBusy,
                            modifier = Modifier.testTag("vendor_accept_order_${order.id}")
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Aceptar Pedido")
                        }
                    }
                    MarketOrderStatus.ACEPTADA_PROVEEDOR -> {
                        Button(
                            onClick = onDispatchOrder,
                            enabled = !isBusy,
                            modifier = Modifier.testTag("vendor_dispatch_order_${order.id}")
                        ) {
                            Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Marcar En Despacho")
                        }
                    }
                    MarketOrderStatus.EN_DESPACHO, MarketOrderStatus.ENTREGADA -> {
                        Button(
                            onClick = onInvoiceOrder,
                            enabled = !isBusy,
                            modifier = Modifier.testTag("vendor_invoice_order_${order.id}")
                        ) {
                            Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Registrar Factura")
                        }
                    }
                    else -> Unit
                }

                if (canConvertToDsd && (st == MarketOrderStatus.ENVIADA || st == MarketOrderStatus.ACEPTADA_PROVEEDOR)) {
                    FilledTonalButton(
                        onClick = onConvertToDsd,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("vendor_convert_dsd_${order.id}")
                    ) {
                        Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Convertir a Pedido DSD")
                    }
                }

                if ((st == MarketOrderStatus.ENTREGADA || st == MarketOrderStatus.FACTURADA) && order.vendorRatingPaidOnTime == null) {
                    FilledTonalButton(onClick = { onRateBuyerPayment(true) }, enabled = !isBusy) {
                        Icon(Icons.Rounded.ThumbUp, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pagó a Tiempo")
                    }
                    OutlinedButton(onClick = { onRateBuyerPayment(false) }, enabled = !isBusy) {
                        Icon(Icons.Rounded.ThumbDown, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pago Tarde")
                    }
                }
            }
        }
    }
}

@Composable
fun VendorInvoiceOrderDialog(
    order: MarketOrder,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (invoiceNumber: String, controlNumber: String) -> Unit
) {
    var invoiceNumber by remember(order.id) { mutableStateOf(order.vendorInvoiceNumber) }
    var controlNumber by remember(order.id) { mutableStateOf(order.vendorControlNumber) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar Factura • ${order.orderCode}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Al facturar, el comprador verá los datos fiscales en tiempo real para cargar su Cuenta por Pagar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = invoiceNumber,
                    onValueChange = { invoiceNumber = it },
                    label = { Text("Nro. de Factura *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vendor_invoice_number_input")
                )
                OutlinedTextField(
                    value = controlNumber,
                    onValueChange = { controlNumber = it },
                    label = { Text("Nro. de Control") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(invoiceNumber.trim(), controlNumber.trim()) },
                enabled = !isBusy && invoiceNumber.isNotBlank(),
                modifier = Modifier.testTag("confirm_vendor_invoice_button")
            ) {
                Text("Emitir Factura")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.vendorVipClientsTabContent(
    connections: List<MarketConnection>,
    isBusy: Boolean,
    onConfigureConnection: (MarketConnection) -> Unit
) {
    item(key = "vendor_vip_header") {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Clientes Conectados y Tarifas VIP", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = "Aprueba solicitudes VIP, define descuentos globales, precios pactados por SKU y días de crédito.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (connections.isEmpty()) {
        item(key = "vendor_vip_empty") {
            ErpEmptyState(
                icon = Icons.Rounded.Handshake,
                title = "Aún no tienes empresas conectadas",
                subtitle = "Cuando un comprador te agregue a su ERP desde Kálpe Market podrás gestionar sus condiciones VIP aquí."
            )
        }
    } else {
        items(connections, key = { "v_conn_${it.id}" }) { conn ->
            val st = conn.statusEnum()
            val (bg, fg) = when (st) {
                MarketConnectionStatus.VIP_APROBADO -> kalpeColors.successContainer to kalpeColors.success
                MarketConnectionStatus.SOLICITUD_VIP -> kalpeColors.warningContainer to kalpeColors.warning
                MarketConnectionStatus.CONECTADO -> kalpeColors.slateContainer to kalpeColors.slate
                MarketConnectionStatus.BLOQUEADO -> kalpeColors.dangerContainer to kalpeColors.danger
            }
            ErpElevatedCard(
                accentBorderColor = fg.copy(alpha = 0.5f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vendor_client_card_${conn.id}")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(conn.buyerName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Espacio comprador: ${conn.buyerWorkspaceId.take(12)}...",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(st.label, bg, fg)
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (conn.vipDiscountPercent > 0.0) {
                            StatusPill("Desc. ${String.format(Locale.US, "%.1f", conn.vipDiscountPercent)}%", EmeraldContainer, EmeraldSuccess)
                        }
                        if (conn.approvedCreditDays > 0) {
                            StatusPill("Crédito ${conn.approvedCreditDays}d", NavyContainer, NavyPrimary)
                        }
                        if (conn.customPrices.isNotEmpty()) {
                            StatusPill("${conn.customPrices.size} tarifa(s) especial(es)", CyanContainer, CyanSecondary)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Button(
                            onClick = { onConfigureConnection(conn) },
                            enabled = !isBusy,
                            modifier = Modifier.testTag("configure_vip_${conn.id}")
                        ) {
                            Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (st == MarketConnectionStatus.SOLICITUD_VIP) "Aprobar / Configurar VIP" else "Condiciones VIP")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VendorConfigureVipDialog(
    connection: MarketConnection,
    vendorName: String,
    myListings: List<MarketListing>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        status: MarketConnectionStatus,
        vipDiscountPercent: Double,
        customPrices: Map<String, Double>,
        approvedCreditDays: Int
    ) -> Unit
) {
    var status by remember(connection.id) {
        mutableStateOf(
            if (connection.statusEnum() == MarketConnectionStatus.SOLICITUD_VIP) {
                MarketConnectionStatus.VIP_APROBADO
            } else {
                connection.statusEnum()
            }
        )
    }
    var discountText by remember(connection.id) {
        mutableStateOf(if (connection.vipDiscountPercent > 0.0) connection.vipDiscountPercent.toString() else "5")
    }
    var creditDaysText by remember(connection.id) {
        mutableStateOf(connection.approvedCreditDays.toString())
    }
    val customPriceDrafts = remember(connection.id) {
        mutableStateMapOf<String, String>().apply {
            connection.customPrices.forEach { (listingId, price) ->
                put(listingId, String.format(Locale.US, "%.2f", price))
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Condiciones VIP • ${connection.buyerName}")
                Text("Proveedor: $vendorName", style = MaterialTheme.typography.labelSmall, color = kalpeColors.slate)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Nivel de Relación", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        MarketConnectionStatus.VIP_APROBADO,
                        MarketConnectionStatus.CONECTADO,
                        MarketConnectionStatus.BLOQUEADO
                    ).forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st.label) }
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = discountText,
                        onValueChange = { discountText = it },
                        label = { Text("Descuento VIP %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vip_discount_input")
                    )
                    OutlinedTextField(
                        value = creditDaysText,
                        onValueChange = { creditDaysText = it },
                        label = { Text("Días Crédito") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vip_credit_days_input")
                    )
                }

                if (myListings.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "Precios especiales por ítem (opcional, anulan el % global)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    myListings.take(15).forEach { listing ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1.3f)) {
                                Text(listing.title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "Público: ${formatUsd(listing.publicPriceUsd)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedTextField(
                                value = customPriceDrafts[listing.id].orEmpty(),
                                onValueChange = { customPriceDrafts[listing.id] = it },
                                placeholder = { Text("USD") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(0.9f)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val disc = discountText.replace(",", ".").toDoubleOrNull()?.coerceIn(0.0, 90.0) ?: 0.0
                    val days = creditDaysText.toIntOrNull()?.coerceIn(0, 180) ?: 0
                    val customMap = buildMap<String, Double> {
                        customPriceDrafts.forEach { (id, raw) ->
                            val parsed = raw.replace(",", ".").toDoubleOrNull()
                            if (parsed != null && parsed > 0.0) put(id, parsed)
                        }
                    }
                    onSave(status, disc, customMap, days)
                },
                enabled = !isBusy,
                modifier = Modifier.testTag("confirm_vip_config_button")
            ) {
                Text("Guardar Condiciones")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
