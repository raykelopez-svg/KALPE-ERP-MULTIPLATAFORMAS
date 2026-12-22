package com.kalpe.app.ui.screens

import com.kalpe.app.ui.components.spotlightTarget

import com.kalpe.app.ui.theme.kalpeColors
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.Recycling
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
import androidx.compose.material3.InputChip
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
import androidx.compose.runtime.mutableStateMapOf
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
import com.kalpe.app.data.model.ClientDotationItem
import com.kalpe.app.data.model.ClientSite
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.DeliveryNote
import com.kalpe.app.data.model.DeliveryNoteScope
import com.kalpe.app.data.model.DeliveryNoteType
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.NoteTemplateType
import com.kalpe.app.data.model.PdfTextOverrides
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.SalesStage
import com.kalpe.app.data.model.ServiceModality
import com.kalpe.app.data.model.SpecialInventoryStatus
import com.kalpe.app.data.model.SpecialService
import com.kalpe.app.data.model.SpecialServiceInventoryItem
import com.kalpe.app.data.model.SpecialServiceStatus
import com.kalpe.app.data.model.Worker
import com.kalpe.app.data.pdf.ErpPdfGenerator
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.ui.components.CompanyLogoBadge
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.PdfPreviewDialog
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatBs
import com.kalpe.app.ui.components.formatQty
import com.kalpe.app.ui.components.formatTimestamp
import com.kalpe.app.ui.components.formatUsd
import com.kalpe.app.ui.theme.AmberContainer
import com.kalpe.app.ui.theme.AmberTertiary
import com.kalpe.app.ui.theme.CrimsonContainer
import com.kalpe.app.ui.theme.CrimsonDanger
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot
import java.util.Locale

private enum class DeliveryFilter(val label: String) {
    ALL("Todas"),
    DELIVERIES("Entregas"),
    RETURNS("Retornos"),
    NO_FIJO("Servicio No Fijo"),
    SPECIAL("Servicio Especial"),
    EPP("EPP y Mixto"),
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
    val sourceNote: DeliveryNote? = null,
    val presetDispatchedLines: List<ErpLineItem> = emptyList()
)

private data class SourceNoteReturnStatus(
    val totalPending: Double,
    val totalReturned: Double,
    val totalClosedNonReturned: Double,
    val pendingLines: Int,
    val hasNonReturnClosures: Boolean
)

