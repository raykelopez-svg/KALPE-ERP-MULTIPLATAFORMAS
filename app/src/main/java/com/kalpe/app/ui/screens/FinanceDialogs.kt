package com.kalpe.app.ui.screens

import com.kalpe.app.ui.theme.kalpeColors
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableStateListOf
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.PurchaseRequest
import com.kalpe.app.data.model.PurchaseStatus
import com.kalpe.app.data.model.Supplier
import com.kalpe.app.data.model.VendorInvoice
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.ui.components.formatBs
import com.kalpe.app.ui.components.formatQty
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.ui.theme.AmberTertiary
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.NavyPrimary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VendorInvoiceCreateDialog(
    company: Company,
    suppliers: List<Supplier>,
    purchaseRequests: List<PurchaseRequest>,
    bcvRate: Double,
    existingInvoiceCount: Int,
    onDismiss: () -> Unit,
    onSave: (
        purchaseRequestId: String,
        purchaseRequestCode: String,
        supplierId: String,
        supplierName: String,
        supplierRif: String,
        invoiceNumber: String,
        controlNumber: String,
        issueDate: String,
        dueDate: String,
        subtotalUsd: Double,
        applyIva: Boolean,
        withholdingPercent: Int,
        notes: String,
        editableLineItems: List<ErpLineItem>
    ) -> Unit
) {
    val eligibleOrders = remember(purchaseRequests) {
        purchaseRequests.filter {
            it.status == PurchaseStatus.APROBADA.code || it.status == PurchaseStatus.RECIBIDA.code
        }
    }
    val df = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val todayStr = remember { df.format(Calendar.getInstance().time) }
    val defaultDueStr = remember {
        df.format(Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 15) }.time)
    }

    var selectedOrder by remember { mutableStateOf<PurchaseRequest?>(null) }
    var orderMenuOpen by remember { mutableStateOf(false) }
    var orderSearch by remember { mutableStateOf("") }
    val editableLines = remember { mutableStateListOf<ErpLineItem>() }

    var selectedSupplier by remember { mutableStateOf(suppliers.firstOrNull()) }
    var supplierMenuOpen by remember { mutableStateOf(false) }
    var supplierSearch by remember { mutableStateOf("") }
    var supplierNameInput by remember { mutableStateOf(suppliers.firstOrNull()?.name.orEmpty()) }
    var supplierRifInput by remember { mutableStateOf(suppliers.firstOrNull()?.rif.orEmpty()) }

    val filteredOrders = remember(eligibleOrders, orderSearch) {
        eligibleOrders.filter { SearchUtils.matchesNormalized(orderSearch, it.requestCode, it.supplierName, it.title) }
    }
    val filteredSuppliers = remember(suppliers, supplierSearch) {
        suppliers.filter { SearchUtils.matchesNormalized(supplierSearch, it.name, it.rif, it.corridor) }
    }

    var invoiceNumber by remember { mutableStateOf("FAC-${String.format(Locale.US, "%06d", existingInvoiceCount + 101)}") }
    var controlNumber by remember { mutableStateOf("00-${String.format(Locale.US, "%07d", existingInvoiceCount + 1001)}") }
    var issueDate by remember { mutableStateOf(todayStr) }
    var dueDate by remember { mutableStateOf(defaultDueStr) }
    var subtotalText by remember { mutableStateOf("") }
    var applyIva by remember { mutableStateOf(true) }
    var withholdingPct by remember {
        mutableStateOf(if (company.withholdingAgent) company.withholdingPercent else 0)
    }
    var notes by remember { mutableStateOf("") }

    val subtotalVal = subtotalText.replace(',', '.').toDoubleOrNull() ?: 0.0
    val ivaVal = if (applyIva) subtotalVal * 0.16 else 0.0
    val retentionVal = if (applyIva && withholdingPct > 0) ivaVal * (withholdingPct / 100.0) else 0.0
    val netPayableVal = (subtotalVal + ivaVal - retentionVal).coerceAtLeast(0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar Factura de Proveedor (Cuentas por Pagar)") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (eligibleOrders.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { orderMenuOpen = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("select_oc_for_invoice_button")
                    ) {
                        Text(
                            selectedOrder?.let { "Orden vinculada: ${it.requestCode} (${formatUsd(it.subtotalUsd)})" }
                                ?: "Vincular desde Orden de Compra (Opcional)"
                        )
                    }
                    DropdownMenu(expanded = orderMenuOpen, onDismissRequest = { orderMenuOpen = false }) {
                        OutlinedTextField(
                            value = orderSearch,
                            onValueChange = { orderSearch = it },
                            placeholder = { Text("Buscar orden de compra o proveedor...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        DropdownMenuItem(
                            text = { Text("Factura directa (sin orden de compra)") },
                            onClick = {
                                selectedOrder = null
                                editableLines.clear()
                                orderMenuOpen = false
                            }
                        )
                        filteredOrders.take(40).forEach { oc ->
                            DropdownMenuItem(
                                text = { Text("${oc.requestCode} • ${oc.supplierName} • Base ${formatUsd(oc.subtotalUsd)}") },
                                onClick = {
                                    selectedOrder = oc
                                    editableLines.clear()
                                    editableLines.addAll(oc.parsedItems())
                                    val matchedSup = suppliers.firstOrNull { it.id == oc.supplierId || it.name.equals(oc.supplierName, ignoreCase = true) }
                                    selectedSupplier = matchedSup
                                    supplierNameInput = matchedSup?.name ?: oc.supplierName
                                    supplierRifInput = matchedSup?.rif ?: ""
                                    subtotalText = String.format(Locale.US, "%.2f", oc.subtotalUsd)
                                    applyIva = oc.ivaUsd > 0.0
                                    notes = "Factura asociada a ${oc.requestCode}: ${oc.title}"
                                    orderMenuOpen = false
                                }
                            )
                        }
                    }
                }

                if (editableLines.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Precios de ítems (edita si varió respecto a la orden para actualizar costos):",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = kalpeColors.warning
                            )
                            editableLines.forEachIndexed { idx, line ->
                                var unitPriceInput by remember(selectedOrder?.id, idx) {
                                    mutableStateOf(String.format(Locale.US, "%.2f", line.unitCostUsd))
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(line.description.ifBlank { line.sku }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        Text("${formatQty(line.quantity)} ${line.uom}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    OutlinedTextField(
                                        value = unitPriceInput,
                                        onValueChange = { txt ->
                                            unitPriceInput = txt
                                            val p = txt.replace(',', '.').toDoubleOrNull()
                                            if (p != null && p >= 0.0) {
                                                editableLines[idx] = editableLines[idx].copy(unitCostUsd = p)
                                                val newSub = editableLines.sumOf { it.lineTotalUsd() }
                                                subtotalText = String.format(Locale.US, "%.2f", newSub)
                                            }
                                        },
                                        label = { Text("Unit. $") },
                                        singleLine = true,
                                        modifier = Modifier.weight(0.75f)
                                    )
                                }
                            }
                        }
                    }
                }

                if (suppliers.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { supplierMenuOpen = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Proveedor: ${supplierNameInput.ifBlank { "Seleccionar proveedor" }}")
                    }
                    DropdownMenu(expanded = supplierMenuOpen, onDismissRequest = { supplierMenuOpen = false }) {
                        OutlinedTextField(
                            value = supplierSearch,
                            onValueChange = { supplierSearch = it },
                            placeholder = { Text("Buscar proveedor o RIF...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        filteredSuppliers.take(40).forEach { sup ->
                            DropdownMenuItem(
                                text = { Text("${sup.name} (${sup.rif})") },
                                onClick = {
                                    selectedSupplier = sup
                                    supplierNameInput = sup.name
                                    supplierRifInput = sup.rif
                                    supplierMenuOpen = false
                                }
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = supplierNameInput,
                        onValueChange = { supplierNameInput = it },
                        label = { Text("Nombre del Proveedor *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = supplierRifInput,
                    onValueChange = { supplierRifInput = it },
                    label = { Text("RIF del Proveedor") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = invoiceNumber,
                        onValueChange = { invoiceNumber = it },
                        label = { Text("N° Factura *") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("invoice_number_input")
                    )
                    OutlinedTextField(
                        value = controlNumber,
                        onValueChange = { controlNumber = it },
                        label = { Text("N° Control") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = issueDate,
                        onValueChange = { issueDate = it },
                        label = { Text("Fecha Emisión") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dueDate,
                        onValueChange = { dueDate = it },
                        label = { Text("Vencimiento") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = subtotalText,
                    onValueChange = { subtotalText = it },
                    label = { Text("Base Imponible / Subtotal (USD) *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invoice_subtotal_input")
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = applyIva, onCheckedChange = { applyIva = it })
                    Text("Aplica IVA 16% (SENIAT)", style = MaterialTheme.typography.bodyMedium)
                }

                if (applyIva) {
                    Text("Porcentaje Retención IVA SENIAT:", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "0% (No Retiene)", 75 to "75% Especial", 100 to "100% Total").forEach { (pct, lbl) ->
                            FilterChip(
                                selected = withholdingPct == pct,
                                onClick = { withholdingPct = pct },
                                label = { Text(lbl) }
                            )
                        }
                    }
                }

                Surface(
                    color = kalpeColors.slateContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            "Resumen Fiscal (BCV ${String.format(Locale.US, "%.2f", bcvRate)})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = kalpeColors.navy
                        )
                        Text("Base: ${formatUsd(subtotalVal)}  •  IVA 16%: ${formatUsd(ivaVal)}", style = MaterialTheme.typography.bodySmall)
                        Text("Retención SENIAT ($withholdingPct%): -${formatUsd(retentionVal)}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Neto a Pagar: ${formatUsd(netPayableVal)} (${formatBs(netPayableVal, bcvRate)})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = kalpeColors.navy
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones / Concepto") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        selectedOrder?.id.orEmpty(),
                        selectedOrder?.requestCode.orEmpty(),
                        selectedSupplier?.id ?: selectedOrder?.supplierId.orEmpty(),
                        supplierNameInput,
                        supplierRifInput,
                        invoiceNumber,
                        controlNumber,
                        issueDate,
                        dueDate,
                        subtotalVal,
                        applyIva,
                        if (applyIva) withholdingPct else 0,
                        notes,
                        editableLines.toList()
                    )
                },
                enabled = invoiceNumber.trim().length >= 2 && supplierNameInput.trim().length >= 2 && subtotalVal > 0.0,
                modifier = Modifier.testTag("save_vendor_invoice_button")
            ) {
                Text("Cargar Factura")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InvoicePaymentDialog(
    invoice: VendorInvoice,
    bcvRate: Double,
    onDismiss: () -> Unit,
    onConfirmPayment: (amountUsd: Double, method: String, reference: String, notes: String, paymentProofRef: String, paymentBsAmount: Double) -> Unit
) {
    val remaining = invoice.remainingUsd()
    val effectiveBcv = invoice.bcvRate.takeIf { it > 0.0 } ?: bcvRate
    var amountText by remember { mutableStateOf(String.format(Locale.US, "%.2f", remaining)) }
    var bsAmountText by remember {
        val defaultBs = invoice.paymentBsAmount.takeIf { it > 0.0 } ?: (remaining * effectiveBcv)
        mutableStateOf(String.format(Locale.US, "%.2f", defaultBs))
    }
    var method by remember { mutableStateOf("Transferencia Bs.") }
    var reference by remember { mutableStateOf("") }
    var proofRef by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    val amountVal = amountText.replace(',', '.').toDoubleOrNull() ?: 0.0
    val bsVal = bsAmountText.replace(',', '.').toDoubleOrNull() ?: (amountVal * effectiveBcv)
    val methods = listOf("Transferencia Bs.", "Pago Móvil", "Tarjeta Débito/Crédito", "Zelle", "Efectivo USD", "Transferencia USD")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar Pago y Comprobante (Gerencia)") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "${invoice.invoiceNumber} • ${invoice.supplierName}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Saldo pendiente: ${formatUsd(remaining)} (${formatBs(remaining, effectiveBcv)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { txt ->
                            amountText = txt
                            txt.replace(',', '.').toDoubleOrNull()?.let { u ->
                                bsAmountText = String.format(Locale.US, "%.2f", u * effectiveBcv)
                            }
                        },
                        label = { Text("Monto USD *") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("payment_amount_input")
                    )
                    OutlinedTextField(
                        value = bsAmountText,
                        onValueChange = { bsAmountText = it },
                        label = { Text("Pagado en Bs.") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val half = remaining * 0.5
                            amountText = String.format(Locale.US, "%.2f", half)
                            bsAmountText = String.format(Locale.US, "%.2f", half * effectiveBcv)
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Abono 50%") }
                    OutlinedButton(
                        onClick = {
                            amountText = String.format(Locale.US, "%.2f", remaining)
                            bsAmountText = String.format(Locale.US, "%.2f", remaining * effectiveBcv)
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Saldo Total") }
                }

                Text("Instrumento de Pago:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    methods.forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = { Text(m) }
                        )
                    }
                }

                OutlinedTextField(
                    value = reference,
                    onValueChange = { reference = it },
                    label = { Text("N° Referencia / Banco *") },
                    placeholder = { Text("Ej. Banesco 0048192") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("payment_reference_input")
                )

                OutlinedTextField(
                    value = proofRef,
                    onValueChange = { proofRef = it },
                    label = { Text("Comprobante de Pago (N° / Enlace / Lote)") },
                    placeholder = { Text("Ej. COMP-2026-0841") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Nota interna (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmPayment(amountVal, method, reference, notes, proofRef.ifBlank { reference }, bsVal) },
                enabled = amountVal > 0.0 && amountVal <= remaining + 0.01 && reference.trim().isNotEmpty(),
                modifier = Modifier.testTag("confirm_payment_button")
            ) {
                Text("Registrar Pago")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun InvoiceRefundDialog(
    invoice: VendorInvoice,
    bcvRate: Double,
    onDismiss: () -> Unit,
    onConfirmRefund: (refundUsd: Double, reference: String, reason: String) -> Unit
) {
    var refundText by remember { mutableStateOf("") }
    var refundRef by remember { mutableStateOf("") }
    var refundReason by remember { mutableStateOf("") }

    val refundVal = refundText.replace(',', '.').toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar Reintegro de Dinero") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${invoice.invoiceNumber} • ${invoice.supplierName}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Neto factura: ${formatUsd(invoice.netPayableUsd)} • Pagado: ${formatUsd(invoice.paidUsd)}" +
                        if (invoice.refundUsd > 0.0) " • Reintegrado prev.: ${formatUsd(invoice.refundUsd)}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = refundText,
                    onValueChange = { refundText = it },
                    label = { Text("Monto del Reintegro (USD) *") },
                    placeholder = { Text("Ej. 25.00") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invoice_refund_amount_input")
                )
                if (refundVal > 0.0) {
                    Text(
                        text = "Equivalente: ${formatBs(refundVal, bcvRate)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedTextField(
                    value = refundRef,
                    onValueChange = { refundRef = it },
                    label = { Text("N° Referencia / Nota de Crédito / Transferencia") },
                    placeholder = { Text("Ej. Transferencia Banesco #99812 / Nota de Crédito 0041") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invoice_refund_ref_input")
                )
                OutlinedTextField(
                    value = refundReason,
                    onValueChange = { refundReason = it },
                    label = { Text("Motivo del Reintegro *") },
                    placeholder = { Text("Ej. Diferencia de precio, devolución parcial, pago excedente") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invoice_refund_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmRefund(refundVal, refundRef, refundReason) },
                enabled = refundVal > 0.0 && refundReason.trim().length >= 2,
                modifier = Modifier.testTag("confirm_invoice_refund_button")
            ) {
                Text("Registrar Reintegro")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

