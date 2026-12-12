package com.example.data

import com.example.database.*
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StudentComputedSummary(
    val student: StudentEntity,
    val totalScore: Double,
    val totalMaxScore: Double,
    val weightedPercent: Double,
    val passed: Boolean,
    val rank: Int,
    val attendancePercent: Double,
    val absenceCount: Int,
    val lateCount: Int,
    val performanceBand: String,
)

data class ClassAnalyticsSummary(
    val schoolClass: SchoolClassEntity,
    val studentCount: Int,
    val averagePercent: Double,
    val passRate: Double,
    val failRate: Double,
    val highestPercent: Double,
    val lowestPercent: Double,
    val attendanceRate: Double,
    val distributionBuckets: List<Pair<String, Int>>,
    val supportNeededStudents: List<StudentComputedSummary>,
    val chronicAbsentStudents: List<StudentComputedSummary>,
    val rankedStudents: List<StudentComputedSummary>,
)

class MoallemRepository(private val dao: MoallemDao) {
    val profiles: Flow<List<TeacherProfileEntity>> = dao.observeProfiles()
    val curricula: Flow<List<CurriculumEntity>> = dao.observeCurricula()
    val classes: Flow<List<SchoolClassEntity>> = dao.observeClasses()
    val allStudents: Flow<List<StudentEntity>> = dao.observeAllStudents()
    val allAttendance: Flow<List<AttendanceRecordEntity>> = dao.observeAllAttendance()
    val allCategories: Flow<List<AssessmentCategoryEntity>> = dao.observeAllCategories()
    val allGrades: Flow<List<GradeEntryEntity>> = dao.observeAllGrades()
    val gradeAuditLogs: Flow<List<GradeAuditLogEntity>> = dao.observeGradeAuditLogs()
    val questions: Flow<List<QuestionBankEntity>> = dao.observeQuestions()
    val exams: Flow<List<ExamPaperEntity>> = dao.observeExams()
    val gradingSessions: Flow<List<GradingSessionEntity>> = dao.observeGradingSessions()
    val conversations: Flow<List<AiConversationEntity>> = dao.observeConversations()
    val libraryResources: Flow<List<LibraryResourceEntity>> = dao.observeLibraryResources()
    val documents: Flow<List<DocumentItemEntity>> = dao.observeDocuments()
    val scheduleEvents: Flow<List<ScheduleEventEntity>> = dao.observeScheduleEvents()
    val auditEvents: Flow<List<AuditEventEntity>> = dao.observeAuditEvents()
    val examTemplates: Flow<List<ExamTemplateEntity>> = dao.observeTemplates()

    suspend fun ensureBuiltInCurricula() {
        if (dao.countCurricula() == 0) {
            dao.insertCurricula(MoallemDatabase.BUILTIN_CURRICULA)
        }
    }

    suspend fun ensureBuiltInTemplates() {
        if (dao.countTemplates() == 0) {
            dao.insertTemplates(MoallemDatabase.BUILTIN_EXAM_TEMPLATES)
        }
    }

    suspend fun saveExamTemplate(template: ExamTemplateEntity): Long {
        val id = if (template.id == 0L) {
            dao.insertTemplate(template)
        } else {
            dao.updateTemplate(template)
            template.id
        }
        logAudit("TEMPLATE_SAVE", "حفظ قالب امتحان: ${template.name}")
        return id
    }

    suspend fun deleteExamTemplate(id: Long) {
        dao.deleteTemplate(id)
        logAudit("TEMPLATE_DELETE", "حذف قالب امتحان #$id")
    }

    suspend fun addCurriculum(country: String, name: String, stagesCsv: String, subjectsCsv: String): Long {
        val id = dao.insertCurriculum(
            CurriculumEntity(
                country = country.trim(),
                name = name.trim(),
                stagesCsv = stagesCsv.trim(),
                subjectsCsv = subjectsCsv.trim(),
                isBuiltIn = false,
            )
        )
        logAudit("CURRICULUM_ADD", "إضافة منهاج: $name ($country)")
        return id
    }

