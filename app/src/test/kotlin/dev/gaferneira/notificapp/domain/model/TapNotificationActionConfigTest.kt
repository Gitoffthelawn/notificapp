package dev.gaferneira.notificapp.domain.model

import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test

class TapNotificationActionConfigTest {

    private val label = TapActionTarget.Label(listOf("Archive", "Mark, \"read\"", "Move\nnow"), MatchingOperator.EQUALS, true)

    @Test
    fun `label config round-trips multiple values for each operator`() {
        MatchingOperator.entries.forEach { operator ->
            val target = label.copy(operator = operator)
            val action = RuleAction.createTapNotificationAction("tap", target, isEnabled = false)

            action.getTapActionTarget() shouldBe target
            Json.decodeFromString<List<String>>(action.config.getValue(TAP_ACTION_LABEL_VALUES_KEY)) shouldBe target.values
            action.isEnabled shouldBe false
        }
    }

    @Test
    fun `type config round-trips with and without a label fallback`() {
        listOf(null, label.copy(ignoreCase = false)).forEach { fallback ->
            val target = TapActionTarget.Type(ButtonSemanticType.MARK_AS_READ, fallback)
            val action = RuleAction.createTapNotificationAction("tap", target)

            action.config[TAP_ACTION_SEMANTIC_TYPE_KEY] shouldBe "mark_as_read"
            action.getTapActionTarget() shouldBe target
        }
    }

    @Test
    fun `position config round-trips all valid indices`() {
        (1..3).forEach { index ->
            val target = TapActionTarget.Position(index)
            RuleAction.createTapNotificationAction("tap", target).getTapActionTarget() shouldBe target
        }
    }

    @Test
    fun `tap action uses its beta wire type`() {
        val action = RuleAction.createTapNotificationAction("tap", label)

        action.type shouldBe ActionType.TAP_NOTIFICATION_ACTION
        action.type.isBeta shouldBe true
        Json.encodeToString(action.type) shouldBe "\"tap_notification_action\""
    }

    @Test
    fun `missing or unknown mode returns null`() {
        val action = RuleAction.createTapNotificationAction("tap", label)

        action.copy(config = emptyMap()).getTapActionTarget() shouldBe null
        action.withConfig(TAP_ACTION_MODE_KEY, "unknown").getTapActionTarget() shouldBe null
    }

    @Test
    fun `invalid label config returns null`() {
        val action = RuleAction.createTapNotificationAction("tap", label)
        val invalidEntries = listOf(
            TAP_ACTION_LABEL_VALUES_KEY to "[",
            TAP_ACTION_LABEL_VALUES_KEY to """{"label":"Archive"}""",
            TAP_ACTION_LABEL_VALUES_KEY to "[42]",
            TAP_ACTION_LABEL_VALUES_KEY to "[]",
            TAP_ACTION_LABEL_OPERATOR_KEY to "unknown",
            TAP_ACTION_LABEL_IGNORE_CASE_KEY to "yes",
        )

        invalidEntries.forEach { (key, value) ->
            action.withConfig(key, value).getTapActionTarget() shouldBe null
        }
    }

    @Test
    fun `unknown semantic type or incomplete fallback returns null`() {
        val action = RuleAction.createTapNotificationAction("tap", TapActionTarget.Type(ButtonSemanticType.DELETE, null))

        action.withConfig(TAP_ACTION_SEMANTIC_TYPE_KEY, "unknown").getTapActionTarget() shouldBe null
        action.withConfig(TAP_ACTION_LABEL_IGNORE_CASE_KEY, "true").getTapActionTarget() shouldBe null
    }

    @Test
    fun `invalid position returns null`() {
        val action = RuleAction.createTapNotificationAction("tap", TapActionTarget.Position(1))

        listOf("0", "4", "first").forEach { value ->
            action.withConfig(TAP_ACTION_POSITION_KEY, value).getTapActionTarget() shouldBe null
        }
    }

    private fun RuleAction.withConfig(key: String, value: String): RuleAction = copy(config = config + (key to value))
}
