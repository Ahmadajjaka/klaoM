package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.Keep
import com.example.R
import com.example.core.MamoGatewayProtocol
import com.example.core.OperationType
import com.example.core.authStateFlow
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

const val ADMIN_EMAIL = "bebbsjs587@gmail.com"
const val DEFAULT_WHATSAPP_NUMBER = "0938076209"
const val DEFAULT_CLOUD_SERVER_URL = MamoGatewayProtocol.BASE_URL
private const val COLLECTION_APP_CONFIG = "app_config"
private const val DOC_AI_SETTINGS = "ai_settings"
private const val COLLECTION_USERS = "users"

object WhatsAppSupportHelper {

    fun normalizePhoneForWhatsApp(rawContact: String): String {
        val trimmed = rawContact.trim()
        val candidate = if (trimmed.isBlank() || trimmed.contains("@")) DEFAULT_WHATSAPP_NUMBER else trimmed
        val digitsOnly = candidate.filter { it.isDigit() }
        if (digitsOnly.isBlank()) return "963938076209"
        return when {
            digitsOnly.startsWith("00") -> digitsOnly.drop(2)
            digitsOnly.startsWith("0") && digitsOnly.length == 10 -> "963" + digitsOnly.drop(1)
            else -> digitsOnly
        }
    }

    fun buildWhatsAppUrl(rawContact: String, message: String = ""): String {
        val phone = normalizePhoneForWhatsApp(rawContact)
        val encodedMsg = if (message.isBlank()) "" else "?text=${Uri.encode(message)}"
        return "https://wa.me/$phone$encodedMsg"
    }

    fun formatDisplayPhone(rawContact: String): String {
        val trimmed = rawContact.trim()
        return if (trimmed.isBlank() || trimmed.equals(ADMIN_EMAIL, ignoreCase = true)) {
            DEFAULT_WHATSAPP_NUMBER
        } else {
            trimmed
        }
    }