    // Profiles
    suspend fun saveProfile(profile: TeacherProfileEntity, setActive: Boolean = true): Long {
        val id = if (profile.id == 0L) {
            dao.insertProfile(profile.copy(isActive = setActive))
        } else {
            dao.updateProfile(profile)
            profile.id
        }
        if (setActive) dao.setActiveProfile(id)
        logAudit("PROFILE_SAVE", "حفظ ملف المدرس: ${profile.fullName}")
        return id
    }

    suspend fun switchActiveProfile(profileId: Long) {
        dao.setActiveProfile(profileId)
    }

    suspend fun deleteProfile(profileId: Long) {
        dao.deleteProfile(profileId)
        logAudit("PROFILE_DELETE", "حذف ملف مدرس رقم #$profileId")
    }

    // Classes & Students
    suspend fun saveClass(schoolClass: SchoolClassEntity): Long {
        val id = if (schoolClass.id == 0L) {
            val newId = dao.insertClass(schoolClass)
            // Seed default customizable assessment categories for immediate gradebook readiness
            dao.insertCategory(AssessmentCategoryEntity(classId = newId, name = "مذاكرة يومية", categoryType = "DAILY", maxScore = 20.0, weightPercent = 20.0))
            dao.insertCategory(AssessmentCategoryEntity(classId = newId, name = "الواجبات والمشاركة", categoryType = "HOMEWORK", maxScore = 20.0, weightPercent = 20.0))
            dao.insertCategory(AssessmentCategoryEntity(classId = newId, name = "الاختبار الفصلي", categoryType = "TERM", maxScore = 60.0, weightPercent = 60.0))
            logAudit("CLASS_CREATE", "إنشاء صف: ${schoolClass.name} - ${schoolClass.subject}")
            newId
        } else {
            dao.updateClass(schoolClass)
            schoolClass.id
        }
        return id
    }

    suspend fun deleteClass(classId: Long, className: String) {
        dao.deleteStudentsByClass(classId)
        dao.deleteClass(classId)
        logAudit("CLASS_DELETE", "حذف صف وطلابه: $className")
    }

    fun observeStudentsByClass(classId: Long): Flow<List<StudentEntity>> = dao.observeStudentsByClass(classId)

    suspend fun saveStudent(student: StudentEntity): Long {
        return if (student.id == 0L) {
            val code = student.internalCode.ifBlank { "ST-${(System.currentTimeMillis() % 10000).toString().padStart(4, '0')}" }
            dao.insertStudent(student.copy(internalCode = code))
        } else {
            dao.updateStudent(student)
            student.id
        }
    }

    suspend fun importStudentsFromCsv(classId: Long, csvText: String): Int {
        val lines = csvText.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return 0
        val startIndex = if (lines.first().contains("الاسم") || lines.first().lowercase().contains("name")) 1 else 0
        val toInsert = mutableListOf<StudentEntity>()
        for (i in startIndex until lines.size) {
            val cols = lines[i].split(",", ";", "\t").map { it.trim().trim('"') }
            val name = cols.getOrNull(0).orEmpty()
            if (name.isBlank()) continue
            val code = cols.getOrNull(1).orEmpty().ifBlank { "ST-${1000 + i}" }
            val phone = cols.getOrNull(2).orEmpty()
            val guardian = cols.getOrNull(3).orEmpty()
            val notes = cols.getOrNull(4).orEmpty()
            toInsert.add(
                StudentEntity(
                    classId = classId,
                    internalCode = code,
                    fullName = name,
                    contactPhone = phone,
                    guardianName = guardian,
                    notes = notes,
                )
            )
        }
        if (toInsert.isNotEmpty()) {
            dao.insertStudents(toInsert)
            logAudit("STUDENT_IMPORT", "استيراد ${toInsert.size} طالب إلى الصف #$classId")
        }
        return toInsert.size
    }

    suspend fun deleteStudent(student: StudentEntity) {
        dao.deleteStudent(student.id)
        logAudit("STUDENT_DELETE", "حذف الطالب: ${student.fullName}")
    }

