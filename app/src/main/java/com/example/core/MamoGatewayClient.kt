package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

data class GatewayModelInfo(
    val id: String,
    val displayName: String,
    val developer: String,
    val descriptionAr: String,
    val descriptionEn: String,
    val speedLabel: String,
    val contextLabel: String = "128K",
    val supportsVisionOcr: Boolean = false,
    val available: Boolean = true,
    val isDefaultCatalog: Boolean = false,
)

data class GatewayHealthStatus(
    val isConnected: Boolean,
    val statusCode: Int,
    val latencyMs: Long,
    val messageAr: String,
    val messageEn: String,
    val checkedAtMs: Long = System.currentTimeMillis(),
)

data class GatewayModelsSyncResult(
    val models: List<GatewayModelInfo>,
    val fromServer: Boolean,
    val rawJson: String,
    val messageAr: String,
    val messageEn: String,
)

data class ModelTestResult(
    val success: Boolean,
    val requestedModelId: String,
    val actualModelId: String,
    val latencyMs: Long,
    val responsePreview: String,
    val errorMessage: String? = null,
)

class GatewayCallException(
    override val message: String,
    val failedModelId: String,
    val suggestedModelId: String?,
    val statusCode: Int = 0,
) : Exception(message)

object MamoGatewayProtocol {
    const val BASE_URL = "https://api.groq.com/openai/v1"
    const val CHAT_URL = "$BASE_URL/chat/completions"
    const val MODELS_URL = "$BASE_URL/models"

    const val DEFAULT_CHAT_MODEL_ID = "openai/gpt-oss-120b"
    const val DEFAULT_OCR_MODEL_ID = "meta-llama/llama-4-scout-17b-16e-instruct"

    private const val PLACEHOLDER_KEY = "YOUR_GROQ_API_KEY"

    fun normalizeBaseUrl(raw: String): String {
        val cleaned = raw.trim().trimEnd('/')
        if (cleaned.isBlank() || cleaned.contains("ghifaramamo.workers.dev", ignoreCase = true)) {
            return BASE_URL
        }
        return if (cleaned.startsWith("http://", ignoreCase = true) || cleaned.startsWith("https://", ignoreCase = true)) {
            cleaned
        } else {
            "https://$cleaned"
        }
    }

    fun isValidKeyValue(candidate: String): Boolean {
        val trimmed = candidate.trim()
        return trimmed.isNotBlank() && !trimmed.equals(PLACEHOLDER_KEY, ignoreCase = true)
    }

    val VERIFIED_GROQ_MODELS: List<GatewayModelInfo> = listOf(
        GatewayModelInfo(
            id = "openai/gpt-oss-120b",
            displayName = "Groq GPT-OSS 120B",
            developer = "OpenAI • Groq",
            descriptionAr = "النموذج الأساسي الافتراضي: استدلال عميق متقدم للتحضير، مقارنة حلول الطلاب، وبناء الامتحانات وفق القوالب.",
            descriptionEn = "Primary 120B reasoning model on Groq for lesson prep, solution comparison grading, and template exams.",
            speedLabel = "~500 tps",
            contextLabel = "131K",
            supportsVisionOcr = false,
            available = true,
            isDefaultCatalog = true,
        ),
        GatewayModelInfo(
            id = "openai/gpt-oss-20b",
            displayName = "Groq GPT-OSS 20B",
            developer = "OpenAI • Groq",
            descriptionAr = "استجابة فائقة السرعة للمهام اليومية، تلخيص المحتوى، وهيكلة سلالم التصحيح.",
            descriptionEn = "Ultra-fast 20B model for instant summaries, daily prep, and quick answer-key parsing.",
            speedLabel = "~1000 tps",
            contextLabel = "131K",
            supportsVisionOcr = false,
            available = true,
        ),
        GatewayModelInfo(
            id = "llama-3.3-70b-versatile",
            displayName = "Llama 3.3 70B",
            developer = "Meta • Groq",
            descriptionAr = "نموذج متعدد اللغات عالي الدقة لتحضير الدروس، الامتحانات، والمحادثات التربوية المتوازنة.",
            descriptionEn = "Versatile 70B multilingual model for lesson plans, exams, and educational dialogue.",
            speedLabel = "~280 tps",
            contextLabel = "128K",
            supportsVisionOcr = false,
            available = true,
        ),
        GatewayModelInfo(
            id = "qwen/qwen3-32b",
            displayName = "Qwen 3 32B",
            developer = "Alibaba Qwen • Groq",
            descriptionAr = "نموذج متوازن يدعم التفكير المنطقي واللغة العربية بإتقان في الشرح والتصحيح اللغوي والعلمي.",
            descriptionEn = "Dual-mode reasoning model with strong Arabic fluency and STEM precision.",
            speedLabel = "~400 tps",
            contextLabel = "131K",
            supportsVisionOcr = false,
            available = true,
        ),
        GatewayModelInfo(
            id = "meta-llama/llama-4-scout-17b-16e-instruct",
            displayName = "Llama 4 Scout (Vision OCR)",
            developer = "Meta • Groq",
            descriptionAr = "نموذج الرؤية البصرية وOCR المعتمد لقراءة أوراق الامتحانات، الحلول النموذجية، وصفحات الكتب.",
            descriptionEn = "Native Vision & OCR model for reading answer sheets, official keys, and textbook pages.",
            speedLabel = "~460 tps",
            contextLabel = "128K",
            supportsVisionOcr = true,
            available = true,
        ),
    )

