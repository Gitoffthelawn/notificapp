package dev.gaferneira.notificapp.features.inbox.ui

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.test.platform.app.InstrumentationRegistry
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.text.formatDayLabel
import dev.gaferneira.notificapp.domain.model.preferences.NotificationStatusFilter
import dev.gaferneira.notificapp.features.inbox.contract.InboxEvent
import dev.gaferneira.notificapp.features.inbox.contract.InboxFilter
import dev.gaferneira.notificapp.features.inbox.contract.InboxFilterChip
import dev.gaferneira.notificapp.features.inbox.contract.InboxListItem
import dev.gaferneira.notificapp.features.inbox.contract.InboxOutcome
import dev.gaferneira.notificapp.features.inbox.contract.InboxUiState
import dev.gaferneira.notificapp.features.inbox.contract.NotificationItem
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Stateless inbox content driven by fake [InboxUiState] and static [PagingData]. Strings come from resources so the
 * tests are locale-independent; `InboxViewModel` logic has its own unit tests.
 */
class InboxScreenContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val resources get() = InstrumentationRegistry.getInstrumentation().targetContext.resources
    private val locale: Locale get() = resources.configuration.locales[0]
    private val zone: ZoneId = ZoneId.systemDefault()

    private val events = mutableListOf<InboxEvent>()
    private var backClicks = 0

    private fun str(id: Int, vararg args: Any) = resources.getString(id, *args)

    @Suppress("LongParameterList") // test builder: one defaulted knob per scenario
    private fun notification(
        id: String,
        title: String = "Title $id",
        app: String = "Bank",
        content: String? = "Preview $id",
        timestamp: Long = System.currentTimeMillis(),
        outcome: InboxOutcome = InboxOutcome.NotHandled,
    ) = InboxListItem.NotificationRow(NotificationItem(id, app, "com.bank", title, content, timestamp, outcome))

    private fun dayHeader(timestamp: Long) = InboxListItem.DayHeader(Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate().toEpochDay())

    private fun setContent(
        items: List<InboxListItem> = emptyList(),
        uiState: InboxUiState = InboxUiState(),
        loadStates: LoadStates = LoadStates(LoadState.NotLoading(true), LoadState.NotLoading(true), LoadState.NotLoading(true)),
    ) {
        composeRule.setContent {
            NotificappTheme {
                InboxScreenContent(
                    uiState = uiState,
                    notifications = flowOf(PagingData.from(items, sourceLoadStates = loadStates)).collectAsLazyPagingItems(),
                    onEvent = { events += it },
                    navigateTo = { _, _ -> },
                    navigateBack = { backClicks++ },
                )
            }
        }
    }

    private fun setLoading(refresh: LoadState) = setContent(
        loadStates = LoadStates(refresh, LoadState.NotLoading(true), LoadState.NotLoading(true)),
    )

    private fun uppercase(text: String) = text.uppercase(locale)

    private fun shortTime(timestamp: Long) = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(Instant.ofEpochMilli(timestamp).atZone(zone))

    // region top bar and header

    @Test
    fun topBarShowsTitleWithoutSubtitleAndBackNavigates() {
        setContent(listOf(dayHeader(System.currentTimeMillis()), notification("1")))

        composeRule.onNodeWithText(str(R.string.inbox_title)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(str(R.string.inbox_back_cd)).performClick()

        backClicks shouldBe 1
    }

    @Test
    fun filterButtonShowsTheActiveFilterCountBadge() {
        val filter = InboxFilter(selectedApps = setOf("com.bank"), status = NotificationStatusFilter.PROCESSED)
        setContent(uiState = InboxUiState(filter = filter, appNames = mapOf("com.bank" to "Bank")))

        composeRule.onNodeWithContentDescription(str(R.string.inbox_filter_cd)).assertIsDisplayed()
        composeRule.onNodeWithText("2").assertIsDisplayed()
    }

    @Test
    fun noFilterMeansNoBadge() {
        setContent()

        composeRule.onAllNodesWithText("1").assertCountEquals(0)
        composeRule.onAllNodesWithText("2").assertCountEquals(0)
    }

    @Test
    fun typingInTheSearchFieldSendsTheQuery() {
        setContent()

        composeRule.onNode(hasSetTextAction()).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(str(R.string.inbox_search_open)).performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput("parcel")

        events shouldContainExactly listOf(InboxEvent.OnSearchQueryChange("parcel"))
    }

    @Test
    fun closingTheSearchClearsTheQueryInsteadOfLeavingTheScreen() {
        setContent(uiState = InboxUiState(searchQuery = "parcel"))

        composeRule.onNodeWithContentDescription(str(R.string.inbox_search_close)).performClick()

        events shouldContainExactly listOf(InboxEvent.OnSearchQueryChange(""))
        backClicks shouldBe 0
    }

    // endregion

    // region quick filter chips

    @Test
    fun statusChipsReflectTheSelectedStatus() {
        setContent(uiState = InboxUiState(filter = InboxFilter(status = NotificationStatusFilter.UNPROCESSED)))

        composeRule.onNodeWithText(str(R.string.status_all)).assertIsNotSelected()
        composeRule.onNodeWithText(str(R.string.inbox_quick_handled)).assertIsNotSelected()
        composeRule.onNodeWithText(str(R.string.inbox_quick_not_handled)).assertIsSelected()
    }

    @Test
    fun allChipIsSelectedByDefault() {
        setContent()

        composeRule.onNodeWithText(str(R.string.status_all)).assertIsSelected()
    }

    @Test
    fun statusChipsSendTheMatchingFilter() {
        val filter = InboxFilter(selectedApps = setOf("com.bank"))
        setContent(uiState = InboxUiState(filter = filter, appNames = mapOf("com.bank" to "Bank")))

        composeRule.onNodeWithText(str(R.string.inbox_quick_handled)).performClick()
        composeRule.onNodeWithText(str(R.string.inbox_quick_not_handled)).performClick()
        composeRule.onNodeWithText(str(R.string.status_all)).performClick()

        events shouldContainExactly listOf(
            InboxEvent.OnFilterChange(filter.copy(status = NotificationStatusFilter.PROCESSED)),
            InboxEvent.OnFilterChange(filter.copy(status = NotificationStatusFilter.UNPROCESSED)),
            InboxEvent.OnFilterChange(filter.copy(status = NotificationStatusFilter.ALL)),
        )
    }

    @Test
    fun appChipIsDismissibleAndSendsRemove() {
        val filter = InboxFilter(selectedApps = setOf("com.bank"))
        setContent(uiState = InboxUiState(filter = filter, appNames = mapOf("com.bank" to "Bank")))

        composeRule.onNodeWithContentDescription(str(R.string.rules_filter_chip_remove_cd, "Bank")).performClick()

        events shouldContainExactly listOf(InboxEvent.OnRemoveFilter(InboxFilterChip.App("com.bank")))
    }

    @Test
    fun sinceChipIsDismissibleAndSendsRemove() {
        val since = 1_700_000_000_000L
        val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(Instant.ofEpochMilli(since).atZone(zone))
        setContent(uiState = InboxUiState(filter = InboxFilter(since = since)))

        composeRule.onNodeWithContentDescription(str(R.string.rules_filter_chip_remove_cd, str(R.string.inbox_filter_chip_since, date))).performClick()

        events shouldContainExactly listOf(InboxEvent.OnRemoveFilter(InboxFilterChip.Since(since)))
    }

    // endregion

    // region list

    @Test
    fun dayHeadersReadTodayYesterdayAndADate() {
        val now = System.currentTimeMillis()
        val dayMs = 24 * 60 * 60 * 1000L
        val older = now - 5 * dayMs
        setContent(
            listOf(
                dayHeader(now),
                notification("1", timestamp = now),
                dayHeader(now - dayMs),
                notification("2", timestamp = now - dayMs),
                dayHeader(older),
                notification("3", timestamp = older),
            ),
        )

        composeRule.onNodeWithText(uppercase(str(R.string.inbox_day_today))).assertIsDisplayed()
        composeRule.onNodeWithText(uppercase(str(R.string.inbox_day_yesterday))).assertIsDisplayed()
        val olderDay = Instant.ofEpochMilli(older).atZone(zone).toLocalDate()
        val label = formatDayLabel(olderDay, LocalDate.now(), locale, str(R.string.inbox_day_today), str(R.string.inbox_day_yesterday))
        composeRule.onNodeWithText(uppercase(label)).assertIsDisplayed()
    }

    @Test
    fun rowShowsTitleAppAndPreviewAndTimeOnly() {
        val timestamp = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        setContent(listOf(dayHeader(timestamp), notification("1", title = "Card purchase", content = "42.50 at Cafe", timestamp = timestamp)))

        composeRule.onNodeWithText("Card purchase", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.inbox_row_app_and_preview, "Bank", "42.50 at Cafe"), substring = true).assertIsDisplayed()
        composeRule.onNodeWithText(shortTime(timestamp), substring = true).assertIsDisplayed()
    }

    @Test
    fun clickingARowSendsTheNotificationId() {
        val row = notification("n42", title = "Tap me")
        setContent(listOf(dayHeader(System.currentTimeMillis()), row))

        composeRule.onNodeWithText("Tap me", substring = true).performClick()

        events shouldContainExactly listOf(InboxEvent.OnNotificationClick(row.notification))
    }

    // endregion

    // region outcome indicators

    private fun outcomeScene(outcome: InboxOutcome) = setContent(listOf(dayHeader(System.currentTimeMillis()), notification("1", outcome = outcome)))

    @Test
    fun handledShowsTheRuleCount() {
        outcomeScene(InboxOutcome.Handled(2))

        composeRule.onNodeWithText(resources.getQuantityString(R.plurals.inbox_outcome_rules, 2, 2), substring = true).assertIsDisplayed()
    }

    @Test
    fun handledWithOneRuleUsesTheSingular() {
        outcomeScene(InboxOutcome.Handled(1))

        composeRule.onNodeWithText(resources.getQuantityString(R.plurals.inbox_outcome_rules, 1, 1), substring = true).assertIsDisplayed()
    }

    @Test
    fun dryRunOnlyShowsTheDryRunLabel() {
        outcomeScene(InboxOutcome.DryRunOnly)

        composeRule.onNodeWithText(str(R.string.inbox_outcome_dry_run), substring = true).assertIsDisplayed()
    }

    @Test
    fun failedShowsTheFailedLabel() {
        outcomeScene(InboxOutcome.Failed)

        composeRule.onNodeWithText(str(R.string.inbox_outcome_failed), substring = true).assertIsDisplayed()
    }

    @Test
    fun notHandledShowsNoIndicator() {
        outcomeScene(InboxOutcome.NotHandled)

        composeRule.onAllNodesWithText(str(R.string.inbox_outcome_failed), substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText(str(R.string.inbox_outcome_dry_run), substring = true).assertCountEquals(0)
        // "Handled" is also a chip, so check the row itself: it carries no outcome text.
        composeRule.onNodeWithText("Title 1", substring = true).assert(!hasText(str(R.string.inbox_outcome_handled), substring = true))
    }

    // endregion

    // region states

    @Test
    fun loadingShowsTheSkeletonWithItsDescription() {
        setLoading(LoadState.Loading)

        composeRule.onNodeWithContentDescription(str(R.string.inbox_loading_description)).assertExists()
    }

    @Test
    fun errorShowsTheCardWithRetry() {
        setLoading(LoadState.Error(IllegalStateException("boom")))

        composeRule.onNodeWithText(str(R.string.inbox_load_error_title)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.inbox_load_error_message)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.inbox_retry)).assertIsDisplayed().performClick()
    }

    @Test
    fun emptyInboxExplainsNothingWasCapturedYet() {
        setContent()

        composeRule.onNodeWithText(str(R.string.inbox_empty_title)).assertIsDisplayed()
        composeRule.onAllNodesWithText(str(R.string.filter_empty_title)).assertCountEquals(0)
    }

    @Test
    fun noResultsOffersClearingTheFilters() {
        setContent(uiState = InboxUiState(searchQuery = "zzz"))

        composeRule.onNodeWithText(str(R.string.filter_empty_title)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.filter_empty_clear)).performClick()

        events shouldContainExactly listOf(InboxEvent.OnClearFilters)
    }

    @Test
    fun permissionRowShowsOnlyWhileAccessIsOff() {
        setContent(uiState = InboxUiState(isNotificationListenerActive = false))

        composeRule.onNodeWithText(str(R.string.inbox_permission_banner)).assertIsDisplayed()
    }

    @Test
    fun noPermissionRowWhileAccessIsOn() {
        setContent(listOf(dayHeader(System.currentTimeMillis()), notification("1")))

        composeRule.onAllNodesWithText(str(R.string.inbox_permission_banner)).assertCountEquals(0)
    }

    // endregion
}
