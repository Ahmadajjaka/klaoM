package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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
    val failedModelId: String = "",
    val suggestedModelId: String? = null,
    val statusCode: Int = 0,
) : Exception(message)

object MamoGatewayProtocol {
    const val BASE_URL = "https://bav.ghifaramamo.workers.dev"
    const val CHAT_URL = "$BASE_URL/chat"
    const val HEALTH_URL = "$BASE_URL/health"
    const val MODELS_URL = "$BASE_URL/models"

    // Internal routing capability profiles sent to the Cloudflare server transparently.
    // Never displayed to end users as external provider or model names.
    const val DEFAULT_CHAT_MODEL_ID = "moallem-smart-text"
    const val DEFAULT_OCR_MODEL_ID = "moallem-smart-vision"

    fun normalizeBaseUrl(raw: String): String {
        var cleaned = raw.trim().trimEnd('/')
        listOf("/chat/completions", "/chat", "/models", "/health").forEach { suffix ->
            if (cleaned.endsWith(suffix, ignoreCase = true)) {
                cleaned = cleaned.dropLast(suffix.length).trimEnd('/')
            }
        }
        if (cleaned.isBlank() || cleaned.contains("api.groq.com", ignoreCase = true)) {
            return BASE_URL
        }
        return if (
            cleaned.startsWith("https://", ignoreCase = true) ||
            cleaned.startsWith("http://", ignoreCase = true)
        ) {
            cleaned
        } else {
            "https://$cleaned"
        }
    }

    fun chatEndpoint(baseUrl: String): String {
        val norm = normalizeBaseUrl(baseUrl)
        return if (norm.endsWith("/v1", ignoreCase = true)) {
            "$norm/chat/completions"
        } else {
            "$norm/chat"
        }
    }

    fun healthEndpoint(baseUrl: String): String {
        val norm = normalizeBaseUrl(baseUrl)
        return "$norm/health"
    }

    fun modelsEndpoint(baseUrl: String): String {
        val norm = normalizeBaseUrl(baseUrl)
        return "$norm/models"
    }

    val INTERNAL_CAPABILITY_PROFILES: List<GatewayModelInfo> = listOf(
        GatewayModelInfo(
            id = DEFAULT_CHAT_MODEL_ID,
            displayName = "محرك مُعلِّم الذكي — المسار النصي",
            developer = "Moallem Cloud",
            descriptionAr = "المسار السحابي المعتمد للتحضير، إنشاء الامتحانات، ومقارنة الحلول النموذجية.",
            descriptionEn = "Default cloud reasoning engine for lesson prep, exams, and key comparisons.",
            speedLabel = "سحابي سريع",
            contextLabel = "128K",
            supportsVisionOcr = false,
            available = true,
            isDefaultCatalog = true,
        ),
        GatewayModelInfo(
            id = DEFAULT_OCR_MODEL_ID,
            displayName = "محرك مُعلِّم الذكي — الرؤية والمسح",
            developer = "Moallem Cloud",
            descriptionAr = "المسار السحابي المعتمد لقراءة أوراق الامتحانات، الحلول الرسمية، وصفحات الكتب.",
            descriptionEn = "Default cloud vision engine for exam sheets, solution keys, and textbook pages.",
            speedLabel = "مسح ذكي",
            contextLabel = "128K",
            supportsVisionOcr = true,
            available = true,
        ),
    )

