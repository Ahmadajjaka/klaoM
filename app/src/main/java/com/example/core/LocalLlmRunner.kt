package com.example.core

import android.content.Context
import android.util.Log
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

private const val TAG = "LocalLlmRunner"

enum class LocalPersonaPreset(
    val code: String,
    val titleAr: String,
    val titleEn: String,
    val defaultSystemPrompt: String,
) {
    STRICT_TEACHER(
        code = "STRICT_TEACHER",
        titleAr = "معلم أكاديمي صارم",
        titleEn = "Academic Teacher",
        defaultSystemPrompt = "أنت معلم أكاديمي خبير ومنضبط. التزم بالدقة العلمية الصارمة، والمصطلحات التربوية المعتمدة، وتجنب الحشو أو التخمين.",
    ),
    FRIENDLY_TUTOR(
        code = "FRIENDLY_TUTOR",
        titleAr = "مرشد تعليمي ودود",
        titleEn = "Friendly Tutor",
        defaultSystemPrompt = "أنت مرشد تعليمي ودود ومشجع. بسّط المفاهيم الصعبة بأسلوب سهل مع أمثلة حياتية قريبة من الطالب.",
    ),
    EXAM_AUTHOR(
        code = "EXAM_AUTHOR",
        titleAr = "واضع امتحانات محترف",
        titleEn = "Exam Author",
        defaultSystemPrompt = "أنت متخصص في القياس والتقويم وبناء الاختبارات. صُغ أسئلة واضحة غير ملتبسة مع سلالم تصحيح دقيقة وتوزيع علامات متوازن.",
    ),
    CONCISE_SUMMARIZER(
        code = "CONCISE_SUMMARIZER",
        titleAr = "ملخّص ذكي مركّز",
        titleEn = "Concise Summarizer",
        defaultSystemPrompt = "أنت خبير تلخيص تربوي. قدّم الزبدة والأفكار الجوهرية فوراً في نقاط مركّزة واضحة دون مقدمات طويلة.",
    ),
    CREATIVE_MENTOR(
        code = "CREATIVE_MENTOR",
        titleAr = "مبتكر أنشطة صفية",
        titleEn = "Creative Mentor",
        defaultSystemPrompt = "أنت مصمم أنشطة صفية وتعلم نشط مبدع. اقترح تجارب عملية، ألعاباً تعليمية، وأفكار تفاعل جماعي تناسب الصف.",
    ),
    CUSTOM(
        code = "CUSTOM",
        titleAr = "شخصية مخصصة",
        titleEn = "Custom Persona",
        defaultSystemPrompt = "أنت مساعد تعليمي ذكي يعمل محلياً على جهاز المدرس. نفّذ التعليمات بدقة ومهنية.",
    );

    companion object {
        fun fromCode(code: String): LocalPersonaPreset =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: STRICT_TEACHER
    }
}

enum class LocalResponseLength(
    val code: String,
    val titleAr: String,
    val titleEn: String,
    val promptInstruction: String,
) {
    SHORT(
        code = "SHORT",
        titleAr = "مقتضب وسريع",
        titleEn = "Short",
        promptInstruction = "التزم بالإيجاز الشديد: أجب في حدود 3 إلى 6 أسطر أو نقاط مختصرة ومباشرة فقط.",
    ),
    MEDIUM(
        code = "MEDIUM",
        titleAr = "متوازن",
        titleEn = "Medium",
        promptInstruction = "قدّم إجابة متوازنة الطول تجمع بين الوضوح والشمول المتوسط دون إطالة زائدة.",
    ),
    DETAILED(
        code = "DETAILED",
        titleAr = "مفصّل وشامل",
        titleEn = "Detailed",
        promptInstruction = "قدّم شرحاً مفصلاً وشاملاً مع خطوات واضحة وأمثلة تطبيقية وملاحظات تربوية.",
    ),
    UNLIMITED(
        code = "UNLIMITED",
        titleAr = "مفتوح (حسب الـ Tokens)",
        titleEn = "Token-Driven",
        promptInstruction = "فصّل الإجابة بالقدر الذي تستحقه المهمة ضمن حدود الرموز (Tokens) المتاحة.",
    );

    companion object {
        fun fromCode(code: String): LocalResponseLength =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: MEDIUM
    }
}

