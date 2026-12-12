package com.example.core

enum class QuestionLanguage(
    val code: String,
    val labelAr: String,
    val labelEn: String,
    val isRtl: Boolean,
) {
    AR("AR", "العربية", "Arabic", true),
    EN("EN", "English (الإنجليزية)", "English", false),
    FR("FR", "Français (الفرنسية)", "French", false),
    BILINGUAL("BILINGUAL", "ثنائي اللغة (عربي / أجنبي)", "Bilingual (AR / EN)", true);

    companion object {
        fun fromCode(code: String?): QuestionLanguage =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: AR
    }
}

enum class NumeralStyle(
    val code: String,
    val labelAr: String,
    val labelEn: String,
    val sampleDigits: String,
) {
    WESTERN("WESTERN", "الأرقام 1 2 3", "Western 1 2 3", "1 2 3"),
    EASTERN_ARABIC("EASTERN_ARABIC", "الأرقام ١ ٢ ٣", "Eastern ١ ٢ ٣", "١ ٢ ٣");

    companion object {
        fun fromCode(code: String?): NumeralStyle =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: WESTERN
    }
}

object NumeralFormatter {
    private val easternDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    private val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    fun toWesternDigits(text: String): String {
        if (text.isEmpty()) return text
        val sb = StringBuilder(text.length)
        for (ch in text) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun format(text: String, style: NumeralStyle): String {
        if (text.isEmpty()) return text
        return when (style) {
            NumeralStyle.WESTERN -> toWesternDigits(text)
            NumeralStyle.EASTERN_ARABIC -> convertToEasternPreservingUrls(text)
        }
    }

    fun format(text: String, styleCode: String): String =
        format(text, NumeralStyle.fromCode(styleCode))

    fun formatNumber(value: Int, style: NumeralStyle): String =
        format(value.toString(), style)

    fun formatScore(value: Double, style: NumeralStyle): String {
        val raw = if (value % 1.0 == 0.0) {
            value.toInt().toString()
        } else {
            "%.1f".format(java.util.Locale.US, value)
        }
        return format(raw, style)
    }

    fun optionPrefix(index: Int, language: QuestionLanguage): String {
        return when (language) {
            QuestionLanguage.EN, QuestionLanguage.FR -> {
                val letters = listOf("A", "B", "C", "D", "E", "F")
                letters.getOrElse(index) { ('A' + (index % 26)).toString() }
            }
            QuestionLanguage.AR, QuestionLanguage.BILINGUAL -> {
                val letters = listOf("أ", "ب", "ج", "د", "هـ", "و")
                letters.getOrElse(index) { "${index + 1}" }
            }
        }
    }

    fun buildLanguageAndNumeralPromptInstruction(
        language: QuestionLanguage,
        numeralStyle: NumeralStyle,
    ): String {
        val langRule = when (language) {
            QuestionLanguage.AR ->
                "لغة الأسئلة والإجابات وسلّم التصحيح: اللغة العربية الفصحى التربوية الواضحة حصراً."
            QuestionLanguage.EN ->
                "Question Language: Write ALL exam titles, instructions, question texts, multiple-choice options, answers, and rubrics strictly in clear academic English."
            QuestionLanguage.FR ->
                "Langue des questions : Rédigez TOUS les titres, consignes, énoncés, choix, réponses modèles et barèmes en français académique clair."
            QuestionLanguage.BILINGUAL ->
                "لغة الأسئلة: ثنائي اللغة (اكتب كل سؤال باللغة العربية متبوعاً بصياغته باللغة الأجنبية المقابلة أو حسب مصطلحات المادة)."
        }
        val numRule = when (numeralStyle) {
            NumeralStyle.WESTERN ->
                "نظام الأرقام: استخدم الأرقام العالمية الغربية (0 1 2 3 4 5 6 7 8 9) في جميع الأعداد والدرجات والمعادلات."
            NumeralStyle.EASTERN_ARABIC ->
                "نظام الأرقام: استخدم الأرقام العربية الشرقية (٠ ١ ٢ ٣ ٤ ٥ ٦ ٧ ٨ ٩) في الترقيم والأعداد والدرجات قدر الإمكان (مع إبقاء مفاتيح JSON بصيغة رقمية قياسية داخل الحقول العددية)."
        }
        return "$langRule\n$numRule"
    }

    /**
     * Parses page selection expressions like "", "الكل", "1-3, 5", "١-٤، ٧"
     * into sorted, deduplicated 1-based page indices bounded to [1, maxPage].
     */
    fun parsePageRange(input: String, maxPage: Int): List<Int> {
        if (maxPage <= 0) return emptyList()
        val normalized = toWesternDigits(input).trim()
        if (normalized.isEmpty() ||
            normalized.equals("ALL", ignoreCase = true) ||
            normalized == "الكل"
        ) {
            return (1..maxPage).toList()
        }

        val selected = linkedSetOf<Int>()
        val tokens = normalized.split(',', '،', ';', ' ')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        for (token in tokens) {
            val rangeParts = token.split('-', '–', '—')
                .mapNotNull { it.trim().toIntOrNull() }
            when {
                rangeParts.size >= 2 -> {
                    val start = minOf(rangeParts[0], rangeParts[1]).coerceIn(1, maxPage)
                    val end = maxOf(rangeParts[0], rangeParts[1]).coerceIn(1, maxPage)
                    for (p in start..end) selected.add(p)
                }
                else -> {
                    token.toIntOrNull()?.let { p ->
                        if (p in 1..maxPage) selected.add(p)
                    }
                }
            }
        }
        return selected.sorted()
    }

    private fun convertToEasternPreservingUrls(text: String): String {
        // Split by whitespace tokens so URLs/hex colors remain untouched while math/dates/scores convert.
        val tokenRegex = Regex("""https?://\S+|#[0-9A-Fa-f]{6,8}""")
        val matches = tokenRegex.findAll(text).toList()
        if (matches.isEmpty()) {
            return replaceAsciiAndPersianWithEastern(text)
        }
        val sb = StringBuilder(text.length)
        var cursor = 0
        for (m in matches) {
            if (m.range.first > cursor) {
                sb.append(replaceAsciiAndPersianWithEastern(text.substring(cursor, m.range.first)))
            }
            sb.append(m.value)
            cursor = m.range.last + 1
        }
        if (cursor < text.length) {
            sb.append(replaceAsciiAndPersianWithEastern(text.substring(cursor)))
        }
        return sb.toString()
    }

    private fun replaceAsciiAndPersianWithEastern(segment: String): String {
        val sb = StringBuilder(segment.length)
        for (ch in segment) {
            when (ch) {
                in '0'..'9' -> sb.append(easternDigits[ch.code - '0'.code])
                in '۰'..'۹' -> sb.append(easternDigits[ch.code - '۰'.code])
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
