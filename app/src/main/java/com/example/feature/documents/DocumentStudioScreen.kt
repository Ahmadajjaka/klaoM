package com.example.feature.documents

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MoallemViewModel
import com.example.core.PrintableDocumentPayload
import com.example.database.DocumentItemEntity
import com.example.designsystem.*
import com.example.ui.theme.LocalMoallemColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class DocTemplateSpec(
    val code: String,
    val labelAr: String,
    val labelEn: String,
    val defaultTitle: String,
    val starterBody: String,
    val starterTable: String = "",
)

private val DOC_TEMPLATES = listOf(
    DocTemplateSpec(
        code = "WORKSHEET",
        labelAr = "ورقة عمل",
        labelEn = "Worksheet",
        defaultTitle = "ورقة عمل تدريبية",
        starterBody = "الهدف التعليمي:\n- تطبيق المفاهيم الأساسية للدرس.\n\nالتمرين الأول:\nأجب عن الأسئلة التالية بدقة:\n1) ...\n2) ...\n\nالتمرين الثاني (تفكير ناقد):\n...",
    ),
    DocTemplateSpec(
        code = "EXAM",
        labelAr = "ورقة امتحان",
        labelEn = "Exam Paper",
        defaultTitle = "اختبار فصلي",
        starterBody = "تعليمات الاختبار:\n- اقرأ الأسئلة بعناية قبل الإجابة.\n- الدرجة الكلية: 40 درجة • المدة: 60 دقيقة.\n\nالسؤال الأول (10 درجات):\n...\n\nالسؤال الثاني (15 درجة):\n...\n\nالسؤال الثالث (15 درجة):\n...",
    ),
    DocTemplateSpec(
        code = "LESSON_PLAN",
        labelAr = "خطة درس",
        labelEn = "Lesson Plan",
        defaultTitle = "خطة تحضير درس يومي",
        starterBody = "المادة / الصف:\nالأهداف السلوكية:\n1. أن يتعرف الطالب على ...\n2. أن يطبق الطالب ...\n\nالتمهيد (5 دقائق):\n...\n\nعرض الدرس والأنشطة (25 دقيقة):\n...\n\nالتقويم الختامي والواجب المنزلي (10 دقائق):\n...",
        starterTable = "المرحلة,الزمن,النشاط,أداة التقويم\nالتمهيد,5 د,سؤال تنشيطي,ملاحظة\nالعرض,25 د,شرح وتطبيق,ورقة عمل\nالتقويم,10 د,أسئلة ختامية,اختبار قصير",
    ),
    DocTemplateSpec(
        code = "REPORT",
        labelAr = "تقرير صف / طالب",
        labelEn = "Academic Report",
        defaultTitle = "تقرير متابعة أكاديمية",
        starterBody = "ملخص المستوى الدراسي:\n...\n\nنقاط القوة:\n- ...\n\nالتوصيات وخطة الدعم المقترحة:\n- ...",
        starterTable = "المعيار,التقييم,ملاحظات\nالتحصيل الدراسي,جيد جداً,\nالالتزام والواجبات,ممتاز,\nالحضور والانضباط,ممتاز,",
    ),
    DocTemplateSpec(
        code = "CERTIFICATE",
        labelAr = "شهادة تقدير",
        labelEn = "Certificate",
        defaultTitle = "شهادة شكر وتفوق",
        starterBody = "تتقدم إدارة المدرسة والمدرس بجزيل الشكر والتقدير إلى الطالب/ـة:\n[اكتب اسم الطالب هنا]\n\nوذلك لتميزه وتفوقه العلمي والتزامه الأخلاقي خلال الفصل الدراسي، متمنين له دوام النجاح والتفوق.",
    ),
    DocTemplateSpec(
        code = "SCHEDULE",
        labelAr = "جدول حصص",
        labelEn = "Timetable",
        defaultTitle = "الجدول الأسبوعي للحصص",
        starterBody = "ملاحظات تنظيمية للفصل الدراسي الحالي:",
        starterTable = "اليوم,الحصة 1,الحصة 2,الحصة 3,الحصة 4\nالأحد,,,,\nالاثنين,,,,\nالثلاثاء,,,,\nالأربعاء,,,,\nالخميس,,,,",
    ),
    DocTemplateSpec(
        code = "SUMMARY",
        labelAr = "ملخص وحدة",
        labelEn = "Unit Summary",
        defaultTitle = "ملخص مركز للوحدة الدراسية",
        starterBody = "أولاً: المفاهيم والمصطلحات الرئيسية:\n- ...\n\nثانياً: القواعد والقوانين الأساسية:\n- ...\n\nثالثاً: أمثلة محلولة وملاحظات هامة للامتحان:\n- ...",
    ),
    DocTemplateSpec(
        code = "FLYER",
        labelAr = "نشرة وإعلان",
        labelEn = "Parent Notice",
        defaultTitle = "نشرة توعوية لأولياء الأمور",
        starterBody = "السادة أولياء الأمور الكرام،\nتحية طيبة وبعد،\nنحيطكم علماً بمواعيد المراجعة والاختبارات القادمة ونرجو متابعة أبنائكم وفق الخطة المرفقة.",
    ),
    DocTemplateSpec(
        code = "MINISTRY_EXAM",
        labelAr = "نموذج وزاري رسمي",
        labelEn = "Ministry Exam Sheet",
        defaultTitle = "نموذج امتحان رسمي موحّد",
        starterBody = "الجمهورية العربية السورية — وزارة التربية\nالمدة: ساعتان   |   الدرجة الكلية: 100 درجة\n\nأولاً: اختر الإجابة الصحيحة (40 درجة):\n1) ...\n2) ...\n\nثانياً: أجب عن الأسئلة الآتية (30 درجة):\n...\n\nثالثاً: المسألة الشاملة (30 درجة):\n...",
    ),
    DocTemplateSpec(
        code = "UNIVERSITY_EXAM",
        labelAr = "ورقة امتحان جامعي",
        labelEn = "University Exam",
        defaultTitle = "الامتحان النهائي للمقرر الجامعي",
        starterBody = "القسم الأكاديمي: ...\nالمقرر: ...\n\nSection A — Multiple Choice (20 Marks):\n1. ...\n\nSection B — Analytical & Problem Solving (50 Marks):\n...",
    ),
    DocTemplateSpec(
        code = "QUICK_QUIZ",
        labelAr = "مذاكرة سريعة 15 د",
        labelEn = "Quick 15-Min Quiz",
        defaultTitle = "مذاكرة صفية سريعة",
        starterBody = "المدة: 15 دقيقة   |   العلامة: 20 درجة\n\nالسؤال 1 (اختياري): ...\nالسؤال 2 (صح أو خطأ): ...\nالسؤال 3 (تطبيقي قصير): ...",
    ),
    DocTemplateSpec(
        code = "LANGUAGE_EXAM",
        labelAr = "اختبار لغات أجنبية",
        labelEn = "Language Assessment",
        defaultTitle = "English / French Assessment",
        starterBody = "I. Reading Comprehension (10 pts):\nRead the passage carefully, then answer the questions below.\n\nII. Vocabulary & Grammar (15 pts):\nChoose the correct option (A, B, C, or D).\n\nIII. Guided Writing (15 pts):\nWrite a short paragraph about ...",
    ),
    DocTemplateSpec(
        code = "STEM_SHEET",
        labelAr = "ورقة مسائل ومعادلات",
        labelEn = "STEM Problem Set",
        defaultTitle = "تمارين ومسائل علمية",
        starterBody = "القوانين المساعدة:\nΔ = b² - 4ac   |   v = d / t   |   F = m × a\n\nالمسألة الأولى:\nمعطيات المسألة: ...\nالمطلوب:\n1) ...\n2) ...",
    ),
    DocTemplateSpec(
        code = "WEEKLY_FOLLOWUP",
        labelAr = "متابعة أسبوعية",
        labelEn = "Weekly Progress Card",
        defaultTitle = "بطاقة المتابعة الأسبوعية للطالب",
        starterBody = "ملاحظات المدرس الأسبوعية للأهل حول تقدم الطالب وسلوكه وأدائه في الواجبات:",
        starterTable = "اليوم,الحضور,المشاركة,الواجب,ملاحظة\nالأحد,,,,\nالاثنين,,,,\nالثلاثاء,,,,\nالأربعاء,,,,\nالخميس,,,,",
    ),
)

