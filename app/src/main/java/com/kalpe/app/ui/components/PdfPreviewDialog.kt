package com.kalpe.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kalpe.app.data.model.PdfTextOverrides
import com.kalpe.app.data.pdf.ErpPdfGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Real Visual PDF Preview Dialog powered by Android's native [PdfRenderer].
 * Lets the user inspect every page of the generated PDF (zoomable), edit texts/orthography
 * live, print via [PrintManager], save to device storage, or share via Android's share sheet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PdfPreviewDialog(
    documentTitle: String,
    fileName: String,
    shareSubject: String = documentTitle,
    initialOverrides: PdfTextOverrides? = null,
    pdfBytes: ByteArray? = null,
    buildPdf: ((PdfTextOverrides?) -> ByteArray)? = null,
    initialShowPrices: Boolean? = null,
    buildPdfWithPricing: ((PdfTextOverrides?, Boolean) -> ByteArray)? = null,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var currentOverrides by remember(documentTitle, fileName, initialOverrides) { mutableStateOf(initialOverrides) }
    var showPrices by remember(documentTitle, fileName, initialShowPrices) { mutableStateOf(initialShowPrices ?: false) }
    var showTextEditor by remember { mutableStateOf(false) }

    val effectiveBuild: ((PdfTextOverrides?) -> ByteArray)? = remember(buildPdf, buildPdfWithPricing, showPrices) {
        when {
            buildPdfWithPricing != null -> { ov -> buildPdfWithPricing(ov, showPrices) }
            buildPdf != null -> buildPdf
            else -> null
        }
    }

    var activeBytes by remember(documentTitle, fileName, pdfBytes, effectiveBuild, currentOverrides) {
        mutableStateOf(
            when {
                effectiveBuild != null -> runCatching { effectiveBuild(currentOverrides) }.getOrNull()
                else -> pdfBytes
            }
        )
    }

    var renderedPages by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var isRendering by remember { mutableStateOf(true) }
    var renderError by remember { mutableStateOf<String?>(null) }
    var currentPageIndex by remember { mutableIntStateOf(0) }
    var zoomedIn by remember { mutableStateOf(false) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val bytes = activeBytes
        if (uri != null && bytes != null) {
            ErpPdfGenerator.writeBytesToUri(context, uri, bytes)
                .onSuccess { onNotify("PDF '$fileName' guardado correctamente.") }
                .onFailure { onNotify(it.localizedMessage ?: "No se pudo guardar el PDF.") }
        }
    }

    // Re-render pages whenever activeBytes changes
    LaunchedEffect(activeBytes) {
        val bytes = activeBytes
        if (bytes == null || bytes.isEmpty()) {
            isRendering = false
            renderError = "No se pudo generar el documento PDF."
            return@LaunchedEffect
        }
        isRendering = true
        renderError = null
        val oldBitmaps = renderedPages
        val result = withContext(Dispatchers.IO) {
            renderPdfPagesToBitmaps(context, bytes)
        }
        result.onSuccess { bitmaps ->
            renderedPages = bitmaps
            currentPageIndex = currentPageIndex.coerceIn(0, (bitmaps.size - 1).coerceAtLeast(0))
            oldBitmaps.forEach { if (!it.isRecycled) it.recycle() }
        }.onFailure { err ->
            renderError = err.localizedMessage ?: "Error renderizando vista previa PDF."
        }
        isRendering = false
    }

    DisposableEffect(Unit) {
        onDispose {
            renderedPages.forEach { if (!it.isRecycled) it.recycle() }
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
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 10.dp, vertical = 12.dp)
                .testTag("pdf_preview_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Vista Previa PDF",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = documentTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { zoomedIn = !zoomedIn },
                            modifier = Modifier.testTag("pdf_preview_zoom_button")
                        ) {
                            Icon(
                                imageVector = if (zoomedIn) Icons.Rounded.ZoomOut else Icons.Rounded.ZoomIn,
                                contentDescription = if (zoomedIn) "Alejar vista previa" else "Acercar vista previa"
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("pdf_preview_close_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cerrar vista previa")
                        }
                    }
                }
                HorizontalDivider()

                // Price visibility toggle (when supported by note/receipt generator)
                if (buildPdfWithPricing != null && initialShowPrices != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Incluir precios y totales en la nota",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (showPrices) "Visible: montos USD y Bs. en tabla" else "Oculto por defecto (solo descripción y cantidades)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = showPrices,
                            onCheckedChange = { checked ->
                                showPrices = checked
                                activeBytes = runCatching { buildPdfWithPricing(currentOverrides, checked) }.getOrNull()
                            },
                            modifier = Modifier.testTag("pdf_preview_show_prices_switch")
                        )
                    }
                    HorizontalDivider()
                }

                // Page Navigator Bar (if multi-page)
                if (renderedPages.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { if (currentPageIndex > 0) currentPageIndex-- },
                            enabled = currentPageIndex > 0
                        ) {
                            Icon(Icons.Rounded.ChevronLeft, contentDescription = "Página anterior")
                        }
                        Text(
                            text = "Página ${currentPageIndex + 1} de ${renderedPages.size}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(
                            onClick = { if (currentPageIndex < renderedPages.lastIndex) currentPageIndex++ },
                            enabled = currentPageIndex < renderedPages.lastIndex
                        ) {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "Página siguiente")
                        }
                    }
                }

                // Visual Paper Sheet Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isRendering -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Text(
                                    "Renderizando documento...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        renderError != null -> {
                            Text(
                                text = renderError ?: "Error cargando vista previa.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        renderedPages.isNotEmpty() -> {
                            val bmp = renderedPages[currentPageIndex.coerceIn(0, renderedPages.lastIndex)]
                            val aspect = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()).coerceIn(0.5f, 2.0f)
                            val vScroll = rememberScrollState()
                            val hScroll = rememberScrollState()
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(vScroll)
                                    .then(if (zoomedIn) Modifier.horizontalScroll(hScroll) else Modifier),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = Color.White,
                                    shadowElevation = 6.dp,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = if (zoomedIn) {
                                        Modifier
                                            .width(720.dp)
                                            .aspectRatio(aspect)
                                            .clickable { zoomedIn = false }
                                    } else {
                                        Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(aspect)
                                            .clickable { zoomedIn = true }
                                    }
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Vista previa página ${currentPageIndex + 1} de $documentTitle",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                // Action Bar: Edit Texts, Print, Save, Share
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (effectiveBuild != null && currentOverrides != null) {
                        OutlinedButton(
                            onClick = { showTextEditor = true },
                            modifier = Modifier.testTag("pdf_preview_edit_text_button")
                        ) {
                            Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Editar Textos")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val bytes = activeBytes
                            if (bytes != null) {
                                printPdfBytes(context, documentTitle, fileName, bytes)
                                    .onFailure { onNotify(it.localizedMessage ?: "No se pudo abrir la cola de impresión.") }
                            }
                        },
                        enabled = activeBytes != null,
                        modifier = Modifier.testTag("pdf_preview_print_button")
                    ) {
                        Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Imprimir")
                    }
                    FilledTonalButton(
                        onClick = { savePdfLauncher.launch(fileName) },
                        enabled = activeBytes != null,
                        modifier = Modifier.testTag("pdf_preview_save_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Guardar")
                    }
                    Button(
                        onClick = {
                            val bytes = activeBytes
                            if (bytes != null) {
                                runCatching {
                                    ErpPdfGenerator.sharePdf(context, fileName, bytes, shareSubject)
                                }.onFailure {
                                    onNotify(it.localizedMessage ?: "No se pudo compartir el PDF.")
                                }
                            }
                        },
                        enabled = activeBytes != null,
                        modifier = Modifier.testTag("pdf_preview_share_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Compartir")
                    }
                }
            }
        }
    }

    if (showTextEditor && currentOverrides != null && effectiveBuild != null) {
        PdfTextEditorDialog(
            dialogHeading = "Editar Textos — $documentTitle",
            initialOverrides = currentOverrides!!,
            onDismiss = { showTextEditor = false },
            onConfirmSave = { updated ->
                currentOverrides = updated
                activeBytes = runCatching { effectiveBuild(updated) }.getOrNull()
                showTextEditor = false
                onNotify("Vista previa actualizada con tus cambios.")
            },
            onConfirmShare = { updated ->
                currentOverrides = updated
                val rebuilt = runCatching { effectiveBuild(updated) }.getOrNull()
                activeBytes = rebuilt
                showTextEditor = false
                if (rebuilt != null) {
                    runCatching { ErpPdfGenerator.sharePdf(context, fileName, rebuilt, shareSubject) }
                        .onFailure { onNotify(it.localizedMessage ?: "No se pudo compartir.") }
                }
            }
        )
    }
}

