package dev.gaferneira.notificapp.core.ui.mapping

import dev.gaferneira.notificapp.domain.model.ActionType
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ActionTypeSectionsTest {
    @Test
    fun `every picker action type appears in exactly one section`() {
        val sections = actionTypeSections()

        val types = sections.flatMap { it.second }

        types.groupingBy { it }.eachCount() shouldBe ActionType.entries.associateWith { 1 }
        availableActionTypes(emptyList()).toSet() shouldBe types.toSet()
    }

    @Test
    fun `sections and their action types appear in picker order`() {
        val sections = actionTypeSections()

        sections shouldBe listOf(
            ActionTypeGroup.HANDLE_NOTIFICATION to listOf(
                ActionType.DISMISS_NOTIFICATION,
                ActionType.MUTE_NOTIFICATION,
                ActionType.KEEP_LATEST,
                ActionType.SNOOZE_NOTIFICATION,
                ActionType.TAP_NOTIFICATION_ACTION,
                ActionType.OPEN_NOTIFICATION,
                ActionType.OPEN_APP,
                ActionType.SEND_REPLY,
            ),
            ActionTypeGroup.GET_ATTENTION to listOf(
                ActionType.CREATE_ALARM,
                ActionType.FLASH_ALERT,
                ActionType.READ_ALOUD,
                ActionType.QUICK_ACTIONS,
            ),
            ActionTypeGroup.CAPTURE_AND_SHARE to listOf(
                ActionType.SAVE_DATA,
                ActionType.COPY_TO_CLIPBOARD,
                ActionType.SEND_WEBHOOK,
                ActionType.SEND_BROADCAST,
            ),
        )
    }
}
