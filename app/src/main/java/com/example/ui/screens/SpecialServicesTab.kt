package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AssignmentReturn
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.TrendingUp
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.PrecisionManufacturing
import com.example.data.model.Company
import com.example.data.model.DeliveryNote
import com.example.data.model.DeliveryNoteType
import com.example.data.model.MachineryAsset
import com.example.data.model.MachineryStatus
import com.example.data.model.SpecialService
import com.example.data.model.SpecialServiceStatus
import com.example.ui.components.ErpEmptyState
import com.example.ui.components.KpiCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBs
import com.example.ui.components.formatUsd
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NavyPrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SpecialServicesTabContent(
    services: List<SpecialService>,
    bcvRate: Double,
    onEditService: (SpecialService) -> Unit,
    onUpdateStatus: (String, SpecialServiceStatus) -> Unit,
    onDeleteService: (String) -> Unit,
    onDispatchForService: (SpecialService) -> Unit,
    onReturnForService: (SpecialService) -> Unit,
    linkedNotes: List<DeliveryNote> = emptyList()
) {
    var statusFilter by remember { mutableStateOf<SpecialServiceStatus?>(null) }

    val filtered = remember(services, statusFilter) {
        services.filter { svc -> statusFilter == null || svc.statusEnum() == statusFilter }
    }
    val activeCount = services.count {
        it.statusEnum() in listOf(SpecialServiceStatus.COTIZADO, SpecialServiceStatus.PROGRAMADO, SpecialServiceStatus.EN_EJECUCION)
    }
    val totalBilledUsd = services.filter { it.statusEnum() != SpecialServiceStatus.CANCELADO }.sumOf { it.billedAmountUsd }
    val totalMarginUsd = services.filter { it.statusEnum() != SpecialServiceStatus.CANCELADO }.sumOf { it.estimatedMarginUsd() }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = statusFilter == null,
                    onClick = { statusFilter = null },
                    label = { Text("Todos (${services.size})") }
                )
            }
            items(SpecialServiceStatus.entries) { st ->
                FilterChip(
                    selected = statusFilter == st,
                    onClick = { statusFilter = st },
                    label = { Text(st.label) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiCard(
                        title = "Servicios Activos",
                        value = activeCount.toString(),
                        subtitle = "${services.size} registrados (no fijos)",
                        icon = Icons.Rounded.Handyman,
                        accentColor = CyanSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Facturación / Margen",
                        value = formatUsd(totalBilledUsd),
                        subtitle = "Margen est.: ${formatUsd(totalMarginUsd)}",
                        icon = Icons.Rounded.TrendingUp,
                        accentColor = EmeraldSuccess,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (filtered.isEmpty()) {
                item {
                    ErpEmptyState(
                        icon = Icons.Rounded.Handyman,
                        title = "Sin Servicios Especiales",
                        subtitle = "Registra aquí trabajos eventuales o no fijos (limpiezas profundas, fumigaciones, eventos o clientes puntuales) y despacha o retorna insumos directamente."
                    )
                }
            } else {
                items(filtered, key = { it.id }) { svc ->
                    val svcNotes = remember(linkedNotes, svc.id, svc.serviceCode) {
                        linkedNotes.filter { note ->
                            !note.voided() && (
                                note.specialServiceId == svc.id ||
                                    (svc.serviceCode.isNotBlank() && note.specialServiceCode.equals(svc.serviceCode, ignoreCase = true))
                                )
                        }
                    }
                    SpecialServiceCard(
                        service = svc,
                        bcvRate = bcvRate,
                        correlatedNotes = svcNotes,
                        onEdit = { onEditService(svc) },
                        onUpdateStatus = { newStatus -> onUpdateStatus(svc.id, newStatus) },
                        onDelete = { onDeleteService(svc.id) },
                        onDispatch = { onDispatchForService(svc) },
                        onReturn = { onReturnForService(svc) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SpecialServiceCard(
    service: SpecialService,
    bcvRate: Double,
    correlatedNotes: List<DeliveryNote>,
    onEdit: () -> Unit,
    onUpdateStatus: (SpecialServiceStatus) -> Unit,
    onDelete: () -> Unit,
    onDispatch: () -> Unit,
    onReturn: () -> Unit
) {
    val status = service.statusEnum()
    val (pillBg, pillFg) = when (status) {
        SpecialServiceStatus.COTIZADO -> AmberContainer to AmberTertiary
        SpecialServiceStatus.PROGRAMADO -> CyanContainer to CyanSecondary
        SpecialServiceStatus.EN_EJECUCION -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
        SpecialServiceStatus.COMPLETADO, SpecialServiceStatus.FACTURADO -> EmeraldContainer to EmeraldSuccess
        SpecialServiceStatus.CANCELADO -> CrimsonContainer to CrimsonDanger
    }
    var statusMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(service.serviceCode, style = MaterialTheme.typography.labelMedium, color = NavyPrimary, fontWeight = FontWeight.Bold)
                    StatusPill("No Fijo", AmberContainer, AmberTertiary)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(status.label, pillBg, pillFg)
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Editar servicio especial", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar servicio", tint = CrimsonDanger, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(service.clientName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(service.serviceDescription, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(4.dp))
            Text(
                text = buildString {
                    if (service.siteLocation.isNotBlank()) append("Sitio: ${service.siteLocation}")
                    if (service.scheduledDate.isNotBlank()) {
                        if (isNotEmpty()) append(" • ")
                        append("Fecha: ${service.scheduledDate}")
                    }
                    if (service.supervisorName.isNotBlank()) {
                        if (isNotEmpty()) append(" • ")
                        append("Sup.: ${service.supervisorName}")
                    }
                }.ifBlank { "Servicio eventual" },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (service.assignedMachinerySummary.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = EmeraldContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.PrecisionManufacturing, contentDescription = null, tint = EmeraldSuccess, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Maquinaria operativa asignada: ${service.assignedMachinerySummary}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldSuccess,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Costo Est.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatUsd(service.estimatedCostUsd), style = MaterialTheme.typography.labelLarge)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Facturado", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatUsd(service.billedAmountUsd), style = MaterialTheme.typography.labelLarge, color = NavyPrimary)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Margen Est.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val margin = service.estimatedMarginUsd()
                        Text(
                            text = "${formatUsd(margin)} (${formatBs(service.billedAmountUsd, bcvRate)})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (margin >= 0.0) EmeraldSuccess else CrimsonDanger
                        )
                    }
                }
            }

            if (correlatedNotes.isNotEmpty()) {
                val dispatches = correlatedNotes.count { it.noteTypeEnum() == DeliveryNoteType.ENTREGA }
                val returns = correlatedNotes.count { it.noteTypeEnum() == DeliveryNoteType.RETORNO }
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = CyanContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Notas correlacionadas: $dispatches entregas • $returns retornos",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = NavyPrimary
                        )
                        correlatedNotes.take(4).forEach { note ->
                            val parsed = note.parsedItems()
                            val itemSummary = parsed.joinToString(", ") {
                                "${it.description.ifBlank { it.sku }} (x${it.quantity.toInt().takeIf { q -> q.toDouble() == it.quantity } ?: it.quantity})"
                            }
                            Text(
                                text = "• ${note.controlNumber} (${note.noteTypeEnum().label}): ${itemSummary.ifBlank { "${parsed.size} ítems" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onDispatch,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("special_service_dispatch_${service.id}")
                ) {
                    Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Despachar NE")
                }
                OutlinedButton(
                    onClick = onReturn,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("special_service_return_${service.id}")
                ) {
                    Icon(Icons.Rounded.AssignmentReturn, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Retornar NR")
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = { statusMenuExpanded = true }) {
                    Text("Cambiar Estado (${status.label})")
                }
                DropdownMenu(expanded = statusMenuExpanded, onDismissRequest = { statusMenuExpanded = false }) {
                    SpecialServiceStatus.entries.forEach { st ->
                        DropdownMenuItem(
                            text = { Text(st.label) },
                            onClick = {
                                statusMenuExpanded = false
                                onUpdateStatus(st)
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpecialServiceEditorDialog(
    company: Company,
    existing: SpecialService?,
    existingCount: Int,
    availableMachinery: List<MachineryAsset> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        serviceCode: String,
        clientName: String,
        siteLocation: String,
        serviceDescription: String,
        scheduledDate: String,
        supervisorName: String,
        estimatedCostUsd: Double,
        billedAmountUsd: Double,
        status: SpecialServiceStatus,
        notes: String,
        assignedMachineryIds: List<String>,
        assignedMachinerySummary: String
    ) -> Unit
) {
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val codePrefix = company.shortName.filter { it.isLetterOrDigit() }.take(3).uppercase(Locale.ROOT).ifBlank { "ERP" }
    var serviceCode by remember {
        mutableStateOf(
            existing?.serviceCode?.ifBlank { String.format(Locale.US, "SE-%s-2026-%04d", codePrefix, existingCount + 1) }
                ?: String.format(Locale.US, "SE-%s-2026-%04d", codePrefix, existingCount + 1)
        )
    }
    var clientName by remember { mutableStateOf(existing?.clientName ?: "") }
    var siteLocation by remember { mutableStateOf(existing?.siteLocation ?: "") }
    var serviceDescription by remember { mutableStateOf(existing?.serviceDescription ?: "") }
    var scheduledDate by remember { mutableStateOf(existing?.scheduledDate?.ifBlank { today } ?: today) }
    var supervisorName by remember { mutableStateOf(existing?.supervisorName ?: "") }
    var costText by remember { mutableStateOf(existing?.estimatedCostUsd?.takeIf { it > 0.0 }?.toString() ?: "") }
    var billedText by remember { mutableStateOf(existing?.billedAmountUsd?.takeIf { it > 0.0 }?.toString() ?: "") }
    var status by remember { mutableStateOf(existing?.statusEnum() ?: SpecialServiceStatus.PROGRAMADO) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var selectedMachineryIds by remember { mutableStateOf(existing?.assignedMachineryIds?.toSet() ?: emptySet()) }

    val operativeWarehouseMachinery = remember(availableMachinery) {
        val inBase = availableMachinery.filter { a ->
            a.statusEnum() == MachineryStatus.OPERATIVA && (
                a.currentLocation.contains("ALMACEN", ignoreCase = true) ||
                    a.currentLocation.contains("TALLER", ignoreCase = true) ||
                    a.currentLocation.contains("MISAEL", ignoreCase = true) ||
                    a.currentLocation.contains("MIRANDA", ignoreCase = true)
                )
        }
        inBase.ifEmpty { availableMachinery.filter { it.statusEnum() == MachineryStatus.OPERATIVA } }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nuevo Servicio Especial (No Fijo)" else "Editar Servicio Especial") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = serviceCode,
                    onValueChange = { serviceCode = it },
                    label = { Text("Código Servicio Especial") },
                    singleLine = true,
                    enabled = existing == null,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = clientName,
                    onValueChange = { clientName = it },
                    label = { Text("Cliente Eventual / Empresa *") },
                    placeholder = { Text("Ej. Hotel Altamira / Evento Corporativo") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("special_service_client_input")
                )
                OutlinedTextField(
                    value = siteLocation,
                    onValueChange = { siteLocation = it },
                    label = { Text("Ubicación / Sitio de Ejecución") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = serviceDescription,
                    onValueChange = { serviceDescription = it },
                    label = { Text("Descripción del Trabajo Especial *") },
                    placeholder = { Text("Ej. Limpieza profunda post-obra, desinfección, cristalizado") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("special_service_desc_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = scheduledDate,
                        onValueChange = { scheduledDate = it },
                        label = { Text("Fecha") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = supervisorName,
                        onValueChange = { supervisorName = it },
                        label = { Text("Supervisor") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = costText,
                        onValueChange = { costText = it },
                        label = { Text("Costo Est. USD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = billedText,
                        onValueChange = { billedText = it },
                        label = { Text("Facturación USD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                HorizontalDivider()
                Text("Estado del Servicio:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SpecialServiceStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st.label) }
                        )
                    }
                }
                HorizontalDivider()
                Text(
                    "Maquinarias Operativas (Almacén MANSERCA / Taller Misael):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (operativeWarehouseMachinery.isEmpty()) {
                    Text(
                        "No hay maquinarias operativas disponibles en Almacén o Taller para esta empresa.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        operativeWarehouseMachinery.forEach { asset ->
                            val isSelected = asset.id in selectedMachineryIds
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedMachineryIds = if (isSelected) {
                                        selectedMachineryIds - asset.id
                                    } else {
                                        selectedMachineryIds + asset.id
                                    }
                                },
                                label = { Text("${asset.code} • ${asset.description.take(18)} (${asset.currentLocation.take(12)})") }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones / Recursos requeridos") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chosen = availableMachinery.filter { it.id in selectedMachineryIds }
                    val summary = chosen.joinToString(", ") { "${it.code} (${it.description})" }
                    onSave(
                        existing?.id,
                        serviceCode,
                        clientName,
                        siteLocation,
                        serviceDescription,
                        scheduledDate,
                        supervisorName,
                        costText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                        billedText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                        status,
                        notes,
                        chosen.map { it.id },
                        summary
                    )
                },
                enabled = clientName.trim().length >= 2 && serviceDescription.trim().length >= 2,
                modifier = Modifier.testTag("save_special_service_button")
            ) {
                Text("Guardar Servicio")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
