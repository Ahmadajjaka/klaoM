package com.example.feature.exams

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ExamGenState
import com.example.MoallemViewModel
import com.example.core.NumeralFormatter
import com.example.core.NumeralStyle
import com.example.core.PrintableDocumentPayload
import com.example.core.QuestionLanguage
import com.example.database.ExamPaperEntity
import com.example.database.ExamTemplateEntity
import com.example.database.QuestionBankEntity
import com.example.designsystem.*
import com.example.ui.theme.LocalMoallemColors
import org.json.JSONArray
import org.json.JSONObject

private val ALL_QUESTION_TYPES = listOf(
    "اختيار من متعدد",
    "صح أو خطأ",
    "أكمل الفراغ",
    "وصل بين العمودين",
    "أسئلة قصيرة",
    "أسئلة مقالية",
    "مسائل حسابية",
    "تحليل نصوص",
    "ترتيب خطوات",
    "تفسير رسوم وصور تعليمية",
)

@Composable
fun ExamLabScreen(
    viewModel: MoallemViewModel,
    onOpenAiGrading: () -> Unit,
    onOpenGroqModels: () -> Unit = {},
) {
    val templates by viewModel.examTemplates.collectAsStateWithLifecycle()
    var selectedTemplate by remember { mutableStateOf<ExamTemplateEntity?>(null) }
    var activeTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        tr("إنشاء امتحان", "Exam Builder"),
        tr("استخراج من كتاب / PDF", "Book / PDF"),
        tr("القوالب والتعلّم", "Templates"),
        tr("الامتحانات والمعاينة", "Saved & Preview"),
        tr("بنك الأسئلة", "Question Bank"),
    )

    Scaffold(
        topBar = {
            MoallemTopBar(
                title = tr("مختبر الامتحانات وبنك الأسئلة", "Exam Lab & Question Bank"),
                subtitle = tr("قوالب ذكية • استخراج من الكتب • لغة وأرقام مرنة", "Smart Templates • Book Extraction • Custom Numerals"),
                actions = {
                    TextButton(
                        onClick = onOpenAiGrading,
                        colors = ButtonDefaults.textButtonColors(contentColor = com.example.ui.theme.ChampagneGoldBright),
                        modifier = Modifier.testTag("open_ai_grading_from_exams"),
                    ) {
                        Icon(Icons.Outlined.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("التصحيح الذكي", "AI Grading"))
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            ScrollableTabRow(
                selectedTabIndex = activeTab,
                edgePadding = 12.dp,
            ) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        text = { Text(label, maxLines = 1) },
                        modifier = Modifier.testTag("exam_tab_$idx"),
                    )
                }
            }
            when (activeTab) {
                0 -> ExamBuilderTab(
                    viewModel = viewModel,
                    templates = templates,
                    selectedTemplate = selectedTemplate,
                    onSelectTemplate = { selectedTemplate = it },
                    onOpenTemplateLibrary = { activeTab = 2 },
                    onExamCreated = { activeTab = 3 },
                    onOpenQuestionBank = { activeTab = 4 },
                    onOpenGroqModels = onOpenGroqModels,
                )
                1 -> BookPdfExtractorTab(
                    viewModel = viewModel,
                    selectedTemplate = selectedTemplate,
                    onExamBuiltFromExtracted = { activeTab = 3 },
                )
                2 -> TemplateLibraryTab(
                    viewModel = viewModel,
                    onUseTemplateInBuilder = { tpl ->
                        selectedTemplate = tpl
                        activeTab = 0
                        viewModel.showToast("تم اختيار القالب: ${tpl.name}")
                    },
                )
                3 -> SavedExamsAndPreviewTab(viewModel = viewModel)
                4 -> QuestionBankTab(
                    viewModel = viewModel,
                    selectedTemplate = selectedTemplate,
                    onExamBuiltFromBank = { activeTab = 3 },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExamBuilderTab(
    viewModel: MoallemViewModel,
    templates: List<ExamTemplateEntity>,
    selectedTemplate: ExamTemplateEntity?,
    onSelectTemplate: (ExamTemplateEntity?) -> Unit,
    onOpenTemplateLibrary: () -> Unit,
    onExamCreated: () -> Unit,
    onOpenQuestionBank: () -> Unit,
    onOpenGroqModels: () -> Unit,
) {
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val genState by viewModel.examGenState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val isAiBlocked by viewModel.isAiBlockedForCurrentUser.collectAsStateWithLifecycle()
    val aiConfig by viewModel.aiConfig.collectAsStateWithLifecycle()
    val ext = LocalMoallemColors.current

    var country by remember(profile) { mutableStateOf(profile?.country?.ifBlank { "سوريا" } ?: "سوريا") }
    var curriculum by remember(profile) { mutableStateOf(profile?.defaultCurriculum?.ifBlank { "المنهاج السوري الرسمي" } ?: "المنهاج السوري الرسمي") }
    var stage by remember { mutableStateOf("المرحلة الإعدادية") }
    var grade by remember { mutableStateOf("الصف التاسع") }
    var subject by remember { mutableStateOf("الرياضيات") }
    var unitOrLesson by remember { mutableStateOf("المعادلات والمتراجحات") }
    var questionCount by remember { mutableStateOf("6") }
    var totalScore by remember { mutableStateOf("40") }
    var duration by remember(prefs) { mutableStateOf(prefs.defaultExamDurationMin.toString()) }
    var difficulty by remember { mutableStateOf("متوسط") }
    var objectives by remember { mutableStateOf("قياس الفهم والتطبيق وحل المسائل") }
    var selectedTypes by remember { mutableStateOf(setOf("اختيار من متعدد", "صح أو خطأ", "أسئلة قصيرة", "مسائل حسابية")) }
    var questionLanguage by remember(prefs.defaultQuestionLanguage) { mutableStateOf(prefs.defaultQuestionLanguage) }
    var numeralStyle by remember(prefs.defaultNumeralStyle) { mutableStateOf(prefs.defaultNumeralStyle) }
    var saveToBank by remember { mutableStateOf(true) }

    LaunchedEffect(selectedTemplate) {
        if (selectedTemplate != null) {
            questionLanguage = selectedTemplate.questionLanguage
            numeralStyle = selectedTemplate.numeralStyle
            val tplTypes = selectedTemplate.questionTypesCsv
                .split(",", "،")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (tplTypes.isNotEmpty()) {
                selectedTypes = tplTypes.toSet()
            }
        }
    }

    LaunchedEffect(genState) {
        if (genState is ExamGenState.Success) {
            viewModel.resetExamGenState()
            onExamCreated()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (isAiBlocked) {
            AiBlockedBanner(supportContact = aiConfig.effectiveWhatsAppContact())
        }
        SectionHeader(title = tr("مواصفات الورقة الامتحانية", "Exam Specification"))

        // Template & AI Blueprint selector
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, ext.gold.copy(alpha = 0.6f)),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("القالب والأسلوب الهيكلي", "Exam Template & Style"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    TextButton(onClick = onOpenTemplateLibrary, modifier = Modifier.testTag("builder_open_templates_btn")) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("رفع نموذج للتعلّم", "Learn from Sample"))
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedTemplate == null,
                            onClick = { onSelectTemplate(null) },
                            label = { Text(tr("تلقائي بدون قالب", "Standard")) },
                        )
                    }
                    items(templates, key = { it.id }) { tpl ->
                        FilterChip(
                            selected = selectedTemplate?.id == tpl.id,
                            onClick = { onSelectTemplate(tpl) },
                            label = { Text(tpl.name, maxLines = 1) },
                        )
                    }
                }
                selectedTemplate?.let { tpl ->
                    Text(
                        text = "✓ ${tpl.name}: ${tpl.blueprintPrompt}",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.academicBlue,
                        maxLines = 2,
                    )
                }
            }
        }

        // Language & Numeral selectors for this exam
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("لغة الأسئلة ونظام الأرقام لهذا الامتحان", "Question Language & Numerals"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    QuestionLanguage.entries.forEach { lang ->
                        val shortLabel = when (lang) {
                            QuestionLanguage.AR -> "العربية"
                            QuestionLanguage.EN -> "English"
                            QuestionLanguage.FR -> "Français"
                            QuestionLanguage.BILINGUAL -> "ثنائي"
                        }
                        FilterChip(
                            selected = questionLanguage == lang.code,
                            onClick = { questionLanguage = lang.code },
                            label = { Text(shortLabel, maxLines = 1) },
                            modifier = Modifier.weight(1f).testTag("builder_q_lang_${lang.code.lowercase()}"),
                        )
                    }
                }
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    NumeralStyle.entries.forEachIndexed { idx, style ->
                        SegmentedButton(
                            selected = numeralStyle == style.code,
                            onClick = { numeralStyle = style.code },
                            shape = SegmentedButtonDefaults.itemShape(idx, NumeralStyle.entries.size),
                            modifier = Modifier.testTag("builder_numeral_${style.code.lowercase()}"),
                        ) { Text(tr(style.labelAr, style.labelEn), maxLines = 1) }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = country, onValueChange = { country = it }, label = { Text(tr("الدولة", "Country")) }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = curriculum, onValueChange = { curriculum = it }, label = { Text(tr("المنهاج", "Curriculum")) }, modifier = Modifier.weight(1.3f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = stage, onValueChange = { stage = it }, label = { Text(tr("المرحلة", "Stage")) }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = grade, onValueChange = { grade = it }, label = { Text(tr("الصف", "Grade")) }, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text(tr("المادة *", "Subject *")) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = unitOrLesson, onValueChange = { unitOrLesson = it }, label = { Text(tr("الوحدة أو الدرس *", "Unit / Lesson *")) }, modifier = Modifier.fillMaxWidth())

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = questionCount, onValueChange = { questionCount = it.filter(Char::isDigit) }, label = { Text(tr("عدد الأسئلة", "Questions")) }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = totalScore, onValueChange = { totalScore = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(tr("الدرجة الكلية", "Total Score")) }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = duration, onValueChange = { duration = it.filter(Char::isDigit) }, label = { Text(tr("المدة (د)", "Minutes")) }, modifier = Modifier.weight(1f))
        }

        Text(tr("مستوى الصعوبة", "Difficulty"), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("سهل", "متوسط", "متقدم", "متدرج شامل").forEach { lvl ->
                FilterChip(selected = difficulty == lvl, onClick = { difficulty = lvl }, label = { Text(lvl) })
            }
        }

        Text(tr("أنواع الأسئلة (اختر من 10 أنماط)", "Question Types (10 formats)"), style = MaterialTheme.typography.labelLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ALL_QUESTION_TYPES.forEach { t ->
                val checked = t in selectedTypes
                FilterChip(
                    selected = checked,
                    onClick = {
                        selectedTypes = if (checked && selectedTypes.size > 1) selectedTypes - t else selectedTypes + t
                    },
                    label = { Text(t, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }

        OutlinedTextField(
            value = objectives,
            onValueChange = { objectives = it },
            label = { Text(tr("أهداف التعلم المستهدفة", "Learning Objectives")) },
            modifier = Modifier.fillMaxWidth(),
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = saveToBank, onCheckedChange = { saveToBank = it })
            Text(tr("حفظ الأسئلة المولدة تلقائياً في بنك الأسئلة لإعادة استخدامها", "Auto-save questions to Question Bank"))
        }

        if (genState is ExamGenState.Error) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = (genState as ExamGenState.Error).message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onOpenQuestionBank,
                            modifier = Modifier.weight(1f).testTag("exam_error_open_bank_button"),
                        ) {
                            Text(tr("من بنك الأسئلة", "Use Question Bank"), maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = onOpenGroqModels,
                            modifier = Modifier.weight(1f).testTag("exam_error_open_gateway_button"),
                        ) {
                            Text(tr("فحص الخادم", "Check Gateway"), maxLines = 1)
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                if (subject.isBlank() || unitOrLesson.isBlank()) {
                    viewModel.showToast("أدخل المادة والدرس أولاً")
                    return@Button
                }
                viewModel.generateExamWithAi(
                    classId = 0L,
                    country = country,
                    curriculum = curriculum,
                    stage = stage,
                    grade = grade,
                    subject = subject,
                    unitOrLesson = unitOrLesson,
                    questionCount = (questionCount.toIntOrNull() ?: 6).coerceIn(2, 20),
                    totalScore = (totalScore.toDoubleOrNull() ?: 40.0).coerceAtLeast(5.0),
                    durationMinutes = (duration.toIntOrNull() ?: 60).coerceIn(10, 240),
                    difficulty = difficulty,
                    selectedTypes = selectedTypes.toList(),
                    learningObjectives = objectives,
                    saveToQuestionBank = saveToBank,
                    questionLanguage = questionLanguage,
                    numeralStyle = numeralStyle,
                    template = selectedTemplate,
                )
            },
            enabled = !isAiBlocked && genState !is ExamGenState.Generating,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("generate_exam_button"),
        ) {
            if (genState is ExamGenState.Generating) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(tr("جارٍ توليد الامتحان ونسخ A/B/C وسلّم التصحيح...", "Generating Exam, A/B/C & Rubric..."))
            } else {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(tr("توليد الامتحان بالذكاء الاصطناعي", "Generate Exam with AI"))
            }
        }
    }
}