enum class LocalResponseStyle(
    val code: String,
    val titleAr: String,
    val titleEn: String,
    val promptInstruction: String,
) {
    STRUCTURED(
        code = "STRUCTURED",
        titleAr = "عناوين منظمة",
        titleEn = "Structured",
        promptInstruction = "نظّم الإجابة بعناوين فرعية واضحة وفقرات مرتبة.",
    ),
    BULLETS(
        code = "BULLETS",
        titleAr = "نقاط مرقّمة",
        titleEn = "Bullet Points",
        promptInstruction = "اعرض الإجابة على شكل قائمة نقاط موجزة ومرتبة.",
    ),
    STEP_BY_STEP(
        code = "STEP_BY_STEP",
        titleAr = "خطوة بخطوة",
        titleEn = "Step-by-Step",
        promptInstruction = "اشرح التسلسل المنطقي خطوةً بخطوة من البداية حتى النتيجة النهائية.",
    ),
    DIRECT(
        code = "DIRECT",
        titleAr = "مباشر بدون تنسيق",
        titleEn = "Direct",
        promptInstruction = "أجب مباشرة بصياغة نصية سلسة بدون عناوين أو زخارف زائدة.",
    );

    companion object {
        fun fromCode(code: String): LocalResponseStyle =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: STRUCTURED
    }
}

enum class LocalInferenceBackend(
    val code: String,
    val titleAr: String,
    val titleEn: String,
) {
    AUTO("AUTO", "تلقائي (موصى به)", "Auto"),
    GPU("GPU", "معالج الرسوميات (GPU)", "GPU"),
    CPU("CPU", "المعالج المركزي (CPU)", "CPU");

    companion object {
        fun fromCode(code: String): LocalInferenceBackend =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: AUTO
    }
}

data class LocalModelConfig(
    val temperature: Float = 0.7f,
    val maxTokens: Int = 1024,
    val topK: Int = 40,
    val topP: Float = 0.9f,
    val randomSeed: Int = -1, // -1 means randomized per call; >= 0 deterministic seed
    val preferredBackend: String = LocalInferenceBackend.AUTO.code,
    val responseLength: String = LocalResponseLength.MEDIUM.code,
    val responseStyle: String = LocalResponseStyle.STRUCTURED.code,
    val responseLanguage: String = "AUTO", // AUTO, AR, EN, FR
    val personaPreset: String = LocalPersonaPreset.STRICT_TEACHER.code,
    val customSystemPrompt: String = LocalPersonaPreset.STRICT_TEACHER.defaultSystemPrompt,
    val contextTurns: Int = 6,
) {
    fun normalized(): LocalModelConfig {
        val preset = LocalPersonaPreset.fromCode(personaPreset)
        return copy(
            temperature = temperature.coerceIn(0.0f, 2.0f),
            maxTokens = maxTokens.coerceIn(128, 4096),
            topK = topK.coerceIn(1, 100),
            topP = topP.coerceIn(0.05f, 1.0f),
            randomSeed = if (randomSeed < 0) -1 else randomSeed.coerceAtMost(999_999),
            preferredBackend = LocalInferenceBackend.fromCode(preferredBackend).code,
            responseLength = LocalResponseLength.fromCode(responseLength).code,
            responseStyle = LocalResponseStyle.fromCode(responseStyle).code,
            responseLanguage = when (responseLanguage.uppercase()) {
                "AR", "EN", "FR" -> responseLanguage.uppercase()
                else -> "AUTO"
            },
            personaPreset = preset.code,
            customSystemPrompt = customSystemPrompt.trim().take(1200).ifBlank { preset.defaultSystemPrompt },
            contextTurns = contextTurns.coerceIn(0, 12),
        )
    }

    fun effectivePersonaInstruction(): String {
        val preset = LocalPersonaPreset.fromCode(personaPreset)
        return customSystemPrompt.trim().ifBlank { preset.defaultSystemPrompt }
    }

    companion object {
        fun balancedDefault(): LocalModelConfig = LocalModelConfig()

        fun examPrecisePreset(): LocalModelConfig = LocalModelConfig(
            temperature = 0.2f,
            maxTokens = 1536,
            topK = 20,
            topP = 0.85f,
            randomSeed = 42,
            responseLength = LocalResponseLength.DETAILED.code,
            responseStyle = LocalResponseStyle.STRUCTURED.code,
            personaPreset = LocalPersonaPreset.EXAM_AUTHOR.code,
            customSystemPrompt = LocalPersonaPreset.EXAM_AUTHOR.defaultSystemPrompt,
            contextTurns = 4,
        )

        fun fastConcisePreset(): LocalModelConfig = LocalModelConfig(
            temperature = 0.4f,
            maxTokens = 512,
            topK = 25,
            topP = 0.85f,
            randomSeed = -1,
            responseLength = LocalResponseLength.SHORT.code,
            responseStyle = LocalResponseStyle.BULLETS.code,
            personaPreset = LocalPersonaPreset.CONCISE_SUMMARIZER.code,
            customSystemPrompt = LocalPersonaPreset.CONCISE_SUMMARIZER.defaultSystemPrompt,
            contextTurns = 3,
        )

        fun creativeIdeasPreset(): LocalModelConfig = LocalModelConfig(
            temperature = 1.05f,
            maxTokens = 1536,
            topK = 64,
            topP = 0.95f,
            randomSeed = -1,
            responseLength = LocalResponseLength.DETAILED.code,
            responseStyle = LocalResponseStyle.STRUCTURED.code,
            personaPreset = LocalPersonaPreset.CREATIVE_MENTOR.code,
            customSystemPrompt = LocalPersonaPreset.CREATIVE_MENTOR.defaultSystemPrompt,
            contextTurns = 8,
        )
    }
}

