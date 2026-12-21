package dev.gaferneira.notificapp.core.extraction

import dev.gaferneira.notificapp.domain.model.MatchingOperator
import java.text.Normalizer

internal object TextMatcher {

    private const val NBSP = '\u00A0'
    private const val NARROW_NBSP = '\u202F'
    private const val WORD_CHAR = "[\\p{L}\\p{N}\\p{M}]"

    /** Returns null when a regex cannot be evaluated. */
    fun matches(subject: String, value: String, operator: MatchingOperator, ignoreCase: Boolean): Boolean? = matchesNormalized(
        normalize(subject),
        value,
        operator,
        ignoreCase,
    )

    /** Match a subject that was already normalized for comparisons against multiple values. */
    fun matchesNormalized(subject: String, value: String, operator: MatchingOperator, ignoreCase: Boolean): Boolean? = when (operator) {
        MatchingOperator.REGEX_MATCH -> matchesRegex(subject, value, ignoreCase)
        MatchingOperator.CONTAINS -> subject.contains(normalize(value).trim(), ignoreCase)
        MatchingOperator.STARTS_WITH -> subject.startsWith(normalize(value).trim(), ignoreCase)
        MatchingOperator.ENDS_WITH -> subject.endsWith(normalize(value).trim(), ignoreCase)
        MatchingOperator.EQUALS -> subject.equals(normalize(value).trim(), ignoreCase)
        MatchingOperator.CONTAINS_WORD -> containsWord(subject, normalize(value).trim(), ignoreCase)
    }

    /**
     * Makes visually identical text compare equal: Unicode NFC (a decomposed "o" + combining acute
     * equals "ó") and NBSP / narrow NBSP folded to a plain space. Applied to the notification text
     * and to non-regex matching values; stored values keep exactly what the user typed.
     */
    fun normalize(text: String): String {
        val composed = if (Normalizer.isNormalized(text, Normalizer.Form.NFC)) text else Normalizer.normalize(text, Normalizer.Form.NFC)
        return if (composed.indexOf(NBSP) >= 0 || composed.indexOf(NARROW_NBSP) >= 0) {
            composed.replace(NBSP, ' ').replace(NARROW_NBSP, ' ')
        } else {
            composed
        }
    }

    /**
     * Whole-word containment with Unicode-aware boundaries: the match may not be glued to a letter,
     * digit or combining mark on either side. The value is matched literally. Boundaries are only
     * enforced on an edge that is itself a word character, so a value like "$45" still matches
     * after a letter-free separator.
     */
    private fun containsWord(subject: String, needle: String, ignoreCase: Boolean): Boolean {
        if (needle.isEmpty()) return false
        val before = if (needle.first().isWordChar()) "(?<!$WORD_CHAR)" else ""
        val after = if (needle.last().isWordChar()) "(?!$WORD_CHAR)" else ""
        return RegexCache.compiled(before + Regex.escape(needle) + after, ignoreCase).containsMatchIn(subject)
    }

    private fun Char.isWordChar(): Boolean = isLetterOrDigit() ||
        Character.getType(this).let {
            it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt() || it == Character.ENCLOSING_MARK.toInt()
        }

    /**
     * Check if a value matches a regex pattern.
     */
    private fun matchesRegex(value: String, pattern: String, ignoreCase: Boolean): Boolean? = when (val outcome = UserRegex.containsMatch(pattern, ignoreCase, value)) {
        is UserRegex.Outcome.Value -> outcome.value
        // Invalid, unsupported or too complex: the match cannot be evaluated.
        else -> null
    }
}
