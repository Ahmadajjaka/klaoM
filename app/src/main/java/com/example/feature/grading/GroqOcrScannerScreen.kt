package com.example.feature.grading

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.DocumentOcrState
import com.example.MoallemViewModel
import com.example.core.CompressedImageResult
import com.example.core.ImageStorageOptimizer
import com.example.core.PrintableDocumentPayload
import com.example.database.DocumentItemEntity
import com.example.database.LibraryResourceEntity
import com.example.designsystem.*
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.LocalMoallemColors
import java.io.File

@Composable
fun GroqOcrScannerScreen(
    viewModel: MoallemViewModel,
    onBack: () -> Unit,
    onOpenDocuments: () -> Unit = {},
) {
    val ocrState by viewModel.documentOcrState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val isAiBlocked by viewModel.isAiBlockedForCurrentUser.collectAsStateWithLifecycle()
    val aiConfig by viewModel.aiConfig.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ext = LocalMoallemColors.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    val scanModes = listOf(
        "صفحة كتاب / منهاج" to "Textbook Page",
        "ورقة عمل / أسئلة" to "Worksheet / Questions",
        "ملاحظات بخط اليد" to "Handwritten Notes",
        "جدول / وثيقة رسمية" to "Table / Document",
    )
    var selectedMode by remember { mutableStateOf(scanModes.first().first) }
    var rawBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var processedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var compressedWebpInfo by remember { mutableStateOf<CompressedImageResult?>(null) }
    var highContrast by remember { mutableStateOf(false) }
    var rotation by remember { mutableFloatStateOf(0f) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    var docTitle by remember { mutableStateOf("نص مستخرج بالمسح الذكي OCR") }
    var docSubject by remember { mutableStateOf("عام") }
    var editedText by remember { mutableStateOf("") }

    fun applyScanPreview(src: Bitmap?, rotateDeg: Float, contrast: Boolean) {
        if (src == null) {
            processedBitmap = null
            return
        }
        val m = Matrix().apply { postRotate(rotateDeg) }
        val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        processedBitmap = if (!contrast) rotated else enhanceScanBitmap(rotated)
    }

    fun onNewScanBitmap(bmp: Bitmap?) {
        rawBitmap = bmp
        rotation = 0f
        applyScanPreview(bmp, 0f, highContrast)
        if (bmp != null) {
            viewModel.compressAndStoreGradingImage(bmp, prefix = "ocr_scan") { res ->
                compressedWebpInfo = res
            }
        } else {
            compressedWebpInfo = null
        }
    }

    LaunchedEffect(ocrState) {
        if (ocrState is DocumentOcrState.Success) {
            editedText = (ocrState as DocumentOcrState.Success).result.extractedText
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok && pendingCameraUri != null) {
            onNewScanBitmap(decodeUriBitmap(context, pendingCameraUri!!))
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val file = File(context.cacheDir, "ocr_scan_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            viewModel.showToast("صلاحية الكاميرا مطلوبة لتصوير الصفحات والمستندات")
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            onNewScanBitmap(decodeUriBitmap(context, uri))
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val bmp = renderPdfFirstPage(context, uri)
            if (bmp != null) {
                onNewScanBitmap(bmp)
            } else {
                viewModel.showToast("تعذر قراءة صفحة PDF")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        MoallemTopBar(
            title = tr("ماسح الكتب والمستندات OCR", "Smart Vision OCR Scanner"),
            subtitle = tr("مسح ذكي فوري وضغط تلقائي WebP", "Smart OCR & WebP Zero-Space Compression"),
            onBack = onBack,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (isAiBlocked) {
                item {
                    AiBlockedBanner(supportContact = aiConfig.effectiveWhatsAppContact())
                }
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = DeepNavy),
                    border = BorderStroke(1.dp, ext.gold.copy(alpha = 0.55f)),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.DocumentScanner, contentDescription = null, tint = ext.gold)
                            Text(
                                text = tr("استخراج النصوص من الكتب والملخصات والأوراق", "Extract Text from Books, Notes & Sheets"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = androidx.compose.ui.graphics.Color.White,
                            )
                        }
                        Text(
                            text = tr(
                                "محرك المسح السحابي الذكي • ضغط تلقائي WebP لحفظ الصور دون استهلاك مساحة الجهاز وتحويل المناهج إلى نصوص قابلة للتعديل.",
                                "Smart Cloud Vision OCR • Automatic WebP zero-space compression to digitize textbooks and notes.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f),
                        )
                    }
                }
            }

            item {
                SectionHeader(title = tr("1) نوع المستند ومصدر الصورة", "1) Document Type & Source"))
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(scanModes) { (ar, en) ->
                        FilterChip(
                            selected = selectedMode == ar,
                            onClick = { selectedMode = ar },
                            label = { Text(tr(ar, en)) },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                val file = File(context.cacheDir, "ocr_scan_${System.currentTimeMillis()}.jpg")
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                pendingCameraUri = uri
                                cameraLauncher.launch(uri)
                            } else {
                                cameraPermLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        modifier = Modifier.weight(1f).testTag("ocr_camera_button"),
                    ) {
                        Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("كاميرا", "Camera"), maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = {
                            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f).testTag("ocr_gallery_button"),
                    ) {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("صورة", "Gallery"), maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = { pdfLauncher.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.weight(1f).testTag("ocr_pdf_button"),
                    ) {
                        Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF", maxLines = 1)
                    }
                }
            }

            if (processedBitmap != null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ext.cardBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Image(
                                bitmap = processedBitmap!!.asImageBitmap(),
                                contentDescription = tr("معاينة المستند", "Document Preview"),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 260.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                            )
                            compressedWebpInfo?.let { info ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    StatusBadge(
                                        text = tr(
                                            "WebP مضغوطة: ${ImageStorageOptimizer.formatBytesSummary(info.compressedBytes)}",
                                            "WebP: ${ImageStorageOptimizer.formatBytesSummary(info.compressedBytes, false)}",
                                        ),
                                        containerColor = ext.successContainer,
                                        contentColor = ext.success,
                                    )
                                    if (info.savedPercent > 0) {
                                        StatusBadge(
                                            text = tr("توفير مساحة -${info.savedPercent}%", "Saved -${info.savedPercent}%"),
                                            containerColor = ext.academicBlueContainer,
                                            contentColor = ext.academicBlue,
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        rotation = (rotation + 90f) % 360f
                                        applyScanPreview(rawBitmap, rotation, highContrast)
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Outlined.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(tr("تدوير", "Rotate"))
                                }
                                FilterChip(
                                    selected = highContrast,
                                    onClick = {
                                        highContrast = !highContrast
                                        applyScanPreview(rawBitmap, rotation, highContrast)
                                    },
                                    label = { Text(tr("تباين حاد للكتابة", "High Contrast")) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Button(
                                onClick = { viewModel.runDocumentOcr(processedBitmap!!, selectedMode) },
                                enabled = !isAiBlocked && ocrState !is DocumentOcrState.Scanning,
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("run_smart_ocr_button"),
                            ) {
                                if (ocrState is DocumentOcrState.Scanning) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text(tr("جارٍ استخراج النص عبر المسح الذكي...", "Extracting text with Smart OCR..."))
                                } else {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(tr("استخراج النص الآن (OCR)", "Extract Text Now (OCR)"))
                                }
                            }
                        }
                    }
                }
            }

            if (ocrState is DocumentOcrState.Error) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    ) {
                        Text(
                            text = (ocrState as DocumentOcrState.Error).message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }

            if (editedText.isNotBlank() || ocrState is DocumentOcrState.Success) {
                item {
                    SectionHeader(title = tr("2) النص المستخرج — قابل للتعديل والحفظ", "2) Extracted Text — Edit & Export"))
                    Spacer(Modifier.height(8.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ext.gold.copy(alpha = 0.55f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (ocrState is DocumentOcrState.Success) {
                                val res = (ocrState as DocumentOcrState.Success).result
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StatusBadge(tr("مسح ذكي معتمد", "Smart OCR"), ext.academicBlueContainer, ext.academicBlue)
                                    StatusBadge("${res.latencyMs} ms", ext.successContainer, ext.success)
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = docTitle,
                                    onValueChange = { docTitle = it },
                                    label = { Text(tr("عنوان المستند", "Document Title")) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.4f),
                                )
                                OutlinedTextField(
                                    value = docSubject,
                                    onValueChange = { docSubject = it },
                                    label = { Text(tr("المادة", "Subject")) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            OutlinedTextField(
                                value = editedText,
                                onValueChange = { editedText = it },
                                label = { Text(tr("النص المستخرج", "Extracted Content")) },
                                minLines = 7,
                                maxLines = 16,
                                modifier = Modifier.fillMaxWidth().testTag("ocr_extracted_text_field"),
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(editedText))
                                        viewModel.showToast("تم نسخ النص المستخرج")
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(tr("نسخ", "Copy"), maxLines = 1)
                                }
                                FilledTonalButton(
                                    onClick = {
                                        viewModel.saveLibraryResource(
                                            LibraryResourceEntity(
                                                title = docTitle.ifBlank { "مسح OCR" },
                                                subject = docSubject,
                                                curriculum = profile?.defaultCurriculum ?: "المنهاج السوري",
                                                resourceType = "SUMMARY",
                                                folderName = "مسح الكتب OCR",
                                                contentText = editedText,
                                                tagsCsv = "OCR,$docSubject",
                                            )
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Outlined.LocalLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(tr("للمكتبة", "Library"), maxLines = 1)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = {
                                        viewModel.saveDocument(
                                            DocumentItemEntity(
                                                title = docTitle.ifBlank { "مستند OCR" },
                                                templateType = "SUMMARY",
                                                schoolHeader = profile?.printHeader?.ifBlank { profile?.institution.orEmpty() }.orEmpty(),
                                                footerText = docSubject.ifBlank { profile?.fullName.orEmpty() },
                                                bodyText = editedText,
                                            )
                                        )
                                        onOpenDocuments()
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(tr("حفظ كمستند", "Save Doc"), maxLines = 1)
                                }
                                FilledTonalButton(
                                    onClick = {
                                        val pdf = viewModel.container.exportEngine.exportToPdf(
                                            PrintableDocumentPayload(
                                                title = docTitle.ifBlank { "مستند OCR" },
                                                schoolHeader = profile?.printHeader?.ifBlank { profile?.institution.orEmpty() }.orEmpty(),
                                                teacherName = profile?.fullName.orEmpty(),
                                                footerText = profile?.defaultCurriculum ?: "مُعلِّم PRO",
                                                bodyText = editedText,
                                                signatureImagePath = profile?.signaturePath.orEmpty(),
                                            )
                                        )
                                        viewModel.container.exportEngine.shareFile(pdf, "application/pdf")
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(tr("تصدير PDF", "Export PDF"), maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

private fun decodeUriBitmap(context: Context, uri: Uri): Bitmap? {
    return try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        }
    } catch (_: Exception) {
        null
    }
}

private fun renderPdfFirstPage(context: Context, uri: Uri): Bitmap? {
    return try {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                if (renderer.pageCount <= 0) return null
                renderer.openPage(0).use { page ->
                    val bmp = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    canvas.drawColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }
    } catch (_: Exception) {
        null
    }
}

private fun enhanceScanBitmap(src: Bitmap): Bitmap {
    val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val cm = ColorMatrix().apply {
        setSaturation(0f)
        val c = 1.45f
        val b = -45f
        postConcat(
            ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, b,
                    0f, c, 0f, 0f, b,
                    0f, 0f, c, 0f, b,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
    }
    val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
    canvas.drawBitmap(src, 0f, 0f, paint)
    return out
}
