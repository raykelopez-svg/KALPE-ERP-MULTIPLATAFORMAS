package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.ExifInterface
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.Company
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.util.Locale
import kotlin.math.abs

object CompanyBrandHelper {

    const val RECOMMENDED_LOGO_DIMENSION_LABEL = "512 × 512 px (relación 1:1 cuadrada)"
    private const val SQUARE_TARGET_PX = 512

    private val bitmapCache = object : LruCache<String, Bitmap>(24) {}

    private val fallbackPalette = listOf(
        AndroidColor.parseColor("#1B365D"), // Deep Corporate Navy
        AndroidColor.parseColor("#0D7A72"), // Executive Teal
        AndroidColor.parseColor("#1D4ED8"), // Royal Cobalt
        AndroidColor.parseColor("#6D28D9"), // Deep Indigo
        AndroidColor.parseColor("#B45309"), // Warm Amber Bronze
        AndroidColor.parseColor("#0F766E"), // Ocean Jade
        AndroidColor.parseColor("#9D174D"), // Burgundy Wine
        AndroidColor.parseColor("#334155")  // Slate Graphite
    )

    @DrawableRes
    fun logoResId(company: Company?): Int? {
        if (company == null) return null
        val idUpper = company.id.trim().uppercase(Locale.ROOT)
        val shortUpper = company.shortName.trim().uppercase(Locale.ROOT)
        val nameUpper = company.name.trim().uppercase(Locale.ROOT)
        val rifUpper = company.rif.trim().uppercase(Locale.ROOT)
        return when {
            idUpper == "COMP_GRUPO_MANSERCA" ||
                shortUpper.contains("GRUPO MANSERCA") ||
                nameUpper.contains("GRUPO MANSERCA") ||
                rifUpper.contains("3000") -> R.drawable.logo_grupo_manserca
            idUpper == "COMP_APT" ||
                shortUpper == "APT" ||
                shortUpper == "A.P.T." ||
                nameUpper.contains("A.P.T") ||
                nameUpper.contains("APT TECNOLOG") -> R.drawable.logo_apt
            idUpper == "COMP_CONSULVEN" ||
                shortUpper.contains("CONSULVEN") ||
                nameUpper.contains("CONSULVEN") -> R.drawable.logo_consulven
            idUpper == "COMP_MANSERCA" ||
                shortUpper.contains("MANSERCA") ||
                nameUpper.contains("MANSERCA") ||
                rifUpper.contains("312618442") -> R.drawable.logo_manserca
            else -> null
        }
    }

    fun companyInitials(company: Company?): String {
        val raw = (company?.shortName?.takeIf { it.isNotBlank() } ?: company?.name.orEmpty())
            .replace(Regex("[^A-Za-z0-9ÁÉÍÓÚÑáéíóúñ\\s]"), " ")
            .trim()
        if (raw.isBlank()) return "EM"
        val stopWords = setOf("CA", "SA", "SRL", "DE", "DEL", "LA", "EL", "Y", "LOS", "LAS", "COMPAÑIA", "COMPANIA")
        val tokens = raw.split(Regex("\\s+"))
            .map { it.trim().uppercase(Locale.ROOT) }
            .filter { it.isNotBlank() && it !in stopWords }
            .ifEmpty { raw.split(Regex("\\s+")).map { it.trim().uppercase(Locale.ROOT) }.filter { it.isNotBlank() } }

        return when {
            tokens.size >= 3 -> "${tokens[0].first()}${tokens[1].first()}${tokens[2].first()}"
            tokens.size == 2 -> "${tokens[0].first()}${tokens[1].first()}"
            else -> tokens.first().take(2).padEnd(2, tokens.first().first())
        }
    }

