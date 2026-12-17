package com.example.ui.screens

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
import com.example.data.model.EppBatchLineInput
import com.example.data.model.EppCatalogData
import com.example.data.model.EppRecord
import com.example.data.model.EppRecordType
import com.example.data.model.EppRenewalStatus
import com.example.data.model.Product
import com.example.data.model.Worker
import com.example.data.model.WorkerActiveEquipment
import com.example.data.model.WorkerStatus
import com.example.ui.components.StatusPill
import com.example.ui.components.formatQty
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import java.util.Locale

private val INTERNAL_CODES = listOf("UN24", "UM24")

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
        bootSize: String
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

    val matchingWorkCenters = remember(workCenter, catalogs.workCenters) {
        val q = workCenter.trim().lowercase(Locale.ROOT)
        catalogs.workCenters
            .filter { q.isBlank() || it.name.lowercase(Locale.ROOT).contains(q) }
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
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        existing?.id, companyName, cedula, fullName, role, workCenter,
                        status, hireDate, exitDate, shirtSize, pantsSize, bootSize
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
 * Strictly displays ONLY raw codes UN24 / UM24 without any condition labels.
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

    // Draft line editor fields
    var equipQuery by remember { mutableStateOf("") }
    var showEquipMenu by remember { mutableStateOf(false) }
    var linkedProduct by remember { mutableStateOf<Product?>(null) }
    var showKardexMenu by remember { mutableStateOf(false) }
    var itemCode by remember { mutableStateOf("UN24") }
    var itemDescription by remember {
        mutableStateOf(
            initialReturnItem?.itemDescription
                ?: catalogs.equipment.firstOrNull { it.contains("BOTAS DE SEGURIDAD", ignoreCase = true) }
                ?: "BOTAS DE SEGURIDAD NEGRO UNISEX"
        )
    }
    var size by remember {
        mutableStateOf(
            initialReturnItem?.size
                ?: selectedWorker?.bootSize?.ifBlank { "M" }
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
                add(
                    EppBatchLineInput(
                        itemCode = initialReturnItem.itemCode.ifBlank { "UN24" },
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

    val filteredWorkers = remember(workerSearch, workers) {
        val q = workerSearch.trim().lowercase(Locale.ROOT)
        workers.filter { w ->
            q.isBlank() ||
                w.fullName.lowercase(Locale.ROOT).contains(q) ||
                w.cedula.lowercase(Locale.ROOT).contains(q) ||
                w.workCenter.lowercase(Locale.ROOT).contains(q)
        }.take(25)
    }

    val filteredEquipment = remember(equipQuery, catalogs.equipment) {
        val q = equipQuery.trim().lowercase(Locale.ROOT)
        catalogs.equipment.filter { q.isBlank() || it.lowercase(Locale.ROOT).contains(q) }.take(20)
    }

    val eppKardexCatalog = remember(catalogProducts) {
        catalogProducts.filter {
            it.category.contains("EPP", ignoreCase = true) ||
                it.category.contains("Uniform", ignoreCase = true) ||
                it.sku.startsWith("EPP", ignoreCase = true) ||
                it.sku.startsWith("UNI", ignoreCase = true)
        }.ifEmpty { catalogProducts }.take(25)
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
                                recordType = t
                                reason = if (t == EppRecordType.ENTREGA) {
                                    catalogs.deliveryReasons.firstOrNull { it.contains("Semestral", ignoreCase = true) }
                                        ?: catalogs.deliveryReasons.firstOrNull().orEmpty()
                                } else {
                                    catalogs.returnReasons.firstOrNull().orEmpty()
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
                                text = selectedWorker?.let { "${it.fullName} (${it.cedula})" } ?: "Seleccionar Trabajador",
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
                                            selectedWorker = w
                                            showWorkerPicker = false
                                            workerSearch = ""
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (w.id == selectedWorker?.id) NavyContainer else MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Text("${w.fullName} (${w.cedula})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${w.workCenter} • ${w.statusEnum().label}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // When registering a RETURN, allow 1-tap selection from the worker's currently held items!
                if (recordType == EppRecordType.RETORNO && activeEquipmentForWorker.isNotEmpty()) {
                    Text(
                        "Equipos actuales del trabajador (toca para agregar al retorno):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = NavyPrimary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        activeEquipmentForWorker.take(8).forEach { act ->
                            val alreadyAdded = draftLines.any {
                                it.referenceControlNumber == act.controlNumber &&
                                    it.itemDescription.equals(act.itemDescription, ignoreCase = true) &&
                                    it.size.equals(act.size, ignoreCase = true)
                            }
                            Surface(
                                onClick = {
                                    if (!alreadyAdded) {
                                        draftLines.add(
                                            EppBatchLineInput(
                                                itemCode = act.itemCode.ifBlank { "UN24" },
                                                itemDescription = act.itemDescription,
                                                size = act.size.ifBlank { "U" },
                                                quantity = act.netQuantity,
                                                reason = reason.ifBlank { "Sustitución por Desgaste/Deterioro" },
                                                referenceControlNumber = act.controlNumber
                                            )
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = if (alreadyAdded) EmeraldContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(act.itemDescription, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("Ctrl ${act.controlNumber} • ${act.itemCode} • Talla ${act.size} • ${act.daysElapsed}d", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    StatusPill(
                                        label = if (alreadyAdded) "Listo" else "+ x${formatQty(act.netQuantity)}",
                                        containerColor = if (alreadyAdded) EmeraldContainer else AmberContainer,
                                        contentColor = if (alreadyAdded) EmeraldSuccess else AmberTertiary
                                    )
                                }
                            }
                        }
                    }
                }

                // Current lines added to this note
                if (draftLines.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        "Ítems en esta nota (${draftLines.size}):",
                        style = MaterialTheme.typography.titleSmall,
                        color = NavyPrimary
                    )
                    draftLines.forEachIndexed { idx, line ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CyanContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${idx + 1}. ${line.itemDescription}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val refTag = if (line.referenceControlNumber.isNotBlank()) " • Ctrl ${line.referenceControlNumber}" else ""
                                    Text(
                                        text = "${line.itemCode} • Talla ${line.size} • Cant. ${formatQty(line.quantity)} • ${line.reason}$refTag",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { draftLines.removeAt(idx) }
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Quitar ítem", tint = CrimsonDanger, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                // Add Item Editor Card
                HorizontalDivider()
                Text(
                    text = if (draftLines.isEmpty()) "Agregar Equipo / Prenda:" else "Agregar Otro Ítem a la Misma Nota:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )

                // Official 55-item equipment picker
                OutlinedTextField(
                    value = itemDescription,
                    onValueChange = {
                        if (linkedProduct == null) {
                            itemDescription = it
                            equipQuery = it
                        }
                    },
                    readOnly = linkedProduct != null,
                    label = { Text("Descripción del Equipo / EPP") },
                    trailingIcon = {
                        IconButton(onClick = { showEquipMenu = true }) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Catálogo oficial")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("epp_item_desc_input")
                )
                DropdownMenu(expanded = showEquipMenu, onDismissRequest = { showEquipMenu = false }) {
                    filteredEquipment.forEach { eq ->
                        DropdownMenuItem(
                            text = { Text(eq, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            onClick = {
                                linkedProduct = null
                                itemDescription = eq
                                // Auto-pick worker's matching size when possible
                                val u = eq.uppercase(Locale.ROOT)
                                val w = selectedWorker
                                if (w != null) {
                                    size = when {
                                        u.contains("BOTA") || u.contains("ZAPATO") -> w.bootSize.ifBlank { "40" }
                                        u.contains("JEANS") || u.contains("PANTALON") || u.contains("MONO") -> w.pantsSize.ifBlank { "32" }
                                        u.contains("GUANTE") || u.contains("LENTE") || u.contains("TAPA") || u.contains("CASCO") || u.contains("GORR") -> "U"
                                        else -> w.shirtSize.ifBlank { "M" }
                                    }
                                }
                                showEquipMenu = false
                            }
                        )
                    }
                }

                // Optional Kardex warehouse sync
                if (eppKardexCatalog.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showKardexMenu = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = linkedProduct?.let { "Kardex: ${it.sku} (Disp. ${formatQty(it.currentStock)})" }
                                ?: "Enlazar a Almacén Kardex (Opcional)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = showKardexMenu, onDismissRequest = { showKardexMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Sin enlace a Kardex (Control EPP directo)") },
                            onClick = {
                                linkedProduct = null
                                if (itemCode !in INTERNAL_CODES) itemCode = "UN24"
                                showKardexMenu = false
                            }
                        )
                        eppKardexCatalog.forEach { p ->
                            DropdownMenuItem(
                                text = { Text("${p.sku} • ${p.description} (Disp: ${formatQty(p.currentStock)})") },
                                onClick = {
                                    linkedProduct = p
                                    itemCode = p.sku
                                    itemDescription = p.description
                                    showKardexMenu = false
                                }
                            )
                        }
                    }
                }

                // Code chips — STRICTLY raw UN24 / UM24 ONLY (NO "Nuevo"/"Usado" legal restriction!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Código:", style = MaterialTheme.typography.labelMedium)
                    INTERNAL_CODES.forEach { code ->
                        FilterChip(
                            selected = itemCode.equals(code, ignoreCase = true),
                            onClick = {
                                linkedProduct = null
                                itemCode = code
                            },
                            label = { Text(code, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.testTag("epp_code_${code.lowercase()}")
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text("Cant.") },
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

                // Official Reasons
                Text(
                    if (recordType == EppRecordType.ENTREGA) "Motivo de Entrega:" else "Motivo de Retorno:",
                    style = MaterialTheme.typography.labelMedium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    reasonsList.forEach { r ->
                        FilterChip(
                            selected = reason == r,
                            onClick = { reason = r },
                            label = { Text(r, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }

                val currentLineQty = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
                FilledTonalButton(
                    onClick = {
                        draftLines.add(
                            EppBatchLineInput(
                                linkedProduct = linkedProduct,
                                itemCode = itemCode.trim().ifBlank { "UN24" },
                                itemDescription = itemDescription.trim(),
                                size = size.trim().ifBlank { "U" },
                                quantity = currentLineQty,
                                reason = reason.trim().ifBlank { reasonsList.firstOrNull().orEmpty() },
                                referenceControlNumber = if (recordType == EppRecordType.RETORNO) refControl else ""
                            )
                        )
                        refControl = ""
                        qtyText = "1"
                    },
                    enabled = itemDescription.trim().length >= 2 && currentLineQty > 0.0 && reason.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().testTag("add_epp_line_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Agregar Ítem a la Nota (${draftLines.size} agregados)")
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
                        color = NavyContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Gavel, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(18.dp))
                            Text(
                                text = "El PDF oficial incluirá automáticamente la Declaración Jurada LOPCYMAT (Art. 53 num. 4 y Art. 54 num. 3), logo corporativo y casilla de Huella Dactilar.",
                                style = MaterialTheme.typography.labelSmall,
                                color = NavyPrimary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            val currentLineQty = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
            val canDirectSubmit = draftLines.isEmpty() && itemDescription.trim().length >= 2 && currentLineQty > 0.0 && reason.isNotBlank()
            val totalLinesCount = if (draftLines.isNotEmpty()) draftLines.size else if (canDirectSubmit) 1 else 0
            Button(
                onClick = {
                    val w = selectedWorker ?: return@Button
                    val finalLines = if (draftLines.isNotEmpty()) {
                        draftLines.toList()
                    } else {
                        listOf(
                            EppBatchLineInput(
                                linkedProduct = linkedProduct,
                                itemCode = itemCode.trim().ifBlank { "UN24" },
                                itemDescription = itemDescription.trim(),
                                size = size.trim().ifBlank { "U" },
                                quantity = currentLineQty,
                                reason = reason.trim().ifBlank { reasonsList.firstOrNull().orEmpty() },
                                referenceControlNumber = if (recordType == EppRecordType.RETORNO) refControl else ""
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
                            containerColor = CrimsonContainer,
                            contentColor = CrimsonDanger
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
                            EppRenewalStatus.VENCIDO -> CrimsonContainer to CrimsonDanger
                            EppRenewalStatus.PROXIMO -> AmberContainer to AmberTertiary
                            EppRenewalStatus.VIGENTE -> EmeraldContainer to EmeraldSuccess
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
                                    text = "Ctrl ${item.controlNumber} • ${item.deliveryDateIso} • ${item.itemCode} • Talla ${item.size} • x${formatQty(item.netQuantity)}",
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
                                Text("Ctrl ${rec.controlNumber} • ${rec.itemDescription}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${rec.effectiveDateIso()} • ${rec.itemCode} • Talla ${rec.size} • ${rec.reason}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                label = "-${formatQty(rec.quantity)}",
                                containerColor = AmberContainer,
                                contentColor = AmberTertiary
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
