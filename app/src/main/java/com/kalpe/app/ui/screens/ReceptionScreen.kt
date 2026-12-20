package com.kalpe.app.ui.screens

import com.kalpe.app.ui.components.spotlightTarget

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.exporter.ExportFormat
import com.kalpe.app.data.exporter.UniversalExporter
import com.kalpe.app.data.model.PdfTextOverrides
import com.kalpe.app.data.model.ReceptionLogDirection
import com.kalpe.app.data.model.ReceptionLogEntry
import com.kalpe.app.data.model.ReceptionLogType
import com.kalpe.app.data.model.ReceptionStatus
import com.kalpe.app.data.network.BcvRateService
import com.kalpe.app.data.pdf.DepartmentPdfGenerator
import com.kalpe.app.data.util.SearchUtils
import com.kalpe.app.ui.components.ErpEmptyState
import com.kalpe.app.ui.components.ExportFormatDialog
import com.kalpe.app.ui.components.ExportPreviewDialog
import com.kalpe.app.ui.components.ExportPreviewPayload
import com.kalpe.app.ui.components.ExportPreviewSheet
import com.kalpe.app.ui.components.KpiCard
import com.kalpe.app.ui.components.PdfPreviewDialog
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.theme.kalpeColors
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot

/**
 * Dedicated standalone screen for Recepción y Vigilancia.
 * Fully separated from Nómina y Selección (HrPayrollScreen).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReceptionScreen(
    snapshot: ErpWorkspaceSnapshot,
    onSaveReceptionLog: (String, ReceptionDialogInput) -> Unit,
    onToggleReceptionValidated: (ReceptionLogEntry, Boolean) -> Unit,
    onDeleteReceptionLog: (String) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val company = snapshot.activeCompany

    var searchQuery by remember { mutableStateOf("") }
    var directionFilter by remember { mutableStateOf<ReceptionLogDirection?>(null) }
    var typeFilter by remember { mutableStateOf<ReceptionLogType?>(null) }
    var monthFilter by remember { mutableStateOf<String?>(null) }

    var editingReception by remember { mutableStateOf<ReceptionLogEntry?>(null) }
    var showReceptionDialog by remember { mutableStateOf(false) }

    var showExportDialog by remember { mutableStateOf(false) }
    var exportPreviewPayload by remember { mutableStateOf<ExportPreviewPayload?>(null) }
    var pdfTablePreview by remember { mutableStateOf<Triple<String, String, Pair<List<String>, List<List<String>>>>?>(null) }

    val logs = snapshot.receptionLogs
    val receptionMonths = remember(logs) {
        logs.mapNotNull { it.logDate.take(7).takeIf { m -> m.length == 7 } }.distinct().sortedDescending()
    }
    val filteredLogs = remember(logs, directionFilter, typeFilter, monthFilter, searchQuery) {
        logs.filter { log ->
            (directionFilter == null || log.directionEnum() == directionFilter) &&
                (typeFilter == null || log.typeEnum() == typeFilter) &&
                (monthFilter == null || log.logDate.startsWith(monthFilter!!)) &&
                SearchUtils.matchesNormalized(
                    searchQuery,
                    log.personName,
                    log.organization,
                    log.subject,
                    log.documentRef,
                    log.targetPerson,
                    log.notes
                )
        }
    }

    val waitingCount = logs.count { it.statusEnum() == ReceptionStatus.EN_ESPERA }
    val pendingValidationCount = logs.count {
        !it.validated && (it.directionEnum() == ReceptionLogDirection.SALIDA || it.directionEnum() == ReceptionLogDirection.ENTRADA)
    }

    Scaffold(
        floatingActionButton = {
            if (company != null) {
                FloatingActionButton(
                    onClick = {
                        editingReception = null
                        showReceptionDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .testTag("reception_add_fab")
                        .spotlightTarget("reception_add_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Nuevo registro de recepción")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("reception_screen")
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar por persona, empresa, documento, asunto o nota...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("reception_search_input")
                    .spotlightTarget("reception_search_input")
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Recepción y Vigilancia",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Control mensual de entradas, salidas, visitas, paquetes y validaciones de garita.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = { showExportDialog = true },
                            enabled = filteredLogs.isNotEmpty(),
                            modifier = Modifier
                                .testTag("reception_export_button")
                                .spotlightTarget("reception_export_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Exportar")
                        }
                    }
                }
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiCard(
                            title = "Por Validar / Espera",
                            value = "$pendingValidationCount / $waitingCount",
                            subtitle = "Entradas/Salidas pendientes",
                            icon = Icons.Rounded.SupportAgent,
                            accentColor = if (pendingValidationCount > 0) kalpeColors.warning else kalpeColors.success,
                            modifier = Modifier.weight(1f)
                        )
                        KpiCard(
                            title = "Historial Mensual",
                            value = "${filteredLogs.size}",
                            subtitle = "${logs.count { it.validated }} validados",
                            icon = Icons.Rounded.Badge,
                            accentColor = kalpeColors.navy,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = directionFilter == null,
                            onClick = { directionFilter = null },
                            label = { Text("Todos los flujos") }
                        )
                        ReceptionLogDirection.entries.forEach { d ->
                            FilterChip(
                                selected = directionFilter == d,
                                onClick = { directionFilter = if (directionFilter == d) null else d },
                                label = { Text(d.label) }
                            )
                        }
                    }
                }
                if (receptionMonths.isNotEmpty()) {
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(
                                selected = monthFilter == null,
                                onClick = { monthFilter = null },
                                label = { Text("Todos los meses") }
                            )
                            receptionMonths.forEach { m ->
                                FilterChip(
                                    selected = monthFilter == m,
                                    onClick = { monthFilter = if (monthFilter == m) null else m },
                                    label = { Text(m) }
                                )
                            }
                        }
                    }
                }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = typeFilter == null,
                            onClick = { typeFilter = null },
                            label = { Text("Todos los tipos") }
                        )
                        ReceptionLogType.entries.forEach { t ->
                            FilterChip(
                                selected = typeFilter == t,
                                onClick = { typeFilter = if (typeFilter == t) null else t },
                                label = { Text(t.label) }
                            )
                        }
                    }
                }
                if (filteredLogs.isEmpty()) {
                    item {
                        ErpEmptyState(
                            icon = Icons.Rounded.SupportAgent,
                            title = "Sin registros en Recepción",
                            subtitle = "Registra entradas y salidas de mercancía, visitas, choferes y paquetes con validación física."
                        )
                    }
                } else {
                    items(filteredLogs, key = { it.id }) { log ->
                        StandaloneReceptionLogCard(
                            log = log,
                            onToggleValidated = { onToggleReceptionValidated(log, !log.validated) },
                            onAdvanceStatus = {
                                if (company != null) {
                                    val next = when (log.statusEnum()) {
                                        ReceptionStatus.EN_ESPERA -> ReceptionStatus.ATENDIDO
                                        ReceptionStatus.ATENDIDO -> ReceptionStatus.ENTREGADO
                                        ReceptionStatus.ENTREGADO -> ReceptionStatus.CERRADO
                                        ReceptionStatus.CERRADO -> ReceptionStatus.EN_ESPERA
                                    }
                                    onSaveReceptionLog(
                                        company.id,
                                        ReceptionDialogInput(
                                            existingId = log.id,
                                            logDate = log.logDate.ifBlank { BcvRateService.todayIso() },
                                            logTime = log.entryTime,
                                            entryType = log.typeEnum(),
                                            direction = log.directionEnum(),
                                            linkedModule = log.linkedModule,
                                            documentRef = log.documentRef,
                                            validated = log.validated,
                                            personName = log.personName,
                                            organization = log.organization,
                                            phone = log.phone,
                                            targetDepartment = log.targetPerson,
                                            subject = log.subject,
                                            status = next,
                                            handledBy = log.recordedBy,
                                            notes = log.notes
                                        )
                                    )
                                }
                            },
                            onEdit = {
                                editingReception = log
                                showReceptionDialog = true
                            },
                            onDelete = { onDeleteReceptionLog(log.id) }
                        )
                    }
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
    }

    if (showReceptionDialog && company != null) {
        ReceptionLogEditorDialog(
            existing = editingReception,
            onDismiss = { showReceptionDialog = false },
            onSave = { input ->
                onSaveReceptionLog(company.id, input)
                showReceptionDialog = false
            }
        )
    }

    if (showExportDialog) {
        val headers = listOf("Fecha", "Hora", "Flujo", "Tipo", "Persona", "Empresa", "Doc Ref", "Módulo", "Asunto", "Estado", "Validado")
        val rows = filteredLogs.map { l ->
            listOf(
                l.logDate, l.entryTime, l.directionEnum().label, l.typeEnum().label,
                l.personName, l.organization, l.documentRef, l.linkedModule,
                l.subject, l.statusEnum().label, if (l.validated) "SI" else "NO"
            )
        }
        val title = "Control Mensual Recepción ${company?.shortName ?: ""}".trim()
        val baseName = "Recepcion_${company?.shortName ?: "ERP"}"
        val subtitle = "${company?.name ?: "Empresa"} • ${rows.size} registros"
        ExportFormatDialog(
            title = title,
            subtitle = "$subtitle • Vista previa obligatoria antes de guardar/compartir",
            onDismiss = { showExportDialog = false },
            onPreview = { format ->
                showExportDialog = false
                if (format == ExportFormat.PDF) {
                    pdfTablePreview = Triple(title, baseName, headers to rows)
                } else {
                    val bytes = UniversalExporter.buildExportBytes(
                        format = format,
                        title = title,
                        subtitle = subtitle,
                        company = company,
                        headers = headers,
                        rows = rows,
                        context = context
                    )
                    exportPreviewPayload = ExportPreviewPayload(
                        title = title,
                        subtitle = subtitle,
                        fileName = "$baseName.${format.ext}",
                        mimeType = format.mimeType,
                        bytes = bytes,
                        sheets = listOf(ExportPreviewSheet(title.take(28), headers, rows)),
                        rawTextPreview = if (format == ExportFormat.JSON || format == ExportFormat.TXT) {
                            bytes.toString(Charsets.UTF_8).take(14_000)
                        } else null,
                        onShare = { UniversalExporter.shareBytes(context, bytes, baseName, format, title) }
                    )
                }
            }
        )
    }

    exportPreviewPayload?.let { payload ->
        ExportPreviewDialog(
            title = payload.title,
            subtitle = payload.subtitle,
            fileName = payload.fileName,
            mimeType = payload.mimeType,
            bytes = payload.bytes,
            sheets = payload.sheets,
            rawTextPreview = payload.rawTextPreview,
            onShare = payload.onShare,
            onNotify = onNotify,
            onDismiss = { exportPreviewPayload = null }
        )
    }

    pdfTablePreview?.let { (docTitle, baseName, table) ->
        PdfPreviewDialog(
            documentTitle = docTitle,
            fileName = "$baseName.pdf",
            shareSubject = docTitle,
            initialOverrides = PdfTextOverrides(
                title = docTitle,
                subtitle = "${company?.name ?: "Empresa"} • ${table.second.size} registros",
                headerNote = company?.pdfHeaderNote.orEmpty(),
                footerNote = company?.pdfFooterNote.orEmpty()
            ),
            buildPdf = { ov ->
                DepartmentPdfGenerator.buildGenericTablePdf(
                    title = ov?.title?.ifBlank { docTitle } ?: docTitle,
                    subtitle = ov?.subtitle?.ifBlank { "${table.second.size} registros" } ?: "${table.second.size} registros",
                    company = company,
                    headers = table.first,
                    rows = table.second,
                    context = context,
                    overrides = ov
                )
            },
            onNotify = onNotify,
            onDismiss = { pdfTablePreview = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StandaloneReceptionLogCard(
    log: ReceptionLogEntry,
    onToggleValidated: () -> Unit,
    onAdvanceStatus: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val st = log.statusEnum()
    val dir = log.directionEnum()
    val (bg, fg) = when (st) {
        ReceptionStatus.EN_ESPERA -> kalpeColors.warningContainer to kalpeColors.warning
        ReceptionStatus.ATENDIDO -> kalpeColors.slateContainer to kalpeColors.slate
        ReceptionStatus.ENTREGADO, ReceptionStatus.CERRADO -> kalpeColors.successContainer to kalpeColors.success
    }
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatusPill(
                            label = dir.label,
                            containerColor = when (dir) {
                                ReceptionLogDirection.ENTRADA -> kalpeColors.successContainer
                                ReceptionLogDirection.SALIDA -> kalpeColors.warningContainer
                                ReceptionLogDirection.SEDE -> kalpeColors.navyContainer
                            },
                            contentColor = when (dir) {
                                ReceptionLogDirection.ENTRADA -> kalpeColors.success
                                ReceptionLogDirection.SALIDA -> kalpeColors.warning
                                ReceptionLogDirection.SEDE -> kalpeColors.navy
                            }
                        )
                        if (log.documentRef.isNotBlank()) {
                            StatusPill(log.documentRef, kalpeColors.slateContainer, kalpeColors.slate)
                        }
                        if (log.validated) {
                            StatusPill("Validado Físicamente", kalpeColors.successContainer, kalpeColors.success)
                        }
                    }
                    Text("${log.typeEnum().label}: ${log.personName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = listOf(log.logDate, log.entryTime, log.organization, log.phone).filter { it.isNotBlank() }.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(label = st.label, containerColor = bg, contentColor = fg)
            }
            Text("Dirigido a: ${log.targetPerson.ifBlank { "Administración" }} — ${log.subject}", style = MaterialTheme.typography.bodySmall)
            if (log.notes.isNotBlank()) {
                Text(log.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalButton(
                    onClick = onToggleValidated,
                    colors = if (log.validated) ButtonDefaults.filledTonalButtonColors(containerColor = kalpeColors.successContainer) else ButtonDefaults.filledTonalButtonColors(),
                    modifier = Modifier.testTag("validate_reception_${log.id}")
                ) {
                    Icon(if (log.validated) Icons.Rounded.Verified else Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (log.validated) "Validado" else "Validar")
                }
                Button(onClick = onAdvanceStatus) {
                    Text(
                        when (st) {
                            ReceptionStatus.EN_ESPERA -> "Atendido"
                            ReceptionStatus.ATENDIDO -> "Entregado"
                            ReceptionStatus.ENTREGADO -> "Cerrar"
                            ReceptionStatus.CERRADO -> "Reabrir"
                        }
                    )
                }
                OutlinedButton(onClick = onEdit) { Text("Editar") }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar registro de recepción", tint = kalpeColors.danger)
                }
            }
        }
    }
}
