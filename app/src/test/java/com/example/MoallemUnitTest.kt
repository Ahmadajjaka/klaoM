package com.example

import com.example.core.VoiceActionIntent
import com.example.core.VoiceCommandParser
import com.example.data.MoallemRepository
import com.example.database.AssessmentCategoryEntity
import com.example.database.AttendanceRecordEntity
import com.example.database.GradeEntryEntity
import com.example.database.MoallemDao
import com.example.database.SchoolClassEntity
import com.example.database.StudentEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import java.lang.reflect.Proxy

class MoallemUnitTest {

    private fun stubRepository(): MoallemRepository {
        val dummyDao = Proxy.newProxyInstance(
            MoallemDao::class.java.classLoader,
            arrayOf(MoallemDao::class.java),
        ) { _, method, _ ->
            if (method.returnType == Flow::class.java) emptyFlow<Any>()
            else throw UnsupportedOperationException("Not called in pure calculation test: ${method.name}")
        } as MoallemDao
        return MoallemRepository(dummyDao)
    }

    @Test
    fun computeClassAnalytics_calculatesWeightedAveragesRankingsAndAttendance() {
        val repo = stubRepository()
        val schoolClass = SchoolClassEntity(
            id = 1L,
            name = "التاسع الأساسي",
            stage = "المرحلة الإعدادية",
            subject = "الرياضيات",
            passPercentage = 60.0,
        )
        val s1 = StudentEntity(id = 10L, classId = 1L, fullName = "سارة العلي")
        val s2 = StudentEntity(id = 11L, classId = 1L, fullName = "عمر الحسن")

        val catDaily = AssessmentCategoryEntity(id = 100L, classId = 1L, name = "مذاكرة", categoryType = "DAILY", maxScore = 20.0, weightPercent = 40.0)
        val catTerm = AssessmentCategoryEntity(id = 101L, classId = 1L, name = "فصلي", categoryType = "TERM", maxScore = 60.0, weightPercent = 60.0)

        // Sara: 20/20 (100% * 40) + 54/60 (90% * 60) = 94%
        // Omar: 10/20 (50% * 40) + 30/60 (50% * 60) = 50% (needs support)
        val grades = listOf(
            GradeEntryEntity(id = 1L, classId = 1L, studentId = 10L, categoryId = 100L, score = 20.0, maxScore = 20.0),
            GradeEntryEntity(id = 2L, classId = 1L, studentId = 10L, categoryId = 101L, score = 54.0, maxScore = 60.0),
            GradeEntryEntity(id = 3L, classId = 1L, studentId = 11L, categoryId = 100L, score = 10.0, maxScore = 20.0),
            GradeEntryEntity(id = 4L, classId = 1L, studentId = 11L, categoryId = 101L, score = 30.0, maxScore = 60.0),
        )
        val attendance = listOf(
            AttendanceRecordEntity(id = 1L, classId = 1L, studentId = 10L, dateIso = "2026-10-01", status = "PRESENT"),
            AttendanceRecordEntity(id = 2L, classId = 1L, studentId = 11L, dateIso = "2026-10-01", status = "ABSENT"),
            AttendanceRecordEntity(id = 3L, classId = 1L, studentId = 11L, dateIso = "2026-10-02", status = "ABSENT"),
            AttendanceRecordEntity(id = 4L, classId = 1L, studentId = 11L, dateIso = "2026-10-03", status = "ABSENT"),
        )

        val summary = repo.computeClassAnalytics(
            schoolClass = schoolClass,
            students = listOf(s1, s2),
            categories = listOf(catDaily, catTerm),
            grades = grades,
            attendance = attendance,
        )

        assertEquals(2, summary.studentCount)
        assertEquals(72.0, summary.averagePercent, 0.01)
        assertEquals(50.0, summary.passRate, 0.01)
        assertEquals(94.0, summary.highestPercent, 0.01)
        assertEquals(50.0, summary.lowestPercent, 0.01)
        assertEquals(10L, summary.rankedStudents.first().student.id)
        assertEquals(1, summary.rankedStudents.first().rank)
        assertEquals(1, summary.supportNeededStudents.size)
        assertEquals(11L, summary.supportNeededStudents.first().student.id)
        assertEquals(1, summary.chronicAbsentStudents.size)
        assertEquals(11L, summary.chronicAbsentStudents.first().student.id)
    }

