package com.example.core

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.util.Log
import com.example.data.PreferencesRepository
import com.example.database.MoallemDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "HybridAiEngine"

data class DeviceAiReadiness(
    val totalRamGb: Double,
    val availableRamGb: Double,
    val freeStorageGb: Double,
    val cpuAbi: String,
    val compatibleLocalTier: String,
    val isOnline: Boolean,
)

data class GeneratedExamQuestion(
    val number: Int,
    val type: String,
    val text: String,
    val options: List<String>,
    val correctAnswer: String,
    val rubric: String,
    val points: Double,
)

data class GeneratedExamResult(
    val title: String,
    val instructions: String,
    val questions: List<GeneratedExamQuestion>,
)

data class ReferenceAnswerItem(
    val questionNumber: Int,
    val questionSummary: String,
    val officialAnswer: String,
    val rubric: String,
    val maxPoints: Double,
)

data class GradedQuestionItem(
    val questionNumber: Int,
    val extractedAnswer: String,
    val officialAnswerSummary: String = "",
    val matchStatus: String = "PARTIAL", // CORRECT, PARTIAL, INCORRECT, MISSING
    val suggestedPoints: Double,
    val maxPoints: Double,
    val confidencePercent: Int,
    val feedback: String,
    val needsTeacherReview: Boolean,
)

data class AiGradingResult(
    val fullExtractedText: String,
    val overallConfidencePercent: Int,
    val totalSuggestedScore: Double,
    val maxScore: Double,
    val missingAnswersSummary: String,
    val errorHighlights: String,
    val alternativeAnswerNote: String,
    val items: List<GradedQuestionItem>,
)

data class DocumentOcrResult(
    val extractedText: String,
    val modelUsed: String,
    val latencyMs: Long,
)

data class LearnedTemplateBlueprint(
    val suggestedName: String,
    val category: String,
    val questionLanguage: String,
    val numeralStyle: String,
    val headerStructure: String,
    val footerStructure: String,
    val blueprintPrompt: String,
    val detectedQuestionTypesCsv: String,
    val extractedSampleText: String,
    val usedVisionOcr: Boolean,
)

data class ExtractedBookQuestion(
    val tempId: String,
    val pageNumber: Int,
    val focusIdea: String,
    val type: String,
    val text: String,
    val options: List<String>,
    val correctAnswer: String,
    val rubric: String,
    val points: Double,
    val hasDiagramContext: Boolean,
)

data class PageExtractionResult(
    val pageNumber: Int,
    val extractedPageText: String,
    val questions: List<ExtractedBookQuestion>,
)

interface AiProvider {
    fun inspectDeviceReadiness(): DeviceAiReadiness

    fun streamChat(
        taskCategory: String,
        systemContext: String,
        history: List<Pair<String, String>>,
        userPrompt: String,
        offlineOnly: Boolean,
        allowCloudFallback: Boolean = true,
        gatewayModelId: String = MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID,
    ): Flow<String>

    suspend fun generateExam(
        country: String,
        curriculum: String,
        stage: String,
        grade: String,
        subject: String,
        unitOrLesson: String,
        questionCount: Int,
        totalScore: Double,
        durationMinutes: Int,
        difficulty: String,
        selectedTypes: List<String>,
        learningObjectives: String,
        offlineOnly: Boolean,
        allowCloudFallback: Boolean = true,
        gatewayModelId: String = MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID,
        questionLanguage: String = "AR",
        numeralStyle: String = "WESTERN",
        templateBlueprint: String = "",
        templateHeader: String = "",
        templateSampleText: String = "",
    ): GeneratedExamResult

    suspend fun extractReferenceAnswerKey(
        textInput: String,
        bitmaps: List<Bitmap>,
        examTitle: String,
        maxScore: Double,
        ocrModelId: String = MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID,
        chatModelId: String = MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID,
    ): List<ReferenceAnswerItem>

    suspend fun gradePaper(
        paperBitmap: Bitmap,
        examTitle: String,
        answerKey: String,
        maxScore: Double,
        allowAlternativePhrasing: Boolean,
        ocrModelId: String = MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID,
        chatModelId: String = MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID,
    ): AiGradingResult

    suspend fun scanDocumentOcr(
        documentBitmap: Bitmap,
        scanModeLabel: String,
        ocrModelId: String = MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID,
    ): DocumentOcrResult

    suspend fun learnTemplateFromSample(
        sampleText: String?,
        sampleBitmaps: List<Bitmap>,
        fileName: String,
        ocrModelId: String = MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID,
        chatModelId: String = MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID,
    ): LearnedTemplateBlueprint

    suspend fun extractQuestionsFromPage(
        pageNumber: Int,
        pageBitmap: Bitmap?,
        cachedPageText: String?,
        subject: String,
        gradeLevel: String,
        focusIdeas: String,
        questionTypes: List<String>,
        questionLanguage: String,
        numeralStyle: String,
        questionCount: Int,
        ocrModelId: String = MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID,
        chatModelId: String = MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID,
    ): PageExtractionResult
}