    fun buildTextChatPayload(
        modelId: String,
        messages: List<Pair<String, String>>,
        temperature: Double = 0.7,
        maxTokens: Int = 2048,
        responseFormatJson: Boolean = false,
    ): String {
        val arr = JSONArray()
        messages.forEach { (role, content) ->
            arr.put(
                JSONObject().apply {
                    put("role", role)
                    put("content", content)
                }
            )
        }
        return JSONObject().apply {
            put("model", modelId)
            put("messages", arr)
            put("temperature", temperature)
            put("max_tokens", maxTokens)
            if (responseFormatJson) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
        }.toString()
    }

    fun buildVisionOcrPayload(
        modelId: String,
        promptText: String,
        base64Jpeg: String,
        temperature: Double = 0.0,
        maxTokens: Int = 2048,
        responseFormatJson: Boolean = false,
    ): String {
        val contentArray = JSONArray().apply {
            put(JSONObject().apply {
                put("type", "text")
                put("text", promptText)
            })
            put(JSONObject().apply {
                put("type", "image_url")
                put("image_url", JSONObject().apply {
                    put("url", "data:image/jpeg;base64,$base64Jpeg")
                })
            })
        }
        val messages = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "user")
                put("content", contentArray)
            })
        }
        return JSONObject().apply {
            put("model", modelId)
            put("messages", messages)
            put("temperature", temperature)
            put("max_tokens", maxTokens)
            if (responseFormatJson) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
        }.toString()
    }

    fun parseChatResponseContent(rawJson: String): Pair<String, String> {
        val root = JSONObject(rawJson)
        if (root.has("error")) {
            val errObj = root.optJSONObject("error")
            val msg = errObj?.optString("message")?.ifBlank { null }
                ?: root.optString("error").ifBlank { "خطأ من خادم Groq API" }
            throw IllegalStateException(msg)
        }
        val choices = root.optJSONArray("choices")
            ?: throw IllegalStateException("الاستجابة من Groq لا تحتوي على choices")
        if (choices.length() == 0) {
            throw IllegalStateException("لم يُرجع خادم Groq أي خيارات")
        }
        val first = choices.getJSONObject(0)
        val messageObj = first.optJSONObject("message")
        val content = messageObj?.optString("content")
            ?: first.optString("text", "")
        val actualModel = root.optString("model", "")
        return content.trim() to actualModel
    }

    fun parseModelsCatalogJson(rawJson: String): List<GatewayModelInfo> {
        val trimmed = rawJson.trim()
        if (trimmed.isBlank()) return VERIFIED_GROQ_MODELS

        val defaultsById = VERIFIED_GROQ_MODELS.associateBy { it.id }
        val arr = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            else -> {
                val root = JSONObject(trimmed)
                root.optJSONArray("data")
                    ?: root.optJSONArray("models")
                    ?: return VERIFIED_GROQ_MODELS
            }
        }

        val parsed = mutableListOf<GatewayModelInfo>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val id = item.optString("id").trim()
            if (id.isBlank()) continue
            // Skip audio-only whisper/guard models when listing LLM/Vision models
            if (id.contains("whisper", ignoreCase = true) || id.contains("tts", ignoreCase = true) || id.contains("guard", ignoreCase = true)) {
                continue
            }
            val fallbackMeta = defaultsById[id]
            val developer = item.optString("developer")
                .ifBlank { item.optString("owned_by") }
                .ifBlank { fallbackMeta?.developer ?: inferDeveloperFromId(id) }
            val name = item.optString("name")
                .ifBlank { item.optString("displayName") }
                .ifBlank { fallbackMeta?.displayName ?: id }
            val descAr = item.optString("descriptionAr")
                .ifBlank { item.optString("description") }
                .ifBlank { fallbackMeta?.descriptionAr ?: "نموذج نشط من منصة Groq Cloud" }
            val descEn = item.optString("descriptionEn")
                .ifBlank { item.optString("description") }
                .ifBlank { fallbackMeta?.descriptionEn ?: "Live model from Groq Cloud API" }
            val speed = item.optString("speedLabel")
                .ifBlank { item.optString("speed") }
                .ifBlank { fallbackMeta?.speedLabel ?: "Groq LPU" }
            val contextWindow = item.optString("contextLabel")
                .ifBlank {
                    val cw = item.optInt("context_window", 0)
                    if (cw > 0) "${cw / 1024}K" else fallbackMeta?.contextLabel ?: "128K"
                }
            val vision = if (item.has("supportsVisionOcr") || item.has("vision")) {
                item.optBoolean("supportsVisionOcr", item.optBoolean("vision", false))
            } else {
                fallbackMeta?.supportsVisionOcr ?: (id.contains("scout", true) || id.contains("maverick", true) || id.contains("vision", true))
            }
            val available = if (item.has("available")) {
                item.optBoolean("available", true)
            } else {
                item.optBoolean("active", true)
            }
            parsed.add(
                GatewayModelInfo(
                    id = id,
                    displayName = name,
                    developer = developer,
                    descriptionAr = descAr,
                    descriptionEn = descEn,
                    speedLabel = speed,
                    contextLabel = contextWindow,
                    supportsVisionOcr = vision,
                    available = available,
                    isDefaultCatalog = item.optBoolean("isDefault", id == DEFAULT_CHAT_MODEL_ID),
                )
            )
        }
        val sorted = parsed.sortedWith(
            compareByDescending<GatewayModelInfo> { it.id == DEFAULT_CHAT_MODEL_ID }
                .thenByDescending { it.id == DEFAULT_OCR_MODEL_ID }
                .thenByDescending { defaultsById.containsKey(it.id) }
                .thenBy { it.displayName }
        )
        return if (sorted.isEmpty()) VERIFIED_GROQ_MODELS else sorted
    }

    private fun inferDeveloperFromId(id: String): String = when {
        id.contains("llama", ignoreCase = true) -> "Meta • Groq"
        id.contains("gpt", ignoreCase = true) || id.contains("openai", ignoreCase = true) -> "OpenAI • Groq"
        id.contains("qwen", ignoreCase = true) -> "Alibaba Qwen • Groq"
        id.contains("deepseek", ignoreCase = true) -> "DeepSeek • Groq"
        id.contains("gemma", ignoreCase = true) -> "Google Gemma • Groq"
        else -> "Groq Cloud"
    }
}

