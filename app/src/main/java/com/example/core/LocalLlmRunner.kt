package com.example.core

import android.content.Context
import android.util.Log
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "LocalLlmRunner"

class LocalLlmRunner(private val context: Context) {

    private val mutex = Mutex()
    private var loadedPath: String? = null
    private var inference: LlmInference? = null

    private suspend fun getOrLoad(modelPath: String): LlmInference = mutex.withLock {
        val file = File(modelPath)
        require(file.exists() && file.length() > 1024) {
            "ملف النموذج المحلي غير موجود أو غير مكتمل. أعد تحميله من مركز النماذج."
        }
        val current = inference
        if (current != null && loadedPath == modelPath) {
            return@withLock current
        }
        withContext(Dispatchers.IO) {
            try {
                current?.close()
            } catch (_: Exception) {
            }
            inference = null
            loadedPath = null

            val options = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(modelPath)
                .setMaxTokens(1024)
                .build()
            val created = LlmInference.createFromOptions(context.applicationContext, options)
            inference = created
            loadedPath = modelPath
            created
        }
    }

    fun streamGenerate(modelPath: String, prompt: String): Flow<String> = callbackFlow {
        try {
            val engine = getOrLoad(modelPath)
            val sb = StringBuilder()
            engine.generateResponseAsync(prompt) { partialResult, done ->
                if (!partialResult.isNullOrEmpty()) {
                    sb.append(partialResult)
                    trySend(sb.toString())
                }
                if (done) {
                    close()
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Local MediaPipe LLM inference failed", e)
            close(
                IllegalStateException(
                    "تعذر تشغيل النموذج المحلي على هذا الجهاز (${e.localizedMessage ?: "الذاكرة غير كافية أو صيغة الملف غير متوافقة"})."
                )
            )
        }
        awaitClose { }
    }

    suspend fun generateOnce(modelPath: String, prompt: String): String = withContext(Dispatchers.IO) {
        val engine = getOrLoad(modelPath)
        engine.generateResponse(prompt).orEmpty()
    }

    fun unload() {
        try {
            inference?.close()
        } catch (_: Exception) {
        }
        inference = null
        loadedPath = null
    }
}