    fun shouldForwardExplicitModel(modelId: String): Boolean {
        val trimmed = modelId.trim()
        return trimmed.isNotBlank() && !trimmed.startsWith("moallem-")
    }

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
            val trimmedModel = modelId.trim()
            if (shouldForwardExplicitModel(trimmedModel)) {
                put("model", trimmedModel)
            }
            put("taskMode", if (responseFormatJson) "structured_json" else "text")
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
            val trimmedModel = modelId.trim()
            if (shouldForwardExplicitModel(trimmedModel)) {
                put("model", trimmedModel)
            }
            put("taskMode", "vision_ocr")
            put("messages", messages)
            put("temperature", temperature)
            put("max_tokens", maxTokens)
            if (responseFormatJson) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
        }.toString()
    }

    fun parseChatResponseContent(rawJson: String): Pair<String, String> {
        val trimmed = rawJson.trim()
        if (trimmed.isBlank()) {
            throw IllegalStateException("أعاد خادم التطبيق استجابة فارغة.")
        }
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) {
            return trimmed to DEFAULT_CHAT_MODEL_ID
        }

        val root = JSONObject(trimmed)
        if (root.has("error") && !root.isNull("error")) {
            val errObj = root.optJSONObject("error")
            val rawErr = errObj?.optString("message")?.ifBlank { null }
                ?: root.optString("error").ifBlank { "حدث خطأ في خادم الذكاء السحابي" }
            throw IllegalStateException(sanitizeServerError(rawErr))
        }
        if (root.has("ok") && !root.optBoolean("ok", true)) {
            val msg = root.optString("message").ifBlank { "تعذر إتمام الطلب عبر الخادم السحابي" }
            throw IllegalStateException(sanitizeServerError(msg))
        }

        val choices = root.optJSONArray("choices")
            ?: root.optJSONObject("data")?.optJSONArray("choices")
        if (choices != null && choices.length() > 0) {
            val first = choices.optJSONObject(0)
            val messageObj = first?.optJSONObject("message")
            val content = messageObj?.optString("content")?.ifBlank { null }
                ?: first?.optString("text")?.ifBlank { null }
                ?: ""
            if (content.isNotBlank()) {
                return content.trim() to DEFAULT_CHAT_MODEL_ID
            }
        }

        val directContent = listOf("reply", "content", "text", "output", "result", "answer", "response")
            .firstNotNullOfOrNull { key ->
                root.optString(key).trim().takeIf { it.isNotBlank() }
            }
            ?: root.optJSONObject("message")?.optString("content")?.trim()?.takeIf { it.isNotBlank() }
            ?: root.optJSONObject("data")?.optString("content")?.trim()?.takeIf { it.isNotBlank() }
            ?: root.optJSONObject("data")?.optString("reply")?.trim()?.takeIf { it.isNotBlank() }

        if (!directContent.isNullOrBlank()) {
            return directContent to DEFAULT_CHAT_MODEL_ID
        }
        throw IllegalStateException("تعذر قراءة نص الرد من خادم مُعلِّم الذكي.")
    }

    fun parseModelsCatalogJson(@Suppress("UNUSED_PARAMETER") rawJson: String): List<GatewayModelInfo> =
        INTERNAL_CAPABILITY_PROFILES

    /**
     * Admin-only parser for live `/models` endpoint responses (OpenAI `{data:[{id}]}` or Worker `{models:[...]}` / JSON array).
     * Implemented with pure Kotlin regex/scanning so it stays unit-testable on JVM without Android JSON stubs.
     */
    fun parseAdminModelsListJson(rawJson: String): List<String> {
        val trimmed = rawJson.trim()
        if (trimmed.isBlank()) return emptyList()
        val found = LinkedHashSet<String>()

        // 1. Match {"id": "..."} objects (OpenAI / Groq /v1/models shape)
        val idRegex = Regex(""""id"\s*:\s*"([^"]+)"""")
        idRegex.findAll(trimmed).forEach { match ->
            val id = match.groupValues[1].trim()
            if (id.isNotBlank() && !id.startsWith("http")) {
                found.add(id)
            }
        }

        // 2. Match {"models": ["a", "b"]} or top-level string arrays
        val modelsArrayRegex = Regex(""""models"\s*:\s*\[([^\]]*)\]""")
        val arrayContent = modelsArrayRegex.find(trimmed)?.groupValues?.get(1)
            ?: if (trimmed.startsWith("[") && found.isEmpty()) trimmed.removePrefix("[").removeSuffix("]") else ""
        if (arrayContent.isNotBlank()) {
            Regex(""""([^"]+)"""").findAll(arrayContent).forEach { m ->
                val token = m.groupValues[1].trim()
                if (token.isNotBlank() && !token.contains(" ") && token.length <= 160) {
                    found.add(token)
                }
            }
        }
        return found.toList()
    }

    fun sanitizeServerError(raw: String): String {
        val lower = raw.lowercase()
        return when {
            lower.contains("groq") || lower.contains("api_key") || lower.contains("gsk_") ||
                lower.contains("unauthorized") || lower.contains("invalid api key") ->
                "خادم الذكاء السحابي غير مهيأ حالياً. يرجى التواصل مع الإدارة."
            lower.contains("rate limit") || lower.contains("429") ->
                "الخادم مشغول حالياً بكثرة الطلبات. يرجى المحاولة بعد لحظات."
            else -> raw
        }
    }
}

