package com.example.core

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class PrintableDocumentPayload(
    val title: String,
    val schoolHeader: String,
    val teacherName: String,
    val footerText: String,
    val bodyText: String,
    val tableRows: List<List<String>> = emptyList(),
    val equationsText: String = "",
    val signatureImagePath: String = "",
    val includeStudentMetaBox: Boolean = false,
    val questionLanguage: String = "AR",
    val numeralStyle: String = "WESTERN",
)

class DocumentExportEngine(private val context: Context) {

    private fun exportDir(): File = File(context.cacheDir, "exports").apply { mkdirs() }

    private fun safeFileName(base: String, ext: String): String {
        val cleaned = base.replace(Regex("[^\\p{L}\\p{N}_\\- ]"), "").trim().ifBlank { "moallem_doc" }.take(40)
        val ts = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "${cleaned}_$ts.$ext"
    }

    /**
     * Generates a multi-page A4 PDF with true Arabic RTL text rendering via StaticLayout,
     * school header, student info box (for exams), tables, math formulas, page numbering, and teacher signature.
     */
    fun exportToPdf(payload: PrintableDocumentPayload): File {
        val lang = QuestionLanguage.fromCode(payload.questionLanguage)
        val numStyle = NumeralStyle.fromCode(payload.numeralStyle)
        fun fmt(text: String): String = NumeralFormatter.format(text, numStyle)

        val pageWidth = 595 // A4 @ 72dpi
        val pageHeight = 842
        val margin = 42f
        val contentWidth = (pageWidth - margin * 2).toInt()

        val pdf = PdfDocument()
        var pageNumber = 1
        var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        var page = pdf.startPage(pageInfo)
        var canvas = page.canvas
        var y = margin

        val navyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F1F3D")
            style = Paint.Style.FILL
        }
        val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C9A24B")
            strokeWidth = 2f
            style = Paint.Style.STROKE
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F1F3D")
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2B5B84")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#151C28")
            textSize = 11.5f
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5B6575")
            textSize = 9.5f
        }

        fun drawFooter(pNum: Int) {
            val lineY = pageHeight - 36f
            canvas.drawLine(margin, lineY, pageWidth - margin, lineY, goldPaint)
            val footerStr = buildString {
                if (payload.footerText.isNotBlank()) append(fmt(payload.footerText)).append("  |  ")
                if (lang.isRtl) {
                    append(fmt("صفحة $pNum — مُعلِّم PRO"))
                } else {
                    append(fmt("Page $pNum — MOALLEM PRO"))
                }
            }
            canvas.drawText(footerStr, margin, pageHeight - 20f, footerPaint)
        }

        fun newPage() {
            drawFooter(pageNumber)
            pdf.finishPage(page)
            pageNumber++
            pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            page = pdf.startPage(pageInfo)
            canvas = page.canvas
            y = margin
        }

        fun drawTextBlock(text: String, paint: TextPaint, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL) {
            val formatted = fmt(text)
            if (formatted.isBlank()) return
            val layout = StaticLayout.Builder.obtain(formatted, 0, formatted.length, paint, contentWidth)
                .setAlignment(align)
                .setLineSpacing(4f, 1.12f)
                .setIncludePad(true)
                .build()
            if (y + layout.height > pageHeight - 60f) {
                newPage()
            }
            canvas.save()
            canvas.translate(margin, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + 8f
        }

        // Top editorial header bar
        canvas.drawRect(margin, y, pageWidth - margin, y + 6f, navyPaint)
        y += 14f

        if (payload.schoolHeader.isNotBlank()) {
            drawTextBlock(payload.schoolHeader, headerPaint, Layout.Alignment.ALIGN_CENTER)
        }
        drawTextBlock(payload.title, titlePaint, Layout.Alignment.ALIGN_CENTER)
        if (payload.teacherName.isNotBlank()) {
            val teacherPrefix = when (lang) {
                QuestionLanguage.EN -> "Instructor: "
                QuestionLanguage.FR -> "Enseignant : "
                else -> "المدرس: "
            }
            drawTextBlock("$teacherPrefix${payload.teacherName}", footerPaint, Layout.Alignment.ALIGN_CENTER)
        }

        if (payload.includeStudentMetaBox) {
            val boxTop = y
            val boxBottom = y + 48f
            canvas.drawRect(margin, boxTop, pageWidth - margin, boxBottom, goldPaint)
            y += 10f
            val studentMetaLine = when (lang) {
                QuestionLanguage.EN -> "Student Name: ...............................   Class: ................   Date: ..... / ..... / 202."
                QuestionLanguage.FR -> "Nom de l'élève : ............................   Classe : ..............   Date : ..... / ..... / 202."
                else -> "اسم الطالب: ....................................   الصف والشعبة: ....................   التاريخ: ..... / ..... / 202."
            }
            drawTextBlock(
                studentMetaLine,
                bodyPaint,
                Layout.Alignment.ALIGN_NORMAL,
            )
            y = boxBottom + 12f
        } else {
            canvas.drawLine(margin, y, pageWidth - margin, y, goldPaint)
            y += 12f
        }

        // Body paragraphs
        payload.bodyText.split("\n").forEach { para ->
            if (para.isBlank()) {
                y += 6f
            } else {
                drawTextBlock(para, bodyPaint, Layout.Alignment.ALIGN_NORMAL)
            }
        }

        // Equations section
        if (payload.equationsText.isNotBlank()) {
            y += 6f
            drawTextBlock(
                if (lang.isRtl) "المعادلات والرموز العلمية:" else "Formulas & Scientific Symbols:",
                headerPaint,
            )
            drawTextBlock(payload.equationsText, bodyPaint)
        }

        // Table rendering
        if (payload.tableRows.isNotEmpty()) {
            y += 8f
            val borderPaint = Paint().apply {
                color = Color.parseColor("#B0B7C3")
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            val cols = payload.tableRows.maxOf { it.size }.coerceAtLeast(1)
            val colWidth = contentWidth.toFloat() / cols
            payload.tableRows.forEachIndexed { rIdx, row ->
                val rowHeight = 26f
                if (y + rowHeight > pageHeight - 60f) newPage()
                if (rIdx == 0) {
                    val headerBg = Paint().apply { color = Color.parseColor("#EEF2F8") }
                    canvas.drawRect(margin, y, pageWidth - margin, y + rowHeight, headerBg)
                }
                for (c in 0 until cols) {
                    val left = margin + c * colWidth
                    canvas.drawRect(left, y, left + colWidth, y + rowHeight, borderPaint)
                    val cellText = fmt(row.getOrNull(c).orEmpty()).take(28)
                    canvas.drawText(cellText, left + 6f, y + 17f, if (rIdx == 0) headerPaint else bodyPaint)
                }
                y += rowHeight
            }
            y += 12f
        }

        // Teacher Signature
        if (payload.signatureImagePath.isNotBlank()) {
            val sigFile = File(payload.signatureImagePath)
            if (sigFile.exists()) {
                val bmp = BitmapFactory.decodeFile(sigFile.absolutePath)
                if (bmp != null) {
                    if (y + 90f > pageHeight - 50f) newPage()
                    drawTextBlock(if (lang.isRtl) "توقيع المدرس:" else "Signature:", headerPaint)
                    val dest = Rect(margin.toInt(), y.toInt(), (margin + 150).toInt(), (y + 56).toInt())
                    canvas.drawBitmap(bmp, null, dest, null)
                    y += 64f
                }
            }
        }

        drawFooter(pageNumber)
        pdf.finishPage(page)

        val outFile = File(exportDir(), safeFileName(payload.title, "pdf"))
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()
        return outFile
    }

    /**
     * Generates a valid Word (.docx) OOXML package with Arabic RTL bidi flags (<w:bidi/> and <w:rtl/>).
     */
    fun exportToDocx(payload: PrintableDocumentPayload): File {
        val lang = QuestionLanguage.fromCode(payload.questionLanguage)
        val numStyle = NumeralStyle.fromCode(payload.numeralStyle)
        fun fmt(text: String): String = NumeralFormatter.format(text, numStyle)

        val outFile = File(exportDir(), safeFileName(payload.title, "docx"))
        fun esc(s: String) = fmt(s)
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

        fun paragraph(text: String, bold: Boolean = false, sizeHalfPts: Int = 24, center: Boolean = false): String {
            val jc = if (center) "<w:jc w:val=\"center\"/>" else ""
            val boldXml = if (bold) "<w:b/><w:bCs/>" else ""
            val bidiP = if (lang.isRtl) "<w:bidi/>" else ""
            val rtlR = if (lang.isRtl) "<w:rtl/>" else ""
            return """
                <w:p>
                  <w:pPr>$bidiP$jc</w:pPr>
                  <w:r>
                    <w:rPr>$rtlR$boldXml<w:sz w:val="$sizeHalfPts"/><w:szCs w:val="$sizeHalfPts"/></w:rPr>
                    <w:t xml:space="preserve">${esc(text)}</w:t>
                  </w:r>
                </w:p>
            """.trimIndent()
        }

        val bodyXml = buildString {
            if (payload.schoolHeader.isNotBlank()) appendLine(paragraph(payload.schoolHeader, bold = true, sizeHalfPts = 26, center = true))
            appendLine(paragraph(payload.title, bold = true, sizeHalfPts = 32, center = true))
            if (payload.teacherName.isNotBlank()) {
                val teacherPrefix = when (lang) {
                    QuestionLanguage.EN -> "Instructor: "
                    QuestionLanguage.FR -> "Enseignant : "
                    else -> "المدرس: "
                }
                appendLine(paragraph("$teacherPrefix${payload.teacherName}", bold = false, sizeHalfPts = 22, center = true))
            }
            if (payload.includeStudentMetaBox) {
                val metaLine = when (lang) {
                    QuestionLanguage.EN -> "Student Name: ...........................  Class: ...............  Date: ...../...../202."
                    QuestionLanguage.FR -> "Nom : ...........................  Classe : ...............  Date : ...../...../202."
                    else -> "اسم الطالب: ...........................  الصف: ...............  التاريخ: ...../...../202."
                }
                appendLine(paragraph(metaLine, bold = true, sizeHalfPts = 22))
            }
            payload.bodyText.lines().forEach { line ->
                appendLine(paragraph(line))
            }
            if (payload.equationsText.isNotBlank()) {
                appendLine(paragraph(if (lang.isRtl) "المعادلات والرموز:" else "Formulas & Symbols:", bold = true))
                payload.equationsText.lines().forEach { appendLine(paragraph(it)) }
            }
            if (payload.tableRows.isNotEmpty()) {
                val tblBidi = if (lang.isRtl) "<w:tblPr><w:bidiVisual/></w:tblPr>" else "<w:tblPr/>"
                appendLine("<w:tbl>$tblBidi")
                payload.tableRows.forEachIndexed { idx, row ->
                    appendLine("<w:tr>")
                    row.forEach { cell ->
                        appendLine("<w:tc>${paragraph(cell, bold = idx == 0, sizeHalfPts = 20)}</w:tc>")
                    }
                    appendLine("</w:tr>")
                }
                appendLine("</w:tbl>")
            }
            if (payload.footerText.isNotBlank()) {
                appendLine(paragraph(payload.footerText, sizeHalfPts = 18, center = true))
            }
        }

        val sectPr = if (lang.isRtl) "<w:sectPr><w:bidi/></w:sectPr>" else "<w:sectPr/>"
        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>
    $bodyXml
    $sectPr
  </w:body>
</w:document>"""

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            fun addEntry(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            addEntry("[Content_Types].xml", contentTypes)
            addEntry("_rels/.rels", rels)
            addEntry("word/document.xml", documentXml)
        }
        return outFile
    }

    /**
     * Generates a valid Excel (.xlsx) OOXML workbook supporting full Arabic UTF-8 inline strings.
     */
    fun exportToXlsx(title: String, rows: List<List<String>>): File {
        val outFile = File(exportDir(), safeFileName(title, "xlsx"))
        fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

        val sheetRowsXml = buildString {
            rows.forEachIndexed { rIdx, row ->
                append("<row r=\"${rIdx + 1}\">")
                row.forEachIndexed { cIdx, cell ->
                    val colLetter = ('A' + (cIdx % 26))
                    append("<c r=\"$colLetter${rIdx + 1}\" t=\"inlineStr\"><is><t>${esc(cell)}</t></is></c>")
                }
                append("</row>")
            }
        }

        val sheetXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetViews><sheetView rightToLeft="1" workbookViewId="0"/></sheetViews>
  <sheetData>$sheetRowsXml</sheetData>
</worksheet>"""

        val workbookXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="MoallemPro" sheetId="1" r:id="rId1"/></sheets>
</workbook>"""

        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            fun addEntry(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            addEntry("[Content_Types].xml", contentTypes)
            addEntry("_rels/.rels", rootRels)
            addEntry("xl/workbook.xml", workbookXml)
            addEntry("xl/_rels/workbook.xml.rels", workbookRels)
            addEntry("xl/worksheets/sheet1.xml", sheetXml)
        }
        return outFile
    }

    /**
     * Generates a UTF-8 BOM CSV file compatible with Microsoft Excel Arabic encoding.
     */
    fun exportToCsv(title: String, rows: List<List<String>>): File {
        val outFile = File(exportDir(), safeFileName(title, "csv"))
        FileOutputStream(outFile).use { fos ->
            // UTF-8 BOM for Arabic display in Excel
            fos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            val body = rows.joinToString("\n") { row ->
                row.joinToString(",") { cell -> "\"${cell.replace("\"", "\"\"")}\"" }
            }
            fos.write(body.toByteArray(Charsets.UTF_8))
        }
        return outFile
    }

    fun shareFile(file: File, mimeType: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, file.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun printPdfFile(activityContext: Context, pdfFile: File, jobName: String) {
        val printManager = activityContext.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?,
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback,
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, null)
    }
}
