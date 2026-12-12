package com.example.feature.backup

import android.content.Intent
import android.net.Uri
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MoallemViewModel
import com.example.core.FolderBackupEntry
import com.example.designsystem.*
import com.example.ui.theme.LocalMoallemColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupAndSyncScreen(
    viewModel: MoallemViewModel,
    onBack: () -> Unit,
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val folderBackups by viewModel.folderBackups.collectAsStateWithLifecycle()
    val backupBusy by viewModel.backupBusy.collectAsStateWithLifecycle()
    val auditEvents by viewModel.auditEvents.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = LocalMoallemColors.current

    var useEncryption by remember { mutableStateOf(false) }
    var savePassphrase by remember { mutableStateOf("") }

    var pendingRestoreEntry by remember { mutableStateOf<FolderBackupEntry?>(null) }
    var pendingExternalRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var pendingExternalEncrypted by remember { mutableStateOf(false) }
    var restorePassphrase by remember { mutableStateOf("") }

    var deleteEntryTarget by remember { mutableStateOf<FolderBackupEntry?>(null) }
    var showWipeDialog by remember { mutableStateOf(false) }

    LaunchedEffect(prefs.backupFolderUri) {
        if (prefs.backupFolderUri.isNotBlank()) {
            viewModel.refreshFolderBackups()
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            } catch (_: Exception) {
            }
            viewModel.selectBackupFolder(uri)
        }
    }

    val externalFileRestoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val isEnc = viewModel.container.backupManager.inspectIsEncryptedUri(uri)
                pendingExternalEncrypted = isEnc
                restorePassphrase = ""
                pendingExternalRestoreUri = uri
            }
        }
    }

    val lastBackupLabel = remember(prefs.lastBackupMs) {
        if (prefs.lastBackupMs == 0L) null
        else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(prefs.lastBackupMs))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        MoallemTopBar(
            title = tr("النسخ الاحتياطي في مجلد الهاتف", "Phone Folder Backup & Restore"),
            subtitle = tr("قاعدة بيانات محلية 100% — حفظ واسترداد بدون سحابة", "100% Local Room DB — Save & Restore in Phone Folder"),
            onBack = onBack,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Local-Only Privacy Banner
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = ext.successContainer.copy(alpha = 0.55f)),
                    border = BorderStroke(1.dp, ext.success.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = ext.success,
                            modifier = Modifier.size(28.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("قاعدة بيانات محلية 100% على جهازك", "100% Local On-Device Database"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = ext.success,
                            )
                            Text(
                                text = tr(
                                    "لا يتم رفع بيانات طلابك أو صفوفك لأي خادم سحابي. اختر مجلداً على هاتفك لحفظ النسخ الاحتياطية واستردادها في أي وقت.",
                                    "Student and class records stay strictly on your device. Choose any phone folder to save and restore backups anytime.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // 2. Folder Selection & Instant Save
            item {
                SectionHeader(title = tr("مجلد النسخ الاحتياطي على الهاتف", "Phone Backup Folder"))
                Spacer(Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.gold.copy(alpha = 0.55f)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.FolderSpecial, contentDescription = null, tint = ext.gold, modifier = Modifier.size(28.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (prefs.backupFolderUri.isNotBlank())
                                        prefs.backupFolderName.ifBlank { tr("مجلد محدد على الهاتف", "Selected Phone Folder") }
                                    else
                                        tr("لم يتم اختيار مجلد بعد", "No folder selected yet"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (lastBackupLabel != null)
                                        tr("آخر نسخة محفوظة: $lastBackupLabel", "Last backup: $lastBackupLabel")
                                    else
                                        tr("اختر مجلداً في ذاكرة الهاتف (مثل Documents/Moallem)", "Pick a folder on your phone (e.g. Documents/Moallem)"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            FilledTonalButton(
                                onClick = { folderPickerLauncher.launch(null) },
                                modifier = Modifier.testTag("pick_backup_folder_button"),
                            ) {
                                Text(if (prefs.backupFolderUri.isBlank()) tr("اختيار مجلد", "Pick Folder") else tr("تغيير", "Change"))
                            }
                        }

                        HorizontalDivider()

                        // Mode selector: Quick Save vs Encrypted Save
                        Text(
                            text = tr("نمط حفظ النسخة الاحتياطية", "Backup Mode"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = !useEncryption,
                                onClick = { useEncryption = false },
                                shape = SegmentedButtonDefaults.itemShape(0, 2),
                                modifier = Modifier.testTag("backup_mode_quick"),
                            ) { Text(tr("حفظ سريع (.json)", "Quick Save")) }
                            SegmentedButton(
                                selected = useEncryption,
                                onClick = { useEncryption = true },
                                shape = SegmentedButtonDefaults.itemShape(1, 2),
                                modifier = Modifier.testTag("backup_mode_encrypted"),
                            ) { Text(tr("مشفّر AES-256 (.mpro)", "Encrypted")) }
                        }

                        if (useEncryption) {
                            OutlinedTextField(
                                value = savePassphrase,
                                onValueChange = { savePassphrase = it },
                                label = { Text(tr("كلمة مرور التشفير (4 أحرف على الأقل)", "Encryption Passphrase (min 4 chars)")) },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("backup_passphrase_input"),
                            )
                        }

                        if (backupBusy) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        Button(
                            onClick = { viewModel.saveBackupToSelectedFolder(useEncryption, savePassphrase) },
                            enabled = !backupBusy && prefs.backupFolderUri.isNotBlank() && (!useEncryption || savePassphrase.length >= 4),
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_backup_to_folder_button"),
                        ) {
                            Icon(Icons.Filled.SaveAlt, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(tr("حفظ نسخة احتياطية الآن في المجلد", "Save Backup to Folder Now"))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(tr("تذكير أسبوعي بالنسخ الاحتياطي", "Weekly Backup Reminder"), style = MaterialTheme.typography.bodySmall)
                            Switch(
                                checked = prefs.autoBackupWeekly,
                                onCheckedChange = { viewModel.setAutoBackupWeekly(it) },
                            )
                        }
                    }
                }
            }

            // 3. Saved Backups List Inside Selected Phone Folder
            item {
                SectionHeader(
                    title = tr("النسخ المحفوظة داخل المجلد (${folderBackups.size})", "Backups in Folder (${folderBackups.size})"),
                    actionLabel = if (prefs.backupFolderUri.isNotBlank()) tr("تحديث", "Refresh") else null,
                    onAction = { viewModel.refreshFolderBackups() },
                )
            }

            if (prefs.backupFolderUri.isBlank()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.6f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = tr("اختر مجلداً على هاتفك لعرض النسخ المحفوظة واستردادها بضغطة واحدة.", "Pick a phone folder to list and restore your backups in one tap."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else if (folderBackups.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.6f)),
                    ) {
                        Text(
                            text = tr("لا توجد ملفات نسخ احتياطي داخل هذا المجلد بعد. اضغط «حفظ نسخة احتياطية الآن» أعلاه.", "No backups in this folder yet. Tap 'Save Backup to Folder Now' above."),
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(folderBackups, key = { it.uriString }) { entry ->
                    val dateStr = remember(entry.lastModifiedMs) {
                        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(entry.lastModifiedMs))
                    }
                    val sizeKb = (entry.sizeBytes / 1024.0).coerceAtLeast(1.0)
                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("folder_backup_item_${entry.name}"),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.7f)),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = if (entry.isEncrypted) Icons.Filled.Lock else Icons.Outlined.Description,
                                contentDescription = null,
                                tint = if (entry.isEncrypted) ext.gold else ext.academicBlue,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "$dateStr • %.0f KB".format(sizeKb),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    StatusBadge(
                                        text = if (entry.isEncrypted) tr("مشفّر", "Encrypted") else tr("سريع", "Quick"),
                                        containerColor = if (entry.isEncrypted) ext.goldContainer else ext.academicBlueContainer,
                                        contentColor = if (entry.isEncrypted) ext.onGoldContainer else ext.academicBlue,
                                    )
                                }
                            }
                            FilledTonalButton(
                                onClick = {
                                    restorePassphrase = ""
                                    pendingRestoreEntry = entry
                                },
                                modifier = Modifier.testTag("restore_folder_item_${entry.name}"),
                            ) {
                                Text(tr("استرداد", "Restore"))
                            }
                            IconButton(onClick = { deleteEntryTarget = entry }) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = tr("حذف النسخة", "Delete backup"),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }

            // 4. Restore From Any External File
            item {
                OutlinedButton(
                    onClick = { externalFileRestoreLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("restore_external_file_button"),
                ) {
                    Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("استرداد نسخة من ملف آخر على الهاتف", "Restore From Any File on Phone"))
                }
            }

            // 5. Audit Log
            item {
                SectionHeader(title = tr("سجل العمليات المحلي (${auditEvents.size})", "Local Audit Log (${auditEvents.size})"))
            }

            if (auditEvents.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    ) {
                        Text(
                            text = tr("لا توجد أحداث مسجلة بعد.", "No audit events yet."),
                            modifier = Modifier.padding(14.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(auditEvents.take(10), key = { it.id }) { ev ->
                    val ts = remember(ev.createdAt) {
                        SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date(ev.createdAt))
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.5f)),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ev.summary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                Text(ev.actionType, style = MaterialTheme.typography.labelSmall, color = ext.academicBlue)
                            }
                            Text(ts, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // 6. Danger Zone: Wipe Local Data
            item {
                Spacer(Modifier.height(4.dp))
                SectionHeader(title = tr("إدارة البيانات المحلية", "Local Data Reset"))
                Spacer(Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = tr("مسح جميع البيانات المحلية والبدء من جديد", "Wipe All Local Data & Reset"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Button(
                            onClick = { showWipeDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth().testTag("wipe_all_data_button"),
                        ) {
                            Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(tr("مسح جميع البيانات المحلية", "Wipe All Local Data"))
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    // Restore Confirmation Dialog (Folder Entry)
    pendingRestoreEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingRestoreEntry = null },
            title = { Text(tr("استرداد النسخة الاحتياطية", "Restore Backup")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = tr(
                            "سيتم استبدال البيانات الحالية بمحتوى النسخة «${entry.name}». هل تريد المتابعة؟",
                            "Current local data will be replaced by '${entry.name}'. Continue?",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (entry.isEncrypted) {
                        OutlinedTextField(
                            value = restorePassphrase,
                            onValueChange = { restorePassphrase = it },
                            label = { Text(tr("أدخل كلمة مرور فك التشفير", "Enter Decryption Passphrase")) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("restore_dialog_passphrase"),
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.restoreBackupFromUri(
                            uri = Uri.parse(entry.uriString),
                            passphrase = if (entry.isEncrypted) restorePassphrase else null,
                        )
                        pendingRestoreEntry = null
                    },
                    enabled = !entry.isEncrypted || restorePassphrase.length >= 4,
                    modifier = Modifier.testTag("confirm_restore_button"),
                ) {
                    Text(tr("استرداد الآن", "Restore Now"))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreEntry = null }) {
                    Text(tr("إلغاء", "Cancel"))
                }
            },
        )
    }

    // Restore Confirmation Dialog (External File)
    pendingExternalRestoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingExternalRestoreUri = null },
            title = { Text(tr("استرداد من ملف خارجي", "Restore External File")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (pendingExternalEncrypted)
                            tr("هذا الملف مشفّر (AES-256). أدخل كلمة المرور لاستعادة بياناتك:", "This file is encrypted (AES-256). Enter passphrase to restore:")
                        else
                            tr("سيتم استبدال البيانات المحلية الحالية بمحتوى الملف المحدد. هل تريد المتابعة؟", "Current local data will be replaced by this backup file. Continue?"),
                    )
                    if (pendingExternalEncrypted) {
                        OutlinedTextField(
                            value = restorePassphrase,
                            onValueChange = { restorePassphrase = it },
                            label = { Text(tr("كلمة المرور", "Passphrase")) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.restoreBackupFromUri(uri, if (pendingExternalEncrypted) restorePassphrase else null)
                        pendingExternalRestoreUri = null
                    },
                    enabled = !pendingExternalEncrypted || restorePassphrase.length >= 4,
                ) {
                    Text(tr("استرداد", "Restore"))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingExternalRestoreUri = null }) {
                    Text(tr("إلغاء", "Cancel"))
                }
            },
        )
    }

    deleteEntryTarget?.let { entry ->
        ConfirmDangerDialog(
            title = tr("حذف ملف النسخة", "Delete Backup File"),
            message = tr("هل تريد حذف الملف «${entry.name}» من مجلد الهاتف؟", "Delete '${entry.name}' from your phone folder?"),
            confirmLabel = tr("حذف", "Delete"),
            onConfirm = {
                viewModel.deleteBackupFromFolder(entry)
                deleteEntryTarget = null
            },
            onDismiss = { deleteEntryTarget = null },
        )
    }

    if (showWipeDialog) {
        ConfirmDangerDialog(
            title = tr("تأكيد مسح جميع البيانات", "Confirm Local Data Wipe"),
            message = tr(
                "سيتم حذف جميع الصفوف والطلاب والعلامات والامتحانات والمستندات من الجهاز نهائياً. تأكد من حفظ نسخة احتياطية في مجلد الهاتف أولاً.",
                "All classes, students, grades, exams, and documents will be deleted locally. Save a folder backup first.",
            ),
            confirmLabel = tr("مسح نهائي", "Wipe Permanently"),
            onConfirm = {
                viewModel.wipeAllLocalData()
                showWipeDialog = false
            },
            onDismiss = { showWipeDialog = false },
        )
    }
}
