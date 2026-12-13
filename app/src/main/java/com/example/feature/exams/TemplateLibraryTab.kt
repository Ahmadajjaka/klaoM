package com.example.feature.exams

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MoallemViewModel
import com.example.TemplateLearnState
import com.example.core.LearnedTemplateBlueprint
import com.example.core.NumeralStyle
import com.example.core.QuestionLanguage
import com.example.database.ExamTemplateEntity
import com.example.designsystem.*
import com.example.ui.theme.LocalMoallemColors

@Composable
fun TemplateLibraryTab(
    viewModel: MoallemViewModel,
    onUseTemplateInBuilder: (ExamTemplateEntity) -> Unit,
) {
    val templates by viewModel.examTemplates.collectAsStateWithLifecycle()
    val learnState by viewModel.templateLearnState.collectAsStateWithLifecycle()
    val isAiBlocked by viewModel.isAiBlockedForCurrentUser.collectAsStateWithLifecycle()
    val aiConfig by viewModel.aiConfig.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ext = LocalMoallemColors.current

    var showPasteDialog by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) viewModel.analyzeTemplateSampleUri(uri)
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.analyzeTemplateSampleUri(uri)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview(),
    ) { bmp ->
        if (bmp != null) viewModel.analyzeTemplateSampleBitmap(bmp)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) cameraLauncher.launch(null)
        else viewModel.showToast("يرجى منح صلاحية الكاميرا لتصوير النموذج")
    }

    fun openCamera() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) cameraLauncher.launch(null)
        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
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
        // 1. AI Template Learning Upload Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, ext.gold.copy(alpha = 0.7f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = ext.gold)
                        Text(
                            text = tr("رفع نموذج جاهز ليتعلم منه الذكاء الاصطناعي", "Upload Sample Exam to Learn Style"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = tr(
                            "ارفع صورة امتحان أو ملف PDF أو Word (.docx) أو نص، وسيقوم الذكاء الاصطناعي باستخلاص أسلوبه (الترويسة، الترقيم، الأرقام، اللغة، وتوزيع الأسئلة) لصناعة امتحانات مطابقة تماماً.",
                            "Upload an exam image, PDF, DOCX, or text sample. AI extracts its header, numbering, numerals, language & structure blueprint.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                documentPicker.launch(
                                    arrayOf(
                                        "application/pdf",
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                        "text/plain",
                                        "text/csv",
                                    ),
                                )
                            },
                            enabled = !isAiBlocked,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("upload_template_file_button"),
                        ) {
                            Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF / Word", maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = {
                                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            enabled = !isAiBlocked,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("upload_template_image_button"),
                        ) {
                            Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr("صورة", "Image"), maxLines = 1)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { openCamera() },
                            enabled = !isAiBlocked,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("camera_template_button"),
                        ) {
                            Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr("كاميرا", "Camera"), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { showPasteDialog = true },
                            enabled = !isAiBlocked,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("paste_template_text_button"),
                        ) {
                            Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr("لصق نص", "Paste Text"), maxLines = 1)
                        }
                    }
                }
            }
        }

        // 2. Active Analysis / Editable Blueprint Card
        when (val st = learnState) {
            is TemplateLearnState.Analyzing -> {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                            Column {
                                Text(tr("جارٍ تحليل بصمة النموذج...", "Analyzing sample blueprint..."), fontWeight = FontWeight.Bold)
                                Text(st.sourceName, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            is TemplateLearnState.Error -> {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(st.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = { viewModel.resetTemplateLearnState() }) {
                                Text(tr("إغلاق", "Dismiss"))
                            }
                        }
                    }
                }
            }

            is TemplateLearnState.Ready -> {
                item {
                    LearnedBlueprintReviewCard(
                        blueprint = st.blueprint,
                        onSave = { entity -> viewModel.saveExamTemplate(entity) },
                        onDiscard = { viewModel.resetTemplateLearnState() },
                    )
                }
            }

            TemplateLearnState.Idle -> Unit
        }

        // 3. Saved & Built-in Templates Library
        item {
            SectionHeader(title = tr("مكتبة القوالب الجاهزة والمُتعلَّمة (${templates.size})", "Templates Library (${templates.size})"))
        }

        items(templates, key = { it.id }) { tpl ->
            val langLabel = QuestionLanguage.fromCode(tpl.questionLanguage).labelAr
            val numLabel = NumeralStyle.fromCode(tpl.numeralStyle).sampleDigits
            val isLearned = tpl.sourceType == "LEARNED"

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("template_card_${tpl.id}"),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    width = if (isLearned) 1.4.dp else 1.dp,
                    color = if (isLearned) ext.gold.copy(alpha = 0.75f) else ext.cardBorder.copy(alpha = 0.7f),
                ),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tpl.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(tpl.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusBadge(
                            text = if (isLearned) tr("متعلَّم بالذكاء", "AI Learned") else tr("قالب جاهز", "Built-in"),
                            containerColor = if (isLearned) ext.goldContainer else ext.academicBlueContainer,
                            contentColor = if (isLearned) ext.onGoldContainer else ext.academicBlue,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusBadge(langLabel, ext.statMintBg, ext.success)
                        StatusBadge("أرقام: $numLabel", ext.statAmberBg, ext.onGoldContainer)
                    }

                    if (tpl.headerStructure.isNotBlank()) {
                        Text(
                            text = "الترويسة: ${tpl.headerStructure}",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = ext.academicBlue,
                        )
                    }
                    Text(
                        text = tpl.blueprintPrompt,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { onUseTemplateInBuilder(tpl) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("use_template_${tpl.id}"),
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("استخدام هذا القالب", "Use Template"))
                        }
                        if (isLearned) {
                            IconButton(
                                onClick = { viewModel.deleteExamTemplate(tpl.id) },
                                modifier = Modifier.testTag("delete_template_${tpl.id}"),
                            ) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = tr("حذف القالب", "Delete Template"),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showPasteDialog) {
        var title by remember { mutableStateOf("") }
        var sampleText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text(tr("لصق نص نموذج جاهز", "Paste Sample Exam Text")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(tr("اسم القالب (اختياري)", "Template Name (Optional)")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = sampleText,
                        onValueChange = { sampleText = it },
                        label = { Text(tr("الصق نص النموذج هنا *", "Paste exam sample here *")) },
                        minLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("paste_sample_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.analyzeTemplateSampleText(
                            pastedText = sampleText,
                            title = title.ifBlank { "نموذج نصي مخصص" },
                        )
                        showPasteDialog = false
                    },
                    enabled = sampleText.isNotBlank(),
                    modifier = Modifier.testTag("confirm_paste_sample_button"),
                ) {
                    Text(tr("تحليل وتعلّم الأسلوب", "Analyze Style"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text(tr("إلغاء", "Cancel"))
                }
            },
        )
    }
}