    suspend fun deleteStudents(students: List<StudentEntity>) {
        students.forEach { dao.deleteStudent(it.id) }
        logAudit("STUDENT_BULK_DELETE", "حذف ${students.size} طلاب بشكل جماعي")
    }

    // Attendance
    suspend fun setAttendance(
        classId: Long,
        studentId: Long,
        dateIso: String,
        periodLabel: String,
        status: String,
        note: String = "",
    ) {
        dao.deleteAttendanceForSlot(classId, studentId, dateIso, periodLabel)
        dao.insertAttendance(
            AttendanceRecordEntity(
                classId = classId,
                studentId = studentId,
                dateIso = dateIso,
                periodLabel = periodLabel,
                status = status,
                note = note,
            )
        )
    }

    suspend fun markAllAttendance(
        classId: Long,
        students: List<StudentEntity>,
        dateIso: String,
        periodLabel: String,
        status: String,
    ) {
        students.forEach { st ->
            dao.deleteAttendanceForSlot(classId, st.id, dateIso, periodLabel)
        }
        val batch = students.map { st ->
            AttendanceRecordEntity(
                classId = classId,
                studentId = st.id,
                dateIso = dateIso,
                periodLabel = periodLabel,
                status = status,
            )
        }
        dao.insertAttendanceBatch(batch)
        logAudit("ATTENDANCE_BULK", "تسجيل حضور جماعي ($status) لـ ${students.size} طالب بتاريخ $dateIso")
    }

    // Grades & Categories
    suspend fun saveCategory(category: AssessmentCategoryEntity): Long {
        return if (category.id == 0L) dao.insertCategory(category) else {
            dao.updateCategory(category)
            category.id
        }
    }

    suspend fun deleteCategory(id: Long) = dao.deleteCategory(id)

    suspend fun recordGrade(
        classId: Long,
        student: StudentEntity,
        category: AssessmentCategoryEntity,
        newScore: Double,
        notes: String = "",
        reason: String = "تحديث العلامة",
    ) {
        val clamped = newScore.coerceIn(0.0, category.maxScore)
        val existing = dao.findGrade(student.id, category.id)
        if (existing != null) {
            dao.updateGrade(
                existing.copy(
                    score = clamped,
                    maxScore = category.maxScore,
                    notes = notes,
                    updatedAt = System.currentTimeMillis(),
                )
            )
            if (existing.score != clamped) {
                dao.insertGradeAuditLog(
                    GradeAuditLogEntity(
                        gradeEntryId = existing.id,
                        studentId = student.id,
                        studentName = student.fullName,
                        categoryName = category.name,
                        oldScore = existing.score,
                        newScore = clamped,
                        reason = reason,
                    )
                )
            }
        } else {
            val newId = dao.insertGrade(
                GradeEntryEntity(
                    classId = classId,
                    studentId = student.id,
                    categoryId = category.id,
                    score = clamped,
                    maxScore = category.maxScore,
                    notes = notes,
                )
            )
            dao.insertGradeAuditLog(
                GradeAuditLogEntity(
                    gradeEntryId = newId,
                    studentId = student.id,
                    studentName = student.fullName,
                    categoryName = category.name,
                    oldScore = 0.0,
                    newScore = clamped,
                    reason = "إدخال أولي",
                )
            )
        }
    }

    // Question Bank & Exams
    suspend fun saveQuestion(question: QuestionBankEntity): Long {
        return if (question.id == 0L) dao.insertQuestion(question) else {
            dao.updateQuestion(question)
            question.id
        }
    }

    suspend fun saveQuestions(items: List<QuestionBankEntity>) = dao.insertQuestions(items)
    suspend fun deleteQuestion(id: Long) = dao.deleteQuestion(id)
    suspend fun saveExam(exam: ExamPaperEntity): Long {
        val id = if (exam.id == 0L) dao.insertExam(exam) else {
            dao.updateExam(exam)
            exam.id
        }
        logAudit("EXAM_SAVE", "حفظ امتحان: ${exam.title}")
        return id
    }
    suspend fun deleteExam(id: Long) = dao.deleteExam(id)

