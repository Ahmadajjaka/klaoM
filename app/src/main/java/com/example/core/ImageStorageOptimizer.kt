package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

data class CompressedImageResult(
    val file: File,
    val filePath: String,
    val width: Int,
    val height: Int,
    val originalEstimatedBytes: Long,
    val compressedBytes: Long,
    val savedPercent: Int,
) {
    val savedBytes: Long
        get() = (originalEstimatedBytes - compressedBytes).coerceAtLeast(0L)
}

object ImageStorageOptimizer {

    const val WEBP_MEDIA_DIR = "webp_media"

    fun computeSavedPercent(originalBytes: Long, compressedBytes: Long): Int {
        if (originalBytes <= 0L) return 0
        val ratio = ((originalBytes - compressedBytes).toDouble() / originalBytes.toDouble()) * 100.0
        return ratio.toInt().coerceIn(0, 99)
    }

    fun formatBytesSummary(bytes: Long, isArabic: Boolean = true): String {
        return when {
            bytes >= 1024L * 1024L -> {
                val mb = bytes.toDouble() / (1024.0 * 1024.0)
                if (isArabic) "%.2f MB".format(mb) else "%.2f MB".format(mb)
            }
            bytes >= 1024L -> {
                val kb = bytes.toDouble() / 1024.0
                if (isArabic) "%.0f KB".format(kb) else "%.0f KB".format(kb)
            }
            else -> "$bytes B"
        }
    }

    fun scaleDownBitmap(source: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(source.width, source.height)
        if (maxSide <= maxDim) return source
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        return Bitmap.createScaledBitmap(
            source,
            (source.width * ratio).toInt().coerceAtLeast(1),
            (source.height * ratio).toInt().coerceAtLeast(1),
            true,
        )
    }

    @Suppress("DEPRECATION")
    private fun webpLossyFormat(): Bitmap.CompressFormat =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }

    suspend fun compressToWebpFile(
        context: Context,
        bitmap: Bitmap,
        subFolder: String,
        filePrefix: String,
        maxDim: Int = 1280,
        quality: Int = 74,
        rawSourceBytesHint: Long? = null,
    ): CompressedImageResult = withContext(Dispatchers.IO) {
        val scaled = scaleDownBitmap(bitmap, maxDim)
        val dir = File(context.filesDir, "$WEBP_MEDIA_DIR/$subFolder").apply { mkdirs() }
        val outFile = File(dir, "${filePrefix}_${System.currentTimeMillis()}.webp")

        val encodedBytes = ByteArrayOutputStream().use { baos ->
            scaled.compress(webpLossyFormat(), quality.coerceIn(30, 95), baos)
            baos.toByteArray()
        }
        FileOutputStream(outFile).use { fos ->
            fos.write(encodedBytes)
        }

        // Estimate uncompressed/standard JPEG reference size if raw file size was not given
        val baselineBytes = rawSourceBytesHint?.takeIf { it > 0L } ?: run {
            val jpegBaseline = ByteArrayOutputStream().use { baos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, baos)
                baos.size().toLong()
            }
            maxOf(jpegBaseline, encodedBytes.size.toLong())
        }

        val compressedSize = outFile.length().coerceAtLeast(encodedBytes.size.toLong())
        CompressedImageResult(
            file = outFile,
            filePath = outFile.absolutePath,
            width = scaled.width,
            height = scaled.height,
            originalEstimatedBytes = baselineBytes,
            compressedBytes = compressedSize,
            savedPercent = computeSavedPercent(baselineBytes, compressedSize),
        )
    }

    suspend fun compressUriToWebpFile(
        context: Context,
        uri: Uri,
        subFolder: String,
        filePrefix: String,
        maxDim: Int = 1280,
        quality: Int = 74,
    ): CompressedImageResult? = withContext(Dispatchers.IO) {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDim * 2 || bounds.outHeight / sampleSize > maxDim * 2) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts) ?: return@withContext null
        compressToWebpFile(
            context = context,
            bitmap = decoded,
            subFolder = subFolder,
            filePrefix = filePrefix,
            maxDim = maxDim,
            quality = quality,
            rawSourceBytesHint = rawBytes.size.toLong(),
        )
    }

    fun encodeForVisionPayload(
        bitmap: Bitmap,
        maxDim: Int = 1400,
        quality: Int = 80,
    ): String {
        val scaled = scaleDownBitmap(bitmap, maxDim)
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(50, 95), baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    fun calculateAppMediaFootprintBytes(context: Context): Long {
        val webpDir = File(context.filesDir, WEBP_MEDIA_DIR)
        val cacheBytes = context.cacheDir.walkTopDown().filter { it.isFile && (it.name.endsWith(".jpg") || it.name.endsWith(".png") || it.name.endsWith(".webp") || it.name.endsWith(".pdf")) }.sumOf { it.length() }
        val mediaBytes = if (webpDir.exists()) webpDir.walkTopDown().filter { it.isFile }.sumOf { it.length() } else 0L
        return mediaBytes + cacheBytes
    }

    fun clearTempImageCaches(context: Context): Long {
        var freed = 0L
        context.cacheDir.listFiles()?.forEach { f ->
            if (f.isFile && (f.name.startsWith("paper_") || f.name.startsWith("ocr_scan_") || f.name.endsWith(".tmp"))) {
                freed += f.length()
                f.delete()
            }
        }
        val pdfTempDir = File(context.cacheDir, "book_pdfs")
        if (pdfTempDir.exists()) {
            pdfTempDir.walkTopDown().filter { it.isFile }.forEach { f ->
                freed += f.length()
                f.delete()
            }
        }
        return freed
    }
}
