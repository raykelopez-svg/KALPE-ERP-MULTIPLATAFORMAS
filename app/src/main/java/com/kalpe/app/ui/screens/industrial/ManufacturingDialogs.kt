package com.kalpe.app.ui.screens.industrial

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.industrial.BomCostEngine
import com.kalpe.app.data.industrial.BomFormula
import com.kalpe.app.data.industrial.BomIngredient
import com.kalpe.app.data.industrial.InventoryBatch
import com.kalpe.app.data.industrial.ProductionCostEngine
import com.kalpe.app.data.industrial.ProductionOrder
import com.kalpe.app.data.industrial.QaDecision
import com.kalpe.app.data.industrial.QaParameterMeasurement
import com.kalpe.app.data.industrial.UomConverter
import com.kalpe.app.data.industrial.Warehouse
import com.kalpe.app.data.model.Product
import com.kalpe.app.ui.components.formatQty
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.ui.theme.kalpeColors

@Composable
internal fun BomFormulaDialog(
    existing: BomFormula?,
    products: List<Product>,
    productsById: Map<String, Product>,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        bomCode: String,
        version: Int,
        outputProduct: Product,
        outputQty: Double,
        outputUom: String,
        expectedYieldPercent: Double,
        estimatedLaborCostUsd: Double,
        estimatedOverheadCostUsd: Double,
        ingredients: List<BomIngredient>,
        processSteps: List<String>,
        safetyPpeNotes: String
    ) -> Unit
) {
    var bomCode by remember { mutableStateOf(existing?.bomCode ?: "BOM-001") }
    var versionText by remember { mutableStateOf((existing?.version ?: 1).toString()) }
    var outProduct by remember {
        mutableStateOf(
            products.firstOrNull { it.id == existing?.outputProductId } ?: products.firstOrNull()
        )
    }
    var outMenu by remember { mutableStateOf(false) }
    var outputQtyText by remember { mutableStateOf((existing?.outputQty ?: 100.0).toString()) }
    var outputUom by remember { mutableStateOf(existing?.outputUom ?: outProduct?.effectiveBaseUom() ?: "L") }
    var yieldText by remember { mutableStateOf((existing?.expectedYieldPercent ?: 98.0).toString()) }
    var laborText by remember { mutableStateOf((existing?.estimatedLaborCostUsd ?: 0.0).toString()) }
    var overheadText by remember { mutableStateOf((existing?.estimatedOverheadCostUsd ?: 0.0).toString()) }
    var stepsText by remember { mutableStateOf(existing?.processSteps?.joinToString("\n") ?: "") }
    var ppeNotes by remember { mutableStateOf(existing?.safetyPpeNotes ?: "") }
    var ingredients by remember {
        mutableStateOf(existing?.parsedIngredients()?.ifEmpty { null } ?: emptyList())
    }

    var addIngProd by remember { mutableStateOf(products.firstOrNull()) }
    var addIngMenu by remember { mutableStateOf(false) }
    var addIngQty by remember { mutableStateOf("10") }
    var addIngUom by remember { mutableStateOf(products.firstOrNull()?.effectiveBaseUom() ?: "KG") }
    var addIngScrap by remember { mutableStateOf("2") }

    val compatWarnings = remember(ingredients, productsById) {
        BomCostEngine.detectChemicalIncompatibilities(ingredients, productsById)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nueva Fórmula BOM" else "Editar Fórmula ${existing.bomCode}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bomCode,
                        onValueChange = { bomCode = it },
                        label = { Text("Código BOM") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                    OutlinedTextField(
                        value = versionText,
                        onValueChange = { versionText = it },
                        label = { Text("Versión") },
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }
                OutlinedButton(
                    onClick = { outMenu = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text(outProduct?.let { "Producto Salida: ${it.sku} - ${it.description}" } ?: "Elegir producto salida")
                }
                DropdownMenu(expanded = outMenu, onDismissRequest = { outMenu = false }) {
                    products.take(50).forEach { p ->
                        DropdownMenuItem(
                            text = { Text("${p.sku} - ${p.description}") },
                            onClick = {
                                outProduct = p
                                outputUom = p.effectiveBaseUom()
                                outMenu = false
                            }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(outputQtyText, { outputQtyText = it }, label = { Text("Rend. Batch") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(outputUom, { outputUom = it }, label = { Text("UOM") }, singleLine = true, modifier = Modifier.weight(0.7f))
                    OutlinedTextField(yieldText, { yieldText = it }, label = { Text("% Esperado") }, singleLine = true, modifier = Modifier.weight(0.9f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(laborText, { laborText = it }, label = { Text("MO Est. USD") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(overheadText, { overheadText = it }, label = { Text("CIF Est. USD") }, singleLine = true, modifier = Modifier.weight(1f))
                }

                if (compatWarnings.isNotEmpty()) {
                    Surface(
                        color = kalpeColors.dangerContainer,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, kalpeColors.danger.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            compatWarnings.forEach { w ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = kalpeColors.danger)
                                    Text(w, style = MaterialTheme.typography.labelSmall, color = kalpeColors.danger, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text("Ingredientes (${ingredients.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                ingredients.forEachIndexed { index, ing ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "${ing.productSku} · ${formatQty(ing.quantity)} ${ing.uom} (Base ${formatQty(ing.baseQuantity)})",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { ingredients = ingredients.filterIndexed { i, _ -> i != index } }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Eliminar ingrediente", tint = kalpeColors.danger)
                        }
                    }
                }

                OutlinedButton(
                    onClick = { addIngMenu = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text(addIngProd?.let { "Ingrediente: ${it.sku} - ${it.description}" } ?: "Elegir materia prima")
                }
                DropdownMenu(expanded = addIngMenu, onDismissRequest = { addIngMenu = false }) {
                    products.take(50).forEach { p ->
                        DropdownMenuItem(
                            text = { Text("${p.sku} - ${p.description}") },
                            onClick = {
                                addIngProd = p
                                addIngUom = p.effectiveBaseUom()
                                addIngMenu = false
                            }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(addIngQty, { addIngQty = it }, label = { Text("Cant.") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(addIngUom, { addIngUom = it }, label = { Text("UOM") }, singleLine = true, modifier = Modifier.weight(0.8f))
                    OutlinedTextField(addIngScrap, { addIngScrap = it }, label = { Text("%Merma") }, singleLine = true, modifier = Modifier.weight(0.8f))
                }
                OutlinedButton(
                    onClick = {
                        val p = addIngProd ?: return@OutlinedButton
                        val qty = addIngQty.replace(',', '.').toDoubleOrNull() ?: 0.0
                        if (qty <= 0.0) return@OutlinedButton
                        val baseQ = UomConverter.toBaseQty(qty, addIngUom, p)
                        val scrap = addIngScrap.replace(',', '.').toDoubleOrNull() ?: 0.0
                        ingredients = ingredients + BomIngredient(
                            productId = p.id,
                            productSku = p.sku,
                            productName = p.description,
                            quantity = qty,
                            uom = addIngUom.trim().uppercase(),
                            baseQuantity = baseQ,
                            scrapAllowancePercent = scrap
                        )
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Agregar Ingrediente")
                }

                OutlinedTextField(stepsText, { stepsText = it }, label = { Text("Pasos de proceso (uno por línea)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(ppeNotes, { ppeNotes = it }, label = { Text("EPP y seguridad química obligatoria") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            val outP = outProduct
            val oQty = outputQtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
            Button(
                onClick = {
                    val p = outP ?: return@Button
                    onSave(
                        existing?.id,
                        bomCode,
                        versionText.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                        p,
                        oQty,
                        outputUom,
                        yieldText.replace(',', '.').toDoubleOrNull() ?: 98.0,
                        laborText.replace(',', '.').toDoubleOrNull() ?: 0.0,
                        overheadText.replace(',', '.').toDoubleOrNull() ?: 0.0,
                        ingredients,
                        stepsText.lines().map { it.trim() }.filter { it.isNotEmpty() },
                        ppeNotes
                    )
                },
                enabled = outP != null && bomCode.isNotBlank() && oQty > 0.0 && ingredients.isNotEmpty(),
                modifier = Modifier.heightIn(min = 48.dp).testTag("save_bom_confirm")
            ) { Text("Guardar Fórmula") }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancelar") } }
    )
}

@Composable
internal fun CreateProductionOrderDialog(
    boms: List<BomFormula>,
    warehouses: List<Warehouse>,
    defaultActor: String,
    onDismiss: () -> Unit,
    onCreate: (
        bom: BomFormula,
        sourceWhId: String,
        targetWhId: String,
        plannedQty: Double,
        batchCode: String,
        expirationDate: String,
        operatorName: String,
        notes: String
    ) -> Unit
) {
    var selectedBom by remember { mutableStateOf(boms.first()) }
    var bomMenu by remember { mutableStateOf(false) }
    var sourceWh by remember { mutableStateOf(warehouses.firstOrNull()) }
    var sourceMenu by remember { mutableStateOf(false) }
    var targetWh by remember { mutableStateOf(warehouses.lastOrNull() ?: warehouses.firstOrNull()) }
    var targetMenu by remember { mutableStateOf(false) }
    var plannedQtyText by remember { mutableStateOf(selectedBom.outputQty.toString()) }
    var batchCode by remember { mutableStateOf("PT-${System.currentTimeMillis().toString().takeLast(5)}") }
    var expirationDate by remember { mutableStateOf("") }
    var operatorName by remember { mutableStateOf(defaultActor) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Planificar Orden de Producción (OP)") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { bomMenu = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("BOM: ${selectedBom.bomCode} v${selectedBom.version} → ${selectedBom.outputName}")
                }
                DropdownMenu(expanded = bomMenu, onDismissRequest = { bomMenu = false }) {
                    boms.forEach { b ->
                        DropdownMenuItem(
                            text = { Text("${b.bomCode} v${b.version} - ${b.outputName} (${formatQty(b.outputQty)} ${b.outputUom})") },
                            onClick = {
                                selectedBom = b
                                plannedQtyText = b.outputQty.toString()
                                bomMenu = false
                            }
                        )
                    }
                }
                OutlinedButton(onClick = { sourceMenu = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Almacén MP Origen: ${sourceWh?.name ?: "Seleccionar"}")
                }
                DropdownMenu(expanded = sourceMenu, onDismissRequest = { sourceMenu = false }) {
                    warehouses.forEach { w ->
                        DropdownMenuItem(text = { Text("${w.code} - ${w.name}") }, onClick = { sourceWh = w; sourceMenu = false })
                    }
                }
                OutlinedButton(onClick = { targetMenu = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Almacén PT Destino: ${targetWh?.name ?: "Seleccionar"}")
                }
                DropdownMenu(expanded = targetMenu, onDismissRequest = { targetMenu = false }) {
                    warehouses.forEach { w ->
                        DropdownMenuItem(text = { Text("${w.code} - ${w.name}") }, onClick = { targetWh = w; targetMenu = false })
                    }
                }
                OutlinedTextField(plannedQtyText, { plannedQtyText = it }, label = { Text("Cantidad Planificada (${selectedBom.outputUom})") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(batchCode, { batchCode = it }, label = { Text("Lote Producto Terminado") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(expirationDate, { expirationDate = it }, label = { Text("Vencimiento Estimado (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(operatorName, { operatorName = it }, label = { Text("Operador Asignado") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text("Notas / Turno") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            val qty = plannedQtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
            Button(
                onClick = {
                    val sW = sourceWh ?: return@Button
                    val tW = targetWh ?: return@Button
                    onCreate(selectedBom, sW.id, tW.id, qty, batchCode, expirationDate, operatorName, notes)
                },
                enabled = sourceWh != null && targetWh != null && qty > 0.0 && batchCode.isNotBlank(),
                modifier = Modifier.heightIn(min = 48.dp).testTag("create_op_confirm")
            ) { Text("Planificar OP") }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancelar") } }
    )
}

@Composable
internal fun CompleteProductionOrderDialog(
    order: ProductionOrder,
    bom: BomFormula,
    targetWarehouseName: String,
    onDismiss: () -> Unit,
    onComplete: (
        actualProducedQty: Double,
        scrapQty: Double,
        laborCostUsd: Double,
        overheadCostUsd: Double,
        deviationReason: String,
        sendToQuarantineQa: Boolean,
        targetWarehouseName: String,
        expirationDate: String
    ) -> Unit
) {
    var actualText by remember { mutableStateOf(order.plannedQty.toString()) }
    var scrapText by remember { mutableStateOf("0") }
    var laborText by remember { mutableStateOf(order.laborCostUsd.toString()) }
    var overheadText by remember { mutableStateOf(order.overheadCostUsd.toString()) }
    var deviationReason by remember { mutableStateOf("") }
    var sendToQa by remember { mutableStateOf(true) }
    var expirationDate by remember { mutableStateOf(order.expirationDate) }

    val actualVal = actualText.replace(',', '.').toDoubleOrNull() ?: 0.0
    val laborVal = laborText.replace(',', '.').toDoubleOrNull() ?: 0.0
    val overheadVal = overheadText.replace(',', '.').toDoubleOrNull() ?: 0.0
    val needsDeviation = ProductionCostEngine.requiresScrapDeviationReason(
        plannedQty = order.plannedQty,
        actualProducedQty = actualVal,
        expectedYieldPercent = bom.expectedYieldPercent
    )
    val unitCost = ProductionCostEngine.calculateActualUnitCost(
        materialsCostUsd = order.totalMaterialCostUsd,
        laborCostUsd = laborVal,
        overheadCostUsd = overheadVal,
        actualYieldQty = actualVal
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cerrar ${order.orderCode} y Costeo") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Costo MP consumido (FEFO): ${formatUsd(order.totalMaterialCostUsd)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = kalpeColors.navy,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(actualText, { actualText = it }, label = { Text("Cantidad Real Producida") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(scrapText, { scrapText = it }, label = { Text("Merma / Desperdicio") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(laborText, { laborText = it }, label = { Text("MO Real USD") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(overheadText, { overheadText = it }, label = { Text("CIF Real USD") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Text("Costo Unitario Real Resultante: ${formatUsd(unitCost)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = kalpeColors.success)
                if (needsDeviation) {
                    OutlinedTextField(
                        value = deviationReason,
                        onValueChange = { deviationReason = it },
                        label = { Text("Motivo de Desviación / Merma (Obligatorio)*") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(expirationDate, { expirationDate = it }, label = { Text("Vencimiento Lote PT (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Enviar lote a Cuarentena QA antes de vender", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(checked = sendToQa, onCheckedChange = { sendToQa = it })
                }
            }
        },
        confirmButton = {
            val valid = actualVal > 0.0 && (!needsDeviation || deviationReason.isNotBlank())
            Button(
                onClick = {
                    onComplete(
                        actualVal,
                        scrapText.replace(',', '.').toDoubleOrNull() ?: 0.0,
                        laborVal,
                        overheadVal,
                        deviationReason,
                        sendToQa,
                        targetWarehouseName,
                        expirationDate
                    )
                },
                enabled = valid,
                modifier = Modifier.heightIn(min = 48.dp).testTag("complete_op_confirm")
            ) { Text("Cerrar OP") }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QaInspectionDialog(
    batch: InventoryBatch,
    linkedOrder: ProductionOrder?,
    onDismiss: () -> Unit,
    onSubmit: (
        inspectionCode: String,
        parameters: List<QaParameterMeasurement>,
        decision: QaDecision,
        coaUri: Uri?,
        notes: String
    ) -> Unit
) {
    var inspectionCode by remember { mutableStateOf("QA-${System.currentTimeMillis().toString().takeLast(5)}") }
    var paramName by remember { mutableStateOf("pH / Viscosidad / Pureza") }
    var expectedSpec by remember { mutableStateOf("6.5 - 7.5 / Conforme") }
    var measuredVal by remember { mutableStateOf("7.0 / Conforme") }
    var paramPassed by remember { mutableStateOf(true) }
    var decision by remember { mutableStateOf(QaDecision.APROBADO) }
    var coaUri by remember { mutableStateOf<Uri?>(null) }
    var notes by remember { mutableStateOf("") }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) coaUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Inspección QA · Lote ${batch.batchCode}") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${batch.productSku} — ${batch.productName}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                if (linkedOrder != null) {
                    Text("Orden origen: ${linkedOrder.orderCode}", style = MaterialTheme.typography.bodySmall, color = kalpeColors.slate)
                }
                OutlinedTextField(inspectionCode, { inspectionCode = it }, label = { Text("Código Inspección QA") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(paramName, { paramName = it }, label = { Text("Parámetro Evaluado") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(expectedSpec, { expectedSpec = it }, label = { Text("Especificación") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(measuredVal, { measuredVal = it }, label = { Text("Valor Medido") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Parámetro dentro de especificación", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = paramPassed, onCheckedChange = { paramPassed = it })
                }
                Text("Dictamen Final QA", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    QaDecision.entries.forEach { d ->
                        FilterChip(
                            selected = decision == d,
                            onClick = { decision = d },
                            label = { Text(d.name) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                OutlinedButton(
                    onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (coaUri == null) "Adjuntar Certificado COA (PDF)" else "COA PDF Seleccionado ✓")
                }
                OutlinedTextField(notes, { notes = it }, label = { Text("Observaciones de Laboratorio") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        inspectionCode,
                        listOf(
                            QaParameterMeasurement(
                                parameterName = paramName.ifBlank { "Inspección General" },
                                expectedSpec = expectedSpec.ifBlank { "Conforme" },
                                measuredValue = measuredVal.ifBlank { "Conforme" },
                                passed = paramPassed
                            )
                        ),
                        decision,
                        coaUri,
                        notes
                    )
                },
                enabled = inspectionCode.isNotBlank(),
                modifier = Modifier.heightIn(min = 48.dp).testTag("qa_submit_confirm")
            ) { Text("Registrar Dictamen") }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancelar") } }
    )
}