    // AI Grading Sessions
    suspend fun saveGradingSession(session: GradingSessionEntity): Long {
        return if (session.id == 0L) dao.insertGradingSession(session) else {
            dao.updateGradingSession(session)
            session.id
        }
    }

    suspend fun deleteGradingSession(id: Long) = dao.deleteGradingSession(id)

    // AI Conversations
    fun observeMessages(conversationId: Long): Flow<List<AiMessageEntity>> = dao.observeMessages(conversationId)
    suspend fun getMessagesOnce(conversationId: Long): List<AiMessageEntity> = dao.getMessagesOnce(conversationId)
    suspend fun createConversation(taskCategory: String, title: String, subjectContext: String): Long =
        dao.insertConversation(AiConversationEntity(taskCategory = taskCategory, title = title, subjectContext = subjectContext))
    suspend fun touchConversation(conv: AiConversationEntity) = dao.updateConversation(conv.copy(updatedAt = System.currentTimeMillis()))
    suspend fun deleteConversation(id: Long) {
        dao.deleteMessagesForConversation(id)
        dao.deleteConversation(id)
    }
    suspend fun insertMessage(msg: AiMessageEntity): Long = dao.insertMessage(msg)
    suspend fun updateMessage(msg: AiMessageEntity) = dao.updateMessage(msg)

    // Library
    suspend fun saveLibraryResource(item: LibraryResourceEntity): Long {
        return if (item.id == 0L) dao.insertLibraryResource(item) else {
            dao.updateLibraryResource(item)
            item.id
        }
    }
    suspend fun deleteLibraryResource(id: Long) = dao.deleteLibraryResource(id)

    // Documents
    suspend fun saveDocument(doc: DocumentItemEntity): Long {
        val updated = doc.copy(updatedAt = System.currentTimeMillis())
        return if (doc.id == 0L) dao.insertDocument(updated) else {
            dao.updateDocument(updated)
            doc.id
        }
    }
    suspend fun deleteDocument(id: Long) = dao.deleteDocument(id)

    // Schedule
    suspend fun saveScheduleEvent(event: ScheduleEventEntity): Long {
        return if (event.id == 0L) dao.insertScheduleEvent(event) else {
            dao.updateScheduleEvent(event)
            event.id
        }
    }
    suspend fun deleteScheduleEvent(id: Long) = dao.deleteScheduleEvent(id)

    // Audit & Wipe
    suspend fun logAudit(actionType: String, summary: String) {
        dao.insertAuditEvent(AuditEventEntity(actionType = actionType, summary = summary))
    }

    suspend fun wipeAllLocalData() {
        dao.clearProfiles()
        dao.clearClasses()
        dao.clearStudents()
        dao.clearAttendance()
        dao.clearCategories()
        dao.clearGrades()
        dao.clearGradeAudits()
        dao.clearQuestions()
        dao.clearExams()
        dao.clearGradingSessions()
        dao.clearConversations()
        dao.clearMessages()
        dao.clearLibrary()
        dao.clearDocuments()
        dao.clearSchedule()
        dao.clearAudits()
        dao.clearTemplates()
    }

