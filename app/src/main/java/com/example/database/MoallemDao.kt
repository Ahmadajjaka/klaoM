package com.example.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MoallemDao {
    // Teacher Profiles
    @Query("SELECT * FROM teacher_profiles ORDER BY isActive DESC, id ASC")
    fun observeProfiles(): Flow<List<TeacherProfileEntity>>

    @Query("SELECT * FROM teacher_profiles ORDER BY isActive DESC, id ASC")
    suspend fun getAllProfilesOnce(): List<TeacherProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: TeacherProfileEntity): Long

    @Update
    suspend fun updateProfile(profile: TeacherProfileEntity)

    @Query("UPDATE teacher_profiles SET isActive = CASE WHEN id = :profileId THEN 1 ELSE 0 END")
    suspend fun setActiveProfile(profileId: Long)

    @Query("DELETE FROM teacher_profiles WHERE id = :id")
    suspend fun deleteProfile(id: Long)

    // Curricula
    @Query("SELECT * FROM curricula ORDER BY isBuiltIn DESC, id ASC")
    fun observeCurricula(): Flow<List<CurriculumEntity>>

    @Query("SELECT COUNT(*) FROM curricula")
    suspend fun countCurricula(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCurricula(items: List<CurriculumEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCurriculum(item: CurriculumEntity): Long

    // Classes
    @Query("SELECT * FROM school_classes ORDER BY createdAt DESC")
    fun observeClasses(): Flow<List<SchoolClassEntity>>

    @Query("SELECT * FROM school_classes ORDER BY createdAt DESC")
    suspend fun getAllClassesOnce(): List<SchoolClassEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClass(schoolClass: SchoolClassEntity): Long

    @Update
    suspend fun updateClass(schoolClass: SchoolClassEntity)

    @Query("DELETE FROM school_classes WHERE id = :classId")
    suspend fun deleteClass(classId: Long)

    // Students
    @Query("SELECT * FROM students ORDER BY fullName ASC")
    fun observeAllStudents(): Flow<List<StudentEntity>>

    @Query("SELECT * FROM students WHERE classId = :classId ORDER BY fullName ASC")
    fun observeStudentsByClass(classId: Long): Flow<List<StudentEntity>>

    @Query("SELECT * FROM students ORDER BY id ASC")
    suspend fun getAllStudentsOnce(): List<StudentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStudent(student: StudentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStudents(students: List<StudentEntity>)

    @Update
    suspend fun updateStudent(student: StudentEntity)

    @Query("DELETE FROM students WHERE id = :studentId")
    suspend fun deleteStudent(studentId: Long)

    @Query("DELETE FROM students WHERE classId = :classId")
    suspend fun deleteStudentsByClass(classId: Long)

    // Attendance
    @Query("SELECT * FROM attendance_records ORDER BY dateIso DESC, recordedAt DESC")
    fun observeAllAttendance(): Flow<List<AttendanceRecordEntity>>

    @Query("SELECT * FROM attendance_records WHERE classId = :classId ORDER BY dateIso DESC, recordedAt DESC")
    fun observeAttendanceByClass(classId: Long): Flow<List<AttendanceRecordEntity>>

    @Query("SELECT * FROM attendance_records")
    suspend fun getAllAttendanceOnce(): List<AttendanceRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttendance(record: AttendanceRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttendanceBatch(records: List<AttendanceRecordEntity>)

    @Query("DELETE FROM attendance_records WHERE classId = :classId AND studentId = :studentId AND dateIso = :dateIso AND periodLabel = :periodLabel")
    suspend fun deleteAttendanceForSlot(classId: Long, studentId: Long, dateIso: String, periodLabel: String)

    // Assessment Categories & Grades
    @Query("SELECT * FROM assessment_categories ORDER BY id ASC")
    fun observeAllCategories(): Flow<List<AssessmentCategoryEntity>>

    @Query("SELECT * FROM assessment_categories WHERE classId = :classId ORDER BY id ASC")
    fun observeCategoriesByClass(classId: Long): Flow<List<AssessmentCategoryEntity>>

    @Query("SELECT * FROM assessment_categories")
    suspend fun getAllCategoriesOnce(): List<AssessmentCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(category: AssessmentCategoryEntity): Long

    @Update
    suspend fun updateCategory(category: AssessmentCategoryEntity)

    @Query("DELETE FROM assessment_categories WHERE id = :id")
    suspend fun deleteCategory(id: Long)

    @Query("SELECT * FROM grade_entries ORDER BY updatedAt DESC")
    fun observeAllGrades(): Flow<List<GradeEntryEntity>>

    @Query("SELECT * FROM grade_entries WHERE classId = :classId ORDER BY updatedAt DESC")
    fun observeGradesByClass(classId: Long): Flow<List<GradeEntryEntity>>

    @Query("SELECT * FROM grade_entries")
    suspend fun getAllGradesOnce(): List<GradeEntryEntity>

    @Query("SELECT * FROM grade_entries WHERE studentId = :studentId AND categoryId = :categoryId LIMIT 1")
    suspend fun findGrade(studentId: Long, categoryId: Long): GradeEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGrade(entry: GradeEntryEntity): Long

    @Update
    suspend fun updateGrade(entry: GradeEntryEntity)

    @Query("SELECT * FROM grade_audit_logs ORDER BY changedAt DESC LIMIT 100")
    fun observeGradeAuditLogs(): Flow<List<GradeAuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGradeAuditLog(log: GradeAuditLogEntity): Long

    // Question Bank & Exams
    @Query("SELECT * FROM question_bank ORDER BY isFavorite DESC, createdAt DESC")
    fun observeQuestions(): Flow<List<QuestionBankEntity>>

    @Query("SELECT * FROM question_bank")
    suspend fun getAllQuestionsOnce(): List<QuestionBankEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuestion(question: QuestionBankEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuestions(questions: List<QuestionBankEntity>)

    @Update
    suspend fun updateQuestion(question: QuestionBankEntity)

    @Query("DELETE FROM question_bank WHERE id = :id")
    suspend fun deleteQuestion(id: Long)

    @Query("SELECT * FROM exam_papers ORDER BY createdAt DESC")
    fun observeExams(): Flow<List<ExamPaperEntity>>

    @Query("SELECT * FROM exam_papers")
    suspend fun getAllExamsOnce(): List<ExamPaperEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExam(exam: ExamPaperEntity): Long

    @Update
    suspend fun updateExam(exam: ExamPaperEntity)

    @Query("DELETE FROM exam_papers WHERE id = :id")
    suspend fun deleteExam(id: Long)

    // Exam Templates (Built-in & AI-Learned)
    @Query("SELECT * FROM exam_templates ORDER BY CASE WHEN sourceType = 'LEARNED' THEN 0 ELSE 1 END, createdAt DESC")
    fun observeTemplates(): Flow<List<ExamTemplateEntity>>

    @Query("SELECT * FROM exam_templates ORDER BY id ASC")
    suspend fun getAllTemplatesOnce(): List<ExamTemplateEntity>

    @Query("SELECT COUNT(*) FROM exam_templates")
    suspend fun countTemplates(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplate(template: ExamTemplateEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplates(templates: List<ExamTemplateEntity>)

    @Update
    suspend fun updateTemplate(template: ExamTemplateEntity)

    @Query("DELETE FROM exam_templates WHERE id = :id")
    suspend fun deleteTemplate(id: Long)

    @Query("DELETE FROM exam_templates")
    suspend fun clearTemplates()

    // AI Grading Sessions
    @Query("SELECT * FROM grading_sessions ORDER BY createdAt DESC")
    fun observeGradingSessions(): Flow<List<GradingSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGradingSession(session: GradingSessionEntity): Long

    @Update
    suspend fun updateGradingSession(session: GradingSessionEntity)

    @Query("DELETE FROM grading_sessions WHERE id = :id")
    suspend fun deleteGradingSession(id: Long)

    // AI Conversations & Messages
    @Query("SELECT * FROM ai_conversations ORDER BY updatedAt DESC")
    fun observeConversations(): Flow<List<AiConversationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversation(conversation: AiConversationEntity): Long

    @Update
    suspend fun updateConversation(conversation: AiConversationEntity)

    @Query("DELETE FROM ai_conversations WHERE id = :id")
    suspend fun deleteConversation(id: Long)

    @Query("SELECT * FROM ai_messages WHERE conversationId = :conversationId ORDER BY timestamp ASC")
    fun observeMessages(conversationId: Long): Flow<List<AiMessageEntity>>

    @Query("SELECT * FROM ai_messages WHERE conversationId = :conversationId ORDER BY timestamp ASC")
    suspend fun getMessagesOnce(conversationId: Long): List<AiMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: AiMessageEntity): Long

    @Update
    suspend fun updateMessage(message: AiMessageEntity)

    @Query("DELETE FROM ai_messages WHERE conversationId = :conversationId")
    suspend fun deleteMessagesForConversation(conversationId: Long)

    // Library Resources
    @Query("SELECT * FROM library_resources ORDER BY isFavorite DESC, createdAt DESC")
    fun observeLibraryResources(): Flow<List<LibraryResourceEntity>>

    @Query("SELECT * FROM library_resources")
    suspend fun getAllLibraryOnce(): List<LibraryResourceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLibraryResource(item: LibraryResourceEntity): Long

    @Update
    suspend fun updateLibraryResource(item: LibraryResourceEntity)

    @Query("DELETE FROM library_resources WHERE id = :id")
    suspend fun deleteLibraryResource(id: Long)

    // Document Studio
    @Query("SELECT * FROM document_items ORDER BY updatedAt DESC")
    fun observeDocuments(): Flow<List<DocumentItemEntity>>

    @Query("SELECT * FROM document_items")
    suspend fun getAllDocumentsOnce(): List<DocumentItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(doc: DocumentItemEntity): Long

    @Update
    suspend fun updateDocument(doc: DocumentItemEntity)

    @Query("DELETE FROM document_items WHERE id = :id")
    suspend fun deleteDocument(id: Long)

    // Schedule Events
    @Query("SELECT * FROM schedule_events ORDER BY dateIso ASC, startTime ASC")
    fun observeScheduleEvents(): Flow<List<ScheduleEventEntity>>

    @Query("SELECT * FROM schedule_events")
    suspend fun getAllScheduleOnce(): List<ScheduleEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScheduleEvent(event: ScheduleEventEntity): Long

    @Update
    suspend fun updateScheduleEvent(event: ScheduleEventEntity)

    @Query("DELETE FROM schedule_events WHERE id = :id")
    suspend fun deleteScheduleEvent(id: Long)

    // Audit Events
    @Query("SELECT * FROM audit_events ORDER BY createdAt DESC LIMIT 100")
    fun observeAuditEvents(): Flow<List<AuditEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditEvent(event: AuditEventEntity): Long

    // Wipe All User Data (Privacy / Account Deletion)
    @Query("DELETE FROM teacher_profiles")
    suspend fun clearProfiles()

    @Query("DELETE FROM school_classes")
    suspend fun clearClasses()

    @Query("DELETE FROM students")
    suspend fun clearStudents()

    @Query("DELETE FROM attendance_records")
    suspend fun clearAttendance()

    @Query("DELETE FROM assessment_categories")
    suspend fun clearCategories()

    @Query("DELETE FROM grade_entries")
    suspend fun clearGrades()

    @Query("DELETE FROM grade_audit_logs")
    suspend fun clearGradeAudits()

    @Query("DELETE FROM question_bank")
    suspend fun clearQuestions()

    @Query("DELETE FROM exam_papers")
    suspend fun clearExams()

    @Query("DELETE FROM grading_sessions")
    suspend fun clearGradingSessions()

    @Query("DELETE FROM ai_conversations")
    suspend fun clearConversations()

    @Query("DELETE FROM ai_messages")
    suspend fun clearMessages()

    @Query("DELETE FROM library_resources")
    suspend fun clearLibrary()

    @Query("DELETE FROM document_items")
    suspend fun clearDocuments()

    @Query("DELETE FROM schedule_events")
    suspend fun clearSchedule()

    @Query("DELETE FROM audit_events")
    suspend fun clearAudits()

    // Local On-Device AI Models
    @Query("SELECT * FROM local_ai_models ORDER BY isActive DESC, isBuiltInCatalog DESC, name ASC")
    fun observeLocalModels(): Flow<List<LocalAiModelEntity>>

    @Query("SELECT * FROM local_ai_models")
    suspend fun getAllLocalModelsOnce(): List<LocalAiModelEntity>

    @Query("SELECT * FROM local_ai_models WHERE modelId = :modelId LIMIT 1")
    suspend fun getLocalModelById(modelId: String): LocalAiModelEntity?

    @Query("SELECT * FROM local_ai_models WHERE isActive = 1 AND status = 'DOWNLOADED' LIMIT 1")
    suspend fun getActiveLocalModel(): LocalAiModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocalModel(model: LocalAiModelEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLocalModelsIfAbsent(models: List<LocalAiModelEntity>)

    @Query("UPDATE local_ai_models SET status = :status, downloadedBytes = :downloadedBytes, expectedSizeBytes = CASE WHEN :totalBytes > 0 THEN :totalBytes ELSE expectedSizeBytes END, errorMessage = :errorMessage, updatedAt = :now WHERE modelId = :modelId")
    suspend fun updateLocalModelProgress(
        modelId: String,
        status: String,
        downloadedBytes: Long,
        totalBytes: Long,
        errorMessage: String = "",
        now: Long = System.currentTimeMillis(),
    )

    @Query("UPDATE local_ai_models SET status = 'DOWNLOADED', localFilePath = :localPath, downloadedBytes = :sizeBytes, expectedSizeBytes = :sizeBytes, errorMessage = '', updatedAt = :now WHERE modelId = :modelId")
    suspend fun markLocalModelDownloaded(
        modelId: String,
        localPath: String,
        sizeBytes: Long,
        now: Long = System.currentTimeMillis(),
    )

    @Query("UPDATE local_ai_models SET authToken = :authToken, updatedAt = :now WHERE modelId = :modelId")
    suspend fun updateLocalModelAuthToken(
        modelId: String,
        authToken: String,
        now: Long = System.currentTimeMillis(),
    )

    @Query("UPDATE local_ai_models SET isActive = CASE WHEN modelId = :modelId THEN 1 ELSE 0 END")
    suspend fun setActiveLocalModel(modelId: String)

    @Query("UPDATE local_ai_models SET isActive = 0")
    suspend fun clearActiveLocalModel()

    @Query("DELETE FROM local_ai_models WHERE modelId = :modelId")
    suspend fun deleteLocalModel(modelId: String)
}

