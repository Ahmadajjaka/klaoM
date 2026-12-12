package com.example.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "teacher_profiles")
data class TeacherProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fullName: String,
    val jobTitle: String = "",
    val country: String = "سوريا",
    val city: String = "دمشق",
    val institution: String = "",
    val defaultCurriculum: String = "المنهاج السوري",
    val specialtiesCsv: String = "",
    val stagesCsv: String = "",
    val experienceYears: Int = 0,
    val languagesCsv: String = "العربية",
    val avatarUri: String = "",
    val signaturePath: String = "",
    val schoolLogoUri: String = "",
    val printHeader: String = "",
    val printFooter: String = "",
    val isActive: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "curricula")
data class CurriculumEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val country: String,
    val name: String,
    val stagesCsv: String,
    val subjectsCsv: String,
    val isBuiltIn: Boolean = false,
)

@Entity(
    tableName = "school_classes",
    indices = [Index("profileId")],
)
data class SchoolClassEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long = 0,
    val name: String,
    val stage: String,
    val section: String = "أ",
    val subject: String,
    val academicYear: String = "2026-2027",
    val curriculumName: String = "المنهاج السوري",
    val roomNumber: String = "",
    val passPercentage: Double = 60.0,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "students",
    indices = [Index("classId")],
)
data class StudentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val classId: Long,
    val internalCode: String = "",
    val fullName: String,
    val photoUri: String = "",
    val contactPhone: String = "",
    val guardianName: String = "",
    val guardianPhone: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "attendance_records",
    indices = [Index("classId"), Index("studentId"), Index("dateIso")],
)
data class AttendanceRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val classId: Long,
    val studentId: Long,
    val dateIso: String,
    val periodLabel: String = "الحصة 1",
    val status: String, // PRESENT, ABSENT, LATE, EXCUSED
    val note: String = "",
    val recordedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "assessment_categories",
    indices = [Index("classId")],
)
data class AssessmentCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val classId: Long,
    val name: String,
    val categoryType: String, // DAILY, MONTHLY, TERM, FINAL, HOMEWORK, PARTICIPATION, PRACTICAL, PROJECT
    val maxScore: Double = 20.0,
    val weightPercent: Double = 20.0,
    val termName: String = "الفصل الأول",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "grade_entries",
    indices = [Index("classId"), Index("studentId"), Index("categoryId")],
)
data class GradeEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val classId: Long,
    val studentId: Long,
    val categoryId: Long,
    val score: Double,
    val maxScore: Double,
    val notes: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "grade_audit_logs",
    indices = [Index("studentId")],
)
data class GradeAuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gradeEntryId: Long,
    val studentId: Long,
    val studentName: String,
    val categoryName: String,
    val oldScore: Double,
    val newScore: Double,
    val reason: String = "",
    val changedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "question_bank")
data class QuestionBankEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val country: String = "سوريا",
    val curriculum: String = "المنهاج السوري",
    val stage: String = "",
    val gradeLevel: String = "",
    val subject: String = "",
    val unitName: String = "",
    val lessonName: String = "",
    val questionType: String = "MCQ",
    val difficulty: String = "متوسط",
    val points: Double = 2.0,
    val questionText: String,
    val optionsJson: String = "[]",
    val correctAnswer: String = "",
    val rubric: String = "",
    val tagsCsv: String = "",
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "exam_papers")
data class ExamPaperEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val classId: Long = 0,
    val title: String,
    val country: String = "سوريا",
    val curriculum: String = "المنهاج السوري",
    val stage: String = "",
    val gradeLevel: String = "",
    val subject: String = "",
    val unitName: String = "",
    val totalScore: Double = 40.0,
    val durationMinutes: Int = 60,
    val difficulty: String = "متوسط",
    val schoolHeader: String = "",
    val teacherName: String = "",
    val questionsJson: String = "[]",
    val answerKeyJson: String = "[]",
    val variantsJson: String = "[]",
    val questionLanguage: String = "AR",
    val numeralStyle: String = "WESTERN",
    val templateName: String = "",
    val styleBlueprint: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "exam_templates")
