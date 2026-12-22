package com.kalpe.app.ui.screens

import com.kalpe.app.ui.theme.kalpeColors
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AssignmentReturn
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.EppBatchLineInput
import com.kalpe.app.data.model.EppCatalogData
import com.kalpe.app.data.model.EppRecord
import com.kalpe.app.data.model.EppRecordType
import com.kalpe.app.data.model.EppRenewalStatus
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.Worker
import com.kalpe.app.data.model.WorkerActiveEquipment
import com.kalpe.app.data.model.WorkerStatus
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatQty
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
import java.util.Locale

private val INTERNAL_CODES = listOf("NUEVO", "USADO")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkerFormDialog(
    existing: Worker?,
    defaultCompanyName: String,
    catalogs: EppCatalogData,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        companyName: String,
        cedula: String,
        fullName: String,
        role: String,
        workCenter: String,
        status: WorkerStatus,
        hireDate: String,
        exitDate: String,
        shirtSize: String,
        pantsSize: String,
        bootSize: String,
        workStartTime: String,
        workEndTime: String,
        workDaysPattern: String,
        isInterdiario: Boolean
    ) -> Unit
) {
    var cedula by remember { mutableStateOf(existing?.cedula ?: "V-") }
    var fullName by remember { mutableStateOf(existing?.fullName ?: "") }
    var role by remember { mutableStateOf(existing?.role ?: "OPERARIO DE MANTENIMIENTO") }
    var workCenter by remember { mutableStateOf(existing?.workCenter ?: "") }
    var showWcMenu by remember { mutableStateOf(false) }
    var companyName by remember { mutableStateOf(existing?.companyName?.ifBlank { defaultCompanyName } ?: defaultCompanyName) }
    var status by remember { mutableStateOf(existing?.statusEnum() ?: WorkerStatus.ACTIVO) }
    var hireDate by remember { mutableStateOf(existing?.hireDate ?: "2026-12-15") }
    var exitDate by remember { mutableStateOf(existing?.exitDate ?: "") }
    var shirtSize by remember { mutableStateOf(existing?.shirtSize ?: "M") }
    var pantsSize by remember { mutableStateOf(existing?.pantsSize ?: "32") }
    var bootSize by remember { mutableStateOf(existing?.bootSize ?: "40") }
    var workStartTime by remember { mutableStateOf(existing?.workStartTime?.ifBlank { "07:00" } ?: "07:00") }
    var workEndTime by remember { mutableStateOf(existing?.workEndTime?.ifBlank { "16:00" } ?: "16:00") }
    var workDaysPattern by remember { mutableStateOf(existing?.workDaysPattern?.ifBlank { "Lun-Vie" } ?: "Lun-Vie") }
    var isInterdiario by remember { mutableStateOf(existing?.isInterdiario ?: false) }

    val matchingWorkCenters = remember(workCenter, catalogs.workCenters) {
        catalogs.workCenters
            .filter { SearchUtils.matchesNormalized(workCenter, it.name, it.frequency) }
            .take(12)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nuevo Trabajador" else "Editar Trabajador") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = cedula,
                    onValueChange = { cedula = it },
                    label = { Text("Cédula (ej. V-18456789)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("worker_cedula_input")
                )
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Nombre Completo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("worker_name_input")
                )
                OutlinedTextField(
                    value = role,
                    onValueChange = { role = it },
                    label = { Text("Cargo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = workCenter,
                    onValueChange = { workCenter = it },
                    label = { Text("Centro de Trabajo / Sede") },
                    trailingIcon = {
                        if (catalogs.workCenters.isNotEmpty()) {
                            IconButton(onClick = { showWcMenu = true }) {
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Elegir centro")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                DropdownMenu(expanded = showWcMenu, onDismissRequest = { showWcMenu = false }) {
                    matchingWorkCenters.forEach { wc ->
                        DropdownMenuItem(
                            text = { Text("${wc.name} (${wc.frequency})") },
                            onClick = {
                                workCenter = wc.name
                                showWcMenu = false
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = companyName,
                    onValueChange = { companyName = it },
                    label = { Text("Empresa") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WorkerStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = shirtSize,
                        onValueChange = { shirtSize = it },
                        label = { Text("Camisa") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = pantsSize,
                        onValueChange = { pantsSize = it },
                        label = { Text("Pantalón") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = bootSize,
                        onValueChange = { bootSize = it },
                        label = { Text("Botas") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = hireDate,
                        onValueChange = { hireDate = it },
                        label = { Text("Ingreso") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    if (status == WorkerStatus.RETIRADO) {
                        OutlinedTextField(
                            value = exitDate,
                            onValueChange = { exitDate = it },
                            label = { Text("Retiro") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                HorizontalDivider()
                Text("Horario Laboral y Modalidad:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = workStartTime == "07:00" && workEndTime == "16:00",
                        onClick = { workStartTime = "07:00"; workEndTime = "16:00" },
                        label = { Text("7am - 4pm") }
                    )
                    FilterChip(
                        selected = workStartTime == "08:00" && workEndTime == "17:00",
                        onClick = { workStartTime = "08:00"; workEndTime = "17:00" },
                        label = { Text("8am - 5pm") }
                    )
                    FilterChip(
                        selected = !isInterdiario && workDaysPattern == "Lun-Vie",
                        onClick = { isInterdiario = false; workDaysPattern = "Lun-Vie" },
                        label = { Text("Lun-Vie") }
                    )
                    FilterChip(
                        selected = isInterdiario,
                        onClick = {
                            isInterdiario = !isInterdiario
                            workDaysPattern = if (isInterdiario) "Interdiario" else "Lun-Vie"
                        },
                        label = { Text("Interdiario") }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = workStartTime,
                        onValueChange = { workStartTime = it },
                        label = { Text("Hora Inicio") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = workEndTime,
                        onValueChange = { workEndTime = it },
                        label = { Text("Hora Salida") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = workDaysPattern,
                    onValueChange = { workDaysPattern = it },
                    label = { Text("Días laborales (ej. Lun-Vie, Interdiario)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        existing?.id, companyName, cedula, fullName, role, workCenter,
                        status, hireDate, exitDate, shirtSize, pantsSize, bootSize,
                        workStartTime.trim().ifBlank { "07:00" },
                        workEndTime.trim().ifBlank { "16:00" },
                        workDaysPattern.trim().ifBlank { if (isInterdiario) "Interdiario" else "Lun-Vie" },
                        isInterdiario
                    )
                },
                enabled = cedula.trim().length >= 4 && fullName.trim().length >= 2,
                modifier = Modifier.testTag("save_worker_button")
            ) {
                Text("Guardar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

/**
 * Official Multi-Item EPP / Uniforms Delivery Note (02_NOTA_ENTREGA) & Return Registration (04_REGISTRO_RETORNOS).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EppBatchNoteDialog(
    initialType: EppRecordType,
    initialWorker: Worker?,
    initialReturnItem: WorkerActiveEquipment? = null,
    workers: List<Worker>,
    companyRecords: List<EppRecord>,
    catalogProducts: List<Product>,
    catalogs: EppCatalogData,
    suggestedControlNumber: Int,
    onDismiss: () -> Unit,
    onConfirm: (
        recordType: EppRecordType,
        worker: Worker,
        lines: List<EppBatchLineInput>,
        notes: String,
        controlNumber: String
    ) -> Unit
) {
    var recordType by remember { mutableStateOf(initialType) }
    var selectedWorker by remember {
        mutableStateOf(initialWorker ?: workers.firstOrNull { it.isActive() } ?: workers.firstOrNull())
    }
    var workerSearch by remember { mutableStateOf("") }
    var showWorkerPicker by remember { mutableStateOf(false) }

    var controlNumberText by remember { mutableStateOf(suggestedControlNumber.toString()) }
    var notes by remember { mutableStateOf("") }

    // Real EPP & Uniformes inventory (strictly filtered — ZERO hardcoded/invented defaults for deliveries)
    val realEppInventory = remember(catalogProducts) {
        catalogProducts.filter { prod ->
            val cat = com.kalpe.app.data.exporter.InventoryExcelExporter.classifyStockCategory(prod)
            cat == com.kalpe.app.data.exporter.StockUnifiedCategory.EPP ||
                cat == com.kalpe.app.data.exporter.StockUnifiedCategory.UNIFORMES_UN24 ||
                cat == com.kalpe.app.data.exporter.StockUnifiedCategory.UNIFORMES_UM24
        }.sortedByDescending { it.currentStock }
    }
    val initialDeliverableProduct = remember(realEppInventory, initialType) {
        if (initialType == EppRecordType.ENTREGA) realEppInventory.firstOrNull { it.currentStock > 0.0 } else null
    }

    // Draft line editor fields
    var showRealInventoryPicker by remember { mutableStateOf(false) }
    var linkedProduct by remember { mutableStateOf<Product?>(initialDeliverableProduct) }
    var itemCode by remember {
        mutableStateOf(
            initialReturnItem?.itemCode?.ifBlank { "NUEVO" }
                ?: initialDeliverableProduct?.sku
                ?: "NUEVO"
        )
    }
    var itemDescription by remember {
        mutableStateOf(
            initialReturnItem?.itemDescription
                ?: initialDeliverableProduct?.description
                ?: ""
        )
    }
    var size by remember {
        mutableStateOf(
            initialReturnItem?.size
                ?: selectedWorker?.shirtSize?.ifBlank { "M" }
                ?: "M"
        )
    }
    var qtyText by remember {
        mutableStateOf(initialReturnItem?.let { formatQty(it.netQuantity) } ?: "1")
    }
    var reason by remember {
        mutableStateOf(
            if (initialType == EppRecordType.ENTREGA) {
                catalogs.deliveryReasons.firstOrNull { it.contains("Semestral", ignoreCase = true) }
                    ?: catalogs.deliveryReasons.firstOrNull().orEmpty()
            } else {
                catalogs.returnReasons.firstOrNull().orEmpty()
            }
        )
    }
    var refControl by remember { mutableStateOf(initialReturnItem?.controlNumber.orEmpty()) }

    val draftLines = remember {
        mutableStateListOf<EppBatchLineInput>().apply {
            if (initialReturnItem != null && initialType == EppRecordType.RETORNO) {
                val matchedProd = realEppInventory.firstOrNull { prod ->
                    (initialReturnItem.itemCode.isNotBlank() && prod.sku.equals(initialReturnItem.itemCode, ignoreCase = true)) ||
                        prod.description.equals(initialReturnItem.itemDescription, ignoreCase = true)
                }
                add(
                    EppBatchLineInput(
                        linkedProduct = matchedProd,
                        itemCode = initialReturnItem.itemCode.ifBlank { "USADO" },
                        itemDescription = initialReturnItem.itemDescription,
                        size = initialReturnItem.size.ifBlank { "U" },
                        quantity = initialReturnItem.netQuantity,
                        reason = catalogs.returnReasons.firstOrNull() ?: "Sustitución por Desgaste/Deterioro",
                        referenceControlNumber = initialReturnItem.controlNumber
                    )
                )
            }
        }
    }

    val activeEquipmentForWorker = remember(selectedWorker, companyRecords, catalogs) {
        val w = selectedWorker ?: return@remember emptyList()
        val wRecs = EppAnalyticsHelper.workerRecords(w, companyRecords)
        EppAnalyticsHelper.computeWorkerActiveEquipment(w, wRecs, catalogs)
    }

    fun matchEppInventoryProduct(code: String, desc: String): Product? =
        realEppInventory.firstOrNull { prod ->
            (code.isNotBlank() && prod.sku.equals(code, ignoreCase = true)) ||
                prod.description.equals(desc, ignoreCase = true)
        }

    fun maxHeldQtyForLine(line: EppBatchLineInput): Double {
        return activeEquipmentForWorker.firstOrNull { act ->
            act.controlNumber == line.referenceControlNumber &&
                act.itemDescription.equals(line.itemDescription, ignoreCase = true) &&
                act.size.equals(line.size, ignoreCase = true)
        }?.netQuantity ?: activeEquipmentForWorker.filter { act ->
            act.itemDescription.equals(line.itemDescription, ignoreCase = true) &&
                act.size.equals(line.size, ignoreCase = true)
        }.sumOf { it.netQuantity }
    }

    val filteredWorkers = remember(workerSearch, workers) {
        workers.filter { w ->
            SearchUtils.matchesNormalized(workerSearch, w.fullName, w.cedula, w.workCenter, w.role)
        }.take(25)
    }

    val reasonsList = if (recordType == EppRecordType.ENTREGA) catalogs.deliveryReasons else catalogs.returnReasons
    val quickSizes = remember(catalogs.sizes) {
        catalogs.sizes.ifEmpty { listOf("S", "M", "L", "XL", "XXL", "32", "34", "38", "40", "42", "U") }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (recordType == EppRecordType.ENTREGA) {
                    "Nota de Entrega EPP (N° $controlNumberText)"
                } else {
                    "Registro de Retorno EPP"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Mode Selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EppRecordType.entries.forEach { t ->
                        FilterChip(
                            selected = recordType == t,
                            onClick = {
                                if (recordType != t) {
                                    recordType = t
                                    draftLines.clear()
                                    linkedProduct = null
                                    itemDescription = ""
                                    itemCode = if (t == EppRecordType.RETORNO) "USADO" else "NUEVO"
                                    qtyText = "1"
                                    reason = if (t == EppRecordType.ENTREGA) {
                                        catalogs.deliveryReasons.firstOrNull { it.contains("Semestral", ignoreCase = true) }
                                            ?: catalogs.deliveryReasons.firstOrNull().orEmpty()
                                    } else {
                                        catalogs.returnReasons.firstOrNull().orEmpty()
                                    }
                                }
                            },
                            label = { Text(if (t == EppRecordType.ENTREGA) "Nueva Entrega" else "Retorno") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Control Number + Worker Selector
                if (recordType == EppRecordType.ENTREGA) {
                    OutlinedTextField(
                        value = controlNumberText,
                        onValueChange = { controlNumberText = it },
                        label = { Text("N° Control de Nota") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("epp_control_number_input")
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Trabajador:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        OutlinedButton(
                            onClick = { showWorkerPicker = !showWorkerPicker },
                            modifier = Modifier.fillMaxWidth().testTag("epp_worker_picker_button")
                        ) {
                            Text(
                                text = selectedWorker?.let { "${it.fullName.ifBlank { it.cedula }} (${it.cedula})" } ?: "Seleccionar Trabajador",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        if (selectedWorker != null) {
                            Text(
                                text = "${selectedWorker!!.role} • ${selectedWorker!!.workCenter}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (showWorkerPicker) {
                            OutlinedTextField(
                                value = workerSearch,
                                onValueChange = { workerSearch = it },
                                placeholder = { Text("Buscar por cédula, nombre o centro...") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 170.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                filteredWorkers.forEach { w ->
                                    Surface(
                                        onClick = {
                                            if (selectedWorker?.id != w.id && recordType == EppRecordType.RETORNO) {
                                                draftLines.clear()
                                            }
                                            selectedWorker = w
                                            showWorkerPicker = false
                                            workerSearch = ""
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (w.id == selectedWorker?.id) NavyContainer else MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Text("${w.fullName.ifBlank { w.cedula }} (${w.cedula})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${w.workCenter} • ${w.statusEnum().label}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // STRICT RETURN MODE: ONLY items previously delivered to the selected worker!
                if (recordType == EppRecordType.RETORNO) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Equipos entregados al trabajador (toca para retornar):",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = kalpeColors.navy,
                            modifier = Modifier.weight(1f)
                        )
                        if (activeEquipmentForWorker.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    draftLines.clear()
                                    activeEquipmentForWorker.forEach { act ->
                                        draftLines.add(
                                            EppBatchLineInput(
                                                linkedProduct = matchEppInventoryProduct(act.itemCode, act.itemDescription),
                                                itemCode = act.itemCode.ifBlank { "USADO" },
                                                itemDescription = act.itemDescription,
                                                size = act.size.ifBlank { "U" },
                                                quantity = act.netQuantity,
                                                reason = reason.ifBlank { catalogs.returnReasons.firstOrNull() ?: "Sustitución por Desgaste/Deterioro" },
                                                referenceControlNumber = act.controlNumber
                                            )
                                        )
                                    }
                                }
                            ) {
                                Text("Todo (${activeEquipmentForWorker.size})", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (activeEquipmentForWorker.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = kalpeColors.dangerContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Este trabajador no tiene artículos EPP entregados pendientes de retorno. Solo puedes retornar artículos entregados previamente (los ajustes manuales de inventario se realizan en Catálogos / Kardex).",
                                style = MaterialTheme.typography.bodySmall,
                                color = kalpeColors.danger,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            activeEquipmentForWorker.forEach { act ->
                                val existingIdx = draftLines.indexOfFirst {
                                    it.referenceControlNumber == act.controlNumber &&
                                        it.itemDescription.equals(act.itemDescription, ignoreCase = true) &&
                                        it.size.equals(act.size, ignoreCase = true)
                                }
                                val alreadyAdded = existingIdx >= 0
                                Surface(
                                    onClick = {
                                        if (alreadyAdded) {
                                            draftLines.removeAt(existingIdx)
                                        } else {
                                            draftLines.add(
                                                EppBatchLineInput(
                                                    linkedProduct = matchEppInventoryProduct(act.itemCode, act.itemDescription),
                                                    itemCode = act.itemCode.ifBlank { "USADO" },
                                                    itemDescription = act.itemDescription,
                                                    size = act.size.ifBlank { "U" },
                                                    quantity = act.netQuantity,
                                                    reason = reason.ifBlank { catalogs.returnReasons.firstOrNull() ?: "Sustitución por Desgaste/Deterioro" },
                                                    referenceControlNumber = act.controlNumber
                                                )
                                            )
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (alreadyAdded) EmeraldContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, if (alreadyAdded) EmeraldSuccess else MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(act.itemDescription, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("Control ${act.controlNumber} • ${act.itemCode} • Talla ${act.size} • Pendiente: ${formatQty(act.netQuantity)} (${act.daysElapsed}d)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        StatusPill(
                                            label = if (alreadyAdded) "✓ En retorno" else "+ x${formatQty(act.netQuantity)}",
                                            containerColor = if (alreadyAdded) kalpeColors.successContainer else kalpeColors.warningContainer,
                                            contentColor = if (alreadyAdded) kalpeColors.success else kalpeColors.warning
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Current lines added to this note
                if (draftLines.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        if (recordType == EppRecordType.RETORNO) "Artículos a retornar (${draftLines.size}):" else "Ítems en esta nota (${draftLines.size}):",
                        style = MaterialTheme.typography.titleSmall,
                        color = kalpeColors.navy
                    )
                    draftLines.forEachIndexed { idx, line ->
                        val maxAllowed = if (recordType == EppRecordType.RETORNO) maxHeldQtyForLine(line) else Double.MAX_VALUE
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = kalpeColors.slateContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${idx + 1}. ${line.itemDescription}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val refTag = if (line.referenceControlNumber.isNotBlank()) " • Control ${line.referenceControlNumber}" else ""
                                        Text(
                                            text = "${line.itemCode} • Talla ${line.size} • Cant. ${formatQty(line.quantity)}${if (recordType == EppRecordType.RETORNO) " (Máx: ${formatQty(maxAllowed)})" else ""}$refTag",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (recordType == EppRecordType.RETORNO) {
                                        var lineQtyTxt by remember(idx, line.referenceControlNumber, line.itemDescription, line.size) {
                                            mutableStateOf(formatQty(line.quantity))
                                        }
                                        OutlinedTextField(
                                            value = lineQtyTxt,
                                            onValueChange = { txt ->
                                                lineQtyTxt = txt
                                                val parsed = txt.replace(',', '.').toDoubleOrNull()
                                                if (parsed != null && parsed > 0.0) {
                                                    val capped = parsed.coerceAtMost(maxAllowed)
                                                    draftLines[idx] = line.copy(quantity = capped)
                                                }
                                            },
                                            label = { Text("Cant.") },
                                            singleLine = true,
                                            modifier = Modifier.width(76.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { draftLines.removeAt(idx) }
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Quitar ítem", tint = kalpeColors.danger, modifier = Modifier.size(18.dp))
                                    }
                                }
                                if (recordType == EppRecordType.RETORNO) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("Condición reingreso:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        INTERNAL_CODES.forEach { condCode ->
                                            FilterChip(
                                                selected = line.itemCode.equals(condCode, ignoreCase = true) ||
                                                    (condCode == "USADO" && !line.itemCode.equals("NUEVO", ignoreCase = true) && !line.itemCode.contains("UN24", ignoreCase = true)) ||
                                                    (condCode == "NUEVO" && (line.itemCode.equals("NUEVO", ignoreCase = true) || line.itemCode.contains("UN24", ignoreCase = true))),
                                                onClick = { draftLines[idx] = line.copy(itemCode = condCode) },
                                                label = { Text(condCode, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (recordType == EppRecordType.ENTREGA) {
                    // Add Item Editor Card (STRICTLY ENTREGA ONLY — returns cannot select arbitrary inventory)
                    HorizontalDivider()
                    Text(
                        text = if (draftLines.isEmpty()) "Agregar Equipo / Prenda:" else "Agregar Otro Ítem a la Misma Nota:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )

                    // Strict real-inventory selector ("Para dar, tengo que tener")
                    val alreadyReservedForSelected = remember(draftLines.toList(), linkedProduct) {
                        val pid = linkedProduct?.id ?: return@remember 0.0
                        draftLines.filter { it.linkedProduct?.id == pid }.sumOf { it.quantity }
                    }
                    val remainingStock = ((linkedProduct?.currentStock ?: 0.0) - alreadyReservedForSelected).coerceAtLeast(0.0)
                    val requestedQtyNow = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
                    val hasStockError = linkedProduct == null || requestedQtyNow > remainingStock + 0.0001

                    if (realEppInventory.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = kalpeColors.dangerContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Sin inventario real de EPP y Uniformes. Carga primero tus existencias en Catálogos → Inventario General antes de emitir entregas.",
                                style = MaterialTheme.typography.bodySmall,
                                color = kalpeColors.danger,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = { showRealInventoryPicker = true },
                            modifier = Modifier.fillMaxWidth().testTag("epp_real_inventory_picker_btn")
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = linkedProduct?.let { "${it.sku} • ${it.description} (Disp: ${formatQty(remainingStock)})" }
                                    ?: "Seleccionar EPP / Uniforme del Inventario Real...",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        if (linkedProduct != null && requestedQtyNow > remainingStock + 0.0001) {
                            Text(
                                text = "Stock insuficiente: disponible ${formatQty(remainingStock)} vs requerido ${formatQty(requestedQtyNow)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = kalpeColors.danger
                            )
                        }
                    }

                    // Condition / Code chips (Nuevo / Usado) + Quantity
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Condición:", style = MaterialTheme.typography.labelMedium)
                        INTERNAL_CODES.forEach { code ->
                            val legacyCode = if (code == "NUEVO") "UN24" else "UM24"
                            FilterChip(
                                selected = itemCode.equals(code, ignoreCase = true) ||
                                    itemCode.startsWith(code, ignoreCase = true) ||
                                    itemCode.contains(legacyCode, ignoreCase = true),
                                onClick = {},
                                enabled = itemCode.startsWith(code, ignoreCase = true) ||
                                    itemCode.contains(legacyCode, ignoreCase = true),
                                label = { Text(code, fontWeight = FontWeight.Bold) },
                                modifier = Modifier.testTag("epp_code_${code.lowercase()}")
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it },
                            label = { Text("Cantidad") },
                            isError = hasStockError && linkedProduct != null,
                            singleLine = true,
                            modifier = Modifier.width(84.dp)
                        )
                    }

                    // Size chips + manual input
                    Text("Talla:", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        quickSizes.take(16).forEach { sz ->
                            FilterChip(
                                selected = size.equals(sz, ignoreCase = true),
                                onClick = { size = sz },
                                label = { Text(sz) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = size,
                        onValueChange = { size = it },
                        label = { Text("Talla exacta (ej. 28..46, S..XXXL, U, S/N)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Official Reasons
                Text(
                    if (recordType == EppRecordType.ENTREGA) "Motivo de Entrega:" else "Motivo de Retorno *:",
                    style = MaterialTheme.typography.labelMedium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    reasonsList.forEach { r ->
                        FilterChip(
                            selected = reason == r,
                            onClick = {
                                reason = r
                                if (recordType == EppRecordType.RETORNO) {
                                    for (i in draftLines.indices) {
                                        draftLines[i] = draftLines[i].copy(reason = r)
                                    }
                                }
                            },
                            label = { Text(r, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }

                if (recordType == EppRecordType.ENTREGA) {
                    val alreadyReserved = linkedProduct?.id?.let { pid -> draftLines.filter { it.linkedProduct?.id == pid }.sumOf { it.quantity } } ?: 0.0
                    val remStock = ((linkedProduct?.currentStock ?: 0.0) - alreadyReserved).coerceAtLeast(0.0)
                    val currentLineQty = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
                    val lineAllowed = itemDescription.trim().length >= 2 &&
                        currentLineQty > 0.0 &&
                        reason.isNotBlank() &&
                        linkedProduct != null &&
                        currentLineQty <= remStock + 0.0001

                    FilledTonalButton(
                        onClick = {
                            draftLines.add(
                                EppBatchLineInput(
                                    linkedProduct = linkedProduct,
                                    itemCode = itemCode.trim().ifBlank { "NUEVO" },
                                    itemDescription = itemDescription.trim(),
                                    size = size.trim().ifBlank { "U" },
                                    quantity = currentLineQty,
                                    reason = reason.trim().ifBlank { reasonsList.firstOrNull().orEmpty() },
                                    referenceControlNumber = ""
                                )
                            )
                            qtyText = "1"
                        },
                        enabled = lineAllowed,
                        modifier = Modifier.fillMaxWidth().testTag("add_epp_line_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Agregar Ítem a la Nota (${draftLines.size} agregados)")
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones de la nota (opcional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                if (recordType == EppRecordType.ENTREGA) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = kalpeColors.navyContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Gavel, contentDescription = null, tint = kalpeColors.navy, modifier = Modifier.size(18.dp))
                            Text(
                                text = "El PDF oficial incluirá automáticamente la Declaración Jurada LOPCYMAT (Art. 53 num. 4 y Art. 54 num. 3), logo corporativo y casilla de Huella Dactilar.",
                                style = MaterialTheme.typography.labelSmall,
                                color = kalpeColors.navy
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            val currentLineQty = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
            val alreadyRes = linkedProduct?.id?.let { pid -> draftLines.filter { it.linkedProduct?.id == pid }.sumOf { it.quantity } } ?: 0.0
            val remStk = ((linkedProduct?.currentStock ?: 0.0) - alreadyRes).coerceAtLeast(0.0)
            val canDirectSubmitDelivery = recordType == EppRecordType.ENTREGA &&
                draftLines.isEmpty() &&
                itemDescription.trim().length >= 2 &&
                currentLineQty > 0.0 &&
                reason.isNotBlank() &&
                linkedProduct != null &&
                currentLineQty <= remStk + 0.0001
            val returnValid = recordType == EppRecordType.RETORNO &&
                draftLines.isNotEmpty() &&
                reason.isNotBlank() &&
                draftLines.all { ln ->
                    val maxQ = maxHeldQtyForLine(ln)
                    ln.quantity > 0.0 && ln.quantity <= maxQ + 0.0001
                }
            val totalLinesCount = when {
                recordType == EppRecordType.RETORNO -> if (returnValid) draftLines.size else 0
                draftLines.isNotEmpty() -> draftLines.size
                canDirectSubmitDelivery -> 1
                else -> 0
            }
            Button(
                onClick = {
                    val w = selectedWorker ?: return@Button
                    val finalLines = if (draftLines.isNotEmpty()) {
                        draftLines.map { ln ->
                            if (recordType == EppRecordType.RETORNO && ln.reason.isBlank()) {
                                ln.copy(reason = reason.trim().ifBlank { reasonsList.firstOrNull().orEmpty() })
                            } else {
                                ln
                            }
                        }
                    } else {
                        listOf(
                            EppBatchLineInput(
                                linkedProduct = linkedProduct,
                                itemCode = itemCode.trim().ifBlank { "NUEVO" },
                                itemDescription = itemDescription.trim(),
                                size = size.trim().ifBlank { "U" },
                                quantity = currentLineQty,
                                reason = reason.trim().ifBlank { reasonsList.firstOrNull().orEmpty() },
                                referenceControlNumber = ""
                            )
                        )
                    }
                    onConfirm(
                        recordType,
                        w,
                        finalLines,
                        notes,
                        controlNumberText.trim().ifBlank { suggestedControlNumber.toString() }
                    )
                },
                enabled = selectedWorker != null && totalLinesCount > 0,
                modifier = Modifier.testTag("confirm_epp_movement_button")
            ) {
                Text(
                    if (recordType == EppRecordType.ENTREGA) {
                        "Emitir Nota ($totalLinesCount)"
                    } else {
                        "Registrar Retorno ($totalLinesCount)"
                    }
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )

    if (showRealInventoryPicker && recordType == EppRecordType.ENTREGA) {
        val selectableList = realEppInventory.filter { it.currentStock > 0.0 }
        com.kalpe.app.ui.components.ErpSearchableSelectorDialog(
            title = "Inventario Real EPP / Uniformes",
            items = selectableList,
            selectedKey = linkedProduct?.id,
            keyOf = { it.id },
            titleOf = { "${it.sku} • ${it.description}" },
            subtitleOf = { "${it.category} • ${it.specs.ifBlank { it.uom }}" },
            badgeOf = { prod ->
                val res = draftLines.filter { it.linkedProduct?.id == prod.id }.sumOf { it.quantity }
                val rem = (prod.currentStock - res).coerceAtLeast(0.0)
                val colors = if (rem > 0.0) com.kalpe.app.ui.theme.EmeraldContainer to com.kalpe.app.ui.theme.EmeraldSuccess else com.kalpe.app.ui.theme.CrimsonContainer to com.kalpe.app.ui.theme.CrimsonDanger
                "Disp: ${formatQty(rem)} ${prod.uom}" to colors
            },
            emptyMessage = "No hay artículos de EPP ni Uniformes con stock disponible (> 0). Registra existencias en Catálogos → Inventario Stock.",
            searchPlaceholder = "Buscar por SKU, prenda, talla o categoría...",
            onSelect = { prod ->
                linkedProduct = prod
                itemCode = prod.sku
                itemDescription = prod.description
                val u = prod.description.uppercase(Locale.ROOT)
                val w = selectedWorker
                if (w != null) {
                    size = when {
                        u.contains("BOTA") || u.contains("ZAPATO") -> w.bootSize.ifBlank { "40" }
                        u.contains("JEANS") || u.contains("PANTALON") || u.contains("MONO") -> w.pantsSize.ifBlank { "32" }
                        u.contains("GUANTE") || u.contains("LENTE") || u.contains("TAPA") || u.contains("CASCO") || u.contains("GORR") -> "U"
                        else -> w.shirtSize.ifBlank { "M" }
                    }
                }
            },
            onDismiss = { showRealInventoryPicker = false }
        )
    }
}

/**
 * Replicates Archivo 3's 03_BUSQUEDA_TRABAJADOR:
 * Shows active equipment with Días Transcurridos, Estado de Renovación (Vigente / Próximo / Vencido),
 * 1-tap Return button per active item, and full Equipos Retornados history.
 */
@Composable
fun WorkerProfileDialog(
    worker: Worker,
    records: List<EppRecord>,
    catalogs: EppCatalogData,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onNewDelivery: () -> Unit,
    onNewReturn: (WorkerActiveEquipment?) -> Unit
) {
    val activeEquipment = remember(worker, records, catalogs) {
        EppAnalyticsHelper.computeWorkerActiveEquipment(worker, records, catalogs)
    }
    val returnedRecords = remember(records) {
        records.filter { !it.isDelivery() }
    }
    val overdueCount = activeEquipment.count { it.renewalStatus == EppRenewalStatus.VENCIDO }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(worker.fullName, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${worker.cedula} • ${worker.role}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = worker.workCenter.ifBlank { worker.companyName },
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.width(6.dp))
                            StatusPill(
                                label = worker.statusEnum().label,
                                containerColor = if (worker.isActive()) EmeraldContainer else CrimsonContainer,
                                contentColor = if (worker.isActive()) EmeraldSuccess else CrimsonDanger
                            )
                        }
                        Text(
                            text = "Tallas: Camisa ${worker.shirtSize} • Pantalón ${worker.pantsSize} • Botas ${worker.bootSize}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        if (worker.hireDate.isNotBlank() || worker.exitDate.isNotBlank()) {
                            Text(
                                text = buildString {
                                    if (worker.hireDate.isNotBlank()) append("Ingreso: ${worker.hireDate}")
                                    if (worker.exitDate.isNotBlank()) {
                                        if (isNotEmpty()) append(" • ")
                                        append("Retiro: ${worker.exitDate}")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // EQUIPO ACTUAL + Renovación
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Equipo Actual (${activeEquipment.size})", style = MaterialTheme.typography.titleSmall)
                    if (overdueCount > 0) {
                        StatusPill(
                            label = "$overdueCount Vencido${if (overdueCount == 1) "" else "s"}",
                            containerColor = kalpeColors.dangerContainer,
                            contentColor = kalpeColors.danger
                        )
                    }
                }

                if (activeEquipment.isEmpty()) {
                    Text(
                        "No registra prendas o equipos activos pendientes por devolver.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    activeEquipment.forEach { item ->
                        val (bgCol, fgCol) = when (item.renewalStatus) {
                            EppRenewalStatus.VENCIDO -> kalpeColors.dangerContainer to kalpeColors.danger
                            EppRenewalStatus.PROXIMO -> kalpeColors.warningContainer to kalpeColors.warning
                            EppRenewalStatus.VIGENTE -> kalpeColors.successContainer to kalpeColors.success
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, fgCol.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.itemDescription,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    StatusPill(
                                        label = item.renewalStatus.label,
                                        containerColor = bgCol,
                                        contentColor = fgCol
                                    )
                                }
                                Text(
                                    text = "Control ${item.controlNumber} • ${item.deliveryDateIso} • ${item.itemCode} • Talla ${item.size} • x${formatQty(item.netQuantity)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${item.daysElapsed} días transcurridos (ciclo ${item.renewalCycleDays}d)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = fgCol,
                                        fontWeight = FontWeight.Medium
                                    )
                                    TextButton(
                                        onClick = { onNewReturn(item) },
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Icon(Icons.Rounded.AssignmentReturn, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Retornar", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }

                // EQUIPOS RETORNADOS
                HorizontalDivider()
                Text("Equipos Retornados (${returnedRecords.size})", style = MaterialTheme.typography.titleSmall)
                if (returnedRecords.isEmpty()) {
                    Text(
                        "Sin retornos registrados para este trabajador.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    returnedRecords.take(10).forEach { rec ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Control ${rec.controlNumber} • ${rec.itemDescription}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${rec.effectiveDateIso()} • ${rec.itemCode} • Talla ${rec.size} • ${rec.reason}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                label = "-${formatQty(rec.quantity)}",
                                containerColor = kalpeColors.warningContainer,
                                contentColor = kalpeColors.warning
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(onClick = onNewDelivery, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Checkroom, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Nueva Entrega")
                    }
                    FilledTonalButton(onClick = { onNewReturn(null) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.AssignmentReturn, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retorno")
                    }
                }
            }
        },
        confirmButton = {
            OutlinedButton(onClick = onEdit) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Editar Ficha")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}
