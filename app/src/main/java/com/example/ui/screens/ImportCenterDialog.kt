package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.importer.GoogleDriveSyncHelper
import com.example.data.importer.ImportEntityType
import com.example.data.importer.ImportPreviewResult
import com.example.data.importer.ParsedDotationRow
import com.example.data.importer.ParsedMachineryRow
import com.example.data.importer.ParsedProductRow
import com.example.data.importer.ParsedSpreadsheet
import com.example.data.importer.ParsedSupplierPriceRow
import com.example.data.importer.ParsedSupplierRow
import com.example.data.importer.ParsedWorkerRow
import com.example.data.importer.SpreadsheetParser
import com.example.data.pdf.ErpPdfGenerator
import com.example.ui.components.StatusPill
import com.example.ui.components.formatQty
import com.example.ui.components.formatUsd
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.viewmodel.ErpWorkspaceSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportCenterDialog(
    initialEntityType: ImportEntityType = ImportEntityType.PRODUCTS,
    snapshot: ErpWorkspaceSnapshot,
    onDismiss: () -> Unit,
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
    var spreadsheet by remember { mutableStateOf<ParsedSpreadsheet?>(null) }
    var selectedSheet by remember { mutableStateOf("") }
    var sheetMenuExpanded by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<ImportPreviewResult?>(null) }
    var parseError by remember { mutableStateOf<String?>(null) }
    var isReadingFile by remember { mutableStateOf(false) }
    var replaceExistingProducts by remember { mutableStateOf(false) }
    var showPasteBox by remember { mutableStateOf(false) }
    var pastedCsv by remember { mutableStateOf("") }
    var showDriveLinkBox by remember { mutableStateOf(false) }
    var driveFileUrl by remember { mutableStateOf("") }
    var driveFolderUrl by remember { mutableStateOf(GoogleDriveSyncHelper.getSavedFolderUrl(context)) }

    // Recompute preview whenever spreadsheet, selectedSheet, or selectedEntity changes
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

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isReadingFile = true
                parseError = null
                val result = withContext(Dispatchers.IO) {
                    runCatching { SpreadsheetParser.readFromUri(context, uri) }
                }
                result.onSuccess { wb ->
                    spreadsheet = wb
                    selectedSheet = SpreadsheetParser.suggestBestSheet(wb, selectedEntity)
                }.onFailure { err ->
                    parseError = err.localizedMessage ?: "No se pudo leer el archivo Excel o CSV."
                }
                isReadingFile = false
            }
        }
    }

    val createTemplateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            val csvBytes = ("\uFEFF" + SpreadsheetParser.templateCsv(selectedEntity)).toByteArray(Charsets.UTF_8)
            ErpPdfGenerator.writeBytesToUri(context, uri, csvBytes)
                .onSuccess { onNotify("Plantilla ${selectedEntity.fileName} guardada.") }
                .onFailure { onNotify(it.localizedMessage ?: "Error guardando plantilla.") }
        }
    }

    val companyId = snapshot.activeCompany?.id.orEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.TableChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Centro de Importación de Archivos")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Carga tus archivos en Excel (.xlsx / .xls / .xlsm), CSV, TXT o JSON para ${snapshot.activeCompany?.shortName ?: "tu empresa"}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text("1. Selecciona qué deseas importar:", style = MaterialTheme.typography.labelLarge)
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

                // Google Drive Sync Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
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
                                text = "Google Drive — Carpeta de Archivos",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            TextButton(
                                onClick = { GoogleDriveSyncHelper.openDriveFolder(context, driveFolderUrl) },
                                modifier = Modifier.testTag("open_drive_folder_button")
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Abrir Carpeta")
                            }
                        }
                        Text(
                            text = "Tu carpeta de Drive ya está vinculada. Selecciona tu Excel (.xlsx/.csv) desde el menú Google Drive o pega el enlace directo de un archivo/Hoja de Cálculo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    openDocLauncher.launch(
                                        arrayOf(
                                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                            "application/vnd.ms-excel.sheet.macroEnabled.12",
                                            "text/csv",
                                            "text/comma-separated-values",
                                            "text/plain",
                                            "*/*"
                                        )
                                    )
                                },
                                enabled = !isReadingFile,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("pick_excel_csv_button")
                            ) {
                                Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isReadingFile) "Leyendo..." else "Drive / Excel")
                            }
                            OutlinedButton(
                                onClick = { createTemplateLauncher.launch(selectedEntity.fileName) },
                                modifier = Modifier.testTag("download_template_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Plantilla")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(
                                onClick = { showDriveLinkBox = !showDriveLinkBox },
                                modifier = Modifier.testTag("toggle_drive_link_button")
                            ) {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (showDriveLinkBox) "Ocultar enlace" else "Enlace Drive/Sheets")
                            }
                            TextButton(onClick = { showPasteBox = !showPasteBox }) {
                                Text(if (showPasteBox) "Ocultar CSV" else "Pegar CSV")
                            }
                        }

                        if (showDriveLinkBox) {
                            OutlinedTextField(
                                value = driveFileUrl,
                                onValueChange = { driveFileUrl = it },
                                label = { Text("Enlace compartido de archivo Drive o Google Sheets") },
                                placeholder = { Text("https://docs.google.com/spreadsheets/d/...") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("drive_file_url_input")
                            )
                            FilledTonalButton(
                                onClick = {
                                    scope.launch {
                                        isReadingFile = true
                                        parseError = null
                                        GoogleDriveSyncHelper.downloadSpreadsheetFromLink(driveFileUrl)
                                            .onSuccess { dl ->
                                                val parsed = withContext(Dispatchers.IO) {
                                                    runCatching { SpreadsheetParser.readFromBytes(dl.fileName, dl.bytes) }
                                                }
                                                parsed.onSuccess { wb ->
                                                    spreadsheet = wb
                                                    selectedSheet = SpreadsheetParser.suggestBestSheet(wb, selectedEntity)
                                                    onNotify("Archivo '${dl.fileName}' descargado desde Google Drive.")
                                                }.onFailure { err ->
                                                    parseError = err.localizedMessage ?: "No se pudo interpretar el archivo de Drive."
                                                }
                                            }
                                            .onFailure { err ->
                                                parseError = err.localizedMessage ?: "No se pudo descargar desde Google Drive."
                                            }
                                        isReadingFile = false
                                    }
                                },
                                enabled = !isReadingFile && driveFileUrl.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("download_drive_url_button")
                            ) {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isReadingFile) "Descargando..." else "Descargar y Analizar desde Drive")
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
                                parseError = null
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

                if (parseError != null) {
                    Surface(
                        color = CrimsonContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = parseError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = CrimsonDanger,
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

                val prev = preview
                if (prev != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(
                            1.dp,
                            if (prev.validCount > 0) EmeraldSuccess.copy(alpha = 0.45f) else AmberTertiary.copy(alpha = 0.45f)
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
                                Text("Vista previa (${prev.sheetName})", style = MaterialTheme.typography.titleSmall)
                                StatusPill(
                                    label = "${prev.validCount} válidos",
                                    containerColor = if (prev.validCount > 0) EmeraldContainer else AmberContainer,
                                    contentColor = if (prev.validCount > 0) EmeraldSuccess else AmberTertiary
                                )
                            }
                            if (prev.detectedHeaders.isNotEmpty()) {
                                Text(
                                    text = "Columnas: ${prev.detectedHeaders.take(6).joinToString(" • ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (prev.skippedRows > 0) {
                                Text(
                                    text = "${prev.skippedRows} fila(s) incompletas omitidas automáticamente.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberTertiary
                                )
                            }
                            prev.warnings.forEach { w ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AmberTertiary, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(w, style = MaterialTheme.typography.bodySmall, color = AmberTertiary)
                                }
                            }

                            // Sample rows preview
                            when (prev.entityType) {
                                ImportEntityType.PRODUCTS -> {
                                    prev.products.take(4).forEach { r ->
                                        Text(
                                            "• ${r.sku} | ${r.description} | ${formatUsd(r.averageCostUsd)} | Stock ${formatQty(r.currentStock)}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                ImportEntityType.SUPPLIER_PRICES -> {
                                    prev.supplierPrices.take(4).forEach { r ->
                                        Text(
                                            "• ${r.productSku} | ${r.supplierName} -> ${formatUsd(r.unitPriceUsd)} (${if (r.includesIva) "Inc. IVA" else "+IVA"})",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                ImportEntityType.SUPPLIERS -> {
                                    prev.suppliers.take(4).forEach { r ->
                                        Text(
                                            "• ${r.name} (${r.rif}) | ${r.logisticsMode.label} | ${r.corridor.ifBlank { "Sin corredor" }}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                ImportEntityType.CLIENT_DOTATIONS -> {
                                    prev.dotations.take(4).forEach { r ->
                                        Text(
                                            "• ${r.clientName} | ${r.productSku} x ${formatQty(r.monthlyQuantity)} (${r.frequency.label})",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                ImportEntityType.WORKERS -> {
                                    prev.workers.take(4).forEach { r ->
                                        Text(
                                            "• ${r.cedula} | ${r.fullName} | ${r.workCenter} (${r.status.label})",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                ImportEntityType.MACHINERY -> {
                                    prev.machinery.take(4).forEach { r ->
                                        Text(
                                            "• ${r.code} | ${r.category} | ${r.description} (${r.currentLocation})",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val supportsReplace = prev.entityType == ImportEntityType.PRODUCTS ||
                        prev.entityType == ImportEntityType.WORKERS ||
                        prev.entityType == ImportEntityType.MACHINERY
                    if (supportsReplace && prev.validCount > 0) {
                        val replaceLabel = when (prev.entityType) {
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
            }
        },
        confirmButton = {
            val prev = preview
            Button(
                onClick = {
                    if (prev != null && prev.validCount > 0) {
                        when (prev.entityType) {
                            ImportEntityType.PRODUCTS -> onImportProducts(companyId, prev.products, replaceExistingProducts)
                            ImportEntityType.SUPPLIERS -> onImportSuppliers(prev.suppliers)
                            ImportEntityType.SUPPLIER_PRICES -> onImportSupplierPrices(prev.supplierPrices)
                            ImportEntityType.CLIENT_DOTATIONS -> onImportClientDotations(companyId, prev.dotations)
                            ImportEntityType.WORKERS -> onImportWorkers(companyId, prev.workers, replaceExistingProducts)
                            ImportEntityType.MACHINERY -> onImportMachinery(companyId, prev.machinery, replaceExistingProducts)
                        }
                        onDismiss()
                    }
                },
                enabled = prev != null && prev.validCount > 0,
                modifier = Modifier.testTag("confirm_import_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Importar (${preview?.validCount ?: 0})")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}