data class ExamTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sourceType: String = "BUILTIN", // BUILTIN, LEARNED
    val category: String = "عام",
    val questionLanguage: String = "AR", // AR, EN, FR, BILINGUAL
    val numeralStyle: String = "WESTERN", // WESTERN, EASTERN_ARABIC
    val headerStructure: String = "",
    val footerStructure: String = "",
    val blueprintPrompt: String = "",
    val sampleExtractedText: String = "",
    val questionTypesCsv: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "grading_sessions")
data class GradingSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val classId: Long = 0,
    val studentId: Long = 0,
    val studentName: String = "",
    val examTitle: String = "",
    val imageUri: String = "",
    val extractedText: String = "",
    val answerKeySummary: String = "",
    val breakdownJson: String = "[]",
    val suggestedScore: Double = 0.0,
    val maxScore: Double = 20.0,
    val confidencePercent: Int = 0,
    val missingAnswers: String = "",
    val errorHighlights: String = "",
    val alternativeAccepted: Boolean = true,
    val teacherApproved: Boolean = false,
    val finalScore: Double = 0.0,
    val syncedToGradebook: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "ai_conversations")
data class AiConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskCategory: String, // LESSON_PREP, EXPLAIN, CONTENT, PLANNING, SUPPORT
    val title: String,
    val subjectContext: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "ai_messages",
    indices = [Index("conversationId")],
)
data class AiMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val role: String, // user, model
    val content: String,
    val isSuggestedNotice: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "library_resources")
data class LibraryResourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val resourceType: String, // QUESTION, EXAM, WORKSHEET, SUMMARY, LESSON_PLAN, BOOK, PDF, DOCX, IMAGE, PRESENTATION
    val country: String = "سوريا",
    val curriculum: String = "المنهاج السوري",
    val stage: String = "",
    val gradeLevel: String = "",
    val subject: String = "",
    val unitName: String = "",
    val lessonName: String = "",
    val folderName: String = "عام",
    val tagsCsv: String = "",
    val contentText: String = "",
    val fileUri: String = "",
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "document_items")
data class DocumentItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val templateType: String, // WORKSHEET, EXAM, LESSON_PLAN, REPORT, CERTIFICATE, SCHEDULE, SUMMARY, FLYER
    val schoolHeader: String = "",
    val footerText: String = "",
    val bodyText: String = "",
    val tableCsv: String = "",
    val equationsText: String = "",
    val includeSignature: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "schedule_events",
    indices = [Index("dateIso"), Index("classId")],
)
data class ScheduleEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val classId: Long = 0,
    val title: String,
    val eventType: String, // LESSON, APPOINTMENT, EXAM, HOMEWORK, MEETING, TASK
    val dateIso: String,
    val startTime: String = "08:00",
    val endTime: String = "08:45",
    val subjectName: String = "",
    val notes: String = "",
    val isCompleted: Boolean = false,
    val reminderEnabled: Boolean = true,
)

@Entity(tableName = "audit_events")
data class AuditEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val actionType: String,
    val summary: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "local_ai_models")
data class LocalAiModelEntity(
    @PrimaryKey val modelId: String,
    val name: String,
    val description: String = "",
    val downloadUrl: String = "",
    val authToken: String = "",
    val fileName: String = "",
    val localFilePath: String = "",
    val expectedSizeBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val minRamGb: Double = 3.0,
    val supportsArabic: Boolean = true,
    val isBuiltInCatalog: Boolean = true,
    val status: String = "NOT_DOWNLOADED", // NOT_DOWNLOADED, QUEUED, DOWNLOADING, PAUSED, DOWNLOADED, FAILED
    val errorMessage: String = "",
    val isActive: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
)

