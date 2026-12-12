package com.example.core

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale

sealed interface VoiceActionIntent {
    data class AskAiAssistant(val prompt: String, val taskCategory: String) : VoiceActionIntent
    data class OpenExamBuilder(val rawRequest: String) : VoiceActionIntent
    data class MarkStudentAbsent(val studentNameHint: String) : VoiceActionIntent
    data class ShowClassResults(val classHint: String) : VoiceActionIntent
    data class GenerateTopStudentsReport(val rawRequest: String) : VoiceActionIntent
    data class RequiresConfirmation(val rawCommand: String, val warning: String) : VoiceActionIntent
}

object VoiceCommandParser {
    fun parse(spokenText: String): VoiceActionIntent {
        val t = spokenText.trim()
        val lower = t.lowercase()
        return when {
            "حذف" in t || "امسح" in t || "delete" in lower || "تغيير العلامات" in t ->
                VoiceActionIntent.RequiresConfirmation(
                    rawCommand = t,
                    warning = "هذا الأمر حساس (قد يعدّل أو يحذف بيانات الطلاب). يرجى تأكيد التنفيذ يدوياً من شاشة الصف أو دفتر العلامات.",
                )
            "غياب" in t || "غائب" in t || "absent" in lower -> {
                val hint = t.replace("سجل غياب الطالب", "")
                    .replace("سجل غياب", "")
                    .replace("غياب", "")
                    .trim()
                VoiceActionIntent.MarkStudentAbsent(hint)
            }
            "امتحان" in t || "اختبار" in t || "exam" in lower ->
                VoiceActionIntent.OpenExamBuilder(t)
            "نتائج" in t || "درجات" in t || "علامات" in t || "results" in lower ->
                VoiceActionIntent.ShowClassResults(t)
            "المتفوقين" in t || "تقرير" in t || "report" in lower ->
                VoiceActionIntent.GenerateTopStudentsReport(t)
            "حضّر" in t || "حضر" in t || "تحضير" in t || "lesson" in lower ->
                VoiceActionIntent.AskAiAssistant(t, "LESSON_PREP")
            else ->
                VoiceActionIntent.AskAiAssistant(t, "EXPLAIN")
        }
    }
}

class MoallemVoiceController(private val context: Context) {
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    fun initTts(isArabic: Boolean) {
        if (tts != null) return
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val locale = if (isArabic) Locale("ar", "SA") else Locale.US
                tts?.language = locale
                ttsReady = true
            }
        }
    }

    fun speak(text: String, isArabic: Boolean) {
        if (!ttsReady) initTts(isArabic)
        val locale = if (isArabic) Locale("ar", "SA") else Locale.US
        tts?.language = locale
        tts?.speak(text.take(1500), TextToSpeech.QUEUE_FLUSH, null, "moallem_tts")
    }

    fun stopSpeaking() {
        tts?.stop()
    }

    fun startListening(
        isArabic: Boolean,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
        onListeningChanged: (Boolean) -> Unit,
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError("خدمة التعرف على الكلام غير متوفرة على هذا الجهاز.")
            return
        }
        stopListening()
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = onListeningChanged(true)
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = onListeningChanged(false)
            override fun onError(error: Int) {
                onListeningChanged(false)
                onError("تعذر التقاط الصوت (رمز $error). تأكد من التحدث بوضوح.")
            }

            override fun onResults(results: Bundle?) {
                onListeningChanged(false)
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = matches?.firstOrNull().orEmpty()
                if (best.isNotBlank()) onResult(best) else onError("لم يتم التعرف على كلام واضح.")
            }

            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (isArabic) "ar-SA" else "en-US")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        recognizer.startListening(intent)
    }

    fun stopListening() {
        speechRecognizer?.stopListening()
        speechRecognizer?.destroy()
        speechRecognizer = null
    }

    fun release() {
        stopListening()
        tts?.stop()
        tts?.shutdown()
        tts = null
        ttsReady = false
    }
}
