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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.GradingAiState
import com.example.MoallemViewModel
import com.example.core.PrintableDocumentPayload
import com.example.database.GradingSessionEntity
import com.example.designsystem.*
import com.example.ui.theme.LocalMoallemColors
import org.json.JSONArray
import java.io.File

@Composable
fun AiGradingScreen(
    viewModel: MoallemViewModel,
    onBack: () -> Unit,
) {
    val classes by viewModel.classes.collectAsStateWithLifecycle()
    val students by viewModel.allStudents.collectAsStateWithLifecycle()
    val categories by viewModel.allCategories.collectAsStateWithLifecycle()
    val sessions by viewModel.gradingSessions.collectAsStateWithLifecycle()
    val aiState by viewModel.gradingAiState.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ext = LocalMoallemColors.current

    var selectedClassId by remember(classes) { mutableStateOf(classes.firstOrNull()?.id ?: 0L) }
    val classStudents = remember(students, selectedClassId) { students.filter { it.classId == selectedClassId } }
    var selectedStudentId by remember(classStudents) { mutableStateOf(classStudents.firstOrNull()?.id ?: 0L) }
    val classCategories = remember(categories, selectedClassId) { categories.filter { it.classId == selectedClassId } }

    var examTitle by remember { mutableStateOf("اختبار شهري") }
    var maxScoreText by remember { mutableStateOf("20") }
    var answerKey by remember { mutableStateOf("") }
    var allowAlternative by remember { mutableStateOf(true) }

    var rawBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var processedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var capturedUriStr by remember { mutableStateOf("") }
    var highContrastEnabled by remember { mutableStateOf(false) }
    var rotationDegrees by remember { mutableFloatStateOf(0f) }

    var reviewingSession by remember { mutableStateOf<GradingSessionEntity?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    fun applyEnhancements(src: Bitmap?, rotate: Float, contrast: Boolean) {
        if (src == null) {
            processedBitmap = null
            return
        }
        val m = Matrix().apply { postRotate(rotate) }
        val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        processedBitmap = if (!contrast) rotated else enhanceDocumentScan(rotated)
    }

    LaunchedEffect(aiState) {
        if (aiState is GradingAiState.Ready) {
            val id = (aiState as GradingAiState.Ready).sessionId
            reviewingSession = sessions.firstOrNull { it.id == id }
            viewModel.resetGradingAiState()
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok && pendingCameraUri != null) {
            val bmp = decodeBitmapFromUri(context, pendingCameraUri!!)
            rawBitmap = bmp
            capturedUriStr = pendingCameraUri.toString()
            rotationDegrees = 0f
            applyEnhancements(bmp, 0f, highContrastEnabled)
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val file = File(context.cacheDir, "paper_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            viewModel.showToast("صلاحية الكاميرا مطلوبة لتصوير ورقة الإجابة")
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val bmp = decodeBitmapFromUri(context, uri)
            rawBitmap = bmp
            capturedUriStr = uri.toString()
            rotationDegrees = 0f
            applyEnhancements(bmp, 0f, highContrastEnabled)
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val bmp = renderFirstPdfPageToBitmap(context, uri)
            if (bmp != null) {
                rawBitmap = bmp
                capturedUriStr = uri.toString()
                rotationDegrees = 0f
                applyEnhancements(bmp, 0f, highContrastEnabled)
            } else {
                viewModel.showToast("تعذر قراءة ملف PDF المحدد")
            }
        }
    }

    Scaffold(
        topBar = {
            MoallemTopBar(
                title = tr("التصحيح الذكي للأوراق (AI Grading)", "AI Paper Grading"),
                subtitle = tr("مراجعة بشرية إلزامية • درجة ثقة • ترحيل للعلامات", "Mandatory Teacher Approval"),
                onBack = onBack,
            )
        },
    ) { innerPadding ->
        if (reviewingSession != null) {
            val session = reviewingSession!!
            var editedText by remember(session.id) { mutableStateOf(session.extractedText) }
            var finalScoreStr by remember(session.id) { mutableStateOf(session.finalScore.toString()) }
            var targetCatId by remember(classCategories) { mutableStateOf(classCategories.firstOrNull()?.id) }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(onClick = { reviewingSession = null }) {
                    Text(tr("← العودة إلى التصحيح الذكي", "← Back to AI Grading"))
                }

                // Mandatory Human Review Banner
                Surface(
                    color = ext.warningContainer,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = ext.warning)
                        Text(
                            text = tr(
                                "ضابط المراجعة الإلزامية: دقة OCR لا تصل 100% دائماً للخط اليدوي. راجع النص المستخرج وعدّل الدرجة قبل الاعتماد النهائي.",
                                "Mandatory Review: OCR is never guaranteed 100% accurate. Verify extracted text and approve score manually."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(
                        text = tr("ثقة القراءة: ${session.confidencePercent}%", "Confidence: ${session.confidencePercent}%"),
                        containerColor = if (session.confidencePercent >= 80) ext.successContainer else ext.warningContainer,
                        contentColor = if (session.confidencePercent >= 80) ext.success else ext.warning,
                    )
                    StatusBadge(
                        text = tr("المقترحة: ${session.suggestedScore}/${session.maxScore}", "Suggested: ${session.suggestedScore}/${session.maxScore}"),
                        containerColor = ext.academicBlueContainer,
                        contentColor = ext.academicBlue,
                    )
                    if (session.teacherApproved) {
                        StatusBadge(tr("معتمدة ✓", "Approved ✓"), ext.successContainer, ext.success)
                    }
                }

                OutlinedTextField(
                    value = editedText,
                    onValueChange = { editedText = it },
                    label = { Text(tr("النص المستخرج (قابل للتعديل من المدرس)", "Extracted OCR Text (Editable)")) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                )

                if (session.missingAnswers.isNotBlank()) {
                    Text(tr("الإجابات الناقصة: ${session.missingAnswers}", "Missing Answers: ${session.missingAnswers}"), style = MaterialTheme.typography.bodySmall, color = ext.warning)
                }
                if (session.errorHighlights.isNotBlank()) {
                    Text(tr("مواضع الأخطاء: ${session.errorHighlights}", "Error Highlights: ${session.errorHighlights}"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                // Per-question breakdown cards
                val breakdown = remember(session.breakdownJson) {
                    try {
                        val arr = JSONArray(session.breakdownJson)
                        (0 until arr.length()).map { arr.getJSONObject(it) }
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
                if (breakdown.isNotEmpty()) {
                    SectionHeader(title = tr("تفصيل العلامة لكل سؤال", "Per-Question Breakdown"))
                    breakdown.forEach { item ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ext.cardBorder),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("سؤال ${item.optInt("questionNumber")}", fontWeight = FontWeight.Bold)
                                    Text("${item.optDouble("suggestedPoints")} / ${item.optDouble("maxPoints")} (${item.optInt("confidencePercent")}%)")
                                }
                                Text(item.optString("extractedAnswer"), style = MaterialTheme.typography.bodySmall)
                                Text(item.optString("feedback"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = finalScoreStr,
                    onValueChange = { finalScoreStr = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text(tr("العلامة النهائية المعتمدة (من ${session.maxScore})", "Approved Final Score (out of ${session.maxScore})")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (classCategories.isNotEmpty()) {
                    Text(tr("ترحيل إلى فئة التقييم في دفتر العلامات:", "Push to Gradebook Category:"), style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(classCategories, key = { it.id }) { cat ->
                            FilterChip(selected = targetCatId == cat.id, onClick = { targetCatId = cat.id }, label = { Text(cat.name) })
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val score = finalScoreStr.toDoubleOrNull() ?: session.suggestedScore
                            val cat = classCategories.firstOrNull { it.id == targetCatId }
                            viewModel.approveGradingAndPushToGradebook(session, editedText, score, cat)
                            reviewingSession = null
                        },
                        modifier = Modifier.weight(1.4f).testTag("approve_grading_button"),
                    ) {
                        Text(tr("اعتماد العلامة والترحيل", "Approve & Push Grade"))
                    }
                    OutlinedButton(
                        onClick = {
                            val pdf = viewModel.container.exporter.exportToPdf(
                                PrintableDocumentPayload(
                                    title = "تقرير تصحيح فردي — ${session.studentName}",
                                    schoolHeader = profile?.institution.orEmpty(),
                                    teacherName = profile?.fullName.orEmpty(),
                                    footerText = "تمت المراجعة والاعتماد بواسطة المدرس — مُعلِّم PRO",
                                    bodyText = buildString {
                                        appendLine("الامتحان: ${session.examTitle}")
                                        appendLine("العلامة النهائية: ${finalScoreStr} / ${session.maxScore}")
                                        appendLine("درجة ثقة OCR: ${session.confidencePercent}%")
                                        appendLine("\nالنص المستخرج:\n$editedText")
                                        appendLine("\nمواضع الأخطاء:\n${session.errorHighlights}")
                                        appendLine("\nالإجابات الناقصة:\n${session.missingAnswers}")
                                    },
                                    signatureImagePath = profile?.signaturePath.orEmpty(),
                                )
                            )
                            viewModel.container.exporter.shareFile(pdf, "application/pdf")
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text(tr("تقرير PDF", "PDF Report")) }
                }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Capture Buttons: Camera, Photo Picker, PDF Import
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            val file = File(context.cacheDir, "paper_${System.currentTimeMillis()}.jpg")
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                            pendingCameraUri = uri
                            cameraLauncher.launch(uri)
                        } else {
                            cameraPermLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    modifier = Modifier.weight(1f).testTag("grading_camera_btn"),
                ) {
                    Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("تصوير", "Camera"), maxLines = 1)
                }
                OutlinedButton(
                    onClick = { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.weight(1f).testTag("grading_gallery_btn"),
                ) {
                    Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("صورة", "Image"), maxLines = 1)
                }
                OutlinedButton(
                    onClick = { pdfLauncher.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF", maxLines = 1)
                }
            }

            // Image Preview & Enhancement Controls
            if (processedBitmap != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, ext.gold),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Image(
                            bitmap = processedBitmap!!.asImageBitmap(),
                            contentDescription = tr("ورقة الإجابة", "Answer Sheet"),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = {
                                    rotationDegrees = (rotationDegrees + 90f) % 360f
                                    applyEnhancements(rawBitmap, rotationDegrees, highContrastEnabled)
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Outlined.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr("تدوير/تعديل الميل", "Rotate"))
                            }
                            FilterChip(
                                selected = highContrastEnabled,
                                onClick = {
                                    highContrastEnabled = !highContrastEnabled
                                    applyEnhancements(rawBitmap, rotationDegrees, highContrastEnabled)
                                },
                                label = { Text(tr("تحسين وضوح المسح", "Enhance Scan")) },
                            )
                        }
                    }
                }
            }

            // Target Class & Student Selector
            if (classes.isNotEmpty()) {
                Text(tr("الصف والطالب (اختياري لترحيل الدرجة):", "Class & Student (Optional):"), style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(classes, key = { it.id }) { c ->
                        FilterChip(selected = selectedClassId == c.id, onClick = { selectedClassId = c.id }, label = { Text(c.name) })
                    }
                }
                if (classStudents.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(classStudents, key = { it.id }) { st ->
                            FilterChip(selected = selectedStudentId == st.id, onClick = { selectedStudentId = st.id }, label = { Text(st.fullName) })
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = examTitle, onValueChange = { examTitle = it }, label = { Text(tr("عنوان الاختبار", "Exam Title")) }, modifier = Modifier.weight(1.4f))
                OutlinedTextField(value = maxScoreText, onValueChange = { maxScoreText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(tr("العلامة العظمى", "Max")) }, modifier = Modifier.weight(0.7f))
            }

            OutlinedTextField(
                value = answerKey,
                onValueChange = { answerKey = it },
                label = { Text(tr("نموذج الإجابة وسلّم التصحيح المرجعي", "Reference Answer Key & Rubric")) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = allowAlternative, onCheckedChange = { allowAlternative = it })
                Text(tr("دعم الإجابات البديلة الصحيحة (عدم اعتبار اختلاف الصياغة خطأ تلقائياً)", "Accept semantically equivalent alternative phrasings"), style = MaterialTheme.typography.bodySmall)
            }

            if (aiState is GradingAiState.Error) {
                Surface(color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f), shape = MaterialTheme.shapes.small) {
                    Text((aiState as GradingAiState.Error).message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                }
            }

            Button(
                onClick = {
                    val bmp = processedBitmap
                    if (bmp == null) {
                        viewModel.showToast("صوّر أو استورد ورقة إجابة أولاً")
                        return@Button
                    }
                    viewModel.analyzeAnswerSheet(
                        bitmap = bmp,
                        imageUri = capturedUriStr,
                        classId = selectedClassId,
                        student = classStudents.firstOrNull { it.id == selectedStudentId },
                        examTitle = examTitle,
                        answerKey = answerKey,
                        maxScore = (maxScoreText.toDoubleOrNull() ?: 20.0).coerceAtLeast(1.0),
                        allowAlternativePhrasing = allowAlternative,
                    )
                },
                enabled = aiState !is GradingAiState.Analyzing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("run_ai_grading_button"),
            ) {
                if (aiState is GradingAiState.Analyzing) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("جارٍ قراءة الورقة ومطابقتها...", "Reading OCR & Matching Rubric..."))
                } else {
                    Icon(Icons.Outlined.DocumentScanner, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("تحليل الورقة واقتراح العلامة", "Analyze Paper & Suggest Score"))
                }
            }

            // Recent Grading Sessions
            if (sessions.isNotEmpty()) {
                SectionHeader(title = tr("جلسات التصحيح السابقة (${sessions.size})", "Recent Grading Sessions"))
                sessions.forEach { s ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ext.cardBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${s.studentName} • ${s.examTitle}", fontWeight = FontWeight.Bold)
                                Text(
                                    tr("العلامة: ${s.finalScore}/${s.maxScore} • ثقة ${s.confidencePercent}%", "Score: ${s.finalScore}/${s.maxScore} • Conf ${s.confidencePercent}%"),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusBadge(
                                    text = if (s.teacherApproved) tr("معتمدة", "Approved") else tr("بانتظار مراجعتك", "Needs Review"),
                                    containerColor = if (s.teacherApproved) ext.successContainer else ext.warningContainer,
                                    contentColor = if (s.teacherApproved) ext.success else ext.warning,
                                )
                                TextButton(onClick = { reviewingSession = s }) {
                                    Text(tr("مراجعة", "Review"))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun decodeBitmapFromUri(context: Context, uri: Uri): Bitmap? {
    return try {
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
    } catch (_: Exception) {
        null
    }
}

private fun renderFirstPdfPageToBitmap(context: Context, uri: Uri): Bitmap? {
    return try {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                if (renderer.pageCount == 0) return null
                renderer.openPage(0).use { page ->
                    val bmp = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                    val c = Canvas(bmp)
                    c.drawColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }
    } catch (_: Exception) {
        null
    }
}

private fun enhanceDocumentScan(src: Bitmap): Bitmap {
    val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val cm = ColorMatrix().apply {
        setSaturation(0f)
        val contrast = 1.45f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        postConcat(
            ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, translate,
                    0f, contrast, 0f, 0f, translate,
                    0f, 0f, contrast, 0f, translate,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
    }
    val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
    canvas.drawBitmap(src, 0f, 0f, paint)
    return out
}
