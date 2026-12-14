package com.example.feature.ai

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AiStreamState
import com.example.MoallemViewModel
import com.example.database.AiMessageEntity
import com.example.database.DocumentItemEntity
import com.example.database.LibraryResourceEntity
import com.example.designsystem.*
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.LocalMoallemColors

@Composable
fun AiAssistantScreen(
    viewModel: MoallemViewModel,
    initialPrompt: String = "",
    initialCategory: String = "LESSON_PREP",
    onOpenDocuments: () -> Unit,
    onOpenLocalModels: () -> Unit = {},
    onOpenGroqModels: () -> Unit = {},
    onOpenOcrScanner: () -> Unit = {},
) {
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val messages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val streamState by viewModel.aiStreamState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val activeLocalModel by viewModel.activeLocalModel.collectAsStateWithLifecycle()
    val gatewayHealth by viewModel.gatewayHealth.collectAsStateWithLifecycle()
    val isAiBlocked by viewModel.isAiBlockedForCurrentUser.collectAsStateWithLifecycle()
    val aiConfig by viewModel.aiConfig.collectAsStateWithLifecycle()

    val ext = LocalMoallemColors.current
    val context = LocalContext.current

    var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
    var promptText by remember(initialPrompt) { mutableStateOf(initialPrompt) }
    var isListening by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var editingMessage by remember { mutableStateOf<AiMessageEntity?>(null) }

    val quickTasks = listOf(
        Triple("LESSON_PREP", tr("تحضير درس", "Lesson Prep") to tr("خطة شاملة", "Full Plan"), Icons.Filled.MenuBook),
        Triple("CONTENT", tr("إنشاء امتحان", "Exam Draft") to tr("أسئلة متنوعة", "Questions"), Icons.Outlined.Quiz),
        Triple("EXPLAIN", tr("إنشاء ورقة عمل", "Worksheet") to tr("ممارسة وتطبيق", "Practice"), Icons.Outlined.Description),
    )

    val starterPrompts = remember(selectedCategory) {
        when (selectedCategory) {
            "LESSON_PREP" -> listOf(
                "ساعدني في تحضير درس فيزياء للصف الثالث الثانوي مع الأهداف وزمن الأنشطة",
                "حضّر خطة درس تفاعلية لمادة الرياضيات مع مثال محلول وتقويم ختامي",
            )
            "EXPLAIN" -> listOf(
                "اشرح مفهوم البناء الضوئي بثلاثة مستويات مع أمثلة وتشبيهات واضحة",
                "أعد ورقة عمل متدرجة مع أسئلة تطبيقية وإجابات نموذجية",
            )
            else -> listOf(
                "أنشئ مجموعة أسئلة متنوعة لاختبار قصير مع سلّم التصحيح",
                "اقترح أنشطة إثرائية وعلاجية لدعم تفاوت مستويات الطلاب",
            )
        }
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            viewModel.container.voiceController.startListening(
                isArabic = prefs.isArabic,
                onResult = { spoken -> promptText = spoken },
                onError = { viewModel.showToast(it) },
                onListeningChanged = { isListening = it },
            )
        } else {
            viewModel.showToast("صلاحية الميكروفون مطلوبة للإملاء الصوتي")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        MoallemBrandTopBar(
            actions = {
                IconButton(
                    onClick = onOpenGroqModels,
                    modifier = Modifier.testTag("ai_open_server_status_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = tr("حالة خادم الذكاء السحابي", "Cloud AI Server Status"),
                        tint = Color.White,
                    )
                }
                IconButton(onClick = { showHistoryDialog = true }) {
                    Icon(Icons.Outlined.History, contentDescription = tr("سجل المحادثات", "History"), tint = Color.White)
                }
                IconButton(
                    onClick = { viewModel.selectConversation(null) },
                    modifier = Modifier.testTag("ai_new_chat_button"),
                ) {
                    Icon(Icons.Filled.AddComment, contentDescription = tr("محادثة جديدة", "New Chat"), tint = Color.White)
                }
            },
        )

        // Compact Cloud AI Server Status Bar
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    if (activeLocalModel != null) onOpenLocalModels() else onOpenGroqModels()
                },
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.8.dp, ext.cardBorder),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    val isOnline = gatewayHealth?.isConnected == true
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isAiBlocked -> MaterialTheme.colorScheme.error
                                    activeLocalModel != null -> ext.gold
                                    isOnline -> ext.success
                                    else -> MaterialTheme.colorScheme.error
                                }
                            ),
                    )
                    Text(
                        text = when {
                            isAiBlocked -> tr("الذكاء الاصطناعي موقوف لهذا الحساب", "AI Disabled for Account")
                            activeLocalModel != null -> tr("محلي: ${activeLocalModel!!.name}", "Local: ${activeLocalModel!!.name}")
                            else -> tr("خادم مُعلِّم الذكي السحابي", "Moallem Smart Cloud AI")
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(
                        text = when {
                            isAiBlocked -> tr("موقوف", "Blocked")
                            gatewayHealth?.isConnected == true -> tr("متصل", "Online")
                            else -> tr("فحص الخادم", "Server")
                        },
                        containerColor = when {
                            isAiBlocked -> MaterialTheme.colorScheme.errorContainer
                            gatewayHealth?.isConnected == true -> ext.successContainer
                            else -> ext.goldContainer
                        },
                        contentColor = when {
                            isAiBlocked -> MaterialTheme.colorScheme.error
                            gatewayHealth?.isConnected == true -> ext.success
                            else -> ext.onGoldContainer
                        },
                    )
                    Icon(
                        imageVector = Icons.Outlined.Downloading,
                        contentDescription = tr("النماذج المحلية", "Local Models"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable { onOpenLocalModels() },
                    )
                }
            }
        }

        if (isAiBlocked) {
            AiBlockedBanner(
                supportContact = aiConfig.effectiveWhatsAppContact(),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }

        // Chat Conversation Area (Warm Ivory & Soft Sky-Blue Bubbles matching Reference Image 2)
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (messages.isEmpty() && streamState is AiStreamState.Idle) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = tr("ابدأ بسؤال المساعد أو اختر من القوالب:", "Start chatting or pick a prompt:"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        starterPrompts.forEach { suggestion ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isAiBlocked) {
                                        viewModel.sendAiPrompt(selectedCategory, suggestion)
                                    },
                                shape = RoundedCornerShape(16.dp),
                                color = ext.aiBubble,
                                border = BorderStroke(1.dp, ext.academicBlue.copy(alpha = 0.2f)),
                            ) {
                                Text(
                                    text = suggestion,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == "user"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    if (isUser) {
                        Spacer(Modifier.width(28.dp))
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(18.dp),
                            color = ext.userBubble,
                            border = BorderStroke(1.dp, ext.cardBorder),
                        ) {
                            Text(
                                text = msg.content,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(DeepNavy),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(ext.statSkyBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.SmartToy, contentDescription = null, tint = DeepNavy, modifier = Modifier.size(18.dp))
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(18.dp),
                            color = ext.aiBubble,
                            border = BorderStroke(1.dp, ext.academicBlue.copy(alpha = 0.18f)),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(text = msg.content, style = MaterialTheme.typography.bodyMedium)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    AssistChip(
                                        onClick = { viewModel.container.voiceController.speak(msg.content, prefs.isArabic) },
                                        label = { Text(tr("استماع", "Speak")) },
                                        leadingIcon = { Icon(Icons.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                    )
                                    AssistChip(
                                        onClick = { editingMessage = msg },
                                        label = { Text(tr("تعديل", "Edit")) },
                                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                    )
                                    AssistChip(
                                        onClick = {
                                            viewModel.saveLibraryResource(
                                                LibraryResourceEntity(
                                                    title = msg.content.lines().firstOrNull()?.take(48)?.ifBlank { "محتوى تعليمي" } ?: "محتوى تعليمي",
                                                    resourceType = if (selectedCategory == "LESSON_PREP") "LESSON_PLAN" else "SUMMARY",
                                                    curriculum = profile?.defaultCurriculum ?: "المنهاج السوري",
                                                    subject = profile?.specialtiesCsv?.split(",")?.firstOrNull().orEmpty(),
                                                    contentText = msg.content,
                                                    folderName = "المساعد الذكي",
                                                )
                                            )
                                        },
                                        label = { Text(tr("للمكتبة", "Library")) },
                                    )
                                    AssistChip(
                                        onClick = {
                                            viewModel.saveDocument(
                                                DocumentItemEntity(
                                                    title = msg.content.lines().firstOrNull()?.take(48)?.ifBlank { "مستند تعليمي" } ?: "مستند تعليمي",
                                                    templateType = if (selectedCategory == "LESSON_PREP") "LESSON_PLAN" else "WORKSHEET",
                                                    schoolHeader = profile?.printHeader?.ifBlank { profile?.institution.orEmpty() }.orEmpty(),
                                                    footerText = profile?.printFooter.orEmpty(),
                                                    bodyText = msg.content,
                                                )
                                            )
                                            onOpenDocuments()
                                        },
                                        label = { Text("PDF") },
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                    }
                }
            }

            when (val s = streamState) {
                is AiStreamState.Loading -> {
                    item {
                        Surface(shape = RoundedCornerShape(18.dp), color = ext.aiBubble) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text(tr("جارٍ الإعداد عبر الذكاء الاصطناعي...", "Preparing response..."))
                            }
                        }
                    }
                }
                is AiStreamState.Streaming -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = ext.aiBubble,
                            border = BorderStroke(1.dp, ext.gold),
                        ) {
                            Text(s.text, modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                is AiStreamState.Error -> {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(s.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { viewModel.regenerateLastAiResponse(selectedCategory) },
                                        enabled = !isAiBlocked,
                                    ) {
                                        Text(tr("إعادة المحاولة", "Retry"))
                                    }
                                    OutlinedButton(onClick = onOpenGroqModels) {
                                        Text(tr("فحص الخادم", "Check Server"))
                                    }
                                }
                            }
                        }
                    }
                }
                AiStreamState.Idle -> Unit
            }
        }

        // Reference Quick Tasks Strip (3 Horizontal Cards above input bar)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Bolt, contentDescription = null, tint = ext.gold, modifier = Modifier.size(16.dp))
                Text(tr("المهام السريعة", "Quick Tasks"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                quickTasks.forEach { (catCode, labels, icon) ->
                    val active = selectedCategory == catCode
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedCategory = catCode }
                            .testTag("ai_cat_$catCode"),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(if (active) 1.5.dp else 1.dp, if (active) DeepNavy else ext.cardBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(icon, contentDescription = null, tint = DeepNavy, modifier = Modifier.size(20.dp))
                            Text(labels.first, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(labels.second, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // Reference Bottom Input Bar (+ OCR/Attach, Pill Input, Gold Send Button)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ext.cardBorder),
            shadowElevation = 2.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(
                    onClick = onOpenOcrScanner,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = tr("ماسح الكتب OCR", "Smart OCR Scanner"), tint = DeepNavy)
                }
                IconButton(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            viewModel.container.voiceController.startListening(
                                isArabic = prefs.isArabic,
                                onResult = { promptText = it },
                                onError = { viewModel.showToast(it) },
                                onListeningChanged = { isListening = it },
                            )
                        } else {
                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    enabled = !isAiBlocked,
                    modifier = Modifier.size(36.dp).testTag("ai_voice_mic_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = tr("إملاء صوتي", "Voice Input"),
                        tint = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                TextField(
                    value = promptText,
                    onValueChange = { promptText = it },
                    enabled = !isAiBlocked,
                    placeholder = {
                        Text(
                            if (isAiBlocked) tr("الذكاء موقوف لهذا الحساب", "AI disabled for account")
                            else tr("اكتب سؤالك هنا...", "Type your question here...")
                        )
                    },
                    maxLines = 3,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_prompt_input"),
                )

                IconButton(
                    onClick = {
                        val toSend = promptText.trim()
                        if (toSend.isNotBlank()) {
                            promptText = ""
                            viewModel.sendAiPrompt(selectedCategory, toSend)
                        }
                    },
                    enabled = !isAiBlocked && promptText.isNotBlank() && streamState !is AiStreamState.Loading && streamState !is AiStreamState.Streaming,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (isAiBlocked) MaterialTheme.colorScheme.surfaceVariant else ChampagneGold)
                        .testTag("ai_send_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = tr("إرسال", "Send"), tint = DeepNavy)
                }
            }
        }
    }

    if (showHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = { Text(tr("سجل محادثات المساعد (${conversations.size})", "AI Conversations")) },
            text = {
                if (conversations.isEmpty()) {
                    Text(tr("لا توجد محادثات محفوظة بعد.", "No saved conversations yet."))
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(conversations, key = { it.id }) { c ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.selectConversation(c.id)
                                        selectedCategory = c.taskCategory
                                        showHistoryDialog = false
                                    }
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(c.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(c.taskCategory, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { viewModel.deleteConversation(c.id) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = tr("حذف", "Delete"), tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showHistoryDialog = false }) { Text(tr("إغلاق", "Close")) } },
        )
    }

    if (editingMessage != null) {
        var edited by remember(editingMessage) { mutableStateOf(editingMessage!!.content) }
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            title = { Text(tr("تعديل المحتوى التعليمي", "Edit AI Content")) },
            text = {
                OutlinedTextField(
                    value = edited,
                    onValueChange = { edited = it },
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateAiMessage(editingMessage!!, edited)
                    editingMessage = null
                }) { Text(tr("حفظ التعديل", "Save")) }
            },
            dismissButton = { TextButton(onClick = { editingMessage = null }) { Text(tr("إلغاء", "Cancel")) } },
        )
    }
}
