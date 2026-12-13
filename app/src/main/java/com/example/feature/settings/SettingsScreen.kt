package com.example.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MoallemViewModel
import com.example.core.ImageStorageOptimizer
import com.example.data.WhatsAppSupportHelper
import com.example.designsystem.*
import com.example.feature.auth.signOutFromGoogle
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.LocalMoallemColors
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun SettingsScreen(
    viewModel: MoallemViewModel,
    onBack: () -> Unit,
    onOpenLocalModels: () -> Unit = {},
    onOpenGroqModels: () -> Unit = {},
    onOpenAdminPanel: () -> Unit = {},
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val readiness by viewModel.deviceReadiness.collectAsStateWithLifecycle()
    val activeLocalModel by viewModel.activeLocalModel.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val aiConfig by viewModel.aiConfig.collectAsStateWithLifecycle()
    val userEntitlement by viewModel.userEntitlement.collectAsStateWithLifecycle()
    val mediaFootprintBytes by viewModel.mediaFootprintBytes.collectAsStateWithLifecycle()
    val ext = LocalMoallemColors.current

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val currentUser = Firebase.auth.currentUser

    var showPinDialog by remember { mutableStateOf(false) }
    var showGuideExpanded by remember { mutableStateOf(false) }
    var groqKeyInput by remember(prefs.customGroqApiKey) { mutableStateOf(prefs.customGroqApiKey) }

    LaunchedEffect(Unit) {
        viewModel.refreshMediaFootprint()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        MoallemTopBar(
            title = tr("الإعدادات ودليل الاستخدام", "Settings & User Guide"),
            subtitle = tr("مُعلِّم PRO — التخصيص والذكاء الهجين والأمان", "MOALLEM AI — Personalization, Hybrid AI & Security"),
            onBack = onBack,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 0. Firebase Account, Plan & Admin Controls
            item {
                val doc = userEntitlement
                val isPro = doc?.isPro() == true
                val remaining = doc?.remainingUses(aiConfig) ?: aiConfig.freeUsageLimit
                val limit = doc?.effectiveLimit(aiConfig) ?: aiConfig.freeUsageLimit

                SectionHeader(title = tr("الحساب والاشتراك والصلاحيات", "Account, Subscription & Access"))
                Spacer(Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.55f)),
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
                                    text = currentUser?.email ?: tr("مستخدم مسجّل", "Signed-in user"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (isAdmin) {
                                        tr("حساب الأدمن الموثّق • وصول كامل غير محدود", "Verified Admin Account • Unlimited access")
                                    } else {
                                        tr(
                                            "الباقة: ${if (isPro) "PRO" else "مجانية"} • المتبقي: $remaining من $limit",
                                            "Plan: ${if (isPro) "PRO" else "FREE"} • Remaining: $remaining / $limit",
                                        )
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            StatusBadge(
                                text = when {
                                    isAdmin -> "ADMIN"
                                    isPro -> "PRO"
                                    else -> "FREE"
                                },
                                containerColor = ext.goldContainer,
                                contentColor = ext.onGoldContainer,
                            )
                        }

                        Text(
                            text = tr(
                                "بيانات الصفوف والطلاب والامتحانات محفوظة محلياً على جهازك فقط ولا تُرفع إلى السحابة.",
                                "Classes, students, grades, and exams are stored 100% locally on your device.",
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.success,
                        )

                        if (isAdmin) {
                            Button(
                                onClick = onOpenAdminPanel,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_open_admin_panel_button"),
                            ) {
                                Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(tr("فتح لوحة تحكم الأدمن", "Open Admin Control Panel"))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = { viewModel.openProUpgradeSheet("") },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_open_upgrade_button"),
                            ) {
                                Icon(Icons.Filled.WorkspacePremium, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(tr("تفاصيل الباقة والترقية", "Plan & Upgrade"))
                            }

                            OutlinedButton(
                                onClick = { signOutFromGoogle(credentialManager, scope) },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("settings_sign_out_button"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(tr("تسجيل الخروج", "Sign Out"))
                            }
                        }

                        val whatsappDisplay = aiConfig.effectiveWhatsAppContact()
                        OutlinedButton(
                            onClick = {
                                val opened = WhatsAppSupportHelper.openWhatsAppChat(
                                    context = context,
                                    rawContact = whatsappDisplay,
                                    message = "مرحباً أستاذ أحمد، أتواصل بخصوص تطبيق مُعلِّم PRO (${currentUser?.email ?: ""}).",
                                )
                                if (!opened) {
                                    viewModel.showToast("تعذر فتح واتساب — تواصل مع الرقم: $whatsappDisplay")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_whatsapp_support_button"),
                        ) {
                            Icon(Icons.Filled.SupportAgent, contentDescription = null, tint = ext.success, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(tr("تواصل مع الدعم / التفعيل عبر واتساب: $whatsappDisplay", "WhatsApp Support: $whatsappDisplay"))
                        }
                    }
                }
            }

            // 1. Language & Appearance
            item {
                SectionHeader(title = tr("اللغة والمظهر وحجم الخط", "Language, Theme & Font Size"))
                Spacer(Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(tr("لغة الواجهة واتجاه النص", "Interface Language & Direction"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = prefs.isArabic,
                                onClick = { viewModel.setArabic(true) },
                                shape = SegmentedButtonDefaults.itemShape(0, 2),
                                modifier = Modifier.testTag("lang_ar_button"),
                            ) { Text("العربية (RTL)") }
                            SegmentedButton(
                                selected = !prefs.isArabic,
                                onClick = { viewModel.setArabic(false) },
                                shape = SegmentedButtonDefaults.itemShape(1, 2),
                                modifier = Modifier.testTag("lang_en_button"),
                            ) { Text("English (LTR)") }
                        }

                        HorizontalDivider()

                        Text(
                            text = tr("لغة الأسئلة الافتراضية في الامتحانات", "Default Exam Question Language"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            com.example.core.QuestionLanguage.entries.forEach { qLang ->
                                val shortLabel = when (qLang) {
                                    com.example.core.QuestionLanguage.AR -> "العربية"
                                    com.example.core.QuestionLanguage.EN -> "English"
                                    com.example.core.QuestionLanguage.FR -> "Français"
                                    com.example.core.QuestionLanguage.BILINGUAL -> "ثنائي"
                                }
                                FilterChip(
                                    selected = prefs.defaultQuestionLanguage == qLang.code,
                                    onClick = { viewModel.setDefaultQuestionLanguage(qLang.code) },
                                    label = { Text(shortLabel, maxLines = 1) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("default_q_lang_${qLang.code.lowercase()}"),
                                )
                            }
                        }

                        Text(
                            text = tr("لغة الأعداد والأرقام الافتراضية", "Default Numeral System"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            com.example.core.NumeralStyle.entries.forEachIndexed { idx, style ->
                                SegmentedButton(
                                    selected = prefs.defaultNumeralStyle == style.code,
                                    onClick = { viewModel.setDefaultNumeralStyle(style.code) },
                                    shape = SegmentedButtonDefaults.itemShape(idx, com.example.core.NumeralStyle.entries.size),
                                    modifier = Modifier.testTag("default_numeral_${style.code.lowercase()}"),
                                ) { Text(tr(style.labelAr, style.labelEn), maxLines = 1) }
                            }
                        }

                        HorizontalDivider()

                        Text(tr("المظهر", "Theme Mode"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            val themes = listOf(
                                "SYSTEM" to tr("النظام", "System"),
                                "LIGHT" to tr("نهاري", "Light"),
                                "DARK" to tr("ليلي", "Dark"),
                            )
                            themes.forEachIndexed { idx, (code, label) ->
                                SegmentedButton(
                                    selected = prefs.themeMode == code,
                                    onClick = { viewModel.setThemeMode(code) },
                                    shape = SegmentedButtonDefaults.itemShape(idx, themes.size),
                                    modifier = Modifier.testTag("theme_${code.lowercase()}_button"),
                                ) { Text(label) }
                            }
                        }

                        Text(
                            text = tr("حجم الخط: ${(prefs.fontScale * 100).toInt()}%", "Font Scale: ${(prefs.fontScale * 100).toInt()}%"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                0.90f to tr("صغير", "Small"),
                                1.00f to tr("قياسي", "Normal"),
                                1.12f to tr("كبير", "Large"),
                                1.25f to tr("مريح جداً", "XL"),
                            ).forEach { (scale, label) ->
                                FilterChip(
                                    selected = kotlin.math.abs(prefs.fontScale - scale) < 0.03f,
                                    onClick = { viewModel.setFontScale(scale) },
                                    label = { Text(label) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            // 2. Groq AI API & Local Models + Device Readiness
            item {
                SectionHeader(title = tr("محرك Groq AI الحصري وفحص الجهاز", "Groq AI Engine & Device Readiness"))
                Spacer(Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.academicBlue.copy(alpha = 0.45f)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(tr("أولوية تشغيل الذكاء الاصطناعي", "AI Execution Priority"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = prefs.preferredAiMode != "OFFLINE_ONLY",
                                onClick = { viewModel.setPreferredAiMode("LOCAL_FIRST") },
                                shape = SegmentedButtonDefaults.itemShape(0, 2),
                                modifier = Modifier.testTag("ai_mode_hybrid_button"),
                            ) { Text(tr("محلي + Groq AI", "Local + Groq AI")) }
                            SegmentedButton(
                                selected = prefs.preferredAiMode == "OFFLINE_ONLY",
                                onClick = { viewModel.setPreferredAiMode("OFFLINE_ONLY") },
                                shape = SegmentedButtonDefaults.itemShape(1, 2),
                                modifier = Modifier.testTag("ai_mode_offline_button"),
                            ) { Text(tr("محلي 100% فقط", "Offline Only")) }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                tr(
                                    "تفعيل الذكاء السحابي عبر Groq API فقط (GROQ_API_KEY)",
                                    "Enable Cloud AI strictly via Groq API (GROQ_API_KEY)",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = prefs.allowCloudAiFallback,
                                onCheckedChange = { viewModel.setAllowCloudAiFallback(it) },
                            )
                        }

                        OutlinedTextField(
                            value = groqKeyInput,
                            onValueChange = { groqKeyInput = it },
                            label = { Text(tr("مفتاح GROQ_API_KEY (gsk_...)", "GROQ_API_KEY (gsk_...)")) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_groq_key_input"),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = { viewModel.updateCustomGroqApiKey(groqKeyInput) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_save_groq_key_button"),
                            ) {
                                Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(tr("حفظ المفتاح", "Save Key"), maxLines = 1)
                            }
                            Button(
                                onClick = onOpenGroqModels,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_open_groq_models_button"),
                            ) {
                                Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(tr("نماذج Groq", "Groq Models"), maxLines = 1)
                            }
                        }

                        FilledTonalButton(
                            onClick = onOpenLocalModels,
                            modifier = Modifier.fillMaxWidth().testTag("settings_open_local_models_button"),
                        ) {
                            Icon(Icons.Filled.Downloading, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = activeLocalModel?.let { tr("إدارة النماذج المحلية (النشط: ${it.name})", "Manage Local Models (${it.name})") }
                                    ?: tr("فتح مدير تحميل النماذج المحلية في الخلفية", "Open Local AI Model Manager"),
                                maxLines = 1,
                            )
                        }

                        HorizontalDivider()

                        Text(tr("تخزين الصور الذكي (صيغة WebP المضغوطة)", "Smart WebP Image Compression"), style = MaterialTheme.typography.labelLarge, color = ext.success, fontWeight = FontWeight.Bold)
                        Text(
                            text = tr(
                                "تم ضغط ${prefs.compressedImagesCount} صورة بصيغة WebP لتوفير ${ImageStorageOptimizer.formatBytesSummary(prefs.savedImageBytesTotal)} من مساحة هاتفك • الحجم الحالي للوسائط: ${ImageStorageOptimizer.formatBytesSummary(mediaFootprintBytes)}",
                                "${prefs.compressedImagesCount} images compressed to WebP (${ImageStorageOptimizer.formatBytesSummary(prefs.savedImageBytesTotal)} saved) • Current media: ${ImageStorageOptimizer.formatBytesSummary(mediaFootprintBytes)}",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = { viewModel.clearImageTempCache() },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_clear_webp_cache_button"),
                        ) {
                            Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(tr("تنظيف مخلفات الصور المؤقتة", "Clear Temp Image Cache"))
                        }

                        HorizontalDivider()

                        Text(tr("جاهزية العتاد المحلي على جهازك", "Device Hardware Inspection"), style = MaterialTheme.typography.labelLarge, color = ext.academicBlue, fontWeight = FontWeight.Bold)
                        Text(
                            text = tr(
                                "الذاكرة RAM: %.1f GB (المتاح %.1f GB) • التخزين المتاح: %.1f GB • المعمارية: %s",
                                "RAM: %.1f GB (Free %.1f GB) • Free Storage: %.1f GB • ABI: %s",
                            ).format(readiness.totalRamGb, readiness.availableRamGb, readiness.freeStorageGb, readiness.cpuAbi),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        StatusBadge(
                            text = readiness.compatibleLocalTier,
                            containerColor = if (readiness.isOnline) ext.successContainer else ext.goldContainer,
                            contentColor = if (readiness.isOnline) ext.success else ext.onGoldContainer,
                        )
                    }
                }
            }

            // 3. Teaching Defaults & Security PIN
            item {
                SectionHeader(title = tr("إعدادات التقييم والأمان والتنبيهات", "Grading Defaults, Security & Alerts"))
                Spacer(Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tr("قفل التطبيق برمز PIN", "App PIN Lock"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (prefs.pinEnabled) tr("مفعّل — يُطلب الرمز عند فتح التطبيق", "Enabled — required on app open")
                                    else tr("معطّل — انقر لتعيين رمز من 4 أرقام", "Disabled — set a 4-digit PIN"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (prefs.pinEnabled) {
                                TextButton(
                                    onClick = { viewModel.setPinLock(false, null) },
                                    modifier = Modifier.testTag("disable_pin_button"),
                                ) {
                                    Text(tr("تعطيل", "Disable"), color = MaterialTheme.colorScheme.error)
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = { showPinDialog = true },
                                    modifier = Modifier.testTag("enable_pin_button"),
                                ) {
                                    Text(tr("تعيين PIN", "Set PIN"))
                                }
                            }
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(tr("تفعيل التنبيهات الذكية داخل المركز", "Enable Smart Notifications"), style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = prefs.notificationsEnabled,
                                onCheckedChange = { viewModel.setNotificationsEnabled(it) },
                            )
                        }

                        HorizontalDivider()

                        Text(
                            text = tr("نسبة النجاح الافتراضية للصفوف الجديدة: %.0f%%", "Default Pass Threshold: %.0f%%").format(prefs.defaultPassPercentage),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Slider(
                            value = prefs.defaultPassPercentage.toFloat(),
                            onValueChange = { viewModel.setDefaultPassPct(it.toDouble()) },
                            valueRange = 40f..80f,
                            steps = 7,
                        )

                        Text(
                            text = tr("مدة الامتحان الافتراضية: ${prefs.defaultExamDurationMin} دقيقة", "Default Exam Duration: ${prefs.defaultExamDurationMin} min"),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(30, 45, 60, 90, 120).forEach { mins ->
                                FilterChip(
                                    selected = prefs.defaultExamDurationMin == mins,
                                    onClick = { viewModel.setDefaultExamDuration(mins) },
                                    label = { Text("$mins") },
                                )
                            }
                        }
                    }
                }
            }

            // 4. Built-in Arabic User Guide
            item {
                SectionHeader(title = tr("دليل استخدام مُعلِّم PRO", "MOALLEM PRO User Guide"))
                Spacer(Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.gold.copy(alpha = 0.5f)),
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.MenuBook, contentDescription = null, tint = ext.gold)
                                Text(tr("الدليل السريع للمدرس", "Quick Teacher Guide"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                            TextButton(
                                onClick = { showGuideExpanded = !showGuideExpanded },
                                modifier = Modifier.testTag("toggle_user_guide_button"),
                            ) {
                                Text(if (showGuideExpanded) tr("إخفاء", "Hide") else tr("قراءة الدليل", "Read Guide"))
                            }
                        }
                        if (showGuideExpanded) {
                            Text(
                                text = """
1) ملف المدرس والمنهاج:
ابدأ بتخصيص اسمك ومؤسستك ورسم توقيعك الإلكتروني ليظهر تلقائياً على الامتحانات والشهادات والتقارير. المنهاج السوري مهيأ مسبقاً مع إمكانية إضافة أي منهاج آخر.

2) الصفوف والطلاب والحضور والعلامات:
أنشئ صفوفك وأضف الطلاب يدوياً أو باستيراد CSV. سجّل الحضور اليومي بضغطة واحدة، وعدّل أوزان فئات التقييم ليحسب التطبيق المتوسطات والترتيب وسجل التدقيق تلقائياً.

3) مختبر الامتحانات وبنك الأسئلة وفحص الكتب:
ولّد امتحانات متكاملة أو استخرج الأسئلة صفحة بصفحة من كتب PDF والصور، ووافق على الأسئلة التي تعجبك، وصدّرها مع نسخ A/B/C إلى PDF أو Word.

4) التصحيح الذكي ومقارنة الحل الرسمي (اعتماد إنساني إلزامي):
ارفع الامتحان الرسمي وحله النموذجي ليقوم Groq بهيكلة الأسئلة، ثم صوّر ورقة الطالب ليقارنها سؤالاً بسؤال مع ضغط الصور بصيغة WebP لتوفير المساحة.

5) الخصوصية ومحرك Groq API الحصري:
جميع بياناتك الدراسية محلية 100% على جهازك الخاص. ويعمل الذكاء الاصطناعي حصرياً عبر Groq API (GROQ_API_KEY) دون استخدام أي محرك آخر، مع دعم النماذج المحلية للعمل بدون إنترنت. للتواصل عبر واتساب: 0938076209.
                                """.trimIndent(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text(
                                text = tr(
                                    "شرح شامل لإدارة الصفوف، الامتحانات، التصحيح الذكي بالصور، التصدير، والنسخ الاحتياطي المشفر.",
                                    "Step-by-step guide covering classes, exams, AI grading review, exports, and encrypted backup.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showPinDialog) {
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(tr("تعيين رمز قفل PIN", "Set 4-Digit PIN")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) newPin = it },
                        label = { Text(tr("رمز PIN (4-6 أرقام)", "PIN (4-6 digits)")) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("set_pin_input"),
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) confirmPin = it },
                        label = { Text(tr("تأكيد الرمز", "Confirm PIN")) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("confirm_pin_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setPinLock(true, newPin)
                        showPinDialog = false
                    },
                    enabled = newPin.length >= 4 && newPin == confirmPin,
                    modifier = Modifier.testTag("save_pin_button"),
                ) {
                    Text(tr("تفعيل القفل", "Enable Lock"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) {
                    Text(tr("إلغاء", "Cancel"))
                }
            },
        )
    }
}
