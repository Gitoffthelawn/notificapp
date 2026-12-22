package dev.gaferneira.notificapp.features.rules.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.common.Failure
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.Resource
import dev.gaferneira.notificapp.core.ui.navigation.NavOptions
import dev.gaferneira.notificapp.core.ui.navigation.Screen
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.RuleMatchActivity
import dev.gaferneira.notificapp.features.rules.contract.CategoryCount
import dev.gaferneira.notificapp.features.rules.contract.RuleFilter
import dev.gaferneira.notificapp.features.rules.contract.RuleQuickFilters
import dev.gaferneira.notificapp.features.rules.contract.RulesEvent
import dev.gaferneira.notificapp.features.rules.contract.RulesUiState
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Rule
import org.junit.Test
import dev.gaferneira.notificapp.domain.model.Rule as RuleModel

/**
 * Stateless [RulesScreenContent] states. Strings come from resources so the tests are
 * locale-agnostic; `RulesViewModel` logic is covered by its own unit tests.
 */
class RulesScreenContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val resources get() = InstrumentationRegistry.getInstrumentation().targetContext.resources

    private fun string(id: Int): String = resources.getString(id)

    private val events = mutableListOf<RulesEvent>()
    private val navigations = mutableListOf<Screen>()

    private fun setContent(uiState: RulesUiState) {
        composeRule.setContent {
            NotificappTheme {
                RulesScreenContent(
                    uiState = uiState,
                    onEvent = { events += it },
                    navigateTo = { screen: Screen, _: NavOptions? -> navigations += screen },
                    onShowFilterSheet = {},
                )
            }
        }
    }

    private fun rule(
        id: String,
        name: String = "Rule $id",
        category: String? = null,
        isActive: Boolean = true,
        isDryRun: Boolean = false,
    ) = RuleModel(id = id, name = name, description = null, category = category, isActive = isActive, isDryRun = isDryRun)

    private fun state(
        rules: List<RuleModel>,
        filter: RuleFilter = RuleFilter(sortBy = RuleFilter.SortBy.NAME_ASC),
        quickFilters: RuleQuickFilters = RuleQuickFilters(allCount = rules.size),
        activity: Map<String, RuleMatchActivity> = emptyMap(),
        /** Non-null puts the list in multi-select mode with these rules checked. */
        selected: Set<String>? = null,
    ) = RulesUiState(
        rules = Resource.Success(rules.toImmutableList()),
        allRules = rules.toImmutableList(),
        filter = filter,
        quickFilters = quickFilters,
        activity = persistentMapOf(*activity.toList().toTypedArray()),
        isSelecting = selected != null,
        selectedRuleIds = selected.orEmpty(),
    )

    private val twoRules = listOf(rule("a", category = "Finance"), rule("b", category = "Delivery"))

    private val quick = RuleQuickFilters(
        allCount = 5,
        enabledCount = 3,
        dryRunCount = 1,
        disabledCount = 2,
        categories = listOf(CategoryCount("Delivery", 2), CategoryCount("Finance", 3)),
        uncategorizedCount = 0,
    )

    private fun chip(label: String) = hasText(label).and(isSelectable())

    private val chipRow = hasScrollToNodeAction().and(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))

    /** The chip row is a LazyRow: chips past the screen edge are not composed until scrolled to. */
    private fun scrollToChip(label: String) {
        composeRule.onNode(chipRow)
            .performScrollToNode(chip(label))
    }

    private fun scrollToAppChip(description: String) {
        composeRule.onNode(chipRow)
            .performScrollToNode(hasContentDescription(description, substring = true))
    }

    // region empty explainer

    @Test
    fun empty_showsExplainerAndPointsAtCreateButton() {
        setContent(RulesUiState(rules = Resource.Success(emptyList<RuleModel>().toImmutableList())))

        composeRule.onNodeWithText(string(R.string.rules_explainer_hero_title)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.rules_explainer_start_body)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription(string(R.string.rules_explainer_start_hint_a11y)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun empty_offersNoCreateButtonsOfItsOwn() {
        setContent(RulesUiState(rules = Resource.Success(emptyList<RuleModel>().toImmutableList())))

        composeRule.onAllNodesWithTextCount(string(R.string.create_rule_option_scratch_title)) shouldBe 0
        events shouldContainExactly emptyList()
        navigations shouldContainExactly emptyList()
    }

    @Test
    fun empty_hidesSearchAndChipRow() {
        setContent(RulesUiState(rules = Resource.Success(emptyList<RuleModel>().toImmutableList())))

        composeRule.onAllNodesWithTextCount(string(R.string.rules_search_placeholder)) shouldBe 0
    }

    // endregion

    // region loading and error

    @Test
    fun loading_exposesLoadingDescriptionBeforeAndAfterSkeletonDelay() {
        composeRule.mainClock.autoAdvance = false
        setContent(RulesUiState(rules = Resource.Loading()))

        composeRule.onNodeWithContentDescription(string(R.string.rules_loading_description)).assertExists()
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.onNodeWithContentDescription(string(R.string.rules_loading_description)).assertExists()
    }

    @Test
    fun error_retryReloadsRules() {
        setContent(RulesUiState(rules = Resource.Error(Failure.UnknownException())))

        composeRule.onNodeWithText(string(R.string.rules_load_error_title)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.rules_retry)).performClick()

        events shouldContainExactly listOf(RulesEvent.LoadRules)
    }

    // endregion

    // region chip row

    @Test
    fun chipRow_showsStatusAndCategoryChipsWithCounts() {
        setContent(state(rules = twoRules, quickFilters = quick))

        composeRule.onNode(chip(string(R.string.status_all)).and(hasText("5", substring = true))).assertIsDisplayed()
        composeRule.onNode(chip(string(R.string.rules_quick_status_active)).and(hasText("3", substring = true))).assertIsDisplayed()
        composeRule.onNode(chip(string(R.string.status_dry_run)).and(hasText("1", substring = true))).assertIsDisplayed()
        composeRule.onNode(chip(string(R.string.rules_quick_status_off)).and(hasText("2", substring = true))).assertIsDisplayed()
        scrollToChip("Delivery")
        composeRule.onNode(chip("Delivery").and(hasText("2", substring = true))).assertIsDisplayed()
        scrollToChip("Finance")
        composeRule.onNode(chip("Finance").and(hasText("3", substring = true))).assertIsDisplayed()
    }

    @Test
    fun chipRow_statusChipFiresQuickStatusSelected() {
        setContent(state(rules = twoRules, quickFilters = quick))

        composeRule.onNode(chip(string(R.string.status_dry_run))).performClick()
        composeRule.onNode(chip(string(R.string.rules_quick_status_off))).performClick()

        events shouldContainExactly listOf(
            RulesEvent.OnQuickStatusSelected(RuleFilter.Status.DRY_RUN),
            RulesEvent.OnQuickStatusSelected(RuleFilter.Status.DISABLED),
        )
    }

    @Test
    fun chipRow_categoryChipFiresQuickCategoryToggled() {
        setContent(state(rules = twoRules, quickFilters = quick))

        scrollToChip("Finance")
        composeRule.onNode(chip("Finance")).performClick()

        events shouldContainExactly listOf(RulesEvent.OnQuickCategoryToggled("Finance"))
    }

    @Test
    fun chipRow_uncategorizedChipTogglesNullCategory() {
        setContent(state(rules = twoRules, quickFilters = quick.copy(uncategorizedCount = 1)))

        scrollToChip(string(R.string.rules_group_uncategorized))
        composeRule.onNode(chip(string(R.string.rules_group_uncategorized))).performClick()

        events shouldContainExactly listOf(RulesEvent.OnQuickCategoryToggled(null))
    }

    @Test
    fun chipRow_appChipClearsAppFilter() {
        val filter = RuleFilter(selectedApps = setOf("pkg.one", "pkg.two"), sortBy = RuleFilter.SortBy.NAME_ASC)
        setContent(state(rules = twoRules, filter = filter, quickFilters = quick))

        scrollToAppChip("2 apps")
        composeRule.onNode(hasContentDescription("2 apps", substring = true)).performClick()

        events shouldContainExactly listOf(RulesEvent.OnClearAppFilter)
    }

    @Test
    fun chipRow_hiddenWithASingleRule() {
        val single = listOf(rule("a"))
        setContent(state(rules = single, quickFilters = RuleQuickFilters(allCount = 1, enabledCount = 1)))

        composeRule.onNodeWithText(string(R.string.rules_search_placeholder)).assertIsDisplayed()
        composeRule.onAllNodesWithTextCount(string(R.string.rules_quick_status_active)) shouldBe 0
    }

    // endregion

    // region rows

    @Test
    fun row_activityLineVariants() {
        val now = System.currentTimeMillis()
        val rules = listOf(rule("recent"), rule("stale"), rule("never"))
        setContent(
            state(
                rules = rules,
                activity = mapOf(
                    "recent" to RuleMatchActivity("recent", matchesLast7Days = 3, lastMatchedAt = now - 2 * HOUR_MS),
                    "stale" to RuleMatchActivity("stale", matchesLast7Days = 0, lastMatchedAt = now - 20 * DAY_MS),
                ),
            ),
        )

        val recentPrefix = resources.getQuantityString(R.plurals.rules_activity_recent, 3, 3, "").substringBefore("·").trim()
        val lastPrefix = resources.getString(R.string.rules_activity_last, "").trim()
        composeRule.onNode(hasText(recentPrefix, substring = true)).assertIsDisplayed()
        composeRule.onNode(hasText(lastPrefix, substring = true)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.rules_activity_none)).assertIsDisplayed()
    }

    @Test
    fun row_dryRunRuleShowsPill() {
        setContent(state(rules = listOf(rule("a", isDryRun = true), rule("b"))))

        composeRule.onAllNodes(hasText(string(R.string.status_dry_run)).and(!isSelectable())).fetchSemanticsNodes().size shouldBe 1
    }

    @Test
    fun row_quietRuleShowsPillUnlessDryRunOrOff() {
        val rules = listOf(rule("a"), rule("b", isDryRun = true), rule("c").copy(isActive = false), rule("d"))
        setContent(state(rules = rules).copy(quietRuleIds = persistentSetOf("a", "b", "c")))

        composeRule.onAllNodesWithTextCount(string(R.string.rules_card_quiet)) shouldBe 1
    }

    @Test
    fun row_toggleFiresToggleActive() {
        setContent(state(rules = twoRules))

        composeRule.onNodeWithContentDescription(resources.getString(R.string.rules_card_toggle_cd, "Rule a")).performClick()

        events shouldContainExactly listOf(RulesEvent.OnRuleToggleActive("a"))
    }

    @Test
    fun row_scopeAndCategoryLine() {
        val scoped = RuleModel(
            id = "s",
            name = "Scoped",
            description = null,
            category = "Finance",
            targetApps = listOf(AppInfo("pkg.x", "Bank")).toImmutableList(),
        )
        setContent(state(rules = listOf(scoped, rule("b"))))

        composeRule.onNodeWithText(resources.getString(R.string.rules_card_scope_category, "Bank", "Finance")).assertIsDisplayed()
    }

    // endregion

    @Test
    fun noResults_clearFiltersFiresClearFilters() {
        setContent(state(rules = twoRules, quickFilters = quick).copy(rules = Resource.Success(emptyList<RuleModel>().toImmutableList())))

        composeRule.onNodeWithText(string(R.string.rules_no_results_title)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.rules_clear_filters)).performClick()

        events shouldContainExactly listOf(RulesEvent.OnClearFilters)
    }

    @Test
    fun selectionMode_showsCountAndHidesSwitches() {
        setContent(state(rules = twoRules, selected = setOf("a")))

        composeRule.onNodeWithText(resources.getQuantityString(R.plurals.rules_selection_count, 1, 1)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(string(R.string.rules_selection_exit_cd)).assertIsDisplayed()
        composeRule.onAllNodesWithContentDescriptionCount(resources.getString(R.string.rules_card_toggle_cd, "Rule a")) shouldBe 0
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(text: String): Int = onAllNodes(hasText(text)).fetchSemanticsNodes().size

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithContentDescriptionCount(description: String): Int = onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().size

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 24 * HOUR_MS
    }
}
