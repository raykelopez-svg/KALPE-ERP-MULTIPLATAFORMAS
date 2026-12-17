package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import com.example.data.model.ClientDotationItem
import com.example.data.model.ClientSite
import com.example.data.model.Company
import com.example.data.model.DeliveryNote
import com.example.data.model.DeliveryNoteScope
import com.example.data.model.DeliveryNoteType
import com.example.data.model.NoteTemplateType
import com.example.data.model.PdfTextOverrides
import com.example.data.model.Product
import com.example.data.model.ServiceModality
import com.example.data.model.SpecialService
import com.example.data.model.SpecialServiceStatus
import com.example.data.model.Worker
import com.example.data.pdf.ErpPdfGenerator
import com.example.ui.components.CompanyLogoBadge
import com.example.ui.components.ErpEmptyState
import com.example.ui.components.PdfPreviewDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBs
import com.example.ui.components.formatQty
import com.example.ui.components.formatTimestamp
import com.example.ui.components.formatUsd
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.viewmodel.ErpWorkspaceSnapshot
import java.util.Locale

private enum class DeliveryFilter(val label: String) {
    ALL("Todas"),
    DELIVERIES("Entregas"),
    RETURNS("Retornos"),
    SPECIAL("Serv. Especial"),
    EPP("EPP / Mixto"),
    VOIDED("Anuladas")
}

private data class NoteDraftPreset(
    val noteType: DeliveryNoteType = DeliveryNoteType.ENTREGA,
    val noteScope: DeliveryNoteScope = DeliveryNoteScope.MATERIALES,
    val serviceType: ServiceModality = ServiceModality.FIJO,
    val specialServiceId: String = "",
    val specialServiceCode: String = "",
    val specialServiceName: String = "",
    val customClientName: String = "",
    val referenceNoteCode: String = "",
    val sourceNote: DeliveryNote? = null
)

