package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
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
    const val BASE_URL = "https://bav.ghifaramamo.workers.dev"
    const val CHAT_URL = "$BASE_URL/chat"
    const val HEALTH_URL = "$BASE_URL/health"
    const val MODELS_URL = "$BASE_URL/models"

    const val DEFAULT_CHAT_MODEL_ID = "openai/gpt-oss-120b"
    const val DEFAULT_OCR_MODEL_ID = "meta-llama/llama-4-scout-17b-16e-instruct"

    fun normalizeBaseUrl(raw: String): String {
        val cleaned = raw.trim().trimEnd('/')
        if (cleaned.isBlank()) return BASE_URL
        return if (cleaned.startsWith("http://", ignoreCase = true) || cleaned.startsWith("https://", ignoreCase = true)) {
            cleaned
        } else {
            "https://$cleaned"
        }
    }

    val VERIFIED_GROQ_MODELS: List<GatewayModelInfo> = listOf(
        GatewayModelInfo(
            id = "openai/gpt-oss-120b",
            displayName = "Groq GPT-OSS 120B",
            developer = "OpenAI • Groq",
            descriptionAr = "النموذج الأساسي الافتراضي: استدلال عميق متقدم للتحضير، الرياضيات، العلوم، وبناء الامتحانات الذكية.",
            descriptionEn = "Primary default 120B open-weight reasoning model on Groq for lesson prep, STEM, and smart exams.",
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
            descriptionAr = "استجابة فائقة السرعة للمهام اليومية، تلخيص المحتوى، وصياغة أوراق العمل بسرعة عالية.",
            descriptionEn = "Ultra-fast 20B model for instant summaries, daily prep, and quick teacher workflows.",
            speedLabel = "~1000 tps",
            contextLabel = "131K",
            supportsVisionOcr = false,
            available = true,
        ),
        GatewayModelInfo(
            id = "llama-3.3-70b-versatile",
            displayName = "Llama 3.3 70B",
            developer = "Meta",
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
            developer = "Alibaba Qwen",
            descriptionAr = "نموذج متوازن يدعم التفكير المنطقي واللغة العربية بإتقان في الشرح والتصحيح اللغوي والعلمي.",
            descriptionEn = "Dual-mode reasoning & dialogue model with strong Arabic fluency and STEM precision.",
            speedLabel = "~400 tps",
            contextLabel = "131K",
            supportsVisionOcr = false,
            available = true,
        ),
        GatewayModelInfo(
            id = "meta-llama/llama-4-scout-17b-16e-instruct",
            displayName = "Llama 4 Scout",
            developer = "Meta",
            descriptionAr = "نموذج رؤية حاسوبية وOCR متكامل لقراءة صور الكتب، الملخصات، وأوراق الإجابة بدقة.",
            descriptionEn = "Native multimodal Vision & OCR model for reading textbooks, notes, and answer sheets.",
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
        }.toString()
    }

    fun buildVisionOcrPayload(
        modelId: String,
        promptText: String,
        base64Jpeg: String,
        temperature: Double = 0.0,
        maxTokens: Int = 2048,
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
        }.toString()
    }

    fun parseChatResponseContent(rawJson: String): Pair<String, String> {
        val root = JSONObject(rawJson)
        if (root.has("error")) {
            val errObj = root.optJSONObject("error")
            val msg = errObj?.optString("message")?.ifBlank { null }
                ?: root.optString("error").ifBlank { "خطأ من خادم الذكاء الاصطناعي" }
            throw IllegalStateException(msg)
        }
        val choices = root.optJSONArray("choices")
            ?: throw IllegalStateException("الاستجابة لا تحتوي على مصفوفة choices")
        if (choices.length() == 0) {
            throw IllegalStateException("لم يُرجع الخادم أي خيارات في choices")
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
                root.optJSONArray("models")
                    ?: root.optJSONArray("data")
                    ?: return VERIFIED_GROQ_MODELS
            }
        }

        val parsed = mutableListOf<GatewayModelInfo>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val id = item.optString("id").trim()
            if (id.isBlank()) continue
            val fallbackMeta = defaultsById[id]
            val developer = item.optString("developer")
                .ifBlank { item.optString("owned_by") }
                .ifBlank { fallbackMeta?.developer ?: inferDeveloperFromId(id) }
            val name = item.optString("name")
                .ifBlank { item.optString("displayName") }
                .ifBlank { fallbackMeta?.displayName ?: id }
            val descAr = item.optString("descriptionAr")
                .ifBlank { item.optString("description") }
                .ifBlank { fallbackMeta?.descriptionAr ?: "نموذج مضاف من خادم MAMO AI Gateway" }
            val descEn = item.optString("descriptionEn")
                .ifBlank { item.optString("description") }
                .ifBlank { fallbackMeta?.descriptionEn ?: "Model provided dynamically by MAMO AI Gateway" }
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
                fallbackMeta?.supportsVisionOcr ?: (id.contains("scout", true) || id.contains("vision", true))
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
        return if (parsed.isEmpty()) VERIFIED_GROQ_MODELS else parsed
    }

    private fun inferDeveloperFromId(id: String): String = when {
        id.contains("llama", ignoreCase = true) -> "Meta"
        id.contains("gpt", ignoreCase = true) || id.contains("openai", ignoreCase = true) -> "OpenAI"
        id.contains("qwen", ignoreCase = true) -> "Alibaba Qwen"
        else -> "Groq Cloud"
    }

    val WORKER_REFERENCE_JS: String = """
        // Cloudflare Worker for MAMO AI Gateway (Secret: GROQ_API_KEY)
        export default {
          async fetch(request, env) {
            const url = new URL(request.url);
            const cors = {
              "Access-Control-Allow-Origin": "*",
              "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
              "Access-Control-Allow-Headers": "Content-Type, Authorization",
              "Content-Type": "application/json; charset=utf-8",
            };
            if (request.method === "OPTIONS") return new Response(null, { headers: cors });

            if (url.pathname === "/health") {
              return new Response(JSON.stringify({ ok: true, service: "MAMO AI Gateway", hasKey: Boolean(env.GROQ_API_KEY) }), { headers: cors });
            }

            if (url.pathname === "/models" && request.method === "GET") {
              const models = [
                { id: "openai/gpt-oss-120b", name: "Groq GPT-OSS 120B", developer: "OpenAI", speedLabel: "~500 tps", available: true, isDefault: true },
                { id: "openai/gpt-oss-20b", name: "Groq GPT-OSS 20B", developer: "OpenAI", speedLabel: "~1000 tps", available: true },
                { id: "llama-3.3-70b-versatile", name: "Llama 3.3 70B", developer: "Meta", speedLabel: "~280 tps", available: true },
                { id: "qwen/qwen3-32b", name: "Qwen 3 32B", developer: "Alibaba Qwen", speedLabel: "~400 tps", available: true },
                { id: "meta-llama/llama-4-scout-17b-16e-instruct", name: "Llama 4 Scout", developer: "Meta", speedLabel: "~460 tps", vision: true, available: true }
              ];
              return new Response(JSON.stringify({ models }), { headers: cors });
            }

            if (url.pathname === "/chat" && request.method === "POST") {
              const body = await request.json();
              const resp = await fetch("https://api.groq.com/openai/v1/chat/completions", {
                method: "POST",
                headers: {
                  "Authorization": "Bearer " + env.GROQ_API_KEY,
                  "Content-Type": "application/json",
                },
                body: JSON.stringify({
                  model: body.model || "openai/gpt-oss-120b",
                  messages: body.messages || [],
                  temperature: body.temperature ?? 0.7,
                  max_tokens: body.max_tokens ?? 2048,
                }),
              });
              const data = await resp.text();
              return new Response(data, { status: resp.status, headers: cors });
            }

            return new Response(JSON.stringify({ error: "Not Found" }), { status: 404, headers: cors });
          }
        };
    """.trimIndent()
}

