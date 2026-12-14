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
import com.example.core.LocalInferenceBackend
import com.example.core.LocalModelConfig
import com.example.core.LocalPersonaPreset
import com.example.core.LocalResponseLength
import com.example.core.LocalResponseStyle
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
    val selectedCloudProfileId: String = MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID,
    val selectedOcrProfileId: String = MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID,
    val cachedGatewayModelsJson: String = "",
    val gatewayBaseUrl: String = MamoGatewayProtocol.BASE_URL,
    val defaultQuestionLanguage: String = "AR", // AR, EN, FR, BILINGUAL
    val defaultNumeralStyle: String = "WESTERN", // WESTERN (123), EASTERN_ARABIC (١٢٣)
    val showAdminFingerprintsOnLogin: Boolean = true,
    val savedImageBytesTotal: Long = 0L,
    val compressedImagesCount: Int = 0,
    val localModelConfig: LocalModelConfig = LocalModelConfig(),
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
        val SELECTED_CLOUD_PROFILE_ID = stringPreferencesKey("selected_groq_model_id")
        val SELECTED_OCR_PROFILE_ID = stringPreferencesKey("selected_ocr_model_id")
        val CACHED_GATEWAY_MODELS_JSON = stringPreferencesKey("cached_gateway_models_json")
        val GATEWAY_BASE_URL = stringPreferencesKey("gateway_base_url")
        val LEGACY_CUSTOM_KEY = stringPreferencesKey("custom_groq_api_key")
        val MIGRATED_CLOUDFLARE_PROXY = booleanPreferencesKey("migrated_cloudflare_proxy_v1")
        val DEFAULT_QUESTION_LANGUAGE = stringPreferencesKey("default_question_language")
        val DEFAULT_NUMERAL_STYLE = stringPreferencesKey("default_numeral_style")
        val SHOW_ADMIN_FINGERPRINTS_ON_LOGIN = booleanPreferencesKey("show_admin_fingerprints_on_login")
        val SAVED_IMAGE_BYTES_TOTAL = longPreferencesKey("saved_image_bytes_total")
        val COMPRESSED_IMAGES_COUNT = intPreferencesKey("compressed_images_count")
        val LOCAL_LLM_TEMPERATURE = floatPreferencesKey("local_llm_temperature")
        val LOCAL_LLM_MAX_TOKENS = intPreferencesKey("local_llm_max_tokens")
        val LOCAL_LLM_TOP_K = intPreferencesKey("local_llm_top_k")
        val LOCAL_LLM_TOP_P = floatPreferencesKey("local_llm_top_p")
        val LOCAL_LLM_RANDOM_SEED = intPreferencesKey("local_llm_random_seed")
        val LOCAL_LLM_BACKEND = stringPreferencesKey("local_llm_backend")
        val LOCAL_LLM_RESPONSE_LENGTH = stringPreferencesKey("local_llm_response_length")
        val LOCAL_LLM_RESPONSE_STYLE = stringPreferencesKey("local_llm_response_style")
        val LOCAL_LLM_RESPONSE_LANGUAGE = stringPreferencesKey("local_llm_response_language")
        val LOCAL_LLM_PERSONA_PRESET = stringPreferencesKey("local_llm_persona_preset")
        val LOCAL_LLM_SYSTEM_PROMPT = stringPreferencesKey("local_llm_system_prompt")
        val LOCAL_LLM_CONTEXT_TURNS = intPreferencesKey("local_llm_context_turns")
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
            selectedCloudProfileId = p[Keys.SELECTED_CLOUD_PROFILE_ID]?.trim()?.ifBlank { null }
                ?: MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID,
            selectedOcrProfileId = p[Keys.SELECTED_OCR_PROFILE_ID]?.trim()?.ifBlank { null }
                ?: MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID,
            cachedGatewayModelsJson = "",
            gatewayBaseUrl = migratedUrl,
            defaultQuestionLanguage = p[Keys.DEFAULT_QUESTION_LANGUAGE] ?: "AR",
            defaultNumeralStyle = p[Keys.DEFAULT_NUMERAL_STYLE] ?: "WESTERN",
            showAdminFingerprintsOnLogin = p[Keys.SHOW_ADMIN_FINGERPRINTS_ON_LOGIN] ?: true,
            savedImageBytesTotal = p[Keys.SAVED_IMAGE_BYTES_TOTAL] ?: 0L,
            compressedImagesCount = p[Keys.COMPRESSED_IMAGES_COUNT] ?: 0,
            localModelConfig = LocalModelConfig(
                temperature = p[Keys.LOCAL_LLM_TEMPERATURE] ?: 0.7f,
                maxTokens = p[Keys.LOCAL_LLM_MAX_TOKENS] ?: 1024,
                topK = p[Keys.LOCAL_LLM_TOP_K] ?: 40,
                topP = p[Keys.LOCAL_LLM_TOP_P] ?: 0.9f,
                randomSeed = p[Keys.LOCAL_LLM_RANDOM_SEED] ?: -1,
                preferredBackend = p[Keys.LOCAL_LLM_BACKEND] ?: LocalInferenceBackend.AUTO.code,
                responseLength = p[Keys.LOCAL_LLM_RESPONSE_LENGTH] ?: LocalResponseLength.MEDIUM.code,
                responseStyle = p[Keys.LOCAL_LLM_RESPONSE_STYLE] ?: LocalResponseStyle.STRUCTURED.code,
                responseLanguage = p[Keys.LOCAL_LLM_RESPONSE_LANGUAGE] ?: "AUTO",
                personaPreset = p[Keys.LOCAL_LLM_PERSONA_PRESET] ?: LocalPersonaPreset.STRICT_TEACHER.code,
                customSystemPrompt = p[Keys.LOCAL_LLM_SYSTEM_PROMPT]
                    ?: LocalPersonaPreset.STRICT_TEACHER.defaultSystemPrompt,
                contextTurns = p[Keys.LOCAL_LLM_CONTEXT_TURNS] ?: 6,
            ).normalized(),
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
    suspend fun setGatewayBaseUrl(url: String) = context.moallemDataStore.edit {
        it[Keys.GATEWAY_BASE_URL] = MamoGatewayProtocol.normalizeBaseUrl(url)
    }
    suspend fun setSelectedCloudModels(chatModelId: String, ocrModelId: String) = context.moallemDataStore.edit {
        it[Keys.SELECTED_CLOUD_PROFILE_ID] = chatModelId.trim().ifBlank { MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID }
        it[Keys.SELECTED_OCR_PROFILE_ID] = ocrModelId.trim().ifBlank { MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID }
    }
    suspend fun setLocalModelConfig(config: LocalModelConfig) {
        val safe = config.normalized()
        context.moallemDataStore.edit {
            it[Keys.LOCAL_LLM_TEMPERATURE] = safe.temperature
            it[Keys.LOCAL_LLM_MAX_TOKENS] = safe.maxTokens
            it[Keys.LOCAL_LLM_TOP_K] = safe.topK
            it[Keys.LOCAL_LLM_TOP_P] = safe.topP
            it[Keys.LOCAL_LLM_RANDOM_SEED] = safe.randomSeed
            it[Keys.LOCAL_LLM_BACKEND] = safe.preferredBackend
            it[Keys.LOCAL_LLM_RESPONSE_LENGTH] = safe.responseLength
            it[Keys.LOCAL_LLM_RESPONSE_STYLE] = safe.responseStyle
            it[Keys.LOCAL_LLM_RESPONSE_LANGUAGE] = safe.responseLanguage
            it[Keys.LOCAL_LLM_PERSONA_PRESET] = safe.personaPreset
            it[Keys.LOCAL_LLM_SYSTEM_PROMPT] = safe.customSystemPrompt
            it[Keys.LOCAL_LLM_CONTEXT_TURNS] = safe.contextTurns
        }
    }
    suspend fun recordImageCompressionSavings(savedBytes: Long) = context.moallemDataStore.edit {
        it[Keys.SAVED_IMAGE_BYTES_TOTAL] = (it[Keys.SAVED_IMAGE_BYTES_TOTAL] ?: 0L) + savedBytes.coerceAtLeast(0L)
        it[Keys.COMPRESSED_IMAGES_COUNT] = (it[Keys.COMPRESSED_IMAGES_COUNT] ?: 0) + 1
    }
    suspend fun ensureCloudflareProxyMigrated() {
        context.moallemDataStore.edit { prefs ->
            if (prefs[Keys.MIGRATED_CLOUDFLARE_PROXY] != true) {
                prefs[Keys.SELECTED_CLOUD_PROFILE_ID] = MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID
                prefs[Keys.SELECTED_OCR_PROFILE_ID] = MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID
                prefs[Keys.GATEWAY_BASE_URL] = MamoGatewayProtocol.BASE_URL
                prefs.remove(Keys.LEGACY_CUSTOM_KEY)
                prefs.remove(Keys.CACHED_GATEWAY_MODELS_JSON)
                prefs[Keys.MIGRATED_CLOUDFLARE_PROXY] = true
            } else {
                val existingUrl = prefs[Keys.GATEWAY_BASE_URL].orEmpty()
                if (existingUrl.isBlank() || existingUrl.contains("api.groq.com", ignoreCase = true)) {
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
