package com.example.feature.models

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MoallemViewModel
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
    val testResults by viewModel.modelTestResults.collectAsStateWithLifecycle()
    val testingModelId by viewModel.testingModelId.collectAsStateWithLifecycle()
    val isAiBlocked by viewModel.isAiBlockedForCurrentUser.collectAsStateWithLifecycle()
    val isOfflineOnly = prefs.preferredAiMode == "OFFLINE_ONLY" || !prefs.allowCloudAiFallback

    val ext = LocalMoallemColors.current
    val pingResult = testResults[MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID]
    val isPinging = testingModelId == MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID
    var testPrompt by remember {
        mutableStateOf("مرحباً، اذكر نصيحة تربوية واحدة للمدرس بجملة عربية واضحة.")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        MoallemTopBar(
            title = tr("حالة خادم التطبيق الذكي", "Smart AI Server Status"),
            subtitle = tr("الاتصال السحابي والجاهزية المحلية", "Cloud Server Connection & Local Readiness"),
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = { viewModel.refreshGatewayStatusAndModels() },
                    modifier = Modifier.testTag("refresh_gateway_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = tr("تحديث حالة الخادم", "Refresh Server Status"),
                        tint = Color.White,
                    )
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (isAiBlocked) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Text(
                                text = tr(
                                    "تم إيقاف ميزات الذكاء الاصطناعي لهذا الحساب من قِبل الإدارة. تبقى إدارة الصفوف والطلاب مفتوحة كالمعتاد.",
                                    "AI features are disabled for this account by the administrator.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }

            // 1. Unified App Cloud Server Connection Status Card
            item {
                val connected = health?.isConnected == true && !isOfflineOnly && !isAiBlocked
                Card(
                    modifier = Modifier.fillMaxWidth().testTag("cloud_server_status_card"),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = DeepNavy),
                    border = BorderStroke(1.dp, ext.gold.copy(alpha = 0.65f)),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isAiBlocked -> MaterialTheme.colorScheme.error
                                                isOfflineOnly -> ext.gold
                                                connected -> ext.success
                                                else -> MaterialTheme.colorScheme.error
                                            }
                                        ),
                                )
                                Text(
                                    text = tr("خادم مُعلِّم الذكي السحابي", "MOALLEM Smart Cloud Server"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                            }

                            StatusBadge(
                                text = when {
                                    isAiBlocked -> tr("موقوف للحساب", "Disabled")
                                    isOfflineOnly -> tr("وضع أوفلاين", "Offline Mode")
                                    health == null -> tr("جارٍ الفحص...", "Checking...")
                                    connected -> tr("متصل • ${health!!.latencyMs} ms", "Connected • ${health!!.latencyMs} ms")
                                    else -> tr("غير متصل", "Disconnected")
                                },
                                containerColor = when {
                                    connected -> ext.successContainer
                                    isOfflineOnly -> ext.goldContainer
                                    else -> MaterialTheme.colorScheme.errorContainer
                                },
                                contentColor = when {
                                    connected -> ext.success
                                    isOfflineOnly -> ext.onGoldContainer
                                    else -> MaterialTheme.colorScheme.error
                                },
                            )
                        }

                        Text(
                            text = when {
                                isAiBlocked -> tr(
                                    "خدمة الذكاء السحابي موقوفة حالياً لهذا الحساب من الإدارة.",
                                    "Cloud AI is currently paused for this account by Admin.",
                                )
                                isOfflineOnly -> tr(
                                    "التطبيق مضبوط على الوضع المحلي فقط دون اتصال بالسحابة.",
                                    "App is currently set to Offline Only mode.",
                                )
                                else -> health?.let { tr(it.messageAr, it.messageEn) }
                                    ?: tr("جارٍ التحقق من حالة اتصال خادم التطبيق...", "Checking app cloud server connection...")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.88f),
                        )

                        Surface(
                            color = Color.White.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = ext.gold, modifier = Modifier.size(20.dp))
                                Text(
                                    text = tr(
                                        "اتصال مُدار ومشفّر تلقائياً من خادم التطبيق الرسمي دون الحاجة لإعداد أي مفاتيح أو اختيارات تقنية.",
                                        "Managed automatically through the official app server with zero manual keys required.",
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.9f),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { viewModel.refreshGatewayStatusAndModels() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ext.gold,
                                    contentColor = DeepNavy,
                                ),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("check_cloud_server_button"),
                            ) {
                                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(tr("فحص الاتصال", "Check Connection"), fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onOpenLocalModels,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("open_local_models_from_server_button"),
                            ) {
                                Icon(Icons.Outlined.Downloading, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(tr("النماذج المحلية", "Local Models"))
                            }
                        }
                    }
                }
            }

            // 2. Execution Mode & Live Server Test
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = tr("إعداد الاتصال السحابي والمحلي", "Cloud & Offline Mode"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tr("تفعيل الاتصال بخادم التطبيق الذكي", "Enable Smart Cloud Server"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = tr(
                                        "عند الإيقاف يعمل التطبيق في الوضع المحلي على جهازك فقط.",
                                        "When off, AI runs using on-device templates/models only.",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = prefs.allowCloudAiFallback && prefs.preferredAiMode != "OFFLINE_ONLY",
                                onCheckedChange = { enabled ->
                                    viewModel.setAllowCloudAiFallback(enabled)
                                    viewModel.setPreferredAiMode(if (enabled) "LOCAL_FIRST" else "OFFLINE_ONLY")
                                },
                                modifier = Modifier.testTag("server_cloud_toggle"),
                            )
                        }

                        HorizontalDivider()

                        Text(
                            text = tr("اختبار استجابة خادم التطبيق", "Test App Server Response"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        OutlinedTextField(
                            value = testPrompt,
                            onValueChange = { testPrompt = it },
                            label = { Text(tr("رسالة اختبار سريعة", "Quick Test Message")) },
                            minLines = 1,
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = {
                                viewModel.testGatewayModel(
                                    modelId = MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID,
                                    customPrompt = testPrompt,
                                )
                            },
                            enabled = !isPinging && !isAiBlocked && !isOfflineOnly,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ping_cloud_server_button"),
                        ) {
                            if (isPinging) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(tr("جارٍ اختبار الخادم...", "Testing Server..."))
                            } else {
                                Icon(Icons.Outlined.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(tr("اختبار جاهزية الخادم الآن", "Test Server Readiness Now"))
                            }
                        }

                        if (pingResult != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (pingResult.success) ext.successContainer.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = if (pingResult.success) tr("الخادم يعمل بنجاح ✓", "Server Online ✓")
                                            else tr("تعذر الاتصال بالخادم ✕", "Connection Failed ✕"),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (pingResult.success) ext.success else MaterialTheme.colorScheme.error,
                                        )
                                        if (pingResult.latencyMs > 0L) {
                                            Text(
                                                text = "${pingResult.latencyMs} ms",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                    if (pingResult.success) {
                                        Text(
                                            text = pingResult.responsePreview,
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    } else {
                                        Text(
                                            text = pingResult.errorMessage ?: tr("خطأ غير معروف", "Unknown error"),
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

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
