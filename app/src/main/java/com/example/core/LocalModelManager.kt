package com.example.core

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import androidx.documentfile.provider.DocumentFile
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.database.LocalAiModelEntity
import com.example.database.MoallemDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class LocalModelManager(
    private val context: Context,
    private val dao: MoallemDao,
) {
    val models: Flow<List<LocalAiModelEntity>> = dao.observeLocalModels()

    private val workManager: WorkManager by lazy { WorkManager.getInstance(context.applicationContext) }

    fun modelsDir(): File = File(context.filesDir, "ai_models").apply { mkdirs() }

    suspend fun ensureBuiltInCatalog() {
        dao.insertLocalModelsIfAbsent(BUILTIN_MODEL_CATALOG)
        // Reconcile files on disk in case a file was removed or completed previously
        dao.getAllLocalModelsOnce().forEach { model ->
            if (model.status == "DOWNLOADED" && (model.localFilePath.isBlank() || !File(model.localFilePath).exists())) {
                dao.updateLocalModelProgress(model.modelId, "NOT_DOWNLOADED", 0L, model.expectedSizeBytes, "")
            }
        }
    }

    suspend fun startOrResumeDownload(model: LocalAiModelEntity): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val freeBytes = availableStorageBytes()
            val neededBytes = (model.expectedSizeBytes - model.downloadedBytes).coerceAtLeast(50L * 1024 * 1024)
            if (model.expectedSizeBytes > 0 && freeBytes < neededBytes + 150L * 1024 * 1024) {
                return@withContext Result.failure(
                    IllegalStateException("مساحة التخزين غير كافية. المتاح ${formatSize(freeBytes)} والمطلوب ${formatSize(neededBytes)}")
                )
            }

            dao.updateLocalModelProgress(
                modelId = model.modelId,
                status = "QUEUED",
                downloadedBytes = model.downloadedBytes,
                totalBytes = model.expectedSizeBytes,
                errorMessage = "",
            )

            val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
                .setInputData(workDataOf(ModelDownloadWorker.KEY_MODEL_ID to model.modelId))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()

            workManager.enqueueUniqueWork(
                ModelDownloadWorker.uniqueWorkName(model.modelId),
                ExistingWorkPolicy.REPLACE,
                request,
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateModelAuthToken(modelId: String, token: String) = withContext(Dispatchers.IO) {
        dao.updateLocalModelAuthToken(modelId, token.trim())
    }

    suspend fun pauseDownload(model: LocalAiModelEntity) = withContext(Dispatchers.IO) {
        workManager.cancelUniqueWork(ModelDownloadWorker.uniqueWorkName(model.modelId))
        val partFile = File(modelsDir(), "${model.fileName.ifBlank { "${model.modelId}.task" }}.part")
        val partialBytes = if (partFile.exists()) partFile.length() else model.downloadedBytes
        dao.updateLocalModelProgress(model.modelId, "PAUSED", partialBytes, model.expectedSizeBytes, "")
    }

    suspend fun cancelAndDeleteDownload(model: LocalAiModelEntity) = withContext(Dispatchers.IO) {
        workManager.cancelUniqueWork(ModelDownloadWorker.uniqueWorkName(model.modelId))
        val safeName = model.fileName.ifBlank { "${model.modelId}.task" }
        File(modelsDir(), "$safeName.part").delete()
        if (model.localFilePath.isNotBlank()) File(model.localFilePath).delete()
        File(modelsDir(), safeName).delete()

        if (model.isBuiltInCatalog) {
            dao.upsertLocalModel(
                model.copy(
                    status = "NOT_DOWNLOADED",
                    downloadedBytes = 0L,
                    localFilePath = "",
                    isActive = false,
                    errorMessage = "",
                    updatedAt = System.currentTimeMillis(),
                )
            )
        } else {
            dao.deleteLocalModel(model.modelId)
        }
    }

    suspend fun activateModel(model: LocalAiModelEntity): Result<Unit> = withContext(Dispatchers.IO) {
        if (model.status != "DOWNLOADED" || model.localFilePath.isBlank() || !File(model.localFilePath).exists()) {
            return@withContext Result.failure(IllegalStateException("النموذج غير محمّل بالكامل على الجهاز"))
        }
        dao.setActiveLocalModel(model.modelId)
        Result.success(Unit)
    }

    suspend fun deactivateLocalModel() = withContext(Dispatchers.IO) {
        dao.clearActiveLocalModel()
    }

    suspend fun addCustomUrlModel(
        name: String,
        url: String,
        description: String,
        authToken: String,
    ): Result<LocalAiModelEntity> = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        val cleanUrl = url.trim()
        if (cleanName.isBlank() || (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://"))) {
            return@withContext Result.failure(IllegalArgumentException("أدخل اسماً صالحاً ورابط تحميل يبدأ بـ https://"))
        }
        val id = "custom_${System.currentTimeMillis()}"
        val inferredExt = when {
            cleanUrl.contains(".litertlm", ignoreCase = true) -> ".litertlm"
            cleanUrl.contains(".bin", ignoreCase = true) -> ".bin"
            else -> ".task"
        }
        val entity = LocalAiModelEntity(
            modelId = id,
            name = cleanName,
            description = description.trim().ifBlank { "نموذج محلي مضاف عبر رابط مباشر" },
            downloadUrl = cleanUrl,
            authToken = authToken.trim(),
            fileName = "$id$inferredExt",
            minRamGb = 4.0,
            supportsArabic = true,
            isBuiltInCatalog = false,
            status = "NOT_DOWNLOADED",
        )
        dao.upsertLocalModel(entity)
        Result.success(entity)
    }

    suspend fun importLocalModelFromUri(uri: Uri, customName: String = ""): Result<LocalAiModelEntity> = withContext(Dispatchers.IO) {
        try {
            val doc = DocumentFile.fromSingleUri(context, uri)
            val originalName = doc?.name ?: uri.lastPathSegment?.substringAfterLast("/") ?: "imported_model.task"
            val id = "imported_${System.currentTimeMillis()}"
            val ext = when {
                originalName.endsWith(".litertlm", ignoreCase = true) -> ".litertlm"
                originalName.endsWith(".bin", ignoreCase = true) -> ".bin"
                else -> ".task"
            }
            val destFile = File(modelsDir(), "$id$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: throw IllegalStateException("تعذر قراءة ملف النموذج من الهاتف")

            val sizeBytes = destFile.length()
            if (sizeBytes < 1024) {
                destFile.delete()
                throw IllegalStateException("الملف المستورد صغير جداً أو غير صالح كنموذج ذكاء اصطناعي")
            }

            val entity = LocalAiModelEntity(
                modelId = id,
                name = customName.trim().ifBlank { originalName.substringBeforeLast(".") },
                description = "نموذج مستورد محلياً من ذاكرة الهاتف ($originalName)",
                fileName = destFile.name,
                localFilePath = destFile.absolutePath,
                expectedSizeBytes = sizeBytes,
                downloadedBytes = sizeBytes,
                minRamGb = 4.0,
                supportsArabic = true,
                isBuiltInCatalog = false,
                status = "DOWNLOADED",
                isActive = dao.getActiveLocalModel() == null,
            )
            dao.upsertLocalModel(entity)
            if (entity.isActive) dao.setActiveLocalModel(entity.modelId)
            Result.success(entity)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun availableStorageBytes(): Long {
        val stat = StatFs(Environment.getDataDirectory().path)
        return stat.availableBlocksLong * stat.blockSizeLong
    }

    companion object {
        fun formatSize(bytes: Long): String {
            if (bytes <= 0L) return "—"
            val mb = bytes / (1024.0 * 1024.0)
            return if (mb >= 1024.0) "%.2f GB".format(mb / 1024.0) else "%.0f MB".format(mb)
        }

        val BUILTIN_MODEL_CATALOG = listOf(
            LocalAiModelEntity(
                modelId = "qwen25_1_5b_int8",
                name = "Qwen 2.5 1.5B Instruct (موصى به للعربية)",
                description = "نموذج متوازن ممتاز للغة العربية والإنجليزية، تحضير الدروس، وتوليد الامتحانات محلياً بدون إنترنت.",
                downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
                fileName = "qwen25_1_5b_int8.task",
                expectedSizeBytes = 1_600_000_000L,
                minRamGb = 6.0,
                supportsArabic = true,
                isBuiltInCatalog = true,
            ),
            LocalAiModelEntity(
                modelId = "qwen25_0_5b_int8",
                name = "Qwen 2.5 0.5B Instruct (سريع وخفيف)",
                description = "نموذج خفيف وسريع يعمل على معظم الهواتف المتوسطة لتحضير الملخصات والأسئلة السريعة بدون إنترنت.",
                downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
                fileName = "qwen25_0_5b_int8.task",
                expectedSizeBytes = 550_000_000L,
                minRamGb = 4.0,
                supportsArabic = true,
                isBuiltInCatalog = true,
            ),
            LocalAiModelEntity(
                modelId = "smollm2_135m",
                name = "SmolLM2 135M Instruct (فائق الخفة)",
                description = "أصغر نموذج تجريبي سريع التحميل للأجهزة ذات الذاكرة المحدودة أو لتجربة التشغيل المحلي السريع.",
                downloadUrl = "https://huggingface.co/litert-community/SmolLM-135M-Instruct/resolve/main/SmolLM-135M-Instruct_multi-prefill-seq_q8_ekv1280.task",
                fileName = "smollm2_135m.task",
                expectedSizeBytes = 160_000_000L,
                minRamGb = 2.0,
                supportsArabic = false,
                isBuiltInCatalog = true,
            ),
            LocalAiModelEntity(
                modelId = "gemma3_1b_int4",
                name = "Gemma 3 1B IT (متعدد اللغات)",
                description = "نموذج Google Gemma 3 المكمّم بدقة عالية. يتطلب أحياناً رمز HuggingFace في حال تقييد المستودع.",
                downloadUrl = "https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/gemma3-1b-it-int4.task",
                fileName = "gemma3_1b_int4.task",
                expectedSizeBytes = 555_000_000L,
                minRamGb = 4.0,
                supportsArabic = true,
                isBuiltInCatalog = true,
            ),
        )
    }
}
