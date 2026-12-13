package com.example.feature.subscription

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AiFeatureKind
import com.example.data.AiSettingsConfig
import com.example.data.UserEntitlementDoc
import com.example.data.WhatsAppSupportHelper
import com.example.designsystem.StatusBadge
import com.example.designsystem.tr
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.LocalMoallemColors

@Composable
fun ProUpgradeDialog(
    reasonMessage: String,
    aiConfig: AiSettingsConfig,
    entitlement: UserEntitlementDoc?,
    isAdmin: Boolean,
    onSubmitUpgradeRequest: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val ext = LocalMoallemColors.current
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val doc = entitlement ?: UserEntitlementDoc()
    val effectiveLimit = doc.effectiveLimit(aiConfig)
    val remaining = doc.remainingUses(aiConfig)
    val isPending = doc.upgradeStatus == "PENDING"
    var note by remember(doc.upgradeNote) { mutableStateOf(doc.upgradeNote) }
    val contactNumber = aiConfig.effectiveWhatsAppContact()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.WorkspacePremium,
                    contentDescription = null,
                    tint = ChampagneGold,
                    modifier = Modifier.size(28.dp),
                )
                Column {
                    Text(
                        text = tr("باقة مُعلِّم PRO", "MOALLEM PRO Plan"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (isAdmin) tr("حساب الأدمن الكامل", "Full Admin Account")
                        else if (doc.isPro()) tr("أنت مشترك في البرو", "PRO Active")
                        else tr("الحساب المجاني الحالي", "Current Free Plan"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (reasonMessage.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ext.goldContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = reasonMessage,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                // Price + Quota Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = DeepNavy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "${aiConfig.subscriptionPrice} ${aiConfig.currencyCode} / ${aiConfig.billingPeriodLabel}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF3D574),
                        )
                        Text(
                            text = tr(
                                "الاستخدام الحالي: ${doc.usageCount} من أصل $effectiveLimit (المتبقي $remaining) • حصة البرو: ${aiConfig.proUsageLimit}",
                                "Current usage: ${doc.usageCount} / $effectiveLimit (Remaining: $remaining) • Pro quota: ${aiConfig.proUsageLimit}",
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.88f),
                        )
                    }
                }

                // Dynamic Features List configured by Admin
                Text(
                    text = tr("حالة ميزات الذكاء الاصطناعي:", "AI Features Configuration:"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                AiFeatureKind.entries.forEach { feature ->
                    val enabled = aiConfig.isFeatureEnabled(feature)
                    val proOnly = aiConfig.doesFeatureRequirePro(feature)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (enabled) Icons.Filled.CheckCircle else Icons.Filled.Block,
                                contentDescription = null,
                                tint = if (enabled) ext.success else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = tr(feature.titleAr, feature.titleEn),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        StatusBadge(
                            text = when {
                                !enabled -> tr("متوقفة", "Disabled")
                                proOnly -> "PRO"
                                else -> tr("مجانية", "Free")
                            },
                            containerColor = when {
                                !enabled -> MaterialTheme.colorScheme.errorContainer
                                proOnly -> ext.goldContainer
                                else -> ext.successContainer
                            },
                            contentColor = when {
                                !enabled -> MaterialTheme.colorScheme.onErrorContainer
                                proOnly -> ext.onGoldContainer
                                else -> ext.success
                            },
                        )
                    }
                }

                if (aiConfig.paymentInstructions.isNotBlank()) {
                    HorizontalDivider()
                    Text(
                        text = aiConfig.paymentInstructions,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Prominent Direct WhatsApp Support & Activation Button
                Button(
                    onClick = {
                        val msg = "مرحباً، أرغب بتفعيل باقة مُعلِّم PRO للحساب: ${doc.email.ifBlank { doc.displayName }} (السعر: ${aiConfig.subscriptionPrice} ${aiConfig.currencyCode})"
                        val opened = WhatsAppSupportHelper.openWhatsAppChat(context, contactNumber, msg)
                        if (!opened) {
                            clipboard.setText(AnnotatedString(contactNumber))
                            Toast.makeText(
                                context,
                                "تم نسخ رقم الواتساب ($contactNumber) لعدم توفر تطبيق واتساب",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF1B8A4E),
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("upgrade_whatsapp_button"),
                ) {
                    Icon(Icons.Outlined.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = tr("تواصل وتفعيل عبر واتساب: $contactNumber", "WhatsApp Support: $contactNumber"),
                        maxLines = 1,
                    )
                }

                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(contactNumber))
                        Toast.makeText(context, "تم نسخ رقم التواصل: $contactNumber", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("نسخ رقم الواتساب ($contactNumber)", "Copy WhatsApp ($contactNumber)"), maxLines = 1)
                }

                if (!isAdmin && !doc.isPro()) {
                    HorizontalDivider()
                    if (isPending) {
                        StatusBadge(
                            text = tr("طلب الترقية قيد المراجعة من الأدمن", "Upgrade request pending Admin approval"),
                            containerColor = ext.goldContainer,
                            contentColor = ext.onGoldContainer,
                        )
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text(tr("ملاحظة أو رقم تواصل / إيصال (اختياري)", "Note or payment/contact info (optional)")) },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("upgrade_request_note_input"),
                    )
                    Button(
                        onClick = { onSubmitUpgradeRequest(note) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("submit_upgrade_request_button"),
                    ) {
                        Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (isPending) tr("تحديث طلب الترقية", "Update Upgrade Request")
                            else tr("إرسال طلب ترقية إلى PRO", "Request PRO Upgrade"),
                        )
                    }
                }

                Text(
                    text = tr(
                        "ملاحظة: صفوفك، طلابك، الحضور، العلامات، والنماذج المحلية متاحة دائماً مجاناً.",
                        "Note: Classes, students, attendance, grades, and local models always remain accessible.",
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.success,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("إغلاق", "Close"))
            }
        },
    )
}