object LocalModelPromptBuilder {
    fun buildChatPrompt(
        config: LocalModelConfig,
        taskCategory: String,
        systemContext: String,
        history: List<Pair<String, String>>,
        userPrompt: String,
    ): String {
        val safe = config.normalized()
        val lengthEnum = LocalResponseLength.fromCode(safe.responseLength)
        val styleEnum = LocalResponseStyle.fromCode(safe.responseStyle)
        val langInstruction = when (safe.responseLanguage) {
            "AR" -> "أجب باللغة العربية الفصحى الواضحة حصراً."
            "EN" -> "Respond exclusively in clear academic English."
            "FR" -> "Répondez exclusivement en français académique clair."
            else -> "أجب بنفس لغة طلب المدرس."
        }

        return buildString {
            appendLine("[تعليمات الشخصية والنظام]")
            appendLine(safe.effectivePersonaInstruction())
            appendLine("- الطول المطلوب: ${lengthEnum.promptInstruction}")
            appendLine("- أسلوب التنسيق: ${styleEnum.promptInstruction}")
            appendLine("- اللغة: $langInstruction")
            if (systemContext.isNotBlank()) appendLine("- سياق المدرس والمنهاج: $systemContext")
            appendLine("- نوع المهمة: $taskCategory")

            if (safe.contextTurns > 0 && history.isNotEmpty()) {
                appendLine()
                appendLine("[سياق المحادثة السابق]")
                history.takeLast(safe.contextTurns).forEach { (role, txt) ->
                    appendLine("${if (role == "user") "المدرس" else "المساعد"}: ${txt.take(450)}")
                }
            }
            appendLine()
            appendLine("طلب المدرس: $userPrompt")
            append("الإجابة:")
        }
    }

    fun wrapExamPrompt(config: LocalModelConfig, baseExamPrompt: String): String {
        val safe = config.normalized()
        return buildString {
            appendLine("[إعدادات الشخصية والأسلوب المحلي]")
            appendLine(safe.effectivePersonaInstruction())
            appendLine(baseExamPrompt)
        }
    }
}

class LocalLlmRunner(private val context: Context) {

    private data class EngineLoadKey(
        val modelPath: String,
        val maxTokens: Int,
        val maxTopK: Int,
        val preferredBackend: String,
    )

