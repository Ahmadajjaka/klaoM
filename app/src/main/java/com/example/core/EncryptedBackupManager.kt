package com.example.core

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.example.data.MoallemRepository
import com.example.database.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class FolderBackupEntry(
    val name: String,
    val uriString: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val isEncrypted: Boolean,
)

object BackupCodec {
    val MAGIC_HEADER: ByteArray = "MPRO1".toByteArray(Charsets.UTF_8)

    fun encryptJsonBytes(plainJsonBytes: ByteArray, passphrase: String): ByteArray {
        require(passphrase.length >= 4) { "كلمة مرور التشفير يجب أن تكون 4 أحرف على الأقل" }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val cipherText = cipher.doFinal(plainJsonBytes)
        return MAGIC_HEADER + salt + iv + cipherText
    }

    fun isEncryptedPayload(raw: ByteArray): Boolean =
        raw.size > 33 && raw.copyOfRange(0, 5).contentEquals(MAGIC_HEADER)

    fun decodePayloadToBytes(raw: ByteArray, passphrase: String?): ByteArray {
        return if (isEncryptedPayload(raw)) {
            val pass = passphrase.orEmpty()
            require(pass.length >= 4) { "هذه النسخة مشفّرة — يرجى إدخال كلمة المرور لفك التشفير" }
            val salt = raw.copyOfRange(5, 21)
            val iv = raw.copyOfRange(21, 33)
            val cipherText = raw.copyOfRange(33, raw.size)
            val key = deriveKey(pass, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            cipher.doFinal(cipherText)
        } else {
            raw
        }
    }

    fun decodePayloadToJson(raw: ByteArray, passphrase: String?): JSONObject {
        val plainBytes = decodePayloadToBytes(raw, passphrase)
        return JSONObject(String(plainBytes, Charsets.UTF_8))
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 65_536, 256)
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }
}

