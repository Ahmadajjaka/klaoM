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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AnswerKeyExtractState
import com.example.GradingAiState
import com.example.MoallemViewModel
import com.example.R
import com.example.core.CompressedImageResult
import com.example.core.DocumentSampleReader
import com.example.core.ImageStorageOptimizer
import com.example.core.PrintableDocumentPayload
import com.example.core.ReferenceAnswerItem
import com.example.core.SampleSourceKind
import com.example.database.ExamPaperEntity
import com.example.database.GradingSessionEntity
import com.example.designsystem.*
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.LocalMoallemColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    val exams by viewModel.exams.collectAsStateWithLifecycle()
    val sessions by viewModel.gradingSessions.collectAsStateWithLifecycle()
    val aiState by viewModel.gradingAiState.collectAsStateWithLifecycle()
    val extractKeyState by viewModel.answerKeyExtractState.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val isAiBlocked by viewModel.isAiBlockedForCurrentUser.collectAsStateWithLifecycle()
    val aiConfig by viewModel.aiConfig.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ext = LocalMoallemColors.current
    val coroutineScope = rememberCoroutineScope()

    var selectedClassId by remember(classes) { mutableStateOf(classes.firstOrNull()?.id ?: 0L) }
    val classStudents = remember(students, selectedClassId) { students.filter { it.classId == selectedClassId } }
    var selectedStudentId by remember(classStudents) { mutableStateOf(classStudents.firstOrNull()?.id ?: 0L) }
    val classCategories = remember(categories, selectedClassId) { categories.filter { it.classId == selectedClassId } }

    var examTitle by remember { mutableStateOf("اختبار شهري") }
    var maxScoreText by remember { mutableStateOf("20") }
    var answerKey by remember { mutableStateOf("") }
    var allowAlternative by remember { mutableStateOf(true) }

    // Reference Master Exam + Official Solution state
    var referenceBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var referenceSourceLabel by remember { mutableStateOf("") }
    var referenceWebpInfo by remember { mutableStateOf<CompressedImageResult?>(null) }
    var structuredReferenceItems by remember { mutableStateOf<List<ReferenceAnswerItem>>(emptyList()) }

    // Student Paper Sheet state
    var rawBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var processedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var capturedUriStr by remember { mutableStateOf("") }
    var studentWebpInfo by remember { mutableStateOf<CompressedImageResult?>(null) }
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

    fun onStudentBitmapLoaded(bmp: Bitmap?, fallbackUriStr: String = "") {
        rawBitmap = bmp
        capturedUriStr = fallbackUriStr
        rotationDegrees = 0f
        applyEnhancements(bmp, 0f, highContrastEnabled)
        if (bmp != null) {
            viewModel.compressAndStoreGradingImage(bmp, prefix = "student_sheet") { res ->
                studentWebpInfo = res
                capturedUriStr = res.filePath
            }
        } else {
            studentWebpInfo = null
        }
    }

    LaunchedEffect(aiState) {
        if (aiState is GradingAiState.Ready) {
            val id = (aiState as GradingAiState.Ready).sessionId
            reviewingSession = sessions.firstOrNull { it.id == id }
            viewModel.resetGradingAiState()
        }
    }

    LaunchedEffect(extractKeyState) {
        if (extractKeyState is AnswerKeyExtractState.Ready) {
            val items = (extractKeyState as AnswerKeyExtractState.Ready).items
            structuredReferenceItems = items
            if (items.isNotEmpty()) {
                answerKey = formatReferenceItemsToAnswerKey(items)
            }
            viewModel.resetAnswerKeyExtractState()
        }
    }

    // Launchers for Reference Master Exam / Solution Key
    val refImageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val bmp = withContext(Dispatchers.IO) { decodeBitmapFromUri(context, uri) }
                if (bmp != null) {
                    referenceBitmaps = listOf(bmp)
                    referenceSourceLabel = withContext(Dispatchers.IO) {
                        DocumentSampleReader.resolveDisplayName(context, uri)
                    }
                    viewModel.compressAndStoreGradingImage(bmp, prefix = "ref_key") { res ->
                        referenceWebpInfo = res
                    }
                } else {
                    viewModel.showToast("تعذر قراءة صورة الحل النموذجي")
                }
            }
        }
    }

    val refDocLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val sample = runCatching {
                    withContext(Dispatchers.IO) {
                        DocumentSampleReader.loadTemplateSample(context, uri)
                    }
                }.getOrNull()
                if (sample == null) {
                    viewModel.showToast("تعذر قراءة ملف الامتحان المرجعي")
                    return@launch
                }
                referenceSourceLabel = sample.fileName
                when (sample.kind) {
                    SampleSourceKind.DOCX, SampleSourceKind.TEXT -> {
                        referenceBitmaps = emptyList()
                        referenceWebpInfo = null
                        answerKey = sample.extractedText
                        viewModel.showToast("تم استيراد نص الامتحان الرسمي — اضغط «استخراج وهيكلة الحل»")
                    }
                    SampleSourceKind.PDF, SampleSourceKind.IMAGE -> {
                        referenceBitmaps = sample.previewBitmaps
                        sample.previewBitmaps.firstOrNull()?.let { firstPage ->
                            viewModel.compressAndStoreGradingImage(firstPage, prefix = "ref_key") { res ->
                                referenceWebpInfo = res
                            }
                        }
                        viewModel.showToast("تم تحميل ${sample.previewBitmaps.size} صفحة من المرجع — اضغط «استخراج وهيكلة الحل»")
                    }
                }
            }
        }
    }

    // Launchers for Student Paper Sheet
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok && pendingCameraUri != null) {
            val bmp = decodeBitmapFromUri(context, pendingCameraUri!!)
            onStudentBitmapLoaded(bmp, pendingCameraUri.toString())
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
            onStudentBitmapLoaded(bmp, uri.toString())
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val bmp = renderFirstPdfPageToBitmap(context, uri)
            if (bmp != null) {
                onStudentBitmapLoaded(bmp, uri.toString())
            } else {
                viewModel.showToast("تعذر قراءة ملف PDF المحدد")
            }
        }
    }

    Scaffold(
        topBar = {
            MoallemTopBar(
                title = tr("التصحيح الذكي ومقارنة الحل الرسمي", "AI Comparison Grading"),
                subtitle = tr("مقارنة ورقة الطالب مع الامتحان والحل النموذجي • ذكاء سحابي + WebP", "Master Key Comparison • Smart AI + WebP"),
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
                    Text(tr("← العودة إلى استوديو التصحيح", "← Back to Grading Studio"))
                }

                // Mandatory Human Review Banner
                Surface(
                    color = ext.warningContainer,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = ext.warning)
                        Text(
                            text = tr(
                                "ضابط المراجعة الإلزامية: قارن إجابة الطالب المستخرجة بالحل النموذجي الرسمي وعدّل الدرجة قبل الاعتماد.",
                                "Mandatory Review: Compare extracted student answers against the official key and confirm final score.",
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
                    label = { Text(tr("النص المستخرج من ورقة الطالب (قابل للتعديل)", "Extracted Student OCR Text (Editable)")) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                )

                if (session.missingAnswers.isNotBlank()) {
                    Text(
                        tr("الإجابات الناقصة: ${session.missingAnswers}", "Missing Answers: ${session.missingAnswers}"),
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.warning,
                    )
                }
                if (session.errorHighlights.isNotBlank()) {
                    Text(
                        tr("مواضع الأخطاء: ${session.errorHighlights}", "Error Highlights: ${session.errorHighlights}"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                // Side-by-Side Comparison Per-Question Breakdown Cards
                val breakdown = remember(session.breakdownJson) {
                    try {
                        val arr = JSONArray(session.breakdownJson)
                        (0 until arr.length()).map { arr.getJSONObject(it) }
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
                if (breakdown.isNotEmpty()) {
                    SectionHeader(title = tr("مقارنة إجابة الطالب بالحل الرسمي لكل سؤال", "Question-by-Question Official Comparison"))
                    breakdown.forEach { item ->
                        val status = item.optString("matchStatus", "PARTIAL").uppercase()
                        val officialAns = item.optString("officialAnswerSummary", "")
                        val (statusLabel, statusBg, statusFg) = when (status) {
                            "CORRECT" -> Triple(tr("مطابق 100%", "Exact Match"), ext.successContainer, ext.success)
                            "INCORRECT" -> Triple(tr("غير مطابق", "Incorrect"), MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.error)
                            "MISSING" -> Triple(tr("إجابة مفقودة", "Missing"), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                            else -> Triple(tr("صحيح جزئياً", "Partial"), ext.goldContainer, ext.onGoldContainer)
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ext.cardBorder),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "سؤال ${item.optInt("questionNumber")}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        StatusBadge(statusLabel, statusBg, statusFg)
                                        Text(
                                            text = "${item.optDouble("suggestedPoints")} / ${item.optDouble("maxPoints")}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }

                                if (officialAns.isNotBlank()) {
                                    Surface(
                                        color = ext.academicBlueContainer.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Text(
                                                text = tr("الحل الرسمي المعتمد:", "Official Key:"),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = ext.academicBlue,
                                            )
                                            Text(officialAns, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }

                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text(
                                            text = tr("إجابة الطالب المستخرجة:", "Student Answer:"),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            item.optString("extractedAnswer").ifBlank { tr("لم يكتب الطالب إجابة", "No answer written") },
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }

                                val fb = item.optString("feedback")
                                if (fb.isNotBlank()) {
                                    Text(
                                        text = fb,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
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
                        modifier = Modifier.weight(1.4f).height(48.dp).testTag("approve_grading_button"),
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
                                        appendLine("العلامة النهائية: $finalScoreStr / ${session.maxScore}")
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
                        modifier = Modifier.weight(1f).height(48.dp),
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (isAiBlocked) {
                AiBlockedBanner(supportContact = aiConfig.effectiveWhatsAppContact())
            }
            // Editorial Photographic Grading Studio Banner
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.65f)),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_grading_studio),
                        contentDescription = tr("استوديو التصحيح الأكاديمي", "Academic Grading Studio"),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        DeepNavy.copy(alpha = 0.42f),
                                        DeepNavy.copy(alpha = 0.88f),
                                    ),
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.CompareArrows, contentDescription = null, tint = ChampagneGold, modifier = Modifier.size(18.dp))
                            Text(
                                text = tr("التصحيح المقارن بالحل النموذجي الرسمي", "Official Solution Comparison Grading"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = ComposeColor.White,
                            )
                        }
                        Text(
                            text = tr(
                                "ارفع الامتحان وحلّه الرسمي (صورة / PDF / DOCX / امتحان محفوظ) ثم صوّر ورقة الطالب للمقارنة الدقيقة عبر الذكاء السحابي + ضغط WebP.",
                                "Load your Master Exam + Official Solution, then scan a student paper for accurate AI comparison + WebP storage.",
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = ComposeColor.White.copy(alpha = 0.88f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // STEP 1 CARD: Reference Master Exam + Official Solution Key
            SectionHeader(title = tr("1) الامتحان الرسمي والحل النموذجي المرجعي", "1) Master Exam & Official Solution Key"))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.55f)),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (exams.isNotEmpty()) {
                        Text(
                            text = tr("اختيار سريع من الامتحانات المحفوظة:", "Quick-load from Saved Exams:"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(exams.take(10), key = { it.id }) { exam ->
                                FilterChip(
                                    selected = examTitle == exam.title && structuredReferenceItems.isNotEmpty(),
                                    onClick = {
                                        examTitle = exam.title
                                        maxScoreText = exam.totalScore.toString()
                                        val parsed = buildReferenceItemsFromSavedExam(exam)
                                        structuredReferenceItems = parsed
                                        answerKey = if (parsed.isNotEmpty()) {
                                            formatReferenceItemsToAnswerKey(parsed)
                                        } else {
                                            exam.answerKeyJson
                                        }
                                        referenceBitmaps = emptyList()
                                        referenceSourceLabel = exam.title
                                        viewModel.showToast("تم تحميل الامتحان وحلّه النموذجي (${parsed.size} سؤال)")
                                    },
                                    label = { Text(exam.title, maxLines = 1) },
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilledTonalButton(
                            onClick = {
                                refImageLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("ref_key_image_button"),
                        ) {
                            Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr("صورة الحل", "Key Photo"), maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = {
                                refDocLauncher.launch(
                                    arrayOf(
                                        "application/pdf",
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                        "text/plain",
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("ref_key_doc_button"),
                        ) {
                            Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr("PDF / DOCX", "PDF / DOCX"), maxLines = 1)
                        }
                    }

                    if (referenceBitmaps.isNotEmpty() || referenceSourceLabel.isNotBlank()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (referenceSourceLabel.isNotBlank()) {
                                StatusBadge(
                                    text = tr("المرجع: $referenceSourceLabel", "Ref: $referenceSourceLabel"),
                                    containerColor = ext.academicBlueContainer,
                                    contentColor = ext.academicBlue,
                                )
                            }
                            if (referenceBitmaps.isNotEmpty()) {
                                StatusBadge(
                                    text = "${referenceBitmaps.size} صفحات",
                                    containerColor = ext.goldContainer,
                                    contentColor = ext.onGoldContainer,
                                )
                            }
                            referenceWebpInfo?.let { info ->
                                StatusBadge(
                                    text = "WebP ${ImageStorageOptimizer.formatBytesSummary(info.compressedBytes)}",
                                    containerColor = ext.successContainer,
                                    contentColor = ext.success,
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = examTitle,
                            onValueChange = { examTitle = it },
                            label = { Text(tr("عنوان الاختبار", "Exam Title")) },
                            modifier = Modifier.weight(1.4f),
                        )
                        OutlinedTextField(
                            value = maxScoreText,
                            onValueChange = { maxScoreText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text(tr("العلامة العظمى", "Max")) },
                            modifier = Modifier.weight(0.7f),
                        )
                    }

                    OutlinedTextField(
                        value = answerKey,
                        onValueChange = { answerKey = it },
                        label = { Text(tr("نص الامتحان والحل النموذجي وسلّم التصحيح", "Master Exam & Official Solution Text")) },
                        minLines = 3,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth().testTag("grading_answer_key_input"),
                    )

                    Button(
                        onClick = {
                            if (answerKey.isBlank() && referenceBitmaps.isEmpty()) {
                                viewModel.showToast("ارفع صورة/ملف الحل أو اكتب الإجابات النموذجية أولاً")
                                return@Button
                            }
                            viewModel.extractReferenceAnswerKey(
                                textInput = answerKey,
                                bitmaps = referenceBitmaps,
                                examTitle = examTitle,
                                maxScore = (maxScoreText.toDoubleOrNull() ?: 20.0).coerceAtLeast(1.0),
                            )
                        },
                        enabled = !isAiBlocked && extractKeyState !is AnswerKeyExtractState.Extracting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("extract_reference_key_button"),
                    ) {
                        if (extractKeyState is AnswerKeyExtractState.Extracting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(tr("جارٍ استخراج وهيكلة الحل الرسمي...", "Extracting Official Solution Key..."))
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(tr("استخراج وهيكلة الحل النموذجي بالذكاء", "Structure Official Key with AI"))
                        }
                    }

                    if (extractKeyState is AnswerKeyExtractState.Error) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = (extractKeyState as AnswerKeyExtractState.Error).message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }

                    if (structuredReferenceItems.isNotEmpty()) {
                        HorizontalDivider()
                        Text(
                            text = tr("الأسئلة والحلول الرسمية المعتمدة (${structuredReferenceItems.size}):", "Structured Official Items (${structuredReferenceItems.size}):"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        structuredReferenceItems.forEachIndexed { idx, refItem ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "س${refItem.questionNumber}: ${refItem.questionSummary.ifBlank { tr("سؤال رقمي", "Question") }}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f),
                                        )
                                        StatusBadge(
                                            text = "${refItem.maxPoints} علامة",
                                            containerColor = ext.goldContainer,
                                            contentColor = ext.onGoldContainer,
                                        )
                                    }
                                    OutlinedTextField(
                                        value = refItem.officialAnswer,
                                        onValueChange = { updatedAns ->
                                            val updatedList = structuredReferenceItems.toMutableList()
                                            updatedList[idx] = refItem.copy(officialAnswer = updatedAns)
                                            structuredReferenceItems = updatedList
                                            answerKey = formatReferenceItemsToAnswerKey(updatedList)
                                        },
                                        label = { Text(tr("الحل الرسمي القابل للتعديل", "Official Answer")) },
                                        maxLines = 3,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // STEP 2 CARD: Student Answer Sheet Capture (Auto WebP Compressed)
            SectionHeader(title = tr("2) ورقة إجابة الطالب (ضغط تلقائي WebP)", "2) Student Answer Sheet (Auto WebP)"))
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
                    modifier = Modifier.weight(1f).height(48.dp).testTag("grading_camera_btn"),
                ) {
                    Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("تصوير", "Camera"), maxLines = 1)
                }
                OutlinedButton(
                    onClick = { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("grading_gallery_btn"),
                ) {
                    Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("صورة", "Image"), maxLines = 1)
                }
                OutlinedButton(
                    onClick = { pdfLauncher.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF", maxLines = 1)
                }
            }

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
                        studentWebpInfo?.let { info ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                StatusBadge(
                                    text = tr(
                                        "WebP محفوظة: ${ImageStorageOptimizer.formatBytesSummary(info.compressedBytes)}",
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = {
                                    rotationDegrees = (rotationDegrees + 90f) % 360f
                                    applyEnhancements(rawBitmap, rotationDegrees, highContrastEnabled)
                                },
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Icon(Icons.Outlined.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr("تدوير", "Rotate"))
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

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = allowAlternative, onCheckedChange = { allowAlternative = it })
                Text(
                    tr("دعم الإجابات البديلة الصحيحة (عدم اعتبار اختلاف الصياغة خطأ تلقائياً)", "Accept semantically equivalent alternative phrasings"),
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            if (aiState is GradingAiState.Error) {
                Surface(color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f), shape = MaterialTheme.shapes.small) {
                    Text(
                        (aiState as GradingAiState.Error).message,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            Button(
                onClick = {
                    val bmp = processedBitmap
                    if (bmp == null) {
                        viewModel.showToast("صوّر أو استورد ورقة إجابة الطالب أولاً")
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
                enabled = !isAiBlocked && aiState !is GradingAiState.Analyzing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("run_ai_grading_button"),
            ) {
                if (aiState is GradingAiState.Analyzing) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("جارٍ قراءة الورقة ومقارنتها بالحل الرسمي...", "Comparing Student Answers vs Official Key..."))
                } else {
                    Icon(Icons.Outlined.DocumentScanner, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("مقارنة ورقة الطالب بالحل الرسمي واقتراح الدرجة", "Compare Student Paper & Suggest Score"))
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

private fun formatReferenceItemsToAnswerKey(items: List<ReferenceAnswerItem>): String {
    return items.joinToString("\n\n") { item ->
        buildString {
            append("س${item.questionNumber} [${item.maxPoints} علامة]")
            if (item.questionSummary.isNotBlank()) append(": ${item.questionSummary}")
            appendLine()
            append("الحل الرسمي: ${item.officialAnswer}")
            if (item.rubric.isNotBlank()) {
                appendLine()
                append("معيار التوزيع: ${item.rubric}")
            }
        }
    }
}

private fun buildReferenceItemsFromSavedExam(exam: ExamPaperEntity): List<ReferenceAnswerItem> {
    return try {
        val qArr = JSONArray(exam.questionsJson)
        val aArr = runCatching { JSONArray(exam.answerKeyJson) }.getOrNull() ?: JSONArray()
        val count = maxOf(qArr.length(), aArr.length())
        (0 until count).mapNotNull { idx ->
            val qObj = if (idx < qArr.length()) qArr.optJSONObject(idx) else null
            val aObj = if (idx < aArr.length()) aArr.optJSONObject(idx) else null
            val qText = qObj?.optString("text").orEmpty().trim()
            val ans = aObj?.optString("correctAnswer")?.ifBlank { qObj?.optString("correctAnswer").orEmpty() }
                ?: qObj?.optString("correctAnswer").orEmpty()
            val rubric = aObj?.optString("rubric")?.ifBlank { qObj?.optString("rubric").orEmpty() }
                ?: qObj?.optString("rubric").orEmpty()
            val num = qObj?.optInt("number") ?: aObj?.optInt("number") ?: (idx + 1)
            val pts = aObj?.optDouble("points") ?: qObj?.optDouble("points") ?: 2.0
            if (qText.isBlank() && ans.isBlank()) return@mapNotNull null
            ReferenceAnswerItem(
                questionNumber = num,
                questionSummary = qText,
                officialAnswer = ans,
                rubric = rubric,
                maxPoints = pts.coerceAtLeast(0.5),
            )
        }
    } catch (_: Exception) {
        emptyList()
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
