package com.example.core

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "FirebaseAiLogicClient"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class FirebaseAiLogicClient {

    private val primaryTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
        )
    }

    private val fallbackTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
        )
    }

    private fun examSchema(): Schema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Academic exam title"),
            "instructions" to Schema.string(description = "General exam instructions"),
            "questions" to Schema.array(
                description = "Exam questions list",
                items = Schema.obj(
                    properties = mapOf(
                        "number" to Schema.integer(description = "1-based question number"),
                        "type" to Schema.string(description = "Question type label"),
                        "text" to Schema.string(description = "Full question prompt"),
                        "options" to Schema.array(items = Schema.string(), description = "MCQ options if applicable"),
                        "correctAnswer" to Schema.string(description = "Model answer"),
                        "rubric" to Schema.string(description = "Grading rubric"),
                        "points" to Schema.double(description = "Question score points"),
                    ),
                    optionalProperties = listOf("options"),
                ),
            ),
        ),
    )

    private val primaryExamModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = examSchema()
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
        )
    }

    private val fallbackExamModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = examSchema()
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
        )
    }

    private fun gradingSchema(): Schema = Schema.obj(
        properties = mapOf(
            "fullExtractedText" to Schema.string(description = "Full OCR text extracted from paper"),
            "overallConfidencePercent" to Schema.integer(description = "Confidence 0..98"),
            "totalSuggestedScore" to Schema.double(description = "Total suggested score"),
            "missingAnswersSummary" to Schema.string(description = "Missing answers summary"),
            "errorHighlights" to Schema.string(description = "Mistakes and error highlights"),
            "alternativeAnswerNote" to Schema.string(description = "Alternative phrasing evaluation note"),
            "items" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "questionNumber" to Schema.integer(),
                        "extractedAnswer" to Schema.string(),
                        "suggestedPoints" to Schema.double(),
                        "maxPoints" to Schema.double(),
                        "confidencePercent" to Schema.integer(),
                        "feedback" to Schema.string(),
                        "needsTeacherReview" to Schema.boolean(),
                    ),
                ),
            ),
        ),
    )

    private val primaryGradingModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = gradingSchema()
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
        )
    }

    private val fallbackGradingModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = gradingSchema()
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
        )
    }

    private fun templateSchema(): Schema = Schema.obj(
        properties = mapOf(
            "suggestedName" to Schema.string(),
            "category" to Schema.string(),
            "questionLanguage" to Schema.enumeration(listOf("AR", "EN", "FR", "BILINGUAL")),
            "numeralStyle" to Schema.enumeration(listOf("WESTERN", "EASTERN_ARABIC")),
            "headerStructure" to Schema.string(),
            "footerStructure" to Schema.string(),
            "blueprintPrompt" to Schema.string(),
            "detectedQuestionTypesCsv" to Schema.string(),
        ),
    )

    private val primaryTemplateModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = templateSchema()
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
        )
    }

    private val fallbackTemplateModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = templateSchema()
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
        )
    }

    private fun bookExtractionSchema(): Schema = Schema.obj(
        properties = mapOf(
            "questions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "type" to Schema.string(),
                        "focusIdea" to Schema.string(),
                        "hasDiagramContext" to Schema.boolean(),
                        "text" to Schema.string(),
                        "options" to Schema.array(items = Schema.string()),
                        "correctAnswer" to Schema.string(),
                        "rubric" to Schema.string(),
                        "points" to Schema.double(),
                    ),
                    optionalProperties = listOf("options"),
                ),
            ),
        ),
    )

    private val primaryBookExtractionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = bookExtractionSchema()
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
        )
    }

    private val fallbackBookExtractionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = bookExtractionSchema()
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                Log.e(TAG, "Non-transient Firebase AI failure", e)
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun streamChat(
        systemContext: String,
        history: List<Pair<String, String>>,
        userPrompt: String,
    ): Flow<String> = flow {
        val chatHistory: List<Content> = buildList {
            if (systemContext.isNotBlank()) {
                add(content("user") { text("التعليمات والسياق:\n$systemContext") })
                add(content("model") { text("حسناً، سألتزم بهذه التعليمات والسياق التربوي بدقة.") })
            }
            history.takeLast(12).forEach { (role, msg) ->
                val normalized = if (role.equals("user", ignoreCase = true)) "user" else "model"
                add(content(normalized) { text(msg) })
            }
        }

        val accumulated = StringBuilder()
        var lastEmitted = ""
        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                val chat = primaryTextModel.startChat(history = chatHistory)
                chat.sendMessageStream(userPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        lastEmitted = accumulated.toString()
                        emit(lastEmitted)
                    }
                }
            }
            if (accumulated.isNotBlank()) return@flow
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (accumulated.isNotBlank()) return@flow
            Log.w(TAG, "Primary stream timed out before tokens; switching to fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (accumulated.isNotBlank() || !isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary stream hit transient error; switching to fallback", e)
        }

        // Fallback model streaming
        val fallbackBuf = StringBuilder()
        withTimeout(FALLBACK_TIMEOUT_MS) {
            val chat = fallbackTextModel.startChat(history = chatHistory)
            chat.sendMessageStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    fallbackBuf.append(delta)
                    emit(fallbackBuf.toString())
                }
            }
        }
    }

    suspend fun ocrBitmap(bitmap: Bitmap, promptText: String): Pair<String, String> {
        val scaled = scaleBitmapSafely(bitmap, maxDim = 1600)
        val input = content {
            image(scaled)
            text(promptText)
        }
        return runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(input).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            val modelLabel = if (model === primaryTextModel) PRIMARY_MODEL else FALLBACK_MODEL
            buf.toString().trim() to "Firebase AI Logic ($modelLabel)"
        }
    }

    suspend fun generateExamJson(prompt: String): JSONObject {
        val raw = runWithFallback(primaryExamModel, fallbackExamModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        return JSONObject(raw.trim())
    }

    suspend fun gradePaperJson(bitmap: Bitmap, promptText: String): JSONObject {
        val scaled = scaleBitmapSafely(bitmap, maxDim = 1600)
        val input = content {
            image(scaled)
            text(promptText)
        }
        val raw = runWithFallback(primaryGradingModel, fallbackGradingModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(input).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        return JSONObject(raw.trim())
    }

    suspend fun learnTemplateJson(promptText: String, bitmaps: List<Bitmap>): JSONObject {
        val scaledBitmaps = bitmaps.take(2).map { scaleBitmapSafely(it, maxDim = 1400) }
        val input = content {
            scaledBitmaps.forEach { image(it) }
            text(promptText)
        }
        val raw = runWithFallback(primaryTemplateModel, fallbackTemplateModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(input).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        return JSONObject(raw.trim())
    }

    suspend fun extractBookQuestionsJson(promptText: String, pageBitmap: Bitmap?): JSONObject {
        val scaled = pageBitmap?.let { scaleBitmapSafely(it, maxDim = 1536) }
        val input = content {
            if (scaled != null) image(scaled)
            text(promptText)
        }
        val raw = runWithFallback(primaryBookExtractionModel, fallbackBookExtractionModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(input).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        return JSONObject(raw.trim())
    }

    private fun scaleBitmapSafely(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
