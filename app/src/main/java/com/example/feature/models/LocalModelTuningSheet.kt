package com.example.feature.models

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.LocalInferenceBackend
import com.example.core.LocalModelConfig
import com.example.core.LocalPersonaPreset
import com.example.core.LocalResponseLength
import com.example.core.LocalResponseStyle
import com.example.core.ModelTestResult
import com.example.designsystem.StatusBadge
import com.example.designsystem.tr
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.LocalMoallemColors
import kotlin.math.roundToInt

@Composable
fun LocalModelSummaryControlCard(
    config: LocalModelConfig,
    hasActiveModel: Boolean,
    onApplyQuickPreset: (LocalModelConfig) -> Unit,
    onOpenFullTuning: () -> Unit,
) {
    val ext = LocalMoallemColors.current
    val safe = remember(config) { config.normalized() }
    val lengthLabel = remember(safe.responseLength) { LocalResponseLength.fromCode(safe.responseLength) }
    val personaLabel = remember(safe.personaPreset) { LocalPersonaPreset.fromCode(safe.personaPreset) }

    Card(
        modifier = Modifier.fillMaxWidth().testTag("local_model_summary_control_card"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.65f)),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(
                            text = tr("التحكم الكامل بالنموذج المحلي", "Local Model Tuning & Persona"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = tr(
                                "تحكم بالـ Temperature والـ Tokens وطول الجواب والشخصية",
                                "Control temperature, tokens, response length, and persona",
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                StatusBadge(
                    text = tr(personaLabel.titleAr, personaLabel.titleEn),
                    containerColor = ext.goldContainer,
                    contentColor = ext.onGoldContainer,
                )
            }

            // Live parameter telemetry row
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    AssistChip(
                        onClick = onOpenFullTuning,
                        label = { Text("Temp: ${"%.2f".format(safe.temperature)}") },
                    )
                }
                item {
                    AssistChip(
                        onClick = onOpenFullTuning,
                        label = { Text("Tokens: ${safe.maxTokens}") },
                    )
                }
                item {
                    AssistChip(
                        onClick = onOpenFullTuning,
                        label = { Text(tr("الطول: ${lengthLabel.titleAr}", "Length: ${lengthLabel.titleEn}")) },
                    )
                }
                item {
                    AssistChip(
                        onClick = onOpenFullTuning,
                        label = { Text("Top-K: ${safe.topK} • Top-P: ${"%.2f".format(safe.topP)}") },
                    )
                }
                item {
                    AssistChip(
                        onClick = onOpenFullTuning,
                        label = { Text(tr("المعالج: ${safe.preferredBackend}", "Backend: ${safe.preferredBackend}")) },
                    )
                }
            }

            Text(
                text = tr("أوضاع جاهزة بلمسة واحدة:", "One-Tap Tuning Presets:"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = safe.personaPreset == LocalPersonaPreset.STRICT_TEACHER.code && safe.maxTokens == 1024,
                        onClick = { onApplyQuickPreset(LocalModelConfig.balancedDefault()) },
                        label = { Text(tr("متوازن", "Balanced")) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("preset_balanced_chip"),
                    )
                }
                item {
                    FilterChip(
                        selected = safe.personaPreset == LocalPersonaPreset.EXAM_AUTHOR.code,
                        onClick = { onApplyQuickPreset(LocalModelConfig.examPrecisePreset()) },
                        label = { Text(tr("دقيق وامتحانات", "Exam Precise")) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("preset_exam_chip"),
                    )
                }
                item {
                    FilterChip(
                        selected = safe.personaPreset == LocalPersonaPreset.CONCISE_SUMMARIZER.code,
                        onClick = { onApplyQuickPreset(LocalModelConfig.fastConcisePreset()) },
                        label = { Text(tr("سريع ومختصر", "Fast & Short")) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("preset_fast_chip"),
                    )
                }
                item {
                    FilterChip(
                        selected = safe.personaPreset == LocalPersonaPreset.CREATIVE_MENTOR.code,
                        onClick = { onApplyQuickPreset(LocalModelConfig.creativeIdeasPreset()) },
                        label = { Text(tr("إبداعي وأفكار", "Creative")) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("preset_creative_chip"),
                    )
                }
            }

            Button(
                onClick = onOpenFullTuning,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("open_local_model_tuning_button"),
            ) {
                Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (hasActiveModel) {
                        tr("تخصيص جميع المعاملات والشخصية واختبار النموذج", "Customize Parameters, Persona & Test")
                    } else {
                        tr("ضبط جميع معاملات النموذج المحلي وشخصيته", "Configure All Local Model Details")
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun LocalModelTuningDialog(
    initialConfig: LocalModelConfig,
    activeModelName: String?,
    isTesting: Boolean,
    testResult: ModelTestResult?,
    onDismiss: () -> Unit,
    onSave: (LocalModelConfig) -> Unit,
    onReset: () -> Unit,
    onTest: (prompt: String, draftConfig: LocalModelConfig) -> Unit,
) {
    val ext = LocalMoallemColors.current
    var draft by remember(initialConfig) { mutableStateOf(initialConfig.normalized()) }
    var useRandomSeed by remember(initialConfig.randomSeed) { mutableStateOf(initialConfig.randomSeed < 0) }
    var seedInput by remember(initialConfig.randomSeed) {
        mutableStateOf(if (initialConfig.randomSeed >= 0) initialConfig.randomSeed.toString() else "42")
    }
    var testPrompt by remember { mutableStateOf("اشرح باختصار فكرة تمهيدية مشوّقة لبداية الحصة.") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 600.dp)
                .fillMaxHeight(0.90f),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("تخصيص معاملات النموذج المحلي", "Local Model Tuning Studio"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = activeModelName
                                    ?: tr("سيُطبّق على أي نموذج محلي تفعّله", "Applies to the active local model"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = tr("إغلاق", "Close"))
                        }
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // 1. Quick Presets
                    Text(
                        text = tr("قوالب سريعة", "Quick Presets"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilledTonalButton(
                                onClick = {
                                    draft = LocalModelConfig.balancedDefault()
                                    useRandomSeed = true
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text(tr("متوازن", "Balanced")) }
                        }
                        item {
                            FilledTonalButton(
                                onClick = {
                                    draft = LocalModelConfig.examPrecisePreset()
                                    useRandomSeed = false
                                    seedInput = "42"
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text(tr("دقة وامتحانات", "Exam Precise")) }
                        }
                        item {
                            FilledTonalButton(
                                onClick = {
                                    draft = LocalModelConfig.fastConcisePreset()
                                    useRandomSeed = true
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text(tr("مختصر وسريع", "Fast Concise")) }
                        }
                        item {
                            FilledTonalButton(
                                onClick = {
                                    draft = LocalModelConfig.creativeIdeasPreset()
                                    useRandomSeed = true
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text(tr("إبداعي", "Creative")) }
                        }
                    }

                    // 2. Sampling & Token Controls
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ext.cardBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = tr("المعاملات التقنية (Sampling & Tokens)", "Engine Sampling & Token Parameters"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )

                            // Temperature
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(tr("درجة الحرارة (Temperature)", "Temperature"), fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "%.2f".format(draft.temperature),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Slider(
                                    value = draft.temperature,
                                    onValueChange = { raw ->
                                        val snapped = (raw * 20f).roundToInt() / 20f
                                        draft = draft.copy(temperature = snapped.coerceIn(0f, 2f))
                                    },
                                    valueRange = 0.0f..2.0f,
                                    modifier = Modifier.testTag("local_temp_slider"),
                                )
                                Text(
                                    text = tr(
                                        "0.0 = إجابات ثابتة ودقيقة جداً • 0.7 = متوازن • 1.2+ = إبداع وتنويع عالٍ",
                                        "0.0 = deterministic & strict • 0.7 = balanced • 1.2+ = creative",
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            HorizontalDivider()

                            // Max Tokens
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(tr("الحد الأقصى للرموز (Max Tokens)", "Max Tokens"), fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "${draft.maxTokens}",
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Slider(
                                    value = draft.maxTokens.toFloat(),
                                    onValueChange = { raw ->
                                        val stepped = ((raw / 128f).roundToInt() * 128).coerceIn(128, 4096)
                                        draft = draft.copy(maxTokens = stepped)
                                    },
                                    valueRange = 128f..4096f,
                                    modifier = Modifier.testTag("local_max_tokens_slider"),
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(listOf(256, 512, 1024, 2048, 4096)) { tokenPreset ->
                                        FilterChip(
                                            selected = draft.maxTokens == tokenPreset,
                                            onClick = { draft = draft.copy(maxTokens = tokenPreset) },
                                            label = { Text("$tokenPreset") },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        )
                                    }
                                }
                            }

                            HorizontalDivider()

                            // Top-K
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("Top-K", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "${draft.topK}",
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Slider(
                                    value = draft.topK.toFloat(),
                                    onValueChange = { raw ->
                                        draft = draft.copy(topK = raw.roundToInt().coerceIn(1, 100))
                                    },
                                    valueRange = 1f..100f,
                                    modifier = Modifier.testTag("local_topk_slider"),
                                )
                            }

                            // Top-P
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("Top-P", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "%.2f".format(draft.topP),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Slider(
                                    value = draft.topP,
                                    onValueChange = { raw ->
                                        val snapped = (raw * 20f).roundToInt() / 20f
                                        draft = draft.copy(topP = snapped.coerceIn(0.05f, 1.0f))
                                    },
                                    valueRange = 0.05f..1.0f,
                                    modifier = Modifier.testTag("local_topp_slider"),
                                )
                            }

                            HorizontalDivider()

                            // Context History Turns
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(tr("ذاكرة سياق المحادثة (عدد الرسائل)", "Context History Turns"), fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "${draft.contextTurns}",
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Slider(
                                    value = draft.contextTurns.toFloat(),
                                    onValueChange = { raw ->
                                        draft = draft.copy(contextTurns = raw.roundToInt().coerceIn(0, 12))
                                    },
                                    valueRange = 0f..12f,
                                    modifier = Modifier.testTag("local_context_turns_slider"),
                                )
                            }

                            HorizontalDivider()

                            // Random Seed
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tr("بذرة عشوائية تلقائية (Random Seed)", "Auto Random Seed"), fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = tr("عند الإيقاف يثبت الجواب لنفس السؤال", "Disable for deterministic repeatable outputs"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = useRandomSeed,
                                    onCheckedChange = { checked ->
                                        useRandomSeed = checked
                                        draft = draft.copy(
                                            randomSeed = if (checked) -1 else (seedInput.toIntOrNull()?.coerceIn(0, 999_999) ?: 42)
                                        )
                                    },
                                )
                            }
                            if (!useRandomSeed) {
                                OutlinedTextField(
                                    value = seedInput,
                                    onValueChange = { raw ->
                                        if (raw.all(Char::isDigit) && raw.length <= 6) {
                                            seedInput = raw
                                            draft = draft.copy(randomSeed = raw.toIntOrNull() ?: 42)
                                        }
                                    },
                                    label = { Text(tr("قيمة البذرة الثابتة (Seed)", "Fixed Seed Value")) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            HorizontalDivider()

                            // Hardware Backend
                            Text(tr("معالج التشغيل على الجهاز (Backend)", "Hardware Acceleration Backend"), fontWeight = FontWeight.SemiBold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(LocalInferenceBackend.entries, key = { it.code }) { backend ->
                                    FilterChip(
                                        selected = draft.preferredBackend == backend.code,
                                        onClick = { draft = draft.copy(preferredBackend = backend.code) },
                                        label = { Text(tr(backend.titleAr, backend.titleEn)) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                }
                            }
                        }
                    }

                    // 3. Response Length, Style & Language
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ext.cardBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = tr("طول الجواب والأسلوب واللغة", "Response Length, Style & Language"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )

                            Text(tr("طول الجواب:", "Response Length:"), style = MaterialTheme.typography.labelMedium)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(LocalResponseLength.entries, key = { it.code }) { item ->
                                    FilterChip(
                                        selected = draft.responseLength == item.code,
                                        onClick = { draft = draft.copy(responseLength = item.code) },
                                        label = { Text(tr(item.titleAr, item.titleEn)) },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("length_chip_${item.code}"),
                                    )
                                }
                            }

                            Text(tr("أسلوب العرض:", "Formatting Style:"), style = MaterialTheme.typography.labelMedium)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(LocalResponseStyle.entries, key = { it.code }) { item ->
                                    FilterChip(
                                        selected = draft.responseStyle == item.code,
                                        onClick = { draft = draft.copy(responseStyle = item.code) },
                                        label = { Text(tr(item.titleAr, item.titleEn)) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                }
                            }

                            Text(tr("لغة الإجابة:", "Output Language:"), style = MaterialTheme.typography.labelMedium)
                            val langs = listOf(
                                "AUTO" to tr("تلقائي (لغة السؤال)", "Auto"),
                                "AR" to "العربية",
                                "EN" to "English",
                                "FR" to "Français",
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(langs, key = { it.first }) { (code, label) ->
                                    FilterChip(
                                        selected = draft.responseLanguage == code,
                                        onClick = { draft = draft.copy(responseLanguage = code) },
                                        label = { Text(label) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                }
                            }
                        }
                    }

                    // 4. Model Persona & Custom System Prompt
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.55f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = tr("شخصية النموذج وتعليمات النظام (Persona / System Prompt)", "Model Persona & System Prompt"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(LocalPersonaPreset.entries, key = { it.code }) { preset ->
                                    FilterChip(
                                        selected = draft.personaPreset == preset.code,
                                        onClick = {
                                            draft = draft.copy(
                                                personaPreset = preset.code,
                                                customSystemPrompt = if (preset == LocalPersonaPreset.CUSTOM) {
                                                    draft.customSystemPrompt
                                                } else {
                                                    preset.defaultSystemPrompt
                                                },
                                            )
                                        },
                                        label = { Text(tr(preset.titleAr, preset.titleEn)) },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("persona_chip_${preset.code}"),
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = draft.customSystemPrompt,
                                onValueChange = { text ->
                                    draft = draft.copy(
                                        personaPreset = LocalPersonaPreset.CUSTOM.code,
                                        customSystemPrompt = text.take(1200),
                                    )
                                },
                                label = { Text(tr("وصف الشخصية والتعليمات الدائمة للنموذج", "Custom System Persona Instructions")) },
                                minLines = 3,
                                maxLines = 6,
                                modifier = Modifier.fillMaxWidth().testTag("local_model_system_prompt_input"),
                            )
                        }
                    }

                    // 5. Live Test Section (if active model exists)
                    if (!activeModelName.isNullOrBlank()) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                            border = BorderStroke(1.dp, ext.cardBorder),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = tr("اختبار الإعدادات الحالية على «$activeModelName»", "Test Current Config on $activeModelName"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                OutlinedTextField(
                                    value = testPrompt,
                                    onValueChange = { testPrompt = it },
                                    label = { Text(tr("رسالة اختبار", "Test Prompt")) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedButton(
                                    onClick = { onTest(testPrompt, draft) },
                                    enabled = !isTesting,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("test_local_model_tuning_button"),
                                ) {
                                    if (isTesting) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Text(tr("جارٍ التوليد محلياً...", "Generating locally..."))
                                    } else {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(tr("تجربة التوليد بالإعدادات الحالية", "Run Local Test"))
                                    }
                                }
                                testResult?.let { res ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (res.success) ext.successContainer.copy(alpha = 0.55f)
                                        else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                            Text(
                                                text = if (res.success) {
                                                    tr("تم التوليد محلياً (${res.latencyMs} ms)", "Generated locally (${res.latencyMs} ms)")
                                                } else {
                                                    tr("تعذر الاختبار", "Test failed")
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (res.success) ext.success else MaterialTheme.colorScheme.error,
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = if (res.success) res.responsePreview else (res.errorMessage ?: "خطأ"),
                                                style = MaterialTheme.typography.bodySmall,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Footer Actions
                Surface(
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                draft = LocalModelConfig.balancedDefault()
                                useRandomSeed = true
                                onReset()
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("reset_local_model_tuning_button"),
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr("افتراضي", "Reset"))
                        }
                        Button(
                            onClick = {
                                val normalized = draft.normalized()
                                onSave(normalized)
                                onDismiss()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("save_local_model_tuning_button"),
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("حفظ وتطبيق على النموذج", "Save & Apply"))
                        }
                    }
                }
            }
        }
    }
}