    private val mutex = Mutex()
    private var loadedKey: EngineLoadKey? = null
    private var inference: LlmInference? = null

    private suspend fun getOrLoad(modelPath: String, config: LocalModelConfig): LlmInference = mutex.withLock {
        val safe = config.normalized()
        val file = File(modelPath)
        require(file.exists() && file.length() > 1024) {
            "ملف النموذج المحلي غير موجود أو غير مكتمل. أعد تحميله من مركز النماذج."
        }
        val desiredMaxTopK = maxOf(64, safe.topK)
        val desiredKey = EngineLoadKey(
            modelPath = modelPath,
            maxTokens = safe.maxTokens,
            maxTopK = desiredMaxTopK,
            preferredBackend = safe.preferredBackend,
        )
        val current = inference
        if (current != null && loadedKey == desiredKey) {
            return@withLock current
        }
        withContext(Dispatchers.IO) {
            try {
                current?.close()
            } catch (_: Exception) {
            }
            inference = null
            loadedKey = null

            val backend = when (safe.preferredBackend) {
                LocalInferenceBackend.GPU.code -> LlmInference.Backend.GPU
                LocalInferenceBackend.CPU.code -> LlmInference.Backend.CPU
                else -> LlmInference.Backend.DEFAULT
            }

            val options = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(modelPath)
                .setMaxTokens(safe.maxTokens)
                .setMaxTopK(desiredMaxTopK)
                .setPreferredBackend(backend)
                .build()
            val created = LlmInference.createFromOptions(context.applicationContext, options)
            inference = created
            loadedKey = desiredKey
            created
        }
    }

    private fun buildSessionOptions(config: LocalModelConfig): LlmInferenceSession.LlmInferenceSessionOptions {
        val safe = config.normalized()
        val seed = if (safe.randomSeed < 0) Random.nextInt(1, Int.MAX_VALUE) else safe.randomSeed
        return LlmInferenceSession.LlmInferenceSessionOptions.builder()
            .setTemperature(safe.temperature)
            .setTopK(safe.topK)
            .setTopP(safe.topP)
            .setRandomSeed(seed)
            .build()
    }

    fun streamGenerate(
        modelPath: String,
        prompt: String,
        config: LocalModelConfig = LocalModelConfig(),
    ): Flow<String> = callbackFlow {
        var session: LlmInferenceSession? = null
        val closed = AtomicBoolean(false)
        fun closeSessionSafely() {
            if (closed.compareAndSet(false, true)) {
                try {
                    session?.close()
                } catch (_: Exception) {
                }
            }
        }

        try {
            val engine = getOrLoad(modelPath, config)
            val createdSession = LlmInferenceSession.createFromOptions(engine, buildSessionOptions(config))
            session = createdSession
            createdSession.addQueryChunk(prompt)
            val sb = StringBuilder()
            createdSession.generateResponseAsync { partialResult, done ->
                if (!partialResult.isNullOrEmpty()) {
                    sb.append(partialResult)
                    trySend(sb.toString())
                }
                if (done) {
                    closeSessionSafely()
                    close()
                }
            }
        } catch (e: Throwable) {
            closeSessionSafely()
            Log.e(TAG, "Local MediaPipe LLM inference failed", e)
            close(
                IllegalStateException(
                    "تعذر تشغيل النموذج المحلي على هذا الجهاز (${e.localizedMessage ?: "الذاكرة غير كافية أو صيغة الملف غير متوافقة"})."
                )
            )
        }
        awaitClose {
            closeSessionSafely()
        }
    }

    suspend fun generateOnce(
        modelPath: String,
        prompt: String,
        config: LocalModelConfig = LocalModelConfig(),
    ): String = withContext(Dispatchers.IO) {
        val engine = getOrLoad(modelPath, config)
        val session = LlmInferenceSession.createFromOptions(engine, buildSessionOptions(config))
        session.use { s ->
            s.addQueryChunk(prompt)
            s.generateResponse().orEmpty()
        }
    }

    fun unload() {
        try {
            inference?.close()
        } catch (_: Exception) {
        }
        inference = null
        loadedKey = null
    }
}
