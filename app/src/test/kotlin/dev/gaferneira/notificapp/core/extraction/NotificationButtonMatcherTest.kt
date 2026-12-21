package dev.gaferneira.notificapp.core.extraction

import dev.gaferneira.notificapp.domain.model.ButtonSemanticType
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.NotificationButton
import dev.gaferneira.notificapp.domain.model.TapActionTarget
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class NotificationButtonMatcherTest {

    private val buttons = listOf(
        NotificationButton("Archive", null),
        NotificationButton("Mark as read", ButtonSemanticType.MARK_AS_READ),
        NotificationButton("Read", ButtonSemanticType.MARK_AS_READ),
        NotificationButton("Mute", ButtonSemanticType.MUTE),
    )
    private val archive = TapActionTarget.Label(listOf("archive"), MatchingOperator.EQUALS, ignoreCase = true)

    @Test
    fun `label mode uses button order across all values`() {
        val target = archive.copy(values = listOf("Read", "archive"))

        NotificationButtonMatcher.match(buttons, target) shouldBe 0
    }

    @Test
    fun `type mode prefers its first semantic match over an earlier fallback match`() {
        val target = TapActionTarget.Type(ButtonSemanticType.MARK_AS_READ, archive)

        NotificationButtonMatcher.match(buttons, target) shouldBe 1
    }

    @Test
    fun `type mode uses the label fallback when the semantic type is absent`() {
        val target = TapActionTarget.Type(ButtonSemanticType.ARCHIVE, archive)

        NotificationButtonMatcher.match(buttons, target) shouldBe 0
    }

    @Test
    fun `type mode without a matching semantic type or fallback returns null`() {
        val target = TapActionTarget.Type(ButtonSemanticType.ARCHIVE, null)

        NotificationButtonMatcher.match(buttons, target) shouldBe null
    }

    @Test
    fun `position mode converts one-based positions to zero-based indices`() {
        NotificationButtonMatcher.match(buttons, TapActionTarget.Position(3)) shouldBe 2
    }

    @Test
    fun `position mode checks both the supported range and the list size`() {
        NotificationButtonMatcher.match(buttons, TapActionTarget.Position(0)) shouldBe null
        NotificationButtonMatcher.match(buttons, TapActionTarget.Position(4)) shouldBe null
        NotificationButtonMatcher.match(buttons.take(2), TapActionTarget.Position(3)) shouldBe null
    }

    @Test
    fun `invalid regex does not match`() {
        val target = archive.copy(values = listOf("["), operator = MatchingOperator.REGEX_MATCH)

        NotificationButtonMatcher.match(buttons, target) shouldBe null
        NotificationButtonMatcher.match(buttons, target.copy(values = target.values + "^archive$")) shouldBe 0
    }

    @Test
    fun `an empty button list has no match for any mode`() {
        val targets = listOf(archive, TapActionTarget.Type(ButtonSemanticType.ARCHIVE, archive), TapActionTarget.Position(1))

        targets.forEach { NotificationButtonMatcher.match(emptyList(), it) shouldBe null }
    }
}
