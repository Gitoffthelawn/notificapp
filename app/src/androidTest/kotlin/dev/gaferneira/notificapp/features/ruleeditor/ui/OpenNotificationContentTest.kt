package dev.gaferneira.notificapp.features.ruleeditor.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability.ALERT
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability.AUTOMATIC
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability.BLOCKED
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenNotificationContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenNotificationContract.UiState
import io.kotest.matchers.collections.shouldContainExactly
import org.junit.Rule
import org.junit.Test

class OpenNotificationContentTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val events = mutableListOf<UiEvent>()
    private val toggle get() = composeRule.onNodeWithTag(RuleEditorTestTags.OPEN_NOTIFICATION_AUTOMATIC_SWITCH)
    private val switchRole = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)

    @Test
    fun alertModeOffersOneSwitchTargetAndNoCardAction() {
        show(ALERT)

        composeRule.onAllNodes(switchRole and hasClickAction(), useUnmergedTree = true).assertCountEquals(1)
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        toggle.assertIsOff()
            .assert(hasText(resources.getString(R.string.open_notification_automatic_switch)))
            .assert(hasText(resources.getString(R.string.open_notification_automatic_permission)))
            .performClick()
        toggle.assertIsOff()
        composeRule.onNodeWithTag(RuleEditorTestTags.OPEN_NOTIFICATION_ENABLE_NOTIFICATIONS).assertDoesNotExist()
        composeRule.runOnIdle { events.shouldContainExactly(UiEvent.OpenAutomaticPermissionSettings) }
    }

    @Test
    fun automaticModeOpensSettingsWhenTappedWithoutChangingTheSwitch() {
        show(AUTOMATIC)

        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        toggle.assertIsOn()
            .assert(hasText(resources.getString(R.string.open_notification_automatic_allowed)))
            .performClick()
        toggle.assertIsOn()
        composeRule.runOnIdle { events.shouldContainExactly(UiEvent.OpenAutomaticPermissionSettings) }
    }

    @Test
    fun blockedModeOffersBothPermissionRoutes() {
        show(BLOCKED)

        toggle.assertIsOff()
        composeRule.onNode(hasTestTag(RuleEditorTestTags.OPEN_NOTIFICATION_ENABLE_NOTIFICATIONS) and hasClickAction()).performClick()
        composeRule.runOnIdle { events.shouldContainExactly(UiEvent.EnableNotifications) }
    }

    @Test
    fun phoneWithoutTheOverlayRequirementHidesTheSwitch() {
        show(AUTOMATIC, automaticPermissionApplies = false)

        toggle.assertDoesNotExist()
    }

    private fun show(availability: OpenNotificationAvailability, automaticPermissionApplies: Boolean = true) {
        composeRule.setContent {
            NotificappTheme {
                OpenNotificationContent(
                    state = UiState(availability = availability),
                    onEvent = { events.add(it) },
                    automaticPermissionApplies = automaticPermissionApplies,
                )
            }
        }
    }
}