    fun brandColorInt(company: Company?): Int {
        if (company == null) return AndroidColor.parseColor("#1B365D")
        val idUpper = company.id.trim().uppercase(Locale.ROOT)
        val shortUpper = company.shortName.trim().uppercase(Locale.ROOT)
        val nameUpper = company.name.trim().uppercase(Locale.ROOT)
        return when {
            idUpper == "COMP_APT" || shortUpper == "APT" || shortUpper == "A.P.T." || nameUpper.contains("A.P.T") ->
                AndroidColor.parseColor("#B91C1C")
            idUpper == "COMP_CONSULVEN" || shortUpper.contains("CONSULVEN") || nameUpper.contains("CONSULVEN") ->
                AndroidColor.parseColor("#0369A1")
            idUpper == "COMP_GRUPO_MANSERCA" || shortUpper.contains("GRUPO MANSERCA") || nameUpper.contains("GRUPO MANSERCA") ->
                AndroidColor.parseColor("#1E3A8A")
            idUpper == "COMP_MANSERCA" || shortUpper.contains("MANSERCA") || nameUpper.contains("MANSERCA") ->
                AndroidColor.parseColor("#0B4F8C")
            else -> {
                val seed = "${company.id}|${company.shortName}|${company.name}".uppercase(Locale.ROOT)
                fallbackPalette[abs(seed.hashCode()) % fallbackPalette.size]
            }
        }
    }

    fun secondaryBrandColorInt(company: Company?): Int {
        if (company == null) return AndroidColor.parseColor("#0D7A72")
        val idUpper = company.id.trim().uppercase(Locale.ROOT)
        val shortUpper = company.shortName.trim().uppercase(Locale.ROOT)
        val nameUpper = company.name.trim().uppercase(Locale.ROOT)
        return when {
            idUpper == "COMP_APT" || shortUpper == "APT" || shortUpper == "A.P.T." || nameUpper.contains("A.P.T") ->
                AndroidColor.parseColor("#1E3A8A")
            idUpper == "COMP_CONSULVEN" || shortUpper.contains("CONSULVEN") || nameUpper.contains("CONSULVEN") ->
                AndroidColor.parseColor("#EA580C")
            idUpper == "COMP_GRUPO_MANSERCA" || shortUpper.contains("GRUPO MANSERCA") || nameUpper.contains("GRUPO MANSERCA") ->
                AndroidColor.parseColor("#0284C7")
            idUpper == "COMP_MANSERCA" || shortUpper.contains("MANSERCA") || nameUpper.contains("MANSERCA") ->
                AndroidColor.parseColor("#0284C7")
            else -> AndroidColor.parseColor("#0D7A72")
        }
    }

    fun brandComposeColor(company: Company?): Color = Color(brandColorInt(company))

    fun getCachedBitmap(@DrawableRes resId: Int, maxDimPx: Int, trimWhite: Boolean = true): Bitmap? {
        return bitmapCache.get("${resId}_${maxDimPx}_$trimWhite")
    }

