package com.example.ui.screens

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
import com.example.data.model.Company
import com.example.data.model.DeliveryNote
import com.example.data.model.DeliveryNoteType
import com.example.data.model.ErpLineItem
import com.example.data.model.MachineryMoveType
import com.example.data.model.MachineryMovement
import com.example.data.model.MachineryStatus
import com.example.data.model.NoteTemplateConfig
import com.example.data.model.NoteTemplateType
import com.example.data.model.PayrollRecord
import com.example.data.model.PdfTextOverrides
import com.example.data.model.SalesOpportunity
import com.example.data.pdf.DepartmentPdfGenerator
import com.example.data.pdf.ErpPdfGenerator
import com.example.ui.components.KpiCard
import com.example.ui.components.PdfPreviewDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NavyContainer
import com.example.ui.theme.NavyPrimary
import com.example.viewmodel.ErpWorkspaceSnapshot

/**
 * Dedicated Note Editor Studio ("Centro de Notas y Plantillas PDF").
 * Allows editing titles, headers, intro wording, footer, and signature labels for all 10
 * exportable ERP documents per company, with live visual PDF preview before saving or sharing.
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
        headerNote: String,
        introParagraph: String,
        footerNote: String,
        signatureLeftLabel: String,
        signatureRightLabel: String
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
                    accentColor = NavyPrimary,
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    title = "Personalizados",
                    value = savedByType.size.toString(),
                    subtitle = "Con vista previa real",
                    icon = Icons.Rounded.EditNote,
                    accentColor = EmeraldSuccess,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = CyanContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Centro de Edición de Notas y Formatos Exportables",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = NavyPrimary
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
                            containerColor = if (isCustomized) EmeraldContainer else NavyContainer,
                            contentColor = if (isCustomized) EmeraldSuccess else NavyPrimary
                        )
                    }

                    if (saved != null) {
                        val previewSummary = listOfNotNull(
                            saved.headerNote.takeIf { it.isNotBlank() }?.let { "Cabecera: $it" },
                            saved.introText.takeIf { it.isNotBlank() }?.let { "Intro: ${it.take(80)}" },
                            saved.footerNote.takeIf { it.isNotBlank() }?.let { "Pie: $it" }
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
            onSave = { title, header, intro, footer, sigLeft, sigRight ->
                onSaveTemplate(
                    existing?.id,
                    company.id,
                    activeEditType,
                    title,
                    header,
                    intro,
                    footer,
                    sigLeft,
                    sigRight
                )
                editingType = null
            }
        )
    }

    val activePreview = previewRequest
    if (activePreview != null && company != null) {
        val (tplType, initialOv) = activePreview
        PdfPreviewDialog(
            documentTitle = "Muestra — ${tplType.label}",
            fileName = "Muestra_${tplType.code}_${company.shortName.replace(' ', '_')}.pdf",
            shareSubject = "Formato ${tplType.label} — ${company.shortName}",
            initialOverrides = initialOv,
            buildPdf = { ov ->
                buildSamplePdfForTemplate(
                    context = context,
                    company = company,
                    snapshot = snapshot,
                    templateType = tplType,
                    overrides = ov ?: initialOv
                )
            },
            onNotify = onNotify,
            onDismiss = { previewRequest = null }
        )
    }
}

@Composable
private fun TemplateEditorDialog(
    company: Company,
    templateType: NoteTemplateType,
    existing: NoteTemplateConfig?,
    onDismiss: () -> Unit,
    onPreview: (PdfTextOverrides) -> Unit,
    onSave: (
        title: String,
        header: String,
        intro: String,
        footer: String,
        sigLeft: String,
        sigRight: String
    ) -> Unit
) {
    val defaultOv = remember(templateType, company) { defaultOverridesFor(templateType, company) }
    var customTitle by remember(existing, templateType) {
        mutableStateOf(existing?.customTitle?.ifBlank { defaultOv.title } ?: defaultOv.title)
    }
    var headerNote by remember(existing, templateType) {
        mutableStateOf(existing?.headerNote?.ifBlank { defaultOv.headerNote } ?: defaultOv.headerNote)
    }
    var introText by remember(existing, templateType) {
        mutableStateOf(existing?.introText?.ifBlank { defaultOv.introText } ?: defaultOv.introText)
    }
    var footerNote by remember(existing, templateType) {
        mutableStateOf(existing?.footerNote?.ifBlank { defaultOv.footerNote } ?: defaultOv.footerNote)
    }
    var sigLeft by remember(existing, templateType) {
        mutableStateOf(existing?.signatureLeftLabel?.ifBlank { "ENTREGADO POR" } ?: "ENTREGADO POR")
    }
    var sigRight by remember(existing, templateType) {
        mutableStateOf(existing?.signatureRightLabel?.ifBlank { "RECIBIDO POR" } ?: "RECIBIDO POR")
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
                    "Los cambios se guardan para ${company.shortName} y se aplicarán automáticamente al previsualizar, imprimir o exportar.",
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
                    value = footerNote,
                    onValueChange = { footerNote = it },
                    label = { Text("Pie de Página Oficial") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                HorizontalDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sigLeft,
                        onValueChange = { sigLeft = it },
                        label = { Text("Firma Izquierda") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sigRight,
                        onValueChange = { sigRight = it },
                        label = { Text("Firma Derecha") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = {
                        onPreview(
                            PdfTextOverrides(
                                title = customTitle.trim(),
                                headerNote = headerNote.trim(),
                                introText = introText.trim(),
                                footerNote = footerNote.trim()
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
                        headerNote.trim(),
                        introText.trim(),
                        footerNote.trim(),
                        sigLeft.trim(),
                        sigRight.trim()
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
        footerNote = company.pdfFooterNote.ifBlank { "${company.shortName} • Documento Oficial NexusERP" }
    )

private fun buildSamplePdfForTemplate(
    context: android.content.Context,
    company: Company,
    snapshot: ErpWorkspaceSnapshot,
    templateType: NoteTemplateType,
    overrides: PdfTextOverrides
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
            ErpPdfGenerator.buildDeliveryNotePdf(company, realNote, context, overrides)
        }

        NoteTemplateType.MAQUINARIA_TR_RT -> {
            val realMv = snapshot.machineryMovements.firstOrNull() ?: MachineryMovement(
                controlNumber = "TR-2026-0001",
                movementType = MachineryMoveType.TRASLADO.code,
                assetCode = "AM-BR-001",
                assetDescription = "Pulidora Industrial 17 pulgadas",
                originLocation = company.warehouseName.ifBlank { "ALMACEN MANSERCA" },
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
