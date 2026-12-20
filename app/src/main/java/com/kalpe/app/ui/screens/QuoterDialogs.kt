package com.kalpe.app.ui.screens

import com.kalpe.app.ui.theme.kalpeColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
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
import com.kalpe.app.data.model.QuoteDraftDocument
import com.kalpe.app.data.model.QuoteDraftLine
import com.kalpe.app.data.model.QuoteDraftStatus
import com.kalpe.app.data.model.Supplier
import com.kalpe.app.data.model.SupplierPriceEntry
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.components.formatBs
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
import java.util.Locale

@Composable
internal fun quoteStatusColors(status: QuoteDraftStatus) = when (status) {
    QuoteDraftStatus.EN_PROCESO -> kalpeColors.slateContainer to kalpeColors.slate
    QuoteDraftStatus.POR_APROBACION -> kalpeColors.warningContainer to kalpeColors.warning
    QuoteDraftStatus.APROBADA -> kalpeColors.successContainer to kalpeColors.success
    QuoteDraftStatus.RECHAZADA -> kalpeColors.dangerContainer to kalpeColors.danger
    QuoteDraftStatus.CANCELADA -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SavedQuotesHubCard(
    drafts: List<QuoteDraftDocument>,
    activeDraftId: String?,
    bcvRate: Double,
    canApprovePurchases: Boolean,
    onNewQuote: () -> Unit,
    onLoadDraft: (QuoteDraftDocument) -> Unit,
    onDecideDraft: (QuoteDraftDocument, Boolean) -> Unit,
    onReopenDraft: (QuoteDraftDocument) -> Unit,
    onCancelDraft: (QuoteDraftDocument) -> Unit,
    onDuplicateDraft: (QuoteDraftDocument) -> Unit,
    onDeleteDraft: (QuoteDraftDocument) -> Unit
) {
    var selectedStatus by remember { mutableStateOf<QuoteDraftStatus?>(null) }
    var expandedList by remember { mutableStateOf(true) }

    val countsByStatus = remember(drafts) {
        drafts.groupingBy { it.statusEnum() }.eachCount()
    }
    val filtered = remember(drafts, selectedStatus) {
        if (selectedStatus == null) drafts else drafts.filter { it.statusEnum() == selectedStatus }
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved_quotes_hub_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cotizaciones Guardadas (${drafts.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "En Proceso, Por Aprobación, Aprobadas, Rechazadas y Canceladas",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { expandedList = !expandedList },
                        modifier = Modifier.testTag("toggle_saved_quotes_list")
                    ) {
                        Text(if (expandedList) "Ocultar" else "Mostrar")
                    }
                    FilledTonalButton(
                        onClick = onNewQuote,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("new_quote_draft_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Nueva")
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedStatus == null,
                    onClick = { selectedStatus = null },
                    label = { Text("Todas (${drafts.size})") },
                    modifier = Modifier.testTag("quote_filter_all")
                )
                QuoteDraftStatus.entries.forEach { st ->
                    val count = countsByStatus[st] ?: 0
                    FilterChip(
                        selected = selectedStatus == st,
                        onClick = { selectedStatus = st },
                        label = { Text("${st.label} ($count)") },
                        modifier = Modifier.testTag("quote_filter_${st.code.lowercase(Locale.ROOT)}")
                    )
                }
            }

            if (expandedList) {
                if (filtered.isEmpty()) {
                    Text(
                        text = if (drafts.isEmpty()) {
                            "Aún no has guardado cotizaciones. Arma tu lista abajo y pulsa Guardar En Proceso o Enviar a Aprobación."
                        } else {
                            "No hay cotizaciones en el estado seleccionado."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filtered.forEach { draft ->
                            SavedQuoteRowCard(
                                draft = draft,
                                isActive = draft.id == activeDraftId,
                                bcvRate = bcvRate,
                                canApprovePurchases = canApprovePurchases,
                                onLoad = { onLoadDraft(draft) },
                                onApprove = { onDecideDraft(draft, true) },
                                onReject = { onDecideDraft(draft, false) },
                                onReopen = { onReopenDraft(draft) },
                                onCancel = { onCancelDraft(draft) },
                                onDuplicate = { onDuplicateDraft(draft) },
                                onDelete = { onDeleteDraft(draft) }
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
private fun SavedQuoteRowCard(
    draft: QuoteDraftDocument,
    isActive: Boolean,
    bcvRate: Double,
    canApprovePurchases: Boolean,
    onLoad: () -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onReopen: () -> Unit,
    onCancel: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val status = draft.statusEnum()
    val (bg, fg) = quoteStatusColors(status)
    val itemCount = draft.items.size

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        },
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved_quote_card_${draft.id}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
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
                        text = draft.quoteCode.ifBlank { "Sin código" },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (isActive) {
                        StatusPill("Abierta", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
                    }
                }
                StatusPill(status.label, bg, fg)
            }

            Text(
                text = draft.title.ifBlank { "Cotización de compra" },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = "$itemCount artículo(s) • Total neto: ${formatUsd(draft.totalUsd)} (${formatBs(draft.totalUsd, bcvRate)}) • ${formatTimestamp(draft.updatedAt ?: draft.createdAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (draft.observation.isNotBlank()) {
                Text(
                    text = "Observación: ${draft.observation}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (draft.approverNotes.isNotBlank()) {
                Text(
                    text = "Nota de gerencia: ${draft.approverNotes}",
                    style = MaterialTheme.typography.labelSmall,
                    color = kalpeColors.success
                )
            }
            if (draft.rejectionReason.isNotBlank()) {
                Text(
                    text = "Motivo de rechazo: ${draft.rejectionReason}",
                    style = MaterialTheme.typography.labelSmall,
                    color = kalpeColors.danger
                )
            }
            if (draft.cancelReason.isNotBlank()) {
                Text(
                    text = "Motivo de cancelación: ${draft.cancelReason}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (draft.linkedPurchaseCodes.isNotEmpty()) {
                Text(
                    text = "Órdenes de Compra vinculadas: ${draft.linkedPurchaseCodes.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = kalpeColors.success
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                OutlinedButton(
                    onClick = onLoad,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("load_quote_draft_${draft.id}")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (status == QuoteDraftStatus.EN_PROCESO) "Retomar" else "Abrir")
                }

                if (status == QuoteDraftStatus.POR_APROBACION && canApprovePurchases) {
                    Button(
                        onClick = onApprove,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("approve_quote_draft_${draft.id}")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Aprobar")
                    }
                    OutlinedButton(
                        onClick = onReject,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = kalpeColors.danger),
                        modifier = Modifier.testTag("reject_quote_draft_${draft.id}")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Rechazar")
                    }
                }

                if (status == QuoteDraftStatus.EN_PROCESO || status == QuoteDraftStatus.POR_APROBACION) {
                    OutlinedButton(
                        onClick = onCancel,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = kalpeColors.danger),
                        modifier = Modifier.testTag("cancel_quote_draft_${draft.id}")
                    ) {
                        Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cancelar")
                    }
                }

                if (status == QuoteDraftStatus.RECHAZADA || status == QuoteDraftStatus.CANCELADA) {
                    FilledTonalButton(
                        onClick = onReopen,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("reopen_quote_draft_${draft.id}")
                    ) {
                        Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reabrir")
                    }
                }

                TextButton(
                    onClick = onDuplicate,
                    modifier = Modifier.testTag("duplicate_quote_draft_${draft.id}")
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Duplicar")
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_quote_draft_${draft.id}")
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar cotización", tint = kalpeColors.danger)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActiveQuoteStatusBanner(
    activeQuoteCode: String,
    activeQuoteStatus: QuoteDraftStatus,
    activeQuoteObservation: String,
    hasItems: Boolean,
    isSaved: Boolean,
    onObservationChange: (String) -> Unit,
    onSaveInProcess: () -> Unit,
    onSendToApproval: () -> Unit,
    onCancelCurrent: () -> Unit,
    onNewQuote: () -> Unit
) {
    val (bg, fg) = quoteStatusColors(activeQuoteStatus)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (activeQuoteCode.isNotBlank()) "Cotización activa: $activeQuoteCode" else "Cotización nueva (sin guardar)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                StatusPill(activeQuoteStatus.label, bg, fg)
            }
            OutlinedTextField(
                value = activeQuoteObservation,
                onValueChange = onObservationChange,
                label = { Text("Observaciones de la cotización (opcional)") },
                minLines = 1,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("active_quote_observation_input")
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilledTonalButton(
                    onClick = onSaveInProcess,
                    enabled = hasItems,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("save_quote_in_process_button")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Guardar En Proceso")
                }
                Button(
                    onClick = onSendToApproval,
                    enabled = hasItems,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("send_quote_for_approval_button")
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Enviar a Aprobación")
                }
                if (hasItems || isSaved) {
                    OutlinedButton(
                        onClick = onCancelCurrent,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = kalpeColors.danger),
                        modifier = Modifier.testTag("cancel_active_quote_button")
                    ) {
                        Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cancelar Cotización")
                    }
                }
                if (isSaved) {
                    TextButton(onClick = onNewQuote) {
                        Text("Iniciar otra")
                    }
                }
            }
        }
    }
}

@Composable
internal fun ManualSupplierPriceDialog(
    line: QuoteDraftLine,
    suppliers: List<Supplier>,
    existingPrices: List<SupplierPriceEntry>,
    onDismiss: () -> Unit,
    onConfirm: (supplier: Supplier, enteredPriceUsd: Double, includesIva: Boolean, presentation: String, packUnits: Double, saveToMatrix: Boolean) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedSupplier by remember(line.selectedSupplierId, suppliers) {
        mutableStateOf(suppliers.firstOrNull { it.id == line.selectedSupplierId } ?: suppliers.firstOrNull())
    }
    var priceText by remember(line.unitBasePriceUsd) {
        mutableStateOf(if (line.unitBasePriceUsd > 0.0) String.format(Locale.US, "%.2f", line.unitBasePriceUsd) else "")
    }
    var includesIva by remember { mutableStateOf(false) }
    var presentation by remember(line.presentation) {
        mutableStateOf(line.presentation.ifBlank { line.product.uom })
    }
    var packUnitsText by remember(line.packUnits) {
        mutableStateOf(if (line.packUnits > 1.0) String.format(Locale.US, "%.0f", line.packUnits) else "1")
    }
    var saveToMatrix by remember { mutableStateOf(true) }

    val filteredSuppliers = remember(suppliers, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) suppliers
        else suppliers.filter {
            it.name.lowercase(Locale.ROOT).contains(q) ||
                it.rif.lowercase(Locale.ROOT).contains(q) ||
                it.corridor.lowercase(Locale.ROOT).contains(q)
        }
    }
    val parsedPrice = priceText.replace(',', '.').toDoubleOrNull() ?: 0.0
    val parsedPack = (packUnitsText.replace(',', '.').toDoubleOrNull() ?: 1.0).coerceAtLeast(1.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Elegir Proveedor y Precio") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${line.product.sku} — ${line.product.description}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Buscar proveedor por nombre, RIF o zona") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_supplier_search_input")
                )
                if (filteredSuppliers.isEmpty()) {
                    Text(
                        text = "No se encontraron proveedores registrados.",
                        style = MaterialTheme.typography.bodySmall,
                        color = kalpeColors.danger
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filteredSuppliers, key = { it.id }) { sup ->
                            val existingOffer = existingPrices.firstOrNull { it.supplierId == sup.id }
                            val isSelected = selectedSupplier?.id == sup.id
                            Surface(
                                onClick = {
                                    selectedSupplier = sup
                                    if (existingOffer != null) {
                                        priceText = String.format(Locale.US, "%.2f", existingOffer.unitPriceUsd)
                                        includesIva = existingOffer.includesIva
                                        presentation = existingOffer.presentation.ifBlank { line.product.uom }
                                        packUnitsText = String.format(Locale.US, "%.0f", existingOffer.parsedPackUnits())
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                border = if (isSelected) BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(sup.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = "${sup.rif.ifBlank { "Sin RIF" }} • ${sup.corridor.ifBlank { sup.address.ifBlank { "Sin zona" } }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (existingOffer != null) {
                                        StatusPill(
                                            label = formatUsd(existingOffer.netBasePriceUsd(line.product.ivaPercent)),
                                            containerColor = kalpeColors.successContainer,
                                            contentColor = kalpeColors.success
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider()
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text("Precio unitario en dólares *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_supplier_price_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("El precio ingresado ya incluye IVA", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = includesIva, onCheckedChange = { includesIva = it })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = presentation,
                        onValueChange = { presentation = it },
                        label = { Text("Presentación") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                    OutlinedTextField(
                        value = packUnitsText,
                        onValueChange = { packUnitsText = it },
                        label = { Text("Unidades por empaque") },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = saveToMatrix,
                        onCheckedChange = { saveToMatrix = it },
                        modifier = Modifier.testTag("save_price_to_matrix_checkbox")
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Guardar este precio en la Matriz Maestra",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Así quedará disponible para futuras cotizaciones y comparativas.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sup = selectedSupplier ?: return@Button
                    onConfirm(sup, parsedPrice, includesIva, presentation, parsedPack, saveToMatrix)
                },
                enabled = selectedSupplier != null && parsedPrice >= 0.0,
                modifier = Modifier.testTag("confirm_manual_supplier_button")
            ) {
                Text("Asignar Proveedor")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
internal fun AssignAllSupplierDialog(
    suppliers: List<Supplier>,
    lineCount: Int,
    onDismiss: () -> Unit,
    onAssignAll: (Supplier) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filtered = remember(suppliers, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) suppliers
        else suppliers.filter {
            it.name.lowercase(Locale.ROOT).contains(q) ||
                it.rif.lowercase(Locale.ROOT).contains(q) ||
                it.corridor.lowercase(Locale.ROOT).contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Asignar Proveedor Único ($lineCount artículos)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Asigna todos los artículos del lote a un mismo proveedor. Se aplicarán sus precios de Matriz Maestra cuando existan.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Buscar proveedor") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.id }) { sup ->
                        Surface(
                            onClick = { onAssignAll(sup) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sup.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "${sup.rif.ifBlank { "Sin RIF" }} • ${sup.paymentTerms.ifBlank { "Contado" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
        confirmButton = {}
    )
}

@Composable
internal fun QuoteDraftReasonDialog(
    title: String,
    description: String,
    label: String,
    confirmLabel: String,
    requireReason: Boolean,
    isDestructive: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(description, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(label) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quote_draft_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(reason.trim()) },
                enabled = !requireReason || reason.trim().length >= 3,
                colors = if (isDestructive) ButtonDefaults.buttonColors(containerColor = CrimsonDanger) else ButtonDefaults.buttonColors(),
                modifier = Modifier.testTag("confirm_quote_draft_reason_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Volver") } }
    )
}
