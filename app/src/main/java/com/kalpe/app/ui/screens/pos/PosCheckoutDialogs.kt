package com.kalpe.app.ui.screens.pos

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.pos.PosCalculator
import com.kalpe.app.data.pos.PosKdsStation
import com.kalpe.app.data.pos.PosOrder
import com.kalpe.app.data.pos.PosOrderItem
import com.kalpe.app.data.pos.PosOrderTotals
import com.kalpe.app.data.pos.PosPaymentLine
import com.kalpe.app.data.pos.PosPaymentMethod
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatBs
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.ui.theme.kalpeColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PosCheckoutDialog(
    totals: PosOrderTotals,
    bcvRate: Double,
    initialCustomerName: String,
    initialCustomerRif: String,
    clients: List<ClientSite>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (
        payments: List<PosPaymentLine>,
        preferredChangeCurrency: String,
        creditClient: ClientSite?,
        customerName: String,
        customerRif: String
    ) -> Unit
) {
    var customerName by remember { mutableStateOf(initialCustomerName.ifBlank { "Cliente Contado" }) }
    var customerRif by remember { mutableStateOf(initialCustomerRif) }
    var selectedMethod by remember { mutableStateOf(PosPaymentMethod.EFECTIVO_USD) }
    var amountInput by remember { mutableStateOf(String.format(Locale.US, "%.2f", totals.totalUsd)) }
    var refInput by remember { mutableStateOf("") }
    var preferredChangeCurrency by remember { mutableStateOf("USD") }
    var selectedCreditClientId by remember { mutableStateOf("") }

    val payments = remember { mutableStateListOf<PosPaymentLine>() }
    val settlement = remember(payments.toList(), totals.totalUsd, bcvRate, preferredChangeCurrency) {
        PosCalculator.computeMixedPayments(
            totalDueUsd = totals.totalUsd,
            bcvRate = bcvRate,
            payments = payments.toList(),
            preferredChangeCurrency = preferredChangeCurrency
        )
    }

    val creditClient = remember(clients, selectedCreditClientId) {
        clients.firstOrNull { it.id == selectedCreditClientId }
    }
    val hasCreditPayment = settlement.creditAmountUsd > 0.009
    val creditInvalidReason = remember(hasCreditPayment, creditClient, settlement.creditAmountUsd) {
        when {
            !hasCreditPayment -> null
            creditClient == null -> "Selecciona el cliente registrado para el pago a Crédito."
            creditClient.creditBlocked -> "El cliente ${creditClient.name} tiene el crédito bloqueado."
            creditClient.creditLimitUsd > 0.0 &&
                (creditClient.currentBalanceUsd + settlement.creditAmountUsd > creditClient.creditLimitUsd + 0.01) ->
                "Excede el límite de crédito disponible (${formatUsd(creditClient.creditLimitUsd - creditClient.currentBalanceUsd)})."
            else -> null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Payments, contentDescription = null, tint = kalpeColors.navy)
                Column {
                    Text("Cobro Bimoneda POS", fontWeight = FontWeight.Bold)
                    Text(
                        text = "Total: ${formatUsd(totals.totalUsd)} • ${formatBs(totals.totalUsd, bcvRate)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = kalpeColors.slate,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = kalpeColors.warningContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = PosOrder.NON_FISCAL_LEGEND,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = kalpeColors.warning,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customerName,
                        onValueChange = { customerName = it },
                        label = { Text("Cliente") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("pos_checkout_customer_name")
                    )
                    OutlinedTextField(
                        value = customerRif,
                        onValueChange = { customerRif = it },
                        label = { Text("CI / RIF") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pos_checkout_customer_rif")
                    )
                }

                Text(
                    text = "Método de pago (${if (selectedMethod.isBolivarMethod) "en Bs." else "en USD"})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = kalpeColors.navy
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PosPaymentMethod.entries.forEach { method ->
                        FilterChip(
                            selected = selectedMethod == method,
                            onClick = {
                                selectedMethod = method
                                val rem = if (settlement.remainingUsd > 0.009) settlement.remainingUsd else totals.totalUsd
                                amountInput = if (method.isBolivarMethod) {
                                    String.format(Locale.US, "%.2f", PosCalculator.round2(rem * bcvRate))
                                } else {
                                    String.format(Locale.US, "%.2f", rem)
                                }
                            },
                            label = { Text(method.label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("pos_method_${method.code.lowercase()}")
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it },
                        label = {
                            Text(if (selectedMethod.isBolivarMethod) "Monto Bs." else "Monto USD")
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pos_payment_amount_input")
                    )
                    if (selectedMethod.requiresReference) {
                        OutlinedTextField(
                            value = refInput,
                            onValueChange = { refInput = it },
                            label = { Text("Ref. #") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pos_payment_ref_input")
                        )
                    }
                    Button(
                        onClick = {
                            val parsed = amountInput.replace(',', '.').toDoubleOrNull() ?: 0.0
                            if (parsed > 0.0) {
                                val line = if (selectedMethod.isBolivarMethod) {
                                    PosPaymentLine(
                                        method = selectedMethod.code,
                                        amountUsd = PosCalculator.round4(parsed / bcvRate.coerceAtLeast(0.01)),
                                        amountBs = PosCalculator.round2(parsed),
                                        reference = refInput.trim()
                                    )
                                } else {
                                    PosPaymentLine(
                                        method = selectedMethod.code,
                                        amountUsd = PosCalculator.round2(parsed),
                                        amountBs = 0.0,
                                        reference = refInput.trim()
                                    )
                                }
                                payments.add(line)
                                refInput = ""
                                val nextRem = PosCalculator.computeMixedPayments(
                                    totals.totalUsd,
                                    bcvRate,
                                    payments.toList(),
                                    preferredChangeCurrency
                                ).remainingUsd
                                amountInput = if (nextRem > 0.009) {
                                    if (selectedMethod.isBolivarMethod) {
                                        String.format(Locale.US, "%.2f", PosCalculator.round2(nextRem * bcvRate))
                                    } else {
                                        String.format(Locale.US, "%.2f", nextRem)
                                    }
                                } else {
                                    "0.00"
                                }
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("pos_add_payment_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Agregar pago", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Agregar")
                    }
                }

                if (payments.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Abonos registrados:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    payments.forEachIndexed { idx, line ->
                        val m = line.methodEnum()
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = m.label + if (line.reference.isNotBlank()) " #${line.reference}" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (m.isBolivarMethod) {
                                            "Bs. ${String.format(Locale.US, "%.2f", line.amountBs)} (eq. ${formatUsd(line.amountUsd)})"
                                        } else {
                                            formatUsd(line.amountUsd)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { payments.removeAt(idx) },
                                    modifier = Modifier.testTag("pos_remove_payment_$idx")
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Quitar pago",
                                        tint = kalpeColors.danger
                                    )
                                }
                            }
                        }
                    }
                }

                if (hasCreditPayment || selectedMethod == PosPaymentMethod.CREDITO) {
                    Text(
                        text = "Cliente para Crédito en Cuenta Corriente:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        clients.filter { it.active }.take(10).forEach { cli ->
                            FilterChip(
                                selected = selectedCreditClientId == cli.id,
                                onClick = {
                                    selectedCreditClientId = cli.id
                                    customerName = cli.name
                                    customerRif = cli.rif
                                },
                                label = { Text("${cli.name} (${formatUsd(cli.currentBalanceUsd)})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    if (creditInvalidReason != null) {
                        StatusPill(
                            label = creditInvalidReason,
                            containerColor = kalpeColors.dangerContainer,
                            contentColor = kalpeColors.danger
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Pagado acumulado:", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "${formatUsd(settlement.paidUsd)} / Bs.${String.format(Locale.US, "%.2f", settlement.paidBs)}",
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        if (settlement.remainingUsd > 0.009) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Faltante por cobrar:", color = kalpeColors.danger, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "${formatUsd(settlement.remainingUsd)} / Bs.${String.format(Locale.US, "%.2f", settlement.remainingBs)}",
                                    color = kalpeColors.danger,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        } else if (settlement.isFullyPaid) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Vuelto a entregar:", color = kalpeColors.success, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                val vueltoTxt = buildString {
                                    if (settlement.changeUsd > 0.005) append("${formatUsd(settlement.changeUsd)} ")
                                    if (settlement.changeBs > 0.005) append("Bs.${String.format(Locale.US, "%.2f", settlement.changeBs)}")
                                    if (isBlank()) append("$0.00 (Exacto)")
                                }.trim()
                                Text(vueltoTxt, color = kalpeColors.success, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                            }
                            Text("Moneda preferida para vuelto:", style = MaterialTheme.typography.labelSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("USD" to "Todo USD", "BS" to "Todo Bs.", "MIXTO" to "Mixto ($ + Bs)").forEach { (code, lbl) ->
                                    FilterChip(
                                        selected = preferredChangeCurrency == code,
                                        onClick = { preferredChangeCurrency = code },
                                        label = { Text(lbl) },
                                        modifier = Modifier.heightIn(min = 48.dp)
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
                    val effectivePayments = if (payments.isNotEmpty()) {
                        settlement.normalizedPayments
                    } else {
                        val parsed = amountInput.replace(',', '.').toDoubleOrNull() ?: 0.0
                        if (parsed > 0.0) {
                            val single = if (selectedMethod.isBolivarMethod) {
                                PosPaymentLine(
                                    method = selectedMethod.code,
                                    amountUsd = PosCalculator.round4(parsed / bcvRate.coerceAtLeast(0.01)),
                                    amountBs = PosCalculator.round2(parsed),
                                    reference = refInput.trim()
                                )
                            } else {
                                PosPaymentLine(
                                    method = selectedMethod.code,
                                    amountUsd = PosCalculator.round2(parsed),
                                    amountBs = 0.0,
                                    reference = refInput.trim()
                                )
                            }
                            PosCalculator.computeMixedPayments(
                                totals.totalUsd,
                                bcvRate,
                                listOf(single),
                                preferredChangeCurrency
                            ).normalizedPayments
                        } else emptyList()
                    }
                    val finalCheck = PosCalculator.computeMixedPayments(
                        totals.totalUsd,
                        bcvRate,
                        effectivePayments,
                        preferredChangeCurrency
                    )
                    if (finalCheck.isFullyPaid) {
                        onConfirm(
                            finalCheck.normalizedPayments,
                            preferredChangeCurrency,
                            if (finalCheck.creditAmountUsd > 0.009) creditClient else null,
                            customerName.trim().ifBlank { "Cliente Contado" },
                            customerRif.trim()
                        )
                    }
                },
                enabled = !isBusy && creditInvalidReason == null && (
                    settlement.isFullyPaid || (
                        payments.isEmpty() && PosCalculator.computeMixedPayments(
                            totals.totalUsd,
                            bcvRate,
                            listOf(
                                if (selectedMethod.isBolivarMethod) {
                                    val bs = amountInput.replace(',', '.').toDoubleOrNull() ?: 0.0
                                    PosPaymentLine(selectedMethod.code, PosCalculator.round4(bs / bcvRate.coerceAtLeast(0.01)), bs, refInput)
                                } else {
                                    val usd = amountInput.replace(',', '.').toDoubleOrNull() ?: 0.0
                                    PosPaymentLine(selectedMethod.code, usd, 0.0, refInput)
                                }
                            ),
                            preferredChangeCurrency
                        ).isFullyPaid
                    )
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("pos_confirm_checkout_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isBusy) "Procesando..." else "Confirmar Venta")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancelar")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PosCartItemEditDialog(
    item: PosOrderItem,
    canEditUnitPrice: Boolean,
    showReturnablesOption: Boolean,
    onDismiss: () -> Unit,
    onSave: (PosOrderItem) -> Unit
) {
    var qtyInput by remember { mutableStateOf(if (item.quantity % 1.0 == 0.0) item.quantity.toInt().toString() else item.quantity.toString()) }
    var priceInput by remember { mutableStateOf(String.format(Locale.US, "%.2f", item.unitPriceUsd)) }
    var discInput by remember { mutableStateOf(String.format(Locale.US, "%.1f", item.discountPercent)) }
    var station by remember { mutableStateOf(PosKdsStation.fromCode(item.station)) }
    var modifiers by remember { mutableStateOf(item.modifiers.toSet()) }
    var customMod by remember { mutableStateOf("") }
    var returnableQtyInput by remember { mutableStateOf(item.returnableQty.toString()) }
    var returnableSkuInput by remember { mutableStateOf(item.returnableSku) }

    val quickMods = listOf("Sin hielo", "Poco dulce", "Extra queso", "Para llevar", "Sin cebolla", "Bien cocido", "Sin picante")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.description, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyInput,
                        onValueChange = { qtyInput = it },
                        label = { Text("Cantidad") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("pos_edit_item_qty")
                    )
                    OutlinedTextField(
                        value = discInput,
                        onValueChange = { discInput = it },
                        label = { Text("Desc. %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("pos_edit_item_disc")
                    )
                }
                if (canEditUnitPrice) {
                    OutlinedTextField(
                        value = priceInput,
                        onValueChange = { priceInput = it },
                        label = { Text("Precio Unitario USD (Gerencia/Admin)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("pos_edit_item_price")
                    )
                }

                Text("Estación de preparación (KDS):", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PosKdsStation.entries.forEach { st ->
                        FilterChip(
                            selected = station == st,
                            onClick = { station = st },
                            label = { Text(st.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Text("Modificadores rápidos:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    quickMods.forEach { mod ->
                        FilterChip(
                            selected = mod in modifiers,
                            onClick = { modifiers = if (mod in modifiers) modifiers - mod else modifiers + mod },
                            label = { Text(mod) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = customMod,
                        onValueChange = { customMod = it },
                        label = { Text("Nota / modificador extra") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            val clean = customMod.trim()
                            if (clean.isNotEmpty()) {
                                modifiers = modifiers + clean
                                customMod = ""
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("+") }
                }

                if (showReturnablesOption) {
                    HorizontalDivider()
                    Text("Envases Retornables (Gavera / Botellón):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = returnableSkuInput,
                            onValueChange = { returnableSkuInput = it },
                            label = { Text("SKU Envase") },
                            placeholder = { Text("GAV-36") },
                            singleLine = true,
                            modifier = Modifier.weight(1.2f)
                        )
                        OutlinedTextField(
                            value = returnableQtyInput,
                            onValueChange = { returnableQtyInput = it },
                            label = { Text("Cant.") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val q = (qtyInput.replace(',', '.').toDoubleOrNull() ?: item.quantity).coerceAtLeast(0.01)
                    val p = if (canEditUnitPrice) {
                        (priceInput.replace(',', '.').toDoubleOrNull() ?: item.unitPriceUsd).coerceAtLeast(0.0)
                    } else item.unitPriceUsd
                    val d = (discInput.replace(',', '.').toDoubleOrNull() ?: 0.0).coerceIn(0.0, 100.0)
                    val rQty = returnableQtyInput.toIntOrNull()?.coerceAtLeast(0) ?: 0
                    val updated = item.copy(
                        quantity = q,
                        unitPriceUsd = p,
                        discountPercent = d,
                        station = station.code,
                        modifiers = modifiers.toList(),
                        returnableQty = rQty,
                        returnableSku = returnableSkuInput.trim().uppercase()
                    )
                    onSave(updated.copy(lineTotalUsd = PosCalculator.computeLineNetUsd(updated)))
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("pos_save_item_edit")
            ) { Text("Aplicar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cerrar") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PosBillSplitDialog(
    items: List<PosOrderItem>,
    bcvRate: Double,
    tipPercent: Double,
    onDismiss: () -> Unit
) {
    var mode by remember { mutableIntStateOf(0) } // 0 = Equal, 1 = By Item
    var parts by remember { mutableIntStateOf(2) }
    var selectedIndexes by remember { mutableStateOf(setOf<Int>()) }

    val dummyOrder = remember(items, bcvRate, tipPercent) {
        val t = PosCalculator.computeOrderTotals(items, 0.0, tipPercent, bcvRate)
        PosOrder(
            items = items.map { it.toMap() },
            subtotalUsd = t.subtotalUsd,
            ivaUsd = t.ivaUsd,
            tipUsd = t.tipUsd,
            totalUsd = t.totalUsd,
            bcvRate = bcvRate
        )
    }

    val equalChecks = remember(dummyOrder, parts) {
        PosCalculator.splitOrderEqual(dummyOrder, parts)
    }
    val itemChecks = remember(dummyOrder, selectedIndexes, tipPercent) {
        PosCalculator.splitOrderByItemIndexes(dummyOrder, selectedIndexes, tipPercent)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dividir Cuenta", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == 0,
                        onClick = { mode = 0 },
                        label = { Text("Partes Iguales") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = mode == 1,
                        onClick = { mode = 1 },
                        label = { Text("Por Ítems") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }

                if (mode == 0) {
                    Text("Cantidad de comensales:", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        (2..8).forEach { n ->
                            FilterChip(
                                selected = parts == n,
                                onClick = { parts = n },
                                label = { Text("$n personas") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    equalChecks.forEach { chk ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(chk.label, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${formatUsd(chk.totalUsd)} • ${formatBs(chk.totalUsd, bcvRate)}",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                } else {
                    Text("Marca los ítems de la Subcuenta A:", style = MaterialTheme.typography.labelMedium)
                    items.forEachIndexed { idx, it ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = idx in selectedIndexes,
                                onCheckedChange = { checked ->
                                    selectedIndexes = if (checked) selectedIndexes + idx else selectedIndexes - idx
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                            Text(
                                text = "${it.quantity}x ${it.description}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                formatUsd(PosCalculator.computeLineNetUsd(it)),
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    HorizontalDivider()
                    listOf(itemChecks.first, itemChecks.second).forEach { chk ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = kalpeColors.navyContainer.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(chk.label, fontWeight = FontWeight.Bold)
                                Text(
                                    "${formatUsd(chk.totalUsd)} • ${formatBs(chk.totalUsd, bcvRate)}",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Listo")
            }
        }
    )
}

@Composable
fun PosVoidOrderDialog(
    order: PosOrder,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirmVoid: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = kalpeColors.danger) },
        title = { Text("Anular Ticket ${order.ticketCode}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Esta acción anulará el ticket por ${formatUsd(order.totalUsd)} y ejecutará un movimiento REVERSO_POS devolviendo automáticamente el stock/ingredientes al inventario.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Motivo de anulación *") },
                    placeholder = { Text("Ej: Error de digitación / devolución inmediata") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("pos_void_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmVoid(reason.trim()) },
                enabled = !isBusy && reason.trim().length >= 3,
                colors = ButtonDefaults.buttonColors(containerColor = kalpeColors.danger),
                modifier = Modifier.heightIn(min = 48.dp).testTag("pos_confirm_void_button")
            ) {
                Text(if (isBusy) "Anulando..." else "Anular y Reversar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancelar") }
        }
    )
}
