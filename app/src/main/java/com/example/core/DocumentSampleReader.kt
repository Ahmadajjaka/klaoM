package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader
import java.util.zip.ZipInputStream

enum class SampleSourceKind {
    PDF,
    IMAGE,
    DOCX,
    TEXT,
}

data class BookPagePreview(
    val pageNumber: Int, // 1-based
    val label: String,
    val thumbnail: Bitmap?,
)

data class LoadedBookSession(
    val sourceName: String,
    val sourceKind: SampleSourceKind,
    val totalPages: Int,
    val cachedPdfPath: String? = null,
    val imageUriStrings: List<String> = emptyList(),
    val inMemoryBitmaps: List<Bitmap> = emptyList(),
    val previews: List<BookPagePreview> = emptyList(),
)

data class LoadedTemplateSample(
    val fileName: String,
    val kind: SampleSourceKind,
    val extractedText: String,
    val previewBitmaps: List<Bitmap>,
)

object DocumentSampleReader {

    fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val name = cursor.getString(idx)
                            if (!name.isNullOrBlank()) return name
                        }
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "document" } ?: "document"
    }

    fun detectKind(context: Context, uri: Uri, fileName: String): SampleSourceKind {
        val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
        val lower = fileName.lowercase()
        return when {
            mime.contains("pdf") || lower.endsWith(".pdf") -> SampleSourceKind.PDF
            mime.contains("wordprocessingml") || lower.endsWith(".docx") -> SampleSourceKind.DOCX
            mime.startsWith("image/") || lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp") -> SampleSourceKind.IMAGE
            else -> SampleSourceKind.TEXT
        }
    }

    fun loadTemplateSample(context: Context, uri: Uri): LoadedTemplateSample {
        val name = resolveDisplayName(context, uri)
        val kind = detectKind(context, uri, name)
        return when (kind) {
            SampleSourceKind.DOCX -> {
                val text = readDocxText(context, uri)
                LoadedTemplateSample(
                    fileName = name,
                    kind = kind,
                    extractedText = text,
                    previewBitmaps = emptyList(),
                )
            }
            SampleSourceKind.TEXT -> {
                val text = readPlainText(context, uri)
                LoadedTemplateSample(
                    fileName = name,
                    kind = kind,
                    extractedText = text,
                    previewBitmaps = emptyList(),
                )
            }
            SampleSourceKind.PDF -> {
                val pdfFile = copyUriToTempPdf(context, uri, "tpl_sample")
                val bitmaps = renderPdfRangeBitmaps(pdfFile, startPageOneBased = 1, maxPages = 4, targetWidth = 1400)
                LoadedTemplateSample(
                    fileName = name,
                    kind = kind,
                    extractedText = "",
                    previewBitmaps = bitmaps,
                )
            }
            SampleSourceKind.IMAGE -> {
                val bmp = decodeScaledBitmapFromUri(context, uri, maxDim = 1600)
                LoadedTemplateSample(
                    fileName = name,
                    kind = kind,
                    extractedText = "",
                    previewBitmaps = listOfNotNull(bmp),
                )
            }
        }
    }

    fun loadBookPdf(context: Context, uri: Uri): LoadedBookSession {
        val name = resolveDisplayName(context, uri)
        val pdfFile = copyUriToTempPdf(context, uri, "book_scan")
        val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
        return pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val count = renderer.pageCount
                val thumbLimit = minOf(count, 30)
                val previews = (0 until count).map { idx ->
                    val thumb = if (idx < thumbLimit) {
                        renderer.openPage(idx).use { page ->
                            renderPageToBitmap(page, targetWidth = 220)
                        }
                    } else null
                    BookPagePreview(
                        pageNumber = idx + 1,
                        label = "صفحة ${idx + 1}",
                        thumbnail = thumb,
                    )
                }
                LoadedBookSession(
                    sourceName = name,
                    sourceKind = SampleSourceKind.PDF,
                    totalPages = count,
                    cachedPdfPath = pdfFile.absolutePath,
                    previews = previews,
                )
            }
        }
    }

    fun loadBookImages(context: Context, uris: List<Uri>): LoadedBookSession {
        val previews = uris.mapIndexed { idx, uri ->
            val thumb = decodeScaledBitmapFromUri(context, uri, maxDim = 240)
            BookPagePreview(
                pageNumber = idx + 1,
                label = "صورة ${idx + 1}",
                thumbnail = thumb,
            )
        }
        return LoadedBookSession(
            sourceName = if (uris.size == 1) resolveDisplayName(context, uris.first()) else "${uris.size} صفحات صور",
            sourceKind = SampleSourceKind.IMAGE,
            totalPages = uris.size,
            imageUriStrings = uris.map { it.toString() },
            previews = previews,
        )
    }

    fun loadSingleBookBitmap(bitmap: Bitmap, label: String = "صفحة الكاميرا"): LoadedBookSession {
        val scaledThumb = scaleDownBitmap(bitmap, maxDim = 240)
        return LoadedBookSession(
            sourceName = label,
            sourceKind = SampleSourceKind.IMAGE,
            totalPages = 1,
            inMemoryBitmaps = listOf(scaleDownBitmap(bitmap, maxDim = 1600)),
            previews = listOf(BookPagePreview(1, "صفحة 1", scaledThumb)),
        )
    }

    fun loadPageBitmap(context: Context, session: LoadedBookSession, pageNumber: Int): Bitmap? {
        val idx = pageNumber - 1
        if (idx < 0 || idx >= session.totalPages) return null

        val pdfPath = session.cachedPdfPath
        if (!pdfPath.isNullOrBlank()) {
            val file = File(pdfPath)
            if (file.exists()) {
                return renderPdfPageBitmap(file, idx, targetWidth = 1450)
            }
        }
        session.imageUriStrings.getOrNull(idx)?.let { uriStr ->
            return decodeScaledBitmapFromUri(context, Uri.parse(uriStr), maxDim = 1600)
        }
        return session.inMemoryBitmaps.getOrNull(idx)
    }

    fun renderPdfPageBitmap(pdfFile: File, pageIndexZeroBased: Int, targetWidth: Int = 1450): Bitmap? {
        return runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndexZeroBased !in 0 until renderer.pageCount) return@runCatching null
                    renderer.openPage(pageIndexZeroBased).use { page ->
                        renderPageToBitmap(page, targetWidth)
                    }
                }
            }
        }.getOrNull()
    }

    private fun renderPdfRangeBitmaps(pdfFile: File, startPageOneBased: Int, maxPages: Int, targetWidth: Int): List<Bitmap> {
        return runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val startIdx = (startPageOneBased - 1).coerceAtLeast(0)
                    val endIdx = minOf(renderer.pageCount - 1, startIdx + maxPages - 1)
                    if (startIdx > endIdx) return@runCatching emptyList()
                    (startIdx..endIdx).map { idx ->
                        renderer.openPage(idx).use { page ->
                            renderPageToBitmap(page, targetWidth)
                        }
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun renderPageToBitmap(page: PdfRenderer.Page, targetWidth: Int): Bitmap {
        val safeWidth = targetWidth.coerceAtLeast(160)
        val aspect = if (page.width > 0) page.height.toFloat() / page.width.toFloat() else 1.414f
        val safeHeight = (safeWidth * aspect).toInt().coerceAtLeast(160)
        val bmp = Bitmap.createBitmap(safeWidth, safeHeight, Bitmap.Config.ARGB_8888)
        // Fill crisp white background so black text renders legibly for Vision OCR
        Canvas(bmp).drawColor(Color.WHITE)
        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        return bmp
    }

    private fun copyUriToTempPdf(context: Context, uri: Uri, prefix: String): File {
        val dir = File(context.cacheDir, "book_pdfs").apply { mkdirs() }
        val outFile = File(dir, "${prefix}_${System.currentTimeMillis()}.pdf")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("تعذر فتح ملف PDF المحدد")
        return outFile
    }

    fun decodeScaledBitmapFromUri(context: Context, uri: Uri, maxDim: Int = 1600): Bitmap? {
        val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDim * 2 || bounds.outHeight / sampleSize > maxDim * 2) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size, opts) ?: return null
        return scaleDownBitmap(decoded, maxDim)
    }

    private fun scaleDownBitmap(source: Bitmap, maxDim: Int): Bitmap {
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

    fun readPlainText(context: Context, uri: Uri): String {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("تعذر قراءة الملف النصي")
        return String(bytes, Charsets.UTF_8)
            .removePrefix("\uFEFF")
            .take(24_000)
    }

    fun readDocxText(context: Context, uri: Uri): String {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("تعذر قراءة ملف Word (.docx)")
        var documentXml: String? = null
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name.equals("word/document.xml", ignoreCase = true)) {
                    documentXml = zis.readBytes().toString(Charsets.UTF_8)
                    break
                }
                entry = zis.nextEntry
            }
        }
        val xml = documentXml ?: throw IllegalStateException("ملف DOCX لا يحتوي على نص word/document.xml صالح")
        return parseWordXmlText(xml).take(24_000)
    }

    internal fun parseWordXmlText(xml: String): String {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))
        val out = StringBuilder()
        var currentPara = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name
                    if (tag == "w:p" || tag == "p") {
                        currentPara = StringBuilder()
                    } else if (tag == "w:tab" || tag == "tab") {
                        currentPara.append("  ")
                    } else if (tag == "w:br" || tag == "br") {
                        currentPara.append("\n")
                    } else if (tag == "w:t" || tag == "t") {
                        currentPara.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name
                    if (tag == "w:p" || tag == "p") {
                        val line = currentPara.toString().trim()
                        if (line.isNotEmpty()) {
                            out.appendLine(line)
                        }
                    }
                }
            }
            event = parser.next()
        }
        return out.toString().trim()
    }
}
