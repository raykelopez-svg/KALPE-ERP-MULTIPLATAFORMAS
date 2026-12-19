package com.kalpe.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import com.kalpe.app.data.exporter.ExportFormat
import com.kalpe.app.data.model.PdfTextOverrides

/**
 * Quick Pre-Export PDF Text & Grammar Editor so the user can review and refine titles,
 * headers, intro paragraphs, observations, or footer text right before saving or sharing a PDF.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PdfTextEditorDialog(
    dialogHeading: String = "Revisar textos del PDF",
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
    var logoPosition by remember(initialOverrides) { mutableStateOf(initialOverrides.logoPosition) }
    var showCodes by remember(initialOverrides) { mutableStateOf(initialOverrides.showCodes) }
    var showSignatures by remember(initialOverrides) { mutableStateOf(initialOverrides.showSignatures) }

    fun current(): PdfTextOverrides = initialOverrides.copy(
        title = title.trim(),
        subtitle = subtitle.trim(),
        headerNote = headerNote.trim(),
        introText = introText.trim(),
        observations = observations.trim(),
        footerNote = footerNote.trim(),
        logoPosition = logoPosition,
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
                    "Puedes corregir ortografía, encabezados o redacción antes de generar el PDF.",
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
                Text("Diseño rápido (Logo y Bloques):", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("LEFT" to "Logo Izq.", "CENTER" to "Logo Centro", "RIGHT" to "Logo Der.").forEach { (code, lbl) ->
                        FilterChip(selected = logoPosition == code, onClick = { logoPosition = code }, label = { Text(lbl) })
                    }
                    FilterChip(selected = showCodes, onClick = { showCodes = !showCodes }, label = { Text(if (showCodes) "Códigos ✓" else "Sin Códigos") })
                    FilterChip(selected = showSignatures, onClick = { showSignatures = !showSignatures }, label = { Text(if (showSignatures) "Firmas ✓" else "Sin Firmas") })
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
