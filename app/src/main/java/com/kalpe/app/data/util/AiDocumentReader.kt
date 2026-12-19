package com.kalpe.app.data.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.kalpe.app.data.model.AttachedAiDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Reads user-selected documents (PDF, PNG/JPG images, CSV, TXT, MD, XLSX, DOCX) from a content URI
 * into an [AttachedAiDocument] ready for Firebase AI Logic (`Firebase.ai`) multimodal or text prompts.
 */
object AiDocumentReader {

    private const val MAX_BINARY_BYTES = 12 * 1024 * 1024 // 12 MB safe limit for inline multimodal blob

    suspend fun readFromUri(context: Context, uri: Uri): Result<AttachedAiDocument> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val fileName = resolveFileName(context, uri)
            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            val rawMime = resolver.getType(uri).orEmpty().lowercase(Locale.ROOT)
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalArgumentException("No se pudo leer el archivo seleccionado."))

            if (bytes.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("El archivo seleccionado está vacío."))
            }

            // 1. Native multimodal binary files supported directly by Gemini (PDF, Images)
            val isPdf = rawMime == "application/pdf" || ext == "pdf"
            val isImage = rawMime.startsWith("image/") || ext in setOf("png", "jpg", "jpeg", "webp")
            if (isPdf || isImage) {
                if (bytes.size > MAX_BINARY_BYTES) {
                    return@withContext Result.failure(
                        IllegalArgumentException("El archivo supera los 12 MB permitidos para análisis directo.")
                    )
                }
                val resolvedMime = when {
                    isPdf -> "application/pdf"
                    ext == "png" -> "image/png"
                    ext == "webp" -> "image/webp"
                    rawMime.startsWith("image/") -> rawMime
                    else -> "image/jpeg"
                }
                return@withContext Result.success(
                    AttachedAiDocument(
                        fileName = fileName,
                        mimeType = resolvedMime,
                        rawBytes = bytes,
                        extractedText = "",
                        sizeBytes = bytes.size.toLong()
                    )
                )
            }

            // 2. Office OpenXML files (.xlsx / .docx) — extract structured readable text from XML entries
            if (ext == "xlsx" || rawMime.contains("spreadsheetml")) {
                val text = extractXlsxText(bytes).take(24_000)
                return@withContext Result.success(
                    AttachedAiDocument(
                        fileName = fileName,
                        mimeType = "text/plain",
                        rawBytes = null,
                        extractedText = text.ifBlank { "(Hoja de cálculo XLSX sin celdas de texto legibles)" },
                        sizeBytes = bytes.size.toLong()
                    )
                )
            }

            if (ext == "docx" || rawMime.contains("wordprocessingml")) {
                val text = extractDocxText(bytes).take(24_000)
                return@withContext Result.success(
                    AttachedAiDocument(
                        fileName = fileName,
                        mimeType = "text/plain",
                        rawBytes = null,
                        extractedText = text.ifBlank { "(Documento DOCX sin párrafos legibles)" },
                        sizeBytes = bytes.size.toLong()
                    )
                )
            }

            // 3. Plain text / CSV / JSON / Markdown / XML
            val text = bytes.toString(Charsets.UTF_8).take(24_000)
            Result.success(
                AttachedAiDocument(
                    fileName = fileName,
                    mimeType = "text/plain",
                    rawBytes = null,
                    extractedText = text,
                    sizeBytes = bytes.size.toLong()
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "documento" } ?: "documento"
    }

    private fun extractDocxText(bytes: ByteArray): String {
        val sb = StringBuilder()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name.equals("word/document.xml", ignoreCase = true)) {
                    val xml = zis.readBytes().toString(Charsets.UTF_8)
                    val paragraphs = xml.split("</w:p>")
                    paragraphs.forEach { p ->
                        val cleaned = p.replace(Regex("<[^>]+>"), " ")
                            .replace("&amp;", "&")
                            .replace("&lt;", "<")
                            .replace("&gt;", ">")
                            .replace("&quot;", "\"")
                            .replace(Regex("\\s+"), " ")
                            .trim()
                        if (cleaned.isNotBlank()) sb.appendLine(cleaned)
                    }
                    break
                }
                entry = zis.nextEntry
            }
        }
        return sb.toString().trim()
    }

    private fun extractXlsxText(bytes: ByteArray): String {
        val sharedStrings = mutableListOf<String>()
        val sheetXmls = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name
                when {
                    name.equals("xl/sharedStrings.xml", ignoreCase = true) -> {
                        val xml = zis.readBytes().toString(Charsets.UTF_8)
                        Regex("<si[^>]*>(.*?)</si>", RegexOption.DOT_MATCHES_ALL).findAll(xml).forEach { m ->
                            val clean = m.groupValues[1]
                                .replace(Regex("<[^>]+>"), "")
                                .replace("&amp;", "&")
                                .replace("&lt;", "<")
                                .replace("&gt;", ">")
                                .trim()
                            sharedStrings.add(clean)
                        }
                    }
                    name.startsWith("xl/worksheets/sheet", ignoreCase = true) && name.endsWith(".xml", ignoreCase = true) -> {
                        sheetXmls[name.substringAfterLast('/')] = zis.readBytes().toString(Charsets.UTF_8)
                    }
                }
                entry = zis.nextEntry
            }
        }
        val out = StringBuilder()
        val rowRegex = Regex("<row[^>]*>(.*?)</row>", RegexOption.DOT_MATCHES_ALL)
        val cellRegex = Regex("<c([^>]*)>(.*?)</c>", RegexOption.DOT_MATCHES_ALL)
        val valRegex = Regex("<v>(.*?)</v>", RegexOption.DOT_MATCHES_ALL)
        val inlineRegex = Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL)

        sheetXmls.entries.sortedBy { it.key }.forEach { (sheetName, xml) ->
            out.appendLine("=== Hoja: $sheetName ===")
            var rowCount = 0
            rowRegex.findAll(xml).forEach { rowMatch ->
                if (rowCount >= 120) return@forEach
                val cells = mutableListOf<String>()
                cellRegex.findAll(rowMatch.groupValues[1]).forEach { cellMatch ->
                    val attrs = cellMatch.groupValues[1]
                    val body = cellMatch.groupValues[2]
                    val value = when {
                        attrs.contains("t=\"s\"") -> {
                            val idx = valRegex.find(body)?.groupValues?.get(1)?.trim()?.toIntOrNull()
                            if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                        }
                        attrs.contains("t=\"inlineStr\"") -> {
                            inlineRegex.findAll(body).joinToString("") { it.groupValues[1] }
                        }
                        else -> valRegex.find(body)?.groupValues?.get(1)?.trim().orEmpty()
                    }
                    if (value.isNotBlank()) cells.add(value)
                }
                if (cells.isNotEmpty()) {
                    out.appendLine(cells.joinToString(" | "))
                    rowCount++
                }
            }
        }
        return out.toString().trim()
    }
}