class MamoGatewayClient(private val context: Context) {

    @Volatile
    private var baseUrl: String = MamoGatewayProtocol.BASE_URL

    fun setBaseUrl(rawUrl: String) {
        baseUrl = MamoGatewayProtocol.normalizeBaseUrl(rawUrl)
    }

    fun getBaseUrl(): String = baseUrl

    private fun healthUrl(): String = "$baseUrl/health"
    private fun modelsUrl(): String = "$baseUrl/models"
    private fun chatUrl(): String = "$baseUrl/chat"

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun isCloudflare1042(statusCode: Int, body: String): Boolean {
        return statusCode == 404 && body.contains("1042")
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
        val req = Request.Builder()
            .url(healthUrl())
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
                            messageAr = "متصل بخادم MAMO AI Gateway (${elapsed} ms)",
                            messageEn = "Connected to MAMO AI Gateway (${elapsed} ms)",
                        )
                    }
                    isCloudflare1042(resp.code, body) -> {
                        GatewayHealthStatus(
                            isConnected = false,
                            statusCode = 404,
                            latencyMs = elapsed,
                            messageAr = "خادم Cloudflare Worker غير منشور أو معطّل على هذا النطاق (Error 1042). يرجى نشر السكربت وتفعيل workers.dev أو تعديل الرابط أدناه.",
                            messageEn = "Cloudflare Worker not deployed/enabled at this URL (HTTP 404 • Error 1042).",
                        )
                    }
                    else -> {
                        GatewayHealthStatus(
                            isConnected = false,
                            statusCode = resp.code,
                            latencyMs = elapsed,
                            messageAr = "الخادم أعاد رمز الحالة ${resp.code}: ${body.take(80)}",
                            messageEn = "Server returned HTTP ${resp.code}",
                        )
                    }
                }
            }
        } catch (e: SocketTimeoutException) {
            GatewayHealthStatus(
                isConnected = false,
                statusCode = 408,
                latencyMs = System.currentTimeMillis() - start,
                messageAr = "انتهت مهلة الاتصال بالخادم",
                messageEn = "Gateway connection timed out",
            )
        } catch (e: Exception) {
            GatewayHealthStatus(
                isConnected = false,
                statusCode = 0,
                latencyMs = System.currentTimeMillis() - start,
                messageAr = "تعذر الوصول إلى الخادم: ${e.localizedMessage ?: "خطأ شبكة"}",
                messageEn = "Gateway unreachable: ${e.localizedMessage ?: "Network error"}",
            )
        }
    }

    suspend fun fetchModels(): GatewayModelsSyncResult = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable()) {
            return@withContext GatewayModelsSyncResult(
                models = MamoGatewayProtocol.VERIFIED_GROQ_MODELS,
                fromServer = false,
                rawJson = "",
                messageAr = "وضع عدم الاتصال: يتم عرض القائمة المرجعية المحفوظة.",
                messageEn = "Offline: showing cached verified catalog.",
            )
        }
        val req = Request.Builder()
            .url(modelsUrl())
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
                        messageAr = "تم تحديث ${models.size} نموذج مباشرة من خادم MAMO AI.",
                        messageEn = "Synced ${models.size} models live from MAMO AI Gateway.",
                    )
                } else if (isCloudflare1042(resp.code, body)) {
                    GatewayModelsSyncResult(
                        models = MamoGatewayProtocol.VERIFIED_GROQ_MODELS,
                        fromServer = false,
                        rawJson = "",
                        messageAr = "الرابط الحالي يعيد Error 1042 (العامل غير منشور على Cloudflare) — عرض كتالوج Groq المرجعي.",
                        messageEn = "Worker URL returned Cloudflare Error 1042 — showing verified Groq catalog.",
                    )
                } else {
                    GatewayModelsSyncResult(
                        models = MamoGatewayProtocol.VERIFIED_GROQ_MODELS,
                        fromServer = false,
                        rawJson = "",
                        messageAr = "نقطة /models أعادت HTTP ${resp.code} — يتم عرض قائمة Groq المعتمدة.",
                        messageEn = "/models returned HTTP ${resp.code} — showing verified Groq catalog.",
                    )
                }
            }
        } catch (e: Exception) {
            GatewayModelsSyncResult(
                models = MamoGatewayProtocol.VERIFIED_GROQ_MODELS,
                fromServer = false,
                rawJson = "",
                messageAr = "تعذر مزامنة /models (${e.localizedMessage ?: "شبكة"}) — عرض القائمة المعتمدة.",
                messageEn = "Could not sync /models — showing verified Groq catalog.",
            )
        }
    }

    suspend fun chat(
        modelId: String,
        messages: List<Pair<String, String>>,
        temperature: Double = 0.7,
        maxTokens: Int = 2048,
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val chosenModel = modelId.ifBlank { MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID }
        val payload = MamoGatewayProtocol.buildTextChatPayload(chosenModel, messages, temperature, maxTokens)
        executeChatRequest(chosenModel, payload)
    }

    suspend fun ocrWithVision(
        bitmap: Bitmap,
        promptText: String,
        modelId: String = MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID,
        temperature: Double = 0.0,
        maxTokens: Int = 2048,
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val chosenModel = modelId.ifBlank { MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID }
        val base64 = encodeBitmapToBase64Jpeg(bitmap)
        val payload = MamoGatewayProtocol.buildVisionOcrPayload(
            modelId = chosenModel,
            promptText = promptText,
            base64Jpeg = base64,
            temperature = temperature,
            maxTokens = maxTokens,
        )
        executeChatRequest(chosenModel, payload)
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
        val req = Request.Builder()
            .url(chatUrl())
            .post(jsonPayload.toRequestBody(jsonMediaType))
            .build()

        try {
            client.newCall(req).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    if (isCloudflare1042(resp.code, rawBody)) {
                        throw GatewayCallException(
                            message = "خادم MAMO AI Gateway ($baseUrl) غير منشور أو معطّل حالياً على Cloudflare (HTTP 404 • Error 1042). يرجى نشر Worker أو تحديث عنوان الخادم من «مركز نماذج Groq AI»، أو استخدام بنك الأسئلة والنماذج المحلية.",
                            failedModelId = modelId,
                            suggestedModelId = null,
                            statusCode = 404,
                        )
                    }
                    val serverErr = try {
                        val obj = JSONObject(rawBody)
                        obj.optJSONObject("error")?.optString("message")
                            ?.ifBlank { obj.optString("error") }
                            ?.ifBlank { rawBody.take(180) }
                            ?: rawBody.take(180)
                    } catch (_: Exception) {
                        rawBody.take(180)
                    }
                    throw GatewayCallException(
                        message = "فشل النموذج ($modelId) برمز HTTP ${resp.code}: $serverErr",
                        failedModelId = modelId,
                        suggestedModelId = suggestAlternativeModel(modelId),
                        statusCode = resp.code,
                    )
                }
                val (content, actualModel) = MamoGatewayProtocol.parseChatResponseContent(rawBody)
                if (content.isBlank()) {
                    throw GatewayCallException(
                        message = "أرجع النموذج ($modelId) رداً فارغاً.",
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
                message = "انتهت مهلة الاستجابة من خادم MAMO AI Gateway مع النموذج ($modelId). يمكنك المحاولة مجدداً أو تجربة نموذج أسرع.",
                failedModelId = modelId,
                suggestedModelId = suggestAlternativeModel(modelId),
                statusCode = 408,
            )
        } catch (e: UnknownHostException) {
            throw GatewayCallException(
                message = "تعذر الوصول إلى عنوان الخادم bav.ghifaramamo.workers.dev. تحقق من الاتصال بالإنترنت.",
                failedModelId = modelId,
                suggestedModelId = null,
            )
        } catch (e: IOException) {
            throw GatewayCallException(
                message = "انقطع الاتصال أثناء التواصل مع خادم الذكاء الاصطناعي: ${e.localizedMessage ?: "IO Error"}",
                failedModelId = modelId,
                suggestedModelId = suggestAlternativeModel(modelId),
            )
        } catch (e: Exception) {
            throw GatewayCallException(
                message = "تعذر معالجة رد الخادم للنموذج ($modelId): ${e.localizedMessage ?: "خطأ غير متوقع"}",
                failedModelId = modelId,
                suggestedModelId = suggestAlternativeModel(modelId),
            )
        }
    }

    private fun suggestAlternativeModel(failedId: String): String {
        return when (failedId) {
            MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID -> "openai/gpt-oss-20b"
            MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID -> MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID
            else -> MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID
        }
    }

    private fun encodeBitmapToBase64Jpeg(source: Bitmap, maxDimension: Int = 1600): String {
        val maxSide = maxOf(source.width, source.height)
        val scaled = if (maxSide > maxDimension) {
            val ratio = maxDimension.toFloat() / maxSide.toFloat()
            Bitmap.createScaledBitmap(
                source,
                (source.width * ratio).toInt().coerceAtLeast(1),
                (source.height * ratio).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            source
        }
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 86, baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }
}
