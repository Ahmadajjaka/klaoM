package com.example.feature.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MoallemViewModel
import com.example.data.MoallemRepository
import com.example.database.ScheduleEventEntity
import com.example.database.SchoolClassEntity
import com.example.designsystem.*
import com.example.ui.theme.LocalMoallemColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val EVENT_TYPES = listOf(
    "LESSON" to ("حصة دراسية" to "Lesson"),
    "EXAM" to ("امتحان" to "Exam"),
    "HOMEWORK" to ("واجب" to "Homework"),
    "APPOINTMENT" to ("موعد" to "Appointment"),
    "MEETING" to ("اجتماع" to "Meeting"),
    "TASK" to ("مهمة" to "Task"),
)

@Composable
fun ScheduleScreen(
    viewModel: MoallemViewModel,
    onBack: () -> Unit,
) {
    val events by viewModel.scheduleEvents.collectAsStateWithLifecycle()
    val classes by viewModel.classes.collectAsStateWithLifecycle()
    val ext = LocalMoallemColors.current

    var viewMode by remember { mutableStateOf("TODAY") } // TODAY, WEEK, ALL
    var showAddDialog by remember { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<ScheduleEventEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<ScheduleEventEntity?>(null) }

    val todayIso = remember { MoallemRepository.todayIso() }
    val weekEndIso = remember {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, 7)
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    val filteredEvents = remember(events, viewMode, todayIso, weekEndIso) {
        when (viewMode) {
            "TODAY" -> events.filter { it.dateIso == todayIso }
            "WEEK" -> events.filter { it.dateIso in todayIso..weekEndIso }
            else -> events
        }
    }

    Scaffold(
        topBar = {
            MoallemTopBar(
                title = tr("الجدول الدراسي والتقويم", "Schedule & Calendar"),
                subtitle = tr("اليوم: $todayIso", "Today: $todayIso"),
                onBack = onBack,
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(tr("إضافة حصة / مهمة", "Add Event")) },
                modifier = Modifier.testTag("add_schedule_fab"),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                val modes = listOf(
                    "TODAY" to tr("اليوم", "Today"),
                    "WEEK" to tr("هذا الأسبوع", "7 Days"),
                    "ALL" to tr("الكل (${events.size})", "All (${events.size})"),
                )
                modes.forEachIndexed { idx, (code, label) ->
                    SegmentedButton(
                        selected = viewMode == code,
                        onClick = { viewMode = code },
                        shape = SegmentedButtonDefaults.itemShape(idx, modes.size),
                        modifier = Modifier.testTag("schedule_filter_${code.lowercase()}"),
                    ) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (filteredEvents.isEmpty()) {
                    item {
                        LuxuryEmptyState(
                            title = tr("لا توجد مواعيد في هذا النطاق", "No events in this range"),
                            subtitle = tr(
                                "أضف جدول حصصك اليومية، مواعيد الامتحانات، الواجبات، أو الاجتماعات لتظهر أيضاً على لوحة التحكم.",
                                "Add daily lessons, exam dates, homework deadlines, or meetings to sync with your dashboard.",
                            ),
                            actionLabel = tr("إضافة موعد جديد", "Add New Event"),
                            onAction = { showAddDialog = true },
                        )
                    }
                } else {
                    items(filteredEvents, key = { it.id }) { ev ->
                        val isOverdue = !ev.isCompleted && ev.dateIso < todayIso
                        val linkedClass = classes.firstOrNull { it.id == ev.classId }
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("schedule_card_${ev.id}"),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(
                                1.dp,
                                if (isOverdue) MaterialTheme.colorScheme.error.copy(alpha = 0.6f) else ext.cardBorder.copy(alpha = 0.7f),
                            ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Checkbox(
                                    checked = ev.isCompleted,
                                    onCheckedChange = { viewModel.toggleScheduleCompleted(ev) },
                                    modifier = Modifier.testTag("schedule_check_${ev.id}"),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = ev.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        textDecoration = if (ev.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${ev.dateIso} • ${ev.startTime} - ${ev.endTime}" +
                                            (linkedClass?.let { " • ${it.name}" } ?: ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusBadge(
                                            text = eventTypeLabel(ev.eventType),
                                            containerColor = if (ev.eventType == "EXAM") ext.goldContainer else ext.academicBlueContainer,
                                            contentColor = if (ev.eventType == "EXAM") ext.onGoldContainer else ext.academicBlue,
                                        )
                                        if (isOverdue) {
                                            StatusBadge(
                                                text = tr("متأخر", "Overdue"),
                                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                                contentColor = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                        if (ev.reminderEnabled) {
                                            Icon(
                                                imageVector = Icons.Outlined.NotificationsActive,
                                                contentDescription = tr("تذكير مفعل", "Reminder on"),
                                                tint = ext.gold,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                    if (ev.notes.isNotBlank()) {
                                        Text(
                                            text = ev.notes,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { editingEvent = ev },
                                    modifier = Modifier.testTag("edit_schedule_${ev.id}"),
                                ) {
                                    Icon(Icons.Outlined.Edit, contentDescription = tr("تعديل", "Edit"))
                                }
                                IconButton(
                                    onClick = { deleteTarget = ev },
                                    modifier = Modifier.testTag("delete_schedule_${ev.id}"),
                                ) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = tr("حذف", "Delete"),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog || editingEvent != null) {
        ScheduleEventDialog(
            initial = editingEvent,
            classes = classes,
            defaultDateIso = todayIso,
            onDismiss = {
                showAddDialog = false
                editingEvent = null
            },
            onSave = { entity ->
                viewModel.saveScheduleEvent(entity)
                showAddDialog = false
                editingEvent = null
            },
        )
    }

    deleteTarget?.let { target ->
        ConfirmDangerDialog(
            title = tr("حذف الموعد", "Delete Event"),
            message = tr("هل تريد حذف «${target.title}» من الجدول؟", "Remove '${target.title}' from your schedule?"),
            confirmLabel = tr("حذف", "Delete"),
            onConfirm = {
                viewModel.deleteScheduleEvent(target.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun ScheduleEventDialog(
    initial: ScheduleEventEntity?,
    classes: List<SchoolClassEntity>,
    defaultDateIso: String,
    onDismiss: () -> Unit,
    onSave: (ScheduleEventEntity) -> Unit,
) {
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var eventType by remember(initial) { mutableStateOf(initial?.eventType ?: "LESSON") }
    var dateIso by remember(initial) { mutableStateOf(initial?.dateIso ?: defaultDateIso) }
    var startTime by remember(initial) { mutableStateOf(initial?.startTime ?: "08:00") }
    var endTime by remember(initial) { mutableStateOf(initial?.endTime ?: "08:45") }
    var selectedClassId by remember(initial) { mutableStateOf(initial?.classId ?: 0L) }
    var notes by remember(initial) { mutableStateOf(initial?.notes.orEmpty()) }
    var reminderEnabled by remember(initial) { mutableStateOf(initial?.reminderEnabled ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) tr("إضافة موعد / حصة", "Add Schedule Event") else tr("تعديل الموعد", "Edit Event")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(tr("العنوان *", "Title *")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("schedule_title_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    EVENT_TYPES.forEach { (code, labels) ->
                        FilterChip(
                            selected = eventType == code,
                            onClick = { eventType = code },
                            label = { Text(tr(labels.first, labels.second)) },
                        )
                    }
                }
                OutlinedTextField(
                    value = dateIso,
                    onValueChange = { dateIso = it },
                    label = { Text(tr("التاريخ (YYYY-MM-DD)", "Date (YYYY-MM-DD)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startTime,
                        onValueChange = { startTime = it },
                        label = { Text(tr("من", "Start")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = endTime,
                        onValueChange = { endTime = it },
                        label = { Text(tr("إلى", "End")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (classes.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = selectedClassId == 0L,
                            onClick = { selectedClassId = 0L },
                            label = { Text(tr("عام", "General")) },
                        )
                        classes.forEach { cls ->
                            FilterChip(
                                selected = selectedClassId == cls.id,
                                onClick = { selectedClassId = cls.id },
                                label = { Text("${cls.name} (${cls.subject})") },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(tr("ملاحظات", "Notes")) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("تفعيل التذكير في مركز التنبيهات", "Enable Notification Center Reminder"))
                    Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        val linked = classes.firstOrNull { it.id == selectedClassId }
                        onSave(
                            (initial ?: ScheduleEventEntity(title = title.trim(), eventType = eventType, dateIso = dateIso.trim())).copy(
                                classId = selectedClassId,
                                title = title.trim(),
                                eventType = eventType,
                                dateIso = dateIso.trim().ifBlank { defaultDateIso },
                                startTime = startTime.trim(),
                                endTime = endTime.trim(),
                                subjectName = linked?.subject.orEmpty(),
                                notes = notes.trim(),
                                reminderEnabled = reminderEnabled,
                            )
                        )
                    }
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("save_schedule_button"),
            ) {
                Text(tr("حفظ", "Save"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("إلغاء", "Cancel"))
            }
        },
    )
}

@Composable
private fun eventTypeLabel(code: String): String {
    val pair = EVENT_TYPES.firstOrNull { it.first == code }?.second
    return if (pair != null) tr(pair.first, pair.second) else code
}
