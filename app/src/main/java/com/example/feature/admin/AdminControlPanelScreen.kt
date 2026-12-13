package com.example.feature.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MoallemViewModel
import com.example.core.MamoGatewayProtocol
import com.example.core.ModelTestResult
import com.example.data.ADMIN_EMAIL
import com.example.data.AiSettingsConfig
import com.example.data.DEFAULT_CLOUD_SERVER_URL
import com.example.data.DEFAULT_WHATSAPP_NUMBER
import com.example.data.UserEntitlementDoc
import com.example.data.WhatsAppSupportHelper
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
    val adminSyncError by viewModel.adminSyncError.collectAsStateWithLifecycle()
    val isAdminSaving by viewModel.isAdminSaving.collectAsStateWithLifecycle()
    val adminLastSuccessMsg by viewModel.adminLastSuccessMsg.collectAsStateWithLifecycle()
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
            actions = {
                if (isAdmin) {
                    IconButton(
                        onClick = { viewModel.refreshAdminPanelSync() },
                        modifier = Modifier.testTag("admin_refresh_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = tr("مزامنة لوحة التحكم", "Refresh Admin Sync"),
                            tint = Color.White,
                        )
                    }
                }
            },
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

        if (isAdminSaving) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        adminSyncError?.let { err ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                shape = RoundedCornerShape(14.dp),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { viewModel.refreshAdminPanelSync() },
                        modifier = Modifier.testTag("admin_retry_sync_button"),
                    ) {
                        Text(tr("إعادة المحاولة", "Retry"))
                    }
                }
            }
        }

        adminLastSuccessMsg?.let { okMsg ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                colors = CardDefaults.cardColors(containerColor = ext.successContainer),
                shape = RoundedCornerShape(14.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = ext.success)
                    Text(
                        text = okMsg,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ext.success,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { viewModel.clearAdminStatusMessages() }) {
                        Icon(Icons.Filled.Close, contentDescription = tr("إغلاق", "Dismiss"), tint = ext.success)
                    }
                }
            }
        }

        val prefs by viewModel.preferences.collectAsStateWithLifecycle()
        val fetchedModels by viewModel.adminAvailableModels.collectAsStateWithLifecycle()
        val isFetchingModels by viewModel.isFetchingAdminModels.collectAsStateWithLifecycle()
        val modelsFetchMsg by viewModel.adminModelsFetchMsg.collectAsStateWithLifecycle()
        val adminModelTestResult by viewModel.adminModelTestResult.collectAsStateWithLifecycle()
        val isTestingAdminModel by viewModel.isTestingAdminModel.collectAsStateWithLifecycle()

        val pendingCount = allUsers.count { it.upgradeStatus == "PENDING" }
        val tabs = listOf(
            tr("الميزات", "Features"),
            tr("النماذج والخادم", "Models & Server"),
            tr("الأسعار والحصص", "Pricing & Quotas"),
            if (pendingCount > 0) tr("الطلبات ($pendingCount)", "Users ($pendingCount)")
            else tr("المستخدمون", "Users"),
            tr("البصمات", "SHA"),
        )
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth(),
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            text = label,
                            maxLines = 1,
                            fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                        )
                    },
                    modifier = Modifier.testTag("admin_tab_$idx"),
                )
            }
        }

        when (selectedTab) {
            0 -> AdminFeaturesTab(
                config = aiConfig,
                isSaving = isAdminSaving,
                onSave = { viewModel.saveAdminAiSettings(it) },
            )
            1 -> AdminModelsAndServerTab(
                config = aiConfig,
                isSaving = isAdminSaving,
                fetchedModels = fetchedModels,
                isFetchingModels = isFetchingModels,
                modelsFetchMsg = modelsFetchMsg,
                testResult = adminModelTestResult,
                isTestingModel = isTestingAdminModel,
                onFetchModels = { serverUrl -> viewModel.fetchAdminServerModels(serverUrl) },
                onTestModel = { modelId, serverUrl -> viewModel.testAdminSelectedModel(modelId, serverUrl) },
                onSave = { viewModel.saveAdminAiSettings(it) },
                onFeedback = { viewModel.showToast(it) },
            )
            2 -> AdminPricingAndQuotasTab(
                config = aiConfig,
                isSaving = isAdminSaving,
                onSave = { viewModel.saveAdminAiSettings(it) },
                onFeedback = { viewModel.showToast(it) },
            )
            3 -> AdminUsersManagementTab(
                users = allUsers,
                config = aiConfig,
                isSaving = isAdminSaving,
                onUpdateUser = { user, tier, usage, bonus, aiBlocked, accountBanned, status ->
                    viewModel.adminUpdateUser(
                        targetUserId = user.userId,
                        tier = tier,
                        usageCount = usage,
                        bonusCredits = bonus,
                        aiBlocked = aiBlocked,
                        accountBanned = accountBanned,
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

private data class AdminGroqPreset(
    val id: String,
    val labelAr: String,
    val labelEn: String,
)

private val ADMIN_GROQ_CHAT_PRESETS = listOf(
    AdminGroqPreset("", "تلقائي (افتراضي الخادم)", "Auto (Server Default)"),
    AdminGroqPreset("llama-3.3-70b-versatile", "Llama 3.3 70B Versatile", "Llama 3.3 70B Versatile"),
    AdminGroqPreset("openai/gpt-oss-120b", "GPT-OSS 120B", "GPT-OSS 120B"),
    AdminGroqPreset("openai/gpt-oss-20b", "GPT-OSS 20B", "GPT-OSS 20B"),
    AdminGroqPreset("qwen/qwen3-32b", "Qwen 3 32B", "Qwen 3 32B"),
    AdminGroqPreset("llama-3.1-8b-instant", "Llama 3.1 8B Instant", "Llama 3.1 8B Instant"),
    AdminGroqPreset("deepseek-r1-distill-llama-70b", "DeepSeek R1 Distill 70B", "DeepSeek R1 Distill 70B"),
)

private val ADMIN_GROQ_VISION_PRESETS = listOf(
    AdminGroqPreset("", "تلقائي (افتراضي الخادم)", "Auto (Server Default)"),
    AdminGroqPreset("meta-llama/llama-4-scout-17b-16e-instruct", "Llama 4 Scout 17B Vision", "Llama 4 Scout 17B Vision"),
    AdminGroqPreset("meta-llama/llama-4-maverick-17b-128e-instruct", "Llama 4 Maverick 17B Vision", "Llama 4 Maverick 17B Vision"),
)

@Composable
private fun AdminModelsAndServerTab(
    config: AiSettingsConfig,
    isSaving: Boolean,
    fetchedModels: List<String>,
    isFetchingModels: Boolean,
    modelsFetchMsg: String?,
    testResult: ModelTestResult?,
    isTestingModel: Boolean,
    onFetchModels: (String) -> Unit,
    onTestModel: (String, String) -> Unit,
    onSave: (AiSettingsConfig) -> Unit,
    onFeedback: (String) -> Unit,
) {
    val ext = LocalMoallemColors.current
    var aiServerUrlText by remember(config.aiServerUrl) { mutableStateOf(config.effectiveAiServerUrl()) }
    var chatModelText by remember(config.chatModelId) { mutableStateOf(config.chatModelId) }
    var ocrModelText by remember(config.ocrModelId) { mutableStateOf(config.ocrModelId) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionHeader(
                title = tr(
                    "إدارة نماذج Groq وخادم Cloudflare المركزي",
                    "Groq Model Selection & Cloudflare Server",
                ),
            )
        }

        // Current active summary banner (visible to admin only)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                border = BorderStroke(1.dp, ext.cardBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = tr(
                            "الإعدادات هنا تُحفظ على السحابة وتُطبَّق تلقائياً على جميع المستخدمين دون كشف أسماء النماذج أو المزود لهم.",
                            "Changes sync via Firestore to all users transparently without exposing external provider/model names.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = tr(
                            "النموذج النصي النشط: ${config.chatModelId.ifBlank { "تلقائي (افتراضي الخادم)" }}",
                            "Active Chat Model: ${config.chatModelId.ifBlank { "Auto (Server Default)" }}",
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = tr(
                            "نموذج الرؤية/OCR النشط: ${config.ocrModelId.ifBlank { "تلقائي (افتراضي الخادم)" }}",
                            "Active Vision/OCR Model: ${config.ocrModelId.ifBlank { "Auto (Server Default)" }}",
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        // Chat / Reasoning Model Picker
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.55f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = tr("1) نموذج الدردشة وتوليد الامتحانات والتصحيح (Groq Text Model)", "1) Chat, Exam & Grading Model (Groq)"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    OutlinedTextField(
                        value = chatModelText,
                        onValueChange = { chatModelText = it },
                        label = { Text(tr("معرّف نموذج النص (أو اتركه فارغاً للافتراضي)", "Text Model ID (blank = server default)")) },
                        placeholder = { Text("llama-3.3-70b-versatile") },
                        trailingIcon = {
                            if (chatModelText.isNotBlank()) {
                                IconButton(onClick = { chatModelText = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = tr("افتراضي الخادم", "Reset to Auto"))
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_chat_model_input"),
                    )
                    Text(
                        text = tr("اختيار سريع من نماذج Groq النصية:", "Quick Groq Text Presets:"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ADMIN_GROQ_CHAT_PRESETS, key = { "chat_${it.id}" }) { preset ->
                            FilterChip(
                                selected = chatModelText.trim().equals(preset.id, ignoreCase = true),
                                onClick = { chatModelText = preset.id },
                                label = { Text(tr(preset.labelAr, preset.labelEn), maxLines = 1) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }

                    if (fetchedModels.isNotEmpty()) {
                        Text(
                            text = tr("النماذج المجلوبة مباشرة من الخادم:", "Models fetched from server:"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(fetchedModels, key = { "fetched_chat_$it" }) { modelId ->
                                FilterChip(
                                    selected = chatModelText.trim().equals(modelId, ignoreCase = true),
                                    onClick = { chatModelText = modelId },
                                    label = { Text(modelId, maxLines = 1) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { onTestModel(chatModelText, aiServerUrlText) },
                        enabled = !isTestingModel,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_test_chat_model_button"),
                    ) {
                        if (isTestingModel) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(tr("جارٍ اختبار النموذج...", "Testing model..."))
                        } else {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(tr("اختبار هذا النموذج الآن", "Test Selected Model Now"))
                        }
                    }

                    testResult?.let { res ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (res.success) ext.successContainer.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = if (res.success) {
                                        tr(
                                            "نجح النموذج (${res.requestedModelId}) • ${res.latencyMs} ms",
                                            "Model OK (${res.requestedModelId}) • ${res.latencyMs} ms",
                                        )
                                    } else {
                                        tr(
                                            "فشل النموذج (${res.requestedModelId})",
                                            "Model Failed (${res.requestedModelId})",
                                        )
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (res.success) ext.success else MaterialTheme.colorScheme.error,
                                )
                                Text(
                                    text = if (res.success) res.responsePreview else (res.errorMessage ?: "خطأ غير معروف"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (res.success) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Vision / OCR Model Picker
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ext.cardBorder),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = tr("2) نموذج الرؤية والماسح الضوئي (Groq Vision / OCR)", "2) Vision & OCR Model (Groq)"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    OutlinedTextField(
                        value = ocrModelText,
                        onValueChange = { ocrModelText = it },
                        label = { Text(tr("معرّف نموذج الرؤية والصور (أو فارغ للافتراضي)", "Vision Model ID (blank = server default)")) },
                        placeholder = { Text("meta-llama/llama-4-scout-17b-16e-instruct") },
                        trailingIcon = {
                            if (ocrModelText.isNotBlank()) {
                                IconButton(onClick = { ocrModelText = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = tr("افتراضي الخادم", "Reset to Auto"))
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_ocr_model_input"),
                    )
                    Text(
                        text = tr("اختيار سريع من نماذج Groq للرؤية:", "Quick Groq Vision Presets:"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ADMIN_GROQ_VISION_PRESETS, key = { "ocr_${it.id}" }) { preset ->
                            FilterChip(
                                selected = ocrModelText.trim().equals(preset.id, ignoreCase = true),
                                onClick = { ocrModelText = preset.id },
                                label = { Text(tr(preset.labelAr, preset.labelEn), maxLines = 1) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                    if (fetchedModels.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(fetchedModels, key = { "fetched_ocr_$it" }) { modelId ->
                                FilterChip(
                                    selected = ocrModelText.trim().equals(modelId, ignoreCase = true),
                                    onClick = { ocrModelText = modelId },
                                    label = { Text(modelId, maxLines = 1) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Cloudflare Server URL & Live Discovery
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ext.cardBorder),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = tr("3) رابط خادم Cloudflare Worker وجلب النماذج", "3) Cloudflare Worker URL & Model Discovery"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    OutlinedTextField(
                        value = aiServerUrlText,
                        onValueChange = { aiServerUrlText = it },
                        label = { Text(tr("رابط خادم الذكاء السحابي", "Cloud AI Server URL")) },
                        placeholder = { Text(DEFAULT_CLOUD_SERVER_URL) },
                        supportingText = {
                            Text(tr("الافتراضي: $DEFAULT_CLOUD_SERVER_URL", "Default: $DEFAULT_CLOUD_SERVER_URL"))
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_ai_server_url_input"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { onFetchModels(aiServerUrlText) },
                            enabled = !isFetchingModels,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("admin_fetch_models_button"),
                        ) {
                            if (isFetchingModels) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                                Text(tr("جارٍ الجلب...", "Fetching..."))
                            } else {
                                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(tr("جلب من /models", "Fetch /models"), maxLines = 1)
                            }
                        }
                        TextButton(
                            onClick = { aiServerUrlText = DEFAULT_CLOUD_SERVER_URL },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("admin_reset_server_url_button"),
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr("الافتراضي", "Default"), maxLines = 1)
                        }
                    }
                    modelsFetchMsg?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item {
            Button(
                onClick = {
                    val normalizedUrl = MamoGatewayProtocol.normalizeBaseUrl(aiServerUrlText)
                    if (!normalizedUrl.startsWith("https://", ignoreCase = true) || normalizedUrl.length < 8) {
                        onFeedback("يجب أن يبدأ رابط خادم الذكاء بـ https://")
                        return@Button
                    }
                    val updated = config.copy(
                        aiServerUrl = normalizedUrl,
                        chatModelId = chatModelText.trim().take(160),
                        ocrModelId = ocrModelText.trim().take(160),
                    )
                    onSave(updated)
                },
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("admin_save_models_server_button"),
            ) {
                Icon(Icons.Filled.CloudUpload, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(tr("حفظ النماذج والخادم لجميع المستخدمين", "Save Models & Server for All Users"))
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AdminFeaturesTab(
    config: AiSettingsConfig,
    isSaving: Boolean,
    onSave: (AiSettingsConfig) -> Unit,
) {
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
                enabled = !isSaving,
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
    isSaving: Boolean,
    onSave: (AiSettingsConfig) -> Unit,
    onFeedback: (String) -> Unit,
) {
    val context = LocalContext.current
    var priceText by remember(config.subscriptionPrice) { mutableStateOf(config.subscriptionPrice.toString()) }
    var currencyText by remember(config.currencyCode) { mutableStateOf(config.currencyCode) }
    var periodText by remember(config.billingPeriodLabel) { mutableStateOf(config.billingPeriodLabel) }
    var freeLimitText by remember(config.freeUsageLimit) { mutableStateOf(config.freeUsageLimit.toString()) }
    var proLimitText by remember(config.proUsageLimit) { mutableStateOf(config.proUsageLimit.toString()) }
    var instructionsText by remember(config.paymentInstructions) { mutableStateOf(config.paymentInstructions) }
    var contactText by remember(config.supportContact) {
        mutableStateOf(WhatsAppSupportHelper.formatDisplayPhone(config.supportContact))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionHeader(title = tr("التسعير والحصص وواتساب التفعيل", "PRO Pricing, Quotas & WhatsApp"))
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
                        label = { Text(tr("رقم واتساب التواصل (افتراضي: $DEFAULT_WHATSAPP_NUMBER)", "WhatsApp Contact")) },
                        placeholder = { Text(DEFAULT_WHATSAPP_NUMBER) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_whatsapp_contact_input"),
                    )
                    OutlinedButton(
                        onClick = {
                            val target = contactText.trim().ifBlank { DEFAULT_WHATSAPP_NUMBER }
                            val opened = WhatsAppSupportHelper.openWhatsAppChat(
                                context = context,
                                rawContact = target,
                                message = "اختبار رابط التواصل من لوحة تحكم مُعلِّم PRO",
                            )
                            if (!opened) {
                                onFeedback("تعذر فتح واتساب على هذا الجهاز — الرابط: ${WhatsAppSupportHelper.buildWhatsAppUrl(target)}")
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Icon(Icons.Outlined.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr("معاينة فتح محادثة واتساب ($DEFAULT_WHATSAPP_NUMBER)", "Test WhatsApp Link"))
                    }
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
                        supportContact = contactText.trim().ifBlank { DEFAULT_WHATSAPP_NUMBER },
                        paymentInstructions = instructionsText.trim(),
                    )
                    onSave(updated)
                },
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("admin_save_config_button"),
            ) {
                Icon(Icons.Filled.CloudUpload, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(tr("حفظ التسعير والحصص ورقم التواصل فوراً", "Save Pricing, Quotas & WhatsApp"))
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AdminUsersManagementTab(
    users: List<UserEntitlementDoc>,
    config: AiSettingsConfig,
    isSaving: Boolean,
    onUpdateUser: (UserEntitlementDoc, String, Long, Long, Boolean, Boolean, String) -> Unit,
) {
    val ext = LocalMoallemColors.current
    var filterMode by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }

    val filtered = remember(users, filterMode, searchQuery) {
        val byFilter = when (filterMode) {
            "PENDING" -> users.filter { it.upgradeStatus == "PENDING" }
            "PRO" -> users.filter { it.isPro() }
            "BLOCKED" -> users.filter { it.aiBlocked }
            "BANNED" -> users.filter { it.accountBanned }
            else -> users
        }
        val q = searchQuery.trim()
        if (q.isBlank()) byFilter
        else byFilter.filter {
            it.displayName.contains(q, ignoreCase = true) || it.email.contains(q, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text(tr("بحث عن معلم بالاسم أو البريد", "Search teacher by name or email")) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = tr("مسح", "Clear"))
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_users_search_input"),
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = filterMode == "ALL",
                        onClick = { filterMode = "ALL" },
                        label = { Text(tr("الكل (${users.size})", "All (${users.size})")) },
                    )
                }
                item {
                    FilterChip(
                        selected = filterMode == "PENDING",
                        onClick = { filterMode = "PENDING" },
                        label = { Text(tr("طلبات الترقية (${users.count { it.upgradeStatus == "PENDING" }})", "Requests")) },
                    )
                }
                item {
                    FilterChip(
                        selected = filterMode == "PRO",
                        onClick = { filterMode = "PRO" },
                        label = { Text("PRO (${users.count { it.isPro() }})") },
                    )
                }
                item {
                    FilterChip(
                        selected = filterMode == "BLOCKED",
                        onClick = { filterMode = "BLOCKED" },
                        label = { Text(tr("موقوف الذكاء (${users.count { it.aiBlocked }})", "AI Blocked (${users.count { it.aiBlocked }})")) },
                    )
                }
                item {
                    FilterChip(
                        selected = filterMode == "BANNED",
                        onClick = { filterMode = "BANNED" },
                        label = { Text(tr("محظورون (${users.count { it.accountBanned }})", "Banned (${users.count { it.accountBanned }})")) },
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                LuxuryEmptyState(
                    title = tr("لا يوجد مستخدمون في هذه القائمة حالياً", "No users in this view yet"),
                    subtitle = tr(
                        "عند تسجيل دخول أي مدرس بحساب Google سيظهر هنا فوراً لتتمكن من تفعيل البرو له أو إيقاف الذكاء أو حظر الحساب بالكامل.",
                        "Signed-in teachers appear here so you can grant PRO, disable AI, or suspend accounts.",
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
                        when {
                            u.accountBanned || u.aiBlocked -> MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                            u.upgradeStatus == "PENDING" -> ChampagneGold
                            else -> ext.cardBorder.copy(alpha = 0.7f)
                        },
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
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (u.accountBanned) {
                                    StatusBadge(
                                        text = tr("محظور بالكامل", "Banned"),
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = Color.White,
                                    )
                                }
                                if (u.aiBlocked) {
                                    StatusBadge(
                                        text = tr("الذكاء موقوف", "AI Blocked"),
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.error,
                                    )
                                }
                                StatusBadge(
                                    text = if (u.isPro()) "PRO" else "FREE",
                                    containerColor = if (u.isPro()) ext.goldContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (u.isPro()) ext.onGoldContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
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
                                        onUpdateUser(u, "PRO", u.usageCount, u.bonusCredits, false, false, "APPROVED")
                                    },
                                    enabled = !isSaving,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("admin_user_grant_pro_${u.userId}"),
                                ) {
                                    Text(tr("تفعيل PRO", "Grant PRO"), maxLines = 1)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        onUpdateUser(u, "FREE", u.usageCount, u.bonusCredits, u.aiBlocked, u.accountBanned, "NONE")
                                    },
                                    enabled = !isSaving,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("admin_user_revoke_pro_${u.userId}"),
                                ) {
                                    Text(tr("إلغاء PRO", "Revoke PRO"), maxLines = 1)
                                }
                            }
                            FilledTonalButton(
                                onClick = {
                                    onUpdateUser(u, u.tier, u.usageCount, u.bonusCredits + 20L, u.aiBlocked, u.accountBanned, u.upgradeStatus)
                                },
                                enabled = !isSaving,
                                modifier = Modifier.height(48.dp),
                            ) {
                                Text("+20")
                            }
                            OutlinedButton(
                                onClick = {
                                    onUpdateUser(u, u.tier, 0L, u.bonusCredits, u.aiBlocked, u.accountBanned, u.upgradeStatus)
                                },
                                enabled = !isSaving,
                                modifier = Modifier.height(48.dp),
                            ) {
                                Text(tr("تصفير", "Reset"), maxLines = 1)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onUpdateUser(u, u.tier, u.usageCount, u.bonusCredits, !u.aiBlocked, u.accountBanned, u.upgradeStatus)
                                },
                                enabled = !isSaving,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_user_block_ai_${u.userId}"),
                            ) {
                                Icon(
                                    imageVector = if (u.aiBlocked) Icons.Filled.CheckCircle else Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (u.aiBlocked) ext.success else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (u.aiBlocked) tr("تفعيل الذكاء", "Unblock AI")
                                    else tr("إيقاف الذكاء", "Disable AI"),
                                    color = if (u.aiBlocked) ext.success else MaterialTheme.colorScheme.error,
                                    maxLines = 1,
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    onUpdateUser(u, u.tier, u.usageCount, u.bonusCredits, u.aiBlocked, !u.accountBanned, u.upgradeStatus)
                                },
                                enabled = !isSaving,
                                border = BorderStroke(
                                    1.dp,
                                    if (u.accountBanned) ext.success else MaterialTheme.colorScheme.error,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_user_ban_account_${u.userId}"),
                            ) {
                                Icon(
                                    imageVector = if (u.accountBanned) Icons.Filled.LockOpen else Icons.Filled.Block,
                                    contentDescription = null,
                                    tint = if (u.accountBanned) ext.success else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (u.accountBanned) tr("فك الحظر", "Unban")
                                    else tr("حظر الحساب", "Ban Account"),
                                    color = if (u.accountBanned) ext.success else MaterialTheme.colorScheme.error,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
