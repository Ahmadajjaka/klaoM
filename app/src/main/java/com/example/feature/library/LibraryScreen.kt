package com.example.feature.library

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MoallemViewModel
import com.example.core.PrintableDocumentPayload
import com.example.database.DocumentItemEntity
import com.example.database.LibraryResourceEntity
import com.example.designsystem.*
import com.example.ui.theme.LocalMoallemColors

private val RESOURCE_TYPES = listOf(
    "ALL" to ("الكل" to "All"),
    "SUMMARY" to ("ملخص" to "Summary"),
    "LESSON_PLAN" to ("خطة درس" to "Lesson Plan"),
    "WORKSHEET" to ("ورقة عمل" to "Worksheet"),
    "EXAM" to ("امتحان" to "Exam"),
    "BOOK" to ("كتاب / مرجع" to "Book / Ref"),
    "PDF" to ("PDF" to "PDF"),
    "DOCX" to ("Word" to "DOCX"),
    "IMAGE" to ("صورة" to "Image"),
)

@Composable
fun LibraryScreen(
    viewModel: MoallemViewModel,
    onBack: () -> Unit,
    onOpenDocuments: () -> Unit,
) {
    val resources by viewModel.libraryResources.collectAsStateWithLifecycle()
    val curricula by viewModel.curricula.collectAsStateWithLifecycle()
    val profile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ext = LocalMoallemColors.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf("ALL") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedResource by remember { mutableStateOf<LibraryResourceEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<LibraryResourceEntity?>(null) }

    val filtered = remember(resources, searchQuery, selectedType, favoritesOnly) {
        resources.filter { item ->
            val matchesType = selectedType == "ALL" || item.resourceType == selectedType
            val matchesFav = !favoritesOnly || item.isFavorite
            val matchesSearch = searchQuery.isBlank() ||
                item.title.contains(searchQuery, ignoreCase = true) ||
                item.subject.contains(searchQuery, ignoreCase = true) ||
                item.curriculum.contains(searchQuery, ignoreCase = true) ||
                item.folderName.contains(searchQuery, ignoreCase = true) ||
                item.tagsCsv.contains(searchQuery, ignoreCase = true) ||
                item.contentText.contains(searchQuery, ignoreCase = true)
            matchesType && matchesFav && matchesSearch
        }
    }

    Scaffold(
        topBar = {
            MoallemTopBar(
                title = tr("المكتبة التعليمية", "Educational Library"),
                subtitle = tr("موادك، ملفاتك، ومراجعك حسب المنهاج والمادة", "Your personal files & curriculum resources"),
                onBack = onBack,
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(tr("إضافة مادة / ملف", "Add Resource")) },
                modifier = Modifier.testTag("add_library_resource_fab"),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(tr("ابحث بالعنوان، المادة، المنهاج، أو الوسم...", "Search by title, subject, curriculum, tag...")) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Outlined.Close, contentDescription = tr("مسح البحث", "Clear"))
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_search_input"),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = favoritesOnly,
                        onClick = { favoritesOnly = !favoritesOnly },
                        label = { Text(tr("المفضلة", "Favorites")) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (favoritesOnly) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        modifier = Modifier.testTag("library_favorites_filter"),
                    )
                    RESOURCE_TYPES.forEach { (code, labels) ->
                        FilterChip(
                            selected = selectedType == code,
                            onClick = { selectedType = code },
                            label = { Text(tr(labels.first, labels.second)) },
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (filtered.isEmpty()) {
                    item {
                        LuxuryEmptyState(
                            title = tr("المكتبة جاهزة لإضافة مواردك", "Your library is ready"),
                            subtitle = tr(
                                "أضف ملخصاتك، أوراق العمل، خطط الدروس، أو استورد ملفات PDF وWord وصورك التعليمية الخاصة لتنظيمها حسب المنهاج السوري أو أي منهاج.",
                                "Add summaries, worksheets, or import your own PDF, Word, and image files organized by curriculum.",
                            ),
                            actionLabel = tr("إضافة أول مورد تعليمي", "Add First Resource"),
                            onAction = { showAddDialog = true },
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { item ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedResource = item }
                                .testTag("library_item_${item.id}"),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = resourceIcon(item.resourceType),
                                    contentDescription = null,
                                    tint = ext.academicBlue,
                                    modifier = Modifier.size(28.dp),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = listOf(item.curriculum, item.subject, item.gradeLevel, item.folderName)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusBadge(
                                            text = item.resourceType,
                                            containerColor = ext.academicBlueContainer,
                                            contentColor = ext.academicBlue,
                                        )
                                        if (item.fileUri.isNotBlank()) {
                                            StatusBadge(
                                                text = tr("ملف مرفق", "Attached File"),
                                                containerColor = ext.goldContainer,
                                                contentColor = ext.onGoldContainer,
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = { viewModel.saveLibraryResource(item.copy(isFavorite = !item.isFavorite)) },
                                    modifier = Modifier.testTag("fav_library_${item.id}"),
                                ) {
                                    Icon(
                                        imageVector = if (item.isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                        contentDescription = tr("مفضلة", "Favorite"),
                                        tint = if (item.isFavorite) ext.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = { deleteTarget = item },
                                    modifier = Modifier.testTag("delete_library_${item.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = tr("حذف", "Delete"),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddLibraryResourceDialog(
            defaultCurriculum = profile?.defaultCurriculum?.ifBlank { curricula.firstOrNull()?.name ?: "المنهاج السوري" } ?: "المنهاج السوري",
            defaultCountry = profile?.country?.ifBlank { "سوريا" } ?: "سوريا",
            onDismiss = { showAddDialog = false },
            onSave = { entity ->
                viewModel.saveLibraryResource(entity)
                showAddDialog = false
            },
        )
    }

    selectedResource?.let { item ->
        AlertDialog(
            onDismissRequest = { selectedResource = null },
            title = { Text(item.title, style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = listOf(item.curriculum, item.stage, item.gradeLevel, item.subject, item.unitName)
                            .filter { it.isNotBlank() }
                            .joinToString(" • "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (item.contentText.isNotBlank()) {
                        Text(
                            text = item.contentText,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (item.fileUri.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                try {
                                    val openIntent = Intent(Intent.ACTION_VIEW).apply {
                                        data = Uri.parse(item.fileUri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(openIntent, item.title))
                                } catch (_: Exception) {
                                    viewModel.showToast("تعذر فتح الملف المرفق على هذا الجهاز")
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("فتح الملف المرفق", "Open Attached File"))
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveDocument(
                            DocumentItemEntity(
                                title = item.title,
                                templateType = if (item.resourceType == "EXAM") "EXAM" else "SUMMARY",
                                schoolHeader = profile?.printHeader?.ifBlank { profile?.institution.orEmpty() }.orEmpty(),
                                bodyText = item.contentText.ifBlank { "مورد تعليمي: ${item.title}\nالمادة: ${item.subject}" },
                            )
                        )
                        selectedResource = null
                        onOpenDocuments()
                    },
                ) {
                    Text(tr("تحرير في الاستوديو", "Edit in Studio"))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            val pdf = viewModel.container.exportEngine.exportToPdf(
                                PrintableDocumentPayload(
                                    title = item.title,
                                    schoolHeader = profile?.institution.orEmpty(),
                                    teacherName = profile?.fullName.orEmpty(),
                                    footerText = item.curriculum,
                                    bodyText = item.contentText.ifBlank { item.title },
                                )
                            )
                            viewModel.container.exportEngine.shareFile(pdf, "application/pdf")
                        },
                    ) {
                        Text("PDF")
                    }
                    TextButton(onClick = { selectedResource = null }) {
                        Text(tr("إغلاق", "Close"))
                    }
                }
            },
        )
    }

    deleteTarget?.let { target ->
        ConfirmDangerDialog(
            title = tr("حذف من المكتبة", "Delete Resource"),
            message = tr("هل تريد حذف «${target.title}» من مكتبتك التعليمية؟", "Delete '${target.title}' from your library?"),
            confirmLabel = tr("حذف", "Delete"),
            onConfirm = {
                viewModel.deleteLibraryResource(target.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun AddLibraryResourceDialog(
    defaultCurriculum: String,
    defaultCountry: String,
    onDismiss: () -> Unit,
    onSave: (LibraryResourceEntity) -> Unit,
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("SUMMARY") }
    var curriculum by remember { mutableStateOf(defaultCurriculum) }
    var subject by remember { mutableStateOf("") }
    var gradeLevel by remember { mutableStateOf("") }
    var folderName by remember { mutableStateOf("عام") }
    var contentText by remember { mutableStateOf("") }
    var attachedUri by remember { mutableStateOf("") }

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
            attachedUri = uri.toString()
            if (title.isBlank()) title = uri.lastPathSegment?.substringAfterLast("/") ?: "ملف تعليمي"
            type = if (uri.toString().contains("pdf", ignoreCase = true)) "PDF" else "DOCX"
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            attachedUri = uri.toString()
            type = "IMAGE"
            if (title.isBlank()) title = "صورة تعليمية"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("إضافة مورد تعليمي", "Add Educational Resource")) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(tr("العنوان *", "Title *")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("library_title_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RESOURCE_TYPES.drop(1).forEach { (code, labels) ->
                        FilterChip(
                            selected = type == code,
                            onClick = { type = code },
                            label = { Text(tr(labels.first, labels.second)) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text(tr("المادة", "Subject")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = gradeLevel,
                        onValueChange = { gradeLevel = it },
                        label = { Text(tr("الصف", "Grade")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = curriculum,
                        onValueChange = { curriculum = it },
                        label = { Text(tr("المنهاج", "Curriculum")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = folderName,
                        onValueChange = { folderName = it },
                        label = { Text(tr("المجلد", "Folder")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = contentText,
                    onValueChange = { contentText = it },
                    label = { Text(tr("محتوى نصي / ملخص (اختياري)", "Notes / Summary Text (Optional)")) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            docPicker.launch(
                                arrayOf(
                                    "application/pdf",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    "text/plain",
                                )
                            )
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("استيراد ملف", "Import File"), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("اختيار صورة", "Pick Image"), maxLines = 1)
                    }
                }
                if (attachedUri.isNotBlank()) {
                    Text(
                        text = tr("تم إرفاق ملف محلي بنجاح ✓", "Local file attached ✓"),
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalMoallemColors.current.success,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onSave(
                            LibraryResourceEntity(
                                title = title.trim(),
                                resourceType = type,
                                country = defaultCountry,
                                curriculum = curriculum.trim(),
                                gradeLevel = gradeLevel.trim(),
                                subject = subject.trim(),
                                folderName = folderName.trim().ifBlank { "عام" },
                                contentText = contentText.trim(),
                                fileUri = attachedUri,
                            )
                        )
                    }
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("save_library_resource_button"),
            ) {
                Text(tr("حفظ", "Save"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("إلغاء", "Cancel"))
            }
        },
    )
}

private fun resourceIcon(type: String) = when (type) {
    "PDF" -> Icons.Outlined.PictureAsPdf
    "DOCX" -> Icons.Outlined.Description
    "IMAGE" -> Icons.Outlined.Image
    "EXAM" -> Icons.Outlined.Quiz
    "BOOK" -> Icons.Outlined.MenuBook
    "WORKSHEET" -> Icons.Outlined.Assignment
    else -> Icons.Outlined.FolderOpen
}