private val SCIENTIFIC_SYMBOLS = listOf(
    "∑", "∫", "√", "π", "∞", "≤", "≥", "≠", "≈", "±", "×", "÷",
    "Δ", "θ", "α", "β", "λ", "Ω", "°", "→", "⇌", "x²", "xⁿ", "H₂O", "CO₂",
)

@Composable
fun DocumentStudioScreen(
    viewModel: MoallemViewModel,
    onBack: () -> Unit,
) {
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ext = LocalMoallemColors.current

    var editingDoc by remember { mutableStateOf<DocumentItemEntity?>(null) }
    var docToDelete by remember { mutableStateOf<DocumentItemEntity?>(null) }

    if (editingDoc != null) {
        DocumentEditorView(
            initial = editingDoc!!,
            teacherName = profile?.fullName.orEmpty(),
            signaturePath = profile?.signaturePath.orEmpty(),
            questionLanguage = prefs.defaultQuestionLanguage,
            numeralStyle = prefs.defaultNumeralStyle,
            onBack = { editingDoc = null },
            onSave = { updated ->
                viewModel.saveDocument(updated)
                editingDoc = null
            },
            onExportPdf = { payload ->
                val file = viewModel.container.exportEngine.exportToPdf(payload)
                viewModel.container.exportEngine.shareFile(file, "application/pdf")
                viewModel.showToast("تم تصدير ملف PDF بنجاح")
            },
            onExportDocx = { payload ->
                val file = viewModel.container.exportEngine.exportToDocx(payload)
                viewModel.container.exportEngine.shareFile(
                    file,
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                )
                viewModel.showToast("تم تصدير ملف Word (.docx) بنجاح")
            },
            onExportXlsx = { title, rows ->
                val file = viewModel.container.exportEngine.exportToXlsx(title, rows)
                viewModel.container.exportEngine.shareFile(
                    file,
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                )
                viewModel.showToast("تم تصدير ملف Excel (.xlsx) بنجاح")
            },
            onExportCsv = { title, rows ->
                val file = viewModel.container.exportEngine.exportToCsv(title, rows)
                viewModel.container.exportEngine.shareFile(file, "text/csv")
                viewModel.showToast("تم تصدير ملف CSV بنجاح")
            },
            onPrintDirect = { payload ->
                val file = viewModel.container.exportEngine.exportToPdf(payload)
                viewModel.container.exportEngine.printPdfFile(context, file, payload.title)
            },
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        MoallemTopBar(
            title = tr("استوديو المستندات والطباعة", "Document & Print Studio"),
            subtitle = tr("إنشاء، تحرير، طباعة وتصدير PDF / Word / Excel / CSV", "Create, print & export PDF / DOCX / XLSX / CSV"),
            onBack = onBack,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SectionHeader(title = tr("اختر قالباً احترافياً للبدء", "Choose a Professional Template"))
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(DOC_TEMPLATES, key = { it.code }) { tpl ->
                        Card(
                            modifier = Modifier
                                .width(156.dp)
                                .clickable {
                                    editingDoc = DocumentItemEntity(
                                        title = tpl.defaultTitle,
                                        templateType = tpl.code,
                                        schoolHeader = profile?.printHeader?.ifBlank { profile?.institution.orEmpty() }.orEmpty(),
                                        footerText = profile?.printFooter?.ifBlank { "مُعلِّم PRO" }.orEmpty(),
                                        bodyText = tpl.starterBody,
                                        tableCsv = tpl.starterTable,
                                        includeSignature = true,
                                    )
                                }
                                .testTag("doc_template_${tpl.code.lowercase()}"),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ext.gold.copy(alpha = 0.55f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = templateIcon(tpl.code),
                                    contentDescription = tr(tpl.labelAr, tpl.labelEn),
                                    tint = ext.gold,
                                    modifier = Modifier.size(26.dp),
                                )
                                Text(
                                    text = tr(tpl.labelAr, tpl.labelEn),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = tr("إنشاء مستند جديد", "Create new"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = tr("مستنداتك المحفوظة (${documents.size})", "Saved Documents (${documents.size})"),
                )
            }

            if (documents.isEmpty()) {
                item {
                    LuxuryEmptyState(
                        title = tr("لا توجد مستندات محفوظة بعد", "No saved documents yet"),
                        subtitle = tr(
                            "اختر أحد القوالب الاحترافية أعلاه لإنشاء ورقة عمل أو امتحان أو شهادة تقدير وتصديرها فوراً.",
                            "Select a professional template above to author and export worksheets, exams, or certificates.",
                        ),
                        actionLabel = tr("إنشاء ورقة عمل الآن", "Create Worksheet"),
                        onAction = {
                            val tpl = DOC_TEMPLATES.first()
                            editingDoc = DocumentItemEntity(
                                title = tpl.defaultTitle,
                                templateType = tpl.code,
                                schoolHeader = profile?.printHeader?.ifBlank { profile?.institution.orEmpty() }.orEmpty(),
                                footerText = profile?.printFooter.orEmpty(),
                                bodyText = tpl.starterBody,
                            )
                        },
                    )
                }
            } else {
                items(documents, key = { it.id }) { doc ->
                    val dateStr = remember(doc.updatedAt) {
                        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(doc.updatedAt))
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingDoc = doc }
                            .testTag("saved_doc_${doc.id}"),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = templateIcon(doc.templateType),
                                contentDescription = null,
                                tint = ext.academicBlue,
                                modifier = Modifier.size(28.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = doc.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${templateLabel(doc.templateType)} • $dateStr",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = {
                                    val payload = doc.toPrintablePayload(
                                        teacherName = profile?.fullName.orEmpty(),
                                        signaturePath = if (doc.includeSignature) profile?.signaturePath.orEmpty() else "",
                                        questionLanguage = prefs.defaultQuestionLanguage,
                                        numeralStyle = prefs.defaultNumeralStyle,
                                    )
                                    val pdf = viewModel.container.exportEngine.exportToPdf(payload)
                                    viewModel.container.exportEngine.shareFile(pdf, "application/pdf")
                                },
                                modifier = Modifier.testTag("quick_pdf_doc_${doc.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PictureAsPdf,
                                    contentDescription = tr("تصدير PDF", "Export PDF"),
                                    tint = ext.gold,
                                )
                            }
                            IconButton(
                                onClick = { docToDelete = doc },
                                modifier = Modifier.testTag("delete_doc_${doc.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = tr("حذف المستند", "Delete document"),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    docToDelete?.let { target ->
        ConfirmDangerDialog(
            title = tr("حذف المستند", "Delete Document"),
            message = tr("هل تريد حذف المستند «${target.title}» نهائياً؟", "Delete '${target.title}' permanently?"),
            confirmLabel = tr("حذف", "Delete"),
            onConfirm = {
                viewModel.deleteDocument(target.id)
                docToDelete = null
            },
            onDismiss = { docToDelete = null },
        )
    }
}

@Composable
private fun DocumentEditorView(
    initial: DocumentItemEntity,
    teacherName: String,
    signaturePath: String,
    questionLanguage: String,
    numeralStyle: String,
    onBack: () -> Unit,
    onSave: (DocumentItemEntity) -> Unit,
    onExportPdf: (PrintableDocumentPayload) -> Unit,
    onExportDocx: (PrintableDocumentPayload) -> Unit,
    onExportXlsx: (String, List<List<String>>) -> Unit,
    onExportCsv: (String, List<List<String>>) -> Unit,
    onPrintDirect: (PrintableDocumentPayload) -> Unit,
) {
    val ext = LocalMoallemColors.current
    var title by remember(initial) { mutableStateOf(initial.title) }
    var schoolHeader by remember(initial) { mutableStateOf(initial.schoolHeader) }
    var bodyText by remember(initial) { mutableStateOf(initial.bodyText) }
    var equationsText by remember(initial) { mutableStateOf(initial.equationsText) }
    var tableCsv by remember(initial) { mutableStateOf(initial.tableCsv) }
    var footerText by remember(initial) { mutableStateOf(initial.footerText) }
    var includeSignature by remember(initial) { mutableStateOf(initial.includeSignature) }
    var includeStudentBox by remember(initial) {
        mutableStateOf(
            initial.templateType in setOf("EXAM", "WORKSHEET", "MINISTRY_EXAM", "UNIVERSITY_EXAM", "QUICK_QUIZ", "LANGUAGE_EXAM", "STEM_SHEET"),
        )
    }

    fun currentDoc(): DocumentItemEntity = initial.copy(
        title = title.ifBlank { "مستند تعليمي" },
        schoolHeader = schoolHeader,
        bodyText = bodyText,
        equationsText = equationsText,
        tableCsv = tableCsv,
        footerText = footerText,
        includeSignature = includeSignature,
    )

    fun buildPayload(): PrintableDocumentPayload = currentDoc().toPrintablePayload(
        teacherName = teacherName,
        signaturePath = if (includeSignature) signaturePath else "",
        includeStudentMetaBox = includeStudentBox,
        questionLanguage = if (initial.templateType == "LANGUAGE_EXAM") "EN" else questionLanguage,
        numeralStyle = numeralStyle,
    )

    fun buildSpreadsheetRows(): List<List<String>> {
        val parsed = parseCsvTable(tableCsv)
        if (parsed.isNotEmpty()) return parsed
        return listOf(listOf(title)) + bodyText.lines().filter { it.isNotBlank() }.map { listOf(it) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        MoallemTopBar(
            title = tr("محرر المستندات", "Document Editor"),
            subtitle = templateLabel(initial.templateType),
            onBack = onBack,
            actions = {
                TextButton(
                    onClick = { onSave(currentDoc()) },
                    modifier = Modifier.testTag("save_document_button"),
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("حفظ", "Save"), fontWeight = FontWeight.Bold)
                }
            },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Export & Print Action Bar
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ext.gold.copy(alpha = 0.5f)),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = tr("التصدير والطباعة الفورية", "Instant Export & Print"),
                        style = MaterialTheme.typography.labelLarge,
                        color = ext.gold,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { onExportPdf(buildPayload()) },
                            modifier = Modifier.testTag("export_doc_pdf_button"),
                        ) {
                            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("PDF")
                        }
                        FilledTonalButton(
                            onClick = { onExportDocx(buildPayload()) },
                            modifier = Modifier.testTag("export_doc_docx_button"),
                        ) {
                            Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("DOCX")
                        }
                        FilledTonalButton(
                            onClick = { onExportXlsx(title, buildSpreadsheetRows()) },
                            modifier = Modifier.testTag("export_doc_xlsx_button"),
                        ) {
                            Icon(Icons.Outlined.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("XLSX")
                        }
                        FilledTonalButton(
                            onClick = { onExportCsv(title, buildSpreadsheetRows()) },
                            modifier = Modifier.testTag("export_doc_csv_button"),
                        ) {
                            Icon(Icons.Outlined.GridOn, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("CSV")
                        }
                        Button(
                            onClick = { onPrintDirect(buildPayload()) },
                            modifier = Modifier.testTag("print_doc_button"),
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("طباعة", "Print"))
                        }
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(tr("عنوان المستند", "Document Title")) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("doc_title_input"),
            )

            OutlinedTextField(
                value = schoolHeader,
                onValueChange = { schoolHeader = it },
                label = { Text(tr("ترويسة المدرسة / الجامعة", "School / Institution Header")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = bodyText,
                onValueChange = { bodyText = it },
                label = { Text(tr("محتوى المستند", "Document Body")) },
                minLines = 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("doc_body_input"),
            )

            // Math & Scientific Symbols Quick Palette
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = tr("إدراج معادلات ورموز علمية ورياضية:", "Insert Math & Science Symbols:"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SCIENTIFIC_SYMBOLS.forEach { sym ->
                        AssistChip(
                            onClick = {
                                equationsText = if (equationsText.isBlank()) sym else "$equationsText $sym"
                            },
                            label = { Text(sym, fontWeight = FontWeight.Bold) },
                        )
                    }
                }
                OutlinedTextField(
                    value = equationsText,
                    onValueChange = { equationsText = it },
                    label = { Text(tr("قسم المعادلات والرموز العلمية (اختياري)", "Equations & Formulas Section (Optional)")) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OutlinedTextField(
                value = tableCsv,
                onValueChange = { tableCsv = it },
                label = { Text(tr("جدول مدمج (افصل الأعمدة بفاصلة , وكل صف بسطر)", "Embedded Table (CSV rows)")) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = footerText,
                onValueChange = { footerText = it },
                label = { Text(tr("تذييل الصفحة", "Page Footer")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.6f)),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(tr("إدراج مربع بيانات الطالب (الاسم / الصف / التاريخ)", "Include Student Info Header Box"), modifier = Modifier.weight(1f))
                        Switch(checked = includeStudentBox, onCheckedChange = { includeStudentBox = it })
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("تضمين توقيع المدرس", "Include Teacher Signature"))
                            if (signaturePath.isBlank()) {
                                Text(
                                    text = tr("ارسم توقيعك من شاشة ملف المدرس ليظهر هنا", "Draw your signature in Teacher Profile first"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(checked = includeSignature, onCheckedChange = { includeSignature = it })
                    }
                }
            }

            Button(
                onClick = { onSave(currentDoc()) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("doc_save_bottom_button"),
            ) {
                Icon(Icons.Filled.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(tr("حفظ المستند في الاستوديو", "Save Document to Studio"))
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun DocumentItemEntity.toPrintablePayload(
    teacherName: String,
    signaturePath: String,
    includeStudentMetaBox: Boolean = templateType in setOf("EXAM", "WORKSHEET", "MINISTRY_EXAM", "UNIVERSITY_EXAM", "QUICK_QUIZ", "LANGUAGE_EXAM", "STEM_SHEET"),
    questionLanguage: String = "AR",
    numeralStyle: String = "WESTERN",
): PrintableDocumentPayload = PrintableDocumentPayload(
    title = title,
    schoolHeader = schoolHeader,
    teacherName = teacherName,
    footerText = footerText,
    bodyText = bodyText,
    tableRows = parseCsvTable(tableCsv),
    equationsText = equationsText,
    signatureImagePath = signaturePath,
    includeStudentMetaBox = includeStudentMetaBox,
    questionLanguage = questionLanguage,
    numeralStyle = numeralStyle,
)

private fun parseCsvTable(csv: String): List<List<String>> =
    csv.lines()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .map { line -> line.split(",", ";", "\t").map { it.trim() } }

private fun templateIcon(code: String) = when (code) {
    "EXAM", "MINISTRY_EXAM", "UNIVERSITY_EXAM", "QUICK_QUIZ" -> Icons.Outlined.Quiz
    "LESSON_PLAN" -> Icons.Outlined.MenuBook
    "REPORT", "WEEKLY_FOLLOWUP" -> Icons.Outlined.Assessment
    "CERTIFICATE" -> Icons.Outlined.WorkspacePremium
    "SCHEDULE" -> Icons.Outlined.CalendarMonth
    "SUMMARY" -> Icons.Outlined.Summarize
    "FLYER" -> Icons.Outlined.Campaign
    "LANGUAGE_EXAM" -> Icons.Outlined.Translate
    "STEM_SHEET" -> Icons.Outlined.Functions
    else -> Icons.Outlined.Assignment
}

@Composable
private fun templateLabel(code: String): String = when (code) {
    "EXAM" -> tr("ورقة امتحان", "Exam Paper")
    "MINISTRY_EXAM" -> tr("نموذج وزاري رسمي", "Ministry Exam")
    "UNIVERSITY_EXAM" -> tr("ورقة امتحان جامعي", "University Exam")
    "QUICK_QUIZ" -> tr("مذاكرة سريعة", "Quick Quiz")
    "LANGUAGE_EXAM" -> tr("اختبار لغات أجنبية", "Language Test")
    "STEM_SHEET" -> tr("ورقة مسائل ومعادلات", "STEM Problem Set")
    "WEEKLY_FOLLOWUP" -> tr("متابعة أسبوعية", "Weekly Follow-up")
    "LESSON_PLAN" -> tr("خطة درس", "Lesson Plan")
    "REPORT" -> tr("تقرير", "Report")
    "CERTIFICATE" -> tr("شهادة تقدير", "Certificate")
    "SCHEDULE" -> tr("جدول حصص", "Timetable")
    "SUMMARY" -> tr("ملخص وحدة", "Unit Summary")
    "FLYER" -> tr("نشرة وإعلان", "Notice")
    else -> tr("ورقة عمل", "Worksheet")
}