private fun computeSourceNoteStatus(
    src: DeliveryNote,
    allNotes: List<DeliveryNote>
): SourceNoteReturnStatus {
    val linkedReturns = allNotes.filter { note ->
        note.isReturnNote() && !note.voided() && (
            (src.id.isNotBlank() && note.linkedSourceNoteId == src.id) ||
                (src.controlNumber.isNotBlank() && note.referenceNoteCode.equals(src.controlNumber, ignoreCase = true))
            )
    }
    var totalPending = 0.0
    var totalReturned = 0.0
    var totalClosed = 0.0
    var pendingLines = 0
    var hasClosures = false
    src.parsedItems().forEach { dItem ->
        var ret = 0.0
        var closed = 0.0
        linkedReturns.forEach { rn ->
            rn.parsedItems().forEach { rItem ->
                val samePool = dItem.isFromSpecialPool() == rItem.isFromSpecialPool()
                val sameItem = (dItem.productId.isNotBlank() && dItem.productId == rItem.productId) ||
                    (dItem.sku.isNotBlank() && dItem.sku.equals(rItem.sku, ignoreCase = true))
                if (samePool && sameItem) {
                    ret += rItem.quantity
                    if (rItem.closedWithoutReturn) {
                        hasClosures = true
                        closed += if (rItem.nonReturnedQty > 0.0) rItem.nonReturnedQty else (dItem.quantity - rItem.quantity).coerceAtLeast(0.0)
                    }
                }
            }
        }
        val rem = (dItem.quantity - ret - closed).coerceAtLeast(0.0)
        totalReturned += ret
        totalClosed += closed
        totalPending += rem
        if (rem > 0.0001) pendingLines++
    }
    return SourceNoteReturnStatus(
        totalPending = totalPending,
        totalReturned = totalReturned,
        totalClosedNonReturned = totalClosed,
        pendingLines = pendingLines,
        hasNonReturnClosures = hasClosures
    )
}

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
        assignedWorkers: List<AssignedWorkerRef>,
        specialServiceId: String,
        specialServiceCode: String,
        linkedSourceNoteId: String,
        specialPoolItems: List<Pair<SpecialServiceInventoryItem, Double>>,
        returnDestinations: Map<String, Pair<String, String>>,
        returnClosures: Map<String, com.kalpe.app.data.model.ReturnLineClosure>
    ) -> Unit,
    onVoidDeliveryNote: (DeliveryNote, String, Map<String, Product>, Map<String, SpecialServiceInventoryItem>) -> Unit,
    onUpdateDeliveryNoteDispatch: (DeliveryNote, String) -> Unit = { _, _ -> },
    canDeleteDeliveryNotes: Boolean = false,
    onDeleteDeliveryNoteGerencia: (DeliveryNote, String, Map<String, Product>, Map<String, SpecialServiceInventoryItem>) -> Unit = { _, _, _, _ -> },
    onSaveSpecialService: (
        existingId: String?,
        company: Company,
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
        existingCount: Int,
        assignedMachineryIds: List<String>,
        assignedMachinerySummary: String,
        dispatchedItems: List<ErpLineItem>
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onReconcileSpecialServiceReturn: (
        serviceId: String,
        returnedItems: List<ErpLineItem>,
        missingObservation: String,
        markCompleted: Boolean
    ) -> Unit = { _, _, _, _ -> },
    onUpdateSpecialServiceStatus: (String, SpecialServiceStatus) -> Unit = { _, _ -> },
    onDeleteSpecialService: (String) -> Unit = {},
    onSaveSpecialServiceInventoryItem: (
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
    onDeleteSpecialServiceInventoryItem: (String) -> Unit = {},
    onOpenReturnableInCatalogs: () -> Unit = {},
    hasMoreHistory: Boolean = false,
    isLoadingMoreHistory: Boolean = false,
    onLoadMoreHistory: () -> Unit = {},
    onNotify: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf(DeliveryFilter.ALL) }
    var notesSearchQuery by remember { mutableStateOf("") }
    var notePreset by remember { mutableStateOf<NoteDraftPreset?>(null) }
    var previewNote by remember { mutableStateOf<DeliveryNote?>(null) }
    var voidTarget by remember { mutableStateOf<DeliveryNote?>(null) }
    var deleteTarget by remember { mutableStateOf<DeliveryNote?>(null) }
    var dispatchTarget by remember { mutableStateOf<DeliveryNote?>(null) }

    var showSpecialServiceDialog by remember { mutableStateOf(false) }
    var editingSpecialService by remember { mutableStateOf<SpecialService?>(null) }

    val outboundNotes = remember(snapshot.deliveryNotes) {
        snapshot.deliveryNotes.filter { !it.isReturnNote() && !it.voided() }
    }
    val sourceStatusById = remember(snapshot.deliveryNotes) {
        snapshot.deliveryNotes
            .filter { !it.isReturnNote() && !it.voided() }
            .associate { it.id to computeSourceNoteStatus(it, snapshot.deliveryNotes) }
    }

    val filtered = remember(snapshot.deliveryNotes, filter, notesSearchQuery) {
        snapshot.deliveryNotes.filter { note ->
            val filterMatch = when (filter) {
                DeliveryFilter.ALL -> true
                DeliveryFilter.DELIVERIES -> !note.isReturnNote() && !note.voided()
                DeliveryFilter.RETURNS -> note.isReturnNote() && !note.voided()
                DeliveryFilter.NO_FIJO -> note.serviceModalityEnum() == ServiceModality.SERVICIO_NO_FIJO && !note.voided()
                DeliveryFilter.SPECIAL -> note.isSpecialService() && !note.voided()
                DeliveryFilter.EPP -> (note.isEppScope() || note.isMixedScope()) && !note.voided()
                DeliveryFilter.VOIDED -> note.voided()
            }
            if (!filterMatch) return@filter false
            if (notesSearchQuery.isBlank()) return@filter true
            val itemTokens = note.parsedItems().flatMap { listOf(it.sku, it.description) }
            SearchUtils.matchesNormalized(
                notesSearchQuery,
                note.controlNumber,
                note.clientName,
                note.receiverName,
                note.carrierName,
                note.specialServiceName,
                note.specialServiceCode,
                note.referenceNoteCode,
                note.formattedWorkersSummary(),
                note.serviceModalityEnum().label,
                *itemTokens.toTypedArray()
            )
        }
    }

    val company = snapshot.activeCompany
    val canCreateNote = company != null && (snapshot.products.isNotEmpty() || snapshot.specialServiceInventory.isNotEmpty())

    Scaffold(
        floatingActionButton = {
            if (selectedTab == 0 && canCreateNote) {
                FloatingActionButton(
                    onClick = { notePreset = NoteDraftPreset() },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .testTag("emit_delivery_note_fab")
                        .spotlightTarget("emit_delivery_note_fab")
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
                    modifier = Modifier
                        .testTag("add_special_service_fab")
                        .spotlightTarget("add_special_service_fab")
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
            TabRow(
                selectedTabIndex = selectedTab,
                modifier = Modifier.spotlightTarget("deliveries_tabs_bar")
            ) {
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
                    companyId = company?.id.orEmpty(),
                    services = snapshot.specialServices,
                    specialInventory = snapshot.specialServiceInventory,
                    bcvRate = snapshot.settings.bcvRate,
                    workers = snapshot.workers,
                    linkedNotes = snapshot.deliveryNotes,
                    company = company,
                    onEditService = { svc ->
                        editingSpecialService = svc
                        showSpecialServiceDialog = true
                    },
                    onUpdateStatus = onUpdateSpecialServiceStatus,
                    onDeleteService = onDeleteSpecialService,
                    onReconcileReturn = onReconcileSpecialServiceReturn,
                    onSaveSpecialInventoryItem = onSaveSpecialServiceInventoryItem,
                    onDeleteSpecialInventoryItem = onDeleteSpecialServiceInventoryItem,
                    onOpenReturnableInCatalogs = onOpenReturnableInCatalogs,
                    onDispatchForService = { svc ->
                        if (canCreateNote) {
                            notePreset = NoteDraftPreset(
                                noteType = DeliveryNoteType.ENTREGA,
                                noteScope = DeliveryNoteScope.MIXTO,
                                serviceType = ServiceModality.SERVICIO_ESPECIAL,
                                specialServiceId = svc.id,
                                specialServiceCode = svc.serviceCode,
                                specialServiceName = "${svc.serviceCode} — ${svc.serviceDescription}" +
                                    if (svc.assignedMachinerySummary.isNotBlank()) " [Maquinaria: ${svc.assignedMachinerySummary}]" else "",
                                customClientName = svc.clientName,
                                presetDispatchedLines = svc.parsedDispatchedItems()
                            )
                        } else {
                            onNotify("Agrega productos o materiales retornables antes de emitir una nota.")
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
                                    val defaultSource = outboundNotes.firstOrNull { (sourceStatusById[it.id]?.totalPending ?: 0.0) > 0.0001 }
                                        ?: outboundNotes.first()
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

                OutlinedTextField(
                    value = notesSearchQuery,
                    onValueChange = { notesSearchQuery = it },
                    label = { Text("Buscar nota (código, cliente, trabajador, ítem...)") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (notesSearchQuery.isNotBlank()) {
                            IconButton(onClick = { notesSearchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("delivery_notes_search_input")
                )

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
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
                                returnLifecycleStatus = if (!note.isReturnNote() && !note.voided()) sourceStatusById[note.id] else null,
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
                                onVoid = {
                                    if (note.hasActiveDispatch()) {
                                        onNotify("Candado de transporte: ${note.controlNumber} está en ${note.effectiveDispatchLabel()}. Completa o cancela el viaje antes de anular.")
                                    } else {
                                        voidTarget = note
                                    }
                                },
                                onManageDispatch = { dispatchTarget = note },
                                canDeleteGerencia = canDeleteDeliveryNotes,
                                onDeleteGerencia = { deleteTarget = note }
                            )
                        }
                        if (hasMoreHistory || isLoadingMoreHistory) {
                            item(key = "deliveries_load_more_footer") {
                                OutlinedButton(
                                    onClick = onLoadMoreHistory,
                                    enabled = !isLoadingMoreHistory,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp)
                                        .testTag("deliveries_load_more_button")
                                ) {
                                    if (isLoadingMoreHistory) {
                                        androidx.compose.material3.CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Cargando notas anteriores...")
                                    } else {
                                        Text("Cargar 40 notas anteriores")
                                    }
                                }
                            }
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
            specialInventoryItems = snapshot.specialServiceInventory,
            workers = snapshot.workers,
            specialServices = snapshot.specialServices,
            outboundNotes = outboundNotes,
            allNotes = snapshot.deliveryNotes,
            clientDotations = snapshot.clientDotations,
            bcvRate = snapshot.settings.bcvRate,
            preset = activePreset,
            onDismiss = { notePreset = null },
            onEmit = { client, receiver, carrier, notes, lines, specialLines, nType, nScope, svcType, spName, customClient, retReason, refCode, wName, wCedula, workersList, spId, spCode, linkedSourceId, returnDestinations, returnClosures ->
                onEmitDeliveryNote(
                    company, client, receiver, carrier, notes, lines, snapshot.settings.bcvRate,
                    nType, nScope, svcType, spName, customClient, retReason, refCode, wName, wCedula,
                    workersList, spId, spCode, linkedSourceId, specialLines, returnDestinations, returnClosures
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
                onVoidDeliveryNote(
                    voidTarget!!,
                    reason,
                    snapshot.allProducts.associateBy { it.id },
                    snapshot.specialServiceInventory.associateBy { it.id }
                )
                voidTarget = null
            }
        )
    }

    dispatchTarget?.let { target ->
        var selectedDispatch by remember(target.id) {
            mutableStateOf(target.dispatchStatus.ifBlank { "SIN_DESPACHO" }.uppercase(Locale.ROOT))
        }
        val dispatchOptions = listOf(
            "SIN_DESPACHO" to "Sin despacho",
            "PROGRAMADA" to "Solicitar Ruta a Transporte (Programada)",
            "EN_RUTA" to "Solicitar Despacho Inmediato (En Ruta)",
            "REPROGRAMAR" to "Reprogramar (Enviar a cola Transporte)",
            "ENTREGADA" to "Entregada (Directo sin flota)"
        )
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { dispatchTarget = null },
            title = { Text("Despacho y Transporte — ${target.controlNumber}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Cliente: ${target.clientName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    dispatchOptions.forEach { (code, label) ->
                        val active = selectedDispatch == code
                        Surface(
                            onClick = { selectedDispatch = code },
                            shape = MaterialTheme.shapes.small,
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("dispatch_opt_${code.lowercase(Locale.ROOT)}")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                            )
                        }
                    }
                    if (selectedDispatch in setOf("PROGRAMADA", "EN_RUTA", "REPROGRAMAR") && target.transportTripId.isBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = AmberContainer.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Esta nota aparecerá automáticamente en Transporte → Solicitudes de Despacho Pendientes para asignarle chofer y ruta.",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberTertiary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateDeliveryNoteDispatch(target, selectedDispatch)
                        dispatchTarget = null
                    },
                    modifier = Modifier.testTag("confirm_delivery_dispatch_btn")
                ) {
                    Text("Guardar Despacho")
                }
            },
            dismissButton = {
                TextButton(onClick = { dispatchTarget = null }) { Text("Cancelar") }
            }
        )
    }

    if (deleteTarget != null) {
        val target = deleteTarget!!
        var deleteReason by remember(target.id) { mutableStateOf("") }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Eliminar Nota (Gerencia)", fontWeight = FontWeight.Bold, color = CrimsonDanger) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Vas a eliminar permanentemente ${target.controlNumber} (${target.clientName}). " +
                            if (!target.voided()) "Como está EMITIDA, el inventario y Kardex se reversarán automáticamente y se registrará en Auditoría."
                            else "Esta nota ya estaba ANULADA; se eliminará del listado y quedará respaldada en Auditoría.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = deleteReason,
                        onValueChange = { deleteReason = it },
                        label = { Text("Motivo obligatorio (mín. 3 caracteres)") },
                        singleLine = false,
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("delete_delivery_note_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteDeliveryNoteGerencia(
                            target,
                            deleteReason.trim(),
                            snapshot.allProducts.associateBy { it.id },
                            snapshot.specialServiceInventory.associateBy { it.id }
                        )
                        deleteTarget = null
                    },
                    enabled = deleteReason.trim().length >= 3,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = CrimsonDanger),
                    modifier = Modifier.testTag("confirm_delete_delivery_note_button")
                ) {
                    Text("Eliminar Definitivamente")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancelar") }
            }
        )
    }

    if (showSpecialServiceDialog && company != null) {
        SpecialServiceEditorDialog(
            company = company,
            existing = editingSpecialService,
            existingCount = snapshot.specialServices.size,
            availableMachinery = snapshot.machineryAssets,
            workers = snapshot.workers,
            clients = snapshot.clients,
            products = snapshot.products,
            specialInventory = snapshot.specialServiceInventory,
            wonSalesOpportunities = snapshot.salesOpportunities.filter { it.stageEnum() == SalesStage.GANADO },
            onDismiss = { showSpecialServiceDialog = false },
            onSave = { existingId, code, client, loc, mapsUrl, lat, lng, desc, date, durDays, endD, sup, salesId, salesCode, transportMod, workersList, cost, billed, status, notes, machIds, machSummary, dispatchedItems ->
                onSaveSpecialService(
                    existingId, company, code, client, loc, mapsUrl, lat, lng, desc, date, durDays, endD,
                    sup, salesId, salesCode, transportMod, workersList, cost, billed, status, notes,
                    snapshot.specialServices.size, machIds, machSummary, dispatchedItems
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
    returnLifecycleStatus: SourceNoteReturnStatus? = null,
    onPreview: () -> Unit,
    onCreateReturnFromNote: () -> Unit,
    onVoid: () -> Unit,
    onManageDispatch: () -> Unit = {},
    canDeleteGerencia: Boolean = false,
    onDeleteGerencia: () -> Unit = {}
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
                    StatusPill("Mixto (Productos y EPP)", AmberContainer, AmberTertiary)
                } else if (note.isEppScope()) {
                    StatusPill("EPP y Uniformes", AmberContainer, AmberTertiary)
                }
                if (note.isSpecialService()) {
                    StatusPill("Servicio Especial", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                } else if (note.serviceModalityEnum() == ServiceModality.SERVICIO_NO_FIJO) {
                    StatusPill("Servicio No Fijo", AmberContainer, AmberTertiary)
                }
                val reusableCount = parsed.count { it.isFromSpecialPool() }
                if (reusableCount > 0) {
                    StatusPill("Retornable ($reusableCount)", CyanContainer, CyanSecondary)
                }
                if (note.referenceNoteCode.isNotBlank()) {
                    StatusPill("Referencia: ${note.referenceNoteCode}", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!note.voided() && !isReturn) {
                    val dispatchUpper = note.dispatchStatus.uppercase(Locale.ROOT)
                    when {
                        dispatchUpper == "ENTREGADA" -> StatusPill(note.effectiveDispatchLabel(), EmeraldContainer, EmeraldSuccess)
                        note.isQueuedForTransport() -> StatusPill(note.effectiveDispatchLabel(), AmberContainer, AmberTertiary)
                        note.hasActiveDispatch() -> StatusPill(note.effectiveDispatchLabel(), CyanContainer, CyanSecondary)
                        dispatchUpper == "REPROGRAMAR" -> StatusPill(note.effectiveDispatchLabel(), AmberContainer, AmberTertiary)
                    }
                    if (returnLifecycleStatus != null && (returnLifecycleStatus.totalReturned > 0.0001 || returnLifecycleStatus.totalClosedNonReturned > 0.0001)) {
                        when {
                            returnLifecycleStatus.totalPending <= 0.0001 && returnLifecycleStatus.hasNonReturnClosures ->
                                StatusPill("Cerrada / Conciliada", EmeraldContainer, EmeraldSuccess)
                            returnLifecycleStatus.totalPending <= 0.0001 ->
                                StatusPill("Retornada 100%", EmeraldContainer, EmeraldSuccess)
                            else ->
                                StatusPill("Retorno Parcial (${returnLifecycleStatus.pendingLines} pend.)", AmberContainer, AmberTertiary)
                        }
                    }
                } else if (!note.voided() && isReturn && parsed.any { it.closedWithoutReturn }) {
                    StatusPill("Con Cierre / No Retorno", AmberContainer, AmberTertiary)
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
            val workersSummary = note.formattedWorkersSummary()
            if (workersSummary.isNotBlank()) {
                Text(
                    text = "Trabajadores: $workersSummary",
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
                    color = kalpeColors.slate
                )
            }
            if (isReturn) {
                parsed.filter { it.closedWithoutReturn && it.nonReturnReason.isNotBlank() }.take(2).forEach { closedIt ->
                    Text(
                        text = "No retornó (${formatQty(closedIt.nonReturnedQty)} ${closedIt.uom}) ${closedIt.description}: ${closedIt.nonReturnReason}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberTertiary
                    )
                }
            }
            if (note.voided() && note.voidReason.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Motivo anulación: ${note.voidReason}",
                    style = MaterialTheme.typography.labelSmall,
                    color = kalpeColors.danger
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
                        OutlinedButton(
                            onClick = onManageDispatch,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("dispatch_delivery_note_${note.id}")
                        ) {
                            Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Ruta")
                        }
                        if (returnLifecycleStatus == null || returnLifecycleStatus.totalPending > 0.0001) {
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
                    }
                    if (!note.voided()) {
                        val locked = note.hasActiveDispatch()
                        IconButton(
                            onClick = onVoid,
                            modifier = Modifier.testTag("void_delivery_note_${note.id}")
                        ) {
                            Icon(
                                imageVector = if (locked) Icons.Rounded.Lock else Icons.Rounded.Block,
                                contentDescription = if (locked) "Bloqueada por viaje de transporte activo" else "Anular nota",
                                tint = if (locked) kalpeColors.warning else kalpeColors.danger
                            )
                        }
                    }
                    if (canDeleteGerencia) {
                        IconButton(
                            onClick = onDeleteGerencia,
                            modifier = Modifier.testTag("delete_delivery_note_${note.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Eliminar nota (Gerencia)",
                                tint = CrimsonDanger
                            )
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
    specialInventoryItems: List<SpecialServiceInventoryItem>,
    workers: List<Worker>,
    specialServices: List<SpecialService>,
    outboundNotes: List<DeliveryNote>,
    allNotes: List<DeliveryNote> = outboundNotes,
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
        specialLines: List<Pair<SpecialServiceInventoryItem, Double>>,
        noteType: DeliveryNoteType,
        noteScope: DeliveryNoteScope,
        serviceType: ServiceModality,
        specialServiceName: String,
        customClientName: String,
        returnReason: String,
        referenceNoteCode: String,
        workerName: String,
        workerCedula: String,
        assignedWorkers: List<AssignedWorkerRef>,
        specialServiceId: String,
        specialServiceCode: String,
        linkedSourceNoteId: String,
        returnDestinations: Map<String, Pair<String, String>>,
        returnClosures: Map<String, com.kalpe.app.data.model.ReturnLineClosure>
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

    val selectedWorkers = remember {
        mutableStateListOf<AssignedWorkerRef>().apply {
            val fromSource = preset.sourceNote?.parsedAssignedWorkers().orEmpty()
            if (fromSource.isNotEmpty()) {
                addAll(fromSource)
            } else if (preset.specialServiceId.isNotBlank()) {
                val fromSvc = specialServices.firstOrNull { it.id == preset.specialServiceId }?.parsedWorkers().orEmpty()
                addAll(fromSvc)
            }
        }
    }
    var workerMenuOpen by remember { mutableStateOf(false) }
    var workerName by remember { mutableStateOf("") }
    var workerCedula by remember { mutableStateOf("") }

    var receiverName by remember {
        mutableStateOf(
            preset.sourceNote?.receiverName
                ?: initialClient?.contactName
                ?: ""
        )
    }
    var carrierName by remember { mutableStateOf(preset.sourceNote?.carrierName?.ifBlank { "Transporte Propio" } ?: "Transporte Propio") }
    var returnReason by remember {
        mutableStateOf(
            if (preset.noteType == DeliveryNoteType.RETORNO && selectedSourceNote != null) {
                "Retorno de entrega ${selectedSourceNote!!.controlNumber}"
            } else ""
        )
    }
    var referenceNoteCode by remember { mutableStateOf(preset.referenceNoteCode.ifBlank { selectedSourceNote?.controlNumber.orEmpty() }) }
    var notes by remember { mutableStateOf("") }

    var useSpecialPool by remember { mutableStateOf(false) }
    val sortedProducts = remember(products, noteScope) {
        if (noteScope == DeliveryNoteScope.EPP_UNIFORMES) {
            products.sortedByDescending { p ->
                val text = "${p.category} ${p.sku} ${p.description}".lowercase(Locale.ROOT)
                text.contains("epp") || text.contains("uniform") || text.contains("bota") ||
                    text.contains("guante") || text.contains("camisa") || text.contains("pantal") || text.contains("kimono")
            }
        } else {
            products.sortedBy { it.description.lowercase(Locale.ROOT) }
        }
    }
    val sortedSpecialItems = remember(specialInventoryItems) {
        specialInventoryItems.sortedBy { it.name.lowercase(Locale.ROOT) }
    }
    var selectedProduct by remember(sortedProducts, products) { mutableStateOf(sortedProducts.firstOrNull() ?: products.firstOrNull()) }
    var selectedSpecialItem by remember(sortedSpecialItems, specialInventoryItems) {
        mutableStateOf(sortedSpecialItems.firstOrNull() ?: specialInventoryItems.firstOrNull())
    }
    var productExpanded by remember { mutableStateOf(false) }
    var qtyInput by remember { mutableStateOf("1") }

    val productsById = remember(products) { products.associateBy { it.id } }
    val productsBySku = remember(products) { products.associateBy { it.sku.trim().uppercase(Locale.ROOT) } }
    val specialById = remember(specialInventoryItems) { specialInventoryItems.associateBy { it.id } }
    val specialByCode = remember(specialInventoryItems) { specialInventoryItems.associateBy { it.code.trim().uppercase(Locale.ROOT) } }

    fun lineMatchKey(item: ErpLineItem): String =
        (if (item.isFromSpecialPool()) "SP|" else "MN|") +
            item.productId.ifBlank { item.sku.trim().uppercase(Locale.ROOT) }

    val alreadyReturnedByKey = remember(selectedSourceNote?.id, allNotes) {
        val src = selectedSourceNote ?: return@remember emptyMap<String, Double>()
        val linkedReturns = allNotes.filter { note ->
            note.isReturnNote() && !note.voided() && (
                (src.id.isNotBlank() && note.linkedSourceNoteId == src.id) ||
                    (src.controlNumber.isNotBlank() && note.referenceNoteCode.equals(src.controlNumber, ignoreCase = true))
                )
        }
        val totals = mutableMapOf<String, Double>()
        linkedReturns.forEach { ret ->
            ret.parsedItems().forEach { item ->
                val accounted = item.quantity + (if (item.closedWithoutReturn) item.nonReturnedQty else 0.0)
                val byIdKey = (if (item.isFromSpecialPool()) "SP|" else "MN|") + item.productId
                val bySkuKey = (if (item.isFromSpecialPool()) "SP|" else "MN|") + item.sku.trim().uppercase(Locale.ROOT)
                if (item.productId.isNotBlank()) totals[byIdKey] = (totals[byIdKey] ?: 0.0) + accounted
                if (item.sku.isNotBlank()) totals[bySkuKey] = (totals[bySkuKey] ?: 0.0) + accounted
            }
        }
        totals
    }

    fun remainingForSourceLine(item: ErpLineItem): Double {
        val byId = if (item.productId.isNotBlank()) {
            alreadyReturnedByKey[(if (item.isFromSpecialPool()) "SP|" else "MN|") + item.productId]
        } else null
        val bySku = if (item.sku.isNotBlank()) {
            alreadyReturnedByKey[(if (item.isFromSpecialPool()) "SP|" else "MN|") + item.sku.trim().uppercase(Locale.ROOT)]
        } else null
        val retQty = maxOf(byId ?: 0.0, bySku ?: 0.0)
        return (item.quantity - retQty).coerceAtLeast(0.0)
    }

    fun resolveSourceProduct(item: ErpLineItem): Product =
        productsById[item.productId]
            ?: productsBySku[item.sku.trim().uppercase(Locale.ROOT)]
            ?: Product(
                id = item.productId.ifBlank { item.sku },
                userId = company.userId,
                companyId = company.id,
                sku = item.sku,
                description = item.description,
                uom = item.uom,
                averageCostUsd = item.unitCostUsd
            )

    fun extractItemsFromSourceNote(src: DeliveryNote?): List<Pair<Product, Double>> {
        if (src == null) return emptyList()
        return src.parsedItems()
            .filter { !it.isFromSpecialPool() }
            .mapNotNull { item ->
                val rem = remainingForSourceLine(item)
                if (rem > 0.0001) resolveSourceProduct(item) to rem else null
            }
    }

    fun extractSpecialFromSourceNote(src: DeliveryNote?): List<Pair<SpecialServiceInventoryItem, Double>> {
        if (src == null) return emptyList()
        return src.parsedItems()
            .filter { it.isFromSpecialPool() }
            .mapNotNull { item ->
                val sItem = specialById[item.productId]
                    ?: specialByCode[item.sku.trim().uppercase(Locale.ROOT)]
                val rem = remainingForSourceLine(item)
                if (sItem != null && rem > 0.0001) sItem to rem else null
            }
    }

    val lines = remember {
        mutableStateListOf<Pair<Product, Double>>().apply {
            val fromSrc = extractItemsFromSourceNote(selectedSourceNote)
            if (fromSrc.isNotEmpty()) {
                addAll(fromSrc)
            } else if (preset.noteType == DeliveryNoteType.ENTREGA && preset.presetDispatchedLines.isNotEmpty()) {
                preset.presetDispatchedLines.filter { !it.isFromSpecialPool() }.forEach { line ->
                    val prod = productsById[line.productId] ?: productsBySku[line.sku.trim().uppercase(Locale.ROOT)]
                    if (prod != null && prod.currentStock >= line.quantity && line.quantity > 0.0) {
                        add(prod to line.quantity)
                    }
                }
            }
        }
    }
    val specialLines = remember {
        mutableStateListOf<Pair<SpecialServiceInventoryItem, Double>>().apply {
            val fromSrc = extractSpecialFromSourceNote(selectedSourceNote)
            if (fromSrc.isNotEmpty()) {
                addAll(fromSrc)
            } else if (preset.noteType == DeliveryNoteType.ENTREGA && preset.presetDispatchedLines.isNotEmpty()) {
                preset.presetDispatchedLines.filter { it.isFromSpecialPool() }.forEach { line ->
                    val sItem = specialById[line.productId] ?: specialByCode[line.sku.trim().uppercase(Locale.ROOT)]
                    if (sItem != null && sItem.availableQuantity >= line.quantity && line.quantity > 0.0) {
                        add(sItem to line.quantity)
                    }
                }
            }
        }
    }
    val maxReturnQtyByProductId = remember(selectedSourceNote?.id, alreadyReturnedByKey) {
        extractItemsFromSourceNote(selectedSourceNote).associate { (p, q) -> p.id to q }
    }
    val maxReturnQtyBySpecialId = remember(selectedSourceNote?.id, alreadyReturnedByKey) {
        extractSpecialFromSourceNote(selectedSourceNote).associate { (s, q) -> s.id to q }
    }
    val returnTargets = remember { mutableStateMapOf<String, String>() }
    val itemObservations = remember { mutableStateMapOf<String, String>() }
    val closedNonReturnItems = remember { mutableStateMapOf<String, Boolean>() }
    val closeRemainderChecked = remember { mutableStateMapOf<String, Boolean>() }
    val nonReturnReasons = remember { mutableStateMapOf<String, String>() }
    val nonReturnPresets = remember {
        listOf("Consumido en servicio", "Dañado / Deteriorado", "Extraviado", "Permanece en sede", "Facturado al cliente")
    }
    var stockError by remember { mutableStateOf<String?>(null) }

    val isReturn = noteType == DeliveryNoteType.RETORNO
    val isSpecial = serviceType == ServiceModality.SERVICIO_ESPECIAL
    val isNoFijo = serviceType == ServiceModality.SERVICIO_NO_FIJO

    val totalUsd = lines.sumOf { (p, q) -> p.averageCostUsd * q } + specialLines.sumOf { (s, q) -> s.unitValueUsd * q }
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
        isNoFijo -> "NF-${company.prefixNe}"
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
                                    val firstOut = outboundNotes.firstOrNull { computeSourceNoteStatus(it, allNotes).totalPending > 0.0001 }
                                        ?: outboundNotes.first()
                                    selectedSourceNote = firstOut
                                    referenceNoteCode = firstOut.controlNumber
                                    noteScope = firstOut.scopeEnum()
                                    serviceType = firstOut.serviceModalityEnum()
                                    customClientName = firstOut.clientName
                                    specialServiceId = firstOut.specialServiceId
                                    specialServiceCode = firstOut.specialServiceCode
                                    specialServiceName = firstOut.specialServiceName
                                    selectedClient = clients.firstOrNull { it.id == firstOut.clientId }
                                    if (returnReason.isBlank()) returnReason = "Retorno de entrega ${firstOut.controlNumber}"
                                    lines.clear()
                                    lines.addAll(extractItemsFromSourceNote(firstOut))
                                    specialLines.clear()
                                    specialLines.addAll(extractSpecialFromSourceNote(firstOut))
                                    closedNonReturnItems.clear()
                                    closeRemainderChecked.clear()
                                    nonReturnReasons.clear()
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
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Nota de Entrega Origen (Obligatoria) *",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                            if (outboundNotes.isEmpty()) {
                                Text(
                                    text = "No hay Notas de Entrega previas emitidas. Solo puedes retornar ítems previamente entregados.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = kalpeColors.danger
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
                            if (sourceNoteMenuOpen) {
                                com.kalpe.app.ui.components.ErpSearchableSelectorDialog(
                                    title = "Seleccionar Nota de Entrega Origen",
                                    searchPlaceholder = "Buscar por número de control o cliente...",
                                    items = outboundNotes,
                                    selectedKey = selectedSourceNote?.id,
                                    keyOf = { it.id },
                                    titleOf = { "${it.controlNumber} • ${it.clientName}" },
                                    subtitleOf = { "${it.parsedItems().size} artículo(s) • ${formatTimestamp(it.createdAt)}" },
                                    badgeOf = { out ->
                                        val clientInactive = clients.firstOrNull { it.id == out.clientId }?.active == false
                                        val tag = when {
                                            out.isSpecialService() -> "Servicio Especial"
                                            out.serviceModalityEnum() == ServiceModality.SERVICIO_NO_FIJO -> "Servicio No Fijo"
                                            clientInactive -> "Cliente Inactivo"
                                            else -> "Servicio Fijo"
                                        }
                                        tag to (com.kalpe.app.ui.theme.CyanContainer to com.kalpe.app.ui.theme.CyanSecondary)
                                    },
                                    searchTokensOf = { listOf(it.controlNumber, it.clientName, it.receiverName, it.specialServiceName) },
                                    onSelect = { out ->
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
                                        if (returnReason.isBlank() || returnReason.startsWith("Retorno de entrega")) {
                                            returnReason = "Retorno de entrega ${out.controlNumber}"
                                        }
                                        lines.clear()
                                        lines.addAll(extractItemsFromSourceNote(out))
                                        specialLines.clear()
                                        specialLines.addAll(extractSpecialFromSourceNote(out))
                                        returnTargets.clear()
                                        itemObservations.clear()
                                        closedNonReturnItems.clear()
                                        closeRemainderChecked.clear()
                                        nonReturnReasons.clear()
                                        stockError = null
                                        sourceNoteMenuOpen = false
                                    },
                                    onDismiss = { sourceNoteMenuOpen = false }
                                )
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
                                    DeliveryNoteScope.MATERIALES -> "Productos y Materiales"
                                    DeliveryNoteScope.EPP_UNIFORMES -> "EPP y Uniformes"
                                    DeliveryNoteScope.MIXTO -> "Mixto (Productos y EPP)"
                                }
                            )
                        },
                        modifier = Modifier.testTag("note_scope_${sc.code.lowercase()}")
                    )
                }
            }

            val availableModalities = if (preset.serviceType == ServiceModality.SERVICIO_ESPECIAL) {
                listOf(ServiceModality.SERVICIO_ESPECIAL)
            } else {
                listOf(ServiceModality.FIJO, ServiceModality.SERVICIO_NO_FIJO)
            }
            Text("3. Modalidad de Servicio", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                availableModalities.forEach { mod ->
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
            if (isNoFijo) {
                Text(
                    text = "Servicio No Fijo: clientes de estructura o ventas eventuales de una sola vez.",
                    style = MaterialTheme.typography.labelSmall,
                    color = kalpeColors.warning
                )
            } else if (preset.serviceType != ServiceModality.SERVICIO_ESPECIAL) {
                Text(
                    text = "Los Servicios Especiales se despachan y concilian desde su pestaña aparte.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isSpecial) {
                if (specialServices.isNotEmpty()) {
                    OutlinedButton(onClick = { specialSvcMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Vincular Servicio Especial: ${specialServiceName.ifBlank { "Elegir o escribir abajo" }}", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                                    if (selectedWorkers.isEmpty() && svc.parsedWorkers().isNotEmpty()) {
                                        selectedWorkers.addAll(svc.parsedWorkers())
                                    }
                                    specialSvcMenuOpen = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = customClientName,
                    onValueChange = { customClientName = it },
                    label = { Text("Cliente Eventual *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = specialServiceName,
                    onValueChange = { specialServiceName = it },
                    label = { Text("Nombre o Descripción del Servicio Especial") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                if (clients.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { clientExpanded = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delivery_select_client_button")
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Cliente o Sede: ${selectedClient?.name ?: if (isNoFijo) "Opcional (escribir abajo)" else "Buscar y seleccionar"}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (clientExpanded) {
                        com.kalpe.app.ui.components.ErpSearchableSelectorDialog(
                            title = "Seleccionar Cliente o Sede",
                            searchPlaceholder = "Buscar por nombre, contacto o dirección...",
                            items = clients,
                            selectedKey = selectedClient?.id,
                            keyOf = { it.id },
                            titleOf = { if (it.active) it.name else "${it.name} (Inactivo)" },
                            subtitleOf = { listOfNotNull(it.contactName.takeIf { s -> s.isNotBlank() }, it.address.takeIf { s -> s.isNotBlank() }).joinToString(" • ").ifBlank { "Sin dirección" } },
                            badgeOf = {
                                if (it.active) "Activo" to (com.kalpe.app.ui.theme.EmeraldContainer to com.kalpe.app.ui.theme.EmeraldSuccess)
                                else "Inactivo" to (com.kalpe.app.ui.theme.AmberContainer to com.kalpe.app.ui.theme.AmberTertiary)
                            },
                            searchTokensOf = { listOf(it.name, it.contactName, it.contactPhone, it.address) },
                            onSelect = { cli ->
                                selectedClient = cli
                                customClientName = cli.name
                                if (receiverName.isBlank()) receiverName = cli.contactName
                                clientExpanded = false
                            },
                            onDismiss = { clientExpanded = false }
                        )
                    }
                }
                if (isNoFijo || clients.isEmpty()) {
                    OutlinedTextField(
                        value = customClientName,
                        onValueChange = {
                            customClientName = it
                            if (selectedClient != null && !selectedClient!!.name.equals(it.trim(), ignoreCase = true)) {
                                selectedClient = null
                            }
                        },
                        label = { Text("Cliente o Empresa (estructura o venta única) *") },
                        placeholder = { Text("Ejemplo: Clínica Ávila o Venta directa") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delivery_custom_client_input")
                    )
                }
            }

            // Multi-worker selection (available across all delivery & return scopes)
            Text(
                text = "Trabajadores / Personal Asignado (${selectedWorkers.size}):",
                style = MaterialTheme.typography.labelLarge
            )
            if (workers.isNotEmpty()) {
                OutlinedButton(
                    onClick = { workerMenuOpen = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("delivery_add_worker_menu_button")
                ) {
                    Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Buscar y añadir trabajador (${workers.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (workerMenuOpen) {
                    com.kalpe.app.ui.components.ErpSearchableSelectorDialog(
                        title = "Seleccionar Trabajador",
                        searchPlaceholder = "Buscar por nombre, cédula, cargo o sede...",
                        items = workers,
                        keyOf = { it.id },
                        titleOf = { w ->
                            val already = selectedWorkers.any { it.workerId == w.id || it.workerName.equals(w.fullName, ignoreCase = true) }
                            "${if (already) "✓ " else ""}${w.fullName}"
                        },
                        subtitleOf = { "${it.cedula} • ${it.role} • ${it.workCenter}" },
                        badgeOf = { w ->
                            val ok = w.status.equals("ACTIVO", ignoreCase = true)
                            w.status to (if (ok) com.kalpe.app.ui.theme.EmeraldContainer to com.kalpe.app.ui.theme.EmeraldSuccess else com.kalpe.app.ui.theme.AmberContainer to com.kalpe.app.ui.theme.AmberTertiary)
                        },
                        searchTokensOf = { listOf(it.fullName, it.cedula, it.role, it.workCenter) },
                        onSelect = { w ->
                            val already = selectedWorkers.any { it.workerId == w.id || it.workerName.equals(w.fullName, ignoreCase = true) }
                            if (!already) {
                                selectedWorkers.add(
                                    AssignedWorkerRef(workerId = w.id, workerName = w.fullName, workerCedula = w.cedula)
                                )
                                if (receiverName.isBlank()) receiverName = w.fullName
                            } else {
                                selectedWorkers.removeAll { it.workerId == w.id || it.workerName.equals(w.fullName, ignoreCase = true) }
                            }
                            workerMenuOpen = false
                        },
                        onDismiss = { workerMenuOpen = false }
                    )
                }
            }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = workerName,
                        onValueChange = { workerName = it },
                        label = { Text("Nombre trabajador") },
                        singleLine = true,
                        modifier = Modifier.weight(1.1f)
                    )
                    OutlinedTextField(
                        value = workerCedula,
                        onValueChange = { workerCedula = it },
                        label = { Text("Cédula") },
                        singleLine = true,
                        modifier = Modifier.weight(0.75f)
                    )
                    FilledTonalButton(
                        onClick = {
                            val clean = workerName.trim()
                            if (clean.length >= 2) {
                                selectedWorkers.add(AssignedWorkerRef(workerName = clean, workerCedula = workerCedula.trim()))
                                if (receiverName.isBlank()) receiverName = clean
                                workerName = ""
                                workerCedula = ""
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                    ) { Text("+") }
                }
                if (selectedWorkers.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        selectedWorkers.forEachIndexed { idx, w ->
                            InputChip(
                                selected = true,
                                onClick = { selectedWorkers.removeAt(idx) },
                                label = {
                                    Text(if (w.workerCedula.isNotBlank()) "${w.workerName} (${w.workerCedula})" else w.workerName)
                                },
                                trailingIcon = {
                                    Icon(Icons.Rounded.Close, contentDescription = "Quitar trabajador", modifier = Modifier.size(14.dp))
                                }
                            )
                        }
                    }
                }

                if (hasDotation && !isReturn) {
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
                    if (isReturn) "Artículos a Retornar (+Stock / +Disponible)" else "Agregar Artículos (-Stock / -Disponible)",
                    style = MaterialTheme.typography.titleSmall
                )

                if (isReturn) {
                    val src = selectedSourceNote
                    if (src == null) {
                        Text(
                            text = "Selecciona primero la Nota de Entrega de origen para listar exclusivamente los artículos entregados.",
                            style = MaterialTheme.typography.bodySmall,
                            color = kalpeColors.danger
                        )
                    } else {
                        val deliveredItems = src.parsedItems()
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Artículos entregados en ${src.controlNumber} (incluye retorno o marca No retorna para dar cierre):",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                deliveredItems.forEach { dItem ->
                                    val remQty = remainingForSourceLine(dItem)
                                    val isSpecialLine = dItem.isFromSpecialPool()
                                    val resolvedProd = if (!isSpecialLine) resolveSourceProduct(dItem) else null
                                    val matchedSp = if (isSpecialLine) {
                                        specialById[dItem.productId] ?: specialByCode[dItem.sku.trim().uppercase(Locale.ROOT)]
                                    } else null
                                    val itemKey = resolvedProd?.id ?: matchedSp?.id ?: dItem.productId.ifBlank { dItem.sku }
                                    val isSelected = when {
                                        resolvedProd != null -> lines.any { it.first.id == resolvedProd.id }
                                        matchedSp != null -> specialLines.any { it.first.id == matchedSp.id }
                                        else -> false
                                    }
                                    val isClosedNoReturn = closedNonReturnItems[itemKey] == true
                                    val currentReason = nonReturnReasons[itemKey].orEmpty()

                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = when {
                                            isSelected -> EmeraldContainer.copy(alpha = 0.45f)
                                            isClosedNoReturn -> AmberContainer.copy(alpha = 0.45f)
                                            else -> MaterialTheme.colorScheme.surface
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            when {
                                                isSelected -> EmeraldSuccess
                                                isClosedNoReturn -> AmberTertiary
                                                else -> MaterialTheme.colorScheme.outlineVariant
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("return_delivered_item_${dItem.sku}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Text(
                                                    text = dItem.description.ifBlank { dItem.sku },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "Entregado: ${formatQty(dItem.quantity)} • Pendiente: ${formatQty(remQty)} ${dItem.uom}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (remQty > 0.0001) MaterialTheme.colorScheme.onSurfaceVariant else EmeraldSuccess
                                                )
                                            }
                                            if (remQty <= 0.0001) {
                                                StatusPill(
                                                    label = "Completado / Cerrado",
                                                    containerColor = kalpeColors.successContainer,
                                                    contentColor = kalpeColors.success
                                                )
                                            } else {
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    FilterChip(
                                                        selected = isSelected,
                                                        onClick = {
                                                            if (resolvedProd != null) {
                                                                if (isSelected) {
                                                                    lines.removeAll { it.first.id == resolvedProd.id }
                                                                } else {
                                                                    closedNonReturnItems[itemKey] = false
                                                                    lines.add(resolvedProd to remQty)
                                                                }
                                                            } else if (matchedSp != null) {
                                                                if (isSelected) {
                                                                    specialLines.removeAll { it.first.id == matchedSp.id }
                                                                } else {
                                                                    closedNonReturnItems[itemKey] = false
                                                                    specialLines.add(matchedSp to remQty)
                                                                }
                                                            }
                                                        },
                                                        label = {
                                                            Text(
                                                                if (isSelected) "✓ Incluido retorno" else "+ Incluir retorno",
                                                                style = MaterialTheme.typography.labelSmall
                                                            )
                                                        },
                                                        modifier = Modifier.testTag("return_include_${dItem.sku}")
                                                    )
                                                    FilterChip(
                                                        selected = isClosedNoReturn,
                                                        onClick = {
                                                            val nextClosed = !isClosedNoReturn
                                                            closedNonReturnItems[itemKey] = nextClosed
                                                            if (nextClosed) {
                                                                if (resolvedProd != null) lines.removeAll { it.first.id == resolvedProd.id }
                                                                if (matchedSp != null) specialLines.removeAll { it.first.id == matchedSp.id }
                                                                closeRemainderChecked[itemKey] = false
                                                            }
                                                        },
                                                        label = {
                                                            Text(
                                                                if (isClosedNoReturn) "✓ No retorna (Cerrar)" else "No retorna (Cerrar)",
                                                                style = MaterialTheme.typography.labelSmall
                                                            )
                                                        },
                                                        modifier = Modifier.testTag("return_no_return_close_${dItem.sku}")
                                                    )
                                                }
                                                if (isClosedNoReturn) {
                                                    Text(
                                                        text = "Cierre sin retorno: ${formatQty(remQty)} ${dItem.uom} no regresan (no suma Kardex).",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = AmberTertiary,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                    FlowRow(
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                                    ) {
                                                        nonReturnPresets.forEach { presetLabel ->
                                                            FilterChip(
                                                                selected = currentReason.equals(presetLabel, ignoreCase = true),
                                                                onClick = { nonReturnReasons[itemKey] = presetLabel },
                                                                label = { Text(presetLabel, style = MaterialTheme.typography.labelSmall) }
                                                            )
                                                        }
                                                    }
                                                    OutlinedTextField(
                                                        value = currentReason,
                                                        onValueChange = { nonReturnReasons[itemKey] = it },
                                                        label = { Text("Motivo de no retorno (cierre) *") },
                                                        placeholder = { Text("Ej: Consumido, dañado, extraviado o permanece en sede") },
                                                        isError = currentReason.trim().length < 3,
                                                        singleLine = true,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .testTag("non_return_reason_${dItem.sku}")
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (!isReturn) {
                    if (products.isEmpty() && specialInventoryItems.isEmpty()) {
                        Text(
                            "No hay productos ni artículos retornables registrados.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Button(
                            onClick = { productExpanded = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("delivery_open_unified_selector_button")
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Seleccionar y agregar artículos (${products.size + specialInventoryItems.size})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (productExpanded) {
                            UnifiedNoteItemSelectorDialog(
                                products = sortedProducts,
                                specialItems = sortedSpecialItems,
                                onAddProduct = { prod, qty ->
                                    stockError = null
                                    lines.removeAll { it.first.id == prod.id }
                                    lines.add(prod to qty)
                                },
                                onAddSpecialItem = { sItem, qty ->
                                    stockError = null
                                    specialLines.removeAll { it.first.id == sItem.id }
                                    specialLines.add(sItem to qty)
                                },
                                onDismiss = { productExpanded = false }
                            )
                        }
                    }
                }

                if (stockError != null) {
                    Text(stockError!!, style = MaterialTheme.typography.bodySmall, color = kalpeColors.danger)
                }

                lines.forEachIndexed { idx, (prod, qty) ->
                    val maxAllowed = if (isReturn) maxReturnQtyByProductId[prod.id] else null
                    val targetInv = returnTargets[prod.id] ?: "MAIN"
                    val itemObs = itemObservations[prod.id].orEmpty()
                    val isShortReturn = isReturn && maxAllowed != null && qty + 0.0001 < maxAllowed
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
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
                                    text = "Principal • Código ${prod.sku} • ${formatQty(qty)} ${prod.uom}" +
                                        if (maxAllowed != null) " (Pendiente: ${formatQty(maxAllowed)})" else "",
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
                                    label = { Text("Retorno") },
                                    singleLine = true,
                                    modifier = Modifier.width(88.dp)
                                )
                            }
                            IconButton(onClick = {
                                lines.removeAll { it.first.id == prod.id }
                                returnTargets.remove(prod.id)
                                itemObservations.remove(prod.id)
                            }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Quitar artículo")
                            }
                        }
                        if (isReturn) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "Destino:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                                FilterChip(
                                    selected = targetInv == "MAIN",
                                    onClick = { returnTargets[prod.id] = "MAIN" },
                                    label = { Text("Inventario Principal", style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("return_target_main_${prod.id}")
                                )
                                FilterChip(
                                    selected = targetInv == "SPECIAL_POOL",
                                    onClick = { returnTargets[prod.id] = "SPECIAL_POOL" },
                                    label = { Text("Inventario Retornable", style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("return_target_pool_${prod.id}")
                                )
                            }
                            OutlinedTextField(
                                value = itemObs,
                                onValueChange = { itemObservations[prod.id] = it },
                                label = {
                                    Text(
                                        if (isShortReturn && closeRemainderChecked[prod.id] != true)
                                            "Observación obligatoria de faltante o estado *"
                                        else
                                            "Observación de este artículo (opcional)"
                                    )
                                },
                                isError = isShortReturn && closeRemainderChecked[prod.id] != true && itemObs.trim().length < 2,
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("return_obs_${prod.id}")
                            )
                            if (isShortReturn && maxAllowed != null) {
                                val diffQty = (maxAllowed - qty).coerceAtLeast(0.0)
                                val closingRemainder = closeRemainderChecked[prod.id] == true
                                val partialReason = nonReturnReasons[prod.id].orEmpty()
                                FilterChip(
                                    selected = closingRemainder,
                                    onClick = { closeRemainderChecked[prod.id] = !closingRemainder },
                                    label = {
                                        Text(
                                            if (closingRemainder) "✓ Cerrar faltante (${formatQty(diffQty)} ${prod.uom} no retornan)"
                                            else "Dar cierre al faltante (${formatQty(diffQty)} ${prod.uom} ya no retornan)",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                )
                                if (closingRemainder) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        nonReturnPresets.forEach { presetLabel ->
                                            FilterChip(
                                                selected = partialReason.equals(presetLabel, ignoreCase = true),
                                                onClick = { nonReturnReasons[prod.id] = presetLabel },
                                                label = { Text(presetLabel, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                    OutlinedTextField(
                                        value = partialReason,
                                        onValueChange = { nonReturnReasons[prod.id] = it },
                                        label = { Text("Motivo de no retorno del faltante *") },
                                        isError = partialReason.trim().length < 3,
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                        if (idx < lines.lastIndex || specialLines.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }

                specialLines.forEachIndexed { idx, (sItem, qty) ->
                    val maxAllowed = if (isReturn) maxReturnQtyBySpecialId[sItem.id] else null
                    val targetInv = returnTargets[sItem.id] ?: "SPECIAL_POOL"
                    val itemObs = itemObservations[sItem.id].orEmpty()
                    val isShortReturn = isReturn && maxAllowed != null && qty + 0.0001 < maxAllowed
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${sItem.name} [Retornable]",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = kalpeColors.slate,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Inventario Retornable • Código ${sItem.code} • ${formatQty(qty)} ${sItem.uom}" +
                                        if (maxAllowed != null) " (Pendiente: ${formatQty(maxAllowed)})" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isReturn) {
                                var returnSpecialQtyTxt by remember(sItem.id, selectedSourceNote?.id) { mutableStateOf(formatQty(qty)) }
                                OutlinedTextField(
                                    value = returnSpecialQtyTxt,
                                    onValueChange = { txt ->
                                        returnSpecialQtyTxt = txt
                                        val parsed = txt.replace(',', '.').toDoubleOrNull()
                                        if (parsed != null && parsed > 0.0) {
                                            val capped = if (maxAllowed != null) parsed.coerceAtMost(maxAllowed) else parsed
                                            specialLines[idx] = sItem to capped
                                        }
                                    },
                                    label = { Text("Retorno") },
                                    singleLine = true,
                                    modifier = Modifier.width(88.dp)
                                )
                            }
                            IconButton(onClick = {
                                specialLines.removeAll { it.first.id == sItem.id }
                                returnTargets.remove(sItem.id)
                                itemObservations.remove(sItem.id)
                            }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Quitar artículo retornable")
                            }
                        }
                        if (isReturn) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "Destino:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                                FilterChip(
                                    selected = targetInv == "MAIN",
                                    onClick = { returnTargets[sItem.id] = "MAIN" },
                                    label = { Text("Inventario Principal", style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("return_special_target_main_${sItem.id}")
                                )
                                FilterChip(
                                    selected = targetInv == "SPECIAL_POOL",
                                    onClick = { returnTargets[sItem.id] = "SPECIAL_POOL" },
                                    label = { Text("Inventario Retornable", style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("return_special_target_pool_${sItem.id}")
                                )
                            }
                            OutlinedTextField(
                                value = itemObs,
                                onValueChange = { itemObservations[sItem.id] = it },
                                label = {
                                    Text(
                                        if (isShortReturn && closeRemainderChecked[sItem.id] != true)
                                            "Observación obligatoria de faltante o estado *"
                                        else
                                            "Observación de este artículo (opcional)"
                                    )
                                },
                                isError = isShortReturn && closeRemainderChecked[sItem.id] != true && itemObs.trim().length < 2,
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("return_special_obs_${sItem.id}")
                            )
                            if (isShortReturn && maxAllowed != null) {
                                val diffQty = (maxAllowed - qty).coerceAtLeast(0.0)
                                val closingRemainder = closeRemainderChecked[sItem.id] == true
                                val partialReason = nonReturnReasons[sItem.id].orEmpty()
                                FilterChip(
                                    selected = closingRemainder,
                                    onClick = { closeRemainderChecked[sItem.id] = !closingRemainder },
                                    label = {
                                        Text(
                                            if (closingRemainder) "✓ Cerrar faltante (${formatQty(diffQty)} ${sItem.uom} no retornan)"
                                            else "Dar cierre al faltante (${formatQty(diffQty)} ${sItem.uom} ya no retornan)",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                )
                                if (closingRemainder) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        nonReturnPresets.forEach { presetLabel ->
                                            FilterChip(
                                                selected = partialReason.equals(presetLabel, ignoreCase = true),
                                                onClick = { nonReturnReasons[sItem.id] = presetLabel },
                                                label = { Text(presetLabel, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                    OutlinedTextField(
                                        value = partialReason,
                                        onValueChange = { nonReturnReasons[sItem.id] = it },
                                        label = { Text("Motivo de no retorno del faltante *") },
                                        isError = partialReason.trim().length < 3,
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                        if (idx < specialLines.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }

                if (lines.isNotEmpty() || specialLines.isNotEmpty()) {
                    Text(
                        text = "${if (isReturn) "Valor retorno" else "Total despacho"}: ${formatUsd(totalUsd)} (${formatBs(totalUsd, bcvRate)})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            val hasClient = when {
                isSpecial -> customClientName.trim().length >= 2
                isNoFijo -> selectedClient != null || customClientName.trim().length >= 2
                else -> selectedClient != null || customClientName.trim().length >= 2
            }
            val activeFullClosuresCount = if (isReturn && selectedSourceNote != null) {
                selectedSourceNote!!.parsedItems().count { dItem ->
                    val rem = remainingForSourceLine(dItem)
                    if (rem <= 0.0001) return@count false
                    val itemKey = if (dItem.isFromSpecialPool()) {
                        (specialById[dItem.productId] ?: specialByCode[dItem.sku.trim().uppercase(Locale.ROOT)])?.id
                            ?: dItem.productId.ifBlank { dItem.sku }
                    } else {
                        resolveSourceProduct(dItem).id
                    }
                    closedNonReturnItems[itemKey] == true
                }
            } else 0
            val activePartialClosuresCount = if (isReturn) {
                lines.count { (prod, qty) ->
                    val maxAllowed = maxReturnQtyByProductId[prod.id]
                    maxAllowed != null && qty + 0.0001 < maxAllowed && closeRemainderChecked[prod.id] == true
                } + specialLines.count { (sItem, qty) ->
                    val maxAllowed = maxReturnQtyBySpecialId[sItem.id]
                    maxAllowed != null && qty + 0.0001 < maxAllowed && closeRemainderChecked[sItem.id] == true
                }
            } else 0
            val missingShortObs = isReturn && (
                lines.any { (prod, qty) ->
                    val maxAllowed = maxReturnQtyByProductId[prod.id]
                    val closing = closeRemainderChecked[prod.id] == true
                    maxAllowed != null && qty + 0.0001 < maxAllowed && (
                        (closing && nonReturnReasons[prod.id].orEmpty().trim().length < 3) ||
                            (!closing && itemObservations[prod.id].orEmpty().trim().length < 2)
                        )
                } || specialLines.any { (sItem, qty) ->
                    val maxAllowed = maxReturnQtyBySpecialId[sItem.id]
                    val closing = closeRemainderChecked[sItem.id] == true
                    maxAllowed != null && qty + 0.0001 < maxAllowed && (
                        (closing && nonReturnReasons[sItem.id].orEmpty().trim().length < 3) ||
                            (!closing && itemObservations[sItem.id].orEmpty().trim().length < 2)
                        )
                } || (selectedSourceNote?.parsedItems()?.any { dItem ->
                    val rem = remainingForSourceLine(dItem)
                    if (rem <= 0.0001) return@any false
                    val itemKey = if (dItem.isFromSpecialPool()) {
                        (specialById[dItem.productId] ?: specialByCode[dItem.sku.trim().uppercase(Locale.ROOT)])?.id
                            ?: dItem.productId.ifBlank { dItem.sku }
                    } else {
                        resolveSourceProduct(dItem).id
                    }
                    closedNonReturnItems[itemKey] == true && nonReturnReasons[itemKey].orEmpty().trim().length < 3
                } == true)
            )
            val returnOk = !isReturn || (selectedSourceNote != null && returnReason.trim().length >= 2 && !missingShortObs)
            val hasAnyAction = lines.isNotEmpty() || specialLines.isNotEmpty() || (isReturn && activeFullClosuresCount > 0)
            Button(
                onClick = {
                    val typedSingle = workerName.trim().takeIf { it.length >= 2 }?.let {
                        AssignedWorkerRef(workerName = it, workerCedula = workerCedula.trim())
                    }
                    val finalWorkers = (selectedWorkers.toList() + listOfNotNull(typedSingle))
                        .distinctBy { "${it.workerId}|${it.workerName.lowercase(Locale.ROOT)}" }
                    val primaryWorker = finalWorkers.firstOrNull()
                    val destinationsMap = buildMap<String, Pair<String, String>> {
                        lines.forEach { (prod, _) ->
                            put(prod.id, (returnTargets[prod.id] ?: "MAIN") to itemObservations[prod.id].orEmpty().trim())
                        }
                        specialLines.forEach { (sItem, _) ->
                            put(sItem.id, (returnTargets[sItem.id] ?: "SPECIAL_POOL") to itemObservations[sItem.id].orEmpty().trim())
                        }
                    }
                    val closuresMap = mutableMapOf<String, com.kalpe.app.data.model.ReturnLineClosure>()
                    val finalRegularLines = lines.toMutableList()
                    val finalSpecialLines = specialLines.toMutableList()
                    if (isReturn) {
                        lines.forEach { (prod, qty) ->
                            val maxAllowed = maxReturnQtyByProductId[prod.id]
                            if (maxAllowed != null && qty + 0.0001 < maxAllowed && closeRemainderChecked[prod.id] == true) {
                                closuresMap[prod.id] = com.kalpe.app.data.model.ReturnLineClosure(
                                    nonReturnedQty = (maxAllowed - qty).coerceAtLeast(0.0),
                                    closedWithoutReturn = true,
                                    nonReturnReason = nonReturnReasons[prod.id].orEmpty().trim()
                                )
                            }
                        }
                        specialLines.forEach { (sItem, qty) ->
                            val maxAllowed = maxReturnQtyBySpecialId[sItem.id]
                            if (maxAllowed != null && qty + 0.0001 < maxAllowed && closeRemainderChecked[sItem.id] == true) {
                                closuresMap[sItem.id] = com.kalpe.app.data.model.ReturnLineClosure(
                                    nonReturnedQty = (maxAllowed - qty).coerceAtLeast(0.0),
                                    closedWithoutReturn = true,
                                    nonReturnReason = nonReturnReasons[sItem.id].orEmpty().trim()
                                )
                            }
                        }
                        selectedSourceNote?.parsedItems()?.forEach { dItem ->
                            val rem = remainingForSourceLine(dItem)
                            if (rem <= 0.0001) return@forEach
                            if (dItem.isFromSpecialPool()) {
                                val sItem = specialById[dItem.productId] ?: specialByCode[dItem.sku.trim().uppercase(Locale.ROOT)]
                                if (sItem != null && closedNonReturnItems[sItem.id] == true && finalSpecialLines.none { it.first.id == sItem.id }) {
                                    finalSpecialLines.add(sItem to 0.0)
                                    closuresMap[sItem.id] = com.kalpe.app.data.model.ReturnLineClosure(
                                        nonReturnedQty = rem,
                                        closedWithoutReturn = true,
                                        nonReturnReason = nonReturnReasons[sItem.id].orEmpty().trim()
                                    )
                                }
                            } else {
                                val prod = resolveSourceProduct(dItem)
                                if (closedNonReturnItems[prod.id] == true && finalRegularLines.none { it.first.id == prod.id }) {
                                    finalRegularLines.add(prod to 0.0)
                                    closuresMap[prod.id] = com.kalpe.app.data.model.ReturnLineClosure(
                                        nonReturnedQty = rem,
                                        closedWithoutReturn = true,
                                        nonReturnReason = nonReturnReasons[prod.id].orEmpty().trim()
                                    )
                                }
                            }
                        }
                    }
                    onEmit(
                        if (isSpecial) null else selectedClient,
                        receiverName,
                        carrierName,
                        notes,
                        finalRegularLines,
                        finalSpecialLines,
                        noteType,
                        noteScope,
                        serviceType,
                        specialServiceName,
                        customClientName,
                        returnReason,
                        referenceNoteCode,
                        primaryWorker?.workerName.orEmpty(),
                        primaryWorker?.workerCedula.orEmpty(),
                        finalWorkers,
                        specialServiceId,
                        specialServiceCode,
                        selectedSourceNote?.id.orEmpty(),
                        destinationsMap,
                        closuresMap
                    )
                },
                enabled = hasClient && receiverName.trim().length >= 2 && hasAnyAction && returnOk,
                modifier = Modifier.testTag("confirm_emit_delivery_note_button")
            ) {
                Text(
                    when {
                        !isReturn -> "Emitir y Descontar"
                        lines.isEmpty() && specialLines.isEmpty() && activeFullClosuresCount > 0 -> "Registrar Cierre de Nota"
                        activeFullClosuresCount > 0 || activePartialClosuresCount > 0 -> "Registrar Retorno y Cierre"
                        else -> "Registrar Retorno"
                    }
                )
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
                val workersSummary = note.formattedWorkersSummary()
                if (workersSummary.isNotBlank()) {
                    Text("Trabajadores: $workersSummary", style = MaterialTheme.typography.bodySmall)
                }
                if (note.returnReason.isNotBlank()) {
                    Text("Motivo retorno: ${note.returnReason}", style = MaterialTheme.typography.bodySmall, color = kalpeColors.slate)
                }
                Text("Fecha: ${formatTimestamp(note.createdAt)}", style = MaterialTheme.typography.bodySmall)
                if (note.voided()) {
                    StatusPill("DOCUMENTO ANULADO", CrimsonContainer, CrimsonDanger)
                }
                HorizontalDivider()
                items.forEach { item ->
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.description.ifBlank { item.sku }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                Text("Código ${item.sku}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = if (item.quantity <= 0.0001 && item.closedWithoutReturn) "0 ${item.uom} (Cierre)"
                                else "${formatQty(item.quantity)} ${item.uom}",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        if (item.closedWithoutReturn && item.nonReturnedQty > 0.0001) {
                            Text(
                                text = "No retornó (${formatQty(item.nonReturnedQty)} ${item.uom} cerradas) • Motivo: ${item.nonReturnReason.ifBlank { "Cierre definitivo" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberTertiary
                            )
                        }
                    }
                }
                HorizontalDivider()
                Text(
                    "Valor Referencial Interno: ${formatUsd(note.totalUsd)} • ${formatBs(note.totalUsd, note.bcvRateAtIssue)} (oculto por defecto en PDF)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(4.dp))
                Text("Bloque de 3 Firmas en PDF:", style = MaterialTheme.typography.labelLarge)
                Text(
                    if (isReturn) {
                        "Devuelto por: ${workersSummary.ifBlank { note.receiverName }}\nTransportado: ${note.carrierName.ifBlank { "_______________" }}\nRecibido Almacén: ${note.dispatcherName}"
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
        val initial = (savedTemplateOverrides ?: PdfTextOverrides()).mergedWith(
            fallbackTitle = docTitle.uppercase(Locale.ROOT),
            fallbackHeaderNote = company.pdfHeaderNote,
            fallbackIntroText = company.pdfDeliveryIntro,
            fallbackFooterNote = company.pdfFooterNote
        ).let { base ->
            if (note.notes.isNotBlank()) base.copy(observations = note.notes) else base
        }
        PdfPreviewDialog(
            documentTitle = "$docTitle ${note.controlNumber}",
            fileName = pdfFileName,
            shareSubject = "$docTitle ${note.controlNumber}",
            initialOverrides = initial,
            initialShowPrices = false,
            buildPdfWithPricing = { ov, show -> ErpPdfGenerator.buildDeliveryNotePdf(company, note, context, ov, showPrices = show) },
            onNotify = onNotify,
            onDismiss = { showVisualPdfPreview = false }
        )
    }
}

