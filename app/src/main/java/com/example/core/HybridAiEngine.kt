package com.example.core

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.util.Log
import com.example.database.MoallemDao
import kotlinx.coroutines.flow.Flow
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

data class GradedQuestionItem(
    val questionNumber: Int,
    val extractedAnswer: String,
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
    ): GeneratedExamResult

    suspend fun gradePaper(
        paperBitmap: Bitmap,
        examTitle: String,
        answerKey: String,
        maxScore: Double,
        allowAlternativePhrasing: Boolean,
        ocrModelId: String = MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID,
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
    private val firebaseAiClient: FirebaseAiLogicClient = FirebaseAiLogicClient(),
) : AiProvider {

    private val chatSystemPrompt = """
        أنت «مُعلِّم PRO»، مساعد تعليمي احترافي للمدرسين والمعلمات في جميع المراحل (الابتدائية، الإعدادية، الثانوية، المهنية، الجامعية).
        - أجب باللغة التي يكتب بها المدرس (العربية الفصحى التربوية الواضحة أو الإنجليزية).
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
                "متوافق مع النماذج المحلية + Groq AI Gateway"
            totalRamGb >= 4.0 && freeStorageGb >= 2.0 ->
                "متوافق مع القوالب المحلية + Groq AI Gateway"
            else ->
                "يُوصى بمحرك Groq AI Gateway + القوالب المحلية"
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
            val localPrompt = buildString {
                appendLine("أنت مُعلِّم PRO، مساعد تعليمي محلي يعمل بدون إنترنت للمدرسين.")
                if (systemContext.isNotBlank()) appendLine("السياق: $systemContext")
                appendLine("المهمة: $taskCategory")
                history.takeLast(6).forEach { (r, txt) ->
                    appendLine("${if (r == "user") "المدرس" else "المساعد"}: ${txt.take(400)}")
                }
                appendLine("طلب المدرس: $userPrompt")
                append("الإجابة المنظمة:")
            }
            try {
                var produced = ""
                localLlmRunner.streamGenerate(activeLocal.localFilePath, localPrompt).collect { partial ->
                    produced = partial
                    emit(partial)
                }
                if (produced.isNotBlank()) {
                    emit("$produced\n\n— تمت الإجابة محلياً على جهازك بواسطة: ${activeLocal.name}")
                    return@flow
                }
            } catch (e: Exception) {
                Log.w(TAG, "Local LLM failed; evaluating MAMO AI Gateway: ${e.message}")
                if (offlineOnly || !allowCloudFallback || !gatewayClient.isNetworkAvailable()) {
                    throw e
                }
            }
        }

        // 2. CLOUD CHAT: Always honor the model selected in Groq Model Center.
        // Do not route this chat path through Firebase AI Logic / Gemini.
        if (offlineOnly || !allowCloudFallback) {
            emit(buildHonestOfflineTemplate(taskCategory, userPrompt))
            return@flow
        }

        if (!gatewayClient.isNetworkAvailable()) {
            throw GatewayCallException(
                message = "لا يوجد اتصال بالإنترنت للوصول إلى خادم Groq. تحقق من الشبكة ثم أعد المحاولة.",
                failedModelId = gatewayModelId,
                suggestedModelId = null,
            )
        }

        val fullSystem = buildString {
            appendLine(chatSystemPrompt)
            if (systemContext.isNotBlank()) appendLine("سياق المدرس والمنهاج: $systemContext")
            append("نوع المهمة المطلوبة: $taskCategory")
        }
        val messages = buildList {
            add("system" to fullSystem)
            history.takeLast(20).forEach { (role, content) ->
                add((if (role == "model" || role == "assistant") "assistant" else "user") to content)
            }
            add("user" to userPrompt)
        }

        val (reply, actualModel) = gatewayClient.chat(
            modelId = gatewayModelId,
            messages = messages,
        )
        Log.i(TAG, "MAMO AI chat completed via Groq model: $actualModel")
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
    ): GeneratedExamResult {
        val langEnum = QuestionLanguage.fromCode(questionLanguage)
        val numEnum = NumeralStyle.fromCode(numeralStyle)
        val langNumInstruction = NumeralFormatter.buildLanguageAndNumeralPromptInstruction(langEnum, numEnum)
        val templateSection = if (templateBlueprint.isNotBlank() || templateHeader.isNotBlank()) {
            """
            - قالب الامتحان المطلوب تقليد أسلوبه وهيكله بدقة:
              * الترويسة المرجعية: ${templateHeader.ifBlank { "قياسية" }}
              * مخطط الأسلوب والهيكل: $templateBlueprint
            """.trimIndent()
        } else {
            ""
        }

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

        // Use on-device inference only when the user explicitly selects offline-only mode.
        if (offlineOnly || !allowCloudFallback) {
            val activeLocal = dao.getActiveLocalModel()
            if (activeLocal != null && activeLocal.localFilePath.isNotBlank() && java.io.File(activeLocal.localFilePath).exists()) {
                val raw = localLlmRunner.generateOnce(activeLocal.localFilePath, prompt)
                val extracted = extractJsonObject(raw)
                    ?: throw IllegalStateException("لم يُرجع النموذج المحلي JSON صالحاً لإنشاء الامتحان.")
                return parseExamJson(extracted, subject, grade, selectedTypes, totalScore, questionCount, numEnum)
            }
            throw IllegalStateException("الوضع المحلي فقط مفعّل ولا يوجد نموذج محلي نشط. فعّل الذكاء السحابي أو ابنِ الامتحان من بنك الأسئلة.")
        }
        if (!gatewayClient.isNetworkAvailable()) {
            throw GatewayCallException(
                message = "لا يوجد اتصال بالإنترنت للوصول إلى Groq لإنشاء الامتحان.",
                failedModelId = gatewayModelId,
                suggestedModelId = null,
            )
        }
        val (rawJson, actualModel) = gatewayClient.chat(
            modelId = gatewayModelId,
            messages = listOf(
                "system" to "أنت مولّد امتحانات أكاديمية. أخرج JSON صالحاً فقط دون Markdown أو شرح خارجي.",
                "user" to prompt,
            ),
            temperature = 0.2,
            maxTokens = 6000,
        )
        val jsonObj = extractJsonObject(rawJson)
            ?: throw GatewayCallException(
                message = "لم يُرجع نموذج Groq ($actualModel) بنية JSON صالحة للامتحان. أعد المحاولة أو اختر نموذجاً آخر.",
                failedModelId = actualModel.ifBlank { gatewayModelId },
                suggestedModelId = null,
            )
        return parseExamJson(jsonObj, subject, grade, selectedTypes, totalScore, questionCount, numEnum)
    }

    override suspend fun gradePaper(
        paperBitmap: Bitmap,
        examTitle: String,
        answerKey: String,
        maxScore: Double,
        allowAlternativePhrasing: Boolean,
        ocrModelId: String,
    ): AiGradingResult {
        val prompt = """
            أنت مساعد تصحيح أوراق امتحانات وقراءة نصوص OCR للمدرس. افحص صورة ورقة الإجابة المرفقة بدقة:
            - عنوان الامتحان: $examTitle
            - العلامة العظمى الكلية: $maxScore
            - نموذج الإجابة وسلّم التصحيح المرجعي:
            ${answerKey.ifBlank { "لم يحدد المدرس نموذج إجابة تفصيلياً؛ قيّم وضوح وصحة الإجابات علمياً واقترح توزيعاً عادلاً على العلامة العظمى $maxScore مع طلب مراجعة المدرس." }}
            - قبول الصياغة البديلة الصحيحة: ${if (allowAlternativePhrasing) "نعم، لا تعتبر اختلاف الصياغة خطأ طالما المعنى العلمي صحيح." else "التزم بصياغة النموذج بدقة."}
            - ضوابط إلزامية:
              1) استخرج النص المطبوع أو اليدوي بأمانة (OCR) دون اختلاق.
              2) لا تدّعِ دقة قراءة 100% للخط اليدوي (اجعل overallConfidencePercent واقعياً مثلاً بين 55 و94).
              3) حدد أي إجابة غير واضحة أو ناقصة بـ needsTeacherReview = true.
              4) هذه الدرجة مقترحة فقط وتخضع لموافقة المدرس الإلزامية.

            أعد النتيجة بصيغة JSON صالحة فقط بدون أي نص خارج JSON بالشكل:
            {
              "fullExtractedText": "...",
              "overallConfidencePercent": 82,
              "totalSuggestedScore": 15.0,
              "missingAnswersSummary": "...",
              "errorHighlights": "...",
              "alternativeAnswerNote": "...",
              "items": [
                {
                  "questionNumber": 1,
                  "extractedAnswer": "...",
                  "suggestedPoints": 5.0,
                  "maxPoints": 5.0,
                  "confidencePercent": 85,
                  "feedback": "...",
                  "needsTeacherReview": false
                }
              ]
            }
        """.trimIndent()

        if (!gatewayClient.isNetworkAvailable()) {
            throw IllegalStateException("لا يوجد اتصال بالإنترنت لتحليل ورقة الإجابة.")
        }

        val (rawJson, actualModel) = gatewayClient.ocrWithVision(
            bitmap = paperBitmap,
            promptText = "$prompt\n\nأخرج JSON صالحاً فقط دون Markdown.",
            modelId = ocrModelId,
            temperature = 0.1,
            maxTokens = 6000,
        )
        val root = extractJsonObject(rawJson)
            ?: throw GatewayCallException(
                message = "لم يُرجع نموذج Groq Vision ($actualModel) نتيجة تصحيح بصيغة JSON صالحة.",
                failedModelId = actualModel.ifBlank { ocrModelId },
                suggestedModelId = null,
            )

        val itemsArr = root.optJSONArray("items") ?: JSONArray()
        val items = (0 until itemsArr.length()).map { i ->
            val obj = itemsArr.getJSONObject(i)
            GradedQuestionItem(
                questionNumber = obj.optInt("questionNumber", i + 1),
                extractedAnswer = obj.optString("extractedAnswer", ""),
                suggestedPoints = obj.optDouble("suggestedPoints", 0.0),
                maxPoints = obj.optDouble("maxPoints", 0.0),
                confidencePercent = obj.optInt("confidencePercent", 75).coerceIn(0, 98),
                feedback = obj.optString("feedback", ""),
                needsTeacherReview = obj.optBoolean("needsTeacherReview", true),
            )
        }
        val suggestedTotal = root.optDouble("totalSuggestedScore", items.sumOf { it.suggestedPoints })
            .coerceIn(0.0, maxScore)

        return AiGradingResult(
            fullExtractedText = root.optString("fullExtractedText", ""),
            overallConfidencePercent = root.optInt("overallConfidencePercent", 78).coerceIn(0, 98),
            totalSuggestedScore = suggestedTotal,
            maxScore = maxScore,
            missingAnswersSummary = root.optString("missingAnswersSummary", "لا توجد أسئلة ناقصة مرصودة"),
            errorHighlights = root.optString("errorHighlights", ""),
            alternativeAnswerNote = root.optString("alternativeAnswerNote", ""),
            items = items,
        )
    }

    override suspend fun scanDocumentOcr(
        documentBitmap: Bitmap,
        scanModeLabel: String,
        ocrModelId: String,
    ): DocumentOcrResult {
        val start = System.currentTimeMillis()
        val ocrPrompt = """
            أنت محرك OCR احترافي فائق الدقة للمناهج والكتب والمستندات التعليمية (Groq Vision OCR).
            نوع المستند المطلوب مسحه: $scanModeLabel

            التعليمات الصارمة:
            1) استخرج جميع النصوص العربية والإنجليزية والأرقام والمعادلات والفقرات بدقة تامة كما وردت في الصورة دون اختلاق أو زيادة.
            2) حافظ على العناوين والتعداد النقطي والترتيب المنطقي للأسئلة أو الجداول باستخدام فواصل واضحة.
            3) إذا كانت هناك كلمة غير واضحة جزئياً فضع بجانبها [غير واضحة] ولا تخمّن أرقام صفحات غير ظاهرة.
            4) أخرج النص المستخرج مباشرة ومنظماً وجاهزاً للنسخ والطباعة.
        """.trimIndent()

        if (!gatewayClient.isNetworkAvailable()) {
            throw GatewayCallException(
                message = "لا يوجد اتصال بالإنترنت للوصول إلى Groq OCR.",
                failedModelId = ocrModelId,
                suggestedModelId = null,
            )
        }
        val (text, modelUsed) = gatewayClient.ocrWithVision(
            bitmap = documentBitmap,
            promptText = ocrPrompt,
            modelId = ocrModelId,
            temperature = 0.0,
            maxTokens = 6000,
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
        val combinedText = buildString {
            if (!sampleText.isNullOrBlank()) {
                appendLine(sampleText.trim())
            }
            if (sampleBitmaps.isNotEmpty() && gatewayClient.isNetworkAvailable()) {
                usedVision = true
                val ocrPrompt = """
                    افحص صورة نموذج الامتحان المرفقة واستخرج ما يلي بدقة:
                    1) النص الكامل الظاهر في النموذج (الترويسة، التعليمات، صيغ الأسئلة، توزيع الدرجات، التذييل).
                    2) وصف دقيق لتنسيق الورقة: لغة الأسئلة، نوع الأرقام (1 2 3 أم ١ ٢ ٣)، أسلوب الترقيم وتقسيم الأقسام.
                """.trimIndent()
                sampleBitmaps.take(2).forEachIndexed { idx, bmp ->
                    val (ocrReply, _) = gatewayClient.ocrWithVision(
                        bitmap = bmp,
                        promptText = ocrPrompt,
                        modelId = ocrModelId,
                        temperature = 0.0,
                        maxTokens = 5000,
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
            أنت خبير تحليل قوالب الامتحانات. حلل النموذج التعليمي التالي (الملف: $fileName) ليستطيع الذكاء الاصطناعي تقليد أسلوبه وهيكله عند صناعة امتحانات جديدة مطابقة له تماماً:

            [نص النموذج المستخرج]
            ${combinedText.take(6000)}

            استخرج الحقول التالية بدقة:
            - suggestedName: اسم مقترح واضح للقالب
            - category: التصنيف (وزاري / جامعي / لغات / علمي / مخصص)
            - questionLanguage: AR أو EN أو FR أو BILINGUAL
            - numeralStyle: WESTERN أو EASTERN_ARABIC
            - headerStructure: شكل الترويسة ومعلومات الطالب المستنتجة
            - footerStructure: شكل التذييل إن وجد
            - blueprintPrompt: وصف تعليمي تفصيلي لأسلوب تقسيم الأقسام ونوعية الصياغة وتوزيع العلامات والترقيم لتقليده في الامتحانات الجديدة
            - detectedQuestionTypesCsv: أنواع الأسئلة مفصولة بفاصلة
        """.trimIndent()

        val analyzedJson = try {
            if (gatewayClient.isNetworkAvailable()) {
                val (raw, _) = gatewayClient.chat(
                    modelId = chatModelId,
                    messages = listOf(
                        "system" to "أنت محلل قوالب امتحانات. أخرج JSON صالحاً فقط دون Markdown.",
                        "user" to "$analysisPrompt\n\nأخرج JSON فقط بالمفاتيح: suggestedName, category, questionLanguage, numeralStyle, headerStructure, footerStructure, blueprintPrompt, detectedQuestionTypesCsv.",
                    ),
                    temperature = 0.1,
                    maxTokens = 3000,
                )
                extractJsonObject(raw)
            } else null
        } catch (e: Exception) {
            Log.w(TAG, "Groq template analysis failed, falling back to local heuristic: ${e.message}")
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
                extractedSampleText = combinedText.take(6000),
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
        if (!gatewayClient.isNetworkAvailable()) {
            throw GatewayCallException(
                message = "لا يوجد اتصال بالإنترنت للوصول إلى Groq لاستخراج أسئلة الصفحة $pageNumber.",
                failedModelId = chatModelId,
                suggestedModelId = null,
            )
        }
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
                modelId = ocrModelId,
                temperature = 0.0,
                maxTokens = 6000,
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
            - أنواع الأسئلة المطلوبة (بما في ذلك أتمتة / كتابية / أسئلة حول الرسومات والأشكال): $typesStr
            - عدد الأسئلة المطلوب استخراجها من هذه الصفحة: $questionCount
            $langNumRule

            [محتوى صفحة $pageNumber والرسومات المستخرجة منها]
            ${pageContent.take(6500)}
        """.trimIndent()

        val (rawQuestions, actualModel) = gatewayClient.chat(
            modelId = chatModelId,
            messages = listOf(
                "system" to "أنت خبير استخراج أسئلة تعليمية. أخرج JSON صالحاً فقط دون Markdown أو نص خارجي.",
                "user" to "$extractPrompt\n\nأخرج JSON فقط بالمفتاح questions، وكل سؤال يحوي focusIdea,type,text,options,correctAnswer,rubric,points,hasDiagramContext.",
            ),
            temperature = 0.2,
            maxTokens = 6000,
        )
        val root = extractJsonObject(rawQuestions)
            ?: throw GatewayCallException(
                message = "لم يُرجع نموذج Groq ($actualModel) أسئلة بصيغة JSON صالحة للصفحة $pageNumber.",
                failedModelId = actualModel.ifBlank { chatModelId },
                suggestedModelId = null,
            )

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
            extractedSampleText = text.take(6000),
            usedVisionOcr = usedVision,
        )
    }

    private fun extractJsonObject(raw: String): JSONObject? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return try {
            JSONObject(raw.substring(start, end + 1))
        } catch (_: Exception) {
            null
        }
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

            ملاحظة مهمة: لا يتوفر حالياً اتصال بالإنترنت (أو تم اختيار الوضع المحلي فقط دون تفعيل نموذج محلي على الجهاز). تم تجهيز هيكل عمل محلي سريع لتعبئته مباشرة:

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

            عند تفعيل الذكاء السحابي، تُنفّذ المهام عبر بوابة MAMO AI المتصلة بنماذج Groq.
        """.trimIndent()
    }
}