class MamoGatewayClient(private val context: Context) {

    @Volatile
    private var baseUrl: String = MamoGatewayProtocol.BASE_URL

    @Volatile
    private var customApiKey: String = ""

    fun setBaseUrl(rawUrl: String) {
        baseUrl = MamoGatewayProtocol.normalizeBaseUrl(rawUrl)
    }

    fun getBaseUrl(): String = baseUrl

    fun setApiKey(rawKey: String) {
        customApiKey = rawKey.trim()
    }

    fun resolveApiKey(): String {
        val custom = customApiKey.trim()
        if (MamoGatewayProtocol.isValidKeyValue(custom)) return custom
        val buildKey = runCatching { BuildConfig.GROQ_API_KEY }.getOrDefault("").trim()
        if (MamoGatewayProtocol.isValidKeyValue(buildKey)) return buildKey
        return ""
    }

    fun hasConfiguredApiKey(): Boolean = resolveApiKey().isNotBlank()

    fun getMaskedApiKey(): String {
        val key = resolveApiKey()
        if (key.isBlank()) return "غير مضبوط"
        if (key.length <= 10) return "••••••"
        return "${key.take(6)}••••${key.takeLast(4)}"
    }

    private fun modelsUrl(): String = "$baseUrl/models"
    private fun chatUrl(): String = "$baseUrl/chat/completions"

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(75, TimeUnit.SECONDS)
        .writeTimeout(35, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    suspend fun checkHealth(): GatewayHealthStatus = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable()) {
            return@withContext GatewayHealthStatus(
                isConnected = false,
                statusCode = 0,
                latencyMs = 0L,
                messageAr = "لا يوجد اتصال بالإنترنت حالياً",
                messageEn = "No internet connection",
            )
        }
        val apiKey = resolveApiKey()
        if (apiKey.isBlank()) {
            return@withContext GatewayHealthStatus(
                isConnected = false,
                statusCode = 401,
                latencyMs = 0L,
                messageAr = "مفتاح GROQ_API_KEY غير مُدخل بعد. أضفه من الأسفل أو من Secrets ليعمل الذكاء فوراً.",
                messageEn = "GROQ_API_KEY is missing. Enter it below or in Secrets.",
            )
        }

