package com.kalpe.app.ui.screens.pos

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.pos.PosCalculator
import com.kalpe.app.data.pos.PosOrder
import com.kalpe.app.data.pos.PosPaymentMethod
import com.kalpe.app.data.pos.PosShift
import com.kalpe.app.data.pos.PosShiftCloseSummary
import com.kalpe.app.data.pos.PosShiftStatus
import com.kalpe.app.ui.components.ErpElevatedCard
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.ui.theme.kalpeColors
import java.util.Locale

@Composable
fun PosOpenShiftDialog(
    bcvRate: Double,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onOpenShift: (registerName: String, openingCashUsd: Double, openingCashBs: Double, notes: String) -> Unit
) {
    var registerName by remember { mutableStateOf("Caja 1") }
    var openingUsd by remember { mutableStateOf("0.00") }
    var openingBs by remember { mutableStateOf("0.00") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.LockOpen, contentDescription = null, tint = kalpeColors.success) },
        title = { Text("Apertura de Turno de Caja") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Tasa BCV fijada al abrir: ${String.format(Locale.US, "%.2f", bcvRate)} Bs./USD",
                    style = MaterialTheme.typography.labelMedium,
                    color = kalpeColors.slate,
                    fontFamily = FontFamily.Monospace
                )
                OutlinedTextField(
                    value = registerName,
                    onValueChange = { registerName = it },
                    label = { Text("Nombre de Caja / Terminal *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pos_open_register_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = openingUsd,
                        onValueChange = { openingUsd = it },
                        label = { Text("Fondo USD") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("pos_open_cash_usd")
                    )
                    OutlinedTextField(
                        value = openingBs,
                        onValueChange = { openingBs = it },
                        label = { Text("Fondo Bs.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("pos_open_cash_bs")
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val usd = (openingUsd.replace(',', '.').toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                    val bs = (openingBs.replace(',', '.').toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                    onOpenShift(registerName.trim().ifBlank { "Caja 1" }, usd, bs, notes.trim())
                },
                enabled = !isBusy && registerName.trim().isNotEmpty(),
                modifier = Modifier.heightIn(min = 48.dp).testTag("pos_confirm_open_shift")
            ) {
                Text(if (isBusy) "Abriendo..." else "Abrir Caja")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancelar") }
        }
    )
}

@Composable
fun PosCloseShiftZDialog(
    shift: PosShift,
    shiftOrders: List<PosOrder>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirmCloseZ: (declaredTotals: Map<String, Double>, notes: String) -> Unit
) {
    val declaredInputs = remember {
        mutableStateMapOf<String, String>().apply {
            PosPaymentMethod.entries.forEach { put(it.code, "") }
        }
    }
    var notes by remember { mutableStateOf("") }

    val parsedDeclared = PosPaymentMethod.entries.associate { m ->
        m.code to (declaredInputs[m.code]?.replace(',', '.')?.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
    }
    val previewSummary = remember(shift, shiftOrders, parsedDeclared.values.toList()) {
        PosCalculator.computeShiftCloseSummary(shift, shiftOrders, parsedDeclared)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = kalpeColors.navy) },
        title = { Text("Cierre Z — ${shift.shiftCode}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        modifier = Modifier.padding(8.dp)
                    )
                }

                Text(
                    text = "Tickets cobrados: ${previewSummary.ticketsCount} • Anulados: ${previewSummary.voidedCount} • Ventas: ${formatUsd(previewSummary.grossSalesUsd)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Fondo inicial: ${formatUsd(shift.openingCashUsd)} + Bs.${String.format(Locale.US, "%.2f", shift.openingCashBs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider()

                PosPaymentMethod.entries.forEach { m ->
                    val exp = previewSummary.expectedTotals[m.code] ?: 0.0
                    val prefix = if (m.isBolivarMethod) "Bs." else "$"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1.1f)) {
                            Text(m.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Esperado: $prefix${String.format(Locale.US, "%.2f", exp)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedTextField(
                            value = declaredInputs[m.code].orEmpty(),
                            onValueChange = { declaredInputs[m.code] = it },
                            label = { Text("Contado $prefix") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(0.9f).testTag("pos_z_declared_${m.code.lowercase()}")
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Diferencia USD: ${formatUsd(previewSummary.differenceUsd)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = if (previewSummary.differenceUsd < -0.01) kalpeColors.danger else kalpeColors.navy
                        )
                        Text(
                            text = "Diferencia Bs.: Bs.${String.format(Locale.US, "%.2f", previewSummary.differenceBs)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = if (previewSummary.differenceBs < -0.01) kalpeColors.danger else kalpeColors.navy
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones del cierre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmCloseZ(parsedDeclared, notes.trim()) },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = kalpeColors.navy),
                modifier = Modifier.heightIn(min = 48.dp).testTag("pos_confirm_close_z")
            ) {
                Text(if (isBusy) "Cerrando..." else "Confirmar Cierre Z")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancelar") }
        }
    )
}

@Composable
fun PosShiftTabContent(
    activeShift: PosShift?,
    shifts: List<PosShift>,
    orders: List<PosOrder>,
    canOperateShift: Boolean,
    onOpenShiftClick: () -> Unit,
    onCloseShiftClick: (PosShift) -> Unit,
    onPrintCloseZPdf: (PosShift, PosShiftCloseSummary) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            if (activeShift != null) {
                val shiftOrders = orders.filter { it.shiftId == activeShift.id }
                val liveSummary = PosCalculator.computeShiftCloseSummary(activeShift, shiftOrders, emptyMap())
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
                            Column {
                                Text(
                                    text = "Reporte X en Curso • ${activeShift.shiftCode}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${activeShift.registerName} • Cajero: ${activeShift.cashierName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                label = "ABIERTA",
                                containerColor = kalpeColors.successContainer,
                                contentColor = kalpeColors.success
                            )
                        }

                        HorizontalDivider()

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Ventas Brutas Turno:", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "${formatUsd(liveSummary.grossSalesUsd)} (${liveSummary.ticketsCount} tickets)",
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        PosPaymentMethod.entries.forEach { m ->
                            val exp = liveSummary.expectedTotals[m.code] ?: 0.0
                            val prefix = if (m.isBolivarMethod) "Bs." else "$"
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(m.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("$prefix${String.format(Locale.US, "%.2f", exp)}", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        if (canOperateShift) {
                            Button(
                                onClick = { onCloseShiftClick(activeShift) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pos_trigger_close_z_button")
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Ejecutar Cierre Z y Cuadre")
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ErpEmptyState(
                        icon = Icons.Rounded.LockOpen,
                        title = "No hay Turno de Caja abierto",
                        subtitle = "Abre un turno indicando el fondo inicial USD/Bs para registrar ventas y emitir Reporte X / Cierre Z."
                    )
                    if (canOperateShift) {
                        Button(
                            onClick = onOpenShiftClick,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("pos_open_shift_cta")
                        ) {
                            Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Abrir Turno de Caja")
                        }
                    }
                }
            }
        }

        val closedShifts = shifts.filter { it.statusEnum() == PosShiftStatus.CERRADA }
        if (closedShifts.isNotEmpty()) {
            item {
                Text(
                    text = "Historial de Cierres Z (${closedShifts.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = kalpeColors.navy,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            items(closedShifts, key = { it.id }) { shift ->
                val shiftOrders = orders.filter { it.shiftId == shift.id }
                val summary = PosCalculator.computeShiftCloseSummary(shift, shiftOrders, shift.declaredTotals)
                ErpElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${shift.shiftCode} • ${shift.registerName}", fontWeight = FontWeight.Bold)
                            Text(
                                text = "Cajero: ${shift.cashierName} • Tickets: ${shift.ticketsCount} • Ventas: ${formatUsd(summary.grossSalesUsd)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Dif: ${formatUsd(shift.differenceUsd)} / Bs.${String.format(Locale.US, "%.2f", shift.differenceBs)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        IconButton(onClick = { onPrintCloseZPdf(shift, summary) }) {
                            Icon(Icons.Rounded.Print, contentDescription = "Imprimir Cierre Z ${shift.shiftCode}")
                        }
                    }
                }
            }
        }
    }
}
