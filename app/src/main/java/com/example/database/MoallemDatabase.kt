package com.example.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TeacherProfileEntity::class,
        CurriculumEntity::class,
        SchoolClassEntity::class,
        StudentEntity::class,
        AttendanceRecordEntity::class,
        AssessmentCategoryEntity::class,
        GradeEntryEntity::class,
        GradeAuditLogEntity::class,
        QuestionBankEntity::class,
        ExamPaperEntity::class,
        GradingSessionEntity::class,
        AiConversationEntity::class,
        AiMessageEntity::class,
        LibraryResourceEntity::class,
        DocumentItemEntity::class,
        ScheduleEventEntity::class,
        AuditEventEntity::class,
        LocalAiModelEntity::class,
        ExamTemplateEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class MoallemDatabase : RoomDatabase() {
    abstract fun moallemDao(): MoallemDao

    companion object {
        @Volatile
        private var INSTANCE: MoallemDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_ai_models` (
                        `modelId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `downloadUrl` TEXT NOT NULL,
                        `authToken` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `localFilePath` TEXT NOT NULL,
                        `expectedSizeBytes` INTEGER NOT NULL,
                        `downloadedBytes` INTEGER NOT NULL,
                        `minRamGb` REAL NOT NULL,
                        `supportsArabic` INTEGER NOT NULL,
                        `isBuiltInCatalog` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `errorMessage` TEXT NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`modelId`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `exam_templates` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `questionLanguage` TEXT NOT NULL,
                        `numeralStyle` TEXT NOT NULL,
                        `headerStructure` TEXT NOT NULL,
                        `footerStructure` TEXT NOT NULL,
                        `blueprintPrompt` TEXT NOT NULL,
                        `sampleExtractedText` TEXT NOT NULL,
                        `questionTypesCsv` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("ALTER TABLE `exam_papers` ADD COLUMN `questionLanguage` TEXT NOT NULL DEFAULT 'AR'")
                db.execSQL("ALTER TABLE `exam_papers` ADD COLUMN `numeralStyle` TEXT NOT NULL DEFAULT 'WESTERN'")
                db.execSQL("ALTER TABLE `exam_papers` ADD COLUMN `templateName` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `exam_papers` ADD COLUMN `styleBlueprint` TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): MoallemDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MoallemDatabase::class.java,
                    "moallem_pro_db",
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        val BUILTIN_CURRICULA = listOf(
            CurriculumEntity(
                country = "سوريا",
                name = "المنهاج السوري الرسمي",
                stagesCsv = "الابتدائية (1-6),الإعدادية (7-9),الثانوية العلمي (10-12),الثانوية الأدبي (10-12),التعليم المهني والتقني",
                subjectsCsv = "الرياضيات,الفيزياء,الكيمياء,علم الأحياء,العلوم العامة,اللغة العربية,اللغة الإنجليزية,اللغة الفرنسية,التاريخ,الجغرافيا,الفلسفة,التربية الدينية,المعلوماتية,التربية الوطنية",
                isBuiltIn = true,
            ),
            CurriculumEntity(
                country = "جامعي وتدريب",
                name = "المناهج الجامعية ومراكز التدريب",
                stagesCsv = "السنة الأولى,السنة الثانية,السنة الثالثة,السنة الرابعة,الدراسات العليا,الدورات المهنية",
                subjectsCsv = "هندسة البرمجيات,الرياضيات الجامعية,الفيزياء الهندسية,إدارة الأعمال,اللغات الأكاديمية,الطب والعلوم الصحية,القانون",
                isBuiltIn = true,
            ),
            CurriculumEntity(
                country = "دولي وعربي",
                name = "المناهج العربية والدولية (مخصص)",
                stagesCsv = "المرحلة الابتدائية,المرحلة المتوسطة,المرحلة الثانوية,IGCSE / IB,التدريس الخصوصي",
                subjectsCsv = "الرياضيات,العلوم,الفيزياء,الكيمياء,الأحياء,اللغة العربية,English,Français,الحاسوب,الدراسات الاجتماعية",
                isBuiltIn = true,
            ),
        )

        val BUILTIN_EXAM_TEMPLATES = listOf(
            ExamTemplateEntity(
                name = "قالب الامتحان الوزاري الرسمي",
                sourceType = "BUILTIN",
                category = "وزاري / رسمي",
                questionLanguage = "AR",
                numeralStyle = "EASTERN_ARABIC",
                headerStructure = "الجمهورية العربية السورية — وزارة التربية • امتحان رسمي موحد",
                footerStructure = "انتهت الأسئلة — مع أطيب التمنيات بالنجاح",
                blueprintPrompt = "قسّم الورقة إلى: أولاً الأسئلة الموضوعية (اختر الإجابة الصحيحة / صح أم خطأ)، ثانياً الأسئلة التحريرية القصيرة والمقالية، ثالثاً المسألة أو التطبيق الشامل. التزم بصياغة أكاديمية رسمية رصينة وتوزيع واضح للدرجات على كل فقرة.",
                questionTypesCsv = "اختيار من متعدد,صح أو خطأ,أسئلة قصيرة,مسائل حسابية",
            ),
            ExamTemplateEntity(
                name = "قالب ورقة امتحان جامعي",
                sourceType = "BUILTIN",
                category = "جامعي وأكاديمي",
                questionLanguage = "AR",
                numeralStyle = "WESTERN",
                headerStructure = "الجامعة / الكلية • الامتحان النهائي للمقرر",
                footerStructure = "يُمنع استخدام الهواتف • يُسمح بالآلة الحاسبة غير المبرمجة",
                blueprintPrompt = "اعتمد هيكلة القسم (Section A: Core Concepts MCQ) والقسم (Section B: Analytical & Problem Solving) مع التركيز على الاستنتاج والتحليل وتوضيح خطوات الحل ومعايير التقييم.",
                questionTypesCsv = "اختيار من متعدد,أسئلة مقالية,تحليل نصوص,مسائل حسابية",
            ),
            ExamTemplateEntity(
                name = "قالب مذاكرة سريعة (١٥ دقيقة)",
                sourceType = "BUILTIN",
                category = "مذاكرة صفية",
                questionLanguage = "AR",
                numeralStyle = "EASTERN_ARABIC",
                headerStructure = "مذاكرة صفية سريعة • تقويم تكويني",
                footerStructure = "بالتوفيق أعزائي الطلاب",
                blueprintPrompt = "اجعل الأسئلة مباشرة ومركزة وسريعة الإجابة خلال 15 دقيقة، متدرجة من التذكر إلى التطبيق البسيط مع نموذج إجابة مختصر جداً.",
                questionTypesCsv = "اختيار من متعدد,صح أو خطأ,أكمل الفراغ",
            ),
            ExamTemplateEntity(
                name = "قالب ورقة عمل متدرجة الصعوبة",
                sourceType = "BUILTIN",
                category = "أوراق عمل",
                questionLanguage = "AR",
                numeralStyle = "WESTERN",
                headerStructure = "ورقة عمل تدريبية — التدرج من الأساسيات إلى التميز",
                footerStructure = "ملاحظة المدرس: .................",
                blueprintPrompt = "نظّم الأسئلة في 3 مستويات: المستوى الأساسي (تمهيدي)، المستوى المتوسط (تطبيقي)، ومستوى التحدي والتميز (تفكير ناقد).",
                questionTypesCsv = "أكمل الفراغ,أسئلة قصيرة,ترتيب خطوات,تفسير رسوم وصور تعليمية",
            ),
            ExamTemplateEntity(
                name = "قالب اللغات الأجنبية (English / Français)",
                sourceType = "BUILTIN",
                category = "لغات أجنبية",
                questionLanguage = "EN",
                numeralStyle = "WESTERN",
                headerStructure = "Language Assessment • Reading, Grammar & Writing",
                footerStructure = "Good Luck!",
                blueprintPrompt = "Structure the paper cleanly into: Part I Reading Comprehension, Part II Vocabulary & Grammar (MCQ + Fill in the blanks), Part III Short Guided Writing, using crisp academic phrasing.",
                questionTypesCsv = "اختيار من متعدد,أكمل الفراغ,تحليل نصوص,أسئلة قصيرة",
            ),
            ExamTemplateEntity(
                name = "قالب العلوم والرياضيات والمسائل",
                sourceType = "BUILTIN",
                category = "علمي ورياضيات",
                questionLanguage = "AR",
                numeralStyle = "WESTERN",
                headerStructure = "اختبار العلوم والرياضيات — المفاهيم والمسائل والتفسير العلمي",
                footerStructure = "تُكتب المعطيات والواحدات بوضوح",
                blueprintPrompt = "ركّز على الدقة العلمية، الواحدات الفيزيائية أو الرياضية، التدرج في خطوات الحل البرهاني أو الحسابي، وتضمين سؤال تفسير شكل أو رسم بياني عند اللزوم.",
                questionTypesCsv = "اختيار من متعدد,مسائل حسابية,تفسير رسوم وصور تعليمية,أسئلة قصيرة",
            ),
            ExamTemplateEntity(
                name = "قالب اختبار ثنائي اللغة (عربي / أجنبي)",
                sourceType = "BUILTIN",
                category = "ثنائي اللغة",
                questionLanguage = "BILINGUAL",
                numeralStyle = "WESTERN",
                headerStructure = "اختبار ثنائي اللغة — Bilingual Assessment",
                footerStructure = "مُعلِّم PRO — نموذج ثنائي اللغة",
                blueprintPrompt = "قدّم كل سؤال باللغة العربية مع مصطلحاته أو صياغته باللغة الأجنبية المقابلة لمساعدة الطالب على الربط المفاهيمي.",
                questionTypesCsv = "اختيار من متعدد,وصل بين العمودين,أسئلة قصيرة",
            ),
            ExamTemplateEntity(
                name = "قالب التقييم العملي والمهني",
                sourceType = "BUILTIN",
                category = "مهني وتقني",
                questionLanguage = "AR",
                numeralStyle = "WESTERN",
                headerStructure = "تقييم المهارات العملية والتطبيقية",
                footerStructure = "اعتماد مشرف المخبر / المدرس",
                blueprintPrompt = "صمّم أسئلة تقيس خطوات الأداء العملي والسلامة المهنية وتشخيص الأعطال أو التحقق التجريبي مع معايير rubric واضحة لتوزيع العلامات على المهارات.",
                questionTypesCsv = "ترتيب خطوات,أسئلة قصيرة,تفسير رسوم وصور تعليمية",
            ),
        )
    }
}