private fun renderPdfPagesToBitmaps(context: Context, pdfBytes: ByteArray): Result<List<Bitmap>> = runCatching {
    val tmpDir = File(context.cacheDir, "pdf_preview").apply { mkdirs() }
    val tmpFile = File(tmpDir, "preview_${System.currentTimeMillis()}.pdf")
    tmpFile.writeBytes(pdfBytes)

    val bitmaps = mutableListOf<Bitmap>()
    try {
        ParcelFileDescriptor.open(tmpFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val count = renderer.pageCount.coerceAtMost(12)
                for (i in 0 until count) {
                    renderer.openPage(i).use { page ->
                        val scale = 2.0f
                        val w = (page.width * scale).toInt().coerceIn(320, 1800)
                        val h = (page.height * scale).toInt().coerceIn(320, 1800)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bmp)
                        canvas.drawColor(AndroidColor.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmaps += bmp
                    }
                }
            }
        }
    } finally {
        runCatching { tmpFile.delete() }
    }
    bitmaps
}

private fun printPdfBytes(
    context: Context,
    jobName: String,
    fileName: String,
    pdfBytes: ByteArray
): Result<Unit> = runCatching {
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        ?: throw IllegalStateException("Servicio de impresión no disponible en este dispositivo.")
    val adapter = object : PrintDocumentAdapter() {
        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback?,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback?.onLayoutCancelled()
                return
            }
            val info = PrintDocumentInfo.Builder(fileName)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                .build()
            callback?.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor?,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback?.onWriteCancelled()
                return
            }
            try {
                FileOutputStream(destination?.fileDescriptor).use { out ->
                    out.write(pdfBytes)
                    out.flush()
                }
                callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback?.onWriteFailed(e.localizedMessage ?: "Error de escritura en impresora")
            }
        }
    }
    printManager.print(jobName, adapter, null)
}
