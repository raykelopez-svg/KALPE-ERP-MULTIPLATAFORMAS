package com.kalpe.app.ui.screens

import com.kalpe.app.ui.theme.kalpeColors
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.exporter.ExportFormat
import com.kalpe.app.data.exporter.UniversalExporter
import com.kalpe.app.data.importer.GoogleDriveSyncHelper
import com.kalpe.app.data.importer.ImportEntityType
import com.kalpe.app.data.importer.ImportPreviewResult
import com.kalpe.app.data.importer.ParsedDotationRow
import com.kalpe.app.data.importer.ParsedMachineryRow
import com.kalpe.app.data.importer.ParsedProductRow
import com.kalpe.app.data.importer.ParsedSpreadsheet
import com.kalpe.app.data.importer.ParsedSupplierPriceRow
import com.kalpe.app.data.importer.ParsedSupplierRow
import com.kalpe.app.data.importer.ParsedWorkerRow
import com.kalpe.app.data.importer.SpreadsheetParser
import com.kalpe.app.ui.components.ExportPreviewDialog
import com.kalpe.app.ui.components.ExportPreviewPayload
import com.kalpe.app.ui.components.ExportPreviewSheet
import com.kalpe.app.ui.components.StatusPill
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
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import com.kalpe.app.viewmodel.ErpViewModel
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportCenterDialog(
    initialEntityType: ImportEntityType = ImportEntityType.PRODUCTS,
    snapshot: ErpWorkspaceSnapshot,
    onDismiss: () -> Unit,
    onExtractWithAi: suspend (Uri, ImportEntityType) -> Result<ErpViewModel.AiImportReviewBatch> = { _, _ ->
        Result.failure(IllegalStateException("Extractor IA no disponible."))
    },
    onImportProducts: (String, List<ParsedProductRow>, Boolean) -> Unit,
    onImportSuppliers: (List<ParsedSupplierRow>) -> Unit,
    onImportSupplierPrices: (List<ParsedSupplierPriceRow>) -> Unit,
    onImportClientDotations: (String, List<ParsedDotationRow>) -> Unit,
    onImportWorkers: (String, List<ParsedWorkerRow>, Boolean) -> Unit,
    onImportMachinery: (String, List<ParsedMachineryRow>, Boolean) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedEntity by remember { mutableStateOf(initialEntityType) }
    var lastPickedUri by remember { mutableStateOf<Uri?>(null) }
    var lastPickedFileName by remember { mutableStateOf("") }

    var spreadsheet by remember { mutableStateOf<ParsedSpreadsheet?>(null) }
    var selectedSheet by remember { mutableStateOf("") }
    var sheetMenuExpanded by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<ImportPreviewResult?>(null) }
    var replaceExistingProducts by remember { mutableStateOf(false) }

    var isProcessing by remember { mutableStateOf(false) }
    var processingLabel by remember { mutableStateOf("Analizando archivo...") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var showPasteBox by remember { mutableStateOf(false) }
    var pastedCsv by remember { mutableStateOf("") }
    var showDriveLinkBox by remember { mutableStateOf(false) }
    var driveFileUrl by remember { mutableStateOf("") }
    val driveFolderUrl by remember { mutableStateOf(GoogleDriveSyncHelper.getSavedFolderUrl(context)) }
    var showFormatGuideDialog by remember { mutableStateOf(false) }

    var templatePreviewPayload by remember { mutableStateOf<ExportPreviewPayload?>(null) }

    // AI extraction + duplicate review table state
    var aiBatch by remember { mutableStateOf<ErpViewModel.AiImportReviewBatch?>(null) }
    val aiApprovedMap = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(spreadsheet, selectedSheet, selectedEntity) {
        val wb = spreadsheet
        if (wb != null) {
            val sheet = selectedSheet.takeIf { wb.sheets.containsKey(it) }
                ?: SpreadsheetParser.suggestBestSheet(wb, selectedEntity)
            selectedSheet = sheet
            preview = SpreadsheetParser.buildPreview(wb, sheet, selectedEntity)
        } else {
            preview = null
        }
    }

    suspend fun runAiExtraction(uri: Uri, entity: ImportEntityType) {
        isProcessing = true
        processingLabel = "Analizando documento con IA..."
        errorMessage = null
        spreadsheet = null
        preview = null
        aiBatch = null
        aiApprovedMap.clear()
        onExtractWithAi(uri, entity)
            .onSuccess { batch ->
                aiBatch = batch
                batch.candidates.forEach { cand ->
                    aiApprovedMap[cand.id] = !cand.isDuplicate
                }
                if (batch.candidates.isEmpty()) {
                    errorMessage = "La IA leyó '${batch.fileName}' pero no detectó filas válidas para ${entity.label}."
                }
            }
            .onFailure { err ->
                errorMessage = err.localizedMessage ?: "No se pudo analizar el archivo con IA."
            }
        isProcessing = false
    }

    fun resolveMeta(uri: Uri): Pair<String, String> {
        val resolver = context.contentResolver
        var displayName = uri.lastPathSegment?.substringAfterLast('/').orEmpty()
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val v = cursor.getString(idx)
                    if (!v.isNullOrBlank()) displayName = v
                }
            }
        }
        val mime = resolver.getType(uri).orEmpty().lowercase(Locale.ROOT)
        return displayName to mime
    }

    val universalFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            lastPickedUri = uri
            scope.launch {
                isProcessing = true
                errorMessage = null
                aiBatch = null
                aiApprovedMap.clear()
                spreadsheet = null
                preview = null

                val (displayName, mime) = withContext(Dispatchers.IO) { resolveMeta(uri) }
                lastPickedFileName = displayName
                val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)

                val isBinaryDocOrImage = mime == "application/pdf" ||
                    ext == "pdf" ||
                    mime.startsWith("image/") ||
                    ext in setOf("png", "jpg", "jpeg", "webp") ||
                    ext == "docx" || ext == "doc" || mime.contains("wordprocessingml") || mime.contains("msword")

                if (isBinaryDocOrImage) {
                    runAiExtraction(uri, selectedEntity)
                } else {
                    processingLabel = "Leyendo archivo estructurado..."
                    val parsed = withContext(Dispatchers.IO) {
                        runCatching { SpreadsheetParser.readFromUri(context, uri) }
                    }
                    val wb = parsed.getOrNull()
                    val bestSheet = wb?.let { SpreadsheetParser.suggestBestSheet(it, selectedEntity) }
                    val builtPreview = if (wb != null && bestSheet != null) {
                        SpreadsheetParser.buildPreview(wb, bestSheet, selectedEntity)
                    } else null

                    if (wb != null && builtPreview != null && builtPreview.validCount > 0) {
                        spreadsheet = wb
                        selectedSheet = bestSheet.orEmpty()
                        preview = builtPreview
                        isProcessing = false
                    } else {
                        // Archivo desorganizado, sin columnas estándar o formato distinto: auto-enrutar a IA
                        runAiExtraction(uri, selectedEntity)
                    }
                }
            }
        }
    }

    fun openTemplatePreview(entity: ImportEntityType) {
        val csvText = SpreadsheetParser.templateCsv(entity)
        val csvBytes = ("\uFEFF" + csvText).toByteArray(Charsets.UTF_8)
        val parsed = SpreadsheetParser.parseCsvText(csvText)
        val rows = parsed.sheets.values.firstOrNull().orEmpty()
        val headers = rows.firstOrNull().orEmpty()
        val dataRows = if (rows.size > 1) rows.drop(1) else emptyList()
        val baseName = entity.fileName.substringBeforeLast('.')
        templatePreviewPayload = ExportPreviewPayload(
            title = "Plantilla CSV — ${entity.label}",
            subtitle = "Columnas oficiales listas para Excel / Google Sheets",
            fileName = entity.fileName,
            mimeType = "text/csv",
            bytes = csvBytes,
            sheets = listOf(ExportPreviewSheet(entity.label, headers, dataRows)),
            onShare = {
                UniversalExporter.shareBytes(
                    context = context,
                    bytes = csvBytes,
                    fileBaseName = baseName,
                    format = ExportFormat.CSV,
                    chooserTitle = "Compartir plantilla ${entity.label}"
                )
            }
        )
    }

    val companyId = snapshot.activeCompany?.id.orEmpty()
    val activeBatch = aiBatch
    val activePreview = preview
    val aiApprovedCount = activeBatch?.candidates?.count { aiApprovedMap[it.id] == true } ?: 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.TableChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Importador Universal IA & Drive")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("1. Entidad a importar:", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ImportEntityType.entries.forEach { entity ->
                        FilterChip(
                            selected = selectedEntity == entity,
                            onClick = {
                                selectedEntity = entity
                                spreadsheet?.let { wb ->
                                    selectedSheet = SpreadsheetParser.suggestBestSheet(wb, entity)
                                }
                                if (aiBatch?.entityType != entity) {
                                    aiBatch = null
                                    aiApprovedMap.clear()
                                    errorMessage = null
                                }
                            },
                            label = { Text(entity.label) },
                            modifier = Modifier.testTag("import_entity_${entity.name.lowercase()}")
                        )
                    }
                }

                Text(
                    text = selectedEntity.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Consolidated Universal File Dropzone (Excel, PDF, Word, CSV, TXT, Images, Drive)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = kalpeColors.slateContainer.copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Carga Unificada (Cualquier Archivo)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = kalpeColors.navy
                            )
                            TextButton(
                                onClick = { GoogleDriveSyncHelper.openDriveFolder(context, driveFolderUrl) },
                                modifier = Modifier.testTag("open_drive_folder_button")
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Carpeta")
                            }
                        }

                        Text(
                            text = "Sube Excel (.xlsx/.xlsm), CSV, TXT, JSON, PDF, Word (.docx) o Foto. Si tiene columnas estándar se carga al instante; si viene desordenado o es PDF/imagen, la IA lo extrae y detecta duplicados automáticamente.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = { universalFileLauncher.launch(arrayOf("*/*")) },
                            enabled = !isProcessing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pick_universal_import_file_button")
                        ) {
                            if (isProcessing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(processingLabel)
                            } else {
                                Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Seleccionar Archivo (Excel / PDF / Doc / Foto)")
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showFormatGuideDialog = true },
                                modifier = Modifier.testTag("open_format_guide_button")
                            ) {
                                Icon(Icons.Rounded.HelpOutline, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Guía de Columnas")
                            }
                            OutlinedButton(
                                onClick = { openTemplatePreview(selectedEntity) },
                                modifier = Modifier.testTag("download_template_button")
                            ) {
                                Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Plantilla CSV")
                            }
                            TextButton(
                                onClick = { showDriveLinkBox = !showDriveLinkBox },
                                modifier = Modifier.testTag("toggle_drive_link_button")
                            ) {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (showDriveLinkBox) "Ocultar Drive" else "Enlace Drive")
                            }
                            TextButton(onClick = { showPasteBox = !showPasteBox }) {
                                Text(if (showPasteBox) "Ocultar texto" else "Pegar texto/CSV")
                            }
                        }

                        if (showDriveLinkBox) {
                            OutlinedTextField(
                                value = driveFileUrl,
                                onValueChange = { driveFileUrl = it },
                                label = { Text("Enlace compartido de Drive o Google Sheets") },
                                placeholder = { Text("https://docs.google.com/spreadsheets/d/...") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("drive_file_url_input")
                            )
                            FilledTonalButton(
                                onClick = {
                                    scope.launch {
                                        isProcessing = true
                                        processingLabel = "Descargando desde Drive..."
                                        errorMessage = null
                                        aiBatch = null
                                        aiApprovedMap.clear()
                                        GoogleDriveSyncHelper.downloadSpreadsheetFromLink(driveFileUrl)
                                            .onSuccess { dl ->
                                                val parsed = withContext(Dispatchers.IO) {
                                                    runCatching { SpreadsheetParser.readFromBytes(dl.fileName, dl.bytes) }
                                                }
                                                parsed.onSuccess { wb ->
                                                    spreadsheet = wb
                                                    selectedSheet = SpreadsheetParser.suggestBestSheet(wb, selectedEntity)
                                                    lastPickedFileName = dl.fileName
                                                    onNotify("Archivo '${dl.fileName}' descargado desde Google Drive.")
                                                }.onFailure { err ->
                                                    errorMessage = err.localizedMessage ?: "No se pudo interpretar el archivo de Drive."
                                                }
                                            }
                                            .onFailure { err ->
                                                errorMessage = err.localizedMessage ?: "No se pudo descargar desde Google Drive."
                                            }
                                        isProcessing = false
                                    }
                                },
                                enabled = !isProcessing && driveFileUrl.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("download_drive_url_button")
                            ) {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Descargar y Analizar desde Drive")
                            }
                        }
                    }
                }

                if (showPasteBox) {
                    OutlinedTextField(
                        value = pastedCsv,
                        onValueChange = { pastedCsv = it },
                        label = { Text("Pega filas separadas por coma, punto y coma o tabulación") },
                        minLines = 4,
                        maxLines = 7,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FilledTonalButton(
                        onClick = {
                            if (pastedCsv.isNotBlank()) {
                                errorMessage = null
                                aiBatch = null
                                aiApprovedMap.clear()
                                val wb = SpreadsheetParser.parseCsvText(pastedCsv)
                                spreadsheet = wb
                                selectedSheet = wb.sheetNames.firstOrNull().orEmpty()
                            }
                        },
                        enabled = pastedCsv.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Analizar CSV pegado")
                    }
                }

                if (errorMessage != null) {
                    Surface(
                        color = kalpeColors.dangerContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = kalpeColors.danger,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                val wb = spreadsheet
                if (wb != null) {
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Archivo: ${wb.fileName}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        if (wb.sheetNames.size > 1) {
                            OutlinedButton(onClick = { sheetMenuExpanded = true }) {
                                Text("Hoja: $selectedSheet")
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            DropdownMenu(
                                expanded = sheetMenuExpanded,
                                onDismissRequest = { sheetMenuExpanded = false }
                            ) {
                                wb.sheetNames.forEach { name ->
                                    DropdownMenuItem(
                                        text = { Text(name) },
                                        onClick = {
                                            selectedSheet = name
                                            sheetMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                if (activePreview != null && activeBatch == null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(
                            1.dp,
                            if (activePreview.validCount > 0) EmeraldSuccess.copy(alpha = 0.45f) else AmberTertiary.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Vista previa (${activePreview.sheetName})", style = MaterialTheme.typography.titleSmall)
                                StatusPill(
                                    label = "${activePreview.validCount} válidos",
                                    containerColor = if (activePreview.validCount > 0) kalpeColors.successContainer else kalpeColors.warningContainer,
                                    contentColor = if (activePreview.validCount > 0) kalpeColors.success else kalpeColors.warning
                                )
                            }
                            if (activePreview.detectedHeaders.isNotEmpty()) {
                                Text(
                                    text = "Columnas: ${activePreview.detectedHeaders.take(6).joinToString(" • ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (activePreview.skippedRows > 0) {
                                Text(
                                    text = "${activePreview.skippedRows} fila(s) incompletas omitidas automáticamente.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = kalpeColors.warning
                                )
                            }
                            activePreview.warnings.forEach { w ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = kalpeColors.warning, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(w, style = MaterialTheme.typography.bodySmall, color = kalpeColors.warning)
                                }
                            }

                            when (activePreview.entityType) {
                                ImportEntityType.PRODUCTS -> {
                                    activePreview.products.take(4).forEach { r ->
                                        Text(
                                            "• ${r.sku} | ${r.description} | ${formatUsd(r.averageCostUsd)} | Stock ${formatQty(r.currentStock)}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                ImportEntityType.SUPPLIER_PRICES -> {
                                    activePreview.supplierPrices.take(4).forEach { r ->
                                        Text(
                                            "• ${r.productSku} | ${r.supplierName} -> ${formatUsd(r.unitPriceUsd)} (${if (r.includesIva) "Inc. IVA" else "+IVA"})",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                ImportEntityType.SUPPLIERS -> {
                                    activePreview.suppliers.take(4).forEach { r ->
                                        Text(
                                            "• ${r.name} (${r.rif}) | ${r.logisticsMode.label} | ${r.corridor.ifBlank { "Sin corredor" }}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                ImportEntityType.CLIENT_DOTATIONS -> {
                                    activePreview.dotations.take(4).forEach { r ->
                                        Text(
                                            "• ${r.clientName} | ${r.productSku} x ${formatQty(r.monthlyQuantity)} (${r.frequency.label})",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                ImportEntityType.WORKERS -> {
                                    activePreview.workers.take(4).forEach { r ->
                                        Text(
                                            "• ${r.cedula} | ${r.fullName} | ${r.workCenter} (${r.status.label})",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                ImportEntityType.MACHINERY -> {
                                    activePreview.machinery.take(4).forEach { r ->
                                        Text(
                                            "• ${r.code} | ${r.category} | ${r.description} (${r.currentLocation})",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }

                            val picked = lastPickedUri
                            if (picked != null) {
                                TextButton(
                                    onClick = { scope.launch { runAiExtraction(picked, selectedEntity) } },
                                    enabled = !isProcessing,
                                    modifier = Modifier.testTag("reanalyze_file_with_ai_button")
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("¿Columnas no coinciden? Analizar '${lastPickedFileName.ifBlank { "archivo" }}' con IA")
                                }
                            }
                        }
                    }

                    val supportsReplace = activePreview.entityType == ImportEntityType.PRODUCTS ||
                        activePreview.entityType == ImportEntityType.WORKERS ||
                        activePreview.entityType == ImportEntityType.MACHINERY
                    if (supportsReplace && activePreview.validCount > 0) {
                        val replaceLabel = when (activePreview.entityType) {
                            ImportEntityType.PRODUCTS -> "Reemplazar catálogo actual de ${snapshot.activeCompany?.shortName ?: "esta empresa"} (${snapshot.products.size} ítems)"
                            ImportEntityType.WORKERS -> "Reemplazar listado actual de personal (${snapshot.workers.size} trabajadores)"
                            ImportEntityType.MACHINERY -> "Reemplazar inventario actual de maquinarias (${snapshot.machineryAssets.size} equipos)"
                            else -> ""
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = replaceExistingProducts,
                                onCheckedChange = { replaceExistingProducts = it }
                            )
                            Text(
                                text = replaceLabel,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // AI Duplicate Review Table
                if (activeBatch != null) {
                    val newCount = activeBatch.candidates.count { !it.isDuplicate }
                    val dupCount = activeBatch.candidates.count { it.isDuplicate }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Tabla de Revisión IA — ${activeBatch.fileName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = activeBatch.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StatusPill("$newCount nuevos", EmeraldContainer, EmeraldSuccess)
                                if (dupCount > 0) {
                                    StatusPill("$dupCount posibles duplicados", AmberContainer, AmberTertiary)
                                }
                                StatusPill("$aiApprovedCount aprobados", NavyContainer, NavyPrimary)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = { activeBatch.candidates.forEach { aiApprovedMap[it.id] = !it.isDuplicate } }
                                ) { Text("Solo Nuevos") }
                                TextButton(
                                    onClick = { activeBatch.candidates.forEach { aiApprovedMap[it.id] = true } }
                                ) { Text("Todos") }
                                TextButton(
                                    onClick = { activeBatch.candidates.forEach { aiApprovedMap[it.id] = false } }
                                ) { Text("Ninguno") }
                            }
                            activeBatch.warnings.forEach { w ->
                                Text("• $w", style = MaterialTheme.typography.labelSmall, color = kalpeColors.warning)
                            }
                        }
                    }

                    activeBatch.candidates.forEach { cand ->
                        val approved = aiApprovedMap[cand.id] == true
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = when {
                                approved && !cand.isDuplicate -> EmeraldContainer.copy(alpha = 0.25f)
                                cand.isDuplicate -> AmberContainer.copy(alpha = 0.25f)
                                else -> MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                1.dp,
                                when {
                                    approved && !cand.isDuplicate -> EmeraldSuccess.copy(alpha = 0.5f)
                                    cand.isDuplicate -> AmberTertiary.copy(alpha = 0.55f)
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { aiApprovedMap[cand.id] = !approved }
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Checkbox(
                                    checked = approved,
                                    onCheckedChange = { aiApprovedMap[cand.id] = it }
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        StatusPill(
                                            label = if (cand.isDuplicate) "POSIBLE DUPLICADO" else "NUEVO",
                                            containerColor = if (cand.isDuplicate) kalpeColors.warningContainer else kalpeColors.successContainer,
                                            contentColor = if (cand.isDuplicate) kalpeColors.warning else kalpeColors.success
                                        )
                                        StatusPill(
                                            label = if (approved) "APROBADO" else "OMITIDO",
                                            containerColor = if (approved) NavyContainer else MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = if (approved) NavyPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = cand.primaryLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${cand.secondaryLabel} • ${cand.detailLabel}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (cand.duplicateReason.isNotBlank()) {
                                        Text(
                                            text = "Alerta duplicado: ${cand.duplicateReason} (si marcas Aprobado actualizará el existente)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = kalpeColors.warning
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (activeBatch != null) {
                Button(
                    onClick = {
                        val approved = activeBatch.candidates.filter { aiApprovedMap[it.id] == true }
                        if (approved.isNotEmpty()) {
                            when (activeBatch.entityType) {
                                ImportEntityType.PRODUCTS -> onImportProducts(companyId, approved.mapNotNull { it.productRow }, false)
                                ImportEntityType.SUPPLIERS -> onImportSuppliers(approved.mapNotNull { it.supplierRow })
                                ImportEntityType.SUPPLIER_PRICES -> onImportSupplierPrices(approved.mapNotNull { it.supplierPriceRow })
                                ImportEntityType.CLIENT_DOTATIONS -> onImportClientDotations(companyId, approved.mapNotNull { it.dotationRow })
                                ImportEntityType.WORKERS -> onImportWorkers(companyId, approved.mapNotNull { it.workerRow }, false)
                                ImportEntityType.MACHINERY -> onImportMachinery(companyId, approved.mapNotNull { it.machineryRow }, false)
                            }
                            onDismiss()
                        }
                    },
                    enabled = aiApprovedCount > 0,
                    modifier = Modifier.testTag("confirm_ai_import_button")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Importar Aprobados ($aiApprovedCount)")
                }
            } else {
                Button(
                    onClick = {
                        if (activePreview != null && activePreview.validCount > 0) {
                            when (activePreview.entityType) {
                                ImportEntityType.PRODUCTS -> onImportProducts(companyId, activePreview.products, replaceExistingProducts)
                                ImportEntityType.SUPPLIERS -> onImportSuppliers(activePreview.suppliers)
                                ImportEntityType.SUPPLIER_PRICES -> onImportSupplierPrices(activePreview.supplierPrices)
                                ImportEntityType.CLIENT_DOTATIONS -> onImportClientDotations(companyId, activePreview.dotations)
                                ImportEntityType.WORKERS -> onImportWorkers(companyId, activePreview.workers, replaceExistingProducts)
                                ImportEntityType.MACHINERY -> onImportMachinery(companyId, activePreview.machinery, replaceExistingProducts)
                            }
                            onDismiss()
                        }
                    },
                    enabled = activePreview != null && activePreview.validCount > 0,
                    modifier = Modifier.testTag("confirm_import_button")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Importar (${activePreview?.validCount ?: 0})")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )

    if (showFormatGuideDialog) {
        val spec = remember(selectedEntity) { SpreadsheetParser.formatSpec(selectedEntity) }
        AlertDialog(
            onDismissRequest = { showFormatGuideDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Description, contentDescription = null, tint = kalpeColors.navy)
                    Spacer(Modifier.width(8.dp))
                    Text("Formato — ${spec.entityType.label}")
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Archivos compatibles: ${spec.acceptedFormats} (y cualquier PDF, Word o foto vía IA).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("Columnas Obligatorias:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        spec.requiredColumns.forEach { col ->
                            StatusPill(col, EmeraldContainer, EmeraldSuccess)
                        }
                    }
                    Text("Columnas Opcionales:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        spec.optionalColumns.forEach { col ->
                            StatusPill(col, CyanContainer, CyanSecondary)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text("Ejemplo de fila:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = spec.exampleSummary,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    Text(
                        text = "Regla de carga: ${spec.validationRules}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                FilledTonalButton(
                    onClick = {
                        showFormatGuideDialog = false
                        openTemplatePreview(selectedEntity)
                    },
                    modifier = Modifier.testTag("format_guide_preview_template_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Vista Previa Plantilla CSV")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFormatGuideDialog = false }) { Text("Cerrar") }
            }
        )
    }

    templatePreviewPayload?.let { payload ->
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
            onDismiss = { templatePreviewPayload = null }
        )
    }
}
