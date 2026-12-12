package com.example.feature.classes

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.MoallemViewModel
import com.example.core.PrintableDocumentPayload
import com.example.database.SchoolClassEntity
import com.example.database.StudentEntity
import com.example.designsystem.*
import com.example.feature.attendance.AttendancePanel
import com.example.feature.grades.GradebookPanel
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.LocalMoallemColors

@Composable
fun ClassesAndStudentsScreen(
    viewModel: MoallemViewModel,
) {
    val classes by viewModel.classes.collectAsStateWithLifecycle()
    val allStudents by viewModel.allStudents.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val ext = LocalMoallemColors.current

    var selectedClassId by remember { mutableStateOf<Long?>(null) }
    var showAddClassDialog by remember { mutableStateOf(false) }
    var editingClass by remember { mutableStateOf<SchoolClassEntity?>(null) }
    var classToDelete by remember { mutableStateOf<SchoolClassEntity?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedStageFilter by remember { mutableStateOf("ALL") }

    val selectedClass = remember(classes, selectedClassId) { classes.firstOrNull { it.id == selectedClassId } }

    if (selectedClass != null) {
        BackHandler { selectedClassId = null }
        ClassWorkspaceScreen(
            viewModel = viewModel,
            schoolClass = selectedClass,
            onBack = { selectedClassId = null },
        )
        return
    }

    val stageFilters = listOf(
        "ALL" to tr("الكل", "All"),
        "الثانوية" to tr("الثانوي", "High"),
        "الإعدادية" to tr("الإعدادي", "Middle"),
        "الابتدائية" to tr("الابتدائي", "Primary"),
    )

    val filteredClasses = remember(classes, searchQuery, selectedStageFilter) {
        classes.filter { sc ->
            val matchesStage = selectedStageFilter == "ALL" || sc.stage.contains(selectedStageFilter.removeSuffix("ة"), ignoreCase = true)
            val matchesSearch = searchQuery.isBlank() ||
                sc.name.contains(searchQuery, ignoreCase = true) ||
                sc.subject.contains(searchQuery, ignoreCase = true) ||
                sc.section.contains(searchQuery, ignoreCase = true)
            matchesStage && matchesSearch
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        MoallemBrandTopBar(
            actions = {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(ChampagneGold)
                        .clickable {
                            editingClass = null
                            showAddClassDialog = true
                        }
                        .testTag("add_class_fab"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = tr("صف جديد", "New Class"),
                        tint = DeepNavy,
                        modifier = Modifier.size(22.dp),
                    )
                }
            },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = tr("الصفوف (${classes.size})", "Classes (${classes.size})"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            // Pill Search Input
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(tr("ابحث عن صف أو مادة...", "Search class or subject...")) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = tr("مسح", "Clear"))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = ext.cardBorder,
                ),
                modifier = Modifier.fillMaxWidth().testTag("classes_search_input"),
            )

            // Stage Filter Pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                stageFilters.forEach { (code, label) ->
                    val selected = selectedStageFilter == code
                    FilterChip(
                        selected = selected,
                        onClick = { selectedStageFilter = code },
                        label = { Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                        shape = RoundedCornerShape(999.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DeepNavy,
                            selectedLabelColor = Color.White,
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                    )
                }
            }

            if (filteredClasses.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    LuxuryEmptyState(
                        title = tr("ابدأ بإضافة أول صف دراسي", "Add Your First Class"),
                        subtitle = tr(
                            "نظّم صفوفك وشعبك وطلابك، وسجّل الحضور والدرجات دون اتصال بالإنترنت.",
                            "Organize classes, rosters, offline attendance, and customizable gradebooks."
                        ),
                        actionLabel = tr("+ إضافة صف جديد", "+ Add New Class"),
                        onAction = { showAddClassDialog = true },
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                ) {
                    itemsIndexed(filteredClasses, key = { _, sc -> sc.id }) { idx, sc ->
                        val count = allStudents.count { it.classId == sc.id }
                        val badgeBg = when (idx % 4) {
                            0 -> ext.statSkyBg
                            1 -> ext.statMintBg
                            2 -> ext.statLavenderBg
                            else -> ext.statAmberBg
                        }
                        val badgeFg = when (idx % 4) {
                            0 -> ext.statSkyTint
                            1 -> ext.statMintTint
                            2 -> ext.statLavenderTint
                            else -> ext.statAmberTint
                        }
                        val gradeNum = Regex("\\d+").find(sc.name)?.value ?: "${idx + 1}"

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedClassId = sc.id }
                                .testTag("class_card_${sc.id}"),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ext.cardBorder),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(badgeBg),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = gradeNum,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = badgeFg,
                                    )
                                }

                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = sc.subject.ifBlank { sc.name },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${sc.name} | ${tr("الشعبة", "Sec")} ${sc.section}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Groups,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = tr("$count طالب", "$count students"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            editingClass = sc
                                            showAddClassDialog = true
                                        },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(Icons.Outlined.Edit, contentDescription = tr("تعديل", "Edit"), modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = { classToDelete = sc },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(Icons.Outlined.Delete, contentDescription = tr("حذف", "Delete"), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Navy CTA Button matching Reference Image 2
            Button(
                onClick = {
                    editingClass = null
                    showAddClassDialog = true
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DeepNavy, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .height(50.dp)
                    .testTag("add_class_cta_button"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(tr("إضافة صف جديد", "Add New Class"), fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showAddClassDialog) {
        ClassEditorDialog(
            initial = editingClass,
            defaultCurriculum = activeProfile?.defaultCurriculum ?: "المنهاج السوري الرسمي",
            onSave = {
                viewModel.saveClass(it)
                showAddClassDialog = false
            },
            onDismiss = { showAddClassDialog = false },
        )
    }

    if (classToDelete != null) {
        ConfirmDangerDialog(
            title = tr("حذف الصف وطلابه", "Delete Class & Students"),
            message = tr("هل أنت متأكد من حذف «${classToDelete!!.name}» وجميع طلابه؟ لا يمكن التراجع.", "Delete ${classToDelete!!.name} and all enrolled students?"),
            confirmLabel = tr("حذف نهائي", "Delete"),
            onConfirm = {
                viewModel.deleteClass(classToDelete!!)
                classToDelete = null
            },
            onDismiss = { classToDelete = null },
        )
    }
}

@Composable
private fun ClassWorkspaceScreen(
    viewModel: MoallemViewModel,
    schoolClass: SchoolClassEntity,
    onBack: () -> Unit,
) {
    var activeTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        tr("الطلاب", "Students"),
        tr("الحضور", "Attendance"),
        tr("العلامات", "Grades"),
    )

    Scaffold(
        topBar = {
            MoallemTopBar(
                title = "${schoolClass.name} (${schoolClass.section})",
                subtitle = "${schoolClass.subject} • ${schoolClass.stage}",
                onBack = onBack,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            TabRow(selectedTabIndex = activeTab) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        text = { Text(label) },
                        modifier = Modifier.testTag("class_tab_$idx"),
                    )
                }
            }
            when (activeTab) {
                0 -> StudentsRosterTab(viewModel = viewModel, schoolClass = schoolClass)
                1 -> AttendancePanel(viewModel = viewModel, schoolClass = schoolClass)
                2 -> GradebookPanel(viewModel = viewModel, schoolClass = schoolClass)
            }
        }
    }
}

@Composable
private fun StudentsRosterTab(
    viewModel: MoallemViewModel,
    schoolClass: SchoolClassEntity,
) {
    val allStudents by viewModel.allStudents.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val classStudents = remember(allStudents, schoolClass.id) { allStudents.filter { it.classId == schoolClass.id } }
    val context = LocalContext.current
    val ext = LocalMoallemColors.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showStudentDialog by remember { mutableStateOf(false) }
    var editingStudent by remember { mutableStateOf<StudentEntity?>(null) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }

    val csvImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                viewModel.importStudentsCsv(schoolClass.id, text)
            } catch (e: Exception) {
                viewModel.showToast("تعذر قراءة الملف: ${e.message}")
            }
        }
    }

    val filtered = remember(classStudents, searchQuery) {
        if (searchQuery.isBlank()) classStudents
        else classStudents.filter {
            it.fullName.contains(searchQuery, ignoreCase = true) ||
                it.internalCode.contains(searchQuery, ignoreCase = true) ||
                it.guardianName.contains(searchQuery, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(tr("بحث بالاسم أو الرقم أو ولي الأمر...", "Search by name, code, or guardian...")) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        // Action bar: Add, Import CSV/Excel, Export XLSX, Print Roster
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    editingStudent = null
                    showStudentDialog = true
                },
                modifier = Modifier.weight(1f).testTag("add_student_button"),
            ) {
                Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(tr("طالب", "Add"), maxLines = 1)
            }
            OutlinedButton(
                onClick = { csvImportLauncher.launch(arrayOf("text/*", "application/vnd.ms-excel", "*/*")) },
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(tr("استيراد", "Import"), maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    val rows = listOf(listOf("الاسم", "الرقم", "التواصل", "ولي الأمر", "ملاحظات")) +
                        classStudents.map { listOf(it.fullName, it.internalCode, it.contactPhone, it.guardianName, it.notes) }
                    val file = viewModel.container.exporter.exportToXlsx("قائمة_${schoolClass.name}", rows)
                    viewModel.container.exporter.shareFile(file, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                },
                enabled = classStudents.isNotEmpty(),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Excel", maxLines = 1)
            }
            IconButton(
                onClick = {
                    val rows = listOf(listOf("الاسم", "الرقم", "ولي الأمر", "ملاحظات")) +
                        classStudents.map { listOf(it.fullName, it.internalCode, it.guardianName, it.notes) }
                    val pdf = viewModel.container.exporter.exportToPdf(
                        PrintableDocumentPayload(
                            title = "قائمة طلاب ${schoolClass.name} - شعبة ${schoolClass.section}",
                            schoolHeader = profile?.printHeader?.ifBlank { profile?.institution.orEmpty() }.orEmpty(),
                            teacherName = profile?.fullName.orEmpty(),
                            footerText = "${schoolClass.subject} • ${schoolClass.academicYear}",
                            bodyText = "إجمالي الطلاب المسجلين: ${classStudents.size}",
                            tableRows = rows,
                            signatureImagePath = profile?.signaturePath.orEmpty(),
                        )
                    )
                    viewModel.container.exporter.printPdfFile(context, pdf, "قائمة_${schoolClass.name}")
                },
                enabled = classStudents.isNotEmpty(),
            ) {
                Icon(Icons.Outlined.Print, contentDescription = tr("طباعة القائمة", "Print Roster"))
            }
        }

        if (selectedIds.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                shape = MaterialTheme.shapes.small,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("تم تحديد ${selectedIds.size} طلاب", "${selectedIds.size} selected"), style = MaterialTheme.typography.labelLarge)
                    Row {
                        TextButton(onClick = { selectedIds = emptySet() }) { Text(tr("إلغاء", "Clear")) }
                        TextButton(onClick = { showBulkDeleteConfirm = true }) {
                            Text(tr("حذف المحددين", "Delete"), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            LuxuryEmptyState(
                title = tr("لا يوجد طلاب في هذا الصف بعد", "No Students Yet"),
                subtitle = tr("أضف طلابك يدوياً أو استورد قائمة CSV من Excel.", "Add students manually or import a CSV roster."),
                actionLabel = tr("إضافة أول طالب", "Add First Student"),
                onAction = {
                    editingStudent = null
                    showStudentDialog = true
                },
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.id }) { st ->
                    val checked = st.id in selectedIds
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, if (checked) ext.gold else ext.cardBorder.copy(alpha = 0.65f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedIds = if (it) selectedIds + st.id else selectedIds - st.id
                                },
                            )
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (st.photoUri.isNotBlank()) {
                                    AsyncImage(
                                        model = st.photoUri,
                                        contentDescription = st.fullName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Text(st.fullName.take(1), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(st.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "${st.internalCode}${if (st.guardianName.isNotBlank()) " • ولي الأمر: ${st.guardianName}" else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (st.notes.isNotBlank()) {
                                    Text(st.notes, style = MaterialTheme.typography.labelSmall, color = ext.academicBlue)
                                }
                            }
                            IconButton(onClick = {
                                editingStudent = st
                                showStudentDialog = true
                            }) {
                                Icon(Icons.Outlined.Edit, contentDescription = tr("تعديل الطالب", "Edit Student"))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showStudentDialog) {
        StudentEditorDialog(
            classId = schoolClass.id,
            initial = editingStudent,
            onSave = {
                viewModel.saveStudent(it)
                showStudentDialog = false
            },
            onDismiss = { showStudentDialog = false },
        )
    }

    if (showBulkDeleteConfirm) {
        val victims = classStudents.filter { it.id in selectedIds }
        ConfirmDangerDialog(
            title = tr("تأكيد حذف الطلاب المحددين", "Delete Selected Students"),
            message = tr("سيتم حذف ${victims.size} طالب من الصف ${schoolClass.name}.", "Delete ${victims.size} students?"),
            confirmLabel = tr("حذف", "Delete"),
            onConfirm = {
                viewModel.deleteStudents(victims)
                selectedIds = emptySet()
                showBulkDeleteConfirm = false
            },
            onDismiss = { showBulkDeleteConfirm = false },
        )
    }
}

@Composable
private fun ClassEditorDialog(
    initial: SchoolClassEntity?,
    defaultCurriculum: String,
    onSave: (SchoolClassEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var stage by remember { mutableStateOf(initial?.stage ?: "المرحلة الإعدادية") }
    var section by remember { mutableStateOf(initial?.section ?: "الأولى") }
    var subject by remember { mutableStateOf(initial?.subject ?: "الرياضيات") }
    var year by remember { mutableStateOf(initial?.academicYear ?: "2026-2027") }
    var passPct by remember { mutableStateOf((initial?.passPercentage ?: 60.0).toInt().toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) tr("إضافة صف دراسي جديد", "New Class") else tr("تعديل بيانات الصف", "Edit Class")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(tr("اسم الصف (مثل: التاسع الأساسي) *", "Class Name *")) }, modifier = Modifier.testTag("class_name_input"))
                OutlinedTextField(value = stage, onValueChange = { stage = it }, label = { Text(tr("المرحلة الدراسية", "Stage")) })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = section, onValueChange = { section = it }, label = { Text(tr("الشعبة", "Section")) }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = year, onValueChange = { year = it }, label = { Text(tr("العام الدراسي", "Year")) }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text(tr("المادة *", "Subject *")) })
                OutlinedTextField(value = passPct, onValueChange = { passPct = it.filter(Char::isDigit) }, label = { Text(tr("نسبة النجاح (%)", "Pass Threshold (%)")) })
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && subject.isNotBlank()) {
                        onSave(
                            SchoolClassEntity(
                                id = initial?.id ?: 0L,
                                name = name.trim(),
                                stage = stage.trim().ifBlank { "عام" },
                                section = section.trim().ifBlank { "أ" },
                                subject = subject.trim(),
                                academicYear = year.trim().ifBlank { "2026-2027" },
                                curriculumName = initial?.curriculumName ?: defaultCurriculum,
                                passPercentage = (passPct.toDoubleOrNull() ?: 60.0).coerceIn(1.0, 100.0),
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("save_class_confirm_button"),
            ) { Text(tr("حفظ", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("إلغاء", "Cancel")) } },
    )
}

@Composable
private fun StudentEditorDialog(
    classId: Long,
    initial: StudentEntity?,
    onSave: (StudentEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    var fullName by remember { mutableStateOf(initial?.fullName ?: "") }
    var code by remember { mutableStateOf(initial?.internalCode ?: "") }
    var phone by remember { mutableStateOf(initial?.contactPhone ?: "") }
    var guardian by remember { mutableStateOf(initial?.guardianName ?: "") }
    var guardianPhone by remember { mutableStateOf(initial?.guardianPhone ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var photoUri by remember { mutableStateOf(initial?.photoUri ?: "") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) photoUri = uri.toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) tr("إضافة طالب جديد", "Add Student") else tr("تعديل ملف الطالب", "Edit Student")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text(tr("اسم الطالب الكامل *", "Full Name *")) }, modifier = Modifier.testTag("student_name_input"))
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text(tr("رقم الطالب الداخلي (اختياري)", "Internal Code")) })
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(tr("رقم التواصل (اختياري)", "Phone")) })
                OutlinedTextField(value = guardian, onValueChange = { guardian = it }, label = { Text(tr("اسم ولي الأمر (اختياري)", "Guardian")) })
                OutlinedTextField(value = guardianPhone, onValueChange = { guardianPhone = it }, label = { Text(tr("هاتف ولي الأمر", "Guardian Phone")) })
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(tr("ملاحظات تربوية", "Notes")) })
                TextButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (photoUri.isBlank()) tr("اختيار صورة اختيارية", "Pick optional photo") else tr("تم اختيار الصورة ✓", "Photo attached ✓"))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (fullName.isNotBlank()) {
                        onSave(
                            StudentEntity(
                                id = initial?.id ?: 0L,
                                classId = classId,
                                internalCode = code.trim(),
                                fullName = fullName.trim(),
                                photoUri = photoUri,
                                contactPhone = phone.trim(),
                                guardianName = guardian.trim(),
                                guardianPhone = guardianPhone.trim(),
                                notes = notes.trim(),
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("save_student_confirm_button"),
            ) { Text(tr("حفظ", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("إلغاء", "Cancel")) } },
    )
}