    fun loadDrawableBitmap(
        context: Context,
        @DrawableRes resId: Int,
        maxDimPx: Int = 256,
        trimWhite: Boolean = true
    ): Bitmap? {
        val key = "${resId}_${maxDimPx}_$trimWhite"
        bitmapCache.get(key)?.let { return it }
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(context.resources, resId, bounds)
            var sample = 1
            val limitPx = (maxDimPx * 3) / 2
            while (bounds.outWidth / sample > limitPx || bounds.outHeight / sample > limitPx) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = BitmapFactory.decodeResource(context.resources, resId, decodeOpts) ?: return null
            val processed = if (trimWhite) trimWhiteMargin(raw) else raw
            bitmapCache.put(key, processed)
            processed
        }.getOrNull()
    }

    fun getCachedBase64Bitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        val key = "b64_${base64.hashCode()}_${base64.length}"
        return bitmapCache.get(key)
    }

    fun decodeBase64Bitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        val key = "b64_${base64.hashCode()}_${base64.length}"
        bitmapCache.get(key)?.let { return it }
        return runCatching {
            val bytes = android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            bitmapCache.put(key, bmp)
            bmp
        }.getOrNull()
    }

    /**
     * Normalizes any uploaded image into a centered 512x512 px (1:1 square) JPEG Base64 string
     * so company logos never stretch horizontally or vertically across UI headers or PDFs.
     */
    fun encodeUriToLogoBase64(
        context: Context,
        uri: android.net.Uri,
        maxDimPx: Int = SQUARE_TARGET_PX
    ): String? {
        return runCatching {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > maxDimPx * 2 || bounds.outHeight / sample > maxDimPx * 2) {
                sample *= 2
            }
            val decodedRaw = BitmapFactory.decodeByteArray(
                rawBytes, 0, rawBytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample }
            ) ?: return null

            val rotated = applyExifOrientation(rawBytes, decodedRaw)
            val trimmed = trimWhiteMargin(rotated)

            val targetSize = maxDimPx.coerceIn(256, 512)
            val innerMax = (targetSize - 32).coerceAtLeast(180)
            val scale = minOf(
                innerMax.toFloat() / trimmed.width.coerceAtLeast(1),
                innerMax.toFloat() / trimmed.height.coerceAtLeast(1)
            )
            val drawW = (trimmed.width * scale).toInt().coerceAtLeast(1)
            val drawH = (trimmed.height * scale).toInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(trimmed, drawW, drawH, true)

            val squareBitmap = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
            val canvas = AndroidCanvas(squareBitmap)
            canvas.drawColor(AndroidColor.WHITE)
            val left = (targetSize - drawW) / 2f
            val top = (targetSize - drawH) / 2f
            canvas.drawBitmap(scaled, left, top, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))

            val baos = java.io.ByteArrayOutputStream()
            squareBitmap.compress(Bitmap.CompressFormat.JPEG, 86, baos)
            android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.NO_WRAP)
        }.getOrNull()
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

    fun loadLogoBitmap(context: Context, company: Company?, maxDimPx: Int = 360): Bitmap? {
        if (company != null && company.customLogoBase64.isNotBlank()) {
            decodeBase64Bitmap(company.customLogoBase64)?.let { return it }
        }
        val resId = logoResId(company) ?: return null
        return loadDrawableBitmap(context, resId, maxDimPx = maxDimPx, trimWhite = true)
    }

    /**
     * Draws either the company's logo (aspect-fit centered inside a crisp 1:1 square container)
     * or a deterministic corporate monogram badge with the company's initials onto any PDF canvas.
     */
    fun drawLogoOrInitialsInSquare(
        canvas: AndroidCanvas,
        context: Context?,
        company: Company?,
        containerBox: RectF,
        maxDimPx: Int = 220
    ): RectF {
        val side = minOf(containerBox.width(), containerBox.height()).coerceAtLeast(16f)
        val square = RectF(
            containerBox.left,
            containerBox.centerY() - side / 2f,
            containerBox.left + side,
            containerBox.centerY() + side / 2f
        )
        val bmp = if (context != null && company != null) {
            loadLogoBitmap(context, company, maxDimPx = maxDimPx)
        } else null

        if (bmp != null && bmp.width > 0 && bmp.height > 0) {
            canvas.drawRoundRect(square, 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE })
            val pad = (side * 0.08f).coerceIn(2f, 5f)
            val availW = (square.width() - pad * 2f).coerceAtLeast(4f)
            val availH = (square.height() - pad * 2f).coerceAtLeast(4f)
            val scale = minOf(availW / bmp.width.toFloat(), availH / bmp.height.toFloat())
            val dw = bmp.width * scale
            val dh = bmp.height * scale
            val dst = RectF(
                square.centerX() - dw / 2f,
                square.centerY() - dh / 2f,
                square.centerX() + dw / 2f,
                square.centerY() + dh / 2f
            )
            canvas.drawBitmap(bmp, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        } else {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = brandColorInt(company) }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 1.2f
            }
            canvas.drawRoundRect(square, 5f, 5f, bgPaint)
            canvas.drawRoundRect(square, 5f, 5f, borderPaint)

            val initials = companyInitials(company)
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.WHITE
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                textSize = (side * if (initials.length >= 3) 0.34f else 0.42f).coerceIn(9f, 20f)
            }
            val fm = textPaint.fontMetrics
            val baseline = square.centerY() - (fm.ascent + fm.descent) / 2f
            canvas.drawText(initials, square.centerX(), baseline, textPaint)
        }
        return square
    }

    /** Crops excessive uniform white padding (e.g. wide canvas logos) so logos sit crisp in headers and badges. */
    private fun trimWhiteMargin(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= 4 || h <= 4) return src
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        var top = h
        var bottom = -1
        var left = w
        var right = -1

        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                val c = pixels[rowOffset + x]
                val a = (c ushr 24) and 0xFF
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                if (a > 20 && (r < 245 || g < 245 || b < 245)) {
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                    if (x < left) left = x
                    if (x > right) right = x
                }
            }
        }
        if (bottom <= top || right <= left) return src
        val pad = 4
        val cropLeft = (left - pad).coerceAtLeast(0)
        val cropTop = (top - pad).coerceAtLeast(0)
        val cropW = ((right + pad).coerceAtMost(w - 1) - cropLeft + 1).coerceAtLeast(1)
        val cropH = ((bottom + pad).coerceAtMost(h - 1) - cropTop + 1).coerceAtLeast(1)
        return Bitmap.createBitmap(src, cropLeft, cropTop, cropW, cropH)
    }
}

