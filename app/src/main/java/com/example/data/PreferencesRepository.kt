package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.MamoGatewayProtocol
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.moallemDataStore: DataStore<Preferences> by preferencesDataStore(name = "moallem_prefs")

data class AppPreferences(
    val isArabic: Boolean = true,
    val themeMode: String = "LIGHT",
    val fontScale: Float = 1.0f,
    val onboardingCompleted: Boolean = false,
    val pinEnabled: Boolean = false,
    val pinHash: String = "",
    val backupFolderUri: String = "",
    val backupFolderName: String = "",
    val lastBackupMs: Long = 0L,
    val autoBackupWeekly: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val defaultPassPercentage: Double = 60.0,
    val defaultExamDurationMin: Int = 60,
    val allowCloudAiFallback: Boolean = true,
    val preferredAiMode: String = "LOCAL_FIRST", // LOCAL_FIRST, OFFLINE_ONLY
    val selectedGroqModelId: String = MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID,
    val selectedOcrModelId: String = MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID,
    val cachedGatewayModelsJson: String = "",
    val gatewayBaseUrl: String = MamoGatewayProtocol.BASE_URL,
    val customGroqApiKey: String = "",
    val defaultQuestionLanguage: String = "AR", // AR, EN, FR, BILINGUAL
    val defaultNumeralStyle: String = "WESTERN", // WESTERN (123), EASTERN_ARABIC (١٢٣)
    val showAdminFingerprintsOnLogin: Boolean = true,
    val savedImageBytesTotal: Long = 0L,
    val compressedImagesCount: Int = 0,
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val IS_ARABIC = booleanPreferencesKey("is_arabic")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val BACKUP_FOLDER_URI = stringPreferencesKey("backup_folder_uri")
        val BACKUP_FOLDER_NAME = stringPreferencesKey("backup_folder_name")
        val LAST_BACKUP_MS = longPreferencesKey("last_backup_ms")
        val AUTO_BACKUP_WEEKLY = booleanPreferencesKey("auto_backup_weekly")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val DEFAULT_PASS_PCT = doublePreferencesKey("default_pass_pct")
        val DEFAULT_EXAM_DURATION = intPreferencesKey("default_exam_duration")
        val ALLOW_CLOUD_AI_FALLBACK = booleanPreferencesKey("allow_cloud_ai_fallback")
        val PREFERRED_AI_MODE = stringPreferencesKey("preferred_ai_mode")
        val SELECTED_GROQ_MODEL_ID = stringPreferencesKey("selected_groq_model_id")
        val SELECTED_OCR_MODEL_ID = stringPreferencesKey("selected_ocr_model_id")
        val CACHED_GATEWAY_MODELS_JSON = stringPreferencesKey("cached_gateway_models_json")
        val GATEWAY_BASE_URL = stringPreferencesKey("gateway_base_url")
        val CUSTOM_GROQ_API_KEY = stringPreferencesKey("custom_groq_api_key")
        val MIGRATED_GPT_OSS_DEFAULT = booleanPreferencesKey("migrated_gpt_oss_default")
        val DEFAULT_QUESTION_LANGUAGE = stringPreferencesKey("default_question_language")
        val DEFAULT_NUMERAL_STYLE = stringPreferencesKey("default_numeral_style")
        val SHOW_ADMIN_FINGERPRINTS_ON_LOGIN = booleanPreferencesKey("show_admin_fingerprints_on_login")
        val SAVED_IMAGE_BYTES_TOTAL = longPreferencesKey("saved_image_bytes_total")
        val COMPRESSED_IMAGES_COUNT = intPreferencesKey("compressed_images_count")
    }

    val preferences: Flow<AppPreferences> = context.moallemDataStore.data.map { p ->
        val storedUrl = p[Keys.GATEWAY_BASE_URL] ?: MamoGatewayProtocol.BASE_URL
        val migratedUrl = MamoGatewayProtocol.normalizeBaseUrl(storedUrl)
        AppPreferences(
            isArabic = p[Keys.IS_ARABIC] ?: true,
            themeMode = p[Keys.THEME_MODE] ?: "LIGHT",
            fontScale = p[Keys.FONT_SCALE] ?: 1.0f,
            onboardingCompleted = p[Keys.ONBOARDING_COMPLETED] ?: false,
            pinEnabled = p[Keys.PIN_ENABLED] ?: false,
            pinHash = p[Keys.PIN_HASH] ?: "",
            backupFolderUri = p[Keys.BACKUP_FOLDER_URI] ?: "",
            backupFolderName = p[Keys.BACKUP_FOLDER_NAME] ?: "",
            lastBackupMs = p[Keys.LAST_BACKUP_MS] ?: 0L,
            autoBackupWeekly = p[Keys.AUTO_BACKUP_WEEKLY] ?: false,
            notificationsEnabled = p[Keys.NOTIFICATIONS_ENABLED] ?: true,
            defaultPassPercentage = p[Keys.DEFAULT_PASS_PCT] ?: 60.0,
            defaultExamDurationMin = p[Keys.DEFAULT_EXAM_DURATION] ?: 60,
            allowCloudAiFallback = p[Keys.ALLOW_CLOUD_AI_FALLBACK] ?: true,
            preferredAiMode = p[Keys.PREFERRED_AI_MODE] ?: "LOCAL_FIRST",
            selectedGroqModelId = p[Keys.SELECTED_GROQ_MODEL_ID] ?: MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID,
            selectedOcrModelId = p[Keys.SELECTED_OCR_MODEL_ID] ?: MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID,
            cachedGatewayModelsJson = p[Keys.CACHED_GATEWAY_MODELS_JSON] ?: "",
            gatewayBaseUrl = migratedUrl,
            customGroqApiKey = p[Keys.CUSTOM_GROQ_API_KEY] ?: "",
            defaultQuestionLanguage = p[Keys.DEFAULT_QUESTION_LANGUAGE] ?: "AR",
            defaultNumeralStyle = p[Keys.DEFAULT_NUMERAL_STYLE] ?: "WESTERN",
            showAdminFingerprintsOnLogin = p[Keys.SHOW_ADMIN_FINGERPRINTS_ON_LOGIN] ?: true,
            savedImageBytesTotal = p[Keys.SAVED_IMAGE_BYTES_TOTAL] ?: 0L,
            compressedImagesCount = p[Keys.COMPRESSED_IMAGES_COUNT] ?: 0,
        )
    }

    suspend fun setArabic(isArabic: Boolean) = context.moallemDataStore.edit { it[Keys.IS_ARABIC] = isArabic }
    suspend fun setThemeMode(mode: String) = context.moallemDataStore.edit { it[Keys.THEME_MODE] = mode }
    suspend fun setFontScale(scale: Float) = context.moallemDataStore.edit { it[Keys.FONT_SCALE] = scale }
    suspend fun setOnboardingCompleted(done: Boolean) = context.moallemDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = done }
    suspend fun setNotificationsEnabled(enabled: Boolean) = context.moallemDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    suspend fun setShowAdminFingerprintsOnLogin(enabled: Boolean) = context.moallemDataStore.edit {
        it[Keys.SHOW_ADMIN_FINGERPRINTS_ON_LOGIN] = enabled
    }
    suspend fun setDefaultPassPercentage(pct: Double) = context.moallemDataStore.edit { it[Keys.DEFAULT_PASS_PCT] = pct }
    suspend fun setDefaultExamDuration(min: Int) = context.moallemDataStore.edit { it[Keys.DEFAULT_EXAM_DURATION] = min }
    suspend fun setPreferredAiMode(mode: String) = context.moallemDataStore.edit { it[Keys.PREFERRED_AI_MODE] = mode }
    suspend fun setAllowCloudAiFallback(allowed: Boolean) = context.moallemDataStore.edit { it[Keys.ALLOW_CLOUD_AI_FALLBACK] = allowed }
    suspend fun setSelectedGroqModelId(modelId: String) = context.moallemDataStore.edit {
        it[Keys.SELECTED_GROQ_MODEL_ID] = modelId
    }
    suspend fun setSelectedOcrModelId(modelId: String) = context.moallemDataStore.edit {
        it[Keys.SELECTED_OCR_MODEL_ID] = modelId
    }
    suspend fun setCachedGatewayModelsJson(rawJson: String) = context.moallemDataStore.edit {
        it[Keys.CACHED_GATEWAY_MODELS_JSON] = rawJson
    }
    suspend fun setGatewayBaseUrl(url: String) = context.moallemDataStore.edit {
        it[Keys.GATEWAY_BASE_URL] = MamoGatewayProtocol.normalizeBaseUrl(url)
    }
    suspend fun setCustomGroqApiKey(apiKey: String) = context.moallemDataStore.edit {
        it[Keys.CUSTOM_GROQ_API_KEY] = apiKey.trim()
    }
    suspend fun recordImageCompressionSavings(savedBytes: Long) = context.moallemDataStore.edit {
        it[Keys.SAVED_IMAGE_BYTES_TOTAL] = (it[Keys.SAVED_IMAGE_BYTES_TOTAL] ?: 0L) + savedBytes.coerceAtLeast(0L)
        it[Keys.COMPRESSED_IMAGES_COUNT] = (it[Keys.COMPRESSED_IMAGES_COUNT] ?: 0) + 1
    }
    suspend fun ensureGptOssDefaultMigrated() {
        context.moallemDataStore.edit { prefs ->
            if (prefs[Keys.MIGRATED_GPT_OSS_DEFAULT] != true) {
                prefs[Keys.SELECTED_GROQ_MODEL_ID] = MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID
                prefs[Keys.GATEWAY_BASE_URL] = MamoGatewayProtocol.BASE_URL
                prefs[Keys.MIGRATED_GPT_OSS_DEFAULT] = true
            } else {
                val existingUrl = prefs[Keys.GATEWAY_BASE_URL].orEmpty()
                if (existingUrl.contains("ghifaramamo.workers.dev", ignoreCase = true)) {
                    prefs[Keys.GATEWAY_BASE_URL] = MamoGatewayProtocol.BASE_URL
                }
            }
        }
    }
    suspend fun setDefaultQuestionLanguage(languageCode: String) = context.moallemDataStore.edit {
        it[Keys.DEFAULT_QUESTION_LANGUAGE] = languageCode
    }
    suspend fun setDefaultNumeralStyle(styleCode: String) = context.moallemDataStore.edit {
        it[Keys.DEFAULT_NUMERAL_STYLE] = styleCode
    }
    suspend fun setBackupFolder(uri: String, displayName: String) = context.moallemDataStore.edit {
        it[Keys.BACKUP_FOLDER_URI] = uri
        it[Keys.BACKUP_FOLDER_NAME] = displayName
    }
    suspend fun setLastBackupMs(ts: Long) = context.moallemDataStore.edit { it[Keys.LAST_BACKUP_MS] = ts }
    suspend fun setAutoBackupWeekly(enabled: Boolean) = context.moallemDataStore.edit { it[Keys.AUTO_BACKUP_WEEKLY] = enabled }

    suspend fun setPinLock(enabled: Boolean, rawPin: String? = null) {
        context.moallemDataStore.edit {
            it[Keys.PIN_ENABLED] = enabled
            if (!rawPin.isNullOrBlank()) {
                it[Keys.PIN_HASH] = hashPin(rawPin)
            } else if (!enabled) {
                it[Keys.PIN_HASH] = ""
            }
        }
    }

    fun verifyPin(rawPin: String, storedHash: String): Boolean = hashPin(rawPin) == storedHash

    private fun hashPin(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("moallem_pin:$pin".toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
