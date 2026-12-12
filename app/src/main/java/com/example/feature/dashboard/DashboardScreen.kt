package com.example.feature.dashboard

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.MoallemRoutes
import com.example.MoallemViewModel
import com.example.NotificationItem
import com.example.core.VoiceActionIntent
import com.example.core.VoiceCommandParser
import com.example.data.MoallemRepository
import com.example.designsystem.*
import com.example.ui.theme.ChampagneGoldBright
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.LocalMoallemColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: MoallemViewModel,
    onNavigateRoute: (String) -> Unit,
    onVoiceAskAi: (String, String) -> Unit,
) {
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val classes by viewModel.classes.collectAsStateWithLifecycle()
    val students by viewModel.allStudents.collectAsStateWithLifecycle()
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    val schedule by viewModel.scheduleEvents.collectAsStateWithLifecycle()
    val gradingSessions by viewModel.gradingSessions.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    val ext = LocalMoallemColors.current
    val context = LocalContext.current

    var showNotificationsSheet by remember { mutableStateOf(false) }
    var isVoiceListening by remember { mutableStateOf(false) }
    var sensitiveVoiceWarning by remember { mutableStateOf<String?>(null) }

    val todayIso = remember { MoallemRepository.todayIso() }
    val formattedDate = remember(prefs.isArabic) {
        val locale = if (prefs.isArabic) Locale("ar") else Locale.US
        SimpleDateFormat("EEEE، d MMMM yyyy م", locale).format(Date())
    }
    val greetingLead = remember(prefs.isArabic) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (prefs.isArabic) {
            if (hour < 12) "صباح الخير،" else "مساء الخير،"
        } else {
            if (hour < 12) "Good morning," else "Good afternoon,"
        }
    }

    val todayEvents = remember(schedule, todayIso) { schedule.filter { it.dateIso == todayIso } }
    val pendingTasks = remember(schedule) {
        schedule.filter { !it.isCompleted && (it.eventType == "TASK" || it.eventType == "HOMEWORK") }
    }
    val pendingGrading = remember(gradingSessions) { gradingSessions.count { !it.teacherApproved } }

    fun handleSpokenText(spoken: String) {
        when (val intent = VoiceCommandParser.parse(spoken)) {
            is VoiceActionIntent.AskAiAssistant -> onVoiceAskAi(intent.taskCategory, intent.prompt)
            is VoiceActionIntent.OpenExamBuilder -> {
                viewModel.showToast("فتح مختبر الامتحانات: ${intent.rawRequest}")
                onNavigateRoute(MoallemRoutes.EXAMS)
            }
            is VoiceActionIntent.MarkStudentAbsent -> viewModel.markStudentAbsentByNameHint(intent.studentNameHint)
            is VoiceActionIntent.ShowClassResults -> onNavigateRoute(MoallemRoutes.CLASSES)
            is VoiceActionIntent.GenerateTopStudentsReport -> onNavigateRoute(MoallemRoutes.ANALYTICS)
            is VoiceActionIntent.RequiresConfirmation -> sensitiveVoiceWarning = intent.warning
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            viewModel.container.voiceController.startListening(
                isArabic = prefs.isArabic,
                onResult = ::handleSpokenText,
                onError = { viewModel.showToast(it) },
                onListeningChanged = { isVoiceListening = it },
            )
        } else {
            viewModel.showToast("صلاحية الميكروفون مطلوبة لاستخدام المساعد الصوتي")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Exact Reference Top Bar (#0B213F) with Moallem Emblem, Bell Badge & Circular Teacher Avatar
        MoallemBrandTopBar(
            actions = {
                IconButton(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            viewModel.container.voiceController.startListening(
                                isArabic = prefs.isArabic,
                                onResult = ::handleSpokenText,
                                onError = { viewModel.showToast(it) },
                                onListeningChanged = { isVoiceListening = it },
                            )
                        } else {
                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    modifier = Modifier.testTag("dashboard_voice_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = tr("المساعد الصوتي", "Voice Assistant"),
                        tint = if (isVoiceListening) ChampagneGoldBright else Color.White.copy(alpha = 0.85f),
                    )
                }

                BadgedBox(
                    badge = {
                        if (notifications.isNotEmpty()) {
                            Badge(containerColor = Color(0xFFE05252), contentColor = Color.White) {
                                Text("${notifications.size}")
                            }
                        }
                    }
                ) {
                    IconButton(
                        onClick = { showNotificationsSheet = true },
                        modifier = Modifier.testTag("dashboard_notifications_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Notifications,
                            contentDescription = tr("الإشعارات", "Notifications"),
                            tint = Color.White,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, ChampagneGoldBright, CircleShape)
                        .background(Color(0xFF1A3A63))
                        .clickable { onNavigateRoute(MoallemRoutes.PROFILE) }
                        .testTag("dashboard_avatar_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!profile?.avatarUri.isNullOrBlank()) {
                        AsyncImage(
                            model = profile!!.avatarUri,
                            contentDescription = tr("الملف الشخصي", "Profile"),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = tr("الملف الشخصي", "Profile"),
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Reference Warm Editorial Greeting Strip (Books + Graduation Cap + Motto)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(ext.heroTint, MaterialTheme.colorScheme.background)
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = greetingLead,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = profile?.fullName?.ifBlank { tr("أستاذنا الفاضل", "Educator") }
                                    ?: tr("أستاذنا الفاضل", "Educator"),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarMonth,
                                    contentDescription = null,
                                    tint = ext.gold,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = formattedDate,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                EditorialBooksCapIllustration(
                                    modifier = Modifier.size(width = 104.dp, height = 74.dp),
                                )
                                Text(
                                    text = tr("بالعلم ... نصنع مستقبلاً أفضل", "With knowledge we build a brighter future"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    modifier = Modifier.widthIn(max = 128.dp),
                                )
                            }
                        }
                    }
                }
            }

            // 2. Reference Today's Schedule Card (Deep Navy Top Strip + White Rows + Grade Badges)
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Deep Navy Header Strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DeepNavy)
                                .clickable { onNavigateRoute(MoallemRoutes.CALENDAR) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DateRange,
                                    contentDescription = null,
                                    tint = ChampagneGoldBright,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = tr("جدول اليوم", "Today's Schedule"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = tr("${todayEvents.size} حصص دراسية", "${todayEvents.size} sessions"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFFE0E7F3),
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        if (todayEvents.isEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigateRoute(MoallemRoutes.CALENDAR) }
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = tr("لا توجد حصص مسجلة لليوم. اضغط لإضافة حصة.", "No lessons scheduled today. Tap to add."),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = tr("+ إضافة", "+ Add"),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ext.gold,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        } else {
                            todayEvents.take(3).forEachIndexed { idx, ev ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = ext.cardBorder.copy(alpha = 0.6f),
                                    )
                                }
                                val badgeBg = when (idx % 3) {
                                    0 -> ext.statSkyBg
                                    1 -> ext.statMintBg
                                    else -> ext.statLavenderBg
                                }
                                val badgeFg = when (idx % 3) {
                                    0 -> ext.statSkyTint
                                    1 -> ext.statMintTint
                                    else -> ext.statLavenderTint
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onNavigateRoute(MoallemRoutes.CALENDAR) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Schedule,
                                            contentDescription = null,
                                            tint = ext.gold,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = "${ev.startTime} - ${ev.endTime}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            text = ev.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = ev.subjectName.ifBlank { ev.eventType },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    StatusBadge(
                                        text = ev.subjectName.ifBlank { ev.eventType }.take(10),
                                        containerColor = badgeBg,
                                        contentColor = badgeFg,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Reference 4 Pastel Stat Cards in Single Horizontal Row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatMetricCard(
                        label = tr("الصفوف", "Classes"),
                        value = "${classes.size}",
                        icon = Icons.Filled.School,
                        accentColor = ext.statLavenderTint,
                        containerColor = ext.statLavenderBg,
                        onClick = { onNavigateRoute(MoallemRoutes.CLASSES) },
                        modifier = Modifier.weight(1f),
                    )
                    StatMetricCard(
                        label = tr("الطلاب", "Students"),
                        value = "${students.size}",
                        icon = Icons.Filled.Groups,
                        accentColor = ext.statSkyTint,
                        containerColor = ext.statSkyBg,
                        onClick = { onNavigateRoute(MoallemRoutes.CLASSES) },
                        modifier = Modifier.weight(1f),
                    )
                    StatMetricCard(
                        label = tr("واجبات للتصحيح", "To Grade"),
                        value = "$pendingGrading",
                        icon = Icons.Filled.Description,
                        accentColor = ext.statAmberTint,
                        containerColor = ext.statAmberBg,
                        onClick = { onNavigateRoute(MoallemRoutes.GRADING) },
                        modifier = Modifier.weight(1f),
                    )
                    StatMetricCard(
                        label = tr("مهام معلقة", "Pending"),
                        value = "${pendingTasks.size}",
                        icon = Icons.Filled.AssignmentTurnedIn,
                        accentColor = ext.statMintTint,
                        containerColor = ext.statMintBg,
                        onClick = { onNavigateRoute(MoallemRoutes.CALENDAR) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // 4. Reference Quick Shortcuts Section (4 Square White Cards)
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = ext.gold,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = tr("اختصارات سريعة", "Quick Shortcuts"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QuickSquareShortcut(
                            label = tr("إنشاء امتحان", "Create Exam"),
                            icon = Icons.Outlined.PostAdd,
                            boxColor = DeepNavy,
                            onClick = { onNavigateRoute(MoallemRoutes.EXAMS) },
                            modifier = Modifier.weight(1f),
                        )
                        QuickSquareShortcut(
                            label = tr("تسجيل حضور", "Attendance"),
                            icon = Icons.Filled.Groups,
                            boxColor = Color(0xFF1D7448),
                            onClick = { onNavigateRoute(MoallemRoutes.CLASSES) },
                            modifier = Modifier.weight(1f),
                        )
                        QuickSquareShortcut(
                            label = tr("تحضير درس", "Lesson Prep"),
                            icon = Icons.Filled.MenuBook,
                            boxColor = Color(0xFF426EA8),
                            onClick = { onNavigateRoute(MoallemRoutes.AI) },
                            modifier = Modifier.weight(1f),
                        )
                        QuickSquareShortcut(
                            label = tr("ماسح الكتب OCR", "Groq OCR"),
                            icon = Icons.Filled.DocumentScanner,
                            boxColor = Color(0xFFB5892E),
                            onClick = { onNavigateRoute(MoallemRoutes.OCR_SCANNER) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // 5. Reference Recent Documents Horizontal Cards
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = ext.gold,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = tr("آخر المستندات", "Recent Documents"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        TextButton(onClick = { onNavigateRoute(MoallemRoutes.DOCUMENTS) }) {
                            Text(tr("عرض الكل", "View All"))
                        }
                    }

                    if (documents.isEmpty()) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clickable { onNavigateRoute(MoallemRoutes.DOCUMENTS) },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ext.cardBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ext.goldContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Outlined.PostAdd, contentDescription = null, tint = ext.onGoldContainer)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        tr("استوديو المستندات جاهز", "Document Studio Ready"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        tr("أنشئ مستند PDF أو Word أو امسح كتاباً عبر Groq OCR", "Create PDF/Word or scan pages with Groq OCR"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                            }
                        }
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(documents.take(6), key = { it.id }) { doc ->
                                val (badgeLabel, badgeColor) = when {
                                    doc.templateType.contains("EXAM", true) -> "PDF" to Color(0xFFD93F31)
                                    doc.templateType.contains("GRADE", true) -> "XLS" to Color(0xFF1F7A47)
                                    doc.templateType.contains("LESSON", true) -> "DOC" to Color(0xFF2B6CB0)
                                    else -> "DOC" to Color(0xFFD97706)
                                }
                                Card(
                                    modifier = Modifier
                                        .width(146.dp)
                                        .clickable { onNavigateRoute(MoallemRoutes.DOCUMENTS) },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, ext.cardBorder),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Surface(
                                                color = badgeColor,
                                                shape = RoundedCornerShape(6.dp),
                                            ) {
                                                Text(
                                                    text = badgeLabel,
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                )
                                            }
                                        }
                                        Text(
                                            text = doc.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = doc.templateType,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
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

    if (showNotificationsSheet) {
        ModalBottomSheet(onDismissRequest = { showNotificationsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(tr("مركز الإشعارات والتنبيهات", "Notification Center"), style = MaterialTheme.typography.headlineSmall)
                if (notifications.isEmpty()) {
                    Text(
                        tr("لا توجد تنبيهات عاجلة حالياً. كل شيء منظم!", "No urgent alerts right now."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    notifications.forEach { n ->
                        NotificationRow(item = n, onClick = {
                            showNotificationsSheet = false
                            when (n.category) {
                                "GRADING" -> onNavigateRoute(MoallemRoutes.GRADING)
                                "BACKUP" -> onNavigateRoute(MoallemRoutes.BACKUP)
                                "STORAGE" -> onNavigateRoute(MoallemRoutes.SETTINGS)
                                else -> onNavigateRoute(MoallemRoutes.CALENDAR)
                            }
                        })
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (sensitiveVoiceWarning != null) {
        ConfirmDangerDialog(
            title = tr("تأكيد عملية صوتية حساسة", "Confirm Sensitive Voice Command"),
            message = sensitiveVoiceWarning!!,
            confirmLabel = tr("فهمت", "Understood"),
            onConfirm = { sensitiveVoiceWarning = null },
            onDismiss = { sensitiveVoiceWarning = null },
        )
    }
}

@Composable
private fun QuickSquareShortcut(
    label: String,
    icon: ImageVector,
    boxColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalMoallemColors.current
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.cardBorder),
        shadowElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(boxColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NotificationRow(item: NotificationItem, onClick: () -> Unit) {
    val ext = LocalMoallemColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = if (item.urgent) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (item.urgent) Icons.Outlined.WarningAmber else Icons.Outlined.NotificationsActive,
                contentDescription = null,
                tint = if (item.urgent) MaterialTheme.colorScheme.error else ext.gold,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
