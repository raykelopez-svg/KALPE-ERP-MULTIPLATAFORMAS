package com.kalpe.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.exporter.ExportFormat
import com.kalpe.app.data.model.PdfTextOverrides

data class PdfColorSwatch(
    val hex: String,
    val label: String,
    val color: Color
)

object PdfColorPresets {
    val swatches = listOf(
        PdfColorSwatch("#1B365D", "Azul Marino", Color(0xFF1B365D)),
        PdfColorSwatch("#0D7A72", "Verde Azulado", Color(0xFF0D7A72)),
        PdfColorSwatch("#15803D", "Esmeralda", Color(0xFF15803D)),
        PdfColorSwatch("#312E81", "Índigo", Color(0xFF312E81)),
        PdfColorSwatch("#B91C1C", "Carmesí", Color(0xFFB91C1C)),
        PdfColorSwatch("#B45309", "Ámbar", Color(0xFFB45309)),
        PdfColorSwatch("#334155", "Pizarra", Color(0xFF334155)),
        PdfColorSwatch("#1E293B", "Carbón", Color(0xFF1E293B))
    )

    fun isValidHex(raw: String): Boolean = Regex("^#[0-9A-Fa-f]{6}$").matches(raw.trim())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PdfColorPaletteSelector(
    label: String,
    selectedHex: String,
    onHexSelected: (String) -> Unit,
    testTagPrefix: String = "pdf_color"
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            if (selectedHex.isNotBlank()) {
                Text(
                    text = selectedHex.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedHex.isBlank(),
                onClick = { onHexSelected("") },
                label = { Text("Color de Empresa") },
                modifier = Modifier.testTag("${testTagPrefix}_default")
            )
            PdfColorPresets.swatches.forEach { swatch ->
                val isSelected = selectedHex.equals(swatch.hex, ignoreCase = true)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { onHexSelected(swatch.hex) }
                        .semantics { contentDescription = "Color ${swatch.label}" }
                        .testTag("${testTagPrefix}_${swatch.hex.removePrefix("#").lowercase()}")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = swatch.color,
                        border = BorderStroke(
                            width = if (isSelected) 3.dp else 1.5.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.7f)
                        ),
                        shadowElevation = if (isSelected) 4.dp else 1.dp,
                        modifier = Modifier.size(34.dp)
                    ) {
                        if (isSelected) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Quick Pre-Export PDF Text, Signature & Color Editor so the user can review and refine titles,
 * headers, intro paragraphs, observations, signatures, colors, or footer text right before saving or sharing a PDF.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PdfTextEditorDialog(
    dialogHeading: String = "Revisar textos y diseño del PDF",
    initialOverrides: PdfTextOverrides,
    showIntroField: Boolean = true,
    onDismiss: () -> Unit,
    onConfirmSave: (PdfTextOverrides) -> Unit,
    onConfirmShare: (PdfTextOverrides) -> Unit
) {
    var title by remember(initialOverrides) { mutableStateOf(initialOverrides.title) }
    var subtitle by remember(initialOverrides) { mutableStateOf(initialOverrides.subtitle) }
    var headerNote by remember(initialOverrides) { mutableStateOf(initialOverrides.headerNote) }
    var introText by remember(initialOverrides) { mutableStateOf(initialOverrides.introText) }
    var observations by remember(initialOverrides) { mutableStateOf(initialOverrides.observations) }
    var footerNote by remember(initialOverrides) { mutableStateOf(initialOverrides.footerNote) }
    var signatureLeftLabel by remember(initialOverrides) { mutableStateOf(initialOverrides.signatureLeftLabel) }
    var signatureCenterLabel by remember(initialOverrides) { mutableStateOf(initialOverrides.signatureCenterLabel) }
    var signatureRightLabel by remember(initialOverrides) { mutableStateOf(initialOverrides.signatureRightLabel) }
    var logoPosition by remember(initialOverrides) { mutableStateOf(initialOverrides.logoPosition) }
    var primaryColorHex by remember(initialOverrides) { mutableStateOf(initialOverrides.primaryColorHex) }
    var accentColorHex by remember(initialOverrides) { mutableStateOf(initialOverrides.accentColorHex) }
    var showCodes by remember(initialOverrides) { mutableStateOf(initialOverrides.showCodes) }
    var showSignatures by remember(initialOverrides) { mutableStateOf(initialOverrides.showSignatures) }

    fun current(): PdfTextOverrides = initialOverrides.copy(
        title = title.trim(),
        subtitle = subtitle.trim(),
        headerNote = headerNote.trim(),
        introText = introText.trim(),
        observations = observations.trim(),
        footerNote = footerNote.trim(),
        signatureLeftLabel = signatureLeftLabel.trim(),
        signatureCenterLabel = signatureCenterLabel.trim(),
        signatureRightLabel = signatureRightLabel.trim(),
        logoPosition = logoPosition,
        primaryColorHex = primaryColorHex.trim().takeIf { PdfColorPresets.isValidHex(it) }.orEmpty(),
        accentColorHex = accentColorHex.trim().takeIf { PdfColorPresets.isValidHex(it) }.orEmpty(),
        showCodes = showCodes,
        showSignatures = showSignatures
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.EditNote, contentDescription = null) },
        title = { Text(dialogHeading, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Puedes corregir ortografía, encabezados, colores y firmas antes de generar el PDF.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Título del documento") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pdf_editor_title_input")
                )
                OutlinedTextField(
                    value = subtitle,
                    onValueChange = { subtitle = it },
                    label = { Text("Subtítulo / Encabezado") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = headerNote,
                    onValueChange = { headerNote = it },
                    label = { Text("Nota de cabecera (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (showIntroField) {
                    OutlinedTextField(
                        value = introText,
                        onValueChange = { introText = it },
                        label = { Text("Texto de carta / introducción") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = observations,
                    onValueChange = { observations = it },
                    label = { Text("Observaciones") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = footerNote,
                    onValueChange = { footerNote = it },
                    label = { Text("Pie de página") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                HorizontalDivider()
                PdfColorPaletteSelector(
                    label = "Color Principal del Documento",
                    selectedHex = primaryColorHex,
                    onHexSelected = { primaryColorHex = it },
                    testTagPrefix = "pdf_editor_primary"
                )
                PdfColorPaletteSelector(
                    label = "Color de Acento / Resaltado",
                    selectedHex = accentColorHex,
                    onHexSelected = { accentColorHex = it },
                    testTagPrefix = "pdf_editor_accent"
                )
                HorizontalDivider()
                Text("Diseño rápido (Logotipo y Bloques):", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("LEFT" to "Logo Izquierda", "CENTER" to "Logo Centro", "RIGHT" to "Logo Derecha").forEach { (code, lbl) ->
                        FilterChip(selected = logoPosition == code, onClick = { logoPosition = code }, label = { Text(lbl) })
                    }
                    FilterChip(selected = showCodes, onClick = { showCodes = !showCodes }, label = { Text(if (showCodes) "Códigos visibles" else "Sin códigos") })
                    FilterChip(selected = showSignatures, onClick = { showSignatures = !showSignatures }, label = { Text(if (showSignatures) "Firmas visibles" else "Sin firmas") })
                }
                if (showSignatures) {
                    OutlinedTextField(
                        value = signatureLeftLabel,
                        onValueChange = { signatureLeftLabel = it },
                        label = { Text("Etiqueta Firma Izquierda (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = signatureCenterLabel,
                        onValueChange = { signatureCenterLabel = it },
                        label = { Text("Etiqueta Firma Central (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = signatureRightLabel,
                        onValueChange = { signatureRightLabel = it },
                        label = { Text("Etiqueta Firma Derecha (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onConfirmShare(current()) },
                    modifier = Modifier.testTag("pdf_editor_share_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Compartir")
                }
                Button(
                    onClick = { onConfirmSave(current()) },
                    modifier = Modifier.testTag("pdf_editor_save_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Guardar")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

/**
 * Multi-format Export Picker Dialog supporting Excel (.xls), CSV, PDF, TXT, and JSON.
 */
@Composable
fun ExportFormatDialog(
    title: String,
    subtitle: String,
    formats: List<ExportFormat> = ExportFormat.entries,
    onDismiss: () -> Unit,
    onExportSave: (ExportFormat) -> Unit = {},
    onExportShare: (ExportFormat) -> Unit = {},
    onPreview: ((ExportFormat) -> Unit)? = null
) {
    var selected by remember { mutableStateOf(formats.firstOrNull() ?: ExportFormat.EXCEL) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Description, contentDescription = null) },
        title = { Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(2.dp))
                formats.forEach { fmt ->
                    val isSelected = selected == fmt
                    Surface(
                        onClick = { selected = fmt },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("export_format_${fmt.ext}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            RadioButton(selected = isSelected, onClick = { selected = fmt })
                            Spacer(Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(fmt.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Text(fmt.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (onPreview != null) {
                Button(
                    onClick = { onPreview(selected) },
                    modifier = Modifier.testTag("export_preview_next_button")
                ) {
                    Text("Ver Vista Previa")
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onExportShare(selected) },
                        modifier = Modifier.testTag("export_share_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Compartir")
                    }
                    Button(
                        onClick = { onExportSave(selected) },
                        modifier = Modifier.testTag("export_save_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Guardar")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}