@Composable
private fun SavedExamsAndPreviewTab(viewModel: MoallemViewModel) {
    val exams by viewModel.exams.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ext = LocalMoallemColors.current

    var selectedExam by remember { mutableStateOf<ExamPaperEntity?>(null) }
    var activeVariant by remember { mutableStateOf("A") }
    var showAnswerKey by remember { mutableStateOf(false) }

    if (selectedExam != null) {
        val exam = selectedExam!!
        var previewNumeralStyle by remember(exam.id) { mutableStateOf(exam.numeralStyle) }
        val qLang = remember(exam.questionLanguage) { QuestionLanguage.fromCode(exam.questionLanguage) }
        val numEnum = remember(previewNumeralStyle) { NumeralStyle.fromCode(previewNumeralStyle) }

        val questionsList = remember(exam.questionsJson) { parseQuestionsJson(exam.questionsJson) }
        val orderedQuestions = remember(questionsList, activeVariant) {
            when (activeVariant) {
                "B" -> questionsList.reversed()
                "C" -> if (questionsList.size > 2) questionsList.drop(questionsList.size / 2) + questionsList.take(questionsList.size / 2) else questionsList
                else -> questionsList
            }
        }

        val formattedPaperBody = remember(orderedQuestions, showAnswerKey, activeVariant, exam, previewNumeralStyle) {
            val raw = buildString {
                if (qLang == QuestionLanguage.EN) {
                    appendLine("Subject: ${exam.subject}   |   Grade: ${exam.gradeLevel}   |   Duration: ${exam.durationMinutes} min   |   Total: ${exam.totalScore.toInt()} pts   |   Form: $activeVariant")
                } else if (qLang == QuestionLanguage.FR) {
                    appendLine("Matière : ${exam.subject}   |   Classe : ${exam.gradeLevel}   |   Durée : ${exam.durationMinutes} min   |   Barème : ${exam.totalScore.toInt()}   |   Modèle : $activeVariant")
                } else {
                    appendLine("المادة: ${exam.subject}   |   الصف: ${exam.gradeLevel}   |   المدة: ${exam.durationMinutes} دقيقة   |   الدرجة: ${exam.totalScore.toInt()}   |   النموذج: $activeVariant")
                }
                appendLine("────────────────────────────────")
                orderedQuestions.forEachIndexed { idx, q ->
                    val qHeading = when (qLang) {
                        QuestionLanguage.EN -> "Question ${idx + 1} (${q.optDouble("points", 2.0)} pts) [${q.optString("type")}]:"
                        QuestionLanguage.FR -> "Question ${idx + 1} (${q.optDouble("points", 2.0)} pts) [${q.optString("type")}] :"
                        else -> "السؤال ${idx + 1} (${q.optDouble("points", 2.0)} علامة) [${q.optString("type")}]:"
                    }
                    appendLine(qHeading)
                    appendLine(q.optString("text"))
                    val opts = q.optJSONArray("options")
                    if (opts != null && opts.length() > 0) {
                        for (i in 0 until opts.length()) {
                            appendLine("   ${NumeralFormatter.optionPrefix(i, qLang)}) ${opts.getString(i)}")
                        }
                    }
                    if (showAnswerKey) {
                        val ansLabel = if (qLang.isRtl) "الإجابة النموذجية" else "Answer Key"
                        val rubLabel = if (qLang.isRtl) "سلّم التصحيح" else "Rubric"
                        appendLine("   ✓ $ansLabel: ${q.optString("correctAnswer")}")
                        appendLine("   ★ $rubLabel: ${q.optString("rubric")}")
                    }
                    appendLine()
                }
            }
            NumeralFormatter.format(raw, numEnum)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { selectedExam = null }) {
                    Text(tr("← كل الامتحانات", "← All Exams"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("A", "B", "C").forEach { v ->
                        FilterChip(selected = activeVariant == v, onClick = { activeVariant = v }, label = { Text("نموذج $v") })
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Switch(checked = showAnswerKey, onCheckedChange = { showAnswerKey = it })
                    Spacer(Modifier.width(8.dp))
                    Text(tr("نموذج الإجابة والسلم", "Answer Key & Rubric"), style = MaterialTheme.typography.bodySmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    NumeralStyle.entries.forEach { nStyle ->
                        FilterChip(
                            selected = previewNumeralStyle == nStyle.code,
                            onClick = { previewNumeralStyle = nStyle.code },
                            label = { Text(nStyle.sampleDigits, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }

            // Export Row: PDF, DOCX, Direct Print
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                val payload = PrintableDocumentPayload(
                    title = "${exam.title} (${if (qLang.isRtl) "نموذج" else "Form"} $activeVariant)${if (showAnswerKey) " — ${if (qLang.isRtl) "سلم التصحيح" else "Answer Key"}" else ""}",
                    schoolHeader = exam.schoolHeader.ifBlank { profile?.institution.orEmpty() },
                    teacherName = exam.teacherName.ifBlank { profile?.fullName.orEmpty() },
                    footerText = profile?.printFooter?.ifBlank { "مُعلِّم PRO" } ?: "مُعلِّم PRO",
                    bodyText = formattedPaperBody,
                    signatureImagePath = profile?.signaturePath.orEmpty(),
                    includeStudentMetaBox = !showAnswerKey,
                    questionLanguage = exam.questionLanguage,
                    numeralStyle = previewNumeralStyle,
                )
                Button(
                    onClick = {
                        val pdf = viewModel.container.exporter.exportToPdf(payload)
                        viewModel.container.exporter.shareFile(pdf, "application/pdf")
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("PDF") }
                OutlinedButton(
                    onClick = {
                        val docx = viewModel.container.exporter.exportToDocx(payload)
                        viewModel.container.exporter.shareFile(docx, "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("DOCX") }
                OutlinedButton(
                    onClick = {
                        val pdf = viewModel.container.exporter.exportToPdf(payload)
                        viewModel.container.exporter.printPdfFile(context, pdf, exam.title)
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("طباعة", "Print"))
                }
            }

            // Live Printable Paper Preview Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, ext.gold),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (exam.schoolHeader.isNotBlank()) {
                        Text(exam.schoolHeader, style = MaterialTheme.typography.labelLarge, color = ext.academicBlue)
                    }
                    if (exam.templateName.isNotBlank()) {
                        StatusBadge(exam.templateName, ext.goldContainer, ext.onGoldContainer)
                    }
                    Text(
                        NumeralFormatter.format("${exam.title} — نموذج $activeVariant", numEnum),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    if (!showAnswerKey) {
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), shape = MaterialTheme.shapes.small) {
                            Text(
                                text = if (qLang.isRtl) {
                                    "اسم الطالب: .......................   الشعبة: ........   التاريخ: ...../...../202."
                                } else {
                                    "Student Name: .......................   Class: ........   Date: ...../...../202."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.fillMaxWidth().padding(8.dp),
                            )
                        }
                    }
                    Text(formattedPaperBody, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        return
    }

    if (exams.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            LuxuryEmptyState(
                title = tr("لا توجد امتحانات محفوظة بعد", "No Saved Exams Yet"),
                subtitle = tr("ولّد امتحاناً بالذكاء الاصطناعي أو استخرجه من كتاب PDF أو ابنِهِ من بنك الأسئلة.", "Generate an exam with AI, extract from a PDF book, or assemble from your Question Bank."),
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(exams, key = { it.id }) { exam ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedExam = exam },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(exam.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("${exam.subject} • ${exam.gradeLevel} • ${exam.durationMinutes} د • ${exam.totalScore.toInt()} علامة", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusBadge("A / B / C", ext.goldContainer, ext.onGoldContainer)
                                StatusBadge(exam.questionLanguage, ext.academicBlueContainer, ext.academicBlue)
                                StatusBadge(NumeralStyle.fromCode(exam.numeralStyle).sampleDigits, ext.statMintBg, ext.success)
                            }
                        }
                        IconButton(onClick = { viewModel.deleteExam(exam.id) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = tr("حذف", "Delete"), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuestionBankTab(
    viewModel: MoallemViewModel,
    selectedTemplate: ExamTemplateEntity?,
    onExamBuiltFromBank: () -> Unit,
) {
    val questions by viewModel.questions.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val ext = LocalMoallemColors.current

    var query by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = remember(questions, query) {
        if (query.isBlank()) questions
        else questions.filter {
            it.questionText.contains(query, ignoreCase = true) ||
                it.subject.contains(query, ignoreCase = true) ||
                it.tagsCsv.contains(query, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(tr("بحث في بنك الأسئلة...", "Search question bank...")) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            FilledTonalIconButton(onClick = { showAddDialog = true }, modifier = Modifier.testTag("add_question_bank_btn")) {
                Icon(Icons.Filled.Add, contentDescription = tr("سؤال جديد", "New Question"))
            }
        }

        if (selectedIds.isNotEmpty()) {
            Button(
                onClick = {
                    val chosen = questions.filter { it.id in selectedIds }
                    viewModel.buildExamFromQuestionBank(
                        title = "امتحان مجمّع من بنك الأسئلة",
                        subject = chosen.firstOrNull()?.subject ?: "عام",
                        grade = chosen.firstOrNull()?.gradeLevel ?: "",
                        durationMinutes = prefs.defaultExamDurationMin,
                        selectedQuestions = chosen,
                        questionLanguage = prefs.defaultQuestionLanguage,
                        numeralStyle = prefs.defaultNumeralStyle,
                        template = selectedTemplate,
                    )
                    selectedIds = emptySet()
                    onExamBuiltFromBank()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(tr("توليد امتحان محلي من (${selectedIds.size}) سؤال محدد", "Build Offline Exam from ${selectedIds.size} Selected"))
            }
        }

        if (filtered.isEmpty()) {
            LuxuryEmptyState(
                title = tr("بنك الأسئلة فارغ حالياً", "Question Bank is Empty"),
                subtitle = tr("أضف أسئلتك يدوياً أو ولّد امتحاناً بالذكاء الاصطناعي لحفظ أسئلته هنا.", "Add manual questions or auto-save from AI Exam Builder."),
                actionLabel = tr("إضافة سؤال يدوي", "Add Manual Question"),
                onAction = { showAddDialog = true },
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.id }) { q ->
                    val checked = q.id in selectedIds
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, if (checked) ext.gold else ext.cardBorder.copy(alpha = 0.65f)),
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedIds = if (it) selectedIds + q.id else selectedIds - q.id
                                },
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(q.questionText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text("${q.subject} • ${q.questionType} • ${q.points} علامة", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (q.correctAnswer.isNotBlank()) {
                                    Text("الإجابة: ${q.correctAnswer}", style = MaterialTheme.typography.bodySmall, color = ext.success)
                                }
                            }
                            IconButton(onClick = { viewModel.saveQuestion(q.copy(isFavorite = !q.isFavorite)) }) {
                                Icon(
                                    imageVector = if (q.isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                    contentDescription = tr("مفضلة", "Favorite"),
                                    tint = if (q.isFavorite) ext.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var subject by remember { mutableStateOf("الرياضيات") }
        var grade by remember { mutableStateOf("التاسع") }
        var type by remember { mutableStateOf("اختيار من متعدد") }
        var points by remember { mutableStateOf("2") }
        var text by remember { mutableStateOf("") }
        var answer by remember { mutableStateOf("") }
        var rubric by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(tr("إضافة سؤال لبنك الأسئلة", "Add Question to Bank")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text(tr("المادة", "Subject")) }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = points, onValueChange = { points = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(tr("الدرجة", "Pts")) }, modifier = Modifier.weight(0.6f))
                    }
                    OutlinedTextField(value = grade, onValueChange = { grade = it }, label = { Text(tr("الصف", "Grade")) })
                    OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text(tr("نص السؤال *", "Question *")) })
                    OutlinedTextField(value = answer, onValueChange = { answer = it }, label = { Text(tr("الإجابة الصحيحة", "Correct Answer")) })
                    OutlinedTextField(value = rubric, onValueChange = { rubric = it }, label = { Text(tr("سلّم التصحيح", "Rubric")) })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (text.isNotBlank()) {
                        viewModel.saveQuestion(
                            QuestionBankEntity(
                                subject = subject.trim(),
                                gradeLevel = grade.trim(),
                                questionType = type,
                                points = points.toDoubleOrNull() ?: 2.0,
                                questionText = text.trim(),
                                correctAnswer = answer.trim(),
                                rubric = rubric.trim(),
                            )
                        )
                        showAddDialog = false
                    }
                }) { Text(tr("حفظ", "Save")) }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text(tr("إلغاء", "Cancel")) } },
        )
    }
}

private fun parseQuestionsJson(json: String): List<JSONObject> {
    return try {
        val arr = JSONArray(json)
        (0 until arr.length()).map { arr.getJSONObject(it) }
    } catch (_: Exception) {
        emptyList()
    }
}