        val start = System.currentTimeMillis()
        val req = Request.Builder()
            .url(modelsUrl())
            .header("Authorization", "Bearer $apiKey")
            .get()
            .build()
        try {
            client.newCall(req).execute().use { resp ->
                val elapsed = System.currentTimeMillis() - start
                val body = resp.body?.string().orEmpty()
                when {
                    resp.isSuccessful -> {
                        GatewayHealthStatus(
                            isConnected = true,
                            statusCode = resp.code,
                            latencyMs = elapsed,
                            messageAr = "متصل مباشرة بخادم Groq API (${elapsed} ms)",
                            messageEn = "Connected directly to Groq API (${elapsed} ms)",
                        )
                    }
                    resp.code == 401 || resp.code == 403 -> {
                        GatewayHealthStatus(
                            isConnected = false,
                            statusCode = resp.code,
                            latencyMs = elapsed,
                            messageAr = "مفتاح GROQ_API_KEY غير صالح أو منتهي (HTTP ${resp.code}).",
                            messageEn = "Invalid or unauthorized GROQ_API_KEY (HTTP ${resp.code}).",
                        )
                    }
                    else -> {
                        GatewayHealthStatus(
                            isConnected = false,
                            statusCode = resp.code,
                            latencyMs = elapsed,
                            messageAr = "خادم Groq أعاد رمز ${resp.code}: ${body.take(80)}",
                            messageEn = "Groq server returned HTTP ${resp.code}",
                        )
                    }
                }
            }
        } catch (e: SocketTimeoutException) {
            GatewayHealthStatus(
                isConnected = false,
                statusCode = 408,
                latencyMs = System.currentTimeMillis() - start,
                messageAr = "انتهت مهلة الاتصال بخادم Groq API",
                messageEn = "Groq API connection timed out",
            )
        } catch (e: Exception) {
            GatewayHealthStatus(
                isConnected = false,
                statusCode = 0,
                latencyMs = System.currentTimeMillis() - start,
                messageAr = "تعذر الوصول إلى Groq API: ${e.localizedMessage ?: "خطأ شبكة"}",
                messageEn = "Groq API unreachable: ${e.localizedMessage ?: "Network error"}",
            )
        }
    }

    suspend fun fetchModels(): GatewayModelsSyncResult = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable()) {
            return@withContext GatewayModelsSyncResult(
                models = MamoGatewayProtocol.VERIFIED_GROQ_MODELS,
                fromServer = false,
                rawJson = "",
                messageAr = "وضع عدم الاتصال: يتم عرض كتالوج نماذج Groq المحفوظ.",
                messageEn = "Offline: showing cached verified Groq catalog.",
            )
        }
        val apiKey = resolveApiKey()
        if (apiKey.isBlank()) {
            return@withContext GatewayModelsSyncResult(
                models = MamoGatewayProtocol.VERIFIED_GROQ_MODELS,
                fromServer = false,
                rawJson = "",
                messageAr = "أدخل مفتاح GROQ_API_KEY لمزامنة قائمة النماذج الحية من Groq.",
                messageEn = "Provide GROQ_API_KEY to sync live models from Groq.",
            )
        }

        val req = Request.Builder()
            .url(modelsUrl())
            .header("Authorization", "Bearer $apiKey")
            .get()
            .build()
        try {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful && body.isNotBlank()) {
                    val models = MamoGatewayProtocol.parseModelsCatalogJson(body)
                    GatewayModelsSyncResult(
                        models = models,
                        fromServer = true,
                        rawJson = body,
                        messageAr = "تم تحديث ${models.size} نموذجاً مباشرة من Groq API.",
                        messageEn = "Synced ${models.size} live models from Groq API.",
                    )
                } else {
                    GatewayModelsSyncResult(
                        models = MamoGatewayProtocol.VERIFIED_GROQ_MODELS,
                        fromServer = false,
                        rawJson = "",
                        messageAr = "تعذرت المزامنة (HTTP ${resp.code}) — عرض قائمة Groq المعتمدة.",
                        messageEn = "/models returned HTTP ${resp.code} — showing verified Groq catalog.",
                    )
                }
            }
        } catch (e: Exception) {
            GatewayModelsSyncResult(
                models = MamoGatewayProtocol.VERIFIED_GROQ_MODELS,
                fromServer = false,
                rawJson = "",
                messageAr = "تعذر مزامنة Groq /models (${e.localizedMessage ?: "شبكة"}) — عرض القائمة المعتمدة.",
                messageEn = "Could not sync Groq /models — showing verified Groq catalog.",
            )
        }
    }

    suspend fun chat(
        modelId: String,
        messages: List<Pair<String, String>>,
        temperature: Double = 0.7,
        maxTokens: Int = 2048,
        responseFormatJson: Boolean = false,
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val chosenModel = modelId.ifBlank { MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID }
        val payload = MamoGatewayProtocol.buildTextChatPayload(
            modelId = chosenModel,
            messages = messages,
            temperature = temperature,
            maxTokens = maxTokens,
            responseFormatJson = responseFormatJson,
        )
        try {
            executeChatRequest(chosenModel, payload)
        } catch (e: GatewayCallException) {
            // If a particular model does not support response_format=json_object (HTTP 400), retry once cleanly without it
            if (responseFormatJson && e.statusCode == 400) {
                val plainPayload = MamoGatewayProtocol.buildTextChatPayload(
                    modelId = chosenModel,
                    messages = messages,
                    temperature = temperature,
                    maxTokens = maxTokens,
                    responseFormatJson = false,
                )
                executeChatRequest(chosenModel, plainPayload)
            } else {
                throw e
            }
        }
    }

    suspend fun ocrWithVision(
        bitmap: Bitmap,
        promptText: String,
        modelId: String = MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID,
        temperature: Double = 0.0,
        maxTokens: Int = 2048,
        responseFormatJson: Boolean = false,
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val chosenModel = modelId.ifBlank { MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID }
        val base64 = ImageStorageOptimizer.encodeForVisionPayload(bitmap, maxDim = 1400, quality = 80)
        val payload = MamoGatewayProtocol.buildVisionOcrPayload(
            modelId = chosenModel,
            promptText = promptText,
            base64Jpeg = base64,
            temperature = temperature,
            maxTokens = maxTokens,
            responseFormatJson = responseFormatJson,
        )
        try {
            executeChatRequest(chosenModel, payload)
        } catch (e: GatewayCallException) {
            if (responseFormatJson && e.statusCode == 400) {
                val plainPayload = MamoGatewayProtocol.buildVisionOcrPayload(
                    modelId = chosenModel,
                    promptText = promptText,
                    base64Jpeg = base64,
                    temperature = temperature,
                    maxTokens = maxTokens,
                    responseFormatJson = false,
                )
                executeChatRequest(chosenModel, plainPayload)
            } else {
                throw e
            }
        }
    }

    suspend fun testModel(
        modelId: String,
        testPrompt: String = "مرحباً، عرّف بنفسك بجملة واحدة فقط باللغة العربية.",
    ): ModelTestResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val (reply, actual) = chat(
                modelId = modelId,
                messages = listOf("user" to testPrompt),
                temperature = 0.3,
                maxTokens = 256,
            )
            val elapsed = System.currentTimeMillis() - start
            ModelTestResult(
                success = true,
                requestedModelId = modelId,
                actualModelId = actual.ifBlank { modelId },
                latencyMs = elapsed,
                responsePreview = reply,
            )
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - start
            ModelTestResult(
                success = false,
                requestedModelId = modelId,
                actualModelId = modelId,
                latencyMs = elapsed,
                responsePreview = "",
                errorMessage = e.message ?: "فشل اختبار النموذج",
            )
        }
    }

    private fun executeChatRequest(
        modelId: String,
        jsonPayload: String,
    ): Pair<String, String> {
        if (!isNetworkAvailable()) {
            throw GatewayCallException(
                message = "لا يوجد اتصال بالإنترنت. تحقق من الشبكة أو فعّل نموذجاً محلياً على الجهاز.",
                failedModelId = modelId,
                suggestedModelId = suggestAlternativeModel(modelId),
            )
        }
        val apiKey = resolveApiKey()
        if (apiKey.isBlank()) {
            throw GatewayCallException(
                message = "مفتاح GROQ_API_KEY غير مضبوط. أدخل المفتاح (gsk_...) من الإعدادات أو مركز نماذج Groq لتشغيل الذكاء فوراً.",
                failedModelId = modelId,
                suggestedModelId = null,
                statusCode = 401,
            )
        }

        val req = Request.Builder()
            .url(chatUrl())
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .post(jsonPayload.toRequestBody(jsonMediaType))
            .build()

        try {
            client.newCall(req).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val serverErr = try {
                        val obj = JSONObject(rawBody)
                        obj.optJSONObject("error")?.optString("message")
                            ?.ifBlank { obj.optString("error") }
                            ?.ifBlank { rawBody.take(180) }
                            ?: rawBody.take(180)
                    } catch (_: Exception) {
                        rawBody.take(180)
                    }
                    val friendly = when (resp.code) {
                        401, 403 -> "مفتاح GROQ_API_KEY غير صالح أو غير مصرح له ($serverErr)"
                        429 -> "تم بلوغ حد الطلبات المؤقت على Groq API. انتظر لحظة أو بدّل النموذج: $serverErr"
                        else -> "فشل نموذج Groq ($modelId) برمز HTTP ${resp.code}: $serverErr"
                    }
                    throw GatewayCallException(
                        message = friendly,
                        failedModelId = modelId,
                        suggestedModelId = suggestAlternativeModel(modelId),
                        statusCode = resp.code,
                    )
                }
                val (content, actualModel) = MamoGatewayProtocol.parseChatResponseContent(rawBody)
                if (content.isBlank()) {
                    throw GatewayCallException(
                        message = "أرجع نموذج Groq ($modelId) رداً فارغاً.",
                        failedModelId = modelId,
                        suggestedModelId = suggestAlternativeModel(modelId),
                    )
                }
                return content to actualModel.ifBlank { modelId }
            }
        } catch (e: GatewayCallException) {
            throw e
        } catch (e: SocketTimeoutException) {
            throw GatewayCallException(
                message = "انتهت مهلة الاستجابة من Groq API مع النموذج ($modelId). يمكنك المحاولة مجدداً أو اختيار نموذج أسرع.",
                failedModelId = modelId,
                suggestedModelId = suggestAlternativeModel(modelId),
                statusCode = 408,
            )
        } catch (e: UnknownHostException) {
            throw GatewayCallException(
                message = "تعذر الوصول إلى api.groq.com. تحقق من الاتصال بالإنترنت.",
                failedModelId = modelId,
                suggestedModelId = null,
            )
        } catch (e: IOException) {
            throw GatewayCallException(
                message = "انقطع الاتصال أثناء التواصل مع Groq API: ${e.localizedMessage ?: "IO Error"}",
                failedModelId = modelId,
                suggestedModelId = suggestAlternativeModel(modelId),
            )
        } catch (e: Exception) {
            throw GatewayCallException(
                message = "تعذر معالجة رد Groq للنموذج ($modelId): ${e.localizedMessage ?: "خطأ غير متوقع"}",
                failedModelId = modelId,
                suggestedModelId = suggestAlternativeModel(modelId),
            )
        }
    }

    private fun suggestAlternativeModel(failedId: String): String {
        return when (failedId) {
            MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID -> "openai/gpt-oss-20b"
            MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID -> "llama-3.3-70b-versatile"
            else -> MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID
        }
    }
}