class EncryptedBackupManager(
    private val context: Context,
    private val dao: MoallemDao,
) {
    suspend fun getFolderDisplayName(folderUri: Uri): String = withContext(Dispatchers.IO) {
        val doc = DocumentFile.fromTreeUri(context, folderUri)
        doc?.name?.takeIf { it.isNotBlank() }
            ?: folderUri.lastPathSegment?.substringAfterLast(":")?.ifBlank { "مجلد النسخ الاحتياطي" }
            ?: "مجلد النسخ الاحتياطي"
    }

    suspend fun listBackupsInFolder(folderUri: Uri): Result<List<FolderBackupEntry>> = withContext(Dispatchers.IO) {
        try {
            val tree = DocumentFile.fromTreeUri(context, folderUri)
                ?: throw IllegalStateException("تعذر الوصول إلى المجلد المحدد — يرجى إعادة اختياره")
            if (!tree.canRead()) {
                throw IllegalStateException("انتهت صلاحية الوصول للمجلد — يرجى إعادة اختياره")
            }
            val files = tree.listFiles()
                .filter { it.isFile && (it.name.orEmpty().endsWith(".mpro", ignoreCase = true) || it.name.orEmpty().endsWith(".json", ignoreCase = true)) }
                .map { doc ->
                    val name = doc.name.orEmpty()
                    val encrypted = name.endsWith(".mpro", ignoreCase = true) && !name.endsWith(".mpro.json", ignoreCase = true)
                    FolderBackupEntry(
                        name = name,
                        uriString = doc.uri.toString(),
                        sizeBytes = doc.length(),
                        lastModifiedMs = doc.lastModified(),
                        isEncrypted = encrypted,
                    )
                }
                .sortedByDescending { it.lastModifiedMs }
            Result.success(files)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveBackupToFolder(
        folderUri: Uri,
        encrypted: Boolean,
        passphrase: String = "",
    ): Result<FolderBackupEntry> = withContext(Dispatchers.IO) {
        try {
            val tree = DocumentFile.fromTreeUri(context, folderUri)
                ?: throw IllegalStateException("يرجى اختيار مجلد نسخ احتياطي على الهاتف أولاً")
            if (!tree.canWrite()) {
                throw IllegalStateException("لا توجد صلاحية كتابة على المجلد — أعد اختياره")
            }
            val plainBytes = exportDatabaseToJson().toString(2).toByteArray(Charsets.UTF_8)
            val payloadBytes = if (encrypted) {
                BackupCodec.encryptJsonBytes(plainBytes, passphrase)
            } else {
                plainBytes
            }
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = if (encrypted) "MoallemPro_$ts.mpro" else "MoallemPro_$ts.mpro.json"
            val mime = if (encrypted) "application/octet-stream" else "application/json"

            val created = tree.createFile(mime, fileName)
                ?: throw IllegalStateException("تعذر إنشاء ملف النسخة داخل المجلد")

            context.contentResolver.openOutputStream(created.uri)?.use { it.write(payloadBytes) }
                ?: throw IllegalStateException("تعذر الكتابة إلى ملف النسخة")

            Result.success(
                FolderBackupEntry(
                    name = created.name ?: fileName,
                    uriString = created.uri.toString(),
                    sizeBytes = payloadBytes.size.toLong(),
                    lastModifiedMs = System.currentTimeMillis(),
                    isEncrypted = encrypted,
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun writeBackupToFileUri(uri: Uri, encrypted: Boolean, passphrase: String = ""): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val plainBytes = exportDatabaseToJson().toString(2).toByteArray(Charsets.UTF_8)
            val bytes = if (encrypted) BackupCodec.encryptJsonBytes(plainBytes, passphrase) else plainBytes
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: throw IllegalStateException("تعذر فتح ملف الوجهة للكتابة")
            Result.success(bytes.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun inspectIsEncryptedUri(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val header = ByteArray(5)
                val read = input.read(header)
                read == 5 && header.contentEquals(BackupCodec.MAGIC_HEADER)
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    suspend fun restoreBackupFromUri(uri: Uri, passphrase: String? = null): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("تعذر قراءة ملف النسخة الاحتياطية")
            require(raw.isNotEmpty()) { "ملف النسخة الاحتياطية فارغ" }
            val json = BackupCodec.decodePayloadToJson(raw, passphrase)
            val restored = importDatabaseFromJson(json)
            Result.success(restored)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteBackupFile(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            DocumentFile.fromSingleUri(context, uri)?.delete() ?: false
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun exportDatabaseToJson(): JSONObject {
        val root = JSONObject()
        root.put("app", "MoallemPro")
        root.put("version", 2)
        root.put("exportedAt", System.currentTimeMillis())

        val profilesArr = JSONArray()
        dao.getAllProfilesOnce().forEach { p ->
            profilesArr.put(JSONObject().apply {
                put("fullName", p.fullName); put("jobTitle", p.jobTitle); put("country", p.country)
                put("city", p.city); put("institution", p.institution); put("defaultCurriculum", p.defaultCurriculum)
                put("specialtiesCsv", p.specialtiesCsv); put("stagesCsv", p.stagesCsv)
                put("experienceYears", p.experienceYears); put("languagesCsv", p.languagesCsv)
                put("printHeader", p.printHeader); put("printFooter", p.printFooter); put("isActive", p.isActive)
            })
        }
        root.put("profiles", profilesArr)

        val classesArr = JSONArray()
        dao.getAllClassesOnce().forEach { c ->
            classesArr.put(JSONObject().apply {
                put("id", c.id); put("name", c.name); put("stage", c.stage); put("section", c.section)
                put("subject", c.subject); put("academicYear", c.academicYear)
                put("curriculumName", c.curriculumName); put("roomNumber", c.roomNumber); put("passPercentage", c.passPercentage)
            })
        }
        root.put("classes", classesArr)

        val studentsArr = JSONArray()
        dao.getAllStudentsOnce().forEach { s ->
            studentsArr.put(JSONObject().apply {
                put("id", s.id); put("classId", s.classId); put("internalCode", s.internalCode)
                put("fullName", s.fullName); put("contactPhone", s.contactPhone)
                put("guardianName", s.guardianName); put("guardianPhone", s.guardianPhone); put("notes", s.notes)
            })
        }
        root.put("students", studentsArr)

        val attArr = JSONArray()
        dao.getAllAttendanceOnce().forEach { a ->
            attArr.put(JSONObject().apply {
                put("classId", a.classId); put("studentId", a.studentId); put("dateIso", a.dateIso)
                put("periodLabel", a.periodLabel); put("status", a.status); put("note", a.note)
            })
        }
        root.put("attendance", attArr)

        val catArr = JSONArray()
        dao.getAllCategoriesOnce().forEach { cat ->
            catArr.put(JSONObject().apply {
                put("id", cat.id); put("classId", cat.classId); put("name", cat.name)
                put("categoryType", cat.categoryType); put("maxScore", cat.maxScore)
                put("weightPercent", cat.weightPercent); put("termName", cat.termName)
            })
        }
        root.put("categories", catArr)

        val gradeArr = JSONArray()
        dao.getAllGradesOnce().forEach { g ->
            gradeArr.put(JSONObject().apply {
                put("classId", g.classId); put("studentId", g.studentId); put("categoryId", g.categoryId)
                put("score", g.score); put("maxScore", g.maxScore); put("notes", g.notes)
            })
        }
        root.put("grades", gradeArr)

        val qArr = JSONArray()
        dao.getAllQuestionsOnce().forEach { q ->
            qArr.put(JSONObject().apply {
                put("country", q.country); put("curriculum", q.curriculum); put("stage", q.stage)
                put("gradeLevel", q.gradeLevel); put("subject", q.subject); put("unitName", q.unitName)
                put("questionType", q.questionType); put("difficulty", q.difficulty); put("points", q.points)
                put("questionText", q.questionText); put("optionsJson", q.optionsJson)
                put("correctAnswer", q.correctAnswer); put("rubric", q.rubric); put("tagsCsv", q.tagsCsv)
            })
        }
        root.put("questions", qArr)

        val examArr = JSONArray()
        dao.getAllExamsOnce().forEach { e ->
            examArr.put(JSONObject().apply {
                put("title", e.title); put("country", e.country); put("curriculum", e.curriculum)
                put("stage", e.stage); put("gradeLevel", e.gradeLevel); put("subject", e.subject)
                put("unitName", e.unitName); put("totalScore", e.totalScore); put("durationMinutes", e.durationMinutes)
                put("difficulty", e.difficulty); put("schoolHeader", e.schoolHeader); put("teacherName", e.teacherName)
                put("questionsJson", e.questionsJson); put("answerKeyJson", e.answerKeyJson); put("variantsJson", e.variantsJson)
                put("questionLanguage", e.questionLanguage); put("numeralStyle", e.numeralStyle)
                put("templateName", e.templateName); put("styleBlueprint", e.styleBlueprint)
            })
        }
        root.put("exams", examArr)

        val tplArr = JSONArray()
        dao.getAllTemplatesOnce().forEach { t ->
            tplArr.put(JSONObject().apply {
                put("name", t.name); put("sourceType", t.sourceType); put("category", t.category)
                put("questionLanguage", t.questionLanguage); put("numeralStyle", t.numeralStyle)
                put("headerStructure", t.headerStructure); put("footerStructure", t.footerStructure)
                put("blueprintPrompt", t.blueprintPrompt); put("sampleExtractedText", t.sampleExtractedText)
                put("questionTypesCsv", t.questionTypesCsv)
            })
        }
        root.put("examTemplates", tplArr)

        val libArr = JSONArray()
        dao.getAllLibraryOnce().forEach { l ->
            libArr.put(JSONObject().apply {
                put("title", l.title); put("resourceType", l.resourceType); put("country", l.country)
                put("curriculum", l.curriculum); put("stage", l.stage); put("gradeLevel", l.gradeLevel)
                put("subject", l.subject); put("folderName", l.folderName); put("contentText", l.contentText)
                put("isFavorite", l.isFavorite)
            })
        }
        root.put("library", libArr)

        val docsArr = JSONArray()
        dao.getAllDocumentsOnce().forEach { d ->
            docsArr.put(JSONObject().apply {
                put("title", d.title); put("templateType", d.templateType); put("schoolHeader", d.schoolHeader)
                put("footerText", d.footerText); put("bodyText", d.bodyText); put("tableCsv", d.tableCsv)
                put("equationsText", d.equationsText)
            })
        }
        root.put("documents", docsArr)

        val schedArr = JSONArray()
        dao.getAllScheduleOnce().forEach { sc ->
            schedArr.put(JSONObject().apply {
                put("title", sc.title); put("eventType", sc.eventType); put("dateIso", sc.dateIso)
                put("startTime", sc.startTime); put("endTime", sc.endTime); put("subjectName", sc.subjectName)
                put("notes", sc.notes); put("isCompleted", sc.isCompleted)
            })
        }
        root.put("schedule", schedArr)

        return root
    }

    private suspend fun importDatabaseFromJson(root: JSONObject): Int {
        var count = 0

        // Clear existing data cleanly so restoring from a backup does not duplicate records
        dao.clearProfiles()
        dao.clearClasses()
        dao.clearStudents()
        dao.clearAttendance()
        dao.clearCategories()
        dao.clearGrades()
        dao.clearQuestions()
        dao.clearExams()
        dao.clearLibrary()
        dao.clearDocuments()
        dao.clearSchedule()
        dao.clearTemplates()

        val classIdMap = mutableMapOf<Long, Long>()
        val studentIdMap = mutableMapOf<Long, Long>()
        val categoryIdMap = mutableMapOf<Long, Long>()

        val profiles = root.optJSONArray("profiles") ?: JSONArray()
        for (i in 0 until profiles.length()) {
            val o = profiles.getJSONObject(i)
            dao.insertProfile(
                TeacherProfileEntity(
                    fullName = o.optString("fullName"),
                    jobTitle = o.optString("jobTitle"),
                    country = o.optString("country", "سوريا"),
                    city = o.optString("city"),
                    institution = o.optString("institution"),
                    defaultCurriculum = o.optString("defaultCurriculum", "المنهاج السوري الرسمي"),
                    specialtiesCsv = o.optString("specialtiesCsv"),
                    stagesCsv = o.optString("stagesCsv"),
                    experienceYears = o.optInt("experienceYears", 0),
                    languagesCsv = o.optString("languagesCsv", "العربية"),
                    printHeader = o.optString("printHeader"),
                    printFooter = o.optString("printFooter"),
                    isActive = o.optBoolean("isActive", i == 0),
                )
            )
            count++
        }

        val classes = root.optJSONArray("classes") ?: JSONArray()
        for (i in 0 until classes.length()) {
            val o = classes.getJSONObject(i)
            val oldId = o.optLong("id", 0L)
            val newId = dao.insertClass(
                SchoolClassEntity(
                    name = o.optString("name"),
                    stage = o.optString("stage"),
                    section = o.optString("section", "أ"),
                    subject = o.optString("subject"),
                    academicYear = o.optString("academicYear", "2026-2027"),
                    curriculumName = o.optString("curriculumName", "المنهاج السوري الرسمي"),
                    roomNumber = o.optString("roomNumber"),
                    passPercentage = o.optDouble("passPercentage", 60.0),
                )
            )
            if (oldId != 0L) classIdMap[oldId] = newId
            count++
        }

        val students = root.optJSONArray("students") ?: JSONArray()
        for (i in 0 until students.length()) {
            val o = students.getJSONObject(i)
            val oldId = o.optLong("id", 0L)
            val mappedClass = classIdMap[o.optLong("classId", 0L)] ?: continue
            val newId = dao.insertStudent(
                StudentEntity(
                    classId = mappedClass,
                    internalCode = o.optString("internalCode"),
                    fullName = o.optString("fullName"),
                    contactPhone = o.optString("contactPhone"),
                    guardianName = o.optString("guardianName"),
                    guardianPhone = o.optString("guardianPhone"),
                    notes = o.optString("notes"),
                )
            )
            if (oldId != 0L) studentIdMap[oldId] = newId
            count++
        }

        val cats = root.optJSONArray("categories") ?: JSONArray()
        for (i in 0 until cats.length()) {
            val o = cats.getJSONObject(i)
            val oldId = o.optLong("id", 0L)
            val mappedClass = classIdMap[o.optLong("classId", 0L)] ?: continue
            val newId = dao.insertCategory(
                AssessmentCategoryEntity(
                    classId = mappedClass,
                    name = o.optString("name"),
                    categoryType = o.optString("categoryType", "DAILY"),
                    maxScore = o.optDouble("maxScore", 20.0),
                    weightPercent = o.optDouble("weightPercent", 20.0),
                    termName = o.optString("termName", "الفصل الأول"),
                )
            )
            if (oldId != 0L) categoryIdMap[oldId] = newId
            count++
        }

        val grades = root.optJSONArray("grades") ?: JSONArray()
        for (i in 0 until grades.length()) {
            val o = grades.getJSONObject(i)
            val mappedClass = classIdMap[o.optLong("classId", 0L)] ?: continue
            val mappedStudent = studentIdMap[o.optLong("studentId", 0L)] ?: continue
            val mappedCat = categoryIdMap[o.optLong("categoryId", 0L)] ?: continue
            dao.insertGrade(
                GradeEntryEntity(
                    classId = mappedClass,
                    studentId = mappedStudent,
                    categoryId = mappedCat,
                    score = o.optDouble("score", 0.0),
                    maxScore = o.optDouble("maxScore", 20.0),
                    notes = o.optString("notes"),
                )
            )
            count++
        }

        val att = root.optJSONArray("attendance") ?: JSONArray()
        for (i in 0 until att.length()) {
            val o = att.getJSONObject(i)
            val mappedClass = classIdMap[o.optLong("classId", 0L)] ?: continue
            val mappedStudent = studentIdMap[o.optLong("studentId", 0L)] ?: continue
            dao.insertAttendance(
                AttendanceRecordEntity(
                    classId = mappedClass,
                    studentId = mappedStudent,
                    dateIso = o.optString("dateIso", MoallemRepository.todayIso()),
                    periodLabel = o.optString("periodLabel", "الحصة 1"),
                    status = o.optString("status", "PRESENT"),
                    note = o.optString("note"),
                )
            )
            count++
        }

        val questions = root.optJSONArray("questions") ?: JSONArray()
        for (i in 0 until questions.length()) {
            val o = questions.getJSONObject(i)
            dao.insertQuestion(
                QuestionBankEntity(
                    country = o.optString("country", "سوريا"),
                    curriculum = o.optString("curriculum", "المنهاج السوري الرسمي"),
                    stage = o.optString("stage"),
                    gradeLevel = o.optString("gradeLevel"),
                    subject = o.optString("subject"),
                    unitName = o.optString("unitName"),
                    questionType = o.optString("questionType", "MCQ"),
                    difficulty = o.optString("difficulty", "متوسط"),
                    points = o.optDouble("points", 2.0),
                    questionText = o.optString("questionText"),
                    optionsJson = o.optString("optionsJson", "[]"),
                    correctAnswer = o.optString("correctAnswer"),
                    rubric = o.optString("rubric"),
                    tagsCsv = o.optString("tagsCsv"),
                )
            )
            count++
        }

        val exams = root.optJSONArray("exams") ?: JSONArray()
        for (i in 0 until exams.length()) {
            val o = exams.getJSONObject(i)
            dao.insertExam(
                ExamPaperEntity(
                    title = o.optString("title"),
                    country = o.optString("country", "سوريا"),
                    curriculum = o.optString("curriculum", "المنهاج السوري الرسمي"),
                    stage = o.optString("stage"),
                    gradeLevel = o.optString("gradeLevel"),
                    subject = o.optString("subject"),
                    unitName = o.optString("unitName"),
                    totalScore = o.optDouble("totalScore", 40.0),
                    durationMinutes = o.optInt("durationMinutes", 60),
                    difficulty = o.optString("difficulty", "متوسط"),
                    schoolHeader = o.optString("schoolHeader"),
                    teacherName = o.optString("teacherName"),
                    questionsJson = o.optString("questionsJson", "[]"),
                    answerKeyJson = o.optString("answerKeyJson", "[]"),
                    variantsJson = o.optString("variantsJson", "[]"),
                    questionLanguage = o.optString("questionLanguage", "AR"),
                    numeralStyle = o.optString("numeralStyle", "WESTERN"),
                    templateName = o.optString("templateName", ""),
                    styleBlueprint = o.optString("styleBlueprint", ""),
                )
            )
            count++
        }

        val templates = root.optJSONArray("examTemplates") ?: JSONArray()
        for (i in 0 until templates.length()) {
            val o = templates.getJSONObject(i)
            dao.insertTemplate(
                ExamTemplateEntity(
                    name = o.optString("name"),
                    sourceType = o.optString("sourceType", "LEARNED"),
                    category = o.optString("category", "عام"),
                    questionLanguage = o.optString("questionLanguage", "AR"),
                    numeralStyle = o.optString("numeralStyle", "WESTERN"),
                    headerStructure = o.optString("headerStructure"),
                    footerStructure = o.optString("footerStructure"),
                    blueprintPrompt = o.optString("blueprintPrompt"),
                    sampleExtractedText = o.optString("sampleExtractedText"),
                    questionTypesCsv = o.optString("questionTypesCsv"),
                )
            )
            count++
        }

        val library = root.optJSONArray("library") ?: JSONArray()
        for (i in 0 until library.length()) {
            val o = library.getJSONObject(i)
            dao.insertLibraryResource(
                LibraryResourceEntity(
                    title = o.optString("title"),
                    resourceType = o.optString("resourceType", "SUMMARY"),
                    country = o.optString("country", "سوريا"),
                    curriculum = o.optString("curriculum", "المنهاج السوري الرسمي"),
                    stage = o.optString("stage"),
                    gradeLevel = o.optString("gradeLevel"),
                    subject = o.optString("subject"),
                    folderName = o.optString("folderName", "عام"),
                    contentText = o.optString("contentText"),
                    isFavorite = o.optBoolean("isFavorite", false),
                )
            )
            count++
        }

        val docs = root.optJSONArray("documents") ?: JSONArray()
        for (i in 0 until docs.length()) {
            val o = docs.getJSONObject(i)
            dao.insertDocument(
                DocumentItemEntity(
                    title = o.optString("title"),
                    templateType = o.optString("templateType", "WORKSHEET"),
                    schoolHeader = o.optString("schoolHeader"),
                    footerText = o.optString("footerText"),
                    bodyText = o.optString("bodyText"),
                    tableCsv = o.optString("tableCsv"),
                    equationsText = o.optString("equationsText"),
                )
            )
            count++
        }

        val schedule = root.optJSONArray("schedule") ?: JSONArray()
        for (i in 0 until schedule.length()) {
            val o = schedule.getJSONObject(i)
            dao.insertScheduleEvent(
                ScheduleEventEntity(
                    title = o.optString("title"),
                    eventType = o.optString("eventType", "LESSON"),
                    dateIso = o.optString("dateIso", MoallemRepository.todayIso()),
                    startTime = o.optString("startTime", "08:00"),
                    endTime = o.optString("endTime", "08:45"),
                    subjectName = o.optString("subjectName"),
                    notes = o.optString("notes"),
                    isCompleted = o.optBoolean("isCompleted", false),
                )
            )
            count++
        }
        return count
    }
}
