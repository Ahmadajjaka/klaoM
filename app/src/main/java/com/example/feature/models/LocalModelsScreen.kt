package com.example.feature.models

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MoallemViewModel
import com.example.core.LocalModelManager
import com.example.database.LocalAiModelEntity
import com.example.designsystem.*
import com.example.ui.theme.LocalMoallemColors

@Composable
fun LocalModelsScreen(
    viewModel: MoallemViewModel,
    onBack: () -> Unit,
) {
    val models by viewModel.localModels.collectAsStateWithLifecycle()
    val activeModel by viewModel.activeLocalModel.collectAsStateWithLifecycle()
    val readiness by viewModel.deviceReadiness.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val localModelTestResult by viewModel.localModelTestResult.collectAsStateWithLifecycle()
    val isTestingLocalModel by viewModel.isTestingLocalModel.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val ext = LocalMoallemColors.current

    var showCustomUrlDialog by remember { mutableStateOf(false) }
    var showTuningDialog by remember { mutableStateOf(false) }
    var deleteModelTarget by remember { mutableStateOf<LocalAiModelEntity?>(null) }
    var tokenModelTarget by remember { mutableStateOf<LocalAiModelEntity?>(null) }
    var pendingDownloadAfterPermission by remember { mutableStateOf<LocalAiModelEntity?>(null) }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Even if notification permission is denied, WorkManager still downloads in background
        pendingDownloadAfterPermission?.let { model ->
            viewModel.startOrResumeModelDownload(model)
            pendingDownloadAfterPermission = null
        }
    }

    val importModelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importLocalModelFile(uri)
        }
    }

    fun triggerDownloadWithNotificationPermission(model: LocalAiModelEntity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingDownloadAfterPermission = model
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startOrResumeModelDownload(model)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        MoallemTopBar(
            title = tr("نماذج الذكاء الاصطناعي المحلية", "Local On-Device AI Models"),
            subtitle = tr("تحميل مستمر في الخلفية وتشغيل بدون إنترنت", "Background downloads & offline MediaPipe LLM"),
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = { showTuningDialog = true },
                    modifier = Modifier.testTag("topbar_local_model_tuning_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = tr("تخصيص معاملات النموذج المحلي", "Configure Local Model Parameters"),
                    )
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Background Persistence Info + Hardware Readiness Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    border = BorderStroke(1.dp, ext.gold.copy(alpha = 0.55f)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.Downloading, contentDescription = null, tint = ext.gold)
                            Text(
                                text = tr("تحميل خلفي مستمر حتى خارج التطبيق", "Persistent Background Downloads"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Text(
                            text = tr(
                                "عند بدء تحميل أي نموذج، يتولى نظام Android (WorkManager + إشعار أمامي) إكمال التحميل تلقائياً حتى لو خرجت من التطبيق أو أغلقت الشاشة، مع دعم الإيقاف المؤقت والاستئناف من نفس النقطة.",
                                "Downloads run via Android WorkManager foreground service with HTTP Range resume — continuing reliably even if you exit the app.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        )
                        HorizontalDivider(color = ext.gold.copy(alpha = 0.25f))
                        Text(
                            text = tr(
                                "عتاد جهازك: RAM %.1f GB (متاح %.1f GB) • مساحة حرة %.1f GB • المعالج %s",
                                "Device: RAM %.1f GB (Free %.1f GB) • Free Storage %.1f GB • ABI %s",
                            ).format(readiness.totalRamGb, readiness.availableRamGb, readiness.freeStorageGb, readiness.cpuAbi),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            // 2. Execution Priority & Active Model Status
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tr("النموذج المحلي النشط حالياً", "Currently Active Local Model"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = activeModel?.name ?: tr("لا يوجد نموذج محلي مفعّل بعد", "No local model active yet"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (activeModel != null) ext.success else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            if (activeModel != null) {
                                TextButton(
                                    onClick = { viewModel.deactivateLocalModel() },
                                    modifier = Modifier.testTag("deactivate_local_model_button"),
                                ) {
                                    Text(tr("إيقاف", "Deactivate"))
                                }
                            }
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tr("البديل السحابي الاختياري عند الحاجة", "Optional Cloud AI Fallback"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = tr("يُستخدم تلقائياً فقط إذا لم يُفعّل نموذج محلي أو لتصحيح الصور", "Used only when no local model is active or for image grading"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = prefs.allowCloudAiFallback,
                                onCheckedChange = { viewModel.setAllowCloudAiFallback(it) },
                                modifier = Modifier.testTag("toggle_cloud_fallback_switch"),
                            )
                        }
                    }
                }
            }

            // 2.5 Full Local Model Parameter & Persona Tuning Card
            item {
                LocalModelSummaryControlCard(
                    config = prefs.localModelConfig,
                    hasActiveModel = activeModel != null,
                    onApplyQuickPreset = { viewModel.updateLocalModelConfig(it) },
                    onOpenFullTuning = { showTuningDialog = true },
                )
            }

            // 3. Add Custom Direct URL & Import From Phone
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = { showCustomUrlDialog = true },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("add_custom_model_url_button"),
                    ) {
                        Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("رابط مباشر", "Direct URL"), maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = { importModelLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("import_local_model_file_button"),
                    ) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("استيراد ملف", "Import File"), maxLines = 1)
                    }
                }
            }

            item {
                SectionHeader(title = tr("كتالوج النماذج المتوافقة (${models.size})", "Compatible On-Device Models (${models.size})"))
            }

            items(models, key = { it.modelId }) { model ->
                LocalModelCard(
                    model = model,
                    deviceRamGb = readiness.totalRamGb,
                    onDownloadOrResume = { triggerDownloadWithNotificationPermission(model) },
                    onPause = { viewModel.pauseModelDownload(model) },
                    onActivate = { viewModel.activateLocalModel(model) },
                    onDeleteOrCancel = { deleteModelTarget = model },
                    onEditToken = { tokenModelTarget = model },
                )
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showCustomUrlDialog) {
        AddCustomModelUrlDialog(
            onDismiss = { showCustomUrlDialog = false },
            onAdd = { name, url, desc, token, startNow ->
                viewModel.addCustomModelUrl(name, url, desc, token, autoStart = startNow)
                showCustomUrlDialog = false
            },
        )
    }

    tokenModelTarget?.let { target ->
        EditModelAccessTokenDialog(
            model = target,
            onDismiss = { tokenModelTarget = null },
            onSave = { token ->
                viewModel.saveModelAccessToken(target, token)
                tokenModelTarget = null
            },
        )
    }

    deleteModelTarget?.let { target ->
        ConfirmDangerDialog(
            title = if (target.status == "DOWNLOADED") tr("حذف النموذج المحلي", "Delete Local Model") else tr("إلغاء وحذف التحميل", "Cancel Download"),
            message = tr(
                "هل تريد حذف ملفات «${target.name}» من ذاكرة الهاتف لتوفير المساحة؟",
                "Delete local files for '${target.name}' to free storage space?",
            ),
            confirmLabel = tr("حذف", "Delete"),
            onConfirm = {
                viewModel.deleteOrCancelModel(target)
                deleteModelTarget = null
            },
            onDismiss = { deleteModelTarget = null },
        )
    }

    if (showTuningDialog) {
        LocalModelTuningDialog(
            initialConfig = prefs.localModelConfig,
            activeModelName = activeModel?.name,
            isTesting = isTestingLocalModel,
            testResult = localModelTestResult,
            onDismiss = { showTuningDialog = false },
            onSave = { updated -> viewModel.updateLocalModelConfig(updated) },
            onReset = { viewModel.resetLocalModelConfig() },
            onTest = { prompt, draft -> viewModel.testActiveLocalModel(prompt, draft) },
        )
    }
}

@Composable
private fun LocalModelCard(
    model: LocalAiModelEntity,
    deviceRamGb: Double,
    onDownloadOrResume: () -> Unit,
    onPause: () -> Unit,
    onActivate: () -> Unit,
    onDeleteOrCancel: () -> Unit,
    onEditToken: () -> Unit,
) {
    val ext = LocalMoallemColors.current
    val progress = remember(model.downloadedBytes, model.expectedSizeBytes) {
        if (model.expectedSizeBytes > 0L) (model.downloadedBytes.toFloat() / model.expectedSizeBytes.toFloat()).coerceIn(0f, 1f)
        else 0f
    }
    val pct = (progress * 100).toInt()
    val ramWarning = deviceRamGb > 0.0 && deviceRamGb < model.minRamGb

    Card(
        modifier = Modifier.fillMaxWidth().testTag("local_model_card_${model.modelId}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (model.isActive) 1.6.dp else 1.dp,
            color = if (model.isActive) ext.success else ext.cardBorder.copy(alpha = 0.7f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = model.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = model.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                val (badgeLabel, badgeBg, badgeFg) = when {
                    model.isActive && model.status == "DOWNLOADED" ->
                        Triple(tr("مفعّل", "Active"), ext.successContainer, ext.success)
                    model.status == "DOWNLOADED" ->
                        Triple(tr("محمّل", "Ready"), ext.goldContainer, ext.onGoldContainer)
                    model.status == "DOWNLOADING" || model.status == "QUEUED" ->
                        Triple("$pct%", ext.academicBlueContainer, ext.academicBlue)
                    model.status == "PAUSED" ->
                        Triple(tr("متوقف مؤقتاً", "Paused"), ext.warningContainer, ext.warning)
                    model.status == "FAILED" ->
                        Triple(tr("فشل", "Failed"), MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.error)
                    else ->
                        Triple(LocalModelManager.formatSize(model.expectedSizeBytes), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusBadge(text = badgeLabel, containerColor = badgeBg, contentColor = badgeFg)
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tr("الحجم: %s • RAM ≥ %.0f GB", "Size: %s • RAM ≥ %.0f GB")
                        .format(LocalModelManager.formatSize(model.expectedSizeBytes), model.minRamGb),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (model.supportsArabic) {
                    StatusBadge(
                        text = tr("يدعم العربية", "Arabic"),
                        containerColor = ext.academicBlueContainer,
                        contentColor = ext.academicBlue,
                    )
                }
            }

            if (ramWarning && model.status == "NOT_DOWNLOADED") {
                Text(
                    text = tr("تنبيه: قد يحتاج هذا النموذج ذاكرة RAM أعلى من جهازك الحالي.", "Note: Recommended RAM is higher than this device."),
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.warning,
                )
            }

            // Progress Bar for active/paused/failed partial downloads
            if (model.status == "DOWNLOADING" || model.status == "QUEUED" || model.status == "PAUSED") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (model.status == "QUEUED" || (model.status == "DOWNLOADING" && model.expectedSizeBytes <= 0L)) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text(
                        text = "${LocalModelManager.formatSize(model.downloadedBytes)} / ${LocalModelManager.formatSize(model.expectedSizeBytes)} ($pct%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.academicBlue,
                    )
                }
            }

            if (model.errorMessage.isNotBlank()) {
                Text(
                    text = model.errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            OutlinedButton(
                onClick = onEditToken,
                modifier = Modifier.fillMaxWidth().testTag("hf_token_${model.modelId}"),
            ) {
                Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (model.authToken.isNotBlank()) tr("تغيير / حذف رمز Hugging Face المحفوظ", "Update / remove saved Hugging Face token")
                    else tr("إضافة رمز Hugging Face لتحميل النموذج", "Add Hugging Face token for download")
                )
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (model.status) {
                    "NOT_DOWNLOADED" -> {
                        Button(
                            onClick = onDownloadOrResume,
                            modifier = Modifier.weight(1f).testTag("download_model_${model.modelId}"),
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("تحميل في الخلفية", "Download in Background"))
                        }
                    }
                    "QUEUED", "DOWNLOADING" -> {
                        FilledTonalButton(
                            onClick = onPause,
                            modifier = Modifier.weight(1f).testTag("pause_model_${model.modelId}"),
                        ) {
                            Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("إيقاف مؤقت", "Pause"))
                        }
                        OutlinedButton(
                            onClick = onDeleteOrCancel,
                            modifier = Modifier.testTag("cancel_model_${model.modelId}"),
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = tr("إلغاء", "Cancel"), modifier = Modifier.size(18.dp))
                        }
                    }
                    "PAUSED", "FAILED" -> {
                        Button(
                            onClick = onDownloadOrResume,
                            modifier = Modifier.weight(1f).testTag("resume_model_${model.modelId}"),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("استئناف التحميل", "Resume Download"))
                        }
                        OutlinedButton(
                            onClick = onDeleteOrCancel,
                            modifier = Modifier.testTag("delete_partial_${model.modelId}"),
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = tr("حذف", "Delete"), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                    "DOWNLOADED" -> {
                        if (!model.isActive) {
                            Button(
                                onClick = onActivate,
                                modifier = Modifier.weight(1f).testTag("activate_model_${model.modelId}"),
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(tr("تفعيل للاستخدام المحلي", "Activate Local Model"))
                            }
                        } else {
                            OutlinedButton(
                                onClick = {},
                                enabled = false,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Filled.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(tr("يعمل الآن كمحرك أساسي", "Active Primary Engine"))
                            }
                        }
                        OutlinedButton(
                            onClick = onDeleteOrCancel,
                            modifier = Modifier.testTag("delete_model_${model.modelId}"),
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = tr("حذف النموذج", "Delete"), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddCustomModelUrlDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, url: String, description: String, token: String, startNow: Boolean) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var startImmediately by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("إضافة رابط نموذج محلي (.task)", "Add Direct Model URL (.task)")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(tr("اسم النموذج *", "Model Name *")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("custom_model_name_input"),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(tr("رابط التحميل المباشر (https://...) *", "Direct Download URL *")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("custom_model_url_input"),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(tr("وصف مختصر (اختياري)", "Short Description (Optional)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text(tr("رمز وصول Bearer Token (اختياري لمستودعات HF)", "Bearer Token (Optional for gated HF)")) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("بدء التحميل في الخلفية فوراً", "Start background download now"), style = MaterialTheme.typography.bodySmall)
                    Switch(checked = startImmediately, onCheckedChange = { startImmediately = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(name, url, description, token, startImmediately) },
                enabled = name.isNotBlank() && (url.startsWith("https://") || url.startsWith("http://")),
                modifier = Modifier.testTag("confirm_custom_model_url_button"),
            ) {
                Text(tr("إضافة", "Add"))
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
private fun EditModelAccessTokenDialog(
    model: LocalAiModelEntity,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var token by remember(model.modelId) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("رمز Hugging Face", "Hugging Face Access Token")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (model.authToken.isNotBlank())
                        tr("يوجد رمز محفوظ لهذا النموذج. أدخل رمزاً جديداً لاستبداله، أو اترك الحقل فارغاً واضغط حفظ لإزالته.", "A token is already saved for this model. Enter a new one to replace it, or leave blank and save to remove it.")
                    else
                        tr("ألصق رمز الوصول من Hugging Face. يجب أن يكون لديك إذن للوصول إلى النموذج، وقد تحتاج لقبول شروط النموذج من موقع Hugging Face أولاً.", "Paste your Hugging Face access token. You must have permission to access the model and may need to accept its terms on Hugging Face first.")
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text(tr("hf_… رمز الوصول", "hf_… Access token")) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("hf_access_token_input"),
                )
                Text(
                    tr("سيُحفظ محلياً على هذا الجهاز ويُرسل فقط إلى نطاق Hugging Face أثناء تنزيل النموذج.", "Stored locally on this device and sent only to Hugging Face during model download."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(token.trim()) }, modifier = Modifier.testTag("save_hf_token_button")) {
                Text(tr("حفظ الرمز", "Save Token"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("إلغاء", "Cancel")) }
        },
    )
}
