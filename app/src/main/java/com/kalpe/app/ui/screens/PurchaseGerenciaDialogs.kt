package com.kalpe.app.ui.screens

import com.kalpe.app.ui.theme.kalpeColors
import android.content.Context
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.PurchaseRequest
import com.kalpe.app.data.model.PurchaseUrgency
import com.kalpe.app.data.model.Supplier
import com.kalpe.app.data.model.SupplierCorridorPlan
import com.kalpe.app.ui.components.formatBs
import com.kalpe.app.ui.components.formatQty
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.ui.theme.AmberContainer
import com.kalpe.app.ui.theme.AmberTertiary
import com.kalpe.app.ui.theme.CrimsonContainer
import com.kalpe.app.ui.theme.CrimsonDanger
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import java.net.URLEncoder
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GerenciaEditPurchaseDialog(
    request: PurchaseRequest,
    company: Company,
    suppliers: List<Supplier>,
    bcvRate: Double,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        supplier: Supplier?,
        urgency: PurchaseUrgency,
        justification: String,
        items: List<ErpLineItem>,
        editReason: String
    ) -> Unit
) {
    var title by remember(request.id) { mutableStateOf(request.title) }
    var justification by remember(request.id) { mutableStateOf(request.justification) }
    var urgency by remember(request.id) { mutableStateOf(request.urgencyEnum()) }
    var selectedSupplier by remember(request.id) {
        mutableStateOf(suppliers.firstOrNull { it.id == request.supplierId })
    }
    var supExpanded by remember { mutableStateOf(false) }
    var editReason by remember { mutableStateOf("") }

    val editableItems = remember(request.id) {
        mutableStateListOf<ErpLineItem>().apply { addAll(request.parsedItems()) }
    }
    val subtotal = editableItems.sumOf { it.lineTotalUsd() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Editar Orden (Gerencia) — ${request.requestCode}")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = kalpeColors.warningContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Privilegio de Gerencia General: los cambios en órdenes aprobadas o emitidas quedan registrados en Auditoría.",
                        style = MaterialTheme.typography.labelSmall,
                        color = kalpeColors.warning,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Concepto / Título *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = justification,
                    onValueChange = { justification = it },
                    label = { Text("Justificación") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                if (suppliers.isNotEmpty()) {
                    OutlinedButton(onClick = { supExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Proveedor: ${selectedSupplier?.name ?: request.supplierName.ifBlank { "Sin proveedor" }}")
                    }
                    DropdownMenu(expanded = supExpanded, onDismissRequest = { supExpanded = false }) {
                        suppliers.forEach { sup ->
                            DropdownMenuItem(
                                text = { Text(sup.name) },
                                onClick = { selectedSupplier = sup; supExpanded = false }
                            )
                        }
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PurchaseUrgency.entries.forEach { u ->
                        FilterChip(
                            selected = urgency == u,
                            onClick = { urgency = u },
                            label = { Text(u.label) }
                        )
                    }
                }

                HorizontalDivider()
                Text("Ítems de la Orden (${editableItems.size})", style = MaterialTheme.typography.labelLarge)
                editableItems.forEachIndexed { idx, line ->
                    var qtyTxt by remember(line.productId, line.sku, idx) { mutableStateOf(formatQty(line.quantity)) }
                    var costTxt by remember(line.productId, line.sku, idx) { mutableStateOf(String.format(Locale.US, "%.2f", line.unitCostUsd)) }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(line.description.ifBlank { line.sku }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text("Código ${line.sku} • ${line.uom}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (editableItems.size > 1) {
                                    IconButton(onClick = { editableItems.removeAt(idx) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Quitar ítem", tint = kalpeColors.danger)
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = qtyTxt,
                                    onValueChange = {
                                        qtyTxt = it
                                        val q = it.replace(',', '.').toDoubleOrNull()
                                        if (q != null && q > 0.0) {
                                            editableItems[idx] = editableItems[idx].copy(quantity = q)
                                        }
                                    },
                                    label = { Text("Cantidad") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = costTxt,
                                    onValueChange = {
                                        costTxt = it
                                        val c = it.replace(',', '.').toDoubleOrNull()
                                        if (c != null && c >= 0.0) {
                                            editableItems[idx] = editableItems[idx].copy(unitCostUsd = c)
                                        }
                                    },
                                    label = { Text("Unit. USD") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Nuevo subtotal: ${formatUsd(subtotal)} (${formatBs(subtotal, bcvRate)}) • ${company.shortName}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = editReason,
                    onValueChange = { editReason = it },
                    label = { Text("Motivo obligatorio de modificación (Auditoría) *") },
                    placeholder = { Text("Ej. Ajuste de cantidades acordado con proveedor") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gerencia_edit_oc_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, selectedSupplier, urgency, justification, editableItems.toList(), editReason) },
                enabled = title.trim().length >= 2 && editableItems.isNotEmpty() && editReason.trim().length >= 3,
                modifier = Modifier.testTag("confirm_gerencia_edit_oc_button")
            ) {
                Text("Guardar Cambios")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
internal fun GerenciaDeletePurchaseDialog(
    request: PurchaseRequest,
    onDismiss: () -> Unit,
    onConfirmDelete: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = kalpeColors.danger)
                Text("Eliminar Orden ${request.requestCode}")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = kalpeColors.dangerContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Esta acción eliminará permanentemente la orden ${request.requestCode} (${request.supplierName}) por ${formatUsd(request.totalUsd)} y registrará el motivo en Auditoría.",
                        style = MaterialTheme.typography.bodySmall,
                        color = kalpeColors.danger,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Motivo obligatorio de eliminación *") },
                    placeholder = { Text("Ej. Orden duplicada / cancelada por proveedor") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gerencia_delete_oc_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmDelete(reason) },
                enabled = reason.trim().length >= 3,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger),
                modifier = Modifier.testTag("confirm_gerencia_delete_oc_button")
            ) {
                Text("Eliminar Orden")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
internal fun VehicleRoutePlannerDialog(
    plans: List<SupplierCorridorPlan>,
    bcvRate: Double,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val pickupPlans = remember(plans) { plans.filter { !it.meetsFreeDelivery }.ifEmpty { plans } }
    val initialKm = remember(pickupPlans) {
        pickupPlans.sumOf { it.supplier.distanceKm }.coerceAtLeast(8.0)
    }
    val initialMins = remember(pickupPlans) {
        pickupPlans.sumOf { it.supplier.travelMinutes }.coerceAtLeast(25)
    }

    var distanceKmText by remember { mutableStateOf(String.format(Locale.US, "%.1f", initialKm)) }
    var minutesText by remember { mutableStateOf(initialMins.toString()) }
    var roundTrip by remember { mutableStateOf(true) }
    var kmPerLiterText by remember { mutableStateOf("9.0") }
    var fuelPriceUsdText by remember { mutableStateOf("0.50") }
    var tollsParkingUsdText by remember { mutableStateOf("2.00") }
    var wearPerKmUsdText by remember { mutableStateOf("0.12") }

    val baseKm = distanceKmText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val totalKm = if (roundTrip) baseKm * 2.0 else baseKm
    val baseMins = minutesText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val totalMins = if (roundTrip) baseMins * 2 else baseMins
    val kmPerLiter = kmPerLiterText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(1.0) ?: 9.0
    val fuelPrice = fuelPriceUsdText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.50
    val tolls = tollsParkingUsdText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val wearPerKm = wearPerKmUsdText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    val litersNeeded = totalKm / kmPerLiter
    val fuelCostUsd = litersNeeded * fuelPrice
    val wearCostUsd = totalKm * wearPerKm
    val totalVehicleCostUsd = fuelCostUsd + wearCostUsd + tolls
    val estimatedFreightUsd = plans.sumOf { it.freightUsd }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.DirectionsCar, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Planificador de Ruta y Vehículo")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Paradas de retiro (${pickupPlans.size}): ${pickupPlans.joinToString(" → ") { it.supplier.name }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = distanceKmText,
                        onValueChange = { distanceKmText = it },
                        label = { Text("Dist. ida (km)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { minutesText = it },
                        label = { Text("Tiempo ida (min)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = roundTrip, onCheckedChange = { roundTrip = it })
                    Text("Calcular ida y vuelta (${String.format(Locale.US, "%.1f", totalKm)} km • $totalMins min)", style = MaterialTheme.typography.bodySmall)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = kmPerLiterText,
                        onValueChange = { kmPerLiterText = it },
                        label = { Text("Rend. km/L") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = fuelPriceUsdText,
                        onValueChange = { fuelPriceUsdText = it },
                        label = { Text("Combust. $/L") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = wearPerKmUsdText,
                        onValueChange = { wearPerKmUsdText = it },
                        label = { Text("Desgaste $/km") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = tollsParkingUsdText,
                        onValueChange = { tollsParkingUsdText = it },
                        label = { Text("Peajes/Estac. $") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = kalpeColors.successContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.LocalGasStation, contentDescription = null, tint = kalpeColors.success, modifier = Modifier.size(16.dp))
                            Text("Resumen de Costo Operativo", style = MaterialTheme.typography.titleSmall, color = kalpeColors.success, fontWeight = FontWeight.Bold)
                        }
                        Text("Combustible estimado: ${String.format(Locale.US, "%.2f", litersNeeded)} L = ${formatUsd(fuelCostUsd)}", style = MaterialTheme.typography.bodySmall)
                        Text("Desgaste vehicular (${String.format(Locale.US, "%.1f", totalKm)} km): ${formatUsd(wearCostUsd)}", style = MaterialTheme.typography.bodySmall)
                        Text("Peajes / estacionamiento: ${formatUsd(tolls)}", style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        Text(
                            text = "Total gasto vehicular: ${formatUsd(totalVehicleCostUsd)} (${formatBs(totalVehicleCostUsd, bcvRate)})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (estimatedFreightUsd > 0.0) {
                            val diff = estimatedFreightUsd - totalVehicleCostUsd
                            Text(
                                text = if (diff >= 0.0) "Retiro propio ahorra ${formatUsd(diff)} vs. flete cotizado (${formatUsd(estimatedFreightUsd)})."
                                else "Flete del proveedor (${formatUsd(estimatedFreightUsd)}) es más económico por ${formatUsd(-diff)}.",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (diff >= 0.0) kalpeColors.success else kalpeColors.warning
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = { openMultiStopGoogleMapsRoute(context, pickupPlans.map { it.supplier }) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_route_google_maps_button")
                ) {
                    Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(18.dp), tint = kalpeColors.slate)
                    Spacer(Modifier.width(6.dp))
                    Text("Abrir Ruta de Paradas en Google Maps")
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Listo") }
        }
    )
}

internal fun openMultiStopGoogleMapsRoute(context: Context, suppliers: List<Supplier>) {
    if (suppliers.isEmpty()) return
    val queries = suppliers.map { sup ->
        val raw = sup.address.ifBlank { "${sup.name} ${sup.corridor} Caracas" }
        URLEncoder.encode(raw.trim(), "UTF-8")
    }
    val url = if (queries.size == 1) {
        val single = suppliers.first()
        if (single.mapsUrl.startsWith("http", ignoreCase = true) || single.mapsUrl.startsWith("geo:", ignoreCase = true)) {
            single.mapsUrl.trim()
        } else {
            "https://www.google.com/maps/dir/?api=1&destination=${queries.first()}"
        }
    } else {
        val dest = queries.last()
        val waypoints = queries.dropLast(1).joinToString("|")
        "https://www.google.com/maps/dir/?api=1&destination=$dest&waypoints=$waypoints&travelmode=driving"
    }
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
