package com.kalpe.app.data.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * Manages binary media uploads to Firebase Storage with mandatory client-side compression
 * (max 1600 px on longest edge, target <= 600 KB) so Firestore documents stay lean and fast.
 */
class MediaStorageRepository(
    private val context: Context,
    private val storageProvider: () -> FirebaseStorage = { Firebase.storage }
) {
    private val storage: FirebaseStorage get() = storageProvider()

    data class UploadedMedia(
        val downloadUrl: String,
        val storagePath: String,
        val contentType: String,
        val sizeBytes: Int
    )

    companion object {
        private const val TAG = "MediaStorageRepository"
        const val MAX_EDGE_PX = 1600
        const val TARGET_MAX_BYTES = 600 * 1024 // 600 KB
        const val MAX_WORKSPACE_BYTES = 5 * 1024 * 1024
        const val MAX_MARKET_BYTES = 3 * 1024 * 1024
    }

    private fun requireSignedInUid(): String =
        Firebase.auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión para subir archivos multimedia.")

    private fun sanitizeSegment(raw: String): String =
        raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(80).ifBlank { "item" }

    /**
     * Uploads a compressed company logo for a shared or personal workspace.
     */
    suspend fun uploadCompanyLogo(
        workspaceId: String?,
        companyId: String,
        imageUri: Uri
    ): Result<UploadedMedia> = withContext(Dispatchers.IO) {
        val uid = runCatching { requireSignedInUid() }.getOrElse { return@withContext Result.failure(it) }
        val basePath = if (!workspaceId.isNullOrBlank()) {
            "workspaces/${sanitizeSegment(workspaceId)}/logos/${sanitizeSegment(companyId)}.webp"
        } else {
            "users/${sanitizeSegment(uid)}/logos/${sanitizeSegment(companyId)}.webp"
        }
        compressAndUploadUri(
            uri = imageUri,
            storagePath = basePath,
            maxEdgePx = 512,
            maxBytes = TARGET_MAX_BYTES
        )
    }

    /**
     * Uploads a compressed photo for a Kálpe Market listing or vendor profile.
     */
    suspend fun uploadMarketListingPhoto(
        vendorId: String,
        listingId: String,
        imageUri: Uri
    ): Result<UploadedMedia> = withContext(Dispatchers.IO) {
        runCatching { requireSignedInUid() }.getOrElse { return@withContext Result.failure(it) }
        val storagePath = "market/${sanitizeSegment(vendorId)}/listings/${sanitizeSegment(listingId)}_${System.currentTimeMillis()}.webp"
        compressAndUploadUri(
            uri = imageUri,
            storagePath = storagePath,
            maxEdgePx = MAX_EDGE_PX,
            maxBytes = minOf(TARGET_MAX_BYTES, MAX_MARKET_BYTES)
        )
    }

    /**
     * Uploads compressed operational photo evidence (Delivery Notes, Special Services,
     * Transport trips, Maintenance visits).
     */
    suspend fun uploadOperationalEvidence(
        workspaceId: String?,
        moduleFolder: String,
        recordId: String,
        imageUri: Uri
    ): Result<UploadedMedia> = withContext(Dispatchers.IO) {
        val uid = runCatching { requireSignedInUid() }.getOrElse { return@withContext Result.failure(it) }
        val safeModule = sanitizeSegment(moduleFolder)
        val safeRecord = sanitizeSegment(recordId)
        val basePrefix = if (!workspaceId.isNullOrBlank()) {
            "workspaces/${sanitizeSegment(workspaceId)}"
        } else {
            "users/${sanitizeSegment(uid)}"
        }
        val storagePath = "$basePrefix/evidence/$safeModule/${safeRecord}_${System.currentTimeMillis()}.webp"
        compressAndUploadUri(
            uri = imageUri,
            storagePath = storagePath,
            maxEdgePx = MAX_EDGE_PX,
            maxBytes = minOf(TARGET_MAX_BYTES, MAX_WORKSPACE_BYTES)
        )
    }

    /**
     * Uploads a captured signature bitmap (Delivery Note, EPP, Maintenance) after bounding size.
     */
    suspend fun uploadSignatureBitmap(
        workspaceId: String?,
        moduleFolder: String,
        recordId: String,
        bitmap: Bitmap
    ): Result<UploadedMedia> = withContext(Dispatchers.IO) {
        val uid = runCatching { requireSignedInUid() }.getOrElse { return@withContext Result.failure(it) }
        val safeModule = sanitizeSegment(moduleFolder)
        val safeRecord = sanitizeSegment(recordId)
        val basePrefix = if (!workspaceId.isNullOrBlank()) {
            "workspaces/${sanitizeSegment(workspaceId)}"
        } else {
            "users/${sanitizeSegment(uid)}"
        }
        val storagePath = "$basePrefix/signatures/$safeModule/${safeRecord}_${System.currentTimeMillis()}.webp"
        compressAndUploadBitmap(
            bitmap = bitmap,
            storagePath = storagePath,
            maxEdgePx = 1024,
            maxBytes = 250 * 1024
        )
    }

    /**
     * Uploads a technical/compliance PDF document (MSDS safety sheet or COA lab certificate)
     * up to 5 MB inside the workspace Storage bucket.
     */
    suspend fun uploadPdfDocument(
        workspaceId: String?,
        moduleFolder: String,
        recordId: String,
        pdfUri: Uri
    ): Result<UploadedMedia> = withContext(Dispatchers.IO) {
        val uid = runCatching { requireSignedInUid() }.getOrElse { return@withContext Result.failure(it) }
        runCatching {
            val bytes = context.contentResolver.openInputStream(pdfUri)?.use { it.readBytes() }
                ?: throw IllegalArgumentException("No se pudo leer el archivo PDF seleccionado.")
            require(bytes.isNotEmpty()) { "El archivo PDF está vacío." }
            require(bytes.size <= MAX_WORKSPACE_BYTES) { "El PDF supera el límite de 5 MB permitido." }
            val safeModule = sanitizeSegment(moduleFolder)
            val safeRecord = sanitizeSegment(recordId)
            val basePrefix = if (!workspaceId.isNullOrBlank()) {
                "workspaces/${sanitizeSegment(workspaceId)}"
            } else {
                "users/${sanitizeSegment(uid)}"
            }
            val storagePath = "$basePrefix/docs/$safeModule/${safeRecord}_${System.currentTimeMillis()}.pdf"
            val ref = storage.reference.child(storagePath)
            val metadata = StorageMetadata.Builder()
                .setContentType("application/pdf")
                .setCacheControl("public, max-age=604800")
                .build()
            ref.putBytes(bytes, metadata).await()
            val url = ref.downloadUrl.await().toString()
            UploadedMedia(
                downloadUrl = url,
                storagePath = storagePath,
                contentType = "application/pdf",
                sizeBytes = bytes.size
            )
        }.onFailure { err ->
            Log.e(TAG, "PDF upload failed: ${err.message}", err)
        }
    }

    /**
     * Deletes a previously uploaded media object given its Firebase Storage download URL.
     */
    suspend fun deleteByDownloadUrl(downloadUrl: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (downloadUrl.isBlank()) return@withContext Result.success(Unit)
        runCatching {
            requireSignedInUid()
            storage.getReferenceFromUrl(downloadUrl).delete().await()
            Unit
        }.onFailure { err ->
            Log.w(TAG, "Unable to delete media from Storage: ${err.message}")
        }
    }

    private suspend fun compressAndUploadUri(
        uri: Uri,
        storagePath: String,
        maxEdgePx: Int,
        maxBytes: Int
    ): Result<UploadedMedia> {
        return runCatching {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalArgumentException("No se pudo abrir la imagen seleccionada.")
            val decoded = decodeBoundedBitmap(rawBytes, maxEdgePx)
                ?: throw IllegalArgumentException("El archivo seleccionado no es una imagen válida.")
            val oriented = applyExifOrientation(rawBytes, decoded)
            uploadCompressedBitmapInternal(oriented, storagePath, maxEdgePx, maxBytes)
        }.onFailure { err ->
            Log.e(TAG, "Storage upload failed for $storagePath: ${err.message}", err)
        }
    }

    private suspend fun compressAndUploadBitmap(
        bitmap: Bitmap,
        storagePath: String,
        maxEdgePx: Int,
        maxBytes: Int
    ): Result<UploadedMedia> {
        return runCatching {
            uploadCompressedBitmapInternal(bitmap, storagePath, maxEdgePx, maxBytes)
        }.onFailure { err ->
            Log.e(TAG, "Storage bitmap upload failed for $storagePath: ${err.message}", err)
        }
    }

    private suspend fun uploadCompressedBitmapInternal(
        source: Bitmap,
        storagePath: String,
        maxEdgePx: Int,
        maxBytes: Int
    ): UploadedMedia {
        val resized = resizeIfNeeded(source, maxEdgePx)
        val (compressedBytes, contentType) = compressUnderTargetBytes(resized, maxBytes)

        val ref = storage.reference.child(storagePath)
        val metadata = StorageMetadata.Builder()
            .setContentType(contentType)
            .setCacheControl("public, max-age=604800")
            .build()
        ref.putBytes(compressedBytes, metadata).await()
        val downloadUrl = ref.downloadUrl.await().toString()
        return UploadedMedia(
            downloadUrl = downloadUrl,
            storagePath = storagePath,
            contentType = contentType,
            sizeBytes = compressedBytes.size
        )
    }

    internal fun decodeBoundedBitmap(rawBytes: ByteArray, maxEdgePx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxEdgePx * 2 || bounds.outHeight / sample > maxEdgePx * 2) {
            sample *= 2
        }
        return BitmapFactory.decodeByteArray(
            rawBytes,
            0,
            rawBytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample }
        )
    }

    internal fun resizeIfNeeded(bitmap: Bitmap, maxEdgePx: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxEdgePx || longest <= 0) return bitmap
        val scale = maxEdgePx.toFloat() / longest.toFloat()
        val targetW = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    internal fun compressUnderTargetBytes(bitmap: Bitmap, maxBytes: Int): Pair<ByteArray, String> {
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        val contentType = "image/webp"
        var quality = 84
        val baos = ByteArrayOutputStream()
        while (quality >= 36) {
            baos.reset()
            bitmap.compress(format, quality, baos)
            if (baos.size() <= maxBytes) {
                return baos.toByteArray() to contentType
            }
            quality -= 12
        }
        // Final fallback: JPEG at conservative quality if WebP still exceeds target
        baos.reset()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 60, baos)
        return baos.toByteArray() to "image/jpeg"
    }

    private fun applyExifOrientation(bytes: ByteArray, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }
}
