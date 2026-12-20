package com.kalpe.app.ui.components

import com.kalpe.app.ui.theme.kalpeColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.kalpe.app.data.exporter.InventoryExcelExporter
import com.kalpe.app.data.exporter.InventoryExportGroup
import com.kalpe.app.data.exporter.ProductInventoryBucket
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.EmeraldContainer
import com.kalpe.app.ui.theme.EmeraldSuccess
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot

@Composable
fun InventoryExportDialog(
    snapshot: ErpWorkspaceSnapshot,
    onDismiss: () -> Unit,
    onResultMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val company = snapshot.activeCompany
    var selectedGroup by remember { mutableStateOf(InventoryExportGroup.ALL_SEPARATED) }
    var previewPayload by remember { mutableStateOf<ExportPreviewPayload?>(null) }

    val counts = remember(snapshot.products, snapshot.machineryAssets, snapshot.specialServices) {
        val grouped = snapshot.products.groupBy { InventoryExcelExporter.classifyProduct(it) }
        val unified = snapshot.products.groupBy { InventoryExcelExporter.classifyStockCategory(it) }
        mapOf(
            InventoryExportGroup.ALL_SEPARATED to (snapshot.products.size + snapshot.machineryAssets.size + snapshot.specialServices.size),
            InventoryExportGroup.QUIMICOS_LIMPIEZA to grouped[ProductInventoryBucket.QUIMICOS_LIMPIEZA].orEmpty().size,
            InventoryExportGroup.EPP_UNIFORMES to grouped[ProductInventoryBucket.EPP_UNIFORMES].orEmpty().size,
            InventoryExportGroup.MATERIALES_REPUESTOS to grouped[ProductInventoryBucket.MATERIALES_REPUESTOS].orEmpty().size,
            InventoryExportGroup.UNIFORMES_UN24 to unified[com.kalpe.app.data.exporter.StockUnifiedCategory.UNIFORMES_UN24].orEmpty().size,
            InventoryExportGroup.UNIFORMES_UM24 to unified[com.kalpe.app.data.exporter.StockUnifiedCategory.UNIFORMES_UM24].orEmpty().size,
            InventoryExportGroup.OFICINA to unified[com.kalpe.app.data.exporter.StockUnifiedCategory.OFICINA].orEmpty().size,
            InventoryExportGroup.MAQUINARIAS to snapshot.machineryAssets.size,
            InventoryExportGroup.SERVICIOS_ESPECIALES to snapshot.specialServices.size
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.TableChart, contentDescription = null, tint = kalpeColors.success) },
        title = { Text("Exportar Inventarios a Excel (.xlsx)") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Empresa: ${company?.shortName ?: "Sin empresa"} • Selecciona si deseas el libro completo con hojas separadas o un inventario individual. Se abrirá una vista previa antes de guardar o compartir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                InventoryExportGroup.entries.forEach { group ->
                    val selected = selectedGroup == group
                    val count = counts[group] ?: 0
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) EmeraldContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) EmeraldSuccess else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedGroup = group }
                            .testTag("export_group_${group.code.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selected, onClick = { selectedGroup = group })
                            Spacer(Modifier.width(4.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = group.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatusPill(
                                        label = "$count reg.",
                                        containerColor = kalpeColors.slateContainer,
                                        contentColor = kalpeColors.slate
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = group.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (company == null) return@Button
                    val (fileName, bytes) = InventoryExcelExporter.buildInventoryXlsx(
                        company = company,
                        bcvRate = snapshot.settings.bcvRate,
                        products = snapshot.products,
                        machineryAssets = snapshot.machineryAssets,
                        specialServices = snapshot.specialServices,
                        deliveryNotes = snapshot.deliveryNotes,
                        group = selectedGroup
                    )
                    val sheets = InventoryExcelExporter.buildInventoryPreviewSheets(
                        company = company,
                        bcvRate = snapshot.settings.bcvRate,
                        products = snapshot.products,
                        machineryAssets = snapshot.machineryAssets,
                        specialServices = snapshot.specialServices,
                        deliveryNotes = snapshot.deliveryNotes,
                        group = selectedGroup
                    )
                    previewPayload = ExportPreviewPayload(
                        title = selectedGroup.label,
                        subtitle = "${company.shortName} • ${sheets.size} hoja(s)",
                        fileName = fileName,
                        mimeType = InventoryExcelExporter.XLSX_MIME,
                        bytes = bytes,
                        sheets = sheets,
                        onShare = {
                            InventoryExcelExporter.shareXlsx(
                                context = context,
                                fileName = fileName,
                                bytes = bytes,
                                subject = "Inventario Excel — ${company.shortName} (${selectedGroup.label})"
                            ).onSuccess {
                                onResultMessage("Archivo $fileName listo para compartir.")
                                onDismiss()
                            }.onFailure { err ->
                                onResultMessage("Error compartiendo Excel: ${err.localizedMessage}")
                            }
                        }
                    )
                },
                enabled = company != null,
                modifier = Modifier.testTag("export_excel_preview_button")
            ) {
                Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Ver Vista Previa (.xlsx)")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )

    val activePreview = previewPayload
    if (activePreview != null) {
        ExportPreviewDialog(
            title = activePreview.title,
            subtitle = activePreview.subtitle,
            fileName = activePreview.fileName,
            mimeType = activePreview.mimeType,
            bytes = activePreview.bytes,
            sheets = activePreview.sheets,
            rawTextPreview = activePreview.rawTextPreview,
            onShare = activePreview.onShare,
            onNotify = { msg ->
                onResultMessage(msg)
                onDismiss()
            },
            onDismiss = { previewPayload = null }
        )
    }
}
