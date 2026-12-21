package dev.gaferneira.notificapp.domain.model

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class QuickActionsConfigTest {

    private val buttons = listOf(
        QuickActionButton(QuickActionKind.COPY, "Copy code", mapOf(QUICK_ACTION_TEXT_KEY to "{{field.code}}")),
        QuickActionButton(QuickActionKind.OPEN_LINK, params = mapOf(QUICK_ACTION_URL_KEY to "https://example.com/?code={{field.code}}")),
        QuickActionButton(QuickActionKind.DETAILS),
    )

    @ParameterizedTest
    @ValueSource(ints = [1, 2, 3])
    fun `config round-trips buttons in order`(count: Int) {
        val action = RuleAction.createQuickActions(
            id = "qa",
            buttons = buttons.take(count),
            bodyTap = QuickActionsBodyTap.DETAILS,
            textTemplate = "{{title}}",
            isEnabled = false,
        )

        action.type shouldBe ActionType.QUICK_ACTIONS
        action.isEnabled shouldBe false
        action.getQuickActionButtons() shouldBe buttons.take(count)
        action.getQuickActionsBodyTap() shouldBe QuickActionsBodyTap.DETAILS
        action.getQuickActionsTextTemplate() shouldBe "{{title}}"
    }

    @Test
    fun `buttons beyond the third are neither written nor read`() {
        val action = RuleAction.createQuickActions("qa", buttons + QuickActionButton(QuickActionKind.SHARE))

        action.config.keys.any { it.startsWith("qa.button.3.") } shouldBe false
        val withExtraSlot = action.copy(config = action.config + ("qa.button.3.kind" to "share"))
        withExtraSlot.getQuickActionButtons() shouldBe buttons
    }

    @Test
    fun `missing and unknown kinds leave the other slots intact`() {
        val action = RuleAction.createQuickActions("qa", buttons)
        val config = action.config - "qa.button.0.kind" + ("qa.button.1.kind" to "future_kind")

        action.copy(config = config).getQuickActionButtons() shouldBe listOf(buttons[2])
    }

    @Test
    fun `missing and unknown body tap modes default to original`() {
        val action = RuleAction("qa", ActionType.QUICK_ACTIONS)

        action.getQuickActionsBodyTap() shouldBe QuickActionsBodyTap.ORIGINAL
        action.copy(config = mapOf(QUICK_ACTIONS_BODY_TAP_KEY to "future")).getQuickActionsBodyTap() shouldBe
            QuickActionsBodyTap.ORIGINAL
    }

    @Test
    fun `blank label and body text use their defaults`() {
        val action = RuleAction(
            "qa",
            ActionType.QUICK_ACTIONS,
            config = mapOf("qa.button.0.kind" to "details", "qa.button.0.label" to " ", QUICK_ACTIONS_TEXT_KEY to " "),
        )

        action.getQuickActionButtons().single().label shouldBe null
        action.getQuickActionsTextTemplate() shouldBe null
    }

    @Test
    fun `remapping follows field selectors and templates`() {
        val calendar = QuickActionButton(
            kind = QuickActionKind.CALENDAR,
            params = mapOf(
                QUICK_ACTION_DATE_FIELD_KEY to "date",
                QUICK_ACTION_TIME_FIELD_KEY to "time",
                QUICK_ACTION_TITLE_KEY to "Event: {{field.date}} {{field.unknown}}",
            ),
        )
        val action = RuleAction.createQuickActions(
            "qa",
            listOf(calendar, buttons.first()),
            textTemplate = "{{field.code}}",
        )

        val remapped = action.remapFieldReferences(mapOf("date" to "new-date", "time" to "new-time", "code" to "new-code"))
        val (remappedCalendar, remappedCopy) = remapped.getQuickActionButtons()

        action.getQuickActionButtons().first() shouldBe calendar
        action.config["qa.button.0.date_field"] shouldBe "field.date"
        action.config["qa.button.0.time_field"] shouldBe "field.time"
        remappedCalendar.dateFieldId shouldBe "new-date"
        remappedCalendar.timeFieldId shouldBe "new-time"
        remappedCalendar.titleTemplate shouldBe "Event: {{field.new-date}} {{field.unknown}}"
        remappedCalendar.durationMinutes shouldBe 60
        remappedCopy.textTemplate shouldBe "{{field.new-code}}"
        remapped.getQuickActionsTextTemplate() shouldBe "{{field.new-code}}"
    }
}
