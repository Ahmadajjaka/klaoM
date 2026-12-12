package com.example.feature.grades

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MoallemViewModel
import com.example.database.AssessmentCategoryEntity
import com.example.database.SchoolClassEntity
import com.example.database.StudentEntity
import com.example.designsystem.LuxuryEmptyState
import com.example.designsystem.StatusBadge
import com.example.designsystem.tr
import com.example.ui.theme.LocalMoallemColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GradebookPanel(
    viewModel: MoallemViewModel,
    schoolClass: SchoolClassEntity,
) {
    val allStudents by viewModel.allStudents.collectAsStateWithLifecycle()
    val allCategories by viewModel.allCategories.collectAsStateWithLifecycle()
    val allGrades by viewModel.allGrades.collectAsStateWithLifecycle()
    val auditLogs by viewModel.gradeAuditLogs.collectAsStateWithLifecycle()
    val ext = LocalMoallemColors.current

    val classStudents = remember(allStudents, schoolClass.id) { allStudents.filter { it.classId == schoolClass.id } }
    val classCategories = remember(allCategories, schoolClass.id) { allCategories.filter { it.classId == schoolClass.id } }
    val classGrades = remember(allGrades, schoolClass.id) { allGrades.filter { it.classId == schoolClass.id } }

    var selectedCategoryId by remember(classCategories) { mutableStateOf(classCategories.firstOrNull()?.id) }
    val selectedCategory = classCategories.firstOrNull { it.id == selectedCategoryId } ?: classCategories.firstOrNull()

    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var showAuditDialog by remember { mutableStateOf(false) }
    var editingGradeStudent by remember { mutableStateOf<StudentEntity?>(null) }

    val analytics = remember(classStudents, classCategories, classGrades) {
        viewModel.computeAnalyticsForClass(schoolClass)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Category selector chips + Add Category + Audit Log + Export
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(tr("فئات التقييم والأوزان", "Assessment Categories"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Row {
                IconButton(onClick = { showAuditDialog = true }, modifier = Modifier.testTag("grade_audit_log_button")) {
                    Icon(Icons.Outlined.History, contentDescription = tr("سجل التعديلات", "Audit Log"))
                }
                IconButton(
                    onClick = {
                        val header = listOf("الترتيب", "اسم الطالب") + classCategories.map { "${it.name} (/${it.maxScore.toInt()})" } + listOf("النسبة %", "النتيجة")
                        val rows = listOf(header) + analytics.rankedStudents.map { summary ->
                            val scores = classCategories.map { cat ->
                                classGrades.firstOrNull { it.studentId == summary.student.id && it.categoryId == cat.id }?.score?.toString() ?: "-"
                            }
                            listOf("#${summary.rank}", summary.student.fullName) + scores + listOf("%.1f%%".format(summary.weightedPercent), if (summary.passed) "ناجح" else "يحتاج دعم")
                        }
                        val file = viewModel.container.exporter.exportToXlsx("علامات_${schoolClass.name}", rows)
                        viewModel.container.exporter.shareFile(file, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                    },
                    enabled = classStudents.isNotEmpty(),
                ) {
                    Icon(Icons.Outlined.FileDownload, contentDescription = tr("تصدير سجل العلامات", "Export Gradebook"))
                }
                FilledTonalIconButton(onClick = { showAddCategoryDialog = true }, modifier = Modifier.testTag("add_category_button")) {
                    Icon(Icons.Filled.Add, contentDescription = tr("إضافة فئة تقييم", "Add Category"))
                }
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(classCategories, key = { it.id }) { cat ->
                FilterChip(
                    selected = selectedCategory?.id == cat.id,
                    onClick = { selectedCategoryId = cat.id },
                    label = { Text("${cat.name} (${cat.maxScore.toInt()} • ${cat.weightPercent.toInt()}%)") },
                )
            }
        }

        if (classStudents.isEmpty()) {
            LuxuryEmptyState(
                title = tr("لا يوجد طلاب في دفتر العلامات", "No Students in Gradebook"),
                subtitle = tr("أضف طلاب الصف أولاً لتسجيل العلامات وحساب المعدلات والترتيب.", "Add students first to enter grades and calculate rankings."),
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(analytics.rankedStudents, key = { it.student.id }) { summary ->
                    val currentEntry = selectedCategory?.let { cat ->
                        classGrades.firstOrNull { it.studentId == summary.student.id && it.categoryId == cat.id }
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (selectedCategory != null) editingGradeStudent = summary.student
                            },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.65f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StatusBadge("#${summary.rank}", ext.goldContainer, ext.onGoldContainer)
                                    Text(summary.student.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = tr(
                                        "المتوسط الموزون: %.1f%% • %s".format(summary.weightedPercent, summary.performanceBand),
                                        "Weighted Avg: %.1f%% • %s".format(summary.weightedPercent, summary.performanceBand)
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (summary.passed) ext.success else MaterialTheme.colorScheme.error,
                                )
                            }
                            if (selectedCategory != null) {
                                FilledTonalButton(
                                    onClick = { editingGradeStudent = summary.student },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    val txt = currentEntry?.let { "${it.score} / ${selectedCategory.maxScore.toInt()}" } ?: tr("إدخال", "Enter")
                                    Text(txt, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddCategoryDialog) {
        var name by remember { mutableStateOf("") }
        var type by remember { mutableStateOf("DAILY") }
        var maxScore by remember { mutableStateOf("20") }
        var weight by remember { mutableStateOf("20") }
        var term by remember { mutableStateOf("الفصل الأول") }
        AlertDialog(
            onDismissRequest = { showAddCategoryDialog = false },
            title = { Text(tr("فئة تقييم جديدة", "New Assessment Category")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(tr("الاسم (مذاكرة، مشروع، نشاط...)", "Category Name")) })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = maxScore, onValueChange = { maxScore = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(tr("العلامة العظمى", "Max Score")) }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = weight, onValueChange = { weight = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(tr("الوزن (%)", "Weight %")) }, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = term, onValueChange = { term = it }, label = { Text(tr("الفصل الدراسي", "Term")) })
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("DAILY" to "يومي", "MONTHLY" to "شهري", "TERM" to "فصلي", "FINAL" to "نهائي", "HOMEWORK" to "واجب", "PARTICIPATION" to "مشاركة", "PRACTICAL" to "عملي", "PROJECT" to "مشروع")) { (code, lbl) ->
                            FilterChip(selected = type == code, onClick = { type = code }, label = { Text(lbl) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        viewModel.saveCategory(
                            AssessmentCategoryEntity(
                                classId = schoolClass.id,
                                name = name.trim(),
                                categoryType = type,
                                maxScore = (maxScore.toDoubleOrNull() ?: 20.0).coerceAtLeast(1.0),
                                weightPercent = (weight.toDoubleOrNull() ?: 20.0).coerceIn(1.0, 100.0),
                                termName = term.trim(),
                            )
                        )
                        showAddCategoryDialog = false
                    }
                }) { Text(tr("إضافة", "Add")) }
            },
            dismissButton = { TextButton(onClick = { showAddCategoryDialog = false }) { Text(tr("إلغاء", "Cancel")) } },
        )
    }

    if (editingGradeStudent != null && selectedCategory != null) {
        val st = editingGradeStudent!!
        val existing = classGrades.firstOrNull { it.studentId == st.id && it.categoryId == selectedCategory.id }
        var scoreText by remember(st.id, selectedCategory.id) { mutableStateOf(existing?.score?.toString() ?: "") }
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { editingGradeStudent = null },
            title = { Text("${st.fullName} — ${selectedCategory.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("العلامة العظمى: ${selectedCategory.maxScore}", "Max Score: ${selectedCategory.maxScore}"), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = scoreText,
                        onValueChange = { scoreText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text(tr("العلامة المستحقة", "Score")) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(tr("ملاحظة / سبب التعديل (يُسجل في سجل التدقيق)", "Note / Audit reason")) },
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val v = scoreText.toDoubleOrNull()
                    if (v != null && v in 0.0..selectedCategory.maxScore) {
                        viewModel.recordGrade(
                            classId = schoolClass.id,
                            student = st,
                            category = selectedCategory,
                            score = v,
                            reason = reason.ifBlank { "تحديث يدوي" },
                        )
                        editingGradeStudent = null
                    } else {
                        viewModel.showToast("أدخل علامة صحيحة بين 0 و ${selectedCategory.maxScore}")
                    }
                }) { Text(tr("حفظ العلامة", "Save Grade")) }
            },
            dismissButton = { TextButton(onClick = { editingGradeStudent = null }) { Text(tr("إلغاء", "Cancel")) } },
        )
    }

    if (showAuditDialog) {
        val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
        AlertDialog(
            onDismissRequest = { showAuditDialog = false },
            title = { Text(tr("سجل تعديلات العلامات", "Grade Audit Trail")) },
            text = {
                if (auditLogs.isEmpty()) {
                    Text(tr("لم تُسجل أي تعديلات على العلامات بعد.", "No grade edits logged yet."))
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(auditLogs, key = { it.id }) { log ->
                            Column {
                                Text("${log.studentName} • ${log.categoryName}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                                Text("${log.oldScore} ➔ ${log.newScore} (${log.reason})", style = MaterialTheme.typography.bodySmall)
                                Text(fmt.format(Date(log.changedAt)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAuditDialog = false }) { Text(tr("إغلاق", "Close")) } },
        )
    }
}
