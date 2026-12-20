package com.kalpe.app.ui.screens

import com.kalpe.app.ui.components.spotlightTarget

import com.kalpe.app.ui.theme.kalpeColors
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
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
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.DeliveryNote
import com.kalpe.app.data.model.DeliveryNoteType
import com.kalpe.app.data.model.ErpLineItem
import com.kalpe.app.data.model.MachineryMoveType
import com.kalpe.app.data.model.MachineryMovement
import com.kalpe.app.data.model.MachineryStatus
import com.kalpe.app.data.model.NoteTemplateConfig
import com.kalpe.app.data.model.NoteTemplateType
import com.kalpe.app.data.model.PayrollRecord
import com.kalpe.app.data.model.PdfTextOverrides
import com.kalpe.app.data.model.SalesOpportunity
import com.kalpe.app.data.pdf.DepartmentPdfGenerator
import com.kalpe.app.data.pdf.ErpPdfGenerator
import com.kalpe.app.ui.components.KpiCard
import com.kalpe.app.ui.components.PdfPreviewDialog
import com.kalpe.app.ui.components.StatusPill
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.kalpe.app.ui.components.PdfColorPaletteSelector
import com.kalpe.app.ui.components.PdfColorPresets

/**
 * Dedicated Note Editor Studio ("Centro de Edición de Notas y Plantillas PDF").
 * Allows editing titles, subtitles, headers, intro wording, legal clauses/observations, footer,
 * signature labels, and corporate colors for all exportable ERP documents per company,
 * with live visual PDF preview before saving or sharing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteTemplateStudioScreen(
    snapshot: ErpWorkspaceSnapshot,
    onSaveTemplate: (
        existingId: String?,
        companyId: String,
        templateType: NoteTemplateType,
        customTitle: String,
        customSubtitle: String,
        headerNote: String,
        introParagraph: String,
        legalClause: String,
        footerNote: String,
        signatureLeftLabel: String,
        signatureCenterLabel: String,
        signatureRightLabel: String,
        logoPosition: String,
        logoScale: Double,
        fontScale: Double,
        primaryColorHex: String,
        accentColorHex: String,
        showPrices: Boolean,
        showCodes: Boolean,
        showSignatures: Boolean
    ) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val company = snapshot.activeCompany
    val savedByType = remember(snapshot.noteTemplates) {
        snapshot.noteTemplates.associateBy { it.typeEnum() }
    }

    var editingType by remember { mutableStateOf<NoteTemplateType?>(null) }
    var previewRequest by remember { mutableStateOf<Pair<NoteTemplateType, PdfTextOverrides>?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("note_template_studio_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiCard(
                    title = "Formatos PDF",
                    value = NoteTemplateType.entries.size.toString(),
                    subtitle = company?.shortName ?: "Empresa activa",
                    icon = Icons.Rounded.Description,
                    accentColor = kalpeColors.navy,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    title = "Personalizados",
                    value = savedByType.size.toString(),
                    subtitle = "Con vista previa real",
                    icon = Icons.Rounded.EditNote,
                    accentColor = kalpeColors.success,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = kalpeColors.slateContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .spotlightTarget("note_template_studio_screen")
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Centro de Edición de Notas y Formatos Exportables",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = kalpeColors.navy
                    )
                    Text(
                        text = "Personaliza títulos, encabezados, redacción, pie de página y firmas de cada documento de ${company?.shortName ?: "tu empresa"}. Antes de guardar, imprimir o compartir cualquier PDF siempre verás su vista previa visual.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        items(NoteTemplateType.entries, key = { it.code }) { tplType ->
            val saved = savedByType[tplType]
            val isCustomized = saved != null
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("template_card_${tplType.code.lowercase()}")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tplType.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Título activo: ${saved?.customTitle?.ifBlank { tplType.defaultTitle } ?: tplType.defaultTitle}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusPill(
                            label = if (isCustomized) "Personalizada" else "Estándar",
                            containerColor = if (isCustomized) kalpeColors.successContainer else kalpeColors.navyContainer,
                            contentColor = if (isCustomized) kalpeColors.success else kalpeColors.navy
                        )
                    }

                    if (saved != null) {
                        val posLbl = when (saved.logoPosition.uppercase()) {
                            "CENTER" -> "Logo Centro"
                            "RIGHT" -> "Logo Derecha"
                            else -> "Logo Izquierda"
                        }
                        val visTags = listOfNotNull(
                            posLbl,
                            "Escala ${(saved.logoScale * 100).toInt()}%",
                            "Letra ${(saved.fontScale * 100).toInt()}%",
                            if (saved.showPrices) "Con precios" else "Sin precios",
                            if (saved.showCodes) "Con códigos" else "Sin códigos",
                            if (saved.showSignatures) "Con firmas" else "Sin firmas"
                        ).joinToString(" • ")
                        Text(
                            text = visTags,
                            style = MaterialTheme.typography.labelSmall,
                            color = kalpeColors.slate,
                            fontWeight = FontWeight.Medium
                        )
                        if (saved.primaryColorHex.isNotBlank() || saved.accentColorHex.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Colores:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (PdfColorPresets.isValidHex(saved.primaryColorHex)) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(android.graphics.Color.parseColor(saved.primaryColorHex)),
                                        modifier = Modifier.size(14.dp)
                                    ) {}
                                }
                                if (PdfColorPresets.isValidHex(saved.accentColorHex)) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(android.graphics.Color.parseColor(saved.accentColorHex)),
                                        modifier = Modifier.size(14.dp)
                                    ) {}
                                }
                            }
                        }
                        val previewSummary = listOfNotNull(
                            saved.customSubtitle.takeIf { it.isNotBlank() }?.let { "Subtítulo: $it" },
                            saved.headerNote.takeIf { it.isNotBlank() }?.let { "Cabecera: $it" },
                            saved.introText.takeIf { it.isNotBlank() }?.let { "Introducción: ${it.take(80)}" },
                            saved.legalClause.takeIf { it.isNotBlank() }?.let { "Cláusula: ${it.take(80)}" },
                            saved.footerNote.takeIf { it.isNotBlank() }?.let { "Pie de página: $it" }
                        ).joinToString("\n")
                        if (previewSummary.isNotBlank()) {
                            Text(
                                text = previewSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { editingType = tplType },
                            enabled = company != null,
                            modifier = Modifier.testTag("edit_template_${tplType.code.lowercase()}")
                        ) {
                            Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Editar Formato")
                        }
                        OutlinedButton(
                            onClick = {
                                if (company != null) {
                                    val ov = saved?.toOverrides() ?: defaultOverridesFor(tplType, company)
                                    previewRequest = tplType to ov
                                }
                            },
                            enabled = company != null,
                            modifier = Modifier.testTag("preview_template_${tplType.code.lowercase()}")
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Vista Previa PDF")
                        }
                    }
                }
            }
        }
    }

    val activeEditType = editingType
    if (activeEditType != null && company != null) {
        val existing = savedByType[activeEditType]
        TemplateEditorDialog(
            company = company,
            templateType = activeEditType,
            existing = existing,
            onDismiss = { editingType = null },
            onPreview = { ov -> previewRequest = activeEditType to ov },
            onSave = { title, subtitle, header, intro, clause, footer, sigLeft, sigCenter, sigRight, logoPos, logoScale, fontScale, primaryHex, accentHex, showPrices, showCodes, showSigs ->
                onSaveTemplate(
                    existing?.id,
                    company.id,
                    activeEditType,
                    title,
                    subtitle,
                    header,
                    intro,
                    clause,
                    footer,
                    sigLeft,
                    sigCenter,
                    sigRight,
                    logoPos,
                    logoScale,
                    fontScale,
                    primaryHex,
                    accentHex,
                    showPrices,
                    showCodes,
                    showSigs
                )
                editingType = null
            }
        )
    }

    val activePreview = previewRequest
    if (activePreview != null && company != null) {
        val (tplType, initialOv) = activePreview
        val supportsPriceToggle = tplType in listOf(
            NoteTemplateType.NOTA_ENTREGA,
            NoteTemplateType.NOTA_RETORNO,
            NoteTemplateType.SERVICIO_ESPECIAL
        )
        PdfPreviewDialog(
            documentTitle = "Muestra — ${tplType.label}",
            fileName = "Muestra_${tplType.code}_${company.shortName.replace(' ', '_')}.pdf",
            shareSubject = "Formato ${tplType.label} — ${company.shortName}",
            initialOverrides = initialOv,
            initialShowPrices = if (supportsPriceToggle) false else null,
            buildPdf = if (supportsPriceToggle) null else ({ ov ->
                buildSamplePdfForTemplate(
                    context = context,
                    company = company,
                    snapshot = snapshot,
                    templateType = tplType,
                    overrides = ov ?: initialOv
                )
            }),
            buildPdfWithPricing = if (supportsPriceToggle) ({ ov, show ->
                buildSamplePdfForTemplate(
                    context = context,
                    company = company,
                    snapshot = snapshot,
                    templateType = tplType,
                    overrides = ov ?: initialOv,
                    showPrices = show
                )
            }) else null,
            onNotify = onNotify,
            onDismiss = { previewRequest = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TemplateEditorDialog(
    company: Company,
    templateType: NoteTemplateType,
    existing: NoteTemplateConfig?,
    onDismiss: () -> Unit,
    onPreview: (PdfTextOverrides) -> Unit,
    onSave: (
        title: String,
        subtitle: String,
        header: String,
        intro: String,
        legalClause: String,
        footer: String,
        sigLeft: String,
        sigCenter: String,
        sigRight: String,
        logoPosition: String,
        logoScale: Double,
        fontScale: Double,
        primaryColorHex: String,
        accentColorHex: String,
        showPrices: Boolean,
        showCodes: Boolean,
        showSignatures: Boolean
    ) -> Unit
) {
    val defaultOv = remember(templateType, company) { defaultOverridesFor(templateType, company) }
    var customTitle by remember(existing, templateType) {
        mutableStateOf(existing?.customTitle?.ifBlank { defaultOv.title } ?: defaultOv.title)
    }
    var customSubtitle by remember(existing, templateType) {
        mutableStateOf(existing?.customSubtitle ?: "")
    }
    var headerNote by remember(existing, templateType) {
        mutableStateOf(existing?.headerNote?.ifBlank { defaultOv.headerNote } ?: defaultOv.headerNote)
    }
    var introText by remember(existing, templateType) {
        mutableStateOf(existing?.introText?.ifBlank { defaultOv.introText } ?: defaultOv.introText)
    }
    var legalClause by remember(existing, templateType) {
        mutableStateOf(existing?.legalClause ?: "")
    }
    var footerNote by remember(existing, templateType) {
        mutableStateOf(existing?.footerNote?.ifBlank { defaultOv.footerNote } ?: defaultOv.footerNote)
    }
    var sigLeft by remember(existing, templateType) {
        mutableStateOf(existing?.signatureLeftLabel?.ifBlank { "ENTREGADO POR" } ?: "ENTREGADO POR")
    }
    var sigCenter by remember(existing, templateType) {
        mutableStateOf(existing?.signatureCenterLabel?.ifBlank { "TRANSPORTADO POR" } ?: "TRANSPORTADO POR")
    }
    var sigRight by remember(existing, templateType) {
        mutableStateOf(existing?.signatureRightLabel?.ifBlank { "RECIBIDO POR" } ?: "RECIBIDO POR")
    }
    var logoPosition by remember(existing, templateType) {
        mutableStateOf(existing?.logoPosition?.ifBlank { "LEFT" } ?: "LEFT")
    }
    var logoScale by remember(existing, templateType) {
        mutableStateOf(existing?.logoScale ?: 1.0)
    }
    var fontScale by remember(existing, templateType) {
        mutableStateOf(existing?.fontScale ?: 1.0)
    }
    var primaryColorHex by remember(existing, templateType) {
        mutableStateOf(existing?.primaryColorHex ?: "")
    }
    var accentColorHex by remember(existing, templateType) {
        mutableStateOf(existing?.accentColorHex ?: "")
    }
    var showPrices by remember(existing, templateType) {
        mutableStateOf(existing?.showPrices ?: true)
    }
    var showCodes by remember(existing, templateType) {
        mutableStateOf(existing?.showCodes ?: true)
    }
    var showSignatures by remember(existing, templateType) {
        mutableStateOf(existing?.showSignatures ?: true)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.EditNote, contentDescription = null) },
        title = { Text("Editar: ${templateType.label}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Personaliza textos, colores, logotipo, firmas, tamaño de letra y columnas visibles para ${company.shortName}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = customTitle,
                    onValueChange = { customTitle = it },
                    label = { Text("Título Principal del Documento") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("studio_title_input")
                )
                OutlinedTextField(
                    value = customSubtitle,
                    onValueChange = { customSubtitle = it },
                    label = { Text("Subtítulo / Referencia Corporativa") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("studio_subtitle_input")
                )
                OutlinedTextField(
                    value = headerNote,
                    onValueChange = { headerNote = it },
                    label = { Text("Encabezado / Lema Corporativo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = introText,
                    onValueChange = { introText = it },
                    label = { Text("Párrafo Introductorio / Carta") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = legalClause,
                    onValueChange = { legalClause = it },
                    label = { Text("Cláusula Legal / Observaciones Fijas") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("studio_clause_input")
                )
                OutlinedTextField(
                    value = footerNote,
                    onValueChange = { footerNote = it },
                    label = { Text("Pie de Página Oficial") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                HorizontalDivider()
                PdfColorPaletteSelector(
                    label = "Color Principal de la Nota",
                    selectedHex = primaryColorHex,
                    onHexSelected = { primaryColorHex = it },
                    testTagPrefix = "studio_primary_color"
                )
                PdfColorPaletteSelector(
                    label = "Color de Acento / Resaltado",
                    selectedHex = accentColorHex,
                    onHexSelected = { accentColorHex = it },
                    testTagPrefix = "studio_accent_color"
                )
                HorizontalDivider()
                Text("Posición y Escala del Logotipo", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("LEFT" to "Izquierda", "CENTER" to "Centro", "RIGHT" to "Derecha").forEach { (code, lbl) ->
                        FilterChip(
                            selected = logoPosition == code,
                            onClick = { logoPosition = code },
                            label = { Text(lbl) },
                            modifier = Modifier.testTag("studio_logo_pos_${code.lowercase()}")
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(0.8 to "Logotipo Compacto", 1.0 to "Logotipo Estándar", 1.25 to "Logotipo Grande").forEach { (sc, lbl) ->
                        FilterChip(
                            selected = kotlin.math.abs(logoScale - sc) < 0.05,
                            onClick = { logoScale = sc },
                            label = { Text(lbl) }
                        )
                    }
                }
                Text("Tamaño de Letra PDF", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(0.9 to "Compacta (90%)", 1.0 to "Estándar (100%)", 1.15 to "Grande (115%)").forEach { (sc, lbl) ->
                        FilterChip(
                            selected = kotlin.math.abs(fontScale - sc) < 0.04,
                            onClick = { fontScale = sc },
                            label = { Text(lbl) }
                        )
                    }
                }
                Text("Columnas y Bloques Visibles", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = showPrices,
                        onClick = { showPrices = !showPrices },
                        label = { Text(if (showPrices) "Precios: Sí" else "Precios: No") },
                        modifier = Modifier.testTag("studio_toggle_prices")
                    )
                    FilterChip(
                        selected = showCodes,
                        onClick = { showCodes = !showCodes },
                        label = { Text(if (showCodes) "Códigos SKU: Sí" else "Códigos: No") },
                        modifier = Modifier.testTag("studio_toggle_codes")
                    )
                    FilterChip(
                        selected = showSignatures,
                        onClick = { showSignatures = !showSignatures },
                        label = { Text(if (showSignatures) "Firmas: Sí" else "Firmas: No") },
                        modifier = Modifier.testTag("studio_toggle_signatures")
                    )
                }
                HorizontalDivider()
                Text("Etiquetas de Firmas en el Documento", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = sigLeft,
                    onValueChange = { sigLeft = it },
                    label = { Text("Firma Izquierda") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sigCenter,
                    onValueChange = { sigCenter = it },
                    label = { Text("Firma Central") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("studio_sig_center_input")
                )
                OutlinedTextField(
                    value = sigRight,
                    onValueChange = { sigRight = it },
                    label = { Text("Firma Derecha") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = {
                        onPreview(
                            PdfTextOverrides(
                                title = customTitle.trim(),
                                subtitle = customSubtitle.trim(),
                                headerNote = headerNote.trim(),
                                introText = introText.trim(),
                                observations = legalClause.trim(),
                                footerNote = footerNote.trim(),
                                signatureLeftLabel = sigLeft.trim(),
                                signatureCenterLabel = sigCenter.trim(),
                                signatureRightLabel = sigRight.trim(),
                                logoPosition = logoPosition,
                                logoScale = logoScale.toFloat(),
                                fontScale = fontScale.toFloat(),
                                primaryColorHex = primaryColorHex,
                                accentColorHex = accentColorHex,
                                showPrices = showPrices,
                                showCodes = showCodes,
                                showSignatures = showSignatures
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("studio_preview_button")
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ver Vista Previa Real del PDF")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        customTitle.trim(),
                        customSubtitle.trim(),
                        headerNote.trim(),
                        introText.trim(),
                        legalClause.trim(),
                        footerNote.trim(),
                        sigLeft.trim(),
                        sigCenter.trim(),
                        sigRight.trim(),
                        logoPosition,
                        logoScale,
                        fontScale,
                        primaryColorHex,
                        accentColorHex,
                        showPrices,
                        showCodes,
                        showSignatures
                    )
                },
                modifier = Modifier.testTag("studio_save_template_button")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Guardar Plantilla")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

private fun defaultOverridesFor(type: NoteTemplateType, company: Company): PdfTextOverrides =
    PdfTextOverrides(
        title = type.defaultTitle,
        headerNote = company.pdfHeaderNote,
        introText = when (type) {
            NoteTemplateType.MAQUINARIA_TR_RT, NoteTemplateType.CRONOGRAMA_MAQUINARIA -> company.pdfMachineryIntro
            else -> company.pdfDeliveryIntro
        },
        footerNote = company.pdfFooterNote.ifBlank { "${company.shortName} • Documento Oficial Kálpe" }
    )

private fun buildSamplePdfForTemplate(
    context: android.content.Context,
    company: Company,
    snapshot: ErpWorkspaceSnapshot,
    templateType: NoteTemplateType,
    overrides: PdfTextOverrides,
    showPrices: Boolean = false
): ByteArray {
    return when (templateType) {
        NoteTemplateType.NOTA_ENTREGA, NoteTemplateType.NOTA_RETORNO, NoteTemplateType.SERVICIO_ESPECIAL -> {
            val realNote = snapshot.deliveryNotes.firstOrNull {
                when (templateType) {
                    NoteTemplateType.NOTA_RETORNO -> it.isReturnNote()
                    NoteTemplateType.SERVICIO_ESPECIAL -> it.isSpecialService()
                    else -> !it.isReturnNote()
                }
            } ?: DeliveryNote(
                controlNumber = if (templateType == NoteTemplateType.NOTA_RETORNO) "NR-MUESTRA-0001" else "NE-MUESTRA-0001",
                noteType = if (templateType == NoteTemplateType.NOTA_RETORNO) DeliveryNoteType.RETORNO.code else DeliveryNoteType.ENTREGA.code,
                clientName = snapshot.clients.firstOrNull()?.name ?: "CLIENTE DE MUESTRA",
                receiverName = "Supervisor de Sede",
                dispatcherName = "Almacén Central",
                carrierName = "Transporte Propio",
                totalUsd = 145.50,
                bcvRateAtIssue = snapshot.settings.bcvRate,
                items = listOf(
                    ErpLineItem(sku = "MAT-001", description = "Desinfectante Concentrado Galón", uom = "GAL", quantity = 4.0, unitCostUsd = 18.0).toMap(),
                    ErpLineItem(sku = "EPP-002", description = "Guantes de Nitrilo Industrial", uom = "PAR", quantity = 10.0, unitCostUsd = 7.35).toMap()
                )
            )
            ErpPdfGenerator.buildDeliveryNotePdf(company, realNote, context, overrides, showPrices = showPrices)
        }

        NoteTemplateType.MAQUINARIA_TR_RT -> {
            val realMv = snapshot.machineryMovements.firstOrNull() ?: MachineryMovement(
                controlNumber = "TR-2026-0001",
                movementType = MachineryMoveType.TRASLADO.code,
                assetCode = "AM-BR-001",
                assetDescription = "Pulidora Industrial 17 pulgadas",
                originLocation = company.warehouseName.ifBlank { "Almacén Principal" },
                destinationLocation = snapshot.clients.firstOrNull()?.name ?: "SEDE CLIENTE",
                resultingStatus = MachineryStatus.OPERATIVA.code,
                dispatcherName = "Analista de Almacén",
                transportName = "Líder de Proyecto",
                receiverName = "Supervisor Cliente",
                reason = "Asignación operativa en sede"
            )
            val asset = snapshot.machineryAssets.firstOrNull { it.id == realMv.assetId || it.code == realMv.assetCode }
            ErpPdfGenerator.buildMachineryTransferPdf(company, realMv, asset, context, overrides)
        }

        NoteTemplateType.CRONOGRAMA_MAQUINARIA -> {
            ErpPdfGenerator.buildMaintenanceSchedulePdf(
                company = company,
                periodLabel = "MES ACTUAL",
                tasks = snapshot.maintenanceTasks.take(12),
                context = context,
                overrides = overrides,
                allAssets = snapshot.machineryAssets.take(15)
            )
        }

        NoteTemplateType.PROPUESTA_VENTAS -> {
            val realOpp = snapshot.salesOpportunities.firstOrNull() ?: SalesOpportunity(
                proposalCode = "PROP-2026-0001",
                clientName = snapshot.clients.firstOrNull()?.name ?: "CLIENTE CORPORATIVO",
                contactName = "Gerencia de Servicios Generales",
                scopeDescription = "Servicio integral de mantenimiento y dotación operativa mensual con supervisión dedicada.",
                estimatedAmountUsd = 1850.0,
                monthlyRecurringUsd = 1850.0
            )
            DepartmentPdfGenerator.buildSalesProposalPdf(company, realOpp, snapshot.settings.bcvRate, context, overrides)
        }

        NoteTemplateType.RECIBO_NOMINA -> {
            val realPay = snapshot.payrollRecords.firstOrNull() ?: PayrollRecord(
                periodLabel = "1ra Quincena Actual",
                workerName = snapshot.workers.firstOrNull()?.fullName ?: "TRABAJADOR DE MUESTRA",
                workerCedula = snapshot.workers.firstOrNull()?.cedula ?: "V-20.000.000",
                role = "Operario de Limpieza",
                workCenter = snapshot.clients.firstOrNull()?.name ?: "SEDE PRINCIPAL",
                baseSalaryUsd = 140.0,
                bonusesUsd = 35.0,
                deductionsUsd = 5.0,
                netPayUsd = 170.0,
                bcvRate = snapshot.settings.bcvRate
            )
            DepartmentPdfGenerator.buildPayrollReceiptPdf(company, realPay, context, overrides)
        }

        NoteTemplateType.ORDEN_COMPRA -> {
            val realReq = snapshot.purchaseRequests.firstOrNull() ?: com.kalpe.app.data.model.PurchaseRequest(
                requestCode = "OC-2026-0001",
                title = "Reposición Mensual de Materiales y Químicos",
                supplierName = snapshot.suppliers.firstOrNull()?.name ?: "PROVEEDOR CORPORATIVO C.A.",
                requesterName = "Departamento de Compras",
                subtotalUsd = 320.0,
                ivaUsd = 51.20,
                withholdingUsd = if (company.withholdingAgent) 38.40 else 0.0,
                totalUsd = if (company.withholdingAgent) 332.80 else 371.20,
                items = listOf(
                    ErpLineItem(sku = "MAT-001", description = "Desinfectante Concentrado Galón", uom = "GAL", quantity = 10.0, unitCostUsd = 18.0).toMap(),
                    ErpLineItem(sku = "EPP-001", description = "Guantes de Nitrilo Industrial", uom = "PAR", quantity = 20.0, unitCostUsd = 7.0).toMap()
                )
            )
            val sup = snapshot.suppliers.firstOrNull { it.id == realReq.supplierId }
            ErpPdfGenerator.buildPurchaseOrderPdf(company, realReq, sup, snapshot.settings.bcvRate, context, overrides)
        }

        NoteTemplateType.CRONOGRAMA_OPERACIONES -> {
            val rows = snapshot.cleaningSchedules.take(10).map {
                listOf(it.leaderName.ifBlank { "Líder" }, it.clientName, it.scheduledVisitDate.ifBlank { it.dayOfWeek }, it.shift, it.statusEnum().label)
            }.ifEmpty {
                listOf(
                    listOf("Líder de Operaciones", "Sede Principal", "Lun / Mié / Vie", "Diurno", "Programado"),
                    listOf("Supervisor de Zona", "Sucursal Este", "Mar / Jue", "Diurno", "En Curso")
                )
            }
            DepartmentPdfGenerator.buildGenericTablePdf(
                title = overrides.title.ifBlank { templateType.defaultTitle },
                subtitle = "Planificación Operativa — ${company.shortName}",
                company = company,
                headers = listOf("LÍDER", "CLIENTE / SEDE", "FECHA / DÍAS", "TURNO", "ESTADO"),
                rows = rows,
                context = context,
                overrides = overrides
            )
        }

        NoteTemplateType.HOJA_RUTA_TRANSPORTE -> {
            val rows = snapshot.transportTrips.take(10).map {
                listOf(it.tripCode.ifBlank { "TR-001" }, it.driverName, it.destinationName, it.vehiclePlate.ifBlank { "-" }, it.statusEnum().label)
            }.ifEmpty {
                listOf(
                    listOf("TR-2026-001", "Chofer Corporativo", "Sede Cliente Norte", "AB123CD", "En Ruta"),
                    listOf("TR-2026-002", "Chofer Corporativo", "Proveedor Central", "AB123CD", "Completado")
                )
            }
            DepartmentPdfGenerator.buildGenericTablePdf(
                title = overrides.title.ifBlank { templateType.defaultTitle },
                subtitle = "Control de Despachos y Paradas — ${company.shortName}",
                company = company,
                headers = listOf("VIAJE", "CHOFER", "DESTINO / RUTA", "PLACA", "ESTADO"),
                rows = rows,
                context = context,
                overrides = overrides
            )
        }

        else -> {
            DepartmentPdfGenerator.buildGenericTablePdf(
                title = overrides.title.ifBlank { templateType.defaultTitle },
                subtitle = "Vista previa oficial — ${templateType.label}",
                company = company,
                headers = listOf("CÓDIGO", "DESCRIPCIÓN", "CANT.", "REFERENCIA"),
                rows = listOf(
                    listOf("REF-001", "Ejemplo de línea impresa conforme a tu plantilla corporativa", "1", "Válido"),
                    listOf("REF-002", "Verificación de ortografía, márgenes, logo y pie de página", "2", "OK")
                ),
                context = context,
                overrides = overrides
            )
        }
    }
}
