package com.kalpe.app.ui.components

import com.kalpe.app.ui.theme.kalpeColors
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kalpe.app.data.pdf.ErpPdfGenerator
import com.kalpe.app.ui.theme.CyanContainer
import com.kalpe.app.ui.theme.CyanSecondary
import com.kalpe.app.ui.theme.NavyContainer
import com.kalpe.app.ui.theme.NavyPrimary

data class ExportPreviewSheet(
    val sheetName: String,
    val headers: List<String>,
    val rows: List<List<String>>
)

data class ExportPreviewPayload(
    val title: String,
    val subtitle: String,
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray,
    val sheets: List<ExportPreviewSheet> = emptyList(),
    val rawTextPreview: String? = null,
    val onShare: () -> Unit
)

/**
 * Mandatory Visual Preview Dialog shown BEFORE any non-PDF file (.xlsx, .xls, .csv, .txt, .json,
 * SENIAT .txt/.csv, or CSV template) is saved to disk or shared outside the app.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExportPreviewDialog(
    title: String,
    subtitle: String = "",
    fileName: String,
    mimeType: String,
    bytes: ByteArray,
    sheets: List<ExportPreviewSheet> = emptyList(),
    rawTextPreview: String? = null,
    onShare: () -> Unit,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedSheetIdx by remember(sheets) { mutableIntStateOf(0) }
    val safeSheetIdx = selectedSheetIdx.coerceIn(0, (sheets.size - 1).coerceAtLeast(0))
    val activeSheet = sheets.getOrNull(safeSheetIdx)

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(mimeType.ifBlank { "*/*" })
    ) { uri ->
        if (uri != null) {
            ErpPdfGenerator.writeBytesToUri(context, uri, bytes)
                .onSuccess {
                    onNotify("Archivo '$fileName' guardado correctamente.")
                    onDismiss()
                }
                .onFailure { err ->
                    onNotify(err.localizedMessage ?: "No se pudo guardar el archivo.")
                }
        }
    }

    val decodedText = remember(bytes, rawTextPreview, sheets) {
        if (rawTextPreview != null) {
            rawTextPreview
        } else if (sheets.isEmpty()) {
            runCatching {
                bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF").take(14_000)
            }.getOrDefault("Vista previa binaria (${bytes.size} bytes)")
        } else {
            ""
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .padding(10.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = kalpeColors.navy
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildString {
                            append(fileName)
                            if (subtitle.isNotBlank()) append(" • $subtitle")
                            append(" • ${(bytes.size / 1024).coerceAtLeast(1)} KB")
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("export_preview_close_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cerrar vista previa")
                    }
                }

                HorizontalDivider()

                // Sheet selector when multi-sheet workbook
                if (sheets.size > 1) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        sheets.forEachIndexed { idx, sheet ->
                            FilterChip(
                                selected = idx == safeSheetIdx,
                                onClick = { selectedSheetIdx = idx },
                                label = {
                                    Text("${sheet.sheetName} (${sheet.rows.size})")
                                }
                            )
                        }
                    }
                    HorizontalDivider()
                }

                // Body: Table preview or Raw text preview
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
                        .padding(12.dp)
                ) {
                    if (activeSheet != null) {
                        val previewRows = activeSheet.rows.take(80)
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.TableChart,
                                        contentDescription = null,
                                        tint = kalpeColors.slate,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Vista Previa — ${activeSheet.sheetName}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = kalpeColors.navy
                                    )
                                }
                                StatusPill(
                                    label = if (activeSheet.rows.size > previewRows.size) {
                                        "${previewRows.size} de ${activeSheet.rows.size} filas"
                                    } else {
                                        "${activeSheet.rows.size} filas"
                                    },
                                    containerColor = kalpeColors.slateContainer,
                                    contentColor = kalpeColors.slate
                                )
                            }
                            Spacer(Modifier.height(8.dp))

                            if (activeSheet.headers.isEmpty() && activeSheet.rows.isEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Esta hoja no contiene registros.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            } else {
                                val hScroll = rememberScrollState()
                                val vScroll = rememberScrollState()
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .horizontalScroll(hScroll)
                                            .verticalScroll(vScroll)
                                    ) {
                                        val colCount = maxOf(
                                            activeSheet.headers.size,
                                            previewRows.maxOfOrNull { it.size } ?: 0
                                        ).coerceAtLeast(1)

                                        if (activeSheet.headers.isNotEmpty()) {
                                            Row(
                                                modifier = Modifier
                                                    .background(NavyContainer)
                                                    .padding(horizontal = 8.dp, vertical = 8.dp)
                                            ) {
                                                for (c in 0 until colCount) {
                                                    Text(
                                                        text = activeSheet.headers.getOrNull(c).orEmpty().ifBlank { "Col ${c + 1}" },
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = kalpeColors.navy,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier
                                                            .widthIn(min = 110.dp, max = 210.dp)
                                                            .padding(horizontal = 6.dp)
                                                    )
                                                }
                                            }
                                            HorizontalDivider()
                                        }

                                        previewRows.forEachIndexed { rIdx, row ->
                                            Row(
                                                modifier = Modifier
                                                    .background(
                                                        if (rIdx % 2 == 1) {
                                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                                                        } else {
                                                            MaterialTheme.colorScheme.surface
                                                        }
                                                    )
                                                    .padding(horizontal = 8.dp, vertical = 7.dp)
                                            ) {
                                                for (c in 0 until colCount) {
                                                    Text(
                                                        text = row.getOrNull(c).orEmpty().ifBlank { "-" },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier
                                                            .widthIn(min = 110.dp, max = 210.dp)
                                                            .padding(horizontal = 6.dp)
                                                    )
                                                }
                                            }
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Column(
                                modifier = Modifier
                                    .verticalScroll(rememberScrollState())
                                    .horizontalScroll(rememberScrollState())
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = decodedText,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                // Action Bar: mandatory confirmation to Save or Share AFTER reviewing preview
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            onShare()
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_preview_share_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Compartir")
                    }
                    Button(
                        onClick = { saveLauncher.launch(fileName) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_preview_save_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Guardar Archivo")
                    }
                }
            }
        }
    }
}
