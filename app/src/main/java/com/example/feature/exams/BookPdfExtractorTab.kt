package com.example.feature.exams

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BookExtractionProgress
import com.example.ExtractedBookQuestionItem
import com.example.ExtractionApprovalStatus
import com.example.MoallemViewModel
import com.example.core.NumeralFormatter
import com.example.core.NumeralStyle
import com.example.core.QuestionLanguage
import com.example.database.ExamTemplateEntity
import com.example.designsystem.*
import com.example.ui.theme.LocalMoallemColors

private val BOOK_EXTRACTION_TYPES = listOf(
    "أتمتة (اختيار من متعدد)",
    "أتمتة (صح أو خطأ)",
    "كتابية (مقالية / قصيرة)",
    "أسئلة على الرسومات والأشكال",
    "مسائل حسابية وتطبيقية",
    "أكمل الفراغ",
    "تعاريف ومفاهيم",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookPdfExtractorTab(
    viewModel: MoallemViewModel,
    selectedTemplate: ExamTemplateEntity?,
    onExamBuiltFromExtracted: () -> Unit,
) {
    val state by viewModel.bookExtractionState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val isAiBlocked by viewModel.isAiBlockedForCurrentUser.collectAsStateWithLifecycle()
    val aiConfig by viewModel.aiConfig.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ext = LocalMoallemColors.current

    var pageRangeInput by remember { mutableStateOf("الكل") }
    var subject by remember { mutableStateOf("العلوم") }
    var gradeLevel by remember { mutableStateOf("التاسع") }
    var focusIdeas by remember { mutableStateOf("") }
    var customTypeInput by remember { mutableStateOf("") }
    var selectedTypes by remember {
        mutableStateOf(setOf("أتمتة (اختيار من متعدد)", "كتابية (مقالية / قصيرة)"))
    }
    var questionLanguage by remember(prefs.defaultQuestionLanguage) { mutableStateOf(prefs.defaultQuestionLanguage) }
    var numeralStyle by remember(prefs.defaultNumeralStyle) { mutableStateOf(prefs.defaultNumeralStyle) }
    var questionsPerPage by remember { mutableStateOf("3") }
    var examTitleInput by remember { mutableStateOf("") }

    var editingItem by remember { mutableStateOf<ExtractedBookQuestionItem?>(null) }
    var focusPageDialogNumber by remember { mutableStateOf<Int?>(null) }

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            pageRangeInput = "الكل"
            viewModel.loadBookPdfUri(uri)
        }
    }

    val multiImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20),
    ) { uris ->
        if (uris.isNotEmpty()) {
            pageRangeInput = "الكل"
            viewModel.loadBookImageUris(uris)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview(),
    ) { bmp ->
        if (bmp != null) {
            pageRangeInput = "1"
            viewModel.loadBookCameraBitmap(bmp)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) cameraLauncher.launch(null)
        else viewModel.showToast("يرجى منح صلاحية الكاميرا لتصوير صفحة الكتاب")
    }

    fun openCamera() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) cameraLauncher.launch(null)
        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val groupedByPage = remember(state.questions) {
        state.questions.groupBy { it.question.pageNumber }.toSortedMap()
    }
    val approvedCount = remember(state.questions) {
        state.questions.count { it.status == ExtractionApprovalStatus.APPROVED }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (isAiBlocked) {
            item {
                AiBlockedBanner(supportContact = aiConfig.effectiveWhatsAppContact())
            }
        }
        // 1. Source Upload Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, ext.academicBlue.copy(alpha = 0.6f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.MenuBook, contentDescription = null, tint = ext.gold)
                        Text(
                            text = tr("استخراج أسئلة دقيقة من كتاب / PDF / صور", "Extract Questions from Book / PDF / Images"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = tr(
                            "ارفع كتاباً (PDF) أو صور صفحات، حدد الصفحات والأفكار ونوع الأسئلة (أتمتة، كتابية، رسومات)، ثم راجع كل سؤال واضغط «موافق» أو «غير موافق».",
                            "Upload a PDF book or page photos, choose focus pages, ideas & question types (MCQ, written, diagrams), then approve or reject each question.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("upload_book_pdf_button"),
                        ) {
                            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr("ملف PDF", "Upload PDF"), maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = {
                                multiImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("upload_book_images_button"),
                        ) {
                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr("صور صفحات", "Book Photos"), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { openCamera() },
                            modifier = Modifier
                                .weight(0.8f)
                                .heightIn(min = 48.dp)
                                .testTag("camera_book_page_button"),
                        ) {
                            Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }

                    state.session?.let { session ->
                        Surface(
                            color = ext.goldContainer.copy(alpha = 0.45f),
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(session.sourceName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(tr("عدد الصفحات المحملة: ${session.totalPages}", "Loaded pages: ${session.totalPages}"), style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(onClick = { viewModel.clearBookSession() }) {
                                    Text(tr("مسح", "Clear"), color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }

                        if (session.previews.isNotEmpty()) {
                            Text(
                                text = tr("انقر على أي صفحة لاختيارها أو أضف أرقام الصفحات أدناه:", "Tap a page thumbnail to focus on it:"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(session.previews, key = { it.pageNumber }) { pv ->
                                    val selectedList = remember(pageRangeInput, session.totalPages) {
                                        NumeralFormatter.parsePageRange(pageRangeInput, session.totalPages)
                                    }
                                    val isSelected = pv.pageNumber in selectedList
                                    Card(
                                        modifier = Modifier
                                            .width(74.dp)
                                            .clickable {
                                                pageRangeInput = pv.pageNumber.toString()
                                            },
                                        border = BorderStroke(
                                            width = if (isSelected) 2.dp else 1.dp,
                                            color = if (isSelected) ext.gold else ext.cardBorder,
                                        ),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            if (pv.thumbnail != null) {
                                                Image(
                                                    bitmap = pv.thumbnail.asImageBitmap(),
                                                    contentDescription = pv.label,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(78.dp)
                                                        .clip(RoundedCornerShape(4.dp)),
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier.fillMaxWidth().height(78.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(Icons.Outlined.Description, contentDescription = null)
                                                }
                                            }
                                            Text(
                                                text = "ص ${pv.pageNumber}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Extraction Configuration (Pages, Focus Ideas, Types, Language, Numerals)
        if (state.session != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(tr("تحديد الصفحات والأفكار ونوع الأسئلة", "Pages, Focus Ideas & Question Format"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = pageRangeInput,
                                onValueChange = { pageRangeInput = it },
                                label = { Text(tr("الصفحات (مثل: الكل أو 1-3, 5)", "Pages (ALL or 1-3, 5)")) },
                                singleLine = true,
                                modifier = Modifier.weight(1.4f).testTag("book_page_range_input"),
                            )
                            OutlinedTextField(
                                value = questionsPerPage,
                                onValueChange = { questionsPerPage = it.filter(Char::isDigit) },
                                label = { Text(tr("سؤال/صفحة", "Q/page")) },
                                singleLine = true,
                                modifier = Modifier.weight(0.7f),
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AssistChip(onClick = { pageRangeInput = "الكل" }, label = { Text(tr("كل الصفحات", "All Pages")) })
                            AssistChip(onClick = { pageRangeInput = "1" }, label = { Text(tr("صفحة 1", "Page 1")) })
                            AssistChip(
                                onClick = {
                                    val maxP = (state.session?.totalPages ?: 1).coerceAtMost(3)
                                    pageRangeInput = if (maxP <= 1) "1" else "1-$maxP"
                                },
                                label = { Text(tr("أول 3 صفحات", "First 3")) },
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text(tr("المادة", "Subject")) }, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = gradeLevel, onValueChange = { gradeLevel = it }, label = { Text(tr("الصف", "Grade")) }, modifier = Modifier.weight(1f))
                        }

                        OutlinedTextField(
                            value = focusIdeas,
                            onValueChange = { focusIdeas = it },
                            label = { Text(tr("الأفكار المطلوب التركيز عليها (اختياري)", "Focus Ideas / Topics (Optional)")) },
                            placeholder = { Text(tr("مثال: ركز على الرسومات البيانية وقانون أوم والمسائل التطبيقية", "e.g., focus on diagrams, formulas & core definitions")) },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth().testTag("book_focus_ideas_input"),
                        )

                        Text(tr("نوع الأسئلة المستخرجة:", "Question Types to Extract:"), style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            BOOK_EXTRACTION_TYPES.forEach { t ->
                                val active = t in selectedTypes
                                FilterChip(
                                    selected = active,
                                    onClick = {
                                        selectedTypes = if (active && selectedTypes.size > 1) selectedTypes - t else selectedTypes + t
                                    },
                                    label = { Text(t, style = MaterialTheme.typography.labelSmall) },
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = customTypeInput,
                                onValueChange = { customTypeInput = it },
                                label = { Text(tr("أو أضف نوعاً مخصصاً (مثل: مقارنة، خريطة ذهنية)", "Custom type")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            FilledTonalButton(
                                onClick = {
                                    val clean = customTypeInput.trim()
                                    if (clean.isNotEmpty()) {
                                        selectedTypes = selectedTypes + clean
                                        customTypeInput = ""
                                    }
                                },
                                enabled = customTypeInput.isNotBlank(),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(tr("إضافة", "Add"))
                            }
                        }

                        Text(tr("لغة الأسئلة:", "Question Language:"), style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            QuestionLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = questionLanguage == lang.code,
                                    onClick = { questionLanguage = lang.code },
                                    label = {
                                        Text(
                                            when (lang) {
                                                QuestionLanguage.AR -> "العربية"
                                                QuestionLanguage.EN -> "English"
                                                QuestionLanguage.FR -> "Français"
                                                QuestionLanguage.BILINGUAL -> "ثنائي"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    },
                                )
                            }
                        }

                        Text(tr("لغة الأرقام:", "Numeral Style:"), style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumeralStyle.entries.forEach { style ->
                                FilterChip(
                                    selected = numeralStyle == style.code,
                                    onClick = { numeralStyle = style.code },
                                    label = { Text(style.labelAr) },
                                )
                            }
                        }

                        val extracting = state.progress as? BookExtractionProgress.Extracting
                        if (extracting != null) {
                            LinearProgressIndicator(
                                progress = {
                                    if (extracting.totalSteps > 0) extracting.currentStep.toFloat() / extracting.totalSteps.toFloat()
                                    else 0.3f
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = tr(
                                    "جارٍ فحص صفحة ${extracting.activePageNumber} (${extracting.currentStep} من ${extracting.totalSteps})...",
                                    "Scanning page ${extracting.activePageNumber} (${extracting.currentStep}/${extracting.totalSteps})...",
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.academicBlue,
                            )
                        }

                        if (state.progress is BookExtractionProgress.Error) {
                            Text(
                                text = (state.progress as BookExtractionProgress.Error).message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }

                        Button(
                            onClick = {
                                viewModel.runBookQuestionExtraction(
                                    pageRangeInput = pageRangeInput,
                                    focusIdeas = focusIdeas,
                                    subject = subject,
                                    gradeLevel = gradeLevel,
                                    questionTypes = selectedTypes.toList(),
                                    questionLanguage = questionLanguage,
                                    numeralStyle = numeralStyle,
                                    questionsPerPage = questionsPerPage.toIntOrNull() ?: 3,
                                )
                            },
                            enabled = !isAiBlocked && state.progress !is BookExtractionProgress.Extracting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("start_book_extraction_button"),
                        ) {
                            Icon(Icons.Filled.DocumentScanner, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(tr("فحص الصفحات واستخراج الأسئلة", "Scan Pages & Extract Questions"))
                        }
                    }
                }
            }
        }

        // 3. Page-by-page Extracted Questions & Teacher Approval ("موافق" / "غير موافق")
        groupedByPage.forEach { (pageNum, itemsForPage) ->
            item(key = "page_header_$pageNum") {
                Surface(
                    color = ext.academicBlueContainer,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("أسئلة صفحة $pageNum (${itemsForPage.size})", "Page $pageNum Questions (${itemsForPage.size})"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = ext.academicBlue,
                            )
                            Text(
                                text = tr(
                                    "موافق: ${itemsForPage.count { it.status == ExtractionApprovalStatus.APPROVED }} • مرفوض: ${itemsForPage.count { it.status == ExtractionApprovalStatus.REJECTED }}",
                                    "Approved: ${itemsForPage.count { it.status == ExtractionApprovalStatus.APPROVED }}",
                                ),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = { focusPageDialogNumber = pageNum },
                                enabled = !isAiBlocked,
                                modifier = Modifier.testTag("refocus_page_$pageNum"),
                            ) {
                                Text(tr("تركيز إضافي", "Re-focus"))
                            }
                            FilledTonalButton(
                                onClick = { viewModel.approveAllBookQuestionsOnPage(pageNum) },
                                modifier = Modifier.testTag("approve_all_page_$pageNum"),
                            ) {
                                Text(tr("موافقة الكل", "Approve All"))
                            }
                        }
                    }
                }
            }

            items(itemsForPage, key = { it.question.tempId }) { item ->
                val q = item.question
                val cardBorderColor = when (item.status) {
                    ExtractionApprovalStatus.APPROVED -> ext.success
                    ExtractionApprovalStatus.REJECTED -> MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                    ExtractionApprovalStatus.PENDING -> ext.cardBorder
                }
                val cardBg = when (item.status) {
                    ExtractionApprovalStatus.APPROVED -> ext.successContainer.copy(alpha = 0.25f)
                    ExtractionApprovalStatus.REJECTED -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    ExtractionApprovalStatus.PENDING -> MaterialTheme.colorScheme.surface
                }
                val numEnum = NumeralStyle.fromCode(numeralStyle)
                val langEnum = QuestionLanguage.fromCode(questionLanguage)

                Card(
                    modifier = Modifier.fillMaxWidth().testTag("extracted_q_${q.tempId}"),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    border = BorderStroke(1.3.dp, cardBorderColor),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            StatusBadge(q.type, ext.goldContainer, ext.onGoldContainer)
                            if (q.hasDiagramContext) {
                                StatusBadge(tr("مرتبط برسمة/شكل", "Diagram"), ext.academicBlueContainer, ext.academicBlue)
                            }
                            StatusBadge("${NumeralFormatter.formatScore(q.points, numEnum)} ع", ext.statMintBg, ext.success)
                        }

                        if (q.focusIdea.isNotBlank()) {
                            Text(
                                text = tr("الفكرة المستهدفة: ${q.focusIdea}", "Focus: ${q.focusIdea}"),
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.academicBlue,
                            )
                        }

                        Text(
                            text = NumeralFormatter.format(q.text, numEnum),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )

                        if (q.options.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                q.options.forEachIndexed { oIdx, opt ->
                                    Text(
                                        text = "   ${NumeralFormatter.optionPrefix(oIdx, langEnum)}) ${NumeralFormatter.format(opt, numEnum)}",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }

                        if (q.correctAnswer.isNotBlank()) {
                            Text(
                                text = "✓ ${NumeralFormatter.format(q.correctAnswer, numEnum)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.success,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { viewModel.setBookQuestionApproval(q.tempId, ExtractionApprovalStatus.APPROVED) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (item.status == ExtractionApprovalStatus.APPROVED) ext.success else MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("approve_q_${q.tempId}"),
                            ) {
                                Icon(Icons.Filled.ThumbUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr("موافق", "Approve"), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { viewModel.setBookQuestionApproval(q.tempId, ExtractionApprovalStatus.REJECTED) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("reject_q_${q.tempId}"),
                            ) {
                                Icon(Icons.Outlined.ThumbDown, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr("غير موافق", "Reject"), maxLines = 1)
                            }
                            IconButton(
                                onClick = { editingItem = item },
                                modifier = Modifier.size(48.dp).testTag("edit_q_${q.tempId}"),
                            ) {
                                Icon(Icons.Outlined.Edit, contentDescription = tr("تعديل السؤال", "Edit question"))
                            }
                        }
                    }
                }
            }
        }

        // 4. Final Action Bar: Save Approved to Bank / Build Full Exam Paper
        if (approvedCount > 0) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.5.dp, ext.gold),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = tr("الأسئلة الموافَق عليها جاهزة ($approvedCount سؤال)", "Approved Questions Ready ($approvedCount)"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = ext.gold,
                        )
                        if (selectedTemplate != null) {
                            Text(
                                text = tr("سيتم تطبيق قالب: ${selectedTemplate.name}", "Applying template: ${selectedTemplate.name}"),
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.academicBlue,
                            )
                        }
                        OutlinedTextField(
                            value = examTitleInput,
                            onValueChange = { examTitleInput = it },
                            label = { Text(tr("عنوان الامتحان النهائي (اختياري)", "Final Exam Title (Optional)")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { viewModel.saveApprovedBookQuestionsToBank(subject, gradeLevel) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("save_approved_to_bank_button"),
                            ) {
                                Text(tr("حفظ في بنك الأسئلة", "Save to Bank"), maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    viewModel.buildExamFromApprovedBookQuestions(
                                        title = examTitleInput,
                                        subject = subject,
                                        gradeLevel = gradeLevel,
                                        durationMinutes = prefs.defaultExamDurationMin,
                                        template = selectedTemplate,
                                        questionLanguage = questionLanguage,
                                        numeralStyle = numeralStyle,
                                        onDone = onExamBuiltFromExtracted,
                                    )
                                },
                                modifier = Modifier
                                    .weight(1.2f)
                                    .heightIn(min = 48.dp)
                                    .testTag("build_exam_from_approved_button"),
                            ) {
                                Text(tr("صناعة الامتحان الآن", "Build Exam Now"), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    // Re-focus on specific page dialog
    focusPageDialogNumber?.let { pNum ->
        var extraFocus by remember(pNum) { mutableStateOf(focusIdeas) }
        AlertDialog(
            onDismissRequest = { focusPageDialogNumber = null },
            title = { Text(tr("التركيز على صفحة $pNum", "Focus on Page $pNum")) },
            text = {
                OutlinedTextField(
                    value = extraFocus,
                    onValueChange = { extraFocus = it },
                    label = { Text(tr("الأفكار المطلوب استخراج أسئلة منها في هذه الصفحة", "Specific ideas to focus on")) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.regenerateQuestionsForBookPage(
                        pageNumber = pNum,
                        customFocusIdea = extraFocus,
                        subject = subject,
                        gradeLevel = gradeLevel,
                        questionTypes = selectedTypes.toList(),
                        questionLanguage = questionLanguage,
                        numeralStyle = numeralStyle,
                        questionsPerPage = questionsPerPage.toIntOrNull() ?: 3,
                    )
                    focusPageDialogNumber = null
                }) {
                    Text(tr("استخراج من هذه الصفحة", "Extract Page"))
                }
            },
            dismissButton = {
                TextButton(onClick = { focusPageDialogNumber = null }) {
                    Text(tr("إلغاء", "Cancel"))
                }
            },
        )
    }

    // Edit extracted question dialog
    editingItem?.let { target ->
        var qText by remember(target) { mutableStateOf(target.question.text) }
        var qAnswer by remember(target) { mutableStateOf(target.question.correctAnswer) }
        var qType by remember(target) { mutableStateOf(target.question.type) }
        var qPoints by remember(target) { mutableStateOf(target.question.points.toString()) }

        AlertDialog(
            onDismissRequest = { editingItem = null },
            title = { Text(tr("تعديل السؤال المستخرج", "Edit Extracted Question")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = qType, onValueChange = { qType = it }, label = { Text(tr("النوع", "Type")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = qPoints, onValueChange = { qPoints = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(tr("الدرجة", "Points")) }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = qText, onValueChange = { qText = it }, label = { Text(tr("نص السؤال", "Question")) }, minLines = 3, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = qAnswer, onValueChange = { qAnswer = it }, label = { Text(tr("الإجابة النموذجية", "Answer")) }, minLines = 2, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateBookQuestion(
                        tempId = target.question.tempId,
                        newText = qText,
                        newAnswer = qAnswer,
                        newType = qType,
                        newPoints = qPoints.toDoubleOrNull() ?: 2.0,
                    )
                    editingItem = null
                }) {
                    Text(tr("حفظ التعديل", "Save"))
                }
            },
            dismissButton = {
                TextButton(onClick = { editingItem = null }) {
                    Text(tr("إلغاء", "Cancel"))
                }
            },
        )
    }
}
