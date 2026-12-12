package com.example.feature.reports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MoallemViewModel
import com.example.core.PrintableDocumentPayload
import com.example.data.ClassAnalyticsSummary
import com.example.data.StudentComputedSummary
import com.example.designsystem.*
import com.example.ui.theme.ChampagneGoldBright
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.LocalMoallemColors
import kotlin.math.roundToInt

@Composable
fun AnalyticsScreen(
    viewModel: MoallemViewModel,
    onBack: (() -> Unit)? = null,
    onOpenClasses: () -> Unit,
    onOpenCalendar: () -> Unit = {},
) {
    val classes by viewModel.classes.collectAsStateWithLifecycle()
    val students by viewModel.allStudents.collectAsStateWithLifecycle()
    val categories by viewModel.allCategories.collectAsStateWithLifecycle()
    val grades by viewModel.allGrades.collectAsStateWithLifecycle()
    val attendance by viewModel.allAttendance.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val ext = LocalMoallemColors.current

    var selectedClassId by remember(classes) { mutableStateOf(classes.firstOrNull()?.id) }
    val selectedClass = classes.firstOrNull { it.id == selectedClassId } ?: classes.firstOrNull()

    val allClassSummaries = remember(classes, students, categories, grades, attendance) {
        classes.map { viewModel.computeAnalyticsForClass(it) }
    }
    val summary: ClassAnalyticsSummary? = remember(selectedClass, allClassSummaries) {
        allClassSummaries.firstOrNull { it.schoolClass.id == selectedClass?.id }
    }

    val totalStudentsCount = students.size
    val overallAvgScore = remember(allClassSummaries) {
        val withScores = allClassSummaries.filter { it.studentCount > 0 && it.averagePercent > 0.0 }
        if (withScores.isEmpty()) 0.0 else withScores.map { it.averagePercent }.average()
    }
    val overallAttendance = remember(allClassSummaries) {
        val withAtt = allClassSummaries.filter { it.studentCount > 0 }
        if (withAtt.isEmpty()) 100.0 else withAtt.map { it.attendanceRate }.average()
    }

    fun exportClassPdf(s: ClassAnalyticsSummary) {
        val rows = listOf(
            listOf("الترتيب", "اسم الطالب", "النسبة الموزونة", "الحالة", "الحضور", "الغياب")
        ) + s.rankedStudents.map { row ->
            listOf(
                "#${row.rank}",
                row.student.fullName,
                if (row.totalMaxScore > 0) "%.1f%%".format(row.weightedPercent) else "—",
                row.performanceBand,
                "%.0f%%".format(row.attendancePercent),
                "${row.absenceCount}",
            )
        }
        val body = buildString {
            appendLine("الصف: ${s.schoolClass.name} (${s.schoolClass.section}) • المادة: ${s.schoolClass.subject}")
            appendLine("عدد الطلاب: ${s.studentCount}")
            appendLine("متوسط الصف: %.1f%% | نسبة النجاح: %.1f%% | نسبة الرسوب: %.1f%%".format(s.averagePercent, s.passRate, s.failRate))
            appendLine("أعلى نسبة: %.1f%% | أدنى نسبة: %.1f%% | معدل الحضور: %.1f%%".format(s.highestPercent, s.lowestPercent, s.attendanceRate))
            if (s.supportNeededStudents.isNotEmpty()) {
                appendLine("\nطلاب بحاجة إلى خطة دعم:")
                s.supportNeededStudents.forEach { appendLine("- ${it.student.fullName} (%.1f%%)".format(it.weightedPercent)) }
            }
            if (s.chronicAbsentStudents.isNotEmpty()) {
                appendLine("\nتنبيه الغياب المتكرر:")
                s.chronicAbsentStudents.forEach { appendLine("- ${it.student.fullName} (${it.absenceCount} غياب)") }
            }
        }
        val pdf = viewModel.container.exportEngine.exportToPdf(
            PrintableDocumentPayload(
                title = "تقرير الأداء الشامل — ${s.schoolClass.name}",
                schoolHeader = profile?.printHeader?.ifBlank { profile?.institution.orEmpty() }.orEmpty(),
                teacherName = profile?.fullName.orEmpty(),
                footerText = s.schoolClass.curriculumName,
                bodyText = body,
                tableRows = rows,
                signatureImagePath = profile?.signaturePath.orEmpty(),
            )
        )
        viewModel.container.exportEngine.shareFile(pdf, "application/pdf")
        viewModel.showToast("تم تصدير تقرير الصف PDF بنجاح")
    }

    fun exportClassXlsx(s: ClassAnalyticsSummary) {
        val rows = listOf(
            listOf("الترتيب", "الرمز", "اسم الطالب", "مجموع العلامات", "العلامة العظمى", "النسبة الموزونة %", "التقدير", "نسبة الحضور %", "عدد الغيابات")
        ) + s.rankedStudents.map { r ->
            listOf(
                r.rank.toString(),
                r.student.internalCode,
                r.student.fullName,
                "%.1f".format(r.totalScore),
                "%.1f".format(r.totalMaxScore),
                "%.1f".format(r.weightedPercent),
                r.performanceBand,
                "%.0f".format(r.attendancePercent),
                r.absenceCount.toString(),
            )
        }
        val file = viewModel.container.exportEngine.exportToXlsx("تقرير_${s.schoolClass.name}", rows)
        viewModel.container.exportEngine.shareFile(
            file,
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        )
        viewModel.showToast("تم تصدير جدول التحليل Excel (.xlsx)")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        if (onBack == null) {
            MoallemBrandTopBar(
                actions = {
                    if (summary != null) {
                        IconButton(
                            onClick = { exportClassPdf(summary) },
                            modifier = Modifier.testTag("analytics_topbar_pdf_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PictureAsPdf,
                                contentDescription = tr("تصدير PDF", "Export PDF"),
                                tint = ChampagneGoldBright,
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenCalendar,
                        modifier = Modifier.testTag("analytics_calendar_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = tr("التقويم", "Calendar"),
                            tint = Color.White,
                        )
                    }
                },
            )
        } else {
            MoallemTopBar(
                title = tr("التقارير والتحليلات", "Reports & Analytics"),
                subtitle = tr("إحصاءات حقيقية من دفاتر العلامات والحضور", "Real-time metrics from gradebook & attendance"),
                onBack = onBack,
            )
        }

        if (classes.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                LuxuryEmptyState(
                    title = tr("أضف صفاً وطلاباً لتظهر التقارير", "Add a class to unlock reports"),
                    subtitle = tr(
                        "التطبيق لا يعرض أرقاماً وهمية — بمجرد تسجيل الصف والطلاب والعلامات ستظهر الرسوم البيانية والترتيب تلقائياً.",
                        "Zero fake metrics — add your classes, students, and grades to see live charts and rankings.",
                    ),
                    actionLabel = tr("الانتقال إلى الصفوف", "Go to Classes"),
                    onAction = onOpenClasses,
                )
            }
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Section Heading matching Reference Bottom-Center
            item {
                Text(
                    text = tr("التقارير", "Reports"),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            // 3 Top Pastel Summary Cards (Total Students, Avg Grade, Avg Attendance)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatMetricCard(
                        label = tr("إجمالي الطلاب", "Total Students"),
                        value = "$totalStudentsCount",
                        icon = Icons.Filled.Groups,
                        accentColor = ext.statAmberTint,
                        containerColor = ext.statAmberBg,
                        modifier = Modifier.weight(1f).testTag("analytics_stat_students"),
                    )
                    StatMetricCard(
                        label = tr("متوسط الدرجات", "Avg Grade"),
                        value = "${overallAvgScore.roundToInt()}%",
                        icon = Icons.Filled.BarChart,
                        accentColor = ext.statSkyTint,
                        containerColor = ext.statSkyBg,
                        modifier = Modifier.weight(1f).testTag("analytics_stat_avg"),
                    )
                    StatMetricCard(
                        label = tr("متوسط الحضور", "Attendance"),
                        value = "${overallAttendance.roundToInt()}%",
                        icon = Icons.Filled.FactCheck,
                        accentColor = ext.statMintTint,
                        containerColor = ext.statMintBg,
                        modifier = Modifier.weight(1f).testTag("analytics_stat_attendance"),
                    )
                }
            }

            // Subject Performance Bar Chart ("تطور الدرجات") matching Reference Bottom-Center
            item {
                SubjectPerformanceBarChartCard(
                    summaries = allClassSummaries,
                    statSkyTint = ext.statSkyTint,
                    statMintTint = ext.statMintTint,
                    statAmberTint = ext.statAmberTint,
                )
            }

            // Classes Summary Card ("الصفوف") matching Reference Bottom-Center
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DateRange,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = tr("الصفوف", "Classes"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.45f))
                        allClassSummaries.forEachIndexed { idx, itemSummary ->
                            val isSelected = itemSummary.schoolClass.id == selectedClass?.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (isSelected) ext.goldContainer.copy(alpha = 0.25f)
                                        else Color.Transparent
                                    )
                                    .clickable { selectedClassId = itemSummary.schoolClass.id }
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                                    .testTag("analytics_class_row_${itemSummary.schoolClass.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${itemSummary.schoolClass.name} • ${itemSummary.schoolClass.subject}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = tr(
                                            "متوسط %.0f%% • %d طالب",
                                            "Avg %.0f%% • %d students",
                                        ).format(itemSummary.averagePercent, itemSummary.studentCount),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = if (isSelected) ext.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (idx < allClassSummaries.lastIndex) {
                                HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.35f))
                            }
                        }
                    }
                }
            }

            // Detailed Class Filter & Exports
            item {
                SectionHeader(title = tr("تفاصيل الصف المحدد والتصدير", "Selected Class Details & Exports"))
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    classes.forEach { cls ->
                        FilterChip(
                            selected = cls.id == selectedClass?.id,
                            onClick = { selectedClassId = cls.id },
                            label = { Text("${cls.name} • ${cls.subject}") },
                            modifier = Modifier.testTag("analytics_class_chip_${cls.id}"),
                        )
                    }
                }
            }

            if (summary != null) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { exportClassPdf(summary) },
                            colors = ButtonDefaults.buttonColors(containerColor = DeepNavy, contentColor = Color.White),
                            modifier = Modifier.weight(1f).testTag("export_analytics_pdf_button"),
                        ) {
                            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("تصدير PDF", "Export PDF"))
                        }
                        FilledTonalButton(
                            onClick = { exportClassXlsx(summary) },
                            modifier = Modifier.weight(1f).testTag("export_analytics_xlsx_button"),
                        ) {
                            Icon(Icons.Outlined.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("تصدير Excel", "Export XLSX"))
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StatMetricCard(
                            label = tr("نسبة النجاح", "Pass Rate"),
                            value = "%.0f%%".format(summary.passRate),
                            icon = Icons.Filled.CheckCircle,
                            accentColor = ext.success,
                            containerColor = ext.statMintBg,
                            subtitle = tr("الحد الأدنى %.0f%%", "Pass ≥ %.0f%%").format(summary.schoolClass.passPercentage),
                            modifier = Modifier.weight(1f),
                        )
                        StatMetricCard(
                            label = tr("بحاجة لدعم", "Need Support"),
                            value = "${summary.supportNeededStudents.size}",
                            icon = Icons.Filled.WarningAmber,
                            accentColor = if (summary.supportNeededStudents.isNotEmpty()) MaterialTheme.colorScheme.error else ext.success,
                            containerColor = ext.statAmberBg,
                            subtitle = tr("غياب متكرر: ${summary.chronicAbsentStudents.size}", "Chronic absent: ${summary.chronicAbsentStudents.size}"),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Grade Distribution Bar Chart
                item {
                    SectionHeader(title = tr("توزيع الدرجات في الصف", "Grade Distribution"))
                    Spacer(Modifier.height(6.dp))
                    GradeDistributionChartCard(
                        buckets = summary.distributionBuckets,
                    )
                }

                if (summary.supportNeededStudents.isNotEmpty()) {
                    item {
                        SectionHeader(title = tr("طلاب بحاجة لمتابعة ودعم أكاديمي", "Students Needing Academic Support"))
                    }
                    items(summary.supportNeededStudents, key = { "support_${it.student.id}" }) { row ->
                        StudentAlertCard(
                            row = row,
                            reason = tr("النسبة الحالية %.1f%% أقل من حد النجاح", "Score %.1f%% below pass threshold").format(row.weightedPercent),
                            isError = true,
                        )
                    }
                }

                if (summary.chronicAbsentStudents.isNotEmpty()) {
                    item {
                        SectionHeader(title = tr("تنبيه الغياب المتكرر", "Chronic Absenteeism Alert"))
                    }
                    items(summary.chronicAbsentStudents, key = { "absent_${it.student.id}" }) { row ->
                        StudentAlertCard(
                            row = row,
                            reason = tr("${row.absenceCount} غياب • نسبة الحضور %.0f%%", "${row.absenceCount} absences • %.0f%% attendance").format(row.attendancePercent),
                            isError = false,
                        )
                    }
                }

                item {
                    SectionHeader(title = tr("ترتيب الطلاب والأداء الفردي", "Student Rankings & Performance"))
                }

                if (summary.rankedStudents.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        ) {
                            Text(
                                text = tr("لا يوجد طلاب مضافون في هذا الصف بعد.", "No students added to this class yet."),
                                modifier = Modifier.padding(16.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    items(summary.rankedStudents, key = { "rank_${it.student.id}" }) { row ->
                        RankedStudentRowCard(
                            row = row,
                            onExportStudentReport = {
                                val pdf = viewModel.container.exportEngine.exportToPdf(
                                    PrintableDocumentPayload(
                                        title = "تقرير أداء الطالب — ${row.student.fullName}",
                                        schoolHeader = profile?.printHeader?.ifBlank { profile?.institution.orEmpty() }.orEmpty(),
                                        teacherName = profile?.fullName.orEmpty(),
                                        footerText = "${summary.schoolClass.name} • ${summary.schoolClass.subject}",
                                        bodyText = buildString {
                                            appendLine("الاسم الكامل: ${row.student.fullName}")
                                            appendLine("الرمز الداخلي: ${row.student.internalCode}")
                                            appendLine("الصف والمادة: ${summary.schoolClass.name} — ${summary.schoolClass.subject}")
                                            appendLine("الترتيب ضمن الصف: #${row.rank} من ${summary.studentCount}")
                                            appendLine("النسبة الموزونة: %.1f%% (${row.performanceBand})".format(row.weightedPercent))
                                            appendLine("مجموع العلامات: %.1f / %.1f".format(row.totalScore, row.totalMaxScore))
                                            appendLine("نسبة الحضور: %.0f%% (غياب: ${row.absenceCount} • تأخر: ${row.lateCount})".format(row.attendancePercent))
                                            if (row.student.notes.isNotBlank()) appendLine("\nملاحظات المدرس:\n${row.student.notes}")
                                        },
                                        signatureImagePath = profile?.signaturePath.orEmpty(),
                                    )
                                )
                                viewModel.container.exportEngine.shareFile(pdf, "application/pdf")
                                viewModel.showToast("تم تصدير تقرير الطالب PDF")
                            },
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun SubjectPerformanceBarChartCard(
    summaries: List<ClassAnalyticsSummary>,
    statSkyTint: Color,
    statMintTint: Color,
    statAmberTint: Color,
) {
    val ext = LocalMoallemColors.current
    val grouped = remember(summaries) {
        summaries
            .groupBy { it.schoolClass.subject.ifBlank { it.schoolClass.name } }
            .map { (subject, list) ->
                val avg = list.filter { it.studentCount > 0 }.map { it.averagePercent }.takeIf { it.isNotEmpty() }?.average() ?: 0.0
                subject to avg.coerceIn(0.0, 100.0)
            }
            .take(5)
    }
    val barColors = listOf(statSkyTint, statMintTint, DeepNavy, ext.gold, statAmberTint)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Leaderboard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = tr("تطور الدرجات", "Grade Progress"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(164.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                // Y-Axis scale labels (100, 75, 50, 25, 0)
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(end = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    listOf("100", "75", "50", "25", "0").forEach { tick ->
                        Text(
                            text = tick,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Vertical bars per subject
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    grouped.forEachIndexed { idx, (subject, pct) ->
                        val color = barColors[idx % barColors.size]
                        val pctInt = pct.roundToInt()
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            Text(
                                text = "$pctInt",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(28.dp)
                                    .height((105f * (pctInt / 100f).coerceIn(0.08f, 1f)).dp)
                                    .background(color, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (pctInt >= 25) {
                                    Text(
                                        text = "$pctInt",
                                        fontSize = 10.sp,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = subject,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GradeDistributionChartCard(
    buckets: List<Pair<String, Int>>,
) {
    val ext = LocalMoallemColors.current
    val maxCount = (buckets.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
    val barColors = listOf(
        ext.success,
        ext.academicBlue,
        ext.gold,
        ext.warning,
        MaterialTheme.colorScheme.error,
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
            ) {
                val count = buckets.size.coerceAtLeast(1)
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.52f).coerceAtMost(44.dp.toPx())
                buckets.forEachIndexed { idx, (_, value) ->
                    val ratio = value.toFloat() / maxCount.toFloat()
                    val barHeight = (size.height - 16f) * ratio.coerceIn(0.04f, 1f)
                    val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                    val top = size.height - barHeight
                    drawRoundRect(
                        color = barColors[idx % barColors.size],
                        topLeft = Offset(left, top),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(12f, 12f),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround,
            ) {
                buckets.forEach { (label, count) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "$count",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudentAlertCard(
    row: StudentComputedSummary,
    reason: String,
    isError: Boolean,
) {
    val ext = LocalMoallemColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isError) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
            else ext.warningContainer.copy(alpha = 0.45f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.ReportProblem,
                contentDescription = null,
                tint = if (isError) MaterialTheme.colorScheme.error else ext.warning,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(row.student.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun RankedStudentRowCard(
    row: StudentComputedSummary,
    onExportStudentReport: () -> Unit,
) {
    val ext = LocalMoallemColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (row.rank <= 3) ext.goldContainer else MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Text(
                    text = "#${row.rank}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (row.rank <= 3) ext.onGoldContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.student.fullName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = tr(
                        "التحصيل: %s • الحضور: %.0f%%",
                        "Grade: %s • Attendance: %.0f%%",
                    ).format(
                        if (row.totalMaxScore > 0) "%.1f%% (${row.performanceBand})".format(row.weightedPercent) else "—",
                        row.attendancePercent,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onExportStudentReport,
                modifier = Modifier.testTag("export_student_pdf_${row.student.id}"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.PictureAsPdf,
                    contentDescription = tr("تصدير تقرير الطالب", "Export student report"),
                    tint = ext.gold,
                )
            }
        }
    }
}