@Composable
private fun LearnedBlueprintReviewCard(
    blueprint: LearnedTemplateBlueprint,
    onSave: (ExamTemplateEntity) -> Unit,
    onDiscard: () -> Unit,
) {
    val ext = LocalMoallemColors.current
    var name by remember(blueprint) { mutableStateOf(blueprint.suggestedName) }
    var category by remember(blueprint) { mutableStateOf(blueprint.category) }
    var lang by remember(blueprint) { mutableStateOf(blueprint.questionLanguage) }
    var numerals by remember(blueprint) { mutableStateOf(blueprint.numeralStyle) }
    var header by remember(blueprint) { mutableStateOf(blueprint.headerStructure) }
    var footer by remember(blueprint) { mutableStateOf(blueprint.footerStructure) }
    var prompt by remember(blueprint) { mutableStateOf(blueprint.blueprintPrompt) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = ext.successContainer.copy(alpha = 0.35f)),
        border = BorderStroke(1.5.dp, ext.success),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = tr("تم استخلاص بصمة القالب — راجع واحفظ", "Blueprint Extracted — Review & Save"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = ext.success,
            )
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(tr("اسم القالب", "Name")) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text(tr("التصنيف", "Category")) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = header, onValueChange = { header = it }, label = { Text(tr("ترويسة النموذج", "Header")) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text(tr("مخطط الأسلوب للذكاء الاصطناعي", "AI Style Blueprint")) }, minLines = 3, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = footer, onValueChange = { footer = it }, label = { Text(tr("التذييل", "Footer")) }, modifier = Modifier.fillMaxWidth())

            Text(tr("اللغة المكتشفة:", "Detected Language:"), style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                QuestionLanguage.entries.forEach { qLang ->
                    FilterChip(
                        selected = lang == qLang.code,
                        onClick = { lang = qLang.code },
                        label = { Text(qLang.code, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }

            Text(tr("نظام الأرقام:", "Numeral Style:"), style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumeralStyle.entries.forEach { nStyle ->
                    FilterChip(
                        selected = numerals == nStyle.code,
                        onClick = { numerals = nStyle.code },
                        label = { Text(nStyle.sampleDigits) },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onDiscard, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(tr("تجاهل", "Discard"))
                }
                Button(
                    onClick = {
                        onSave(
                            ExamTemplateEntity(
                                name = name.ifBlank { "قالب مخصص" },
                                sourceType = "LEARNED",
                                category = category.ifBlank { "مخصص" },
                                questionLanguage = lang,
                                numeralStyle = numerals,
                                headerStructure = header,
                                footerStructure = footer,
                                blueprintPrompt = prompt,
                                sampleExtractedText = blueprint.extractedSampleText,
                                questionTypesCsv = blueprint.detectedQuestionTypesCsv,
                            )
                        )
                    },
                    modifier = Modifier.weight(1.4f).heightIn(min = 48.dp).testTag("save_learned_template_button"),
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("حفظ في مكتبة القوالب", "Save to Library"))
                }
            }
        }
    }
}
