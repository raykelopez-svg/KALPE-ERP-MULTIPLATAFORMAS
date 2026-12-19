package com.kalpe.app.ui.screens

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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AssignmentReturn
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PrecisionManufacturing
import androidx.compose.material.icons.rounded.Recycling
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SupervisorAccount
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.kalpe.app.data.model.AssignedWorkerRef
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.DeliveryNote
import com.kalpe.app.data.model.DeliveryNoteType
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.MachineryAsset
import com.kalpe.app.data.model.MachineryStatus
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.SalesOpportunity
import com.kalpe.app.data.model.SpecialInventoryStatus
import com.kalpe.app.data.model.SpecialService
import com.kalpe.app.data.model.SpecialServiceInventoryItem
import com.kalpe.app.data.model.SpecialServiceStatus
import com.kalpe.app.data.model.Worker
import com.kalpe.app.data.util.GeoDistanceHelper
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.KpiCard
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatBs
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
import com.kalpe.app.ui.theme.NavyPrimary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val SPECIAL_TRANSPORT_MODALITIES = listOf(
    "Vehículo Propio",
    "En Ruta Asignada",
    "Flete Externo",
    "Retiro en Almacén"
)

private fun computeSpecialEndDateIso(startIso: String, durationDays: Int): String {
    val safeDays = durationDays.coerceIn(1, 3650)
    return runCatching {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val start = sdf.parse(startIso.take(10)) ?: Date()
        val cal = Calendar.getInstance().apply {
            time = start
            add(Calendar.DAY_OF_MONTH, (safeDays - 1).coerceAtLeast(0))
        }
        sdf.format(cal.time)
    }.getOrElse { startIso }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpecialServicesTabContent(
    companyId: String = "",
    services: List<SpecialService>,
    specialInventory: List<SpecialServiceInventoryItem> = emptyList(),
    bcvRate: Double,
    workers: List<Worker> = emptyList(),
    onEditService: (SpecialService) -> Unit,
    onUpdateStatus: (String, SpecialServiceStatus) -> Unit,
    onDeleteService: (String) -> Unit,
    onDispatchForService: (SpecialService) -> Unit,
    onReturnForService: (SpecialService) -> Unit,
    onReconcileReturn: (
        serviceId: String,
        returnedItems: List<ErpLineItem>,
        missingObservation: String,
        markCompleted: Boolean
    ) -> Unit = { _, _, _, _ -> },
    onSaveSpecialInventoryItem: (
        existingId: String?,
        companyId: String,
        code: String,
        name: String,
        category: String,
        uom: String,
        totalQuantity: Double,
        availableQuantity: Double,
        unitValueUsd: Double,
        conditionStatus: SpecialInventoryStatus,
        notes: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> },
    onDeleteSpecialInventoryItem: (String) -> Unit = {},
    onOpenReturnableInCatalogs: () -> Unit = {},
    linkedNotes: List<DeliveryNote> = emptyList(),
    company: Company? = null
) {
    val context = LocalContext.current
    var statusFilter by remember { mutableStateOf<SpecialServiceStatus?>(null) }
    var servicesSearchQuery by remember { mutableStateOf("") }
    var reconcileTarget by remember { mutableStateOf<SpecialService?>(null) }
    var previewPdfService by remember { mutableStateOf<SpecialService?>(null) }
    val todayIso = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }

    val filtered = remember(services, statusFilter, servicesSearchQuery) {
        services.filter { svc ->
            val stOk = statusFilter == null || svc.statusEnum() == statusFilter
            if (!stOk) return@filter false
            if (servicesSearchQuery.isBlank()) return@filter true
            val workerTokens = svc.parsedWorkers().flatMap { listOf(it.workerName, it.workerCedula) }
            val itemTokens = svc.parsedDispatchedItems().flatMap { listOf(it.sku, it.description) }
            SearchUtils.matchesNormalized(
                servicesSearchQuery,
                svc.serviceCode,
                svc.clientName,
                svc.serviceDescription,
                svc.siteLocation,
                svc.supervisorName,
                svc.assignedMachinerySummary,
                svc.transportModality,
                *(workerTokens + itemTokens).toTypedArray()
            )
        }
    }
    val activeCount = services.count {
        it.statusEnum() in listOf(
            SpecialServiceStatus.COTIZADO,
            SpecialServiceStatus.PROGRAMADO,
            SpecialServiceStatus.EN_EJECUCION
        )
    }
    val completedCount = services.count {
        it.statusEnum() in listOf(SpecialServiceStatus.COMPLETADO, SpecialServiceStatus.FACTURADO)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
                value = servicesSearchQuery,
                onValueChange = { servicesSearchQuery = it },
                label = { Text("Buscar servicio especial (código, cliente, supervisor, material...)") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (servicesSearchQuery.isNotBlank()) {
                        IconButton(onClick = { servicesSearchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("special_services_search_input")
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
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
                            title = "En Ejecución / Prog.",
                            value = activeCount.toString(),
                            subtitle = "${services.size} registrados (pestaña aparte)",
                            icon = Icons.Rounded.Handyman,
                            accentColor = CyanSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        KpiCard(
                            title = "Culminados",
                            value = completedCount.toString(),
                            subtitle = "Retornos conciliados",
                            icon = Icons.Rounded.TrendingUp,
                            accentColor = EmeraldSuccess,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Compact read-only Inventario Retornable summary redirecting to Catálogos -> Inv. Retornable
                item {
                    val availCount = specialInventory.count { it.statusEnum() == SpecialInventoryStatus.DISPONIBLE && it.availableQuantity > 0.0 }
                    val inSvcCount = specialInventory.count { it.inServiceQuantity() > 0.0 || it.statusEnum() == SpecialInventoryStatus.EN_SERVICIO }
                    val reviewCount = specialInventory.count { it.statusEnum() == SpecialInventoryStatus.EN_REVISION }
                    Surface(
                        onClick = onOpenReturnableInCatalogs,
                        shape = RoundedCornerShape(14.dp),
                        color = CyanContainer.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().testTag("special_pool_summary_banner")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Rounded.Recycling, contentDescription = null, tint = CyanSecondary, modifier = Modifier.size(18.dp))
                                    Text("Inv. Retornable (${specialInventory.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = NavyPrimary)
                                }
                                Text("Abrir en Catálogos →", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = CyanSecondary)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusPill("Disponible: $availCount", EmeraldContainer, EmeraldSuccess)
                                StatusPill("En Serv.: $inSvcCount", CyanContainer, NavyPrimary)
                                StatusPill("Revisión: $reviewCount", AmberContainer, AmberTertiary)
                            }
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item {
                        ErpEmptyState(
                            icon = Icons.Rounded.Handyman,
                            title = "Sin Servicios Especiales",
                            subtitle = "Crea trabajos especiales con productos, materiales retornables, maquinaria, trabajadores, supervisores, ruta y control de retornos en tiempo real."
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
                            todayIso = todayIso,
                            bcvRate = bcvRate,
                            correlatedNotes = svcNotes,
                            onEdit = { onEditService(svc) },
                            onUpdateStatus = { newStatus -> onUpdateStatus(svc.id, newStatus) },
                            onDelete = { onDeleteService(svc.id) },
                            onDispatch = { onDispatchForService(svc) },
                            onReturn = { reconcileTarget = svc },
                            onReconcile = { reconcileTarget = svc },
                            onPreviewPdf = if (company != null) { { previewPdfService = svc } } else null
                        )
                    }
                }
            }
    }

    val targetReconcile = reconcileTarget
    if (targetReconcile != null) {
        val svcNotes = linkedNotes.filter { note ->
            !note.voided() && (
                note.specialServiceId == targetReconcile.id ||
                    (targetReconcile.serviceCode.isNotBlank() && note.specialServiceCode.equals(targetReconcile.serviceCode, ignoreCase = true))
                )
        }
        SpecialServiceReturnReconcileDialog(
            service = targetReconcile,
            correlatedNotes = svcNotes,
            onDismiss = { reconcileTarget = null },
            onConfirm = { returnedItems, missingObs, markCompleted ->
                onReconcileReturn(targetReconcile.id, returnedItems, missingObs, markCompleted)
                reconcileTarget = null
            }
        )
    }

    val pdfSvc = previewPdfService
    if (pdfSvc != null && company != null) {
        com.kalpe.app.ui.components.PdfPreviewDialog(
            documentTitle = "Servicio Especial ${pdfSvc.serviceCode}",
            fileName = "${pdfSvc.serviceCode.ifBlank { "SE" }}.pdf",
            shareSubject = "Acta de Servicio Especial ${pdfSvc.serviceCode}",
            initialShowPrices = false,
            buildPdfWithPricing = { overrides, includePrices ->
                com.kalpe.app.data.pdf.ErpPdfGenerator.buildSpecialServicePdf(
                    company = company,
                    service = pdfSvc,
                    bcvRate = bcvRate,
                    showPrices = includePrices,
                    context = context,
                    overrides = overrides
                )
            },
            onNotify = { /* handled in dialog */ },
            onDismiss = { previewPdfService = null }
        )
    }
}

@Composable
private fun SpecialInventoryItemCard(
    item: SpecialServiceInventoryItem,
    bcvRate: Double,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val st = item.statusEnum()
    val (bg, fg) = when (st) {
        SpecialInventoryStatus.DISPONIBLE -> EmeraldContainer to EmeraldSuccess
        SpecialInventoryStatus.EN_SERVICIO -> CyanContainer to CyanSecondary
        SpecialInventoryStatus.EN_REVISION -> AmberContainer to AmberTertiary
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(item.code, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = NavyPrimary)
                    StatusPill(st.label, bg, fg)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Editar material retornable", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar material retornable", tint = CrimsonDanger, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Text(item.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                text = "Categoría: ${item.category} • Unidad: ${item.uom}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Disponible: ${formatQty(item.availableQuantity)} / ${formatQty(item.totalQuantity)} ${item.uom}" +
                        if (item.inServiceQuantity() > 0.0) " (En serv.: ${formatQty(item.inServiceQuantity())})" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (item.availableQuantity > 0.0) EmeraldSuccess else AmberTertiary,
                    fontWeight = FontWeight.SemiBold
                )
                if (item.unitValueUsd > 0.0) {
                    Text(
                        text = "${formatUsd(item.unitValueUsd)} (${formatBs(item.unitValueUsd, bcvRate)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (item.notes.isNotBlank()) {
                Text(item.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpecialInventoryItemDialog(
    existing: SpecialServiceInventoryItem?,
    existingCount: Int,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        code: String,
        name: String,
        category: String,
        uom: String,
        totalQuantity: Double,
        availableQuantity: Double,
        unitValueUsd: Double,
        conditionStatus: SpecialInventoryStatus,
        notes: String
    ) -> Unit
) {
    var code by remember {
        mutableStateOf(
            existing?.code?.ifBlank { String.format(Locale.US, "RET-%04d", existingCount + 1) }
                ?: String.format(Locale.US, "RET-%04d", existingCount + 1)
        )
    }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var category by remember { mutableStateOf(existing?.category?.ifBlank { "Equipos y Materiales" } ?: "Equipos y Materiales") }
    var uom by remember { mutableStateOf(existing?.uom?.ifBlank { "UND" } ?: "UND") }
    var totalQtyText by remember { mutableStateOf(existing?.totalQuantity?.let { formatQty(it) } ?: "1") }
    var availQtyText by remember { mutableStateOf(existing?.availableQuantity?.let { formatQty(it) } ?: "1") }
    var unitValText by remember { mutableStateOf(existing?.unitValueUsd?.takeIf { it > 0.0 }?.toString() ?: "") }
    var conditionStatus by remember { mutableStateOf(existing?.statusEnum() ?: SpecialInventoryStatus.DISPONIBLE) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nuevo Material Retornable" else "Editar Material Retornable") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Código *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre del material o equipo reutilizable *") },
                    placeholder = { Text("Ej. Extensión eléctrica 25m / Escalera aluminio") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("special_inventory_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Categoría") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                    OutlinedTextField(
                        value = uom,
                        onValueChange = { uom = it },
                        label = { Text("Unidad") },
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = totalQtyText,
                        onValueChange = { txt ->
                            totalQtyText = txt
                            if (existing == null) availQtyText = txt
                        },
                        label = { Text("Cant. Total *") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = availQtyText,
                        onValueChange = { availQtyText = it },
                        label = { Text("Disponible *") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = unitValText,
                    onValueChange = { unitValText = it },
                    label = { Text("Valor Unitario Referencial (USD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Estado Operativo:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SpecialInventoryStatus.entries.forEach { st ->
                        FilterChip(
                            selected = conditionStatus == st,
                            onClick = { conditionStatus = st },
                            label = { Text(st.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones / Condiciones de retorno") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val totalQ = totalQtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
            val availQ = (availQtyText.replace(',', '.').toDoubleOrNull() ?: totalQ).coerceIn(0.0, totalQ.coerceAtLeast(0.0))
            Button(
                onClick = {
                    onSave(
                        existing?.id,
                        code,
                        name,
                        category,
                        uom,
                        totalQ,
                        availQ,
                        unitValText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                        conditionStatus,
                        notes
                    )
                },
                enabled = name.trim().length >= 2 && totalQ >= 0.0,
                modifier = Modifier.testTag("save_special_inventory_item_button")
            ) {
                Text("Guardar Material")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpecialServiceCard(
    service: SpecialService,
    todayIso: String,
    bcvRate: Double,
    correlatedNotes: List<DeliveryNote>,
    onEdit: () -> Unit,
    onUpdateStatus: (SpecialServiceStatus) -> Unit,
    onDelete: () -> Unit,
    onDispatch: () -> Unit,
    onReturn: () -> Unit,
    onReconcile: () -> Unit,
    onPreviewPdf: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val status = service.statusEnum()
    val (pillBg, pillFg) = when (status) {
        SpecialServiceStatus.COTIZADO -> AmberContainer to AmberTertiary
        SpecialServiceStatus.PROGRAMADO -> CyanContainer to CyanSecondary
        SpecialServiceStatus.EN_EJECUCION -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
        SpecialServiceStatus.COMPLETADO, SpecialServiceStatus.FACTURADO -> EmeraldContainer to EmeraldSuccess
        SpecialServiceStatus.CANCELADO -> CrimsonContainer to CrimsonDanger
    }
    val remainingDays = service.remainingDaysFrom(todayIso)
    val countdownText = service.countdownLabel(todayIso)
    val (cntBg, cntFg) = when {
        status == SpecialServiceStatus.COMPLETADO || status == SpecialServiceStatus.FACTURADO -> EmeraldContainer to EmeraldSuccess
        status == SpecialServiceStatus.CANCELADO -> CrimsonContainer to CrimsonDanger
        remainingDays != null && remainingDays <= 0 -> CrimsonContainer to CrimsonDanger
        remainingDays != null && remainingDays <= 2 -> AmberContainer to AmberTertiary
        else -> CyanContainer to CyanSecondary
    }
    var statusMenuExpanded by remember { mutableStateOf(false) }

    val workersList = service.parsedWorkers()
    val dispatched = remember(service, correlatedNotes) {
        val stored = service.parsedDispatchedItems()
        if (stored.isNotEmpty()) stored
        else mergeNoteLineItems(correlatedNotes.filter { !it.isReturnNote() })
    }
    val returned = remember(service, correlatedNotes) {
        val stored = service.parsedReturnedItems()
        if (stored.isNotEmpty()) stored
        else mergeNoteLineItems(correlatedNotes.filter { it.isReturnNote() })
    }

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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        service.serviceCode,
                        style = MaterialTheme.typography.labelMedium,
                        color = NavyPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    StatusPill(countdownText, cntBg, cntFg)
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

            if (service.linkedSalesCode.isNotBlank() || service.transportModality.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (service.linkedSalesCode.isNotBlank()) {
                        StatusPill("Venta: ${service.linkedSalesCode}", EmeraldContainer, EmeraldSuccess)
                    }
                    if (service.transportModality.isNotBlank()) {
                        StatusPill("Ruta: ${service.transportModality}", CyanContainer, NavyPrimary)
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(service.clientName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(service.serviceDescription, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(4.dp))

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = buildString {
                        if (service.scheduledDate.isNotBlank()) append("Inicio: ${service.scheduledDate}")
                        if (service.endDate.isNotBlank()) append(" → Fin: ${service.endDate}")
                        append(" (${service.durationDays.coerceAtLeast(1)} día(s))")
                        if (service.supervisorName.isNotBlank()) append(" • Sup.: ${service.supervisorName}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (service.siteLocation.isNotBlank() || service.siteMapsUrl.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sitio: ${service.siteLocation.ifBlank { "Pin Google Maps" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    OutlinedButton(
                        onClick = {
                            GeoDistanceHelper.openGoogleMapsLocation(
                                context = context,
                                mapsUrl = service.siteMapsUrl,
                                address = service.siteLocation,
                                lat = service.siteLatitude,
                                lng = service.siteLongitude
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("special_service_maps_${service.id}")
                    ) {
                        Icon(Icons.Rounded.Map, contentDescription = "Ver en Google Maps", modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ver en Maps", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (workersList.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(15.dp), tint = CyanSecondary)
                    Text(
                        text = "Trabajadores (${workersList.size}): " + workersList.joinToString(", ") {
                            if (it.workerCedula.isNotBlank()) "${it.workerName} (${it.workerCedula})" else it.workerName
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = NavyPrimary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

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
                            text = "Maquinaria asignada: ${service.assignedMachinerySummary}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldSuccess,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (dispatched.isNotEmpty() || returned.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Control Salida vs Retorno (${dispatched.size} desp. • ${returned.size} ret.)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = NavyPrimary
                        )
                        dispatched.take(5).forEach { dItem ->
                            val retMatch = returned.firstOrNull {
                                (dItem.productId.isNotBlank() && it.productId == dItem.productId) ||
                                    it.sku.equals(dItem.sku, ignoreCase = true)
                            }
                            val retQty = retMatch?.quantity ?: 0.0
                            val pendingQty = (dItem.quantity - retQty).coerceAtLeast(0.0)
                            Text(
                                text = "• ${dItem.description.ifBlank { dItem.sku }}: Enviado ${formatQty(dItem.quantity)} | Retornó ${formatQty(retQty)}" +
                                    if (pendingQty > 0.01) " (Falta/Consumo: ${formatQty(pendingQty)})" else " ✓",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (pendingQty > 0.01) AmberTertiary else EmeraldSuccess
                            )
                        }
                        if (service.missingObservation.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Rounded.Warning, contentDescription = null, modifier = Modifier.size(14.dp), tint = CrimsonDanger)
                                Text(
                                    text = "Obs. faltantes: ${service.missingObservation}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CrimsonDanger,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            if (service.estimatedCostUsd > 0.0 || service.billedAmountUsd > 0.0) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Ref. Ventas/Admin: Est. ${formatUsd(service.estimatedCostUsd)} • Venta ${formatUsd(service.billedAmountUsd)} (${formatBs(service.billedAmountUsd, bcvRate)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                                "${it.description.ifBlank { it.sku }} (x${formatQty(it.quantity)})"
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
            val isDispatched = service.dispatchedNoteId.isNotBlank() ||
                correlatedNotes.any { !it.isReturnNote() && !it.voided() }
            val isReturnClosed = service.returnClosed ||
                correlatedNotes.any { it.isReturnNote() && !it.voided() }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isDispatched) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldContainer,
                        border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("special_service_dispatched_badge_${service.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Despachado", tint = EmeraldSuccess, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Despachado", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = EmeraldSuccess)
                        }
                    }
                } else {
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
                }

                if (isReturnClosed) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("special_service_return_closed_${service.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.FactCheck, contentDescription = "Retorno Cerrado", tint = NavyPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retorno Cerrado", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = NavyPrimary)
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = onReconcile,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("special_service_reconcile_${service.id}")
                    ) {
                        Icon(Icons.Rounded.AssignmentReturn, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retorno / Conciliación", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (onPreviewPdf != null) {
                    OutlinedButton(
                        onClick = onPreviewPdf,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("special_service_pdf_${service.id}")
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Vista Previa PDF")
                    }
                }
                if (status != SpecialServiceStatus.COMPLETADO &&
                    status != SpecialServiceStatus.FACTURADO &&
                    status != SpecialServiceStatus.CANCELADO
                ) {
                    FilledTonalButton(
                        onClick = { onUpdateStatus(SpecialServiceStatus.COMPLETADO) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("special_service_complete_${service.id}")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Culminar")
                    }
                }
                TextButton(onClick = { statusMenuExpanded = true }) {
                    Text("Estado: ${status.label}")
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

private fun mergeNoteLineItems(notes: List<DeliveryNote>): List<ErpLineItem> {
    val map = linkedMapOf<String, ErpLineItem>()
    notes.forEach { note ->
        note.parsedItems().forEach { item ->
            val key = item.productId.ifBlank { item.sku.uppercase(Locale.ROOT) }
            val prev = map[key]
            map[key] = if (prev == null) item else prev.copy(quantity = prev.quantity + item.quantity)
        }
    }
    return map.values.toList()
}

@Composable
private fun SpecialServiceReturnReconcileDialog(
    service: SpecialService,
    correlatedNotes: List<DeliveryNote>,
    onDismiss: () -> Unit,
    onConfirm: (returnedItems: List<ErpLineItem>, missingObservation: String, markCompleted: Boolean) -> Unit
) {
    val dispatchedList = remember(service, correlatedNotes) {
        val stored = service.parsedDispatchedItems()
        if (stored.isNotEmpty()) stored
        else mergeNoteLineItems(correlatedNotes.filter { !it.isReturnNote() })
    }
    val priorReturned = remember(service, correlatedNotes) {
        val stored = service.parsedReturnedItems()
        if (stored.isNotEmpty()) stored
        else mergeNoteLineItems(correlatedNotes.filter { it.isReturnNote() })
    }

    val returnedQtyTexts = remember(service.id) {
        mutableStateListOf<String>().apply {
            dispatchedList.forEach { d ->
                val prev = priorReturned.firstOrNull {
                    (d.productId.isNotBlank() && it.productId == d.productId) ||
                        it.sku.equals(d.sku, ignoreCase = true)
                }?.quantity ?: d.quantity
                add(formatQty(prev))
            }
        }
    }
    val returnTargets = remember(service.id) {
        mutableStateListOf<String>().apply {
            dispatchedList.forEach { d ->
                val prev = priorReturned.firstOrNull {
                    (d.productId.isNotBlank() && it.productId == d.productId) ||
                        it.sku.equals(d.sku, ignoreCase = true)
                }
                add(prev?.effectiveReturnTarget() ?: if (d.isFromSpecialPool()) "SPECIAL_POOL" else "MAIN")
            }
        }
    }
    val itemObservations = remember(service.id) {
        mutableStateListOf<String>().apply {
            dispatchedList.forEach { d ->
                val prev = priorReturned.firstOrNull {
                    (d.productId.isNotBlank() && it.productId == d.productId) ||
                        it.sku.equals(d.sku, ignoreCase = true)
                }
                add(prev?.itemObservation.orEmpty())
            }
        }
    }
    var missingObservation by remember(service.id) { mutableStateOf(service.missingObservation) }
    var markCompleted by remember(service.id) {
        mutableStateOf(service.statusEnum() != SpecialServiceStatus.COMPLETADO)
    }

    val parsedReturnedList = dispatchedList.mapIndexed { idx, item ->
        val q = returnedQtyTexts.getOrNull(idx)?.replace(',', '.')?.toDoubleOrNull()?.coerceIn(0.0, item.quantity) ?: 0.0
        item.copy(
            quantity = q,
            returnTargetInventory = returnTargets.getOrElse(idx) { "MAIN" },
            itemObservation = itemObservations.getOrElse(idx) { "" }.trim()
        )
    }
    val shortageIndices = dispatchedList.indices.filter { idx ->
        parsedReturnedList[idx].quantity + 0.001 < dispatchedList[idx].quantity
    }
    val hasShortage = shortageIndices.isNotEmpty()
    val missingPerItemObs = shortageIndices.any { idx -> itemObservations.getOrElse(idx) { "" }.trim().length < 3 }
    val canSave = !missingPerItemObs

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Retorno y Conciliación — ${service.serviceCode}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Cliente: ${service.clientName}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Al confirmar, se emitirá la Nota de Retorno (NR), se actualizarán los inventarios seleccionados y el retorno quedará cerrado definitivamente.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (service.assignedMachinerySummary.isNotBlank()) {
                    Text(
                        text = "Maquinaria asignada: ${service.assignedMachinerySummary}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldSuccess,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (dispatchedList.isEmpty()) {
                    Text(
                        text = "No hay ítems despachados registrados aún para este servicio especial. Puedes emitir una Nota de Entrega desde 'Despachar NE' o marcar el servicio como culminado.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                dispatchedList.forEachIndexed { idx, item ->
                                    returnedQtyTexts[idx] = formatQty(item.quantity)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) { Text("Todo Retornó", style = MaterialTheme.typography.labelSmall) }
                        OutlinedButton(
                            onClick = {
                                dispatchedList.forEachIndexed { idx, _ ->
                                    returnedQtyTexts[idx] = "0"
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) { Text("Todo Consumido (0)", style = MaterialTheme.typography.labelSmall) }
                    }
                    HorizontalDivider()
                    dispatchedList.forEachIndexed { idx, item ->
                        val retQty = parsedReturnedList[idx].quantity
                        val missingQty = (item.quantity - retQty).coerceAtLeast(0.0)
                        val isShort = missingQty > 0.001
                        val targetPool = returnTargets.getOrElse(idx) { "MAIN" }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isShort) AmberContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, if (isShort) AmberTertiary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.description.ifBlank { item.sku }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = "Despachado: ${formatQty(item.quantity)} ${item.uom}" +
                                                if (isShort) " • Faltante/Consumo: ${formatQty(missingQty)}" else " • Completo ✓",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isShort) CrimsonDanger else EmeraldSuccess,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    OutlinedTextField(
                                        value = returnedQtyTexts.getOrElse(idx) { "0" },
                                        onValueChange = { txt -> returnedQtyTexts[idx] = txt },
                                        label = { Text("Retornó") },
                                        singleLine = true,
                                        modifier = Modifier.width(88.dp)
                                    )
                                }
                                // Per-item destination inventory selector (Principal vs Inv. Retornable)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Destino:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                    FilterChip(
                                        selected = targetPool == "MAIN",
                                        onClick = { returnTargets[idx] = "MAIN" },
                                        label = { Text("Principal", style = MaterialTheme.typography.labelSmall) }
                                    )
                                    FilterChip(
                                        selected = targetPool == "SPECIAL_POOL",
                                        onClick = { returnTargets[idx] = "SPECIAL_POOL" },
                                        label = { Text("Inv. Retornable", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                                // Inline per-item observation right beside/under the item
                                OutlinedTextField(
                                    value = itemObservations.getOrElse(idx) { "" },
                                    onValueChange = { txt -> itemObservations[idx] = txt },
                                    label = {
                                        Text(
                                            if (isShort) "Obs. del faltante (obligatoria, mín. 3 car.) *"
                                            else "Obs. de este ítem (opcional)"
                                        )
                                    },
                                    placeholder = { Text("Ej. Consumido en obra / dañado / quedó en cliente") },
                                    singleLine = true,
                                    isError = isShort && itemObservations.getOrElse(idx) { "" }.trim().length < 3,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                if (hasShortage && missingPerItemObs) {
                    Text(
                        text = "Completa la observación específica al lado de cada ítem que no retornó completo.",
                        style = MaterialTheme.typography.labelSmall,
                        color = CrimsonDanger,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                OutlinedTextField(
                    value = missingObservation,
                    onValueChange = { missingObservation = it },
                    label = { Text("Observación general del cierre (opcional)") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("special_service_missing_obs_input")
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = markCompleted, onCheckedChange = { markCompleted = it })
                    Text("Culminar servicio al guardar (Completado)", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalList = parsedReturnedList.filter { it.quantity > 0.0 || it.itemObservation.isNotBlank() }
                    val autoSummary = missingObservation.trim().ifBlank {
                        shortageIndices.joinToString("; ") { idx ->
                            "${dispatchedList[idx].sku}: ${itemObservations[idx].trim()}"
                        }.take(380)
                    }
                    onConfirm(finalList, autoSummary, markCompleted)
                },
                enabled = canSave,
                modifier = Modifier.testTag("confirm_reconcile_special_service_button")
            ) {
                Text(if (markCompleted) "Guardar y Culminar" else "Guardar Conciliación")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpecialServiceEditorDialog(
    company: Company,
    existing: SpecialService?,
    existingCount: Int,
    availableMachinery: List<MachineryAsset> = emptyList(),
    workers: List<Worker> = emptyList(),
    clients: List<ClientSite> = emptyList(),
    products: List<Product> = emptyList(),
    specialInventory: List<SpecialServiceInventoryItem> = emptyList(),
    wonSalesOpportunities: List<SalesOpportunity> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        serviceCode: String,
        clientName: String,
        siteLocation: String,
        siteMapsUrl: String,
        siteLatitude: Double,
        siteLongitude: Double,
        serviceDescription: String,
        scheduledDate: String,
        durationDays: Int,
        endDate: String,
        supervisorName: String,
        linkedSalesId: String,
        linkedSalesCode: String,
        transportModality: String,
        assignedWorkers: List<AssignedWorkerRef>,
        estimatedCostUsd: Double,
        billedAmountUsd: Double,
        status: SpecialServiceStatus,
        notes: String,
        assignedMachineryIds: List<String>,
        assignedMachinerySummary: String,
        dispatchedItems: List<ErpLineItem>
    ) -> Unit
) {
    val context = LocalContext.current
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val codePrefix = company.shortName.filter { it.isLetterOrDigit() }.take(3).uppercase(Locale.ROOT).ifBlank { "ERP" }
    var serviceCode by remember {
        mutableStateOf(
            existing?.serviceCode?.ifBlank { String.format(Locale.US, "SE-%s-2026-%04d", codePrefix, existingCount + 1) }
                ?: String.format(Locale.US, "SE-%s-2026-%04d", codePrefix, existingCount + 1)
        )
    }
    var linkedSalesId by remember { mutableStateOf(existing?.linkedSalesId ?: "") }
    var linkedSalesCode by remember { mutableStateOf(existing?.linkedSalesCode ?: "") }
    var salesMenuOpen by remember { mutableStateOf(false) }

    var clientName by remember { mutableStateOf(existing?.clientName ?: "") }
    var clientSearch by remember { mutableStateOf("") }
    var clientMenuOpen by remember { mutableStateOf(false) }

    var siteLocation by remember { mutableStateOf(existing?.siteLocation ?: "") }
    var siteMapsUrl by remember { mutableStateOf(existing?.siteMapsUrl ?: "") }
    var siteLat by remember { mutableStateOf(existing?.siteLatitude ?: 0.0) }
    var siteLng by remember { mutableStateOf(existing?.siteLongitude ?: 0.0) }
    var serviceDescription by remember { mutableStateOf(existing?.serviceDescription ?: "") }
    var scheduledDate by remember { mutableStateOf(existing?.scheduledDate?.ifBlank { today } ?: today) }
    var durationDaysText by remember { mutableStateOf((existing?.durationDays ?: 1).coerceAtLeast(1).toString()) }
    var endDate by remember {
        mutableStateOf(
            existing?.endDate?.ifBlank {
                computeSpecialEndDateIso(existing.scheduledDate.ifBlank { today }, existing.durationDays.coerceAtLeast(1))
            } ?: today
        )
    }
    var supervisorName by remember { mutableStateOf(existing?.supervisorName ?: "") }
    var supervisorMenuOpen by remember { mutableStateOf(false) }
    var supervisorSearch by remember { mutableStateOf("") }
    val eligibleSupervisors = remember(workers, supervisorSearch) {
        val leaders = workers.filter { it.isActive() && it.isLeaderOrSupervisor() }
        if (supervisorSearch.isBlank()) leaders
        else leaders.filter { SearchUtils.matchesNormalized(supervisorSearch, it.fullName, it.cedula, it.role) }
    }

    var transportModality by remember { mutableStateOf(existing?.transportModality?.ifBlank { SPECIAL_TRANSPORT_MODALITIES.first() } ?: SPECIAL_TRANSPORT_MODALITIES.first()) }

    val selectedWorkers = remember {
        mutableStateListOf<AssignedWorkerRef>().apply {
            if (existing != null) addAll(existing.parsedWorkers())
        }
    }
    var workerMenuOpen by remember { mutableStateOf(false) }
    var workerSearch by remember { mutableStateOf("") }
    var manualWorkerName by remember { mutableStateOf("") }
    var manualWorkerCedula by remember { mutableStateOf("") }

    val assignedItems = remember {
        mutableStateListOf<ErpLineItem>().apply {
            if (existing != null) addAll(existing.parsedDispatchedItems())
        }
    }
    var itemUseSpecialPool by remember { mutableStateOf(false) }
    var itemSearch by remember { mutableStateOf("") }
    var itemMenuOpen by remember { mutableStateOf(false) }
    var itemQtyText by remember { mutableStateOf("1") }
    val filteredMainProducts = remember(products, itemSearch) {
        if (itemSearch.isBlank()) products else products.filter {
            SearchUtils.matchesNormalized(itemSearch, it.description, it.sku, it.category)
        }
    }
    val filteredSpecialInventory = remember(specialInventory, itemSearch) {
        if (itemSearch.isBlank()) specialInventory else specialInventory.filter {
            SearchUtils.matchesNormalized(itemSearch, it.name, it.code, it.category, it.notes)
        }
    }
    var pickedProduct by remember(filteredMainProducts, products) { mutableStateOf(filteredMainProducts.firstOrNull() ?: products.firstOrNull()) }
    var pickedSpecialItem by remember(filteredSpecialInventory, specialInventory) {
        mutableStateOf(filteredSpecialInventory.firstOrNull() ?: specialInventory.firstOrNull())
    }

    var costText by remember { mutableStateOf(existing?.estimatedCostUsd?.takeIf { it > 0.0 }?.toString() ?: "") }
    var billedText by remember { mutableStateOf(existing?.billedAmountUsd?.takeIf { it > 0.0 }?.toString() ?: "") }
    var status by remember { mutableStateOf(existing?.statusEnum() ?: SpecialServiceStatus.PROGRAMADO) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var selectedMachineryIds by remember { mutableStateOf(existing?.assignedMachineryIds?.toSet() ?: emptySet()) }
    var machinerySearch by remember { mutableStateOf("") }

    val operativeWarehouseMachinery = remember(availableMachinery, machinerySearch) {
        val inBase = availableMachinery.filter { a ->
            a.statusEnum() == MachineryStatus.OPERATIVA && (
                a.currentLocation.contains("ALMACEN", ignoreCase = true) ||
                    a.currentLocation.contains("TALLER", ignoreCase = true) ||
                    a.currentLocation.contains("MISAEL", ignoreCase = true) ||
                    a.currentLocation.contains("MIRANDA", ignoreCase = true)
                )
        }
        val pool = inBase.ifEmpty { availableMachinery.filter { it.statusEnum() == MachineryStatus.OPERATIVA } }
        if (machinerySearch.isBlank()) pool else pool.filter {
            SearchUtils.matchesNormalized(machinerySearch, it.code, it.description, it.category, it.currentLocation)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nuevo Servicio Especial" else "Editar Servicio Especial") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (wonSalesOpportunities.isNotEmpty()) {
                    OutlinedButton(onClick = { salesMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (linkedSalesCode.isNotBlank()) "Vinculado a Venta: $linkedSalesCode" else "Vincular Venta Ganada (opcional)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    DropdownMenu(expanded = salesMenuOpen, onDismissRequest = { salesMenuOpen = false }) {
                        wonSalesOpportunities.forEach { opp ->
                            DropdownMenuItem(
                                text = { Text("${opp.proposalCode} • ${opp.clientName} (${formatUsd(opp.estimatedAmountUsd)})") },
                                onClick = {
                                    linkedSalesId = opp.id
                                    linkedSalesCode = opp.proposalCode
                                    clientName = opp.clientName
                                    if (serviceDescription.isBlank()) serviceDescription = opp.scopeDescription
                                    if (billedText.isBlank() && opp.estimatedAmountUsd > 0.0) billedText = opp.estimatedAmountUsd.toString()
                                    if (notes.isBlank() && opp.notes.isNotBlank()) notes = opp.notes
                                    salesMenuOpen = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = serviceCode,
                    onValueChange = { serviceCode = it },
                    label = { Text("Código Servicio Especial") },
                    singleLine = true,
                    enabled = existing == null,
                    modifier = Modifier.fillMaxWidth()
                )
                if (clients.isNotEmpty()) {
                    val filteredClients = remember(clients, clientSearch) {
                        if (clientSearch.isBlank()) clients
                        else clients.filter { SearchUtils.matchesNormalized(clientSearch, it.name, it.address, it.contactName) }
                    }
                    OutlinedTextField(
                        value = clientSearch,
                        onValueChange = { clientSearch = it },
                        label = { Text("Buscar cliente existente (opcional)") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(onClick = { clientMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Elegir de estructura (${filteredClients.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(expanded = clientMenuOpen, onDismissRequest = { clientMenuOpen = false }) {
                        filteredClients.take(40).forEach { c ->
                            DropdownMenuItem(
                                text = { Text("${c.name}${if (c.address.isNotBlank()) " · ${c.address.take(36)}" else ""}") },
                                onClick = {
                                    clientName = c.name
                                    if (siteLocation.isBlank()) siteLocation = c.address
                                    if (siteMapsUrl.isBlank()) {
                                        siteMapsUrl = c.mapsUrl.ifBlank {
                                            if (c.latitude != 0.0 || c.longitude != 0.0) "${c.latitude}, ${c.longitude}" else ""
                                        }
                                    }
                                    clientMenuOpen = false
                                }
                            )
                        }
                    }
                }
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
                com.kalpe.app.ui.components.ErpLocationSelectorCard(
                    entityName = clientName.ifBlank { "Sitio de Ejecución" },
                    address = siteLocation,
                    mapsUrl = siteMapsUrl,
                    latitude = siteLat,
                    longitude = siteLng,
                    onUpdateLocation = { addr, url, lat, lng ->
                        if (addr != null) siteLocation = addr
                        siteMapsUrl = url
                        siteLat = lat
                        siteLng = lng
                    },
                    modifier = Modifier.testTag("special_service_maps_input")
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
                        onValueChange = {
                            scheduledDate = it
                            val d = durationDaysText.toIntOrNull()?.coerceIn(1, 3650) ?: 1
                            endDate = computeSpecialEndDateIso(it, d)
                        },
                        label = { Text("Inicio (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                    OutlinedTextField(
                        value = durationDaysText,
                        onValueChange = {
                            durationDaysText = it
                            val d = it.toIntOrNull()?.coerceIn(1, 3650)
                            if (d != null) endDate = computeSpecialEndDateIso(scheduledDate, d)
                        },
                        label = { Text("Días") },
                        singleLine = true,
                        modifier = Modifier.weight(0.6f)
                    )
                    OutlinedTextField(
                        value = endDate,
                        onValueChange = { endDate = it },
                        label = { Text("Fin") },
                        singleLine = true,
                        modifier = Modifier.weight(1.1f)
                    )
                }

                if (eligibleSupervisors.isNotEmpty() || workers.any { it.isActive() && it.isLeaderOrSupervisor() }) {
                    OutlinedTextField(
                        value = supervisorSearch,
                        onValueChange = { supervisorSearch = it },
                        label = { Text("Buscar supervisor o líder (${eligibleSupervisors.size})") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(onClick = { supervisorMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.SupervisorAccount, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Elegir Supervisor / Líder (${eligibleSupervisors.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(expanded = supervisorMenuOpen, onDismissRequest = { supervisorMenuOpen = false }) {
                        eligibleSupervisors.take(40).forEach { w ->
                            DropdownMenuItem(
                                text = { Text("${w.fullName} • ${w.role}") },
                                onClick = {
                                    supervisorName = w.fullName
                                    supervisorMenuOpen = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = supervisorName,
                    onValueChange = { supervisorName = it },
                    label = { Text("Supervisor / Responsable") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider()
                Text("Modalidad de Transporte / Ruta:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SPECIAL_TRANSPORT_MODALITIES.forEach { mod ->
                        FilterChip(
                            selected = transportModality.equals(mod, ignoreCase = true),
                            onClick = { transportModality = mod },
                            label = { Text(mod) }
                        )
                    }
                }
                OutlinedTextField(
                    value = transportModality,
                    onValueChange = { transportModality = it },
                    label = { Text("Detalle transporte / ruta") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider()
                Text("Trabajadores Asignados (${selectedWorkers.size}):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                if (workers.isNotEmpty()) {
                    val filteredWorkers = remember(workers, workerSearch) {
                        if (workerSearch.isBlank()) workers
                        else workers.filter { SearchUtils.matchesNormalized(workerSearch, it.fullName, it.cedula, it.role) }
                    }
                    OutlinedTextField(
                        value = workerSearch,
                        onValueChange = { workerSearch = it },
                        label = { Text("Buscar trabajador (${filteredWorkers.size})") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(onClick = { workerMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Añadir desde Nómina (${filteredWorkers.size} disp.)")
                    }
                    DropdownMenu(expanded = workerMenuOpen, onDismissRequest = { workerMenuOpen = false }) {
                        filteredWorkers.take(40).forEach { w ->
                            val already = selectedWorkers.any { it.workerId == w.id || it.workerName.equals(w.fullName, ignoreCase = true) }
                            DropdownMenuItem(
                                text = { Text("${if (already) "✓ " else ""}${w.fullName} (${w.cedula}) • ${w.role}") },
                                onClick = {
                                    if (!already) {
                                        selectedWorkers.add(AssignedWorkerRef(workerId = w.id, workerName = w.fullName, workerCedula = w.cedula))
                                    }
                                    workerMenuOpen = false
                                }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = manualWorkerName,
                        onValueChange = { manualWorkerName = it },
                        label = { Text("Trabajador ext.") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                    OutlinedTextField(
                        value = manualWorkerCedula,
                        onValueChange = { manualWorkerCedula = it },
                        label = { Text("Cédula") },
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                    IconButton(
                        onClick = {
                            val clean = manualWorkerName.trim()
                            if (clean.length >= 2) {
                                selectedWorkers.add(AssignedWorkerRef(workerName = clean, workerCedula = manualWorkerCedula.trim()))
                                manualWorkerName = ""
                                manualWorkerCedula = ""
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Agregar trabajador")
                    }
                }
                if (selectedWorkers.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        selectedWorkers.forEachIndexed { idx, w ->
                            InputChip(
                                selected = true,
                                onClick = { selectedWorkers.removeAt(idx) },
                                label = { Text(if (w.workerCedula.isNotBlank()) "${w.workerName} (${w.workerCedula})" else w.workerName) },
                                trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Quitar trabajador", modifier = Modifier.size(14.dp)) }
                            )
                        }
                    }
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
                    "Maquinarias Operativas (Almacén / Taller):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (availableMachinery.isNotEmpty()) {
                    OutlinedTextField(
                        value = machinerySearch,
                        onValueChange = { machinerySearch = it },
                        label = { Text("Filtrar maquinaria") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (operativeWarehouseMachinery.isEmpty()) {
                    Text(
                        "No hay maquinarias operativas disponibles con este filtro.",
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

                HorizontalDivider()
                Text(
                    "Productos y Materiales Reutilizables del Servicio (${assignedItems.size}):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = !itemUseSpecialPool,
                        onClick = { itemUseSpecialPool = false },
                        leadingIcon = { Icon(Icons.Rounded.Inventory2, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        label = { Text("Inv. Principal (${products.size})") }
                    )
                    FilterChip(
                        selected = itemUseSpecialPool,
                        onClick = { itemUseSpecialPool = true },
                        leadingIcon = { Icon(Icons.Rounded.Recycling, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        label = { Text("Inv. Retornable (${specialInventory.size})") }
                    )
                }
                OutlinedTextField(
                    value = itemSearch,
                    onValueChange = { itemSearch = it },
                    label = { Text(if (itemUseSpecialPool) "Buscar material retornable" else "Buscar producto") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!itemUseSpecialPool && products.isNotEmpty()) {
                    OutlinedButton(onClick = { itemMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(pickedProduct?.let { "${it.description} (${formatQty(it.currentStock)} ${it.uom})" } ?: "Seleccionar producto", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(expanded = itemMenuOpen, onDismissRequest = { itemMenuOpen = false }) {
                        filteredMainProducts.take(40).forEach { prod ->
                            DropdownMenuItem(
                                text = { Text("${prod.description} • Cód. ${prod.sku} (${formatQty(prod.currentStock)} ${prod.uom})") },
                                onClick = { pickedProduct = prod; itemMenuOpen = false }
                            )
                        }
                    }
                } else if (itemUseSpecialPool && specialInventory.isNotEmpty()) {
                    OutlinedButton(onClick = { itemMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(pickedSpecialItem?.let { "[Retornable] ${it.name} (${formatQty(it.availableQuantity)} ${it.uom})" } ?: "Seleccionar material", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(expanded = itemMenuOpen, onDismissRequest = { itemMenuOpen = false }) {
                        filteredSpecialInventory.take(40).forEach { sItem ->
                            DropdownMenuItem(
                                text = { Text("${sItem.name} • Cód. ${sItem.code} (${formatQty(sItem.availableQuantity)} ${sItem.uom})") },
                                onClick = { pickedSpecialItem = sItem; itemMenuOpen = false }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = itemQtyText,
                        onValueChange = { itemQtyText = it },
                        label = { Text("Cant.") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val qty = itemQtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
                            if (qty > 0.0) {
                                if (!itemUseSpecialPool) {
                                    pickedProduct?.let { prod ->
                                        assignedItems.removeAll { it.productId == prod.id && !it.isFromSpecialPool() }
                                        assignedItems.add(
                                            ErpLineItem(
                                                productId = prod.id,
                                                sku = prod.sku,
                                                description = prod.description,
                                                uom = prod.uom,
                                                quantity = qty,
                                                unitCostUsd = prod.averageCostUsd,
                                                inventorySource = "MAIN"
                                            )
                                        )
                                    }
                                } else {
                                    pickedSpecialItem?.let { sItem ->
                                        assignedItems.removeAll { it.productId == sItem.id && it.isFromSpecialPool() }
                                        assignedItems.add(
                                            ErpLineItem(
                                                productId = sItem.id,
                                                sku = sItem.code,
                                                description = "${sItem.name} [Retornable]",
                                                uom = sItem.uom,
                                                quantity = qty,
                                                unitCostUsd = sItem.unitValueUsd,
                                                inventorySource = "SPECIAL_POOL"
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    ) { Text("+ Añadir") }
                }
                if (assignedItems.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        assignedItems.forEachIndexed { idx, line ->
                            InputChip(
                                selected = true,
                                onClick = { assignedItems.removeAt(idx) },
                                label = { Text("${line.description} x${formatQty(line.quantity)}") },
                                trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Quitar material", modifier = Modifier.size(14.dp)) }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = costText,
                        onValueChange = { costText = it },
                        label = { Text("Ref. Costo USD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = billedText,
                        onValueChange = { billedText = it },
                        label = { Text("Ref. Venta USD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones del servicio") },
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
                    val resolvedGeo = GeoDistanceHelper.resolveCoordinates(
                        explicitLat = siteLat,
                        explicitLng = siteLng,
                        mapsUrl = siteMapsUrl,
                        address = siteLocation,
                        name = clientName
                    )
                    val dur = durationDaysText.toIntOrNull()?.coerceIn(1, 3650) ?: 1
                    onSave(
                        existing?.id,
                        serviceCode,
                        clientName,
                        siteLocation,
                        siteMapsUrl,
                        resolvedGeo.latitude,
                        resolvedGeo.longitude,
                        serviceDescription,
                        scheduledDate,
                        dur,
                        endDate.ifBlank { computeSpecialEndDateIso(scheduledDate, dur) },
                        supervisorName,
                        linkedSalesId,
                        linkedSalesCode,
                        transportModality,
                        selectedWorkers.toList(),
                        costText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                        billedText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                        status,
                        notes,
                        chosen.map { it.id },
                        summary,
                        assignedItems.toList()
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
