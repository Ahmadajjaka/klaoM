package com.example.feature.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MoallemViewModel
import com.example.data.ADMIN_EMAIL
import com.example.data.AiSettingsConfig
import com.example.data.UserEntitlementDoc
import com.example.designsystem.*
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.LocalMoallemColors

@Composable
fun AdminControlPanelScreen(
    viewModel: MoallemViewModel,
    onBack: () -> Unit,
) {
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val aiConfig by viewModel.aiConfig.collectAsStateWithLifecycle()
    val allUsers by viewModel.adminUsersList.collectAsStateWithLifecycle()
    val ext = LocalMoallemColors.current

    var selectedTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        MoallemTopBar(
            title = tr("لوحة تحكم الأدمن", "Admin Control Panel"),
            subtitle = tr("إدارة ميزات الذكاء والأسعار والحصص ($ADMIN_EMAIL)", "AI Features, Pricing & Quotas ($ADMIN_EMAIL)"),
            onBack = onBack,
        )

        if (!isAdmin) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                LuxuryEmptyState(
                    title = tr("صلاحية مقصورة على الأدمن فقط", "Admin Access Restricted"),
                    subtitle = tr(
                        "هذه اللوحة متاحة فقط للحساب الموثّق: $ADMIN_EMAIL",
                        "This panel is exclusively available for verified account: $ADMIN_EMAIL",
                    ),
                )
            }
            return
        }

        val prefs by viewModel.preferences.collectAsStateWithLifecycle()
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            val pendingCount = allUsers.count { it.upgradeStatus == "PENDING" }
            val tabs = listOf(
                tr("الميزات", "Features"),
                tr("الأسعار", "Pricing"),
                if (pendingCount > 0) tr("الطلبات ($pendingCount)", "Users ($pendingCount)")
                else tr("المستخدمون", "Users"),
                tr("البصمات", "SHA"),
            )
            tabs.forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    shape = SegmentedButtonDefaults.itemShape(idx, tabs.size),
                    modifier = Modifier.testTag("admin_tab_$idx"),
                ) {
                    Text(label, maxLines = 1)
                }
            }
        }

        when (selectedTab) {
            0 -> AdminFeaturesTab(
                config = aiConfig,
                onSave = { viewModel.saveAdminAiSettings(it) },
            )
            1 -> AdminPricingAndQuotasTab(
                config = aiConfig,
                onSave = { viewModel.saveAdminAiSettings(it) },
            )
            2 -> AdminUsersManagementTab(
                users = allUsers,
                config = aiConfig,
                onUpdateUser = { user, tier, usage, bonus, blocked, status ->
                    viewModel.adminUpdateUser(
                        targetUserId = user.userId,
                        tier = tier,
                        usageCount = usage,
                        bonusCredits = bonus,
                        aiBlocked = blocked,
                        upgradeStatus = status,
                        upgradeNote = user.upgradeNote,
                    )
                },
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    AdminFingerprintsSection(
                        showAutoPromptToggle = true,
                        autoShowOnAdminLogin = prefs.showAdminFingerprintsOnLogin,
                        onToggleAutoShowOnAdminLogin = { viewModel.setShowAdminFingerprintsOnLogin(it) },
                        onFeedbackMessage = { viewModel.showToast(it) },
                    )
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun AdminFeaturesTab(
    config: AiSettingsConfig,
    onSave: (AiSettingsConfig) -> Unit,
) {
    val ext = LocalMoallemColors.current
    var draft by remember(config) { mutableStateOf(config) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionHeader(title = tr("التحكم الفوري بميزات الذكاء الاصطناعي", "AI Feature Flags & Pro Gating"))
        }

        item {
            AdminFeatureControlRow(
                title = tr("المساعد والدردشة الذكية", "AI Assistant Chat"),
                enabled = draft.chatEnabled,
                requiresPro = draft.chatRequiresPro,
                onToggleEnabled = { draft = draft.copy(chatEnabled = it) },
                onTogglePro = { draft = draft.copy(chatRequiresPro = it) },
            )
        }
        item {
            AdminFeatureControlRow(
                title = tr("توليد الامتحانات بالذكاء", "AI Exam Generator"),
                enabled = draft.examGenEnabled,
                requiresPro = draft.examGenRequiresPro,
                onToggleEnabled = { draft = draft.copy(examGenEnabled = it) },
                onTogglePro = { draft = draft.copy(examGenRequiresPro = it) },
            )
        }
        item {
            AdminFeatureControlRow(
                title = tr("فحص الكتب وملفات PDF واستخراج الأسئلة", "Book / PDF Page Question Extractor"),
                enabled = draft.bookExtractorEnabled,
                requiresPro = draft.bookExtractorRequiresPro,
                onToggleEnabled = { draft = draft.copy(bookExtractorEnabled = it) },
                onTogglePro = { draft = draft.copy(bookExtractorRequiresPro = it) },
            )
        }
        item {
            AdminFeatureControlRow(
                title = tr("التصحيح الذكي بالصور وماسح OCR", "AI Paper Grading & OCR Scanner"),
                enabled = draft.ocrGradingEnabled,
                requiresPro = draft.ocrGradingRequiresPro,
                onToggleEnabled = { draft = draft.copy(ocrGradingEnabled = it) },
                onTogglePro = { draft = draft.copy(ocrGradingRequiresPro = it) },
            )
        }
        item {
            AdminFeatureControlRow(
                title = tr("تعلّم واستنساخ قوالب الامتحانات", "AI Template Style Cloner"),
                enabled = draft.templateCloneEnabled,
                requiresPro = draft.templateCloneRequiresPro,
                onToggleEnabled = { draft = draft.copy(templateCloneEnabled = it) },
                onTogglePro = { draft = draft.copy(templateCloneRequiresPro = it) },
            )
        }

        item {
            Button(
                onClick = { onSave(draft) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("admin_save_features_button"),
            ) {
                Icon(Icons.Filled.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(tr("حفظ إعدادات الميزات على السحابة", "Save Feature Settings to Cloud"))
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AdminFeatureControlRow(
    title: String,
    enabled: Boolean,
    requiresPro: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onTogglePro: (Boolean) -> Unit,
) {
    val ext = LocalMoallemColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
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
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = !requiresPro,
                    onClick = { onTogglePro(false) },
                    label = { Text(tr("مجانية (ضمن الحصة)", "Free (Quota)")) },
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = requiresPro,
                    onClick = { onTogglePro(true) },
                    label = { Text(tr("ميزة PRO فقط", "PRO Only")) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun AdminPricingAndQuotasTab(
    config: AiSettingsConfig,
    onSave: (AiSettingsConfig) -> Unit,
) {
    val ext = LocalMoallemColors.current
    var priceText by remember(config.subscriptionPrice) { mutableStateOf(config.subscriptionPrice.toString()) }
    var currencyText by remember(config.currencyCode) { mutableStateOf(config.currencyCode) }
    var periodText by remember(config.billingPeriodLabel) { mutableStateOf(config.billingPeriodLabel) }
    var freeLimitText by remember(config.freeUsageLimit) { mutableStateOf(config.freeUsageLimit.toString()) }
    var proLimitText by remember(config.proUsageLimit) { mutableStateOf(config.proUsageLimit.toString()) }
    var instructionsText by remember(config.paymentInstructions) { mutableStateOf(config.paymentInstructions) }
    var contactText by remember(config.supportContact) { mutableStateOf(config.supportContact) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionHeader(title = tr("سعر اشتراك PRO وعدد مرات الاستخدام", "PRO Subscription Price & Quotas"))
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.5f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = priceText,
                            onValueChange = { priceText = it },
                            label = { Text(tr("سعر الاشتراك", "Price")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("admin_price_input"),
                        )
                        OutlinedTextField(
                            value = currencyText,
                            onValueChange = { currencyText = it },
                            label = { Text(tr("العملة", "Currency")) },
                            singleLine = true,
                            modifier = Modifier.weight(0.8f),
                        )
                    }
                    OutlinedTextField(
                        value = periodText,
                        onValueChange = { periodText = it },
                        label = { Text(tr("مدة الاشتراك (شهري / فصلي / سنوي)", "Billing Period")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = freeLimitText,
                            onValueChange = { if (it.all(Char::isDigit)) freeLimitText = it },
                            label = { Text(tr("حد الاستخدام المجاني", "Free Limit")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("admin_free_limit_input"),
                        )
                        OutlinedTextField(
                            value = proLimitText,
                            onValueChange = { if (it.all(Char::isDigit)) proLimitText = it },
                            label = { Text(tr("حد استخدام البرو", "PRO Limit")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("admin_pro_limit_input"),
                        )
                    }
                    OutlinedTextField(
                        value = contactText,
                        onValueChange = { contactText = it },
                        label = { Text(tr("جهة التواصل لتفعيل الدفع", "Admin Contact")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = instructionsText,
                        onValueChange = { instructionsText = it },
                        label = { Text(tr("تعليمات الاشتراك الظاهرة للمدرس", "Upgrade Instructions")) },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item {
            Button(
                onClick = {
                    val updated = config.copy(
                        subscriptionPrice = priceText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: config.subscriptionPrice,
                        currencyCode = currencyText.trim().ifBlank { "USD" },
                        billingPeriodLabel = periodText.trim().ifBlank { "شهري" },
                        freeUsageLimit = freeLimitText.toLongOrNull()?.coerceAtLeast(0L) ?: config.freeUsageLimit,
                        proUsageLimit = proLimitText.toLongOrNull()?.coerceAtLeast(0L) ?: config.proUsageLimit,
                        supportContact = contactText.trim(),
                        paymentInstructions = instructionsText.trim(),
                    )
                    onSave(updated)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("admin_save_config_button"),
            ) {
                Icon(Icons.Filled.CloudUpload, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(tr("حفظ التسعير والحصص فوراً", "Save Pricing & Quotas"))
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AdminUsersManagementTab(
    users: List<UserEntitlementDoc>,
    config: AiSettingsConfig,
    onUpdateUser: (UserEntitlementDoc, String, Long, Long, Boolean, String) -> Unit,
) {
    val ext = LocalMoallemColors.current
    var filterMode by remember { mutableStateOf("ALL") }

    val filtered = remember(users, filterMode) {
        when (filterMode) {
            "PENDING" -> users.filter { it.upgradeStatus == "PENDING" }
            "PRO" -> users.filter { it.isPro() }
            else -> users
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filterMode == "ALL",
                    onClick = { filterMode = "ALL" },
                    label = { Text(tr("الكل (${users.size})", "All (${users.size})")) },
                )
                FilterChip(
                    selected = filterMode == "PENDING",
                    onClick = { filterMode = "PENDING" },
                    label = { Text(tr("طلبات الترقية (${users.count { it.upgradeStatus == "PENDING" }})", "Requests")) },
                )
                FilterChip(
                    selected = filterMode == "PRO",
                    onClick = { filterMode = "PRO" },
                    label = { Text("PRO (${users.count { it.isPro() }})") },
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                LuxuryEmptyState(
                    title = tr("لا يوجد مستخدمون في هذه القائمة حالياً", "No users in this view yet"),
                    subtitle = tr(
                        "عند تسجيل دخول أي مدرس بحساب Google سيظهر هنا فوراً لتتمكن من تفعيل البرو له أو تعديل حصته.",
                        "Signed-in teachers will appear here so you can grant PRO or adjust quotas.",
                    ),
                )
            }
        } else {
            items(filtered, key = { it.userId }) { u ->
                val limit = u.effectiveLimit(config)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (u.upgradeStatus == "PENDING") ChampagneGold else ext.cardBorder.copy(alpha = 0.7f),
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
                                Text(u.displayName.ifBlank { "معلم" }, fontWeight = FontWeight.Bold)
                                Text(u.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusBadge(
                                text = if (u.isPro()) "PRO" else "FREE",
                                containerColor = if (u.isPro()) ext.goldContainer else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (u.isPro()) ext.onGoldContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Text(
                            text = tr(
                                "الاستخدام: ${u.usageCount} / $limit (إضافي: +${u.bonusCredits})",
                                "Usage: ${u.usageCount} / $limit (Bonus: +${u.bonusCredits})",
                            ),
                            style = MaterialTheme.typography.labelMedium,
                        )

                        if (u.upgradeStatus == "PENDING" || u.upgradeNote.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ext.goldContainer.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = tr(
                                        "حالة الطلب: ${u.upgradeStatus}${if (u.upgradeNote.isNotBlank()) " • ${u.upgradeNote}" else ""}",
                                        "Request: ${u.upgradeStatus}${if (u.upgradeNote.isNotBlank()) " • ${u.upgradeNote}" else ""}",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(8.dp),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (!u.isPro()) {
                                Button(
                                    onClick = {
                                        onUpdateUser(u, "PRO", u.usageCount, u.bonusCredits, false, "APPROVED")
                                    },
                                    modifier = Modifier.weight(1f).height(44.dp),
                                ) {
                                    Text(tr("تفعيل PRO", "Grant PRO"), maxLines = 1)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        onUpdateUser(u, "FREE", u.usageCount, u.bonusCredits, u.aiBlocked, "NONE")
                                    },
                                    modifier = Modifier.weight(1f).height(44.dp),
                                ) {
                                    Text(tr("إلغاء PRO", "Revoke PRO"), maxLines = 1)
                                }
                            }
                            FilledTonalButton(
                                onClick = {
                                    onUpdateUser(u, u.tier, u.usageCount, u.bonusCredits + 20L, u.aiBlocked, u.upgradeStatus)
                                },
                                modifier = Modifier.height(44.dp),
                            ) {
                                Text("+20")
                            }
                            OutlinedButton(
                                onClick = {
                                    onUpdateUser(u, u.tier, 0L, u.bonusCredits, u.aiBlocked, u.upgradeStatus)
                                },
                                modifier = Modifier.height(44.dp),
                            ) {
                                Text(tr("تصفير", "Reset"), maxLines = 1)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(
                                onClick = {
                                    onUpdateUser(u, u.tier, u.usageCount, u.bonusCredits, !u.aiBlocked, u.upgradeStatus)
                                },
                            ) {
                                Text(
                                    text = if (u.aiBlocked) tr("إعادة تفعيل الذكاء للحساب", "Unblock AI")
                                    else tr("إيقاف الذكاء لهذا الحساب", "Block AI"),
                                    color = if (u.aiBlocked) ext.success else MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
