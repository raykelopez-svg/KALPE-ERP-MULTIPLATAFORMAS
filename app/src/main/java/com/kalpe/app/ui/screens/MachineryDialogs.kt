package com.kalpe.app.ui.screens

import com.kalpe.app.ui.theme.kalpeColors
import java.util.Locale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocationOn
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.model.MachineryAsset
import com.kalpe.app.data.model.MachineryCatalogData
import com.kalpe.app.data.model.MachineryMoveType
import com.kalpe.app.data.model.MachineryServiceConfig
import com.kalpe.app.data.model.MachineryStatus
import com.kalpe.app.data.model.MachineryTechnician
import com.kalpe.app.data.model.MaintenanceFrequency
import com.kalpe.app.data.model.MaintenanceShift
import com.kalpe.app.data.model.MaintenanceStatus
import com.kalpe.app.data.model.MaintenanceTask
import com.kalpe.app.data.model.Worker
import com.kalpe.app.ui.theme.AmberContainer
import com.kalpe.app.ui.theme.AmberTertiary
import com.kalpe.app.ui.theme.CrimsonContainer
import com.kalpe.app.ui.theme.CrimsonDanger
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import java.util.Calendar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MachineryAssetDialog(
    existing: MachineryAsset?,
    catalog: MachineryCatalogData,
    existingAssets: List<MachineryAsset> = emptyList(),
    customCategories: List<String> = emptyList(),
    controlledLocations: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        code: String,
        previousCode: String,
        category: String,
        description: String,
        model: String,
        quantity: Double,
        currentLocation: String,
        status: MachineryStatus,
        observations: String
    ) -> Unit
) {
    val allCategoryDefs = remember(catalog.categories, customCategories) {
        com.kalpe.app.data.util.InventoryCorrelativeHelper.allMachineryCategories(
            catalog.categories.ifEmpty { MachineryCatalogData().categories },
            customCategories
        )
    }
    val locationOptions = remember(controlledLocations, existing?.currentLocation) {
        (controlledLocations + listOfNotNull(existing?.currentLocation?.takeIf { it.isNotBlank() }))
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty {
                listOf("ALMACÉN PRINCIPAL", "TALLER EXTERNO")
            }
    }
    var category by remember { mutableStateOf(existing?.category?.ifBlank { allCategoryDefs.first().name } ?: allCategoryDefs.first().name) }
    var codeManuallyEdited by remember { mutableStateOf(existing != null) }
    var code by remember {
        mutableStateOf(
            existing?.code?.takeIf { it.isNotBlank() }
                ?: com.kalpe.app.data.util.InventoryCorrelativeHelper.suggestNextMachineryCode(category, existingAssets, customCategories)
        )
    }
    var previousCode by remember { mutableStateOf(existing?.previousCode ?: "") }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var model by remember { mutableStateOf(existing?.model ?: "") }
    var qtyText by remember { mutableStateOf(existing?.quantity?.toInt()?.toString() ?: "1") }
    var location by remember { mutableStateOf(existing?.currentLocation?.ifBlank { locationOptions.first() } ?: locationOptions.first()) }
    var showLocationPicker by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(existing?.statusEnum() ?: MachineryStatus.OPERATIVA) }
    var observations by remember { mutableStateOf(existing?.observations ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nuevo Equipo / Maquinaria" else "Editar Equipo ${existing.code}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = {
                            code = it.uppercase(Locale.ROOT)
                            codeManuallyEdited = true
                        },
                        label = { Text("Código (Auto)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("machinery_code_input")
                    )
                    OutlinedTextField(
                        value = previousCode,
                        onValueChange = { previousCode = it },
                        label = { Text("Código Anterior") },
                        singleLine = true,
                        modifier = Modifier.weight(0.85f)
                    )
                }

                Text("Tipo / Categoría (asigna correlativo automático):", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    allCategoryDefs.forEach { def ->
                        FilterChip(
                            selected = category.equals(def.name, ignoreCase = true),
                            onClick = {
                                category = def.name
                                if (!codeManuallyEdited && existing == null) {
                                    code = com.kalpe.app.data.util.InventoryCorrelativeHelper.suggestNextMachineryCode(def.name, existingAssets, customCategories)
                                }
                            },
                            label = { Text("${def.prefix} • ${def.name}", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Descripción del Equipo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("machinery_desc_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text("Marca / Modelo") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text("Cantidad") },
                        singleLine = true,
                        modifier = Modifier.width(82.dp)
                    )
                }

                Text("Ubicación / Sede de Cliente (Selección controlada):", style = MaterialTheme.typography.labelMedium)
                OutlinedButton(
                    onClick = { showLocationPicker = true },
                    modifier = Modifier.fillMaxWidth().testTag("machinery_location_selector")
                ) {
                    Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(location, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                }

                Text("Estado Operativo:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MachineryStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = observations,
                    onValueChange = { observations = it },
                    label = { Text("Observaciones Técnicas") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val qty = qtyText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(1.0) ?: 1.0
            Button(
                onClick = {
                    onSave(existing?.id, code, previousCode, category, description, model, qty, location, status, observations)
                },
                enabled = code.trim().length >= 2 && description.trim().length >= 2 && location.isNotBlank(),
                modifier = Modifier.testTag("save_machinery_button")
            ) {
                Text("Guardar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )

    if (showLocationPicker) {
        com.kalpe.app.ui.components.ErpSearchableSelectorDialog(
            title = "Seleccionar Ubicación / Sede",
            items = locationOptions,
            selectedKey = location,
            keyOf = { it },
            titleOf = { it },
            searchPlaceholder = "Buscar almacén o sede...",
            onSelect = { location = it },
            onDismiss = { showLocationPicker = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MachineryMovementDialog(
    initialAsset: MachineryAsset?,
    initialMoveType: MachineryMoveType,
    assets: List<MachineryAsset>,
    suggestedLocations: List<String>,
    defaultWarehouse: String,
    onDismiss: () -> Unit,
    onConfirm: (
        asset: MachineryAsset,
        movementType: MachineryMoveType,
        destinationLocation: String,
        resultingStatus: MachineryStatus,
        transportName: String,
        receiverName: String,
        reason: String,
        notes: String
    ) -> Unit
) {
    var selectedAsset by remember { mutableStateOf(initialAsset ?: assets.firstOrNull()) }
    var assetMenuExpanded by remember { mutableStateOf(false) }
    var moveType by remember { mutableStateOf(initialMoveType) }
    var destination by remember {
        mutableStateOf(
            if (initialMoveType == MachineryMoveType.RETIRO) defaultWarehouse
            else suggestedLocations.firstOrNull { !it.equals(initialAsset?.currentLocation, ignoreCase = true) } ?: ""
        )
    }
    var resultingStatus by remember {
        mutableStateOf(
            if (initialMoveType == MachineryMoveType.RETIRO) MachineryStatus.POR_REPARAR else (initialAsset?.statusEnum() ?: MachineryStatus.OPERATIVA)
        )
    }
    var transportName by remember { mutableStateOf("Transporte Propio") }
    var receiverName by remember { mutableStateOf("") }
    var reason by remember {
        mutableStateOf(
            if (initialMoveType == MachineryMoveType.TRASLADO) "Asignación operativa en sede" else "Retiro a taller para mantenimiento"
        )
    }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (moveType == MachineryMoveType.TRASLADO) "Nota de Traslado (TR)" else "Nota de Retiro (RT)")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MachineryMoveType.entries.forEach { t ->
                        FilterChip(
                            selected = moveType == t,
                            onClick = {
                                moveType = t
                                if (t == MachineryMoveType.RETIRO) {
                                    destination = defaultWarehouse
                                    reason = "Retiro a taller / devolución"
                                } else {
                                    reason = "Asignación operativa en sede"
                                }
                            },
                            label = { Text("${t.label} (${t.prefix})") }
                        )
                    }
                }

                OutlinedButton(
                    onClick = { assetMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = selectedAsset?.let { "${it.code} • ${it.description}" } ?: "Seleccionar Equipo",
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = assetMenuExpanded, onDismissRequest = { assetMenuExpanded = false }) {
                    assets.forEach { a ->
                        DropdownMenuItem(
                            text = { Text("${a.code} • ${a.description} (${a.currentLocation})") },
                            onClick = {
                                selectedAsset = a
                                resultingStatus = a.statusEnum()
                                assetMenuExpanded = false
                            }
                        )
                    }
                }

                if (selectedAsset != null) {
                    Text(
                        text = "Origen actual: ${selectedAsset!!.currentLocation}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                var destMenuOpen by remember { mutableStateOf(false) }
                Text("Ubicación de Destino (Sede / Almacén / Taller):", style = MaterialTheme.typography.labelMedium)
                OutlinedButton(
                    onClick = { destMenuOpen = true },
                    modifier = Modifier.fillMaxWidth().testTag("transfer_destination_input")
                ) {
                    Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(destination.ifBlank { "Seleccionar destino..." }, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = destMenuOpen, onDismissRequest = { destMenuOpen = false }) {
                    suggestedLocations.forEach { loc ->
                        DropdownMenuItem(
                            text = { Text(loc) },
                            onClick = {
                                destination = loc
                                destMenuOpen = false
                            }
                        )
                    }
                }

                Text("Estado físico resultante:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MachineryStatus.entries.forEach { st ->
                        FilterChip(
                            selected = resultingStatus == st,
                            onClick = { resultingStatus = st },
                            label = { Text(st.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = receiverName,
                    onValueChange = { receiverName = it },
                    label = { Text("Recibido por (Supervisor / Técnico)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("transfer_receiver_input")
                )
                OutlinedTextField(
                    value = transportName,
                    onValueChange = { transportName = it },
                    label = { Text("Transporte / Chofer") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Motivo del movimiento") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Accesorios / Observaciones") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val asset = selectedAsset ?: return@Button
                    onConfirm(asset, moveType, destination, resultingStatus, transportName, receiverName, reason, notes)
                },
                enabled = selectedAsset != null && destination.isNotBlank() && receiverName.isNotBlank() && reason.trim().length >= 2,
                modifier = Modifier.testTag("confirm_machinery_transfer_button")
            ) {
                Text("Emitir ${moveType.prefix}")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MaintenanceTaskDialog(
    existing: MaintenanceTask?,
    assets: List<MachineryAsset>,
    catalog: MachineryCatalogData,
    controlledLocations: List<String> = emptyList(),
    availableTechnicians: List<String> = emptyList(),
    technicianProfiles: List<MachineryTechnician> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        asset: MachineryAsset?,
        assetCode: String,
        assetDescription: String,
        location: String,
        technicianName: String,
        frequency: MaintenanceFrequency,
        shift: MaintenanceShift,
        scheduledDate: String,
        status: MaintenanceStatus,
        notes: String
    ) -> Unit
) {
    val technicians = remember(availableTechnicians) {
        availableTechnicians.map { it.trim() }.filter { it.isNotBlank() }.distinct()
    }
    val locationOptions = remember(controlledLocations, existing?.location) {
        (controlledLocations + listOfNotNull(existing?.location?.takeIf { it.isNotBlank() }))
            .map { it.trim() }.filter { it.isNotBlank() }.distinct()
            .ifEmpty { listOf("ALMACEN PRINCIPAL") }
    }
    var selectedAsset by remember {
        mutableStateOf(
            existing?.let { t -> assets.firstOrNull { it.id == t.assetId || it.code == t.assetCode } }
                ?: assets.firstOrNull()
        )
    }
    var assetMenuExpanded by remember { mutableStateOf(false) }
    var locationMenuExpanded by remember { mutableStateOf(false) }
    var assetCode by remember { mutableStateOf(existing?.assetCode ?: selectedAsset?.code ?: "") }
    var assetDesc by remember { mutableStateOf(existing?.assetDescription ?: selectedAsset?.description ?: "") }
    var location by remember { mutableStateOf(existing?.location ?: selectedAsset?.currentLocation ?: locationOptions.first()) }
    var technician by remember { mutableStateOf(existing?.technicianName ?: technicians.firstOrNull().orEmpty()) }
    var frequency by remember { mutableStateOf(existing?.frequencyEnum() ?: MaintenanceFrequency.MENSUAL) }
    var shift by remember { mutableStateOf(existing?.shiftEnum() ?: MaintenanceShift.MANANA) }
    var scheduledDate by remember { mutableStateOf(existing?.scheduledDate ?: "2026-12-22") }
    var status by remember { mutableStateOf(existing?.statusEnum() ?: MaintenanceStatus.PENDIENTE) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Programar Mantenimiento" else "Editar Visita de Mantenimiento") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { assetMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = selectedAsset?.let { "${it.code} • ${it.description}" } ?: "Seleccionar Equipo",
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = assetMenuExpanded, onDismissRequest = { assetMenuExpanded = false }) {
                    assets.forEach { a ->
                        DropdownMenuItem(
                            text = { Text("${a.code} • ${a.description} (${a.currentLocation})") },
                            onClick = {
                                selectedAsset = a
                                assetCode = a.code
                                assetDesc = a.description
                                location = a.currentLocation
                                assetMenuExpanded = false
                            }
                        )
                    }
                }

                Text("Sede / Servicio de Cliente:", style = MaterialTheme.typography.labelMedium)
                OutlinedButton(
                    onClick = { locationMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(location, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = locationMenuExpanded, onDismissRequest = { locationMenuExpanded = false }) {
                    locationOptions.forEach { loc ->
                        DropdownMenuItem(
                            text = { Text(loc) },
                            onClick = {
                                location = loc
                                locationMenuExpanded = false
                            }
                        )
                    }
                }

                Text("Técnico Responsable (Editable):", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    technicians.forEach { tech ->
                        val prof = technicianProfiles.firstOrNull { it.fullName.equals(tech, ignoreCase = true) }
                        val chipLabel = if (prof != null) "${prof.printSymbol} $tech" else tech
                        FilterChip(
                            selected = technician.equals(tech, ignoreCase = true),
                            onClick = { technician = tech },
                            label = { Text(chipLabel) }
                        )
                    }
                }
                val selectedTechProfile = technicianProfiles.firstOrNull { it.fullName.equals(technician.trim(), ignoreCase = true) }
                if (selectedTechProfile != null) {
                    Text(
                        text = "Disponibilidad de ${selectedTechProfile.fullName}: ${selectedTechProfile.formattedWeekdays()} (${if (selectedTechProfile.allowWeekends) "incl. fin de semana" else "sin fines de semana"})",
                        style = MaterialTheme.typography.labelSmall,
                        color = kalpeColors.slate
                    )
                }
                OutlinedTextField(
                    value = technician,
                    onValueChange = { technician = it },
                    label = { Text("Nombre del Técnico") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Frecuencia y Turno:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MaintenanceFrequency.entries.forEach { f ->
                        FilterChip(selected = frequency == f, onClick = { frequency = f }, label = { Text(f.label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MaintenanceShift.entries.forEach { sh ->
                        FilterChip(selected = shift == sh, onClick = { shift = sh }, label = { Text(sh.label) })
                    }
                }

                OutlinedTextField(
                    value = scheduledDate,
                    onValueChange = { scheduledDate = it },
                    label = { Text("Fecha Programada (AAAA-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val dateMismatchWarning = remember(scheduledDate, selectedTechProfile) {
                    val parts = scheduledDate.trim().split("-")
                    if (parts.size == 3) {
                        val y = parts[0].toIntOrNull()
                        val m = parts[1].toIntOrNull()
                        val d = parts[2].toIntOrNull()
                        if (y != null && m != null && d != null && m in 1..12 && d in 1..31) {
                            val cal = Calendar.getInstance().apply {
                                set(Calendar.YEAR, y)
                                set(Calendar.MONTH, m - 1)
                                set(Calendar.DAY_OF_MONTH, d)
                            }
                            val dow = cal.get(Calendar.DAY_OF_WEEK)
                            if (selectedTechProfile != null) {
                                if (!selectedTechProfile.allowsCalendarDayOfWeek(dow)) {
                                    "Aviso: esa fecha no coincide con los días habilitados de ${selectedTechProfile.fullName} (${selectedTechProfile.formattedWeekdays()})."
                                } else null
                            } else if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) {
                                "Aviso: la fecha cae en fin de semana."
                            } else null
                        } else null
                    } else null
                }
                if (dateMismatchWarning != null) {
                    Text(
                        text = dateMismatchWarning,
                        style = MaterialTheme.typography.labelSmall,
                        color = kalpeColors.warning
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Actividades / Hallazgos") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        existing?.id, selectedAsset, assetCode, assetDesc, location,
                        technician, frequency, shift, scheduledDate, status, notes
                    )
                },
                enabled = assetCode.isNotBlank() && assetDesc.trim().length >= 2 && technician.trim().length >= 2 && scheduledDate.trim().length >= 4,
                modifier = Modifier.testTag("save_maintenance_button")
            ) {
                Text("Guardar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

/**
 * Standardized Maintenance Visit Result Dialog mirroring Archivo 4's official observation catalog
 * (EJECUTADO / NO EJECUTADO / REPROGRAMADO with structured causes).
 */
@Composable
fun MaintenanceOutcomeDialog(
    task: MaintenanceTask,
    targetStatus: MaintenanceStatus,
    outcomeOptions: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (status: MaintenanceStatus, notes: String, newDate: String?) -> Unit
) {
    val prefixFilter = when (targetStatus) {
        MaintenanceStatus.EJECUTADA -> "EJECUTADO"
        MaintenanceStatus.NO_EJECUTADA -> "NO EJECUTADO"
        MaintenanceStatus.REPROGRAMADA -> "REPROGRAMADO"
        MaintenanceStatus.PENDIENTE -> "PENDIENTE"
    }
    val matchingOptions = remember(outcomeOptions, prefixFilter) {
        outcomeOptions.filter { it.uppercase().startsWith(prefixFilter) }
            .ifEmpty { listOf("$prefixFilter - OBSERVACIÓN GENERAL") }
    }

    var selectedOption by remember { mutableStateOf(matchingOptions.first()) }
    var extraDetails by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf(task.scheduledDate) }
    var menuExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar ${targetStatus.label}: ${task.assetCode}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${task.location} • ${task.technicianName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Resultado oficial:", style = MaterialTheme.typography.labelMedium)
                OutlinedButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = selectedOption,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    matchingOptions.forEach { opt ->
                        DropdownMenuItem(
                            text = { Text(opt, style = MaterialTheme.typography.bodySmall) },
                            onClick = {
                                selectedOption = opt
                                menuExpanded = false
                            }
                        )
                    }
                }

                if (targetStatus == MaintenanceStatus.REPROGRAMADA) {
                    OutlinedTextField(
                        value = dateText,
                        onValueChange = { dateText = it },
                        label = { Text("Nueva Fecha Programada (AAAA-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = extraDetails,
                    onValueChange = { extraDetails = it },
                    label = { Text("Detalle adicional / Repuestos (opcional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val combinedNotes = if (extraDetails.isNotBlank()) {
                        "$selectedOption • ${extraDetails.trim()}"
                    } else {
                        selectedOption
                    }
                    onConfirm(
                        targetStatus,
                        combinedNotes.take(300),
                        if (targetStatus == MaintenanceStatus.REPROGRAMADA && dateText.trim().length >= 4) dateText.trim() else null
                    )
                },
                modifier = Modifier.testTag("confirm_maintenance_outcome_button")
            ) {
                Text("Confirmar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

/**
 * Edit per-site maintenance schedule rule (replicates Archivo 4's 03_CONFIG_SERVICIOS).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServiceScheduleConfigDialog(
    existing: MachineryServiceConfig,
    technicians: List<String>,
    technicianProfiles: List<MachineryTechnician> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (MachineryServiceConfig) -> Unit
) {
    val techList = technicians.map { it.trim() }.filter { it.isNotBlank() }.distinct()
    var included by remember { mutableStateOf(existing.included) }
    var frequency by remember { mutableStateOf(MaintenanceFrequency.fromCode(existing.frequency)) }
    var shiftV1 by remember { mutableStateOf(MaintenanceShift.fromCode(existing.shiftV1)) }
    var techV1 by remember { mutableStateOf(existing.techV1.ifBlank { techList.firstOrNull().orEmpty() }) }
    var dayV1Text by remember { mutableStateOf((if (existing.dayV1 in 1..28) existing.dayV1 else 9).toString()) }
    var shiftV2 by remember { mutableStateOf(MaintenanceShift.fromCode(existing.shiftV2.ifBlank { existing.shiftV1 })) }
    var techV2 by remember { mutableStateOf(existing.techV2.ifBlank { techV1 }) }
    var dayV2Text by remember { mutableStateOf((if (existing.dayV2 in 1..28) existing.dayV2 else 23).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configurar Sede: ${existing.location}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Incluir en Cronograma", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = included, onCheckedChange = { included = it })
                }

                Text("Frecuencia:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(MaintenanceFrequency.MENSUAL, MaintenanceFrequency.QUINCENAL).forEach { f ->
                        FilterChip(selected = frequency == f, onClick = { frequency = f }, label = { Text(f.label) })
                    }
                }

                Text("Visita 1 — Turno y Técnico:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MaintenanceShift.entries.forEach { sh ->
                        FilterChip(selected = shiftV1 == sh, onClick = { shiftV1 = sh }, label = { Text(sh.label) })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    techList.forEach { t ->
                        val prof = technicianProfiles.firstOrNull { it.fullName.equals(t, ignoreCase = true) }
                        FilterChip(
                            selected = techV1.equals(t, ignoreCase = true),
                            onClick = { techV1 = t },
                            label = { Text(if (prof != null) "${prof.printSymbol} $t" else t) }
                        )
                    }
                }
                technicianProfiles.firstOrNull { it.fullName.equals(techV1, ignoreCase = true) }?.let { p1 ->
                    Text(
                        text = "Días permitidos (${p1.fullName}): ${p1.formattedWeekdays()} • Al generar el mes se ajustará si cae fuera de sus días.",
                        style = MaterialTheme.typography.labelSmall,
                        color = kalpeColors.slate
                    )
                }
                OutlinedTextField(
                    value = dayV1Text,
                    onValueChange = { dayV1Text = it.filter { ch -> ch.isDigit() }.take(2) },
                    label = { Text("Día del mes Visita 1 (1-28)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (frequency == MaintenanceFrequency.QUINCENAL) {
                    Text("Visita 2 (2da Quincena) — Turno y Técnico:", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MaintenanceShift.entries.forEach { sh ->
                            FilterChip(selected = shiftV2 == sh, onClick = { shiftV2 = sh }, label = { Text(sh.label) })
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        techList.forEach { t ->
                            val prof = technicianProfiles.firstOrNull { it.fullName.equals(t, ignoreCase = true) }
                            FilterChip(
                                selected = techV2.equals(t, ignoreCase = true),
                                onClick = { techV2 = t },
                                label = { Text(if (prof != null) "${prof.printSymbol} $t" else t) }
                            )
                        }
                    }
                    technicianProfiles.firstOrNull { it.fullName.equals(techV2, ignoreCase = true) }?.let { p2 ->
                        Text(
                            text = "Días permitidos (${p2.fullName}): ${p2.formattedWeekdays()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.slate
                        )
                    }
                    OutlinedTextField(
                        value = dayV2Text,
                        onValueChange = { dayV2Text = it.filter { ch -> ch.isDigit() }.take(2) },
                        label = { Text("Día del mes Visita 2 (1-28)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val d1 = dayV1Text.toIntOrNull()?.coerceIn(1, 28) ?: 9
                    val d2 = if (frequency == MaintenanceFrequency.QUINCENAL) {
                        dayV2Text.toIntOrNull()?.coerceIn(1, 28) ?: (d1 + 14).coerceAtMost(28)
                    } else 0
                    onSave(
                        existing.copy(
                            included = included,
                            frequency = frequency.code,
                            shiftV1 = shiftV1.code,
                            techV1 = techV1,
                            dayV1 = d1,
                            shiftV2 = if (frequency == MaintenanceFrequency.QUINCENAL) shiftV2.code else "",
                            techV2 = if (frequency == MaintenanceFrequency.QUINCENAL) techV2 else "",
                            dayV2 = d2
                        )
                    )
                }
            ) {
                Text("Guardar Config.")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GenerateScheduleDialog(
    activeServicesCount: Int,
    existingTasks: List<MaintenanceTask>,
    initialYearMonth: String = "2027-01",
    onDismiss: () -> Unit,
    onGenerate: (yearMonth: String, overwriteExisting: Boolean) -> Unit,
    onClearMonth: (yearMonth: String) -> Unit
) {
    var yearMonth by remember { mutableStateOf(initialYearMonth) }
    val cleanYm = yearMonth.trim()
    val validYm = Regex("^\\d{4}-\\d{2}$").matches(cleanYm)
    val existingInMonthCount = remember(existingTasks, cleanYm, validYm) {
        if (validYm) existingTasks.count { it.scheduledDate.startsWith("$cleanYm-") } else 0
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Generar Cronograma Mensual") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Se programarán automáticamente las visitas V1 y V2 (quincenales) para todas las maquinarias operativas en las $activeServicesCount sedes activas, respetando los días habilitados de cada técnico.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = yearMonth,
                    onValueChange = { yearMonth = it.take(7) },
                    label = { Text("Periodo (AAAA-MM)") },
                    placeholder = { Text("Ej. 2027-01") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("generate_schedule_ym_input")
                )
                if (existingInMonthCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = kalpeColors.warningContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, AmberTertiary.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Ya existe un cronograma planificado para $cleanYm ($existingInMonthCount visitas).",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = kalpeColors.warning
                            )
                            Text(
                                text = "No se generará uno duplicado automáticamente. Puedes borrar el mes planificado o sobrescribirlo.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            OutlinedButton(
                                onClick = { onClearMonth(cleanYm) },
                                modifier = Modifier.fillMaxWidth().testTag("clear_schedule_month_from_dialog")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = kalpeColors.danger)
                                Spacer(Modifier.width(6.dp))
                                Text("Borrar Mes Planificado ($cleanYm)", color = kalpeColors.danger)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onGenerate(cleanYm, existingInMonthCount > 0) },
                enabled = validYm && activeServicesCount > 0,
                modifier = Modifier.testTag("confirm_generate_schedule_button")
            ) {
                Text(if (existingInMonthCount > 0) "Sobrescribir Mes" else "Generar Visitas")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

/**
 * Editable Maintenance Technicians Manager Dialog (add from Workers OR External manual, weekdays availability, B&W symbol, active, delete).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TechniciansManagerDialog(
    technicians: List<MachineryTechnician>,
    workers: List<Worker> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        fullName: String,
        phone: String,
        specialty: String,
        zone: String,
        active: Boolean,
        availableWeekdays: List<Int>,
        allowWeekends: Boolean,
        printSymbol: String
    ) -> Unit,
    onDelete: (String) -> Unit
) {
    val weekdayLabels = remember {
        listOf(1 to "Lun", 2 to "Mar", 3 to "Mié", 4 to "Jue", 5 to "Vie", 6 to "Sáb", 7 to "Dom")
    }
    val activeWorkers = remember(workers) {
        workers.filter { it.isActive() }.distinctBy { it.fullName.trim().uppercase() }.sortedBy { it.fullName }
    }
    var editingId by remember { mutableStateOf<String?>(null) }
    var useFromWorkers by remember { mutableStateOf(false) }
    var workerMenuOpen by remember { mutableStateOf(false) }
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var specialty by remember { mutableStateOf("Mantenimiento Preventivo y Correctivo") }
    var zone by remember { mutableStateOf("") }
    var active by remember { mutableStateOf(true) }
    var availableWeekdays by remember { mutableStateOf(listOf(1, 2, 3, 4, 5)) }
    var allowWeekends by remember { mutableStateOf(false) }
    var printSymbol by remember { mutableStateOf(MachineryTechnician.PRINT_SYMBOLS.first()) }
    var showForm by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gestión de Técnicos de Maquinaria") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Agrega técnicos desde tu nómina de Trabajadores o de forma manual (externos) y marca los días de la semana disponibles para cada uno.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!showForm) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (activeWorkers.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    editingId = null
                                    useFromWorkers = true
                                    fullName = ""
                                    phone = ""
                                    specialty = "Mantenimiento Preventivo y Correctivo"
                                    zone = ""
                                    active = true
                                    availableWeekdays = listOf(1, 2, 3, 4, 5)
                                    allowWeekends = false
                                    printSymbol = MachineryTechnician.PRINT_SYMBOLS[technicians.size % MachineryTechnician.PRINT_SYMBOLS.size]
                                    showForm = true
                                },
                                modifier = Modifier.weight(1f).testTag("add_technician_from_worker_button")
                            ) {
                                Text("Desde Trabajador", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Button(
                            onClick = {
                                editingId = null
                                useFromWorkers = false
                                fullName = ""
                                phone = ""
                                specialty = "Mantenimiento Preventivo y Correctivo"
                                zone = ""
                                active = true
                                availableWeekdays = listOf(1, 2, 3, 4, 5)
                                allowWeekends = false
                                printSymbol = MachineryTechnician.PRINT_SYMBOLS[technicians.size % MachineryTechnician.PRINT_SYMBOLS.size]
                                showForm = true
                            },
                            modifier = Modifier.weight(1f).testTag("add_technician_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Externo / Manual", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    if (technicians.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = kalpeColors.navyContainer.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "No hay técnicos registrados aún. Agrega técnicos desde Trabajadores o manualmente como Externo y selecciona sus días disponibles.",
                                style = MaterialTheme.typography.bodySmall,
                                color = kalpeColors.navy,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else {
                        technicians.forEach { tech ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "${tech.printSymbol}  ${tech.fullName}" + if (!tech.active) " (Inactivo)" else "",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Días: ${tech.formattedWeekdays()} • ${if (tech.allowWeekends) "Incl. Fin de Semana" else "Sin Fines de Semana"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = kalpeColors.slate
                                        )
                                        val meta = listOfNotNull(
                                            tech.specialty.takeIf { it.isNotBlank() },
                                            tech.phone.takeIf { it.isNotBlank() },
                                            tech.notes.takeIf { it.isNotBlank() }
                                        ).joinToString(" • ")
                                        if (meta.isNotBlank()) {
                                            Text(
                                                text = meta,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Row {
                                        IconButton(onClick = {
                                            editingId = tech.id
                                            useFromWorkers = false
                                            fullName = tech.fullName
                                            phone = tech.phone
                                            specialty = tech.specialty
                                            zone = tech.notes
                                            active = tech.active
                                            availableWeekdays = tech.effectiveWeekdays()
                                            allowWeekends = tech.allowWeekends || availableWeekdays.any { it == 6 || it == 7 }
                                            printSymbol = tech.printSymbol.ifBlank { MachineryTechnician.PRINT_SYMBOLS.first() }
                                            showForm = true
                                        }) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "Editar técnico", tint = kalpeColors.navy)
                                        }
                                        IconButton(onClick = { onDelete(tech.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar técnico", tint = kalpeColors.danger)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    HorizontalDivider()
                    Text(
                        if (editingId == null) "Nuevo Técnico" else "Editar Técnico",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    if (editingId == null && activeWorkers.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = useFromWorkers,
                                onClick = { useFromWorkers = true },
                                label = { Text("Desde Trabajadores") }
                            )
                            FilterChip(
                                selected = !useFromWorkers,
                                onClick = { useFromWorkers = false },
                                label = { Text("Externo (Manual)") }
                            )
                        }
                    }

                    if (useFromWorkers && activeWorkers.isNotEmpty()) {
                        var workerSearch by remember { mutableStateOf("") }
                        val matchedWorkers = remember(activeWorkers, workerSearch) {
                            activeWorkers.filter {
                                com.kalpe.app.data.util.SearchUtils.matchesNormalized(
                                    workerSearch,
                                    it.fullName,
                                    it.cedula,
                                    it.role,
                                    it.workCenter,
                                    it.companyName
                                )
                            }
                        }
                        OutlinedTextField(
                            value = workerSearch,
                            onValueChange = {
                                workerSearch = it
                                if (!workerMenuOpen && it.isNotBlank()) workerMenuOpen = true
                            },
                            label = { Text("Buscar trabajador...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = { workerMenuOpen = true },
                            modifier = Modifier.fillMaxWidth().testTag("pick_worker_for_tech_button")
                        ) {
                            Text(
                                text = fullName.ifBlank { "Seleccionar Trabajador Activo (${matchedWorkers.size})..." },
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(expanded = workerMenuOpen, onDismissRequest = { workerMenuOpen = false }) {
                            matchedWorkers.take(40).forEach { w ->
                                DropdownMenuItem(
                                    text = { Text("${w.fullName} • ${w.role.ifBlank { w.companyName }}") },
                                    onClick = {
                                        fullName = w.fullName
                                        if (w.role.isNotBlank()) specialty = w.role
                                        if (w.workCenter.isNotBlank()) zone = w.workCenter
                                        workerMenuOpen = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("Nombre Completo *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("technician_name_input")
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Teléfono") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = specialty,
                        onValueChange = { specialty = it },
                        label = { Text("Especialidad") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = zone,
                        onValueChange = { zone = it },
                        label = { Text("Sedes / Taller / Tipo (Interno o Externo)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Días Disponibles del Técnico:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        weekdayLabels.forEach { (dayInt, dayLabel) ->
                            val selected = dayInt in availableWeekdays
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = if (dayInt in availableWeekdays) {
                                        (availableWeekdays - dayInt).ifEmpty { listOf(dayInt) }
                                    } else {
                                        (availableWeekdays + dayInt).distinct().sorted()
                                    }
                                    availableWeekdays = next
                                    allowWeekends = next.any { it == 6 || it == 7 }
                                },
                                label = { Text(dayLabel) },
                                modifier = Modifier.testTag("technician_weekday_$dayInt")
                            )
                        }
                    }
                    Text(
                        text = "Marca arriba los días específicos de la semana en que atiende.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Permitir Fines de Semana (Sáb/Dom)", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Actívalo si también atiende sábados o domingos.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = allowWeekends,
                            onCheckedChange = { enabled ->
                                allowWeekends = enabled
                                availableWeekdays = if (enabled) {
                                    (availableWeekdays + 6).distinct().sorted()
                                } else {
                                    availableWeekdays.filter { it in 1..5 }.ifEmpty { listOf(1, 2, 3, 4, 5) }
                                }
                            },
                            modifier = Modifier.testTag("technician_allow_weekends_switch")
                        )
                    }

                    Text("Símbolo en Calendario e Impresión B/N:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MachineryTechnician.PRINT_SYMBOLS.forEachIndexed { idx, sym ->
                            FilterChip(
                                selected = printSymbol == sym,
                                onClick = { printSymbol = sym },
                                label = { Text(sym, style = MaterialTheme.typography.titleSmall) },
                                modifier = Modifier.testTag("technician_symbol_$idx")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Técnico Activo", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showForm = false }) { Text("Volver") }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val sanitizedDays = availableWeekdays
                                    .filter { it in 1..7 }
                                    .distinct()
                                    .sorted()
                                    .ifEmpty { listOf(1, 2, 3, 4, 5) }
                                val finalAllowWeekends = allowWeekends || sanitizedDays.any { it == 6 || it == 7 }
                                onSave(
                                    editingId,
                                    fullName.trim(),
                                    phone.trim(),
                                    specialty.trim(),
                                    zone.trim(),
                                    active,
                                    sanitizedDays,
                                    finalAllowWeekends,
                                    printSymbol
                                )
                                showForm = false
                            },
                            enabled = fullName.trim().length >= 3,
                            modifier = Modifier.testTag("save_technician_button")
                        ) {
                            Text("Guardar Técnico")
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

