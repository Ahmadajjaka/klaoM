package com.example.feature.models

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MoallemViewModel
import com.example.core.GatewayModelInfo
import com.example.core.MamoGatewayProtocol
import com.example.designsystem.*
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.LocalMoallemColors

@Composable
fun GroqModelCenterScreen(
    viewModel: MoallemViewModel,
    onBack: () -> Unit,
    onOpenLocalModels: () -> Unit = {},
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val health by viewModel.gatewayHealth.collectAsStateWithLifecycle()
    val models by viewModel.gatewayModels.collectAsStateWithLifecycle()
    val modelsFromServer by viewModel.modelsFromServer.collectAsStateWithLifecycle()
    val syncMessage by viewModel.modelsSyncMessage.collectAsStateWithLifecycle()
    val testResults by viewModel.modelTestResults.collectAsStateWithLifecycle()
    val testingModelId by viewModel.testingModelId.collectAsStateWithLifecycle()

    val ext = LocalMoallemColors.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var testPrompt by remember {
        mutableStateOf("مرحباً، اذكر ميزة واحدة لك في مساعدة المعلم بجملة عربية واضحة.")
    }
    var showWorkerCode by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        MoallemTopBar(
            title = tr("مركز نماذج Groq AI", "Groq Model Center"),
            subtitle = tr("بوابة MAMO AI Gateway • تبديل فوري بدون إعادة تشغيل", "MAMO AI Gateway • Live Model Switching"),
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = { viewModel.refreshGatewayStatusAndModels() },
                    modifier = Modifier.testTag("refresh_gateway_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = tr("تحديث حالة الخادم والنماذج", "Refresh Gateway"),
                        tint = androidx.compose.ui.graphics.Color.White,
                    )
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. MAMO AI Gateway Health & Active Status
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = DeepNavy),
                    border = BorderStroke(1.dp, ext.gold.copy(alpha = 0.65f)),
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
                                Icon(
                                    imageVector = Icons.Filled.Hub,
                                    contentDescription = null,
                                    tint = ext.gold,
                                )
                                Text(
                                    text = "MAMO AI Gateway",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = androidx.compose.ui.graphics.Color.White,
                                )
                            }
                            val connected = health?.isConnected == true
                            StatusBadge(
                                text = when {
                                    health == null -> tr("جارٍ الفحص...", "Checking...")
                                    connected -> tr("متصل • ${health!!.latencyMs} ms", "Online • ${health!!.latencyMs} ms")
                                    else -> tr("غير متصل", "Offline")
                                },
                                containerColor = if (connected) ext.successContainer else MaterialTheme.colorScheme.errorContainer,
                                contentColor = if (connected) ext.success else MaterialTheme.colorScheme.error,
                            )
                        }

                        var editingGatewayUrl by remember { mutableStateOf(false) }
                        var gatewayUrlDraft by remember(prefs.gatewayBaseUrl) { mutableStateOf(prefs.gatewayBaseUrl) }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = prefs.gatewayBaseUrl,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                color = ext.gold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            TextButton(
                                onClick = { editingGatewayUrl = !editingGatewayUrl },
                                colors = ButtonDefaults.textButtonColors(contentColor = ext.gold),
                                modifier = Modifier.testTag("edit_gateway_url_toggle"),
                            ) {
                                Text(if (editingGatewayUrl) tr("إغلاق", "Close") else tr("تعديل الرابط", "Edit URL"))
                            }
                        }

                        AnimatedVisibility(visible = editingGatewayUrl) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = gatewayUrlDraft,
                                    onValueChange = { gatewayUrlDraft = it },
                                    label = { Text(tr("رابط خادم Cloudflare Worker", "Cloudflare Worker Base URL")) },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = androidx.compose.ui.graphics.Color.White,
                                        unfocusedTextColor = androidx.compose.ui.graphics.Color.White,
                                        focusedBorderColor = ext.gold,
                                        unfocusedBorderColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.4f),
                                        focusedLabelColor = ext.gold,
                                        unfocusedLabelColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.7f),
                                    ),
                                    modifier = Modifier.fillMaxWidth().testTag("gateway_url_input"),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            viewModel.updateGatewayBaseUrl(gatewayUrlDraft)
                                            editingGatewayUrl = false
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ext.gold,
                                            contentColor = DeepNavy,
                                        ),
                                        modifier = Modifier.weight(1f).testTag("save_gateway_url_button"),
                                    ) {
                                        Text(tr("حفظ وفحص الخادم", "Save & Test"))
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            gatewayUrlDraft = MamoGatewayProtocol.BASE_URL
                                            viewModel.updateGatewayBaseUrl(MamoGatewayProtocol.BASE_URL)
                                            editingGatewayUrl = false
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = androidx.compose.ui.graphics.Color.White),
                                        border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.35f)),
                                    ) {
                                        Text(tr("الافتراضي", "Default"))
                                    }
                                }
                            }
                        }

                        Text(
                            text = health?.let { tr(it.messageAr, it.messageEn) }
                                ?: tr("يتم التحقق من نقطة /health وجلب قائمة /models...", "Checking /health & fetching /models..."),
                            style = MaterialTheme.typography.bodySmall,
                            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f),
                        )

                        Surface(
                            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = ext.gold, modifier = Modifier.size(18.dp))
                                Text(
                                    text = tr(
                                        "أمان كامل: مفتاح GROQ_API_KEY محفوظ داخل Cloudflare Worker فقط ولا يُرسل من الهاتف.",
                                        "Zero-key APK: GROQ_API_KEY lives strictly inside Cloudflare Worker Secrets.",
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.resetDefaultGroqModel() },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.gold),
                                border = BorderStroke(1.dp, ext.gold.copy(alpha = 0.6f)),
                                modifier = Modifier.weight(1f).testTag("reset_default_model_button"),
                            ) {
                                Text(tr("الأساسي (GPT-OSS)", "Reset Default"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onOpenLocalModels,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = androidx.compose.ui.graphics.Color.White),
                                border = BorderStroke(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.35f)),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(tr("النماذج المحلية", "Offline Models"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            // 2. Active Selection Summary + Live Test Prompt
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder),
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
                                tr("النموذج النشط للمحادثة والامتحانات", "Active Chat & Exam Model"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            StatusBadge(
                                text = if (modelsFromServer) tr("مزامن من /models", "Synced /models") else tr("كتالوج Groq المعتمد", "Verified Groq Catalog"),
                                containerColor = if (modelsFromServer) ext.successContainer else ext.goldContainer,
                                contentColor = if (modelsFromServer) ext.success else ext.onGoldContainer,
                            )
                        }
                        Text(
                            text = prefs.selectedGroqModelId,
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = tr("نموذج OCR والقراءة البصرية النشط: ", "Active Vision & OCR Model: ") + prefs.selectedOcrModelId,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (syncMessage.isNotBlank()) {
                            Text(
                                text = syncMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        HorizontalDivider()
                        OutlinedTextField(
                            value = testPrompt,
                            onValueChange = { testPrompt = it },
                            label = { Text(tr("سؤال التجربة الفوري للنماذج", "Test Prompt for Model Benchmark")) },
                            minLines = 1,
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            item {
                SectionHeader(
                    title = tr("النماذج المتاحة (${models.size})", "Available Groq Models (${models.size})"),
                    actionLabel = tr("تحديث القائمة", "Sync"),
                    onAction = { viewModel.refreshGatewayStatusAndModels() },
                )
            }

            items(models, key = { it.id }) { model ->
                val isActiveChat = prefs.selectedGroqModelId == model.id
                val isActiveOcr = prefs.selectedOcrModelId == model.id
                val isTesting = testingModelId == model.id
                val testResult = testResults[model.id]

                GroqModelCard(
                    model = model,
                    isActiveChat = isActiveChat,
                    isActiveOcr = isActiveOcr,
                    isTesting = isTesting,
                    testResult = testResult,
                    onSelectChat = { viewModel.selectGroqModel(model.id, model.displayName) },
                    onSelectOcr = { viewModel.selectOcrModel(model.id) },
                    onTest = { viewModel.testGatewayModel(model.id, testPrompt) },
                )
            }

            // 3. Optional Cloudflare Worker Reference Snippet for /models endpoint
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder),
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
                                Text(
                                    tr("كود Cloudflare Worker المرجعي لنقطة /models", "Cloudflare Worker Script (/models + Vision OCR)"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    tr("انسخ هذا الكود إلى Worker لتحديث قائمة النماذج عن بُعد دون إصدار APK جديد", "Deploy on Cloudflare Worker to update models dynamically without new APK"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { showWorkerCode = !showWorkerCode }) {
                                Text(if (showWorkerCode) tr("إخفاء", "Hide") else tr("عرض", "Show"))
                            }
                        }
                        AnimatedVisibility(visible = showWorkerCode) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    color = DeepNavy,
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text(
                                        text = MamoGatewayProtocol.WORKER_REFERENCE_JS,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = androidx.compose.ui.graphics.Color(0xFFE7EEF8),
                                        modifier = Modifier.padding(12.dp),
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(MamoGatewayProtocol.WORKER_REFERENCE_JS))
                                        viewModel.showToast("تم نسخ كود Cloudflare Worker")
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(tr("نسخ كود Worker", "Copy Worker Script"))
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun GroqModelCard(
    model: GatewayModelInfo,
    isActiveChat: Boolean,
    isActiveOcr: Boolean,
    isTesting: Boolean,
    testResult: com.example.core.ModelTestResult?,
    onSelectChat: () -> Unit,
    onSelectOcr: () -> Unit,
    onTest: () -> Unit,
) {
    val ext = LocalMoallemColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("groq_model_card_${model.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isActiveChat) 1.8.dp else 1.dp,
            color = if (isActiveChat) ext.gold else ext.cardBorder,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isActiveChat) 2.dp else 0.5.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = model.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${model.developer} • ${model.id}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isActiveChat) {
                        StatusBadge(tr("النشط حالياً ✓", "Active ✓"), ext.goldContainer, ext.onGoldContainer)
                    } else if (model.available) {
                        StatusBadge(tr("متاح", "Available"), ext.successContainer, ext.success)
                    } else {
                        StatusBadge(tr("متوقف", "Unavailable"), MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.error)
                    }
                    if (isActiveOcr) {
                        StatusBadge(tr("نموذج OCR النشط", "Active OCR"), ext.academicBlueContainer, ext.academicBlue)
                    }
                }
            }

            Text(
                text = tr(model.descriptionAr, model.descriptionEn),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusBadge(model.speedLabel, ext.academicBlueContainer, ext.academicBlue)
                StatusBadge("${tr("السياق", "Context")}: ${model.contextLabel}", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                if (model.supportsVisionOcr) {
                    StatusBadge(tr("Vision + OCR", "Vision + OCR"), ext.goldContainer, ext.onGoldContainer)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onSelectChat,
                    enabled = model.available && !isActiveChat,
                    modifier = Modifier.weight(1f).testTag("select_model_${model.id}"),
                ) {
                    Icon(
                        imageVector = if (isActiveChat) Icons.Filled.CheckCircle else Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isActiveChat) tr("مفعّل", "Active") else tr("تعيين كنشط", "Use Model"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                OutlinedButton(
                    onClick = onTest,
                    enabled = model.available && !isTesting,
                    modifier = Modifier.weight(1f).testTag("test_model_${model.id}"),
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(if (isTesting) tr("جارٍ الاختبار...", "Testing...") else tr("تجربة النموذج", "Test Model"), maxLines = 1)
                }
            }

            if (model.supportsVisionOcr && !isActiveOcr) {
                TextButton(onClick = onSelectOcr, modifier = Modifier.align(Alignment.End)) {
                    Icon(Icons.Outlined.DocumentScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("تعيين كنموذج OCR الافتراضي", "Set as OCR Vision Model"))
                }
            }

            if (testResult != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (testResult.success) ext.successContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (testResult.success) tr("نجح الاتصال ✓", "Connection OK ✓") else tr("فشل الاتصال ✕", "Failed ✕"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (testResult.success) ext.success else MaterialTheme.colorScheme.error,
                            )
                            Text(
                                text = "${testResult.latencyMs} ms",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            text = "${tr("النموذج الفعلي", "Actual Model")}: ${testResult.actualModelId}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        )
                        if (testResult.success) {
                            Text(
                                text = testResult.responsePreview,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        } else {
                            Text(
                                text = testResult.errorMessage ?: tr("خطأ غير معروف", "Unknown error"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}
