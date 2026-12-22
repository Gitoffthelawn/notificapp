package dev.gaferneira.notificapp.features.home.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.rulesharing.RuleTemplates
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.features.home.contract.HomeEvent
import dev.gaferneira.notificapp.features.home.contract.HomeSection
import dev.gaferneira.notificapp.features.home.contract.HomeUiState
import dev.gaferneira.notificapp.features.home.contract.MonitoringStatus
import dev.gaferneira.notificapp.features.home.contract.PendingRuleReview
import dev.gaferneira.notificapp.features.home.contract.WeekStats
import io.kotest.matchers.collections.shouldContainExactly
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Rule
import org.junit.Test

/** Stateless [HomeScreenContent] states; strings are resolved from resources so the tests are locale-agnostic. */
class HomeScreenContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun string(id: Int): String = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun setContent(
        uiState: HomeUiState,
        onEvent: (HomeEvent) -> Unit = {},
        onEnableAccess: () -> Unit = {},
    ) {
        composeRule.setContent {
            NotificappTheme {
                HomeScreenContent(
                    uiState = uiState,
                    onEvent = onEvent,
                    navigateTo = { _, _ -> },
                    onEnableAccess = onEnableAccess,
                )
            }
        }
    }

    private val activeMonitoring = MonitoringStatus(isListenerEnabled = true, monitoredAppCount = 3, ruleCount = 2)

    @Test
    fun loading_showsLoadingIndicator() {
        setContent(HomeUiState(isLoading = true))

        composeRule.onNodeWithContentDescription(string(R.string.home_loading_description)).assertIsDisplayed()
    }

    @Test
    fun error_showsRetryAndInvokesCallback() {
        val events = mutableListOf<HomeEvent>()
        setContent(HomeUiState(isLoading = false, hasError = true), onEvent = { events += it })

        composeRule.onNodeWithText(string(R.string.home_error_retry)).assertIsDisplayed().performClick()

        events shouldContainExactly listOf(HomeEvent.OnRetry)
    }

    @Test
    fun accessOff_showsEnableAccessCta() {
        var enableClicks = 0
        setContent(
            HomeUiState(
                monitoring = activeMonitoring.copy(isListenerEnabled = false),
                weekStats = WeekStats(captured = 4, handled = 1),
                isLoading = false,
            ),
            onEnableAccess = { enableClicks++ },
        )

        composeRule.onNodeWithText(string(R.string.home_banner_enable_access_button)).assertIsDisplayed().performClick()

        check(enableClicks == 1) { "Expected one enable-access click, got $enableClicks" }
    }

    @Test
    fun zeroMonitoredApps_showsNoAppsWarning() {
        setContent(
            HomeUiState(
                monitoring = activeMonitoring.copy(monitoredAppCount = 0),
                weekStats = WeekStats(captured = 4, handled = 1),
                isLoading = false,
            ),
        )

        composeRule.onNodeWithText(string(R.string.home_banner_no_apps_button)).assertIsDisplayed()
    }

    @Test
    fun firstRun_showsChecklistAndPointsToCreateButton() {
        setContent(
            HomeUiState(
                monitoring = MonitoringStatus(isListenerEnabled = false, monitoredAppCount = 0, ruleCount = 0),
                section = HomeSection.StarterRules(RuleTemplates.all.take(2).toImmutableList()),
                isLoading = false,
            ),
        )

        // SectionHeader renders its title uppercased.
        composeRule.onNodeWithText(string(R.string.home_checklist_title).uppercase(Locale.current.platformLocale)).assertIsDisplayed()
        // The first-rule step teaches the bottom bar's "+" instead of duplicating its actions.
        composeRule.onNodeWithContentDescription(string(R.string.home_create_hint_a11y)).assertExists()
        composeRule.onNodeWithText(string(R.string.home_create_rule_from_scratch)).assertDoesNotExist()
    }

    @Test
    fun noRecentActivity_showsEmptyState() {
        setContent(
            HomeUiState(
                monitoring = activeMonitoring,
                weekStats = WeekStats(captured = 4, handled = 1),
                isLoading = false,
            ),
        )

        composeRule.onNodeWithText(string(R.string.home_recent_activity_empty)).assertIsDisplayed()
    }

    @Test
    fun newPendingReview_isVisibleWithoutScrolling() {
        var uiState by mutableStateOf(HomeUiState(isLoading = false, monitoring = activeMonitoring))
        composeRule.setContent {
            NotificappTheme {
                // Short enough for the list to scroll: only then can a card added on top end up out of sight.
                Box(Modifier.height(320.dp)) {
                    HomeScreenContent(uiState = uiState, onEvent = {}, navigateTo = { _, _ -> }, onEnableAccess = {})
                }
            }
        }
        composeRule.waitForIdle()

        val review = PendingRuleReview("rule", "Forward orders", UiText.DynamicString("Orders server"))
        uiState = uiState.copy(pendingReviews = persistentListOf(review))

        composeRule.onNodeWithText(
            InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.outbound_review_card_title, "Forward orders"),
        ).assertIsDisplayed()
    }
}