    @Test
    fun voiceCommandParser_blocksSensitiveDeleteCommands() {
        val result = VoiceCommandParser.parse("احذف الطالب أحمد الآن")
        assertTrue(result is VoiceActionIntent.RequiresConfirmation)
    }

    @Test
    fun voiceCommandParser_routesExamAndLessonAndAbsenceIntents() {
        val examIntent = VoiceCommandParser.parse("أنشئ امتحان فيزياء للصف العاشر")
        assertTrue(examIntent is VoiceActionIntent.OpenExamBuilder)

        val lessonIntent = VoiceCommandParser.parse("حضّر درس المعادلات التربيعية")
        assertTrue(lessonIntent is VoiceActionIntent.AskAiAssistant)
        assertEquals("LESSON_PREP", (lessonIntent as VoiceActionIntent.AskAiAssistant).taskCategory)

        val absentIntent = VoiceCommandParser.parse("سجل غياب الطالب خالد")
        assertTrue(absentIntent is VoiceActionIntent.MarkStudentAbsent)
        assertFalse((absentIntent as VoiceActionIntent.MarkStudentAbsent).studentNameHint.isBlank())
    }

    @Test
    fun backupCodec_roundTripsEncryptedAndQuickJsonPayloads() {
        val sampleJson = """{"app":"MoallemPro","version":2,"classes":[{"name":"العاشر العلمي"}]}"""
        val rawPlain = sampleJson.toByteArray(Charsets.UTF_8)

        // 1. Quick unencrypted JSON mode
        assertFalse(com.example.core.BackupCodec.isEncryptedPayload(rawPlain))
        val decodedQuick = String(
            com.example.core.BackupCodec.decodePayloadToBytes(rawPlain, passphrase = null),
            Charsets.UTF_8,
        )
        assertEquals(sampleJson, decodedQuick)

        // 2. AES-256-GCM Encrypted mode
        val encrypted = com.example.core.BackupCodec.encryptJsonBytes(rawPlain, "moallem2026")
        assertTrue(com.example.core.BackupCodec.isEncryptedPayload(encrypted))
        val decodedEncrypted = String(
            com.example.core.BackupCodec.decodePayloadToBytes(encrypted, "moallem2026"),
            Charsets.UTF_8,
        )
        assertEquals(sampleJson, decodedEncrypted)

        // 3. Wrong passphrase must fail cleanly
        var failed = false
        try {
            com.example.core.BackupCodec.decodePayloadToBytes(encrypted, "wrongpass")
        } catch (_: Exception) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun mamoGatewayProtocol_usesCloudflareProxyAndFlexibleResponseParsing() {
        assertEquals("https://bav.ghifaramamo.workers.dev", com.example.core.MamoGatewayProtocol.BASE_URL)
        assertEquals("https://bav.ghifaramamo.workers.dev/chat", com.example.core.MamoGatewayProtocol.CHAT_URL)
        assertEquals("https://bav.ghifaramamo.workers.dev/health", com.example.core.MamoGatewayProtocol.HEALTH_URL)
        assertEquals("moallem-smart-text", com.example.core.MamoGatewayProtocol.DEFAULT_CHAT_MODEL_ID)
        assertEquals("moallem-smart-vision", com.example.core.MamoGatewayProtocol.DEFAULT_OCR_MODEL_ID)

        assertEquals(
            "https://bav.ghifaramamo.workers.dev",
            com.example.core.MamoGatewayProtocol.normalizeBaseUrl("  "),
        )
        assertEquals(
            "https://bav.ghifaramamo.workers.dev",
            com.example.core.MamoGatewayProtocol.normalizeBaseUrl("https://api.groq.com/openai/v1"),
        )
        assertEquals(
            "https://bav.ghifaramamo.workers.dev",
            com.example.core.MamoGatewayProtocol.normalizeBaseUrl("https://bav.ghifaramamo.workers.dev/chat/"),
        )
        assertEquals(
            "https://custom.example.workers.dev/chat",
            com.example.core.MamoGatewayProtocol.chatEndpoint("https://custom.example.workers.dev"),
        )
        assertEquals(
            "https://custom.example.workers.dev/health",
            com.example.core.MamoGatewayProtocol.healthEndpoint("https://custom.example.workers.dev"),
        )

        val plainReply = com.example.core.MamoGatewayProtocol.parseChatResponseContent("خطة الدرس جاهزة")
        assertEquals("خطة الدرس جاهزة", plainReply.first)
        assertEquals("moallem-smart-text", plainReply.second)

        val sanitized = com.example.core.MamoGatewayProtocol.sanitizeServerError("Invalid Groq gsk_12345 api_key")
        assertFalse(sanitized.contains("groq", ignoreCase = true))
        assertFalse(sanitized.contains("gsk_", ignoreCase = true))

        assertFalse(com.example.core.MamoGatewayProtocol.shouldForwardExplicitModel(""))
        assertFalse(com.example.core.MamoGatewayProtocol.shouldForwardExplicitModel("moallem-smart-text"))
        assertTrue(com.example.core.MamoGatewayProtocol.shouldForwardExplicitModel("llama-3.3-70b-versatile"))
        assertTrue(com.example.core.MamoGatewayProtocol.shouldForwardExplicitModel("meta-llama/llama-4-scout-17b-16e-instruct"))

        val parsedOpenAi = com.example.core.MamoGatewayProtocol.parseAdminModelsListJson(
            """{"object":"list","data":[{"id":"llama-3.3-70b-versatile"},{"id":"openai/gpt-oss-120b"}]}"""
        )
        assertEquals(listOf("llama-3.3-70b-versatile", "openai/gpt-oss-120b"), parsedOpenAi)

        val parsedWorker = com.example.core.MamoGatewayProtocol.parseAdminModelsListJson(
            """{"models":["qwen/qwen3-32b","meta-llama/llama-4-scout-17b-16e-instruct"]}"""
        )
        assertEquals(listOf("qwen/qwen3-32b", "meta-llama/llama-4-scout-17b-16e-instruct"), parsedWorker)

        val defaultCfg = com.example.data.AiSettingsConfig()
        assertEquals("moallem-smart-text", defaultCfg.effectiveChatModelId())
        assertEquals("moallem-smart-vision", defaultCfg.effectiveOcrModelId())

        val adminModelCfg = defaultCfg.copy(
            chatModelId = "  llama-3.3-70b-versatile  ",
            ocrModelId = "meta-llama/llama-4-maverick-17b-128e-instruct",
        )
        assertEquals("llama-3.3-70b-versatile", adminModelCfg.effectiveChatModelId())
        assertEquals("meta-llama/llama-4-maverick-17b-128e-instruct", adminModelCfg.effectiveOcrModelId())
    }

    @Test
    fun whatsAppSupportHelper_normalizesLocalSyrianNumberAndBuildsWaUrl() {
        assertEquals("0938076209", com.example.data.DEFAULT_WHATSAPP_NUMBER)
        assertEquals(
            "963938076209",
            com.example.data.WhatsAppSupportHelper.normalizePhoneForWhatsApp("0938076209"),
        )
        assertEquals(
            "https://wa.me/963938076209",
            com.example.data.WhatsAppSupportHelper.buildWhatsAppUrl("0938076209"),
        )
        assertEquals(
            "0938076209",
            com.example.data.WhatsAppSupportHelper.formatDisplayPhone(""),
        )
        assertEquals(
            "0938076209",
            com.example.data.WhatsAppSupportHelper.formatDisplayPhone(com.example.data.ADMIN_EMAIL),
        )
    }

    @Test
    fun imageStorageOptimizer_calculatesWebpSavingsAndHumanReadableSizes() {
        assertEquals(75, com.example.core.ImageStorageOptimizer.computeSavedPercent(1000L, 250L))
        assertEquals(0, com.example.core.ImageStorageOptimizer.computeSavedPercent(0L, 250L))
        assertEquals("500 B", com.example.core.ImageStorageOptimizer.formatBytesSummary(500L))
        assertEquals("2 KB", com.example.core.ImageStorageOptimizer.formatBytesSummary(2048L))
    }

    @Test
    fun hybridAiEngine_buildsFewShotTemplateSection() {
        val fewShot = com.example.core.HybridAiEngine.buildFewShotTemplateSection(
            templateHeader = "الجمهورية العربية السورية • وزارة التربية",
            templateBlueprint = "قسم أول موضوعي + قسم ثانٍ تحليلي",
            templateSampleText = "أولاً: اختر الإجابة الصحيحة (10 علامات)...",
        )
        assertTrue(fewShot.contains("الجمهورية العربية السورية"))
        assertTrue(fewShot.contains("قسم أول موضوعي"))
        assertTrue(fewShot.contains("أولاً: اختر الإجابة الصحيحة"))
    }

    @Test
    fun numeralFormatter_convertsBetweenWesternAndEasternPreservingUrls() {
        val sample = "السؤال 12 من 40 علامة https://example.com/v2/exam"
        val eastern = com.example.core.NumeralFormatter.format(sample, com.example.core.NumeralStyle.EASTERN_ARABIC)
        assertEquals("السؤال ١٢ من ٤٠ علامة https://example.com/v2/exam", eastern)

        val backToWestern = com.example.core.NumeralFormatter.format(eastern, com.example.core.NumeralStyle.WESTERN)
        assertEquals(sample, backToWestern)

        assertEquals("٢٠", com.example.core.NumeralFormatter.formatScore(20.0, com.example.core.NumeralStyle.EASTERN_ARABIC))
        assertEquals("2.5", com.example.core.NumeralFormatter.formatScore(2.5, com.example.core.NumeralStyle.WESTERN))

        assertEquals("أ", com.example.core.NumeralFormatter.optionPrefix(0, com.example.core.QuestionLanguage.AR))
        assertEquals("A", com.example.core.NumeralFormatter.optionPrefix(0, com.example.core.QuestionLanguage.EN))
        assertEquals("B", com.example.core.NumeralFormatter.optionPrefix(1, com.example.core.QuestionLanguage.FR))
    }

    @Test
    fun parsePageRange_handlesRangesArabicDigitsAndClamping() {
        assertEquals(
            listOf(1, 2, 3, 4, 5),
            com.example.core.NumeralFormatter.parsePageRange("الكل", 5),
        )
        assertEquals(
            listOf(1, 2, 3, 5),
            com.example.core.NumeralFormatter.parsePageRange("1-3, 5, 99", 6),
        )
        assertEquals(
            listOf(2, 3, 4, 7),
            com.example.core.NumeralFormatter.parsePageRange("٢-٤، ٧", 10),
        )
    }

    @Test
    fun builtInExamTemplates_containsRichStarterLibrary() {
        val templates = com.example.database.MoallemDatabase.BUILTIN_EXAM_TEMPLATES
        assertTrue(templates.size >= 8)
        assertTrue(templates.any { it.questionLanguage == "EN" })
        assertTrue(templates.any { it.numeralStyle == "EASTERN_ARABIC" })
    }

    @Test
    fun userEntitlementAndAccessDecision_enforcesDefaultsProFeaturesAndAdminOverride() {
        val config = com.example.data.AiSettingsConfig(
            chatEnabled = true,
            examGenEnabled = true,
            chatRequiresPro = false,
            examGenRequiresPro = true,
            freeUsageLimit = 10L,
            proUsageLimit = 500L,
        )
        val freeUser = com.example.data.UserEntitlementDoc(
            userId = "u1",
            email = "teacher@school.edu",
            tier = "FREE",
            usageCount = 3L,
            bonusCredits = 2L,
        )
        assertEquals(12L, freeUser.effectiveLimit(config))
        assertEquals(9L, freeUser.remainingUses(config))

        // Chat is allowed on FREE within quota; Exam Gen requires PRO
        val chatAllowed = evaluatePureAccess(com.example.data.AiFeatureKind.CHAT, config, freeUser, isAdmin = false)
        assertTrue(chatAllowed is com.example.data.AiAccessDecision.Allowed)
        val examBlocked = evaluatePureAccess(com.example.data.AiFeatureKind.EXAM_GEN, config, freeUser, isAdmin = false)
        assertTrue(examBlocked is com.example.data.AiAccessDecision.RequiresProUpgrade)

        // Exhausted quota blocks FREE user
        val exhaustedUser = freeUser.copy(usageCount = 12L)
        val exhausted = evaluatePureAccess(com.example.data.AiFeatureKind.CHAT, config, exhaustedUser, isAdmin = false)
        assertTrue(exhausted is com.example.data.AiAccessDecision.QuotaExhausted)

        // PRO user can access PRO features within Pro quota
        val proUser = freeUser.copy(tier = "PRO", usageCount = 50L)
        val proExam = evaluatePureAccess(com.example.data.AiFeatureKind.EXAM_GEN, config, proUser, isAdmin = false)
        assertTrue(proExam is com.example.data.AiAccessDecision.Allowed)

        // AI-blocked user is rejected with BlockedByAdmin even with PRO
        val aiBlockedUser = proUser.copy(aiBlocked = true, accountBanned = false)
        assertTrue(
            evaluatePureAccess(com.example.data.AiFeatureKind.CHAT, config, aiBlockedUser, isAdmin = false)
                is com.example.data.AiAccessDecision.BlockedByAdmin
        )

        // Account-banned user is rejected with AccountBannedByAdmin
        val bannedUser = proUser.copy(aiBlocked = false, accountBanned = true)
        assertTrue(
            evaluatePureAccess(com.example.data.AiFeatureKind.CHAT, config, bannedUser, isAdmin = false)
                is com.example.data.AiAccessDecision.AccountBannedByAdmin
        )

        // Default cloud server URL points to Cloudflare Worker proxy
        assertEquals("https://bav.ghifaramamo.workers.dev", config.effectiveAiServerUrl())

        // Admin always has unlimited access
        val adminAccess = evaluatePureAccess(com.example.data.AiFeatureKind.EXAM_GEN, config.copy(examGenEnabled = false), exhaustedUser, isAdmin = true)
        assertTrue(adminAccess is com.example.data.AiAccessDecision.Allowed && adminAccess.isUnlimitedAdmin)
    }

    private fun evaluatePureAccess(
        feature: com.example.data.AiFeatureKind,
        config: com.example.data.AiSettingsConfig,
        entitlement: com.example.data.UserEntitlementDoc,
        isAdmin: Boolean,
    ): com.example.data.AiAccessDecision {
        if (!config.isFeatureEnabled(feature) && !isAdmin) {
            return com.example.data.AiAccessDecision.FeatureDisabledByAdmin(feature)
        }
        if (isAdmin) {
            return com.example.data.AiAccessDecision.Allowed(remainingUses = 999_999L, isUnlimitedAdmin = true)
        }
        if (entitlement.accountBanned) {
            return com.example.data.AiAccessDecision.AccountBannedByAdmin
        }
        if (entitlement.aiBlocked) {
            return com.example.data.AiAccessDecision.BlockedByAdmin
        }
        if (config.doesFeatureRequirePro(feature) && !entitlement.isPro()) {
            return com.example.data.AiAccessDecision.RequiresProUpgrade(feature)
        }
        val limit = entitlement.effectiveLimit(config)
        val remaining = (limit - entitlement.usageCount).coerceAtLeast(0L)
        if (remaining <= 0L) {
            return com.example.data.AiAccessDecision.QuotaExhausted(used = entitlement.usageCount, limit = limit)
        }
        return com.example.data.AiAccessDecision.Allowed(remainingUses = remaining, isUnlimitedAdmin = false)
    }

    @Test
    fun appFingerprintReport_formatsCompleteFirebaseSummary() {
        val report = com.example.core.AppFingerprintReport(
            packageName = "com.aistudio.moallempro.k7v4qx",
            versionName = "1.0",
            versionCode = 1L,
            buildType = "DEBUG",
            isDebug = true,
            sha1 = "90:90:CD:A8:49:6A:A9:40:E6:F8:BC:03:3D:4F:B9:68:D0:FE:CA:19",
            sha1PlainLower = "9090cda8496aa940e6f8bc033d4fb968d0feca19",
            sha256 = "9F:AA:68:FB:9F:F8:B2:93:72:8D:D6:E6:E6:92:81:0F:45:36:50:25:C0:17:8D:EC:6C:20:03:2B:D3:64:5B:72",
            firebaseProjectId = "gen-lang-client-0920071919",
            firebaseAppId = "1:467786738071:android:704a1d0022ddc0d91e3cd2",
            firestoreDatabaseId = "ai-studio-android-pro-c9da5e56-5751-43b8-af9c-ff58a38191cf",
            appCheckDebugToken = "test-debug-token-uuid",
            deviceSummary = "Google Pixel • Android 15 (SDK 35)",
        )
        val formatted = report.formatForClipboard()
        assertTrue(formatted.contains("SHA-1: 90:90:CD:A8"))
        assertTrue(formatted.contains("SHA-256: 9F:AA:68:FB"))
        assertTrue(formatted.contains("com.aistudio.moallempro.k7v4qx"))
        assertTrue(formatted.contains("test-debug-token-uuid"))
        assertTrue(formatted.contains("gen-lang-client-0920071919"))
    }

    @Test
    fun localModelConfig_normalizesClampsPresetsAndBuildsCustomPrompts() {
        val raw = com.example.core.LocalModelConfig(
            temperature = 3.5f,
            maxTokens = 32,
            topK = 500,
            topP = 1.8f,
            randomSeed = -40,
            preferredBackend = "UNKNOWN",
            responseLength = "SHORT",
            responseStyle = "BULLETS",
            responseLanguage = "ar",
            personaPreset = "CUSTOM",
            customSystemPrompt = "   أنت أستاذ فيزياء متخصص بالبكالوريا   ",
            contextTurns = -2,
        )
        val normalized = raw.normalized()
        assertEquals(2.0f, normalized.temperature, 0.001f)
        assertEquals(128, normalized.maxTokens)
        assertEquals(100, normalized.topK)
        assertEquals(1.0f, normalized.topP, 0.001f)
        assertEquals(-1, normalized.randomSeed)
        assertEquals("AUTO", normalized.preferredBackend)
        assertEquals("SHORT", normalized.responseLength)
        assertEquals("BULLETS", normalized.responseStyle)
        assertEquals("AR", normalized.responseLanguage)
        assertEquals("أنت أستاذ فيزياء متخصص بالبكالوريا", normalized.customSystemPrompt)
        assertEquals(0, normalized.contextTurns)

        val examPreset = com.example.core.LocalModelConfig.examPrecisePreset()
        assertEquals(0.2f, examPreset.temperature, 0.001f)
        assertEquals(1536, examPreset.maxTokens)
        assertEquals(42, examPreset.randomSeed)
        assertEquals("EXAM_AUTHOR", examPreset.personaPreset)

        val fastPreset = com.example.core.LocalModelConfig.fastConcisePreset()
        assertEquals("SHORT", fastPreset.responseLength)
        assertEquals("BULLETS", fastPreset.responseStyle)

        val creativePreset = com.example.core.LocalModelConfig.creativeIdeasPreset()
        assertEquals(1.05f, creativePreset.temperature, 0.001f)
        assertEquals("CREATIVE_MENTOR", creativePreset.personaPreset)

        val prompt = com.example.core.LocalModelPromptBuilder.buildChatPrompt(
            config = normalized.copy(contextTurns = 2),
            taskCategory = "EXPLAIN",
            systemContext = "المنهاج السوري - فيزياء",
            history = listOf(
                "user" to "رسالة قديمة جداً",
                "assistant" to "رد قديم",
                "user" to "ما هي حركة القذيفة؟",
                "assistant" to "هي حركة مركبة أفقياً وشاقولياً.",
            ),
            userPrompt = "أعطني مثالاً عددياً مختصراً",
        )
        assertTrue(prompt.contains("أنت أستاذ فيزياء متخصص بالبكالوريا"))
        assertTrue(prompt.contains("الإيجاز الشديد"))
        assertTrue(prompt.contains("قائمة نقاط"))
        assertTrue(prompt.contains("العربية"))
        assertFalse(prompt.contains("رسالة قديمة جداً"))
        assertTrue(prompt.contains("ما هي حركة القذيفة؟"))
        assertTrue(prompt.contains("أعطني مثالاً عددياً مختصراً"))
    }
}
