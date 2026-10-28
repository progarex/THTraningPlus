package dev.trainingplus.core.domain

import dev.trainingplus.core.model.AppLanguage

/** Stores bilingual generated text with a separator that cannot be confused with prose punctuation. */
object LocalizedText {
    private const val SEPARATOR = "\u2063"

    fun bilingual(
        english: String,
        spanish: String,
    ): String = "$english$SEPARATOR$spanish"

    fun pick(
        text: String,
        language: AppLanguage,
    ): String {
        val parts = text.split(SEPARATOR)
        if (parts.size == 4) return parts[language.ordinal]
        return pick(text, language == AppLanguage.SPANISH)
    }

    fun multilingual(
        english: String,
        spanish: String,
        catalan: String,
        italian: String,
    ): String = listOf(english, spanish, catalan, italian).joinToString(SEPARATOR)

    fun pick(
        text: String,
        spanish: Boolean,
    ): String {
        val pair = split(text) ?: return text
        return if (spanish) pair.second else pair.first
    }

    /** Converts legacy generated strings while retaining their original content for both locales. */
    fun canonicalize(text: String): String = split(text)?.let { bilingual(it.first, it.second) } ?: text

    private fun split(text: String): Pair<String, String>? {
        val tagged = text.indexOf(SEPARATOR)
        if (tagged >= 0) return text.substring(0, tagged) to text.substring(tagged + SEPARATOR.length).substringBefore(SEPARATOR)

        val legacyScale = LEGACY_SCALE_PATTERN.matchEntire(text)
        if (legacyScale != null) {
            return "${legacyScale.groupValues[1]}. Scale to your ability." to
                "con calentamiento. ${legacyScale.groupValues[2]}"
        }

        val sentenceSeparator = text.lastIndexOf(". / ")
        if (sentenceSeparator >= 0) return text.substring(0, sentenceSeparator + 1) to text.substring(sentenceSeparator + 4)

        val slash = text.lastIndexOf(" / ")
        if (slash < 0) return null
        val spanish = text.substring(slash + 3)
        if (!looksSpanish(spanish)) return null
        return text.substring(0, slash) to spanish
    }

    private fun looksSpanish(text: String): Boolean {
        if (text.any { it in "áéíóúüñ¿¡" }) return true
        return SPANISH_MARKERS.containsMatchIn(text.lowercase())
    }

    private val LEGACY_SCALE_PATTERN = Regex("^(.+) / con calentamiento\\. Scale to your ability\\. / (.+)$")

    private val SPANISH_MARKERS =
        Regex(
            "\\b(además|adapta|calentamiento|camina|con|corre|de|del|descanso|esfuerzo|fuerte|" +
                "las|los|para|por|repeticiones|ritmo|rota|suave|una|un)\\b",
        )
}
