package com.example.feature.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MoallemRoutes
import com.example.MoallemViewModel
import com.example.designsystem.*
import com.example.feature.auth.signOutFromGoogle
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.ChampagneGoldBright
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.LocalMoallemColors
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

private data class MoreMenuItemSpec(
    val route: String,
    val titleAr: String,
    val titleEn: String,
    val icon: ImageVector,
    val iconTint: Color,
    val badge: String? = null,
    val subtitle: String? = null,
    val tag: String,
)

@Composable
fun ToolsHubScreen(
    viewModel: MoallemViewModel,
    onNavigateRoute: (String) -> Unit,
) {
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    val library by viewModel.libraryResources.collectAsStateWithLifecycle()
    val schedule by viewModel.scheduleEvents.collectAsStateWithLifecycle()
    val gradingSessions by viewModel.gradingSessions.collectAsStateWithLifecycle()
    val localModels by viewModel.localModels.collectAsStateWithLifecycle()
    val activeLocalModel by viewModel.activeLocalModel.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val aiConfig by viewModel.aiConfig.collectAsStateWithLifecycle()
    val userEntitlement by viewModel.userEntitlement.collectAsStateWithLifecycle()

    val ext = LocalMoallemColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val currentUser = Firebase.auth.currentUser

    val pendingGradingCount = gradingSessions.count { !it.teacherApproved }
    val activeEventsCount = schedule.count { !it.isCompleted }
    val downloadingModelsCount = localModels.count { it.status == "DOWNLOADING" || it.status == "QUEUED" }

    val teachingTools = listOf(
        MoreMenuItemSpec(
            route = MoallemRoutes.CLASSES,
            titleAr = "العلامات والحضور",
            titleEn = "Grades & Attendance",
            icon = Icons.Outlined.Badge,
            iconTint = MaterialTheme.colorScheme.primary,
            tag = "more_grades_attendance",
        ),
        MoreMenuItemSpec(
            route = MoallemRoutes.EXAMS,
            titleAr = "الامتحانات وبنك الأسئلة",
            titleEn = "Exams & Question Bank",
            icon = Icons.Outlined.Quiz,
            iconTint = MaterialTheme.colorScheme.primary,
            tag = "more_exams",
        ),
        MoreMenuItemSpec(
            route = MoallemRoutes.GRADING,
            titleAr = "التصحيح الذكي بالصور (OCR)",
            titleEn = "AI Paper Grading (OCR)",
            icon = Icons.Outlined.DocumentScanner,
            iconTint = ext.gold,
            badge = if (pendingGradingCount > 0) "$pendingGradingCount" else null,
            tag = "more_ai_grading",
        ),
        MoreMenuItemSpec(
            route = MoallemRoutes.OCR_SCANNER,
            titleAr = "ماسح الكتب والمستندات بالذكاء",
            titleEn = "Textbook & Worksheet AI OCR",
            icon = Icons.Outlined.CenterFocusStrong,
            iconTint = ext.academicBlue,
            tag = "more_ocr_scanner",
        ),
        MoreMenuItemSpec(
            route = MoallemRoutes.LIBRARY,
            titleAr = "المكتبة التعليمية",
            titleEn = "Educational Library",
            icon = Icons.Outlined.BarChart,
            iconTint = MaterialTheme.colorScheme.primary,
            badge = if (library.isNotEmpty()) "${library.size}" else null,
            tag = "more_library",
        ),
        MoreMenuItemSpec(
            route = MoallemRoutes.DOCUMENTS,
            titleAr = "المستندات والطباعة",
            titleEn = "Documents & Print Studio",
            icon = Icons.Outlined.Folder,
            iconTint = MaterialTheme.colorScheme.primary,
            badge = if (documents.isNotEmpty()) "${documents.size}" else null,
            tag = "more_documents",
        ),
        MoreMenuItemSpec(
            route = MoallemRoutes.CALENDAR,
            titleAr = "التقويم الدراسي",
            titleEn = "Academic Calendar",
            icon = Icons.Outlined.CalendarMonth,
            iconTint = MaterialTheme.colorScheme.primary,
            badge = if (activeEventsCount > 0) "$activeEventsCount" else null,
            tag = "more_calendar",
        ),
    )

    val systemTools = buildList {
        if (isAdmin) {
            add(
                MoreMenuItemSpec(
                    route = MoallemRoutes.ADMIN_PANEL,
                    titleAr = "لوحة تحكم الأدمن",
                    titleEn = "Admin Control Panel",
                    icon = Icons.Filled.AdminPanelSettings,
                    iconTint = ChampagneGold,
                    badge = "ADMIN",
                    subtitle = tr("تخصيص الميزات والأسعار وتفعيل البرو", "Manage AI features, pricing & PRO users"),
                    tag = "more_admin_panel",
                )
            )
        }
        add(
            MoreMenuItemSpec(
                route = MoallemRoutes.CLOUD_SERVER,
                titleAr = "حالة خادم الذكاء السحابي",
                titleEn = "Cloud AI Server Status",
                icon = Icons.Outlined.CloudDone,
                iconTint = ext.gold,
                badge = tr("متصل", "Server"),
                subtitle = tr("فحص اتصال خادم التطبيق والجاهزية بدون مفاتيح", "Check cloud server connection & readiness"),
                tag = "more_cloud_server_status",
            )
        )
        add(
            MoreMenuItemSpec(
                route = MoallemRoutes.MODELS,
                titleAr = "النماذج المحلية (Offline AI)",
                titleEn = "Local On-Device Models",
                icon = Icons.Outlined.Downloading,
                iconTint = ext.academicBlue,
                badge = when {
                    downloadingModelsCount > 0 -> tr("جارٍ التحميل", "Downloading")
                    activeLocalModel != null -> tr("مفعّل", "Active")
                    else -> null
                },
                tag = "more_local_models",
            )
        )
        add(
            MoreMenuItemSpec(
                route = MoallemRoutes.BACKUP,
                titleAr = "النسخ الاحتياطي",
                titleEn = "Folder Backup & Restore",
                icon = Icons.Outlined.CloudUpload,
                iconTint = ext.success,
                tag = "more_backup",
            )
        )
        add(
            MoreMenuItemSpec(
                route = MoallemRoutes.PROFILE,
                titleAr = "ملف المدرس والتوقيع",
                titleEn = "Teacher Profile & Signature",
                icon = Icons.Outlined.AccountCircle,
                iconTint = MaterialTheme.colorScheme.primary,
                subtitle = profile?.fullName?.takeIf { it.isNotBlank() },
                tag = "more_profile",
            )
        )
        add(
            MoreMenuItemSpec(
                route = MoallemRoutes.SETTINGS,
                titleAr = "الإعدادات",
                titleEn = "Settings",
                icon = Icons.Outlined.Settings,
                iconTint = MaterialTheme.colorScheme.primary,
                tag = "more_settings",
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        MoallemBrandTopBar(
            actions = {
                IconButton(
                    onClick = { onNavigateRoute(MoallemRoutes.SETTINGS) },
                    modifier = Modifier.testTag("more_topbar_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = tr("الإعدادات", "Settings"),
                        tint = Color.White,
                    )
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text(
                    text = tr("المزيد", "More"),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            // Account & Plan Status Card
            item {
                val doc = userEntitlement
                val isPro = doc?.isPro() == true
                val remaining = doc?.remainingUses(aiConfig) ?: aiConfig.freeUsageLimit
                val limit = doc?.effectiveLimit(aiConfig) ?: aiConfig.freeUsageLimit

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = DeepNavy),
                    border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.65f)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentUser?.displayName?.takeIf { it.isNotBlank() }
                                        ?: tr("حساب المعلم", "Teacher Account"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = currentUser?.email ?: "",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            StatusBadge(
                                text = when {
                                    isAdmin -> "ADMIN"
                                    isPro -> "PRO"
                                    else -> tr("مجاني", "FREE")
                                },
                                containerColor = if (isAdmin || isPro) ChampagneGoldBright else Color.White.copy(alpha = 0.18f),
                                contentColor = if (isAdmin || isPro) DeepNavy else Color.White,
                            )
                        }

                        Text(
                            text = if (isAdmin) {
                                tr("صلاحية الأدمن الكاملة • استخدام الذكاء غير محدود", "Full Admin privileges • Unlimited AI usage")
                            } else {
                                tr(
                                    "رصيد الذكاء السحابي المتبقي: $remaining من $limit • بياناتك محلية 100% على جهازك",
                                    "Remaining Cloud AI uses: $remaining / $limit • Your data stays 100% local",
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.88f),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { viewModel.openProUpgradeSheet("") },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ChampagneGoldBright,
                                    contentColor = DeepNavy,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("more_upgrade_plan_button"),
                            ) {
                                Icon(Icons.Filled.WorkspacePremium, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isAdmin) tr("عرض الباقة", "View Plan")
                                    else if (isPro) tr("تفاصيل البرو", "PRO Plan")
                                    else tr("ترقية إلى PRO", "Upgrade to PRO"),
                                    maxLines = 1,
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            OutlinedButton(
                                onClick = { signOutFromGoogle(credentialManager, scope) },
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("more_sign_out_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = tr("تسجيل الخروج", "Sign out"),
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(tr("خروج", "Sign out"))
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Build,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = tr("أدوات التدريس", "Teaching Tools"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            item {
                GroupedMoreMenuCard(
                    items = teachingTools,
                    onClickItem = { onNavigateRoute(it.route) },
                )
            }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SettingsSuggest,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = tr("إعدادات النظام والذكاء", "System & AI Settings"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            item {
                GroupedMoreMenuCard(
                    items = systemTools,
                    onClickItem = { onNavigateRoute(it.route) },
                )
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun GroupedMoreMenuCard(
    items: List<MoreMenuItemSpec>,
    onClickItem: (MoreMenuItemSpec) -> Unit,
) {
    val ext = LocalMoallemColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            items.forEachIndexed { idx, spec ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onClickItem(spec) }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag(spec.tag),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = spec.icon,
                        contentDescription = tr(spec.titleAr, spec.titleEn),
                        tint = spec.iconTint,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr(spec.titleAr, spec.titleEn),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!spec.subtitle.isNullOrBlank()) {
                            Text(
                                text = spec.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (!spec.badge.isNullOrBlank()) {
                        StatusBadge(
                            text = spec.badge,
                            containerColor = ext.goldContainer,
                            contentColor = ext.onGoldContainer,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (idx < items.lastIndex) {
                    HorizontalDivider(
                        color = ext.cardBorder.copy(alpha = 0.4f),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }
}