/**
 * Decodes and caches any drawable asynchronously on Dispatchers.IO at a bounded resolution
 * so large raster assets never block the Main thread during initial frame sync.
 */
@Composable
fun AsyncDrawableImage(
    @DrawableRes resId: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    maxDimPx: Int = 256,
    trimWhite: Boolean = false,
    contentScale: ContentScale = ContentScale.Crop
) {
    val context = LocalContext.current.applicationContext
    val bitmap by produceState(
        initialValue = CompanyBrandHelper.getCachedBitmap(resId, maxDimPx, trimWhite),
        key1 = resId,
        key2 = maxDimPx
    ) {
        value = CompanyBrandHelper.getCachedBitmap(resId, maxDimPx, trimWhite) ?: withContext(Dispatchers.IO) {
            CompanyBrandHelper.loadDrawableBitmap(context, resId, maxDimPx = maxDimPx, trimWhite = trimWhite)
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        Box(modifier = modifier)
    }
}

@Composable
fun CompanyLogoBadge(
    company: Company?,
    modifier: Modifier = Modifier,
    width: Dp = 40.dp,
    height: Dp = 40.dp
) {
    val context = LocalContext.current.applicationContext
    val customB64 = company?.customLogoBase64.orEmpty()
    val logoRes = CompanyBrandHelper.logoResId(company)
    val logoKey = "${company?.id.orEmpty()}|${customB64.hashCode()}_${customB64.length}|$logoRes"

    // Reset immediately when logoKey changes so stale company logos never linger across switches
    var bitmap by remember(logoKey) {
        mutableStateOf(
            when {
                customB64.isNotBlank() -> CompanyBrandHelper.getCachedBase64Bitmap(customB64)
                logoRes != null -> CompanyBrandHelper.getCachedBitmap(logoRes, 256, trimWhite = true)
                else -> null
            }
        )
    }

    LaunchedEffect(logoKey) {
        if (bitmap == null) {
            bitmap = when {
                customB64.isNotBlank() -> withContext(Dispatchers.IO) {
                    CompanyBrandHelper.decodeBase64Bitmap(customB64)
                }
                logoRes != null -> withContext(Dispatchers.IO) {
                    CompanyBrandHelper.loadDrawableBitmap(context, logoRes, maxDimPx = 256, trimWhite = true)
                }
                else -> null
            }
        }
    }

    val squareSize = minOf(width, height)
    val initials = CompanyBrandHelper.companyInitials(company)
    val brandBg = CompanyBrandHelper.brandComposeColor(company)

    Surface(
        color = if (bitmap != null) Color.White else brandBg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (bitmap != null) {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            } else {
                Color.White.copy(alpha = 0.35f)
            }
        ),
        modifier = modifier
            .size(squareSize)
            .aspectRatio(1f)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(if (bitmap != null) 3.dp else 2.dp)
        ) {
            val activeBmp = bitmap
            if (activeBmp != null) {
                Image(
                    bitmap = activeBmp.asImageBitmap(),
                    contentDescription = "Logo ${company?.shortName ?: "Empresa"}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(brandBg, RoundedCornerShape(6.dp))
                ) {
                    val fontSp = (squareSize.value * if (initials.length >= 3) 0.33f else 0.40f)
                        .coerceIn(9f, 20f).sp
                    Text(
                        text = initials,
                        color = Color.White,
                        fontSize = fontSp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun CompanyLogoBadge(
    companyName: String,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier,
    company: Company? = null
) {
    CompanyLogoBadge(
        company = company ?: Company(shortName = companyName, name = companyName),
        modifier = modifier,
        width = size,
        height = size
    )
}
