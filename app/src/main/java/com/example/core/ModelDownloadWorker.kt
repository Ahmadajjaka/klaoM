package com.example.core

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.R
import com.example.database.MoallemDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "ModelDownloadWorker"

class ModelDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_MODEL_ID = "model_id"
        const val CHANNEL_ID = "moallem_model_downloads"
        const val WORK_PREFIX = "moallem_dl_"

        fun uniqueWorkName(modelId: String): String = "$WORK_PREFIX$modelId"
    }

    private val notificationManager =
        applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val modelId = inputData.getString(KEY_MODEL_ID).orEmpty()
        return buildForegroundInfo(
            notificationId = notificationIdFor(modelId),
            title = "جارٍ تحميل نموذج الذكاء الاصطناعي",
            subtitle = "يستمر التحميل في الخلفية حتى عند الخروج من التطبيق",
            progressPercent = 0,
            indeterminate = true,
        )
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val modelId = inputData.getString(KEY_MODEL_ID) ?: return@withContext Result.failure()
        val dao = MoallemDatabase.getInstance(applicationContext).moallemDao()
        val model = dao.getLocalModelById(modelId) ?: return@withContext Result.failure()

        if (model.downloadUrl.isBlank()) {
            dao.updateLocalModelProgress(modelId, "FAILED", 0L, model.expectedSizeBytes, "رابط التحميل غير صالح")
            return@withContext Result.failure()
        }

        ensureNotificationChannel()
        val notifId = notificationIdFor(modelId)
        try {
            setForeground(
                buildForegroundInfo(
                    notificationId = notifId,
                    title = "تحميل ${model.name}",
                    subtitle = "جارٍ الاتصال وتجهيز التحميل في الخلفية...",
                    progressPercent = 0,
                    indeterminate = true,
                )
            )
        } catch (e: Exception) {
            Log.w(TAG, "Unable to promote worker to foreground service: ${e.message}")
        }

        val modelsDir = File(applicationContext.filesDir, "ai_models").apply { mkdirs() }
        val safeName = model.fileName.ifBlank { "${model.modelId}.task" }
        val partFile = File(modelsDir, "$safeName.part")
        val finalFile = File(modelsDir, safeName)

        var existingBytes = if (partFile.exists()) partFile.length() else 0L
        dao.updateLocalModelProgress(modelId, "DOWNLOADING", existingBytes, model.expectedSizeBytes, "")

        var connection: HttpURLConnection? = null
        try {
            var currentUrl = model.downloadUrl
            var redirects = 0
            while (redirects < 6) {
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20_000
                    readTimeout = 30_000
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "MoallemPro-Android/1.0")
                    // Send the HF token only to Hugging Face's own hosts.
                    // Signed CDN/Xet redirect URLs must not receive the user's token.
                    val requestHost = URL(currentUrl).host.lowercase()
                    val isHuggingFaceHost = requestHost == "huggingface.co" ||
                        requestHost == "www.huggingface.co" ||
                        requestHost == "hf.co"
                    if (model.authToken.isNotBlank() && isHuggingFaceHost) {
                        setRequestProperty("Authorization", "Bearer ${model.authToken.trim()}")
                    }
                    if (existingBytes > 0L) {
                        setRequestProperty("Range", "bytes=$existingBytes-")
                    }
                }
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val location = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (location.isNullOrBlank()) throw IllegalStateException("تحويل رابط غير صالح ($code)")
                    currentUrl = URL(URL(currentUrl), location).toString()
                    redirects++
                    continue
                }
                connection = conn
                break
            }

            val activeConn = connection ?: throw IllegalStateException("تعذر الاتصال بخادم النموذج")
            val responseCode = activeConn.responseCode

            val appendMode: Boolean
            val totalBytes: Long
            when (responseCode) {
                HttpURLConnection.HTTP_PARTIAL -> {
                    appendMode = true
                    val contentLen = activeConn.contentLengthLong
                    totalBytes = if (contentLen > 0) existingBytes + contentLen else model.expectedSizeBytes
                }
                HttpURLConnection.HTTP_OK -> {
                    appendMode = false
                    existingBytes = 0L
                    val contentLen = activeConn.contentLengthLong
                    totalBytes = if (contentLen > 0) contentLen else model.expectedSizeBytes
                }
                416 -> {
                    // Range already satisfied or stale partial file -> restart cleanly
                    if (partFile.exists()) partFile.delete()
                    dao.updateLocalModelProgress(modelId, "FAILED", 0L, model.expectedSizeBytes, "تعذر الاستئناف (416)، أعد المحاولة")
                    return@withContext Result.failure()
                }
                401, 403 -> {
                    dao.updateLocalModelProgress(
                        modelId,
                        "FAILED",
                        existingBytes,
                        model.expectedSizeBytes,
                        "رفض Hugging Face الوصول ($responseCode). تحقق من صلاحية الرمز، ومن قبولك شروط النموذج/طلب الوصول من موقع Hugging Face.",
                    )
                    return@withContext Result.failure()
                }
                else -> {
                    dao.updateLocalModelProgress(
                        modelId,
                        "FAILED",
                        existingBytes,
                        model.expectedSizeBytes,
                        "فشل التحميل برمز خادم HTTP $responseCode",
                    )
                    return@withContext Result.retry()
                }
            }

            var downloaded = existingBytes
            var lastUpdateMs = 0L
            val buffer = ByteArray(64 * 1024)

            activeConn.inputStream.use { input ->
                FileOutputStream(partFile, appendMode).use { output ->
                    while (true) {
                        if (isStopped) {
                            output.flush()
                            val latest = dao.getLocalModelById(modelId)
                            if (latest != null && latest.status != "NOT_DOWNLOADED") {
                                dao.updateLocalModelProgress(modelId, "PAUSED", downloaded, totalBytes, "")
                            }
                            return@withContext Result.success()
                        }
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        if (now - lastUpdateMs >= 600L) {
                            lastUpdateMs = now
                            dao.updateLocalModelProgress(modelId, "DOWNLOADING", downloaded, totalBytes, "")
                            val pct = if (totalBytes > 0) ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0
                            val subtitle = if (totalBytes > 0) {
                                "${formatMb(downloaded)} / ${formatMb(totalBytes)} ($pct%)"
                            } else {
                                "تم تحميل ${formatMb(downloaded)}"
                            }
                            try {
                                setForeground(
                                    buildForegroundInfo(
                                        notificationId = notifId,
                                        title = "تحميل ${model.name}",
                                        subtitle = subtitle,
                                        progressPercent = pct,
                                        indeterminate = totalBytes <= 0,
                                    )
                                )
                            } catch (_: Exception) {
                            }
                        }
                    }
                    output.flush()
                }
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            val finalSize = finalFile.length()
            dao.markLocalModelDownloaded(
                modelId = modelId,
                localPath = finalFile.absolutePath,
                sizeBytes = finalSize,
            )

            // Auto-activate if no other local model is currently active
            if (dao.getActiveLocalModel() == null) {
                dao.setActiveLocalModel(modelId)
            }

            showCompletedNotification(notifId + 1000, model.name, finalSize)
            Result.success()
        } catch (e: CancellationException) {
            val latest = dao.getLocalModelById(modelId)
            if (latest != null && latest.status != "NOT_DOWNLOADED") {
                dao.updateLocalModelProgress(modelId, "PAUSED", partFile.length(), model.expectedSizeBytes, "")
            }
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Background model download failed for $modelId", e)
            val savedSoFar = if (partFile.exists()) partFile.length() else existingBytes
            dao.updateLocalModelProgress(
                modelId = modelId,
                status = "FAILED",
                downloadedBytes = savedSoFar,
                totalBytes = model.expectedSizeBytes,
                errorMessage = e.localizedMessage ?: "انقطع الاتصال أثناء التحميل — يمكنك الاستئناف لاحقاً",
            )
            Result.failure()
        } finally {
            connection?.disconnect()
        }
    }

    private fun notificationIdFor(modelId: String): Int = 4100 + (modelId.hashCode() and 0x3FF)

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "تحميل نماذج الذكاء الاصطناعي المحلية",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "إشعارات متابعة تحميل النماذج المحلية في الخلفية"
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun buildForegroundInfo(
        notificationId: Int,
        title: String,
        subtitle: String,
        progressPercent: Int,
        indeterminate: Boolean,
    ): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, progressPercent, indeterminate)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun showCompletedNotification(notificationId: Int, modelName: String, sizeBytes: Long) {
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("اكتمل تحميل النموذج المحلي")
            .setContentText("$modelName (${formatMb(sizeBytes)}) جاهز للاستخدام بدون إنترنت")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            notificationManager.notify(notificationId, notification)
        } catch (_: SecurityException) {
        }
    }

    private fun formatMb(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) "%.2f GB".format(mb / 1024.0) else "%.1f MB".format(mb)
    }
}
