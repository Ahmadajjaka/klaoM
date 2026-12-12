package com.example.feature.attendance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MoallemViewModel
import com.example.data.MoallemRepository
import com.example.database.SchoolClassEntity
import com.example.designsystem.LuxuryEmptyState
import com.example.designsystem.StatusBadge
import com.example.designsystem.tr
import com.example.ui.theme.LocalMoallemColors

@Composable
fun AttendancePanel(
    viewModel: MoallemViewModel,
    schoolClass: SchoolClassEntity,
) {
    val allStudents by viewModel.allStudents.collectAsStateWithLifecycle()
    val allAttendance by viewModel.allAttendance.collectAsStateWithLifecycle()
    val classStudents = remember(allStudents, schoolClass.id) { allStudents.filter { it.classId == schoolClass.id } }
    val classAttendance = remember(allAttendance, schoolClass.id) { allAttendance.filter { it.classId == schoolClass.id } }
    val ext = LocalMoallemColors.current

    var dateIso by remember { mutableStateOf(MoallemRepository.todayIso()) }
    var periodLabel by remember { mutableStateOf("الحصة 1") }

    val slotRecords = remember(classAttendance, dateIso, periodLabel) {
        classAttendance
            .filter { it.dateIso == dateIso && it.periodLabel == periodLabel }
            .associateBy { it.studentId }
    }

    val chronicAbsentees = remember(classStudents, classAttendance) {
        classStudents.mapNotNull { st ->
            val records = classAttendance.filter { it.studentId == st.id }
            val absences = records.count { it.status == "ABSENT" }
            if (absences >= 3) st.fullName to absences else null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Date & Period Controls
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = dateIso,
                onValueChange = { dateIso = it },
                label = { Text(tr("التاريخ (YYYY-MM-DD)", "Date")) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = periodLabel,
                onValueChange = { periodLabel = it },
                label = { Text(tr("الحصة", "Period")) },
                singleLine = true,
                modifier = Modifier.weight(0.8f),
            )
        }

        // One-tap bulk actions
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { viewModel.markAllAttendance(schoolClass.id, classStudents, dateIso, periodLabel, "PRESENT") },
                enabled = classStudents.isNotEmpty(),
                modifier = Modifier.weight(1f).testTag("mark_all_present_button"),
            ) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(tr("حضور جماعي للكل", "All Present"))
            }
            OutlinedButton(
                onClick = { viewModel.markAllAttendance(schoolClass.id, classStudents, dateIso, periodLabel, "ABSENT") },
                enabled = classStudents.isNotEmpty(),
                modifier = Modifier.weight(1f),
            ) {
                Text(tr("تغييب جماعي", "All Absent"))
            }
        }

        if (chronicAbsentees.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                shape = MaterialTheme.shapes.small,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Text(
                        text = tr(
                            "تنبيه كثرة الغياب: " + chronicAbsentees.joinToString("، ") { "${it.first} (${it.second})" },
                            "Chronic absences: " + chronicAbsentees.joinToString(", ") { "${it.first} (${it.second})" }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        if (classStudents.isEmpty()) {
            LuxuryEmptyState(
                title = tr("أضف طلاباً أولاً لتسجيل الحضور", "Add Students First"),
                subtitle = tr("يعمل نظام الحضور والغياب بشكل كامل دون اتصال بالإنترنت.", "Attendance works 100% offline."),
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(classStudents, key = { it.id }) { st ->
                    val currentStatus = slotRecords[st.id]?.status ?: ""
                    val studentLogs = classAttendance.filter { it.studentId == st.id }
                    val rate = if (studentLogs.isEmpty()) 100 else {
                        (studentLogs.count { it.status == "PRESENT" || it.status == "LATE" } * 100) / studentLogs.size
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.65f)),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(st.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                StatusBadge(
                                    text = tr("الحضور $rate%", "$rate%"),
                                    containerColor = if (rate >= 80) ext.successContainer else MaterialTheme.colorScheme.errorContainer,
                                    contentColor = if (rate >= 80) ext.success else MaterialTheme.colorScheme.error,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(
                                    "PRESENT" to tr("حاضر", "Present"),
                                    "ABSENT" to tr("غائب", "Absent"),
                                    "LATE" to tr("متأخر", "Late"),
                                    "EXCUSED" to tr("بعذر", "Excused"),
                                ).forEach { (code, label) ->
                                    FilterChip(
                                        selected = currentStatus == code,
                                        onClick = { viewModel.setAttendance(schoolClass.id, st.id, dateIso, periodLabel, code) },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.weight(1f),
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
