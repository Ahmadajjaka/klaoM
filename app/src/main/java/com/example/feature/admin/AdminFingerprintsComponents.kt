package com.example.feature.admin

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.AppFingerprintInspector
import com.example.core.AppFingerprintReport
import com.example.designsystem.StatusBadge
import com.example.designsystem.tr
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.LocalMoallemColors

@Composable
fun AdminFingerprintsSection(
    showAutoPromptToggle: Boolean = false,
    autoShowOnAdminLogin: Boolean = true,
    onToggleAutoShowOnAdminLogin: ((Boolean) -> Unit)? = null,
    onFeedbackMessage: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val ext = LocalMoallemColors.current

    var refreshTick by remember { mutableIntStateOf(0) }
    val report: AppFingerprintReport = remember(context, refreshTick) {
        AppFingerprintInspector.inspect(context)
    }

    val copiedPrefix = tr("تم النسخ: ", "Copied: ")
    val copiedAllMsg = tr("تم نسخ جميع البصمات والمعلومات لإضافتها في Firebase", "Copied all Firebase fingerprints")

    fun copyValue(label: String, value: String) {
        if (value.isBlank()) return
        clipboard.setText(AnnotatedString(value))
        onFeedbackMessage?.invoke("$copiedPrefix$label")
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = DeepNavy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = tr("بصمات التطبيق لـ Firebase Console", "App Fingerprints for Firebase Console"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFF3D574),
                    )
                    StatusBadge(
                        text = report.buildType,
                        containerColor = ChampagneGold.copy(alpha = 0.22f),
                        contentColor = Color(0xFFF3D574),
                    )
                }
                Text(
                    text = tr(
                        "انسخ SHA-1 و SHA-256 وأضفها في Firebase Console -> إعدادات المشروع -> تطبيق Android.",
                        "Copy SHA-1 and SHA-256 into Firebase Console -> Project Settings -> Android App.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.86f),
                )
            }
        }

        FingerprintCopyCard(
            label = "SHA-1 (الأهم لتسجيل الدخول و Firebase)",
            value = report.sha1,
            highlight = true,
            copyTag = "copy_sha1_button",
            onCopy = { copyValue("SHA-1", report.sha1) },
        )

        FingerprintCopyCard(
            label = "SHA-256 (لـ App Links و Play Integrity و Firebase)",
            value = report.sha256,
            highlight = true,
            copyTag = "copy_sha256_button",
            onCopy = { copyValue("SHA-256", report.sha256) },
        )

        FingerprintCopyCard(
            label = "Package Name (applicationId)",
            value = report.packageName,
            copyTag = "copy_package_name_button",
            onCopy = { copyValue("Package Name", report.packageName) },
        )

        if (report.isDebug) {
            val tokenText = report.appCheckDebugToken.ifBlank {
                tr(
                    "غير ظاهر بعد — اضغط «تحديث الفحص» بعد ثانيتين من تشغيل التطبيق",
                    "Not generated yet — tap Refresh after a couple seconds",
                )
            }
            FingerprintCopyCard(
                label = "Firebase App Check Debug Token",
                value = tokenText,
                copyEnabled = report.appCheckDebugToken.isNotBlank(),
                copyTag = "copy_appcheck_debug_token_button",
                onCopy = { copyValue("App Check Debug Token", report.appCheckDebugToken) },
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
            border = BorderStroke(1.dp, ext.cardBorder.copy(alpha = 0.65f)),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Firebase Project: ${report.firebaseProjectId}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Firebase App ID: ${report.firebaseAppId}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Firestore DB: ${report.firestoreDatabaseId}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${tr("الجهاز", "Device")}: ${report.deviceSummary}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (showAutoPromptToggle && onToggleAutoShowOnAdminLogin != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tr("إظهار البصمات تلقائياً عند تسجيل دخول الأدمن", "Auto-show fingerprints on Admin login"),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = autoShowOnAdminLogin,
                    onCheckedChange = onToggleAutoShowOnAdminLogin,
                    modifier = Modifier.testTag("toggle_auto_show_fingerprints"),
                )
            }
        }

        val shareTitle = tr("مشاركة البصمات", "Share Fingerprints")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    clipboard.setText(AnnotatedString(report.formatForClipboard()))
                    onFeedbackMessage?.invoke(copiedAllMsg)
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("copy_all_fingerprints_button"),
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(tr("نسخ الكل", "Copy All"), maxLines = 1)
            }

            FilledTonalButton(
                onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "MOALLEM PRO Firebase Fingerprints")
                        putExtra(Intent.EXTRA_TEXT, report.formatForClipboard())
                    }
                    runCatching {
                        context.startActivity(
                            Intent.createChooser(shareIntent, shareTitle)
                        )
                    }
                },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("share_fingerprints_button"),
            ) {
                Icon(Icons.Filled.Share, contentDescription = tr("مشاركة", "Share"), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(tr("مشاركة", "Share"), maxLines = 1)
            }

            OutlinedButton(
                onClick = { refreshTick++ },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("refresh_fingerprints_button"),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = tr("تحديث", "Refresh"), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun FingerprintCopyCard(
    label: String,
    value: String,
    highlight: Boolean = false,
    copyEnabled: Boolean = true,
    copyTag: String,
    onCopy: () -> Unit,
) {
    val ext = LocalMoallemColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (highlight) ChampagneGold.copy(alpha = 0.7f) else ext.cardBorder.copy(alpha = 0.65f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                SelectionContainer {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            if (copyEnabled) {
                IconButton(
                    onClick = onCopy,
                    modifier = Modifier.size(48.dp).testTag(copyTag),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = tr("نسخ $label", "Copy $label"),
                        tint = ChampagneGold,
                    )
                }
            }
        }
    }
}

@Composable
fun AdminFingerprintsAutoDialog(
    autoShowOnAdminLogin: Boolean,
    onToggleAutoShowOnAdminLogin: (Boolean) -> Unit,
    onOpenAdminPanel: () -> Unit,
    onFeedbackMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Fingerprint,
                    contentDescription = null,
                    tint = ChampagneGold,
                    modifier = Modifier.size(28.dp),
                )
                Column {
                    Text(
                        text = tr("بصمات التطبيق والجهاز (أدمن)", "Admin App & Device Fingerprints"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = tr("جاهزة للنسخ والإضافة في Firebase", "Ready to copy into Firebase Console"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                AdminFingerprintsSection(
                    showAutoPromptToggle = true,
                    autoShowOnAdminLogin = autoShowOnAdminLogin,
                    onToggleAutoShowOnAdminLogin = onToggleAutoShowOnAdminLogin,
                    onFeedbackMessage = onFeedbackMessage,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onOpenAdminPanel()
                },
                modifier = Modifier.testTag("admin_fingerprints_open_panel_button"),
            ) {
                Text(tr("فتح لوحة الأدمن", "Open Admin Panel"))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("admin_fingerprints_close_button"),
            ) {
                Text(tr("إغلاق", "Close"))
            }
        },
    )
}
