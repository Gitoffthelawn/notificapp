package dev.gaferneira.notificapp.features.ruleeditor.ui

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability.AUTOMATIC
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenAppContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenAppContract.UiState
import io.kotest.matchers.collections.shouldContainExactly
import org.junit.Rule
import org.junit.Test

class OpenAppContentTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val events = mutableListOf<UiEvent>()
    private val resources get() = InstrumentationRegistry.getInstrumentation().targetContext.resources
    private val app = AppInfo("com.example.auth", "Authenticator")

    @Test
    fun chooserWithoutAnAppOpensThePicker() {
        show(UiState(availability = AUTOMATIC))

        composeRule.onNodeWithTag(RuleEditorTestTags.OPEN_APP_CHOOSER)
            .assert(hasText(resources.getString(R.string.open_app_chooser_empty)))
            .assertHasClickAction()
            .performClick()
        composeRule.onNodeWithTag(RuleEditorTestTags.OPEN_APP_MISSING).assertDoesNotExist()
        composeRule.runOnIdle { events.shouldContainExactly(UiEvent.OpenAppPicker) }
    }

    @Test
    fun missingAppIsExplainedAndAnotherCanBeChosen() {
        show(UiState(app = app, isAppMissing = true, availability = AUTOMATIC))

        composeRule.onNodeWithTag(RuleEditorTestTags.OPEN_APP_MISSING).assertExists()
        composeRule.onNodeWithTag(RuleEditorTestTags.OPEN_APP_CHOOSER)
            .assert(hasText(app.name))
            .performClick()
        composeRule.runOnIdle { events.shouldContainExactly(UiEvent.OpenAppPicker) }
    }

    private fun show(state: UiState) {
        composeRule.setContent {
            NotificappTheme {
                OpenAppContent(state = state, onEvent = { events.add(it) }, automaticPermissionApplies = true)
            }
        }
    }
}
