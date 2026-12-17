package com.example.data.importer

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit

data class DriveDownloadResult(
    val fileName: String,
    val bytes: ByteArray
)

/**
 * Connects NexusERP directly with Google Drive & Google Sheets:
 * - Stores the user's configured Profit Plus Drive folder URL
 * - Opens the folder in the Google Drive app / browser
 * - Converts shared Google Drive file links & Google Sheets links to direct download URLs
 *   and streams bytes straight into SpreadsheetParser.
 */
object GoogleDriveSyncHelper {

    const val DEFAULT_DRIVE_FOLDER_URL =
        "https://drive.google.com/drive/folders/1IggvG8wHWvT6KfggBxMsinUafYvmh-SM?usp=sharing"

    private const val PREFS_NAME = "nexuserp_drive_prefs"
    private const val KEY_FOLDER_URL = "profit_drive_folder_url"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    fun getSavedFolderUrl(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_FOLDER_URL, DEFAULT_DRIVE_FOLDER_URL)
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_DRIVE_FOLDER_URL
    }

    fun saveFolderUrl(context: Context, url: String) {
        val clean = url.trim().ifBlank { DEFAULT_DRIVE_FOLDER_URL }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FOLDER_URL, clean)
            .apply()
    }

    fun openDriveFolder(context: Context, url: String = getSavedFolderUrl(context)) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    /**
     * Resolves a shared Google Drive file link, Google Sheets link, or direct HTTPS CSV/XLSX link
     * into a downloadable URL + inferred file name, and fetches the bytes on Dispatchers.IO.
     */
    suspend fun downloadSpreadsheetFromLink(rawUrl: String): Result<DriveDownloadResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = rawUrl.trim()
                if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
                    throw IllegalArgumentException("Pega un enlace válido de Google Drive o Google Sheets (https://...).")
                }
                if (trimmed.contains("/drive/folders/")) {
                    throw IllegalArgumentException(
                        "Ese enlace es una carpeta de Drive. Usa 'Elegir desde Google Drive' o pega el enlace directo de un archivo Excel/Sheets."
                    )
                }

                val (downloadUrl, fallbackExt) = resolveDownloadUrl(trimmed)
                val request = Request.Builder()
                    .url(downloadUrl)
                    .header("User-Agent", "NexusERP-Android/1.0")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException(
                            "Google Drive devolvió HTTP ${response.code}. Verifica que el archivo tenga acceso 'Cualquier persona con el enlace'."
                        )
                    }
                    val contentType = response.header("Content-Type").orEmpty().lowercase()
                    val bodyBytes = response.body?.bytes()
                        ?: throw IllegalStateException("El archivo descargado está vacío.")
                    if (bodyBytes.isEmpty()) {
                        throw IllegalStateException("El archivo descargado no contiene datos.")
                    }

                    // Detect HTML sign-in/error page from private Drive links
                    val prefix = String(bodyBytes.take(256).toByteArray()).trimStart().lowercase()
                    if (contentType.contains("text/html") || prefix.startsWith("<!doctype html") || prefix.startsWith("<html")) {
                        throw IllegalStateException(
                            "El enlace de Drive requiere permisos públicos ('Cualquier persona con el enlace') o usa el botón 'Elegir desde Google Drive' para abrirlo con tu cuenta."
                        )
                    }

                    val headerFileName = extractFilename(response.header("Content-Disposition"))
                    val fileName = when {
                        !headerFileName.isNullOrBlank() -> headerFileName
                        contentType.contains("spreadsheetml") || fallbackExt == "xlsx" -> "drive_import.xlsx"
                        else -> "drive_import.csv"
                    }
                    DriveDownloadResult(fileName = fileName, bytes = bodyBytes)
                }
            }
        }

    fun bytesToInputStream(bytes: ByteArray): InputStream = ByteArrayInputStream(bytes)

    private fun resolveDownloadUrl(url: String): Pair<String, String> {
        // 1. Google Sheets: https://docs.google.com/spreadsheets/d/{ID}/edit...
        val sheetsMatch = Regex("/spreadsheets/d/([a-zA-Z0-9_-]+)").find(url)
        if (sheetsMatch != null) {
            val id = sheetsMatch.groupValues[1]
            val gidMatch = Regex("[#&?]gid=(\\d+)").find(url)
            val gidParam = gidMatch?.let { "&gid=${it.groupValues[1]}" } ?: ""
            return "https://docs.google.com/spreadsheets/d/$id/export?format=csv$gidParam" to "csv"
        }

        // 2. Google Drive file: https://drive.google.com/file/d/{ID}/view...
        val fileMatch = Regex("/file/d/([a-zA-Z0-9_-]+)").find(url)
        if (fileMatch != null) {
            val id = fileMatch.groupValues[1]
            return "https://drive.google.com/uc?export=download&id=$id" to "xlsx"
        }

        // 3. Google Drive open?id={ID} or uc?id={ID}
        val idParamMatch = Regex("[?&]id=([a-zA-Z0-9_-]+)").find(url)
        if (idParamMatch != null && url.contains("drive.google.com")) {
            val id = idParamMatch.groupValues[1]
            return "https://drive.google.com/uc?export=download&id=$id" to "xlsx"
        }

        // 4. Direct HTTPS file URL
        val ext = if (url.lowercase().contains(".xlsx")) "xlsx" else "csv"
        return url to ext
    }

    private fun extractFilename(contentDisposition: String?): String? {
        if (contentDisposition.isNullOrBlank()) return null
        val match = Regex("filename\\*?=(?:UTF-8''|\"?)([^\";\\r\\n]+)\"?").find(contentDisposition)
        return match?.groupValues?.getOrNull(1)?.trim()
    }
}
