package dev.gaferneira.notificapp.features.onboarding.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.platform.app.InstrumentationRegistry
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.features.onboarding.contract.OnboardingContract.OnboardingStep
import dev.gaferneira.notificapp.features.onboarding.contract.OnboardingContract.UiEvent
import dev.gaferneira.notificapp.features.onboarding.contract.OnboardingContract.UiState
import io.kotest.matchers.collections.shouldContainExactly
import org.junit.Rule
import org.junit.Test

/**
 * Stateless onboarding content driven by fake [UiState]. Strings come from resources so the tests are
 * locale-independent; `OnboardingViewModel` logic has its own unit tests.
 */
class OnboardingScreenContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val resources get() = InstrumentationRegistry.getInstrumentation().targetContext.resources
    private val events = mutableListOf<UiEvent>()

    private fun str(id: Int, vararg args: Any) = resources.getString(id, *args)

    private fun setContent(uiState: UiState) {
        composeRule.setContent {
            NotificappTheme { OnboardingScreenContent(uiState = uiState, onEvent = { events += it }) }
        }
    }

    private fun permissionStep(showHint: Boolean = false) = UiState(currentStep = OnboardingStep.PERMISSION_EXPLANATION, showPermissionDeniedHint = showHint)

    // region value statement

    @Test
    fun valueStatement_showsHeroAndFirstHighlight() {
        setContent(UiState())

        composeRule.onNodeWithText(str(R.string.onboarding_headline)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.onboarding_description)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.onboarding_highlight_1_title)).assertExists()
        composeRule.onNodeWithText(str(R.string.onboarding_highlight_when_label).uppercase()).assertExists()
        composeRule.onNodeWithText(str(R.string.onboarding_highlight_do_label).uppercase()).assertExists()
    }

    @Test
    fun valueStatement_exposesStepOneOfThree() {
        setContent(UiState())

        composeRule.onNodeWithContentDescription(str(R.string.onboarding_step_indicator_cd, 1, 3)).assertExists()
    }

    @Test
    fun valueStatement_carouselSwipeMovesToNextPage() {
        setContent(UiState())
        composeRule.onNode(hasStateDescription(str(R.string.onboarding_carousel_page_state, 1, 5))).assertExists()

        composeRule.onNodeWithText(str(R.string.onboarding_highlight_1_title)).performTouchInput { swipeLeft() }
        composeRule.waitForIdle()

        composeRule.onNode(hasStateDescription(str(R.string.onboarding_carousel_page_state, 2, 5))).assertExists()
    }

    @Test
    fun valueStatement_getStarted_sendsEvent() {
        setContent(UiState())

        composeRule.onNodeWithText(str(R.string.onboarding_get_started)).performScrollTo().performClick()

        events shouldContainExactly listOf(UiEvent.OnGetStartedClicked)
    }

    @Test
    fun valueStatement_showsPrivacyLine() {
        setContent(UiState())

        composeRule.onNodeWithText(str(R.string.onboarding_processed_locally)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.onboarding_read_privacy_policy)).performScrollTo().assertIsDisplayed()
    }

    // endregion

    // region permission

    @Test
    fun permission_explainsAccessAndStatusIsNotAToggle() {
        setContent(permissionStep())

        composeRule.onNodeWithText(str(R.string.onboarding_permission_headline)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.onboarding_permission_toggle_status)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.onboarding_permission_detail_1_title)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.onboarding_permission_detail_2_title)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.onboarding_permission_detail_3_title)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.onboarding_permission_data_disclosure)).performScrollTo().assertIsDisplayed()
        composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState))
            .assertCountEquals(0)
    }

    @Test
    fun permission_exposesStepTwoOfThree() {
        setContent(permissionStep())

        composeRule.onNodeWithContentDescription(str(R.string.onboarding_step_indicator_cd, 2, 3)).assertExists()
    }

    @Test
    fun permission_grantAccess_sendsEvent() {
        setContent(permissionStep())

        composeRule.onNodeWithText(str(R.string.onboarding_permission_grant_access)).performScrollTo().performClick()

        events shouldContainExactly listOf(UiEvent.OnGrantAccessClicked)
    }

    @Test
    fun permission_statusCard_sendsGrantAccessEvent() {
        setContent(permissionStep())

        composeRule.onNodeWithText(str(R.string.onboarding_permission_toggle_status)).performScrollTo().performClick()

        events shouldContainExactly listOf(UiEvent.OnGrantAccessClicked)
    }

    @Test
    fun permission_back_sendsEvent() {
        setContent(permissionStep())

        composeRule.onNodeWithContentDescription(str(R.string.onboarding_permission_back_cd)).performClick()

        events shouldContainExactly listOf(UiEvent.OnBackClicked)
    }

    @Test
    fun permission_deniedHint_hiddenByDefault() {
        setContent(permissionStep(showHint = false))

        composeRule.onAllNodes(hasText(str(R.string.onboarding_permission_denied_hint)))
            .assertCountEquals(0)
    }

    @Test
    fun permission_deniedHint_shownAboveGrantButton() {
        setContent(permissionStep(showHint = true))

        composeRule.onNodeWithText(str(R.string.onboarding_permission_denied_hint)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.onboarding_permission_grant_access)).assertExists()
    }

    // endregion
}