class HybridAiEngine(
    private val context: Context,
    private val dao: MoallemDao,
    private val localLlmRunner: LocalLlmRunner,
    private val gatewayClient: MamoGatewayClient,
    private val preferencesRepo: PreferencesRepository? = null,
) : AiProvider {

    private suspend fun activeLocalConfig(): LocalModelConfig =
        preferencesRepo?.preferences?.first()?.localModelConfig ?: LocalModelConfig()

    private val chatSystemPrompt = """
        أنت «مُعلِّم PRO»، مساعد تعليمي احترافي للمدرسين والمعلمات في جميع المراحل (الابتدائية، الإعدادية، الثانوية، المهنية، الجامعية).
        - أجب باللغة التي يكتب بها المدرس (العربية الفصحى التربوية الواضحة أو الإنجليزية أو الفرنسية).
        - نظّم إجاباتك بعناوين واضحة ونقاط عملية وأزمنة مقترحة للأنشطة عند تحضير الدروس.
        - التزم الدقة العلمية والتربوية الصارمة: لا تخترع أرقام صفحات رسمية أو مراجع أو نصوص كتب غير متاحة لك.
        - إذا لم يزودك المدرس بنص المرجع الرسمي، اذكر بوضوح في ختام الإجابة: «ملاحظة: هذا المحتوى مقترح تربوياً للاستئناس والتعديل وفق كتاب المنهاج المعتمد».
    """.trimIndent()

    override fun inspectDeviceReadiness(): DeviceAiReadiness {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
        val availRamGb = memInfo.availMem / (1024.0 * 1024.0 * 1024.0)

        val stat = StatFs(Environment.getDataDirectory().path)
        val freeStorageGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"

        val tier = when {
            totalRamGb >= 8.0 && freeStorageGb >= 4.0 && abi.contains("arm64") ->
                "متوافق مع النماذج المحلية + خادم مُعلِّم الذكي السحابي"
            totalRamGb >= 4.0 && freeStorageGb >= 2.0 ->
                "متوافق مع القوالب المحلية + خادم مُعلِّم الذكي"
            else ->
                "يُوصى بخادم مُعلِّم الذكي السحابي + القوالب المحلية"
        }

        return DeviceAiReadiness(
            totalRamGb = totalRamGb,
            availableRamGb = availRamGb,
            freeStorageGb = freeStorageGb,
            cpuAbi = abi,
            compatibleLocalTier = tier,
            isOnline = gatewayClient.isNetworkAvailable(),
        )
    }

    override fun streamChat(
        taskCategory: String,
        systemContext: String,
        history: List<Pair<String, String>>,
        userPrompt: String,
        offlineOnly: Boolean,
        allowCloudFallback: Boolean,
        gatewayModelId: String,
    ): Flow<String> = flow {
        // 1. LOCAL-FIRST: Use active downloaded on-device MediaPipe model if available
        val activeLocal = dao.getActiveLocalModel()
        if (activeLocal != null && activeLocal.localFilePath.isNotBlank() && java.io.File(activeLocal.localFilePath).exists()) {
            val localCfg = activeLocalConfig()
            val localPrompt = LocalModelPromptBuilder.buildChatPrompt(
                config = localCfg,
                taskCategory = taskCategory,
                systemContext = systemContext,
                history = history,
                userPrompt = userPrompt,
            )
            try {
                var produced = ""
                localLlmRunner.streamGenerate(activeLocal.localFilePath, localPrompt, localCfg).collect { partial ->
                    produced = partial
                    emit(partial)
                }
                if (produced.isNotBlank()) {
                    emit("$produced\n\n— تمت الإجابة محلياً على جهازك بواسطة: ${activeLocal.name}")
                    return@flow
                }
            } catch (e: Exception) {
                Log.w(TAG, "Local LLM failed; evaluating Cloud Server: ${e.message}")
                if (offlineOnly || !allowCloudFallback || !gatewayClient.isNetworkAvailable()) {
                    throw e
                }
            }
        }

        // 2. CLOUDFLARE SMART AI SERVER
        if (offlineOnly || !allowCloudFallback) {
            emit(buildHonestOfflineTemplate(taskCategory, userPrompt))
            return@flow
        }

        if (!gatewayClient.isNetworkAvailable()) {
            emit(buildHonestOfflineTemplate(taskCategory, userPrompt))
            return@flow
        }

        val fullSystem = buildString {
            appendLine(chatSystemPrompt)
            if (systemContext.isNotBlank()) appendLine("سياق المدرس والمنهاج: $systemContext")
            append("نوع المهمة المطلوبة: $taskCategory")
        }

        val messages = buildList {
            add("system" to fullSystem)
            history.takeLast(12).forEach { (role, content) ->
                val normalizedRole = if (role == "user") "user" else "assistant"
                add(normalizedRole to content)
            }
            add("user" to userPrompt)
        }

        val chosenModel = gatewayModelId.ifBlank { MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID }
        val (reply, _) = gatewayClient.chat(
            modelId = chosenModel,
            messages = messages,
            temperature = 0.65,
            maxTokens = 2500,
        )
        emit(reply)
    }

    override suspend fun generateExam(
        country: String,
        curriculum: String,
        stage: String,
        grade: String,
        subject: String,
        unitOrLesson: String,
        questionCount: Int,
        totalScore: Double,
        durationMinutes: Int,
        difficulty: String,
        selectedTypes: List<String>,
        learningObjectives: String,
        offlineOnly: Boolean,
        allowCloudFallback: Boolean,
        gatewayModelId: String,
        questionLanguage: String,
        numeralStyle: String,
        templateBlueprint: String,
        templateHeader: String,
        templateSampleText: String,
    ): GeneratedExamResult {
        val langEnum = QuestionLanguage.fromCode(questionLanguage)
        val numEnum = NumeralStyle.fromCode(numeralStyle)
        val langNumInstruction = NumeralFormatter.buildLanguageAndNumeralPromptInstruction(langEnum, numEnum)

        val templateSection = buildFewShotTemplateSection(
            templateHeader = templateHeader,
            templateBlueprint = templateBlueprint,
            templateSampleText = templateSampleText,
        )

        val prompt = """
            أنشئ ورقة امتحان أكاديمية احترافية وفق المعطيات التالية بدقة تامة:
            - الدولة والمنهاج: $country - $curriculum
            - المرحلة والصف: $stage - $grade
            - المادة: $subject
            - الوحدة / الدرس: $unitOrLesson
            - عدد الأسئلة: $questionCount
            - الدرجة الكلية: $totalScore (وزّع الدرجات بدقة ليكون مجموع points يساوي $totalScore)
            - مدة الامتحان: $durationMinutes دقيقة
            - مستوى الصعوبة: $difficulty
            - أنواع الأسئلة المطلوبة: ${selectedTypes.joinToString("، ")}
            - أهداف التعلم: ${learningObjectives.ifBlank { "قياس الفهم والتطبيق والتحليل" }}
            $langNumInstruction
            $templateSection
            - تأكد من عدم تكرار الأسئلة، وتقديم إجابة نموذجية دقيقة وسلّم تصحيح واضح لكل سؤال.
            - لا تخترع أرقام صفحات رسمية غير مزوّدة.

            أعد النتيجة بصيغة JSON صالحة فقط بدون أي نص أو Markdown خارج كائن JSON بالشكل التالي تماماً:
            {"title":"...","instructions":"...","questions":[{"number":1,"type":"...","text":"...","options":["...","...","...","..."],"correctAnswer":"...","rubric":"...","points":5.0}]}
        """.trimIndent()

        // 1. LOCAL-FIRST
        val activeLocal = dao.getActiveLocalModel()
        if (activeLocal != null && activeLocal.localFilePath.isNotBlank() && java.io.File(activeLocal.localFilePath).exists()) {
            try {
                val localCfg = activeLocalConfig()
                val wrappedPrompt = LocalModelPromptBuilder.wrapExamPrompt(localCfg, prompt)
                val raw = localLlmRunner.generateOnce(activeLocal.localFilePath, wrappedPrompt, localCfg)
                val extracted = extractJsonObject(raw)
                if (extracted != null) {
                    return parseExamJson(extracted, subject, grade, selectedTypes, totalScore, questionCount, numEnum)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Local LLM exam generation failed; checking Cloud Server: ${e.message}")
                if (offlineOnly || !allowCloudFallback || !gatewayClient.isNetworkAvailable()) {
                    throw e
                }
            }
        }

        // 2. CLOUDFLARE SMART AI SERVER
        if (offlineOnly || !allowCloudFallback) {
            throw IllegalStateException(
                "الوضع المحلي فقط مفعّل ولا يوجد نموذج محلي نشط. فعّل الذكاء السحابي أو ابنِ الامتحان من بنك الأسئلة."
            )
        }
        val chosenModel = gatewayModelId.ifBlank { MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID }
        val (rawReply, _) = gatewayClient.chat(
            modelId = chosenModel,
            messages = listOf(
                "system" to "أنت مصمم امتحانات أكاديمية خبير. أعد دائماً JSON صالح فقط مطابق تماماً للمخطط المطلوب. عند وجود قالب مرفوع من المدرس، قلّد أسلوبه وترتيبه وصياغته بحرفية تامة.",
                "user" to prompt,
            ),
            temperature = 0.45,
            maxTokens = 4096,
            responseFormatJson = true,
        )
        val jsonObj = extractJsonObject(rawReply)
            ?: throw IllegalStateException("أعاد خادم التطبيق نصاً غير قابل للقراءة كـ JSON عند توليد الامتحان.")
        return parseExamJson(jsonObj, subject, grade, selectedTypes, totalScore, questionCount, numEnum)
    }

    override suspend fun extractReferenceAnswerKey(
        textInput: String,
        bitmaps: List<Bitmap>,
        examTitle: String,
        maxScore: Double,
        ocrModelId: String,
        chatModelId: String,
    ): List<ReferenceAnswerItem> {
        val combinedText = buildString {
            if (textInput.isNotBlank()) {
                appendLine(textInput.trim())
            }
            if (bitmaps.isNotEmpty()) {
                val chosenOcr = ocrModelId.ifBlank { MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID }
                val ocrPrompt = """
                    أنت قارئ نماذج امتحانات وحلول رسمية عالية الدقة.
                    استخرج من هذه الصورة كامل الأسئلة والحلول النموذجية المرجعية وتوزيع العلامات إن وجد، بالترتيب وبدون اختصار أو اختلاق.
                """.trimIndent()
                bitmaps.take(4).forEachIndexed { idx, bmp ->
                    val (ocrText, _) = gatewayClient.ocrWithVision(
                        bitmap = bmp,
                        promptText = ocrPrompt,
                        modelId = chosenOcr,
                        temperature = 0.0,
                        maxTokens = 2500,
                    )
                    if (ocrText.isNotBlank()) {
                        appendLine("--- صفحة المرجع ${idx + 1} ---")
                        appendLine(ocrText.trim())
                    }
                }
            }
        }.trim()

        if (combinedText.isBlank()) {
            throw IllegalStateException("لم يُعثر على نص أو صور للامتحان المرجعي وحله النموذجي.")
        }

        val structuringPrompt = """
            حلل نص الامتحان الرسمي وحله النموذجي التالي للامتحان «$examTitle» (الدرجة العظمى الكلية: $maxScore):

            [النص المرجعي والحل النموذجي]
            ${combinedText.take(9000)}

            حوّل كل سؤال وحله الرسمي إلى مصفوفة JSON منظمة بدقة:
            - questionNumber: رقم السؤال (1، 2، 3...)
            - questionSummary: نص السؤال أو ملخصه الواضح
            - officialAnswer: الحل النموذجي الدقيق المعتمد من المدرس
            - rubric: شروط توزيع العلامة والخطوات المطلوبة لنيل الدرجة الكاملة
            - maxPoints: العلامة العظمى للسؤال (تأكد أن مجموعها منطقي ومتوافق مع $maxScore)

            أعد كائن JSON فقط بالشكل التالي:
            {"items":[{"questionNumber":1,"questionSummary":"...","officialAnswer":"...","rubric":"...","maxPoints":5.0}]}
        """.trimIndent()

        val chosenChat = chatModelId.ifBlank { MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID }
        val (reply, _) = gatewayClient.chat(
            modelId = chosenChat,
            messages = listOf(
                "system" to "أنت منسق حلول امتحانات رسمية. أعد JSON صالحاً فقط.",
                "user" to structuringPrompt,
            ),
            temperature = 0.1,
            maxTokens = 3200,
            responseFormatJson = true,
        )
        val parsed = parseReferenceAnswerKeyJson(reply, maxScore)
        if (parsed.isEmpty()) {
            throw IllegalStateException("تعذر استخراج أسئلة منظمة من الحل النموذجي المرفق.")
        }
        return parsed
    }

    override suspend fun gradePaper(
        paperBitmap: Bitmap,
        examTitle: String,
        answerKey: String,
        maxScore: Double,
        allowAlternativePhrasing: Boolean,
        ocrModelId: String,
        chatModelId: String,
    ): AiGradingResult {
        val chosenOcr = ocrModelId.ifBlank { MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID }
        val chosenChat = chatModelId.ifBlank { MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID }

        // PASS 1: Faithful Cloud Vision Transcription (OCR only, no guessing)
        val ocrPrompt = """
            أنت محرك OCR دقيق مخصص لقراءة أوراق إجابات الطلاب (مطبوعة أو بخط اليد) للامتحان: «$examTitle».
            استخرج جميع إجابات الطالب حرفياً مع أرقام الأسئلة كما تظهر في الورقة.
            - إذا كانت هناك كلمة أو رقم غير واضح، اكتب بجانبه [غير واضح].
            - إذا كان السؤال متروكاً فارغاً اكتب [إجابة مفقودة / فارغ].
            أخرج النص المستخرج الكامل مرتباً حسب الأسئلة بدون تعليقات إضافية.
        """.trimIndent()

        val (studentTranscript, _) = gatewayClient.ocrWithVision(
            bitmap = paperBitmap,
            promptText = ocrPrompt,
            modelId = chosenOcr,
            temperature = 0.0,
            maxTokens = 2600,
        )

        // PASS 2: Strict Side-by-Side Comparison against Reference Official Answer Key
        val comparisonPrompt = """
            أنت مدقق تصحيح امتحانات أكاديمي دقيق. قارن بدقة تامة إجابات الطالب المستخرجة أدناه مع الامتحان والحل النموذجي الرسمي المرفق سؤالاً بسؤال:

            - عنوان الامتحان: $examTitle
            - العلامة العظمى الكلية: $maxScore
            - قبول الصياغة البديلة الصحيحة علمياً: ${if (allowAlternativePhrasing) "نعم، اقبل الصياغة المكافئة علمياً ومنطوقياً ولا تحسم عليها." else "التزم بالحل النموذجي الحرفي بدقة."}

            [نموذج الامتحان والحل الرسمي وسلّم العلامات]
            ${answerKey.ifBlank { "لم يزوّد المدرس نموذج حل مرجعي محدد؛ قيّم صحة الإجابات علمياً واقترح توزيعاً عادلاً مع تفعيل المراجعة البشرية." }}

            [إجابات الطالب المستخرجة من ورقته (OCR)]
            ${studentTranscript.take(6500)}

            قواعد المقارنة الإلزامية:
            1) قارن كل سؤال على حدة:
               - "CORRECT": إجابة الطالب مطابقة تماماً للحل النموذجي أو صحيحة بالكامل.
               - "PARTIAL": جزء من الخطوات أو الفكرة صحيح وجزء ناقص/خاطئ (امنح درجة جزئية عادلة).
               - "INCORRECT": الإجابة مخالفة علمياً أو رقمياً للحل النموذجي.
               - "MISSING": لم يجب الطالب عن هذا السؤال.
            2) أعد overallConfidencePercent واقعياً للخط اليدوي (بين 55 و 95).
            3) ضع needsTeacherReview = true لأي خط غير واضح أو إجابة جزئية.

            أعد كائن JSON صالحاً فقط بالشكل التالي:
            {
              "fullExtractedText": "...",
              "overallConfidencePercent": 84,
              "totalSuggestedScore": 16.5,
              "missingAnswersSummary": "...",
              "errorHighlights": "...",
              "alternativeAnswerNote": "...",
              "items": [
                {
                  "questionNumber": 1,
                  "officialAnswerSummary": "...",
                  "extractedAnswer": "...",
                  "matchStatus": "CORRECT",
                  "suggestedPoints": 5.0,
                  "maxPoints": 5.0,
                  "confidencePercent": 88,
                  "feedback": "...",
                  "needsTeacherReview": false
                }
              ]
            }
        """.trimIndent()

        val (comparisonRaw, _) = gatewayClient.chat(
            modelId = chosenChat,
            messages = listOf(
                "system" to "أنت مدقق امتحانات موضوعي تقارن إجابات الطلاب بالحل الرسمي وتعيد JSON صالحاً فقط.",
                "user" to comparisonPrompt,
            ),
            temperature = 0.1,
            maxTokens = 3600,
            responseFormatJson = true,
        )

        return parseComparisonGradingJson(
            rawReply = comparisonRaw,
            fallbackTranscript = studentTranscript,
            maxScore = maxScore,
        )
    }

    override suspend fun scanDocumentOcr(
        documentBitmap: Bitmap,
        scanModeLabel: String,
        ocrModelId: String,
    ): DocumentOcrResult {
        val start = System.currentTimeMillis()
        val chosenOcr = ocrModelId.ifBlank { MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID }
        val ocrPrompt = """
            أنت محرك OCR احترافي فائق الدقة للمناهج والكتب والمستندات التعليمية (Smart Vision OCR).
            نوع المستند المطلوب مسحه: $scanModeLabel

            التعليمات الصارمة:
            1) استخرج جميع النصوص العربية والإنجليزية والأرقام والمعادلات والفقرات بدقة تامة كما وردت في الصورة دون اختلاق أو زيادة.
            2) حافظ على العناوين والتعداد النقطي والترتيب المنطقي للأسئلة أو الجداول باستخدام فواصل واضحة.
            3) إذا كانت هناك كلمة غير واضحة جزئياً فضع بجانبها [غير واضحة] ولا تخمّن أرقام صفحات غير ظاهرة.
            4) أخرج النص المستخرج مباشرة ومنظماً وجاهزاً للنسخ والطباعة.
        """.trimIndent()

        val (text, modelUsed) = gatewayClient.ocrWithVision(
            bitmap = documentBitmap,
            promptText = ocrPrompt,
            modelId = chosenOcr,
            temperature = 0.0,
            maxTokens = 2600,
        )
        return DocumentOcrResult(
            extractedText = text,
            modelUsed = modelUsed,
            latencyMs = System.currentTimeMillis() - start,
        )
    }

    override suspend fun learnTemplateFromSample(
        sampleText: String?,
        sampleBitmaps: List<Bitmap>,
        fileName: String,
        ocrModelId: String,
        chatModelId: String,
    ): LearnedTemplateBlueprint {
        var usedVision = false
        val chosenOcr = ocrModelId.ifBlank { MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID }
        val chosenChat = chatModelId.ifBlank { MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID }

        val combinedText = buildString {
            if (!sampleText.isNullOrBlank()) {
                appendLine(sampleText.trim())
            }
            if (sampleBitmaps.isNotEmpty() && gatewayClient.isNetworkAvailable()) {
                usedVision = true
                val ocrPrompt = """
                    افحص صورة نموذج الامتحان المرفقة واستخرج ما يلي بدقة تامة:
                    1) النص الكامل الظاهر في النموذج (الترويسة، التعليمات، صيغ الأسئلة، تقسيم الأقسام، توزيع الدرجات، التذييل).
                    2) وصف دقيق لتنسيق الورقة: لغة الأسئلة، نوع الأرقام (1 2 3 أم ١ ٢ ٣)، أسلوب الترقيم (س1 / أولاً / Q1).
                """.trimIndent()
                sampleBitmaps.take(4).forEachIndexed { idx, bmp ->
                    val (ocrReply, _) = gatewayClient.ocrWithVision(
                        bitmap = bmp,
                        promptText = ocrPrompt,
                        modelId = chosenOcr,
                        temperature = 0.0,
                        maxTokens = 2400,
                    )
                    if (ocrReply.isNotBlank()) {
                        appendLine("--- صفحة ${idx + 1} ---")
                        appendLine(ocrReply.trim())
                    }
                }
            }
        }.trim()

        if (combinedText.isBlank()) {
            throw IllegalStateException("النموذج المرفوع فارغ أو تعذر استخراج نصه.")
        }

        val analysisPrompt = """
            أنت خبير تحليل قوالب الامتحانات العالمية. حلل النموذج التالي (الملف: $fileName) ليستطيع الذكاء الاصطناعي استنساخ أسلوبه وهيكله وترقيمه بدقة متناهية:

            [نص النموذج المستخرج]
            ${combinedText.take(7500)}

            أعد كائن JSON فقط بالحقول التالية:
            {
              "suggestedName": "...",
              "category": "وزاري أو جامعي أو لغات أو علمي أو مخصص",
              "questionLanguage": "AR أو EN أو FR أو BILINGUAL",
              "numeralStyle": "WESTERN أو EASTERN_ARABIC",
              "headerStructure": "شكل الترويسة وحقول اسم الطالب/الشعبة/الدرجة/الزمن",
              "footerStructure": "التذييل إن وجد",
              "blueprintPrompt": "وصف تفصيلي لتنسيق الأقسام، صياغة رأس السؤال، توزيع العلامات، وشكل الترقيم الواجب تقليده حرفياً",
              "detectedQuestionTypesCsv": "أنواع الأسئلة مفصولة بفاصلة"
            }
        """.trimIndent()

        val analyzedJson = try {
            if (gatewayClient.isNetworkAvailable()) {
                val (reply, _) = gatewayClient.chat(
                    modelId = chosenChat,
                    messages = listOf(
                        "system" to "أنت محلل هياكل امتحانات. أعد JSON صالحاً فقط.",
                        "user" to analysisPrompt,
                    ),
                    temperature = 0.2,
                    maxTokens = 2000,
                    responseFormatJson = true,
                )
                extractJsonObject(reply)
            } else null
        } catch (e: Exception) {
            Log.w(TAG, "Cloud template structuring failed, falling back to local heuristic: ${e.message}")
            null
        }

        if (analyzedJson != null) {
            return LearnedTemplateBlueprint(
                suggestedName = analyzedJson.optString("suggestedName").ifBlank { "قالب مستخلص: ${fileName.substringBeforeLast('.')}" },
                category = analyzedJson.optString("category").ifBlank { "قالب مخصص" },
                questionLanguage = QuestionLanguage.fromCode(analyzedJson.optString("questionLanguage", "AR")).code,
                numeralStyle = NumeralStyle.fromCode(analyzedJson.optString("numeralStyle", "WESTERN")).code,
                headerStructure = analyzedJson.optString("headerStructure", ""),
                footerStructure = analyzedJson.optString("footerStructure", ""),
                blueprintPrompt = analyzedJson.optString("blueprintPrompt").ifBlank { "تقليد هيكل وصياغة النموذج المرجعي: ${combinedText.take(500)}" },
                detectedQuestionTypesCsv = analyzedJson.optString("detectedQuestionTypesCsv", "اختيار من متعدد,أسئلة قصيرة"),
                extractedSampleText = combinedText.take(7500),
                usedVisionOcr = usedVision,
            )
        }

        return buildHeuristicTemplateBlueprint(fileName, combinedText, usedVision)
    }

    override suspend fun extractQuestionsFromPage(
        pageNumber: Int,
        pageBitmap: Bitmap?,
        cachedPageText: String?,
        subject: String,
        gradeLevel: String,
        focusIdeas: String,
        questionTypes: List<String>,
        questionLanguage: String,
        numeralStyle: String,
        questionCount: Int,
        ocrModelId: String,
        chatModelId: String,
    ): PageExtractionResult {
        val chosenOcr = ocrModelId.ifBlank { MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID }
        val chosenChat = chatModelId.ifBlank { MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID }

        val pageContent = if (!cachedPageText.isNullOrBlank()) {
            cachedPageText
        } else {
            val bmp = pageBitmap ?: throw IllegalStateException("لا توجد صورة أو نص لصفحة رقم $pageNumber")
            val ocrPrompt = """
                افحص صفحة الكتاب التعليمي المرفقة (صفحة $pageNumber) بدقة متناهية للمادة: $subject ($gradeLevel).
                1) استخرج جميع النصوص، الفقرات، التعاريف، القوانين، المعادلات، والأمثلة كما وردت دون تأليف.
                2) إذا كانت الصفحة تحتوي على رسومات أو صور توضيحية أو منحنيات بيانية أو أشكال هندسية أو جداول، صف محتوى كل رسمة بدقة علمية ضمن قسم [وصف الرسومات والأشكال].
            """.trimIndent()
            val (ocrText, _) = gatewayClient.ocrWithVision(
                bitmap = bmp,
                promptText = ocrPrompt,
                modelId = chosenOcr,
                temperature = 0.0,
                maxTokens = 2500,
            )
            ocrText
        }

        if (pageContent.isBlank()) {
            throw IllegalStateException("تعذر استخراج محتوى من الصفحة $pageNumber")
        }

        val langEnum = QuestionLanguage.fromCode(questionLanguage)
        val numEnum = NumeralStyle.fromCode(numeralStyle)
        val langNumRule = NumeralFormatter.buildLanguageAndNumeralPromptInstruction(langEnum, numEnum)
        val typesStr = questionTypes.ifEmpty { listOf("أتمتة (اختيار من متعدد)", "كتابية") }.joinToString("، ")
        val focusStr = focusIdeas.ifBlank { "أهم المفاهيم والأفكار العلمية الواردة في هذه الصفحة حصراً" }

        val extractPrompt = """
            أنت خبير تربوي متخصص في استخراج الأسئلة الامتحانية الدقيقة من صفحات الكتب المدرسية والجامعية.
            اعتمد حصراً على محتوى صفحة رقم ($pageNumber) المرفق أدناه ولا تضف معلومات من خارج هذه الصفحة:

            - المادة والصف: $subject - $gradeLevel
            - الأفكار المطلوب التركيز عليها في هذه الصفحة: $focusStr
            - أنواع الأسئلة المطلوبة: $typesStr
            - عدد الأسئلة المطلوب استخراجها من هذه الصفحة: $questionCount
            $langNumRule

            [محتوى صفحة $pageNumber والرسومات المستخرجة منها]
            ${pageContent.take(6500)}

            أعد JSON فقط بالشكل التالي:
            {"questions":[{"focusIdea":"...","type":"...","text":"...","options":["..."],"correctAnswer":"...","rubric":"...","points":2.0,"hasDiagramContext":false}]}
        """.trimIndent()

        val (reply, _) = gatewayClient.chat(
            modelId = chosenChat,
            messages = listOf(
                "system" to "أنت مستخرج أسئلة دقيقة من الكتب. أعد JSON صالحاً فقط.",
                "user" to extractPrompt,
            ),
            temperature = 0.35,
            maxTokens = 3200,
            responseFormatJson = true,
        )
        val root = extractJsonObject(reply)
            ?: throw IllegalStateException("أعاد الخادم السحابي تنسيقاً غير صالح لأسئلة الصفحة $pageNumber.")

        val arr = root.optJSONArray("questions") ?: JSONArray()
        val parsed = (0 until arr.length()).mapNotNull { idx ->
            val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
            val qText = NumeralFormatter.format(obj.optString("text").trim(), numEnum)
            if (qText.isBlank()) return@mapNotNull null
            val optsArr = obj.optJSONArray("options") ?: JSONArray()
            val opts = (0 until optsArr.length()).mapNotNull { oIdx ->
                NumeralFormatter.format(optsArr.optString(oIdx).trim(), numEnum).takeIf { it.isNotBlank() }
            }
            ExtractedBookQuestion(
                tempId = "p${pageNumber}_${System.nanoTime()}_$idx",
                pageNumber = pageNumber,
                focusIdea = obj.optString("focusIdea").ifBlank { focusIdeas.ifBlank { "مفهوم صفحة $pageNumber" } },
                type = obj.optString("type").ifBlank { questionTypes.firstOrNull() ?: "أسئلة كتابية" },
                text = qText,
                options = opts,
                correctAnswer = NumeralFormatter.format(obj.optString("correctAnswer").trim(), numEnum),
                rubric = NumeralFormatter.format(obj.optString("rubric").trim(), numEnum),
                points = obj.optDouble("points", 2.0).coerceAtLeast(0.5),
                hasDiagramContext = obj.optBoolean("hasDiagramContext", false),
            )
        }

        return PageExtractionResult(
            pageNumber = pageNumber,
            extractedPageText = pageContent,
            questions = parsed,
        )
    }

    private fun buildHeuristicTemplateBlueprint(
        fileName: String,
        text: String,
        usedVision: Boolean,
    ): LearnedTemplateBlueprint {
        val easternCount = text.count { it in '٠'..'٩' }
        val westernCount = text.count { it in '0'..'9' }
        val arabicCharCount = text.count { it in '\u0600'..'\u06FF' }
        val latinCharCount = text.count { it in 'a'..'z' || it in 'A'..'Z' }

        val numeralStyle = if (easternCount > westernCount) NumeralStyle.EASTERN_ARABIC.code else NumeralStyle.WESTERN.code
        val lang = when {
            arabicCharCount > 30 && latinCharCount > 80 -> QuestionLanguage.BILINGUAL.code
            latinCharCount > arabicCharCount * 2 -> QuestionLanguage.EN.code
            else -> QuestionLanguage.AR.code
        }
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        val headerGuess = lines.take(2).joinToString(" • ")
        val footerGuess = lines.lastOrNull()?.takeIf { it.length < 90 }.orEmpty()

        return LearnedTemplateBlueprint(
            suggestedName = "قالب مستخلص: ${fileName.substringBeforeLast('.')}",
            category = "قالب مستورد",
            questionLanguage = lang,
            numeralStyle = numeralStyle,
            headerStructure = headerGuess,
            footerStructure = footerGuess,
            blueprintPrompt = "محاكاة هيكل وتنسيق النموذج المرجعي المستخلص (${lines.size} سطر): اتبع نفس تقسيم الترويسة، ترقيم الأسئلة، وطريقة عرض الدرجات.",
            detectedQuestionTypesCsv = "اختيار من متعدد,أسئلة قصيرة",
            extractedSampleText = text.take(7500),
            usedVisionOcr = usedVision,
        )
    }

    private fun parseExamJson(
        root: JSONObject,
        subject: String,
        grade: String,
        selectedTypes: List<String>,
        totalScore: Double,
        questionCount: Int,
        numeralStyle: NumeralStyle = NumeralStyle.WESTERN,
    ): GeneratedExamResult {
        val title = NumeralFormatter.format(root.optString("title", "امتحان $subject - $grade"), numeralStyle)
        val instructions = NumeralFormatter.format(root.optString("instructions", "أجب عن جميع الأسئلة بوضوح ودقة."), numeralStyle)
        val arr = root.optJSONArray("questions") ?: JSONArray()
        val questions = (0 until arr.length()).map { i ->
            val q = arr.getJSONObject(i)
            val optsArr = q.optJSONArray("options") ?: JSONArray()
            val opts = (0 until optsArr.length()).map { idx ->
                NumeralFormatter.format(optsArr.getString(idx), numeralStyle)
            }
            GeneratedExamQuestion(
                number = q.optInt("number", i + 1),
                type = q.optString("type", selectedTypes.firstOrNull() ?: "اختيار من متعدد"),
                text = NumeralFormatter.format(q.optString("text", ""), numeralStyle),
                options = opts,
                correctAnswer = NumeralFormatter.format(q.optString("correctAnswer", ""), numeralStyle),
                rubric = NumeralFormatter.format(q.optString("rubric", ""), numeralStyle),
                points = q.optDouble("points", totalScore / questionCount.coerceAtLeast(1)),
            )
        }
        return GeneratedExamResult(title = title, instructions = instructions, questions = questions)
    }

    private fun buildHonestOfflineTemplate(taskCategory: String, prompt: String): String {
        return """
            [الوضع المحلي دون إنترنت — قالب هيكلي جاهز للتعديل]

            ملاحظة مهمة: لا يتوفر حالياً اتصال بالإنترنت أو لم يتم تفعيل نموذج محلي على الجهاز. تم تجهيز هيكل عمل محلي سريع لتعبئته مباشرة:

            • المهمة: $taskCategory
            • الموضوع: $prompt

            1) الأهداف السلوكية والتعليمية (5 دقائق):
               - أن يتعرف الطالب على المفهوم الأساسي للدرس.
               - أن يطبق الطالب المهارة على مثالين متدرجين.
            2) التمهيد والمتطلبات السابقة (5 دقائق):
               - مراجعة سريعة للدرس السابق بسؤالين شفهيين.
            3) مراحل الشرح والأنشطة الصفية (20 دقيقة):
               - عرض الفكرة المحورية + مثال محلول + نشاط تعاوني قصير.
            4) التقويم التكويني والختامي (10 دقائق):
               - سؤال تحقق من الفهم + تمرين تطبيقي فردي.
            5) الواجب المنزلي (5 دقائق):
               - تعيين تمارين متدرجة من الكتاب المعتمد.

            عند توفر الإنترنت، يعمل المحرك مباشرة عبر خادم مُعلِّم الذكي السحابي.
        """.trimIndent()
    }

    companion object {
        fun buildFewShotTemplateSection(
            templateHeader: String,
            templateBlueprint: String,
            templateSampleText: String,
        ): String {
            if (templateBlueprint.isBlank() && templateHeader.isBlank() && templateSampleText.isBlank()) {
                return ""
            }
            return buildString {
                appendLine("- قالب الامتحان المطلوب تقليد أسلوبه وهيكله بدقة تامة (Few-Shot Exemplar):")
                if (templateHeader.isNotBlank()) {
                    appendLine("  * الترويسة المرجعية: $templateHeader")
                }
                if (templateBlueprint.isNotBlank()) {
                    appendLine("  * مخطط الأسلوب والهيكل: $templateBlueprint")
                }
                if (templateSampleText.isNotBlank()) {
                    appendLine("  * نموذج مرجعي حرفي مرفوع من المدرس (يجب محاكاة نفس تقسيم الأقسام، صياغة الأسئلة، الترقيم، وطريقة توزيع الدرجات):")
                    appendLine("    \"\"\"")
                    appendLine(templateSampleText.take(3600))
                    appendLine("    \"\"\"")
                }
            }.trimEnd()
        }

        fun extractJsonObject(raw: String): JSONObject? {
            val cleaned = raw
                .replace("```json", "", ignoreCase = true)
                .replace("```", "")
                .trim()
            val start = cleaned.indexOf('{')
            val end = cleaned.lastIndexOf('}')
            if (start < 0 || end <= start) return null
            return try {
                JSONObject(cleaned.substring(start, end + 1))
            } catch (_: Exception) {
                null
            }
        }

        fun parseReferenceAnswerKeyJson(rawReply: String, maxScore: Double): List<ReferenceAnswerItem> {
            val root = extractJsonObject(rawReply) ?: return emptyList()
            val arr = root.optJSONArray("items") ?: root.optJSONArray("questions") ?: return emptyList()
            val list = (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val summary = obj.optString("questionSummary").ifBlank { obj.optString("question", "") }.trim()
                val official = obj.optString("officialAnswer").ifBlank { obj.optString("answer", "") }.trim()
                if (summary.isBlank() && official.isBlank()) return@mapNotNull null
                ReferenceAnswerItem(
                    questionNumber = obj.optInt("questionNumber", idx + 1),
                    questionSummary = summary,
                    officialAnswer = official,
                    rubric = obj.optString("rubric", "").trim(),
                    maxPoints = obj.optDouble("maxPoints", maxScore / arr.length().coerceAtLeast(1)).coerceAtLeast(0.5),
                )
            }
            return list
        }

        fun parseComparisonGradingJson(
            rawReply: String,
            fallbackTranscript: String,
            maxScore: Double,
        ): AiGradingResult {
            val root = extractJsonObject(rawReply) ?: JSONObject().apply {
                put("fullExtractedText", fallbackTranscript)
                put("overallConfidencePercent", 70)
                put("totalSuggestedScore", 0.0)
                put("missingAnswersSummary", "تعذر تحليل JSON، يرجى المراجعة اليدوية")
                put("items", JSONArray())
            }
            val itemsArr = root.optJSONArray("items") ?: JSONArray()
            val items = (0 until itemsArr.length()).map { i ->
                val obj = itemsArr.getJSONObject(i)
                val rawStatus = obj.optString("matchStatus", "PARTIAL").uppercase()
                val safeStatus = if (rawStatus in setOf("CORRECT", "PARTIAL", "INCORRECT", "MISSING")) rawStatus else "PARTIAL"
                GradedQuestionItem(
                    questionNumber = obj.optInt("questionNumber", i + 1),
                    extractedAnswer = obj.optString("extractedAnswer", ""),
                    officialAnswerSummary = obj.optString("officialAnswerSummary", ""),
                    matchStatus = safeStatus,
                    suggestedPoints = obj.optDouble("suggestedPoints", 0.0).coerceAtLeast(0.0),
                    maxPoints = obj.optDouble("maxPoints", 0.0).coerceAtLeast(0.0),
                    confidencePercent = obj.optInt("confidencePercent", 75).coerceIn(0, 98),
                    feedback = obj.optString("feedback", ""),
                    needsTeacherReview = obj.optBoolean("needsTeacherReview", safeStatus != "CORRECT"),
                )
            }
            val computedSum = items.sumOf { it.suggestedPoints }
            val suggestedTotal = root.optDouble("totalSuggestedScore", computedSum)
                .coerceIn(0.0, maxScore.coerceAtLeast(0.0))

            return AiGradingResult(
                fullExtractedText = root.optString("fullExtractedText", "").ifBlank { fallbackTranscript },
                overallConfidencePercent = root.optInt("overallConfidencePercent", 78).coerceIn(0, 98),
                totalSuggestedScore = suggestedTotal,
                maxScore = maxScore,
                missingAnswersSummary = root.optString("missingAnswersSummary", "لا توجد أسئلة ناقصة مرصودة"),
                errorHighlights = root.optString("errorHighlights", ""),
                alternativeAnswerNote = root.optString("alternativeAnswerNote", ""),
                items = items,
            )
        }
    }
}