class MamoGatewayClient(private val context: Context) {

    @Volatile
    private var baseUrl: String = MamoGatewayProtocol.BASE_URL

    fun setBaseUrl(rawUrl: String) {
        baseUrl = MamoGatewayProtocol.normalizeBaseUrl(rawUrl)
    }

    fun getBaseUrl(): String = baseUrl

    private fun healthUrl(): String = MamoGatewayProtocol.healthEndpoint(baseUrl)
    private fun chatUrl(): String = MamoGatewayProtocol.chatEndpoint(baseUrl)

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(80, TimeUnit.SECONDS)
        .writeTimeout(40, TimeUnit.SECONDS)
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

        val start = System.currentTimeMillis()
        val urlsToTry = listOf(healthUrl(), baseUrl).distinct()
        for ((idx, targetUrl) in urlsToTry.withIndex()) {
            val req = Request.Builder()
                .url(targetUrl)
                .header("X-App-Client", "MoallemPro-Android")
                .get()
                .build()
            try {
                client.newCall(req).execute().use { resp ->
                    val elapsed = System.currentTimeMillis() - start
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        return@withContext GatewayHealthStatus(
                            isConnected = true,
                            statusCode = resp.code,
                            latencyMs = elapsed,
                            messageAr = "متصل بخادم مُعلِّم الذكي (${elapsed} ms)",
                            messageEn = "Connected to Smart AI Server (${elapsed} ms)",
                        )
                    }
                    if (resp.code == 404 && idx < urlsToTry.lastIndex) {
                        return@use
                    }
                    return@withContext GatewayHealthStatus(
                        isConnected = false,
                        statusCode = resp.code,
                        latencyMs = elapsed,
                        messageAr = "خادم التطبيق السحابي أعاد رمز ${resp.code}: ${MamoGatewayProtocol.sanitizeServerError(body.take(100))}",
                        messageEn = "Cloud AI server returned HTTP ${resp.code}",
                    )
                }
            } catch (e: SocketTimeoutException) {
                return@withContext GatewayHealthStatus(
                    isConnected = false,
                    statusCode = 408,
                    latencyMs = System.currentTimeMillis() - start,
                    messageAr = "انتهت مهلة الاتصال بخادم مُعلِّم الذكي",
                    messageEn = "Cloud AI server connection timed out",
                )
            } catch (e: Exception) {
                if (idx == urlsToTry.lastIndex) {
                    return@withContext GatewayHealthStatus(
                        isConnected = false,
                        statusCode = 0,
                        latencyMs = System.currentTimeMillis() - start,
                        messageAr = "تعذر الوصول إلى خادم التطبيق السحابي: ${e.localizedMessage ?: "خطأ شبكة"}",
                        messageEn = "Cloud AI server unreachable: ${e.localizedMessage ?: "Network error"}",
                    )
                }
            }
        }
        GatewayHealthStatus(
            isConnected = false,
            statusCode = 0,
            latencyMs = System.currentTimeMillis() - start,
            messageAr = "تعذر التحقق من حالة الخادم",
            messageEn = "Unable to verify server status",
        )
    }

    suspend fun fetchModels(): GatewayModelsSyncResult = withContext(Dispatchers.IO) {
        val health = checkHealth()
        GatewayModelsSyncResult(
            models = MamoGatewayProtocol.INTERNAL_CAPABILITY_PROFILES,
            fromServer = health.isConnected,
            rawJson = "",
            messageAr = health.messageAr,
            messageEn = health.messageEn,
        )
    }

    suspend fun fetchAdminModelIds(): Result<List<String>> = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable()) {
            return@withContext Result.failure(IllegalStateException("لا يوجد اتصال بالإنترنت حالياً"))
        }
        val candidates = listOf(
            MamoGatewayProtocol.modelsEndpoint(baseUrl),
            "${MamoGatewayProtocol.normalizeBaseUrl(baseUrl)}/v1/models",
        ).distinct()

        var lastError = "تعذر جلب قائمة النماذج من الخادم"
        for (url in candidates) {
            val req = Request.Builder()
                .url(url)
                .header("X-App-Client", "MoallemPro-Android-Admin")
                .get()
                .build()
            try {
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val parsed = MamoGatewayProtocol.parseAdminModelsListJson(body)
                        if (parsed.isNotEmpty()) {
                            return@withContext Result.success(parsed)
                        }
                        lastError = "لم يُعد الخادم أسماء نماذج في نقطة /models"
                    } else {
                        lastError = "أعاد الخادم رمز HTTP ${resp.code} من /models"
                    }
                }
            } catch (e: Exception) {
                lastError = e.localizedMessage ?: lastError
            }
        }
        Result.failure(IllegalStateException(lastError))
    }

    suspend fun chat(
        modelId: String = MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID,
        messages: List<Pair<String, String>>,
        temperature: Double = 0.7,
        maxTokens: Int = 2048,
        responseFormatJson: Boolean = false,
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val chosenProfile = modelId.ifBlank { MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID }
        val payload = MamoGatewayProtocol.buildTextChatPayload(
            modelId = chosenProfile,
            messages = messages,
            temperature = temperature,
            maxTokens = maxTokens,
            responseFormatJson = responseFormatJson,
        )
        try {
            executeChatRequest(chosenProfile, payload)
        } catch (e: GatewayCallException) {
            if (responseFormatJson && e.statusCode == 400) {
                val plainPayload = MamoGatewayProtocol.buildTextChatPayload(
                    modelId = chosenProfile,
                    messages = messages,
                    temperature = temperature,
                    maxTokens = maxTokens,
                    responseFormatJson = false,
                )
                executeChatRequest(chosenProfile, plainPayload)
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
        val chosenProfile = modelId.ifBlank { MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID }
        val base64 = ImageStorageOptimizer.encodeForVisionPayload(bitmap, maxDim = 1400, quality = 80)
        val payload = MamoGatewayProtocol.buildVisionOcrPayload(
            modelId = chosenProfile,
            promptText = promptText,
            base64Jpeg = base64,
            temperature = temperature,
            maxTokens = maxTokens,
            responseFormatJson = responseFormatJson,
        )
        try {
            executeChatRequest(chosenProfile, payload)
        } catch (e: GatewayCallException) {
            if (responseFormatJson && e.statusCode == 400) {
                val plainPayload = MamoGatewayProtocol.buildVisionOcrPayload(
                    modelId = chosenProfile,
                    promptText = promptText,
                    base64Jpeg = base64,
                    temperature = temperature,
                    maxTokens = maxTokens,
                    responseFormatJson = false,
                )
                executeChatRequest(chosenProfile, plainPayload)
            } else {
                throw e
            }
        }
    }

    suspend fun testModel(
        modelId: String = MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID,
        testPrompt: String = "مرحباً، أجب بجملة عربية واحدة لتأكيد جاهزية خادم مُعلِّم الذكي.",
    ): ModelTestResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val (reply, _) = chat(
                modelId = modelId,
                messages = listOf("user" to testPrompt),
                temperature = 0.3,
                maxTokens = 256,
            )
            val elapsed = System.currentTimeMillis() - start
            ModelTestResult(
                success = true,
                requestedModelId = modelId,
                actualModelId = "خادم مُعلِّم الذكي",
                latencyMs = elapsed,
                responsePreview = reply,
            )
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - start
            ModelTestResult(
                success = false,
                requestedModelId = modelId,
                actualModelId = "خادم مُعلِّم الذكي",
                latencyMs = elapsed,
                responsePreview = "",
                errorMessage = e.message ?: "تعذر الاتصال بخادم مُعلِّم الذكي",
            )
        }
    }

    private fun executeChatRequest(
        profileId: String,
        jsonPayload: String,
    ): Pair<String, String> {
        if (!isNetworkAvailable()) {
            throw GatewayCallException(
                message = "لا يوجد اتصال بالإنترنت. تحقق من الشبكة أو فعّل نموذجاً محلياً على الجهاز.",
                failedModelId = profileId,
            )
        }

        val primaryUrl = chatUrl()
        val fallbackUrl = if (primaryUrl.endsWith("/chat")) "$baseUrl/chat/completions" else "$baseUrl/chat"
        val candidateUrls = listOf(primaryUrl, fallbackUrl).distinct()

        for ((idx, targetUrl) in candidateUrls.withIndex()) {
            val req = Request.Builder()
                .url(targetUrl)
                .header("Content-Type", "application/json")
                .header("X-App-Client", "MoallemPro-Android")
                .post(jsonPayload.toRequestBody(jsonMediaType))
                .build()

            try {
                client.newCall(req).execute().use { resp ->
                    val rawBody = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        if ((resp.code == 404 || resp.code == 405) && idx < candidateUrls.lastIndex) {
                            return@use
                        }
                        val serverErr = try {
                            val obj = JSONObject(rawBody)
                            obj.optJSONObject("error")?.optString("message")
                                ?.ifBlank { obj.optString("error") }
                                ?.ifBlank { obj.optString("message") }
                                ?.ifBlank { rawBody.take(180) }
                                ?: rawBody.take(180)
                        } catch (_: Exception) {
                            rawBody.take(180)
                        }
                        val sanitizedErr = MamoGatewayProtocol.sanitizeServerError(serverErr)
                        val friendly = when (resp.code) {
                            401, 403 -> "خدمة الذكاء السحابي غير مصرح لها حالياً ($sanitizedErr)"
                            429 -> "تم بلوغ حد الطلبات المؤقت على خادم التطبيق. انتظر لحظة وحاول مجدداً."
                            else -> "تعذر تنفيذ الطلب عبر خادم التطبيق (HTTP ${resp.code}): $sanitizedErr"
                        }
                        throw GatewayCallException(
                            message = friendly,
                            failedModelId = profileId,
                            statusCode = resp.code,
                        )
                    }
                    val (content, _) = MamoGatewayProtocol.parseChatResponseContent(rawBody)
                    if (content.isBlank()) {
                        throw GatewayCallException(
                            message = "أعاد خادم التطبيق رداً فارغاً. حاول مرة أخرى.",
                            failedModelId = profileId,
                        )
                    }
                    return content to MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID
                }
            } catch (e: GatewayCallException) {
                throw e
            } catch (e: SocketTimeoutException) {
                throw GatewayCallException(
                    message = "انتهت مهلة الاستجابة من خادم مُعلِّم الذكي. يرجى المحاولة مجدداً.",
                    failedModelId = profileId,
                    statusCode = 408,
                )
            } catch (e: UnknownHostException) {
                throw GatewayCallException(
                    message = "تعذر الوصول إلى خادم التطبيق السحابي. تحقق من اتصال الإنترنت أو رابط الخادم.",
                    failedModelId = profileId,
                )
            } catch (e: IOException) {
                throw GatewayCallException(
                    message = "انقطع الاتصال أثناء التواصل مع خادم التطبيق: ${e.localizedMessage ?: "خطأ شبكة"}",
                    failedModelId = profileId,
                )
            } catch (e: Exception) {
                throw GatewayCallException(
                    message = MamoGatewayProtocol.sanitizeServerError(
                        e.localizedMessage ?: "تعذر معالجة رد خادم التطبيق السحابي"
                    ),
                    failedModelId = profileId,
                )
            }
        }

        throw GatewayCallException(
            message = "تعذر إتمام الطلب عبر خادم مُعلِّم الذكي.",
            failedModelId = profileId,
        )
    }
}