@Composable
fun DeliveryNotesScreen(
    snapshot: ErpWorkspaceSnapshot,
    onEmitDeliveryNote: (
        company: Company,
        client: ClientSite?,
        receiverName: String,
        carrierName: String,
        notes: String,
        items: List<Pair<Product, Double>>,
        bcvRate: Double,
        noteType: DeliveryNoteType,
        noteScope: DeliveryNoteScope,
        serviceType: ServiceModality,
        specialServiceName: String,
        customClientName: String,
        returnReason: String,
        referenceNoteCode: String,
        workerName: String,
        workerCedula: String,
        specialServiceId: String,
        specialServiceCode: String,
        linkedSourceNoteId: String
    ) -> Unit,
    onVoidDeliveryNote: (DeliveryNote, String, Map<String, Product>) -> Unit,
    onSaveSpecialService: (
        existingId: String?,
        company: Company,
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
        existingCount: Int,
        assignedMachineryIds: List<String>,
        assignedMachinerySummary: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onUpdateSpecialServiceStatus: (String, SpecialServiceStatus) -> Unit = { _, _ -> },
    onDeleteSpecialService: (String) -> Unit = {},
    onNotify: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf(DeliveryFilter.ALL) }
    var notePreset by remember { mutableStateOf<NoteDraftPreset?>(null) }
    var previewNote by remember { mutableStateOf<DeliveryNote?>(null) }
    var voidTarget by remember { mutableStateOf<DeliveryNote?>(null) }

    var showSpecialServiceDialog by remember { mutableStateOf(false) }
    var editingSpecialService by remember { mutableStateOf<SpecialService?>(null) }

    val outboundNotes = remember(snapshot.deliveryNotes) {
        snapshot.deliveryNotes.filter { !it.isReturnNote() && !it.voided() }
    }

    val filtered = remember(snapshot.deliveryNotes, filter) {
        snapshot.deliveryNotes.filter { note ->
            when (filter) {
                DeliveryFilter.ALL -> true
                DeliveryFilter.DELIVERIES -> !note.isReturnNote() && !note.voided()
                DeliveryFilter.RETURNS -> note.isReturnNote() && !note.voided()
                DeliveryFilter.SPECIAL -> note.isSpecialService() && !note.voided()
                DeliveryFilter.EPP -> (note.isEppScope() || note.isMixedScope()) && !note.voided()
                DeliveryFilter.VOIDED -> note.voided()
            }
        }
    }

    val company = snapshot.activeCompany
    val canCreateNote = company != null && snapshot.products.isNotEmpty()

    Scaffold(
        floatingActionButton = {
            if (selectedTab == 0 && canCreateNote) {
                FloatingActionButton(
                    onClick = { notePreset = NoteDraftPreset() },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("emit_delivery_note_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Emitir nota de entrega o retorno")
                }
            } else if (selectedTab == 1 && company != null) {
                FloatingActionButton(
                    onClick = {
                        editingSpecialService = null
                        showSpecialServiceDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("add_special_service_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Nuevo servicio especial")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Entregas / Retornos (${snapshot.deliveryNotes.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("deliveries_tab_notes")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Servicios Especiales (${snapshot.specialServices.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("deliveries_tab_special")
                )
            }

            if (selectedTab == 1) {
                SpecialServicesTabContent(
                    services = snapshot.specialServices,
                    bcvRate = snapshot.settings.bcvRate,
                    linkedNotes = snapshot.deliveryNotes,
                    onEditService = { svc ->
                        editingSpecialService = svc
                        showSpecialServiceDialog = true
                    },
                    onUpdateStatus = onUpdateSpecialServiceStatus,
                    onDeleteService = onDeleteSpecialService,
                    onDispatchForService = { svc ->
                        if (canCreateNote) {
                            notePreset = NoteDraftPreset(
                                noteType = DeliveryNoteType.ENTREGA,
                                noteScope = DeliveryNoteScope.MIXTO,
                                serviceType = ServiceModality.SERVICIO_ESPECIAL,
                                specialServiceId = svc.id,
                                specialServiceCode = svc.serviceCode,
                                specialServiceName = "${svc.serviceCode} — ${svc.serviceDescription}" +
                                    if (svc.assignedMachinerySummary.isNotBlank()) " [Maq: ${svc.assignedMachinerySummary}]" else "",
                                customClientName = svc.clientName
                            )
                        } else {
                            onNotify("Agrega productos al catálogo antes de emitir una nota.")
                        }
                    },
                    onReturnForService = { svc ->
                        val matchingOutbound = outboundNotes.firstOrNull {
                            it.specialServiceId == svc.id || it.specialServiceCode.equals(svc.serviceCode, ignoreCase = true)
                        }
                        if (canCreateNote) {
                            notePreset = NoteDraftPreset(
                                noteType = DeliveryNoteType.RETORNO,
                                noteScope = matchingOutbound?.scopeEnum() ?: DeliveryNoteScope.MIXTO,
                                serviceType = ServiceModality.SERVICIO_ESPECIAL,
                                specialServiceId = svc.id,
                                specialServiceCode = svc.serviceCode,
                                specialServiceName = "${svc.serviceCode} — ${svc.serviceDescription}",
                                customClientName = svc.clientName,
                                referenceNoteCode = matchingOutbound?.controlNumber.orEmpty(),
                                sourceNote = matchingOutbound
                            )
                        } else {
                            onNotify("Agrega productos al catálogo antes de emitir una nota de retorno.")
                        }
                    }
                )
            } else {
                if (canCreateNote) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { notePreset = NoteDraftPreset(noteType = DeliveryNoteType.ENTREGA) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_new_delivery_button")
                        ) {
                            Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Nueva Entrega")
                        }
                        OutlinedButton(
                            onClick = {
                                if (outboundNotes.isEmpty()) {
                                    onNotify("Para registrar una Nota de Retorno primero debe existir al menos una Nota de Entrega emitida.")
                                } else {
                                    val defaultSource = outboundNotes.first()
                                    notePreset = NoteDraftPreset(
                                        noteType = DeliveryNoteType.RETORNO,
                                        noteScope = defaultSource.scopeEnum(),
                                        serviceType = defaultSource.serviceModalityEnum(),
                                        specialServiceId = defaultSource.specialServiceId,
                                        specialServiceCode = defaultSource.specialServiceCode,
                                        specialServiceName = defaultSource.specialServiceName,
                                        customClientName = defaultSource.clientName,
                                        referenceNoteCode = defaultSource.controlNumber,
                                        sourceNote = defaultSource
                                    )
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_new_return_button")
                        ) {
                            Icon(Icons.Rounded.AssignmentReturn, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Nota de Retorno")
                        }
                    }
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(DeliveryFilter.entries) { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text(f.label) },
                            modifier = Modifier.testTag("delivery_filter_${f.name.lowercase()}")
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (filtered.isEmpty()) {
                        item {
                            ErpEmptyState(
                                icon = Icons.Rounded.LocalShipping,
                                title = "Sin notas en este filtro",
                                subtitle = "Emite Notas de Entrega o Retorno (materiales, EPP/uniformes o mixtas para servicios especiales) con actualización automática en Kardex."
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { note ->
                            DeliveryNoteCard(
                                note = note,
                                onPreview = { previewNote = note },
                                onCreateReturnFromNote = {
                                    notePreset = NoteDraftPreset(
                                        noteType = DeliveryNoteType.RETORNO,
                                        noteScope = note.scopeEnum(),
                                        serviceType = note.serviceModalityEnum(),
                                        specialServiceId = note.specialServiceId,
                                        specialServiceCode = note.specialServiceCode,
                                        specialServiceName = note.specialServiceName,
                                        customClientName = note.clientName,
                                        referenceNoteCode = note.controlNumber,
                                        sourceNote = note
                                    )
                                },
                                onVoid = { voidTarget = note }
                            )
                        }
                    }
                }
            }
        }
    }

    val activePreset = notePreset
    if (activePreset != null && company != null) {
        EmitDeliveryNoteDialog(
            company = company,
            clients = snapshot.clients,
            products = snapshot.products,
            workers = snapshot.workers,
            specialServices = snapshot.specialServices,
            outboundNotes = outboundNotes,
            clientDotations = snapshot.clientDotations,
            bcvRate = snapshot.settings.bcvRate,
            preset = activePreset,
            onDismiss = { notePreset = null },
            onEmit = { client, receiver, carrier, notes, lines, nType, nScope, svcType, spName, customClient, retReason, refCode, wName, wCedula, spId, spCode, linkedSourceId ->
                onEmitDeliveryNote(
                    company, client, receiver, carrier, notes, lines, snapshot.settings.bcvRate,
                    nType, nScope, svcType, spName, customClient, retReason, refCode, wName, wCedula,
                    spId, spCode, linkedSourceId
                )
                notePreset = null
            }
        )
    }

    if (previewNote != null && company != null) {
        val note = previewNote!!
        val tplType = when {
            note.isReturnNote() -> NoteTemplateType.NOTA_RETORNO
            note.isSpecialService() -> NoteTemplateType.SERVICIO_ESPECIAL
            else -> NoteTemplateType.NOTA_ENTREGA
        }
        val savedTpl = snapshot.noteTemplates.firstOrNull { it.typeEnum() == tplType }
        DeliveryReceiptDialog(
            company = company,
            note = note,
            savedTemplateOverrides = savedTpl?.toOverrides(),
            onNotify = onNotify,
            onDismiss = { previewNote = null }
        )
    }

    if (voidTarget != null) {
        VoidDeliveryNoteDialog(
            note = voidTarget!!,
            onDismiss = { voidTarget = null },
            onConfirmVoid = { reason ->
                onVoidDeliveryNote(voidTarget!!, reason, snapshot.allProducts.associateBy { it.id })
                voidTarget = null
            }
        )
    }

    if (showSpecialServiceDialog && company != null) {
        SpecialServiceEditorDialog(
            company = company,
            existing = editingSpecialService,
            existingCount = snapshot.specialServices.size,
            availableMachinery = snapshot.machineryAssets,
            onDismiss = { showSpecialServiceDialog = false },
            onSave = { existingId, code, client, loc, desc, date, sup, cost, billed, status, notes, machIds, machSummary ->
                onSaveSpecialService(
                    existingId, company, code, client, loc, desc, date, sup, cost, billed, status, notes,
                    snapshot.specialServices.size, machIds, machSummary
                )
                showSpecialServiceDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeliveryNoteCard(
    note: DeliveryNote,
    onPreview: () -> Unit,
    onCreateReturnFromNote: () -> Unit,
    onVoid: () -> Unit
) {
    val parsed = note.parsedItems()
    val isReturn = note.isReturnNote()
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                note.voided() -> CrimsonDanger.copy(alpha = 0.45f)
                isReturn -> CyanSecondary.copy(alpha = 0.5f)
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(note.controlNumber, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                StatusPill(
                    label = when {
                        note.voided() -> "ANULADA"
                        isReturn -> "RETORNO (+STOCK)"
                        else -> "EMITIDA"
                    },
                    containerColor = when {
                        note.voided() -> CrimsonContainer
                        isReturn -> CyanContainer
                        else -> EmeraldContainer
                    },
                    contentColor = when {
                        note.voided() -> CrimsonDanger
                        isReturn -> CyanSecondary
                        else -> EmeraldSuccess
                    }
                )
            }

            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (note.isMixedScope()) {
                    StatusPill("Mixto (Prod. + EPP)", AmberContainer, AmberTertiary)
                } else if (note.isEppScope()) {
                    StatusPill("EPP / Uniformes", AmberContainer, AmberTertiary)
                }
                if (note.isSpecialService()) {
                    StatusPill("Servicio Especial", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                }
                if (note.referenceNoteCode.isNotBlank()) {
                    StatusPill("Ref: ${note.referenceNoteCode}", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(note.clientName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (note.isSpecialService() && note.specialServiceName.isNotBlank()) {
                Text(
                    text = "Trabajo: ${note.specialServiceName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (parsed.isNotEmpty()) {
                val previewDesc = parsed.take(2).joinToString(" • ") { "${it.description.ifBlank { it.sku }} (x${formatQty(it.quantity)})" }
                Text(
                    text = previewDesc + if (parsed.size > 2) " +${parsed.size - 2} más" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (note.workerName.isNotBlank()) {
                Text(
                    text = "Trabajador: ${note.workerName} ${if (note.workerCedula.isNotBlank()) "(${note.workerCedula})" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = (if (isReturn) "Devuelve: " else "Recibe: ") + "${note.receiverName} • ${parsed.size} ítem(s) • ${formatTimestamp(note.createdAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (isReturn && note.returnReason.isNotBlank()) {
                Text(
                    text = "Motivo retorno: ${note.returnReason}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanSecondary
                )
            }
            if (note.voided() && note.voidReason.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Motivo anulación: ${note.voidReason}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CrimsonDanger
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(formatUsd(note.totalUsd), style = MaterialTheme.typography.titleSmall)
                    Text(formatBs(note.totalUsd, note.bcvRateAtIssue), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = onPreview,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("delivery_pdf_${note.id}")
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF")
                    }
                    if (!note.voided() && !isReturn) {
                        FilledTonalButton(
                            onClick = onCreateReturnFromNote,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("create_return_from_${note.id}")
                        ) {
                            Icon(Icons.Rounded.AssignmentReturn, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retornar")
                        }
                    }
                    if (!note.voided()) {
                        IconButton(onClick = onVoid) {
                            Icon(Icons.Rounded.Block, contentDescription = "Anular nota", tint = CrimsonDanger)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmitDeliveryNoteDialog(
    company: Company,
    clients: List<ClientSite>,
    products: List<Product>,
    workers: List<Worker>,
    specialServices: List<SpecialService>,
    outboundNotes: List<DeliveryNote>,
    clientDotations: List<ClientDotationItem>,
    bcvRate: Double,
    preset: NoteDraftPreset,
    onDismiss: () -> Unit,
    onEmit: (
        client: ClientSite?,
        receiverName: String,
        carrierName: String,
        notes: String,
        lines: List<Pair<Product, Double>>,
        noteType: DeliveryNoteType,
        noteScope: DeliveryNoteScope,
        serviceType: ServiceModality,
        specialServiceName: String,
        customClientName: String,
        returnReason: String,
        referenceNoteCode: String,
        workerName: String,
        workerCedula: String,
        specialServiceId: String,
        specialServiceCode: String,
        linkedSourceNoteId: String
    ) -> Unit
) {
    var noteType by remember { mutableStateOf(preset.noteType) }
    var noteScope by remember { mutableStateOf(preset.noteScope) }
    var serviceType by remember { mutableStateOf(preset.serviceType) }

    var selectedSourceNote by remember {
        mutableStateOf(
            preset.sourceNote ?: if (preset.noteType == DeliveryNoteType.RETORNO) outboundNotes.firstOrNull() else null
        )
    }
    var sourceNoteMenuOpen by remember { mutableStateOf(false) }

    val initialClient = remember(clients, preset, selectedSourceNote) {
        val src = selectedSourceNote ?: preset.sourceNote
        src?.let { s -> clients.firstOrNull { it.id == s.clientId } } ?: clients.firstOrNull()
    }
    var selectedClient by remember { mutableStateOf(initialClient) }
    var clientExpanded by remember { mutableStateOf(false) }

    var customClientName by remember { mutableStateOf(preset.customClientName.ifBlank { selectedSourceNote?.clientName.orEmpty() }) }
    var specialServiceId by remember { mutableStateOf(preset.specialServiceId.ifBlank { selectedSourceNote?.specialServiceId.orEmpty() }) }
    var specialServiceCode by remember { mutableStateOf(preset.specialServiceCode.ifBlank { selectedSourceNote?.specialServiceCode.orEmpty() }) }
    var specialServiceName by remember { mutableStateOf(preset.specialServiceName.ifBlank { selectedSourceNote?.specialServiceName.orEmpty() }) }
    var specialSvcMenuOpen by remember { mutableStateOf(false) }

    var workerMenuOpen by remember { mutableStateOf(false) }
    var workerName by remember { mutableStateOf(preset.sourceNote?.workerName ?: "") }
    var workerCedula by remember { mutableStateOf(preset.sourceNote?.workerCedula ?: "") }

    var receiverName by remember {
        mutableStateOf(
            preset.sourceNote?.receiverName
                ?: initialClient?.contactName
                ?: ""
        )
    }
    var carrierName by remember { mutableStateOf(preset.sourceNote?.carrierName?.ifBlank { "Transporte Propio" } ?: "Transporte Propio") }
    var returnReason by remember { mutableStateOf("") }
    var referenceNoteCode by remember { mutableStateOf(preset.referenceNoteCode.ifBlank { selectedSourceNote?.controlNumber.orEmpty() }) }
    var notes by remember { mutableStateOf("") }

    var productSearch by remember { mutableStateOf("") }
    val sortedProducts = remember(products, noteScope, productSearch) {
        val base = if (noteScope == DeliveryNoteScope.EPP_UNIFORMES) {
            products.sortedByDescending { p ->
                val text = "${p.category} ${p.sku} ${p.description}".lowercase(Locale.ROOT)
                text.contains("epp") || text.contains("uniform") || text.contains("bota") ||
                    text.contains("guante") || text.contains("camisa") || text.contains("pantal") || text.contains("kimono")
            }
        } else {
            products.sortedBy { it.description.lowercase(Locale.ROOT) }
        }
        val q = productSearch.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) base else base.filter {
            it.description.lowercase(Locale.ROOT).contains(q) || it.sku.lowercase(Locale.ROOT).contains(q)
        }
    }
    var selectedProduct by remember(sortedProducts) { mutableStateOf(sortedProducts.firstOrNull() ?: products.first()) }
    var productExpanded by remember { mutableStateOf(false) }
    var qtyInput by remember { mutableStateOf("1") }

    val productsById = remember(products) { products.associateBy { it.id } }
    val productsBySku = remember(products) { products.associateBy { it.sku.trim().uppercase(Locale.ROOT) } }

    fun extractItemsFromSourceNote(src: DeliveryNote?): List<Pair<Product, Double>> {
        if (src == null) return emptyList()
        return src.parsedItems().mapNotNull { item ->
            val prod = productsById[item.productId]
                ?: productsBySku[item.sku.trim().uppercase(Locale.ROOT)]
            if (prod != null && item.quantity > 0.0) prod to item.quantity else null
        }
    }

    val lines = remember {
        mutableStateListOf<Pair<Product, Double>>().apply {
            addAll(extractItemsFromSourceNote(selectedSourceNote))
        }
    }
    val maxReturnQtyByProductId = remember(selectedSourceNote) {
        extractItemsFromSourceNote(selectedSourceNote).associate { (p, q) -> p.id to q }
    }
    var stockError by remember { mutableStateOf<String?>(null) }

    val isReturn = noteType == DeliveryNoteType.RETORNO
    val isSpecial = serviceType == ServiceModality.SERVICIO_ESPECIAL
    val isEppOrMixed = noteScope == DeliveryNoteScope.EPP_UNIFORMES || noteScope == DeliveryNoteScope.MIXTO

    val totalUsd = lines.sumOf { (p, q) -> p.averageCostUsd * q }
    val structuredForClient = remember(clientDotations, selectedClient?.id) {
        val cid = selectedClient?.id.orEmpty()
        if (cid.isBlank()) emptyList() else clientDotations.filter { it.clientId == cid }
    }
    val hasDotation = !isSpecial && !isReturn && selectedClient != null &&
        (structuredForClient.isNotEmpty() || selectedClient!!.dotationSummary.contains(":"))

    val previewPrefix = when {
        isReturn && noteScope == DeliveryNoteScope.EPP_UNIFORMES -> "NR-EPP"
        isReturn && noteScope == DeliveryNoteScope.MIXTO -> "NR-MIX"
        isReturn -> "NR-${company.prefixNe.removePrefix("NE-").ifBlank { "GRL" }}"
        isSpecial && noteScope == DeliveryNoteScope.MIXTO -> "SE-MIX"
        isSpecial -> "SE-${company.prefixNe}"
        noteScope == DeliveryNoteScope.EPP_UNIFORMES -> "NE-EPP"
        noteScope == DeliveryNoteScope.MIXTO -> "NE-MIX"
        else -> company.prefixNe
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "${if (isReturn) "Nota de Retorno" else "Nota de Entrega"} ($previewPrefix-2026-${"%04d".format(company.nextNeNumber)})"
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("1. Tipo de Documento", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DeliveryNoteType.entries.forEach { t ->
                        FilterChip(
                            selected = noteType == t,
                            onClick = {
                                noteType = t
                                stockError = null
                                if (t == DeliveryNoteType.RETORNO && selectedSourceNote == null && outboundNotes.isNotEmpty()) {
                                    val firstOut = outboundNotes.first()
                                    selectedSourceNote = firstOut
                                    referenceNoteCode = firstOut.controlNumber
                                    noteScope = firstOut.scopeEnum()
                                    serviceType = firstOut.serviceModalityEnum()
                                    customClientName = firstOut.clientName
                                    specialServiceId = firstOut.specialServiceId
                                    specialServiceCode = firstOut.specialServiceCode
                                    specialServiceName = firstOut.specialServiceName
                                    selectedClient = clients.firstOrNull { it.id == firstOut.clientId }
                                    lines.clear()
                                    lines.addAll(extractItemsFromSourceNote(firstOut))
                                }
                            },
                            label = { Text(t.label) },
                            modifier = Modifier.testTag("note_type_${t.code.lowercase()}")
                        )
                    }
                }

                // Mandatory source delivery note anchor when creating a Return Note
                if (isReturn) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CyanContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Nota de Entrega Origen (Obligatoria) *", style = MaterialTheme.typography.labelLarge, color = CyanSecondary, fontWeight = FontWeight.Bold)
                            if (outboundNotes.isEmpty()) {
                                Text(
                                    text = "No hay Notas de Entrega previas emitidas. Solo puedes retornar ítems previamente entregados.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CrimsonDanger
                                )
                            } else {
                                OutlinedButton(
                                    onClick = { sourceNoteMenuOpen = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("return_source_note_selector")
                                ) {
                                    Text(
                                        text = selectedSourceNote?.let { "${it.controlNumber} — ${it.clientName}" } ?: "Seleccionar nota entregada...",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                DropdownMenu(expanded = sourceNoteMenuOpen, onDismissRequest = { sourceNoteMenuOpen = false }) {
                                    outboundNotes.forEach { out ->
                                        val clientInactive = clients.firstOrNull { it.id == out.clientId }?.active == false
                                        val tag = when {
                                            out.isSpecialService() -> "Serv. Especial"
                                            clientInactive -> "Cliente Inactivo"
                                            else -> "Serv. Fijo"
                                        }
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text("${out.controlNumber} • ${out.clientName}", fontWeight = FontWeight.SemiBold)
                                                    Text("$tag • ${out.parsedItems().size} ítem(s) • ${formatTimestamp(out.createdAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            },
                                            onClick = {
                                                selectedSourceNote = out
                                                referenceNoteCode = out.controlNumber
                                                noteScope = out.scopeEnum()
                                                serviceType = out.serviceModalityEnum()
                                                customClientName = out.clientName
                                                specialServiceId = out.specialServiceId
                                                specialServiceCode = out.specialServiceCode
                                                specialServiceName = out.specialServiceName
                                                selectedClient = clients.firstOrNull { it.id == out.clientId }
                                                if (receiverName.isBlank()) receiverName = out.receiverName
                                                lines.clear()
                                                lines.addAll(extractItemsFromSourceNote(out))
                                                stockError = null
                                                sourceNoteMenuOpen = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Text("2. Categoría de Inventario", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DeliveryNoteScope.entries.forEach { sc ->
                        FilterChip(
                            selected = noteScope == sc,
                            onClick = { noteScope = sc },
                            label = {
                                Text(
                                    when (sc) {
                                        DeliveryNoteScope.MATERIALES -> "Productos/Mat."
                                        DeliveryNoteScope.EPP_UNIFORMES -> "EPP y Uniformes"
                                        DeliveryNoteScope.MIXTO -> "Mixto (Prod. + EPP)"
                                    }
                                )
                            },
                            modifier = Modifier.testTag("note_scope_${sc.code.lowercase()}")
                        )
                    }
                }

                Text("3. Modalidad de Servicio", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ServiceModality.entries.forEach { mod ->
                        FilterChip(
                            selected = serviceType == mod,
                            onClick = {
                                serviceType = mod
                                if (mod == ServiceModality.SERVICIO_ESPECIAL && noteScope == DeliveryNoteScope.MATERIALES) {
                                    noteScope = DeliveryNoteScope.MIXTO
                                }
                            },
                            label = { Text(mod.label) },
                            modifier = Modifier.testTag("note_modality_${mod.code.lowercase()}")
                        )
                    }
                }

                if (isSpecial) {
                    if (specialServices.isNotEmpty()) {
                        OutlinedButton(onClick = { specialSvcMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Vincular Serv. Especial: ${specialServiceName.ifBlank { "Elegir o escribir abajo" }}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        DropdownMenu(expanded = specialSvcMenuOpen, onDismissRequest = { specialSvcMenuOpen = false }) {
                            specialServices.forEach { svc ->
                                DropdownMenuItem(
                                    text = { Text("${svc.serviceCode} • ${svc.clientName}") },
                                    onClick = {
                                        specialServiceId = svc.id
                                        specialServiceCode = svc.serviceCode
                                        customClientName = svc.clientName
                                        specialServiceName = "${svc.serviceCode} — ${svc.serviceDescription}"
                                        if (receiverName.isBlank()) receiverName = svc.supervisorName.ifBlank { svc.clientName }
                                        specialSvcMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = customClientName,
                        onValueChange = { customClientName = it },
                        label = { Text("Cliente Eventual (No Fijo) *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = specialServiceName,
                        onValueChange = { specialServiceName = it },
                        label = { Text("Nombre / Descripción del Servicio Especial") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    if (clients.isNotEmpty()) {
                        OutlinedButton(onClick = { clientExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Cliente / Sede: ${selectedClient?.name ?: "Seleccionar"}")
                        }
                        DropdownMenu(expanded = clientExpanded, onDismissRequest = { clientExpanded = false }) {
                            clients.forEach { cli ->
                                DropdownMenuItem(
                                    text = { Text(if (cli.active) cli.name else "${cli.name} (Inactivo)") },
                                    onClick = {
                                        selectedClient = cli
                                        if (receiverName.isBlank()) receiverName = cli.contactName
                                        clientExpanded = false
                                    }
                                )
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = customClientName,
                            onValueChange = { customClientName = it },
                            label = { Text("Cliente / Sede *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (isEppOrMixed) {
                    if (workers.isNotEmpty()) {
                        OutlinedButton(onClick = { workerMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Trabajador EPP (opcional): ${workerName.ifBlank { "Seleccionar del personal" }}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        DropdownMenu(expanded = workerMenuOpen, onDismissRequest = { workerMenuOpen = false }) {
                            workers.forEach { w ->
                                DropdownMenuItem(
                                    text = { Text("${w.fullName} (${w.cedula})") },
                                    onClick = {
                                        workerName = w.fullName
                                        workerCedula = w.cedula
                                        if (receiverName.isBlank()) receiverName = w.fullName
                                        workerMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = workerName,
                            onValueChange = { workerName = it; if (receiverName.isBlank()) receiverName = it },
                            label = { Text("Nombre Trabajador") },
                            singleLine = true,
                            modifier = Modifier.weight(1.2f)
                        )
                        OutlinedTextField(
                            value = workerCedula,
                            onValueChange = { workerCedula = it },
                            label = { Text("Cédula") },
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                }

                if (hasDotation) {
                    OutlinedButton(
                        onClick = {
                            stockError = null
                            lines.clear()
                            var skippedLowStock = 0
                            if (structuredForClient.isNotEmpty()) {
                                structuredForClient.forEach { dot ->
                                    val prod = productsBySku[dot.productSku.trim().uppercase(Locale.ROOT)]
                                    if (prod != null && dot.monthlyQuantity > 0.0) {
                                        if (prod.currentStock >= dot.monthlyQuantity) {
                                            lines.add(prod to dot.monthlyQuantity)
                                        } else skippedLowStock++
                                    }
                                }
                            } else {
                                selectedClient?.dotationSummary?.split(',')?.forEach { token ->
                                    val parts = token.trim().split(':')
                                    if (parts.size == 2) {
                                        val prod = productsBySku[parts[0].trim().uppercase(Locale.ROOT)]
                                        val qty = parts[1].trim().toDoubleOrNull()
                                        if (prod != null && qty != null && qty > 0.0) {
                                            if (prod.currentStock >= qty) lines.add(prod to qty) else skippedLowStock++
                                        }
                                    }
                                }
                            }
                            if (lines.isEmpty()) {
                                stockError = "No hubo stock suficiente para cargar los ítems de la dotación del cliente."
                            } else if (skippedLowStock > 0) {
                                stockError = "Se omitieron $skippedLowStock ítem(s) por stock insuficiente."
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.PlaylistAddCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Cargar dotación del cliente")
                    }
                }

                OutlinedTextField(
                    value = receiverName,
                    onValueChange = { receiverName = it },
                    label = { Text(if (isReturn) "Quien Devuelve / Entrega *" else "Receptor *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = carrierName,
                    onValueChange = { carrierName = it },
                    label = { Text("Transporte / Chofer") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (isReturn) {
                    OutlinedTextField(
                        value = returnReason,
                        onValueChange = { returnReason = it },
                        label = { Text("Motivo del Retorno *") },
                        placeholder = { Text("Ej. Sobrante de obra, cierre de servicio, egreso de personal") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("return_reason_input")
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones") },
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider()
                Text(
                    if (isReturn) "Ítems a Retornar (+Stock Kardex)" else "Agregar Ítems por Descripción (-Stock Kardex)",
                    style = MaterialTheme.typography.titleSmall
                )

                if (!isReturn) {
                    OutlinedTextField(
                        value = productSearch,
                        onValueChange = { productSearch = it },
                        label = { Text("Buscar producto por descripción") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delivery_product_search_input")
                    )
                    OutlinedButton(onClick = { productExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "${selectedProduct.description} (Disp: ${formatQty(selectedProduct.currentStock)} ${selectedProduct.uom})",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    DropdownMenu(expanded = productExpanded, onDismissRequest = { productExpanded = false }) {
                        sortedProducts.take(50).forEach { prod ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(prod.description, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                        Text("Cód. ${prod.sku} • Disp: ${formatQty(prod.currentStock)} ${prod.uom}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                },
                                onClick = { selectedProduct = prod; productExpanded = false }
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = qtyInput,
                            onValueChange = { qtyInput = it },
                            label = { Text("Cant.") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            val qty = qtyInput.replace(',', '.').toDoubleOrNull() ?: 0.0
                            if (qty <= 0.0) {
                                stockError = "Ingresa una cantidad válida."
                            } else if (qty > selectedProduct.currentStock) {
                                stockError = "Stock insuficiente (${formatQty(selectedProduct.currentStock)} ${selectedProduct.uom})."
                            } else {
                                stockError = null
                                lines.removeAll { it.first.id == selectedProduct.id }
                                lines.add(selectedProduct to qty)
                            }
                        }) { Text("+ Añadir") }
                    }
                }

                if (stockError != null) {
                    Text(stockError!!, style = MaterialTheme.typography.bodySmall, color = CrimsonDanger)
                }

                lines.forEachIndexed { idx, (prod, qty) ->
                    val maxAllowed = if (isReturn) maxReturnQtyByProductId[prod.id] else null
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = prod.description.ifBlank { prod.sku },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Cód. ${prod.sku} • ${formatQty(qty)} ${prod.uom}" +
                                    if (maxAllowed != null) " (Entregado: ${formatQty(maxAllowed)})" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isReturn) {
                            var returnQtyTxt by remember(prod.id, selectedSourceNote?.id) { mutableStateOf(formatQty(qty)) }
                            OutlinedTextField(
                                value = returnQtyTxt,
                                onValueChange = { txt ->
                                    returnQtyTxt = txt
                                    val parsed = txt.replace(',', '.').toDoubleOrNull()
                                    if (parsed != null && parsed > 0.0) {
                                        val capped = if (maxAllowed != null) parsed.coerceAtMost(maxAllowed) else parsed
                                        lines[idx] = prod to capped
                                    }
                                },
                                label = { Text("Ret.") },
                                singleLine = true,
                                modifier = Modifier.width(74.dp)
                            )
                        }
                        IconButton(onClick = { lines.removeAll { it.first.id == prod.id } }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Quitar ítem")
                        }
                    }
                }

                if (lines.isNotEmpty()) {
                    Text(
                        text = "${if (isReturn) "Valor retorno" else "Total despacho"}: ${formatUsd(totalUsd)} (${formatBs(totalUsd, bcvRate)})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            val hasClient = if (isSpecial) customClientName.trim().length >= 2 else (selectedClient != null || customClientName.trim().length >= 2)
            val returnOk = !isReturn || (selectedSourceNote != null && returnReason.trim().length >= 2)
            Button(
                onClick = {
                    onEmit(
                        if (isSpecial) null else selectedClient,
                        receiverName,
                        carrierName,
                        notes,
                        lines.toList(),
                        noteType,
                        noteScope,
                        serviceType,
                        specialServiceName,
                        customClientName,
                        returnReason,
                        referenceNoteCode,
                        workerName,
                        workerCedula,
                        specialServiceId,
                        specialServiceCode,
                        selectedSourceNote?.id.orEmpty()
                    )
                },
                enabled = hasClient && receiverName.trim().length >= 2 && lines.isNotEmpty() && returnOk,
                modifier = Modifier.testTag("confirm_emit_delivery_note_button")
            ) {
                Text(if (isReturn) "Registrar Retorno (+Stock)" else "Emitir y Descontar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun VoidDeliveryNoteDialog(
    note: DeliveryNote,
    onDismiss: () -> Unit,
    onConfirmVoid: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Anular ${note.controlNumber}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (note.isReturnNote()) {
                        "Al anular esta Nota de Retorno, las unidades reingresadas se descontarán nuevamente del Kardex."
                    } else {
                        "Al anular esta Nota de Entrega, el stock de todos los productos se reversará automáticamente en el Kardex."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Motivo obligatorio de anulación *") }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmVoid(reason) },
                enabled = reason.trim().length >= 3,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger)
            ) { Text("Confirmar Anulación") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}

@Composable
private fun DeliveryReceiptDialog(
    company: Company,
    note: DeliveryNote,
    savedTemplateOverrides: PdfTextOverrides? = null,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val items = note.parsedItems()
    val pdfFileName = "${note.controlNumber}.pdf"
    val isReturn = note.isReturnNote()
    val docTitle = if (isReturn) "Nota de Retorno" else "Nota de Entrega"

    var showVisualPdfPreview by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CompanyLogoBadge(companyName = company.shortName.ifBlank { company.name }, size = 34.dp, company = company)
                Text("$docTitle ${note.controlNumber}")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(company.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("RIF: ${company.rif} • ${company.fiscalAddress}", style = MaterialTheme.typography.bodySmall)
                HorizontalDivider()
                Text("Cliente / Origen: ${note.clientName}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text("Categoría: ${note.scopeEnum().label} • ${note.serviceModalityEnum().label}", style = MaterialTheme.typography.bodySmall)
                if (note.specialServiceName.isNotBlank()) {
                    Text("Servicio Especial: ${note.specialServiceName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                if (note.workerName.isNotBlank()) {
                    Text("Trabajador: ${note.workerName} (${note.workerCedula})", style = MaterialTheme.typography.bodySmall)
                }
                if (note.returnReason.isNotBlank()) {
                    Text("Motivo retorno: ${note.returnReason}", style = MaterialTheme.typography.bodySmall, color = CyanSecondary)
                }
                Text("Fecha: ${formatTimestamp(note.createdAt)}", style = MaterialTheme.typography.bodySmall)
                if (note.voided()) {
                    StatusPill("DOCUMENTO ANULADO", CrimsonContainer, CrimsonDanger)
                }
                HorizontalDivider()
                items.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.description.ifBlank { item.sku }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text("Cód. ${item.sku}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${formatQty(item.quantity)} ${item.uom}", style = MaterialTheme.typography.labelMedium)
                    }
                }
                HorizontalDivider()
                Text(
                    "Valor Ref.: ${formatUsd(note.totalUsd)} • ${formatBs(note.totalUsd, note.bcvRateAtIssue)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(4.dp))
                Text("Bloque de 3 Firmas en PDF:", style = MaterialTheme.typography.labelLarge)
                Text(
                    if (isReturn) {
                        "Devuelto por: ${note.workerName.ifBlank { note.receiverName }}\nTransportado: ${note.carrierName.ifBlank { "_______________" }}\nRecibido Almacén: ${note.dispatcherName}"
                    } else {
                        "Despachado: ${note.dispatcherName}\nTransportado: ${note.carrierName.ifBlank { "_______________" }}\nRecibido: ${note.receiverName}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { showVisualPdfPreview = true },
                modifier = Modifier.testTag("share_delivery_pdf_button")
            ) {
                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Vista Previa PDF")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )

    if (showVisualPdfPreview) {
        val initial = PdfTextOverrides(
            title = savedTemplateOverrides?.title?.ifBlank { docTitle.uppercase(Locale.ROOT) } ?: docTitle.uppercase(Locale.ROOT),
            headerNote = savedTemplateOverrides?.headerNote?.ifBlank { company.pdfHeaderNote } ?: company.pdfHeaderNote,
            introText = savedTemplateOverrides?.introText?.ifBlank { company.pdfDeliveryIntro } ?: company.pdfDeliveryIntro,
            observations = note.notes.ifBlank { savedTemplateOverrides?.observations.orEmpty() },
            footerNote = savedTemplateOverrides?.footerNote?.ifBlank { company.pdfFooterNote } ?: company.pdfFooterNote
        )
        PdfPreviewDialog(
            documentTitle = "$docTitle ${note.controlNumber}",
            fileName = pdfFileName,
            shareSubject = "$docTitle ${note.controlNumber}",
            initialOverrides = initial,
            buildPdf = { ov -> ErpPdfGenerator.buildDeliveryNotePdf(company, note, context, ov) },
            onNotify = onNotify,
            onDismiss = { showVisualPdfPreview = false }
        )
    }
}