    // Pure real-data analytics computation
    fun computeClassAnalytics(
        schoolClass: SchoolClassEntity,
        students: List<StudentEntity>,
        categories: List<AssessmentCategoryEntity>,
        grades: List<GradeEntryEntity>,
        attendance: List<AttendanceRecordEntity>,
    ): ClassAnalyticsSummary {
        val classStudents = students.filter { it.classId == schoolClass.id }
        val classCats = categories.filter { it.classId == schoolClass.id }
        val catById = classCats.associateBy { it.id }

        val rawSummaries = classStudents.map { student ->
            val stGrades = grades.filter { it.studentId == student.id && it.classId == schoolClass.id }
            val totalScore = stGrades.sumOf { it.score }
            val totalMax = stGrades.sumOf { it.maxScore }
            val weightedPercent = if (stGrades.isNotEmpty()) {
                val totalWeight = stGrades.mapNotNull { catById[it.categoryId]?.weightPercent }.sum()
                if (totalWeight > 0.0) {
                    stGrades.sumOf { g ->
                        val w = catById[g.categoryId]?.weightPercent ?: 0.0
                        val ratio = if (g.maxScore > 0) g.score / g.maxScore else 0.0
                        ratio * w
                    } / totalWeight * 100.0
                } else if (totalMax > 0.0) {
                    (totalScore / totalMax) * 100.0
                } else 0.0
            } else 0.0

            val stAtt = attendance.filter { it.studentId == student.id && it.classId == schoolClass.id }
            val presentOrExcused = stAtt.count { it.status == "PRESENT" || it.status == "LATE" }
            val absences = stAtt.count { it.status == "ABSENT" }
            val lates = stAtt.count { it.status == "LATE" }
            val attPct = if (stAtt.isEmpty()) 100.0 else (presentOrExcused.toDouble() / stAtt.size) * 100.0

            val band = when {
                stGrades.isEmpty() -> "بدون علامات"
                weightedPercent >= 90.0 -> "ممتاز"
                weightedPercent >= 80.0 -> "جيد جداً"
                weightedPercent >= 70.0 -> "جيد"
                weightedPercent >= schoolClass.passPercentage -> "مقبول"
                else -> "يحتاج دعم"
            }

            StudentComputedSummary(
                student = student,
                totalScore = totalScore,
                totalMaxScore = totalMax,
                weightedPercent = weightedPercent,
                passed = stGrades.isEmpty() || weightedPercent >= schoolClass.passPercentage,
                rank = 0,
                attendancePercent = attPct,
                absenceCount = absences,
                lateCount = lates,
                performanceBand = band,
            )
        }

        val gradedStudents = rawSummaries.filter { it.totalMaxScore > 0.0 }
        val ranked = rawSummaries
            .sortedByDescending { it.weightedPercent }
            .mapIndexed { index, item -> item.copy(rank = index + 1) }

        val avgPct = if (gradedStudents.isNotEmpty()) gradedStudents.map { it.weightedPercent }.average() else 0.0
        val passCount = gradedStudents.count { it.weightedPercent >= schoolClass.passPercentage }
        val passRate = if (gradedStudents.isNotEmpty()) (passCount.toDouble() / gradedStudents.size) * 100.0 else 0.0
        val failRate = if (gradedStudents.isNotEmpty()) 100.0 - passRate else 0.0
        val highest = gradedStudents.maxOfOrNull { it.weightedPercent } ?: 0.0
        val lowest = gradedStudents.minOfOrNull { it.weightedPercent } ?: 0.0

        val classAtt = attendance.filter { it.classId == schoolClass.id }
        val overallAtt = if (classAtt.isEmpty()) 100.0 else {
            classAtt.count { it.status == "PRESENT" || it.status == "LATE" }.toDouble() / classAtt.size * 100.0
        }

        val buckets = listOf(
            "90-100" to gradedStudents.count { it.weightedPercent >= 90.0 },
            "80-89" to gradedStudents.count { it.weightedPercent in 80.0..89.99 },
            "70-79" to gradedStudents.count { it.weightedPercent in 70.0..79.99 },
            "60-69" to gradedStudents.count { it.weightedPercent in 60.0..69.99 },
            "<60" to gradedStudents.count { it.weightedPercent < 60.0 },
        )

        return ClassAnalyticsSummary(
            schoolClass = schoolClass,
            studentCount = classStudents.size,
            averagePercent = avgPct,
            passRate = passRate,
            failRate = failRate,
            highestPercent = highest,
            lowestPercent = lowest,
            attendanceRate = overallAtt,
            distributionBuckets = buckets,
            supportNeededStudents = ranked.filter { it.totalMaxScore > 0 && it.weightedPercent < schoolClass.passPercentage },
            chronicAbsentStudents = ranked.filter { it.absenceCount >= 3 || (it.attendancePercent < 80.0 && it.absenceCount > 0) },
            rankedStudents = ranked,
        )
    }

    companion object {
        fun todayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
}