    fun openWhatsAppChat(
        context: Context,
        rawContact: String,
        message: String = "مرحباً، أود التواصل بخصوص تفعيل باقة مُعلِّم PRO.",
    ): Boolean {
        return runCatching {
            val url = buildWhatsAppUrl(rawContact, message)
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}

enum class AiFeatureKind(
    val key: String,
    val titleAr: String,
    val titleEn: String,
) {
    CHAT("chat", "المساعد والدردشة الذكية", "AI Assistant Chat"),
    EXAM_GEN("exam_gen", "توليد الامتحانات بالذكاء", "AI Exam Generator"),
    BOOK_EXTRACTOR("book_extractor", "فحص الكتب وملفات PDF", "Book / PDF Question Extractor"),
    OCR_GRADING("ocr_grading", "التصحيح الذكي وماسح OCR", "AI Paper Grading & OCR"),
    TEMPLATE_CLONE("template_clone", "تعلّم واستنساخ القوالب", "AI Template Cloner"),
}

@Keep
@IgnoreExtraProperties
data class AiSettingsConfig(
    val chatEnabled: Boolean = true,
    val examGenEnabled: Boolean = true,
    val bookExtractorEnabled: Boolean = true,
    val ocrGradingEnabled: Boolean = true,
    val templateCloneEnabled: Boolean = true,
    val chatRequiresPro: Boolean = false,
    val examGenRequiresPro: Boolean = true,
    val bookExtractorRequiresPro: Boolean = true,
    val ocrGradingRequiresPro: Boolean = true,
    val templateCloneRequiresPro: Boolean = true,
    val subscriptionPrice: Double = 9.99,
    val currencyCode: String = "USD",
    val billingPeriodLabel: String = "شهري",
    val paymentInstructions: String = "أرسل طلب الترقية أو تواصل مباشرة عبر واتساب $DEFAULT_WHATSAPP_NUMBER وسيفعّل الأدمن باقة PRO لحسابك فوراً.",
    val supportContact: String = DEFAULT_WHATSAPP_NUMBER,
    val aiServerUrl: String = DEFAULT_CLOUD_SERVER_URL,
    val chatModelId: String = "",
    val ocrModelId: String = "",
    val freeUsageLimit: Long = 10L,
    val proUsageLimit: Long = 500L,
    val updatedByEmail: String = ADMIN_EMAIL,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun effectiveWhatsAppContact(): String =
        WhatsAppSupportHelper.formatDisplayPhone(supportContact)

    fun effectiveAiServerUrl(): String =
        MamoGatewayProtocol.normalizeBaseUrl(aiServerUrl)

    fun effectiveChatModelId(): String =
        chatModelId.trim().ifBlank { MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID }

    fun effectiveOcrModelId(): String =
        ocrModelId.trim().ifBlank { MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID }

    fun isFeatureEnabled(feature: AiFeatureKind): Boolean = when (feature) {
        AiFeatureKind.CHAT -> chatEnabled
        AiFeatureKind.EXAM_GEN -> examGenEnabled
        AiFeatureKind.BOOK_EXTRACTOR -> bookExtractorEnabled
        AiFeatureKind.OCR_GRADING -> ocrGradingEnabled
        AiFeatureKind.TEMPLATE_CLONE -> templateCloneEnabled
    }

    fun doesFeatureRequirePro(feature: AiFeatureKind): Boolean = when (feature) {
        AiFeatureKind.CHAT -> chatRequiresPro
        AiFeatureKind.EXAM_GEN -> examGenRequiresPro
        AiFeatureKind.BOOK_EXTRACTOR -> bookExtractorRequiresPro
        AiFeatureKind.OCR_GRADING -> ocrGradingRequiresPro
        AiFeatureKind.TEMPLATE_CLONE -> templateCloneRequiresPro
    }
}

@Keep
@IgnoreExtraProperties
data class UserEntitlementDoc(
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val tier: String = "FREE", // FREE, PRO
    val usageCount: Long = 0L,
    val bonusCredits: Long = 0L,
    val aiBlocked: Boolean = false,
    val accountBanned: Boolean = false,
    val upgradeStatus: String = "NONE", // NONE, PENDING, APPROVED, REJECTED
    val upgradeNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun isPro(): Boolean = tier.equals("PRO", ignoreCase = true)

    fun effectiveLimit(config: AiSettingsConfig): Long {
        val base = if (isPro()) config.proUsageLimit else config.freeUsageLimit
        return (base + bonusCredits).coerceAtLeast(0L)
    }

    fun remainingUses(config: AiSettingsConfig): Long =
        (effectiveLimit(config) - usageCount).coerceAtLeast(0L)
}

sealed interface AiAccessDecision {
    data class Allowed(
        val remainingUses: Long,
        val isUnlimitedAdmin: Boolean = false,
    ) : AiAccessDecision

    data class FeatureDisabledByAdmin(val feature: AiFeatureKind) : AiAccessDecision
    data object BlockedByAdmin : AiAccessDecision
    data object AccountBannedByAdmin : AiAccessDecision
    data class RequiresProUpgrade(val feature: AiFeatureKind) : AiAccessDecision
    data class QuotaExhausted(val used: Long, val limit: Long) : AiAccessDecision
}

@OptIn(ExperimentalCoroutinesApi::class)
class AdminConfigAndEntitlementRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val _adminSyncError = MutableStateFlow<String?>(null)
    val adminSyncError: StateFlow<String?> = _adminSyncError.asStateFlow()

    private val _refreshPulse = MutableStateFlow(0L)

    fun requestRefresh() {
        _adminSyncError.value = null
        _refreshPulse.value = System.currentTimeMillis()
    }

    fun clearSyncError() {
        _adminSyncError.value = null
    }

    fun isUserAdmin(user: FirebaseUser? = auth.currentUser): Boolean {
        if (user == null) return false
        return user.email?.equals(ADMIN_EMAIL, ignoreCase = true) == true && user.isEmailVerified
    }

    fun evaluateAccess(
        feature: AiFeatureKind,
        config: AiSettingsConfig,
        entitlement: UserEntitlementDoc?,
        isAdmin: Boolean,
    ): AiAccessDecision {
        if (!config.isFeatureEnabled(feature) && !isAdmin) {
            return AiAccessDecision.FeatureDisabledByAdmin(feature)
        }
        if (isAdmin) {
            return AiAccessDecision.Allowed(remainingUses = 999_999L, isUnlimitedAdmin = true)
        }
        val doc = entitlement ?: UserEntitlementDoc(userId = auth.currentUser?.uid.orEmpty())
        if (doc.accountBanned) {
            return AiAccessDecision.AccountBannedByAdmin
        }
        if (doc.aiBlocked) {
            return AiAccessDecision.BlockedByAdmin
        }
        if (config.doesFeatureRequirePro(feature) && !doc.isPro()) {
            return AiAccessDecision.RequiresProUpgrade(feature)
        }
        val limit = doc.effectiveLimit(config)
        val remaining = (limit - doc.usageCount).coerceAtLeast(0L)
        if (remaining <= 0L) {
            return AiAccessDecision.QuotaExhausted(used = doc.usageCount, limit = limit)
        }
        return AiAccessDecision.Allowed(remainingUses = remaining, isUnlimitedAdmin = false)
    }

    fun observeAiSettings(): Flow<AiSettingsConfig> {
        return combine(auth.authStateFlow(), _refreshPulse) { user, _ -> user }
            .flatMapLatest { user ->
                if (user == null) return@flatMapLatest flowOf(AiSettingsConfig())
                val docRef = db.collection(COLLECTION_APP_CONFIG).document(DOC_AI_SETTINGS)
                docRef.snapshots()
                    .map { snapshot ->
                        if (snapshot.exists()) {
                            val parsed = snapshot.toObject(
                                AiSettingsConfig::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                            ) ?: AiSettingsConfig()
                            val cleanContact = WhatsAppSupportHelper.formatDisplayPhone(parsed.supportContact)
                            val cleanServerUrl = MamoGatewayProtocol.normalizeBaseUrl(parsed.aiServerUrl)
                            parsed.copy(
                                supportContact = cleanContact,
                                aiServerUrl = cleanServerUrl,
                                chatModelId = parsed.chatModelId.trim().take(160),
                                ocrModelId = parsed.ocrModelId.trim().take(160),
                            )
                        } else {
                            AiSettingsConfig()
                        }
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        if (auth.currentUser != null) {
                            handleFirestoreError(firestoreError ?: error, OperationType.GET, docRef.path)
                            _adminSyncError.value = "تعذر مزامنة إعدادات الذكاء السحابية: ${firestoreError?.localizedMessage ?: error.localizedMessage ?: "خطأ اتصال"}"
                        }
                        emit(AiSettingsConfig())
                    }
            }
    }

    fun observeUserEntitlement(userId: String): Flow<UserEntitlementDoc?> {
        if (userId.isBlank()) return flowOf(null)
        return combine(auth.authStateFlow(), _refreshPulse) { user, _ -> user }
            .flatMapLatest { user ->
                if (user == null || user.uid != userId) return@flatMapLatest flowOf(null)
                val docRef = db.collection(COLLECTION_USERS).document(userId)
                docRef.snapshots()
                    .map { snapshot ->
                        if (snapshot.exists()) {
                            snapshot.toObject(
                                UserEntitlementDoc::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                            )
                        } else {
                            null
                        }
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        if (auth.currentUser?.uid == userId) {
                            handleFirestoreError(firestoreError ?: error, OperationType.GET, docRef.path)
                        }
                        emit(null)
                    }
            }
    }

    fun observeAllUsersForAdmin(): Flow<List<UserEntitlementDoc>> {
        return combine(auth.authStateFlow(), _refreshPulse) { user, _ -> user }
            .flatMapLatest { user ->
                if (!isUserAdmin(user)) {
                    return@flatMapLatest flowOf(emptyList())
                }
                val adminUid = user!!.uid
                val path = COLLECTION_USERS
                db.collection(COLLECTION_USERS)
                    .snapshots()
                    .map { snap ->
                        _adminSyncError.value = null
                        snap.toObjects(
                            UserEntitlementDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        ).sortedWith(
                            compareByDescending<UserEntitlementDoc> { it.upgradeStatus == "PENDING" }
                                .thenByDescending { it.accountBanned }
                                .thenByDescending { it.aiBlocked }
                                .thenByDescending { it.isPro() }
                                .thenBy { it.email }
                        )
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        if (auth.currentUser?.uid == adminUid) {
                            handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                            _adminSyncError.value = "تعذر تحميل قائمة المستخدمين من Firestore: ${firestoreError?.localizedMessage ?: error.localizedMessage ?: "تحقق من الصلاحيات والشبكة"}"
                        }
                        emit(emptyList())
                    }
            }
    }

    suspend fun ensureSignedInDocuments(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val userDocPath = "$COLLECTION_USERS/$uid"
        return try {
            val docRef = db.collection(COLLECTION_USERS).document(uid)
            val snap = docRef.get().await()
            val safeEmail = (user.email ?: "").take(160)
            val safeName = (user.displayName ?: safeEmail.substringBefore('@')).ifBlank { "معلم" }.take(120)

            if (!snap.exists()) {
                val createPayload = mapOf(
                    "userId" to uid,
                    "email" to safeEmail,
                    "displayName" to safeName,
                    "tier" to "FREE",
                    "usageCount" to 0L,
                    "bonusCredits" to 0L,
                    "aiBlocked" to false,
                    "accountBanned" to false,
                    "upgradeStatus" to "NONE",
                    "upgradeNote" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(createPayload).await()

                if (isUserAdmin(user)) {
                    docRef.update(
                        mapOf(
                            "tier" to "PRO",
                            "upgradeStatus" to "APPROVED",
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            } else {
                val existingEmail = snap.getString("email").orEmpty()
                val existingName = snap.getString("displayName").orEmpty()
                val updates = mutableMapOf<String, Any>()
                if (existingEmail != safeEmail) updates["email"] = safeEmail
                if (existingName != safeName) updates["displayName"] = safeName
                if (isUserAdmin(user)) {
                    if (snap.getString("tier") != "PRO") updates["tier"] = "PRO"
                    if (snap.getString("upgradeStatus") != "APPROVED") updates["upgradeStatus"] = "APPROVED"
                    if (snap.getBoolean("aiBlocked") == true) updates["aiBlocked"] = false
                    if (snap.getBoolean("accountBanned") == true) updates["accountBanned"] = false
                }
                if (updates.isNotEmpty()) {
                    updates["updatedAt"] = FieldValue.serverTimestamp()
                    docRef.update(updates).await()
                }
            }

            if (isUserAdmin(user)) {
                val configRef = db.collection(COLLECTION_APP_CONFIG).document(DOC_AI_SETTINGS)
                val configSnap = configRef.get().await()
                if (!configSnap.exists()) {
                    saveAiSettings(AiSettingsConfig(updatedByEmail = safeEmail))
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userDocPath)
            _adminSyncError.value = "تعذر تهيئة بيانات الحساب: ${e.localizedMessage ?: "خطأ"}"
            Result.failure(e)
        }
    }

    suspend fun saveAiSettings(config: AiSettingsConfig): Result<Unit> {
        val path = "$COLLECTION_APP_CONFIG/$DOC_AI_SETTINGS"
        return try {
            val user = auth.currentUser ?: error("User not authenticated")
            require(isUserAdmin(user)) { "الحساب غير موثّق كأدمن ($ADMIN_EMAIL)" }

            val normalizedServerUrl = MamoGatewayProtocol.normalizeBaseUrl(config.aiServerUrl).let { url ->
                if (url.startsWith("https://", ignoreCase = true)) url
                else "https://" + url.removePrefix("http://").removePrefix("https://")
            }.take(300)
            require(normalizedServerUrl.startsWith("https://") && normalizedServerUrl.length >= 8) {
                "يجب أن يبدأ رابط خادم الذكاء بـ https://"
            }

            val normalizedContact = config.supportContact.trim().ifBlank { DEFAULT_WHATSAPP_NUMBER }.take(120)
            val payload = mapOf(
                "chatEnabled" to config.chatEnabled,
                "examGenEnabled" to config.examGenEnabled,
                "bookExtractorEnabled" to config.bookExtractorEnabled,
                "ocrGradingEnabled" to config.ocrGradingEnabled,
                "templateCloneEnabled" to config.templateCloneEnabled,
                "chatRequiresPro" to config.chatRequiresPro,
                "examGenRequiresPro" to config.examGenRequiresPro,
                "bookExtractorRequiresPro" to config.bookExtractorRequiresPro,
                "ocrGradingRequiresPro" to config.ocrGradingRequiresPro,
                "templateCloneRequiresPro" to config.templateCloneRequiresPro,
                "subscriptionPrice" to config.subscriptionPrice.coerceIn(0.0, 100_000_000.0),
                "currencyCode" to config.currencyCode.trim().ifBlank { "USD" }.take(20),
                "billingPeriodLabel" to config.billingPeriodLabel.trim().ifBlank { "شهري" }.take(40),
                "paymentInstructions" to config.paymentInstructions.trim().take(1000),
                "supportContact" to normalizedContact,
                "aiServerUrl" to normalizedServerUrl,
                "chatModelId" to config.chatModelId.trim().take(160),
                "ocrModelId" to config.ocrModelId.trim().take(160),
                "freeUsageLimit" to config.freeUsageLimit.coerceIn(0L, 100_000L),
                "proUsageLimit" to config.proUsageLimit.coerceIn(0L, 1_000_000L),
                "updatedByEmail" to (user.email ?: ADMIN_EMAIL).take(160),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection(COLLECTION_APP_CONFIG).document(DOC_AI_SETTINGS).set(payload).await()
            _adminSyncError.value = null
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            _adminSyncError.value = "فشل حفظ الإعدادات: ${e.localizedMessage ?: "خطأ"}"
            Result.failure(e)
        }
    }

    suspend fun incrementUsage(userId: String, currentUsage: Long): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId"
        return try {
            val uid = auth.currentUser?.uid ?: error("Not signed in")
            check(uid == userId) { "UID mismatch" }
            db.collection(COLLECTION_USERS).document(userId).update(
                mapOf(
                    "usageCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitUpgradeRequest(userId: String, note: String): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId"
        return try {
            val uid = auth.currentUser?.uid ?: error("Not signed in")
            check(uid == userId) { "UID mismatch" }
            db.collection(COLLECTION_USERS).document(userId).update(
                mapOf(
                    "upgradeStatus" to "PENDING",
                    "upgradeNote" to note.trim().take(500),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateUserEntitlement(
        targetUserId: String,
        tier: String,
        usageCount: Long,
        bonusCredits: Long,
        aiBlocked: Boolean,
        accountBanned: Boolean,
        upgradeStatus: String,
        upgradeNote: String,
    ): Result<Unit> {
        val path = "$COLLECTION_USERS/$targetUserId"
        return try {
            val user = auth.currentUser ?: error("Not signed in")
            require(isUserAdmin(user)) { "الحساب غير موثّق كأدمن ($ADMIN_EMAIL)" }
            require(targetUserId.isNotBlank()) { "Target userId cannot be blank" }
            val safeTier = if (tier.uppercase() == "PRO") "PRO" else "FREE"
            val safeStatus = if (upgradeStatus in setOf("NONE", "PENDING", "APPROVED", "REJECTED")) {
                upgradeStatus
            } else {
                "NONE"
            }

            db.collection(COLLECTION_USERS).document(targetUserId).update(
                mapOf(
                    "tier" to safeTier,
                    "usageCount" to usageCount.coerceIn(0L, 10_000_000L),
                    "bonusCredits" to bonusCredits.coerceIn(0L, 10_000_000L),
                    "aiBlocked" to aiBlocked,
                    "accountBanned" to accountBanned,
                    "upgradeStatus" to safeStatus,
                    "upgradeNote" to upgradeNote.trim().take(500),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            _adminSyncError.value = null
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            _adminSyncError.value = "تعذر تحديث بيانات المستخدم: ${e.localizedMessage ?: "خطأ"}"
            Result.failure(e)
        }
    }
}
