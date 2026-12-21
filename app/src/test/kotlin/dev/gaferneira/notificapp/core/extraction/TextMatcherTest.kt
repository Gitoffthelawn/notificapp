package dev.gaferneira.notificapp.core.extraction

import dev.gaferneira.notificapp.domain.model.MatchingOperator
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class TextMatcherTest {

    @Test
    fun `every operator uses its own comparison`() {
        val subject = "pin pinned"
        TextMatcher.matches(subject, " pinn ", MatchingOperator.CONTAINS, false) shouldBe true
        TextMatcher.matches(subject, "pin", MatchingOperator.STARTS_WITH, false) shouldBe true
        TextMatcher.matches(subject, "ned", MatchingOperator.ENDS_WITH, false) shouldBe true
        TextMatcher.matches(subject, "pin pinned", MatchingOperator.EQUALS, false) shouldBe true
        TextMatcher.matches(subject, "pin", MatchingOperator.EQUALS, false) shouldBe false
        TextMatcher.matches(subject, "pin", MatchingOperator.CONTAINS_WORD, false) shouldBe true
        TextMatcher.matches(subject, "pinn", MatchingOperator.CONTAINS_WORD, false) shouldBe false
        TextMatcher.matches(subject, "p.n", MatchingOperator.REGEX_MATCH, false) shouldBe true
    }

    @Test
    fun `case sensitivity applies to each operator`() {
        MatchingOperator.entries.forEach { operator ->
            TextMatcher.matches("Archive", "archive", operator, ignoreCase = true) shouldBe true
            TextMatcher.matches("Archive", "archive", operator, ignoreCase = false) shouldBe false
        }
    }

    @Test
    fun `literal matching normalizes both operands`() {
        TextMatcher.matches("Cafe\u0301\u00A0con leche", "Café con\u202Fleche", MatchingOperator.EQUALS, false) shouldBe true
    }

    @Test
    fun `regex matching normalizes the subject and preserves the pattern`() {
        val subject = "Cafe\u0301\u202Fcon leche"
        TextMatcher.matches(subject, "^Café con leche$", MatchingOperator.REGEX_MATCH, false) shouldBe true
        TextMatcher.matches(subject, "^Café\u202Fcon leche$", MatchingOperator.REGEX_MATCH, false) shouldBe false
    }

    @Test
    fun `an invalid regex is unevaluable`() {
        TextMatcher.matches("Archive", "[", MatchingOperator.REGEX_MATCH, false) shouldBe null
    }
}
