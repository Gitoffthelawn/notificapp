package dev.gaferneira.notificapp.features.rules.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.core.common.Failure
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.Resource
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleMatchActivity
import dev.gaferneira.notificapp.features.rules.contract.CategoryCount
import dev.gaferneira.notificapp.features.rules.contract.RuleFilter
import dev.gaferneira.notificapp.features.rules.contract.RuleQuickFilters
import dev.gaferneira.notificapp.features.rules.contract.RulesUiState
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList

// region Preview data

private val now = System.currentTimeMillis()
private const val HOUR_MS = 3_600_000L
private const val DAY_MS = 24 * HOUR_MS

private val previewRules = persistentListOf(
    Rule(
        id = "1",
        name = "ICA Purchase",
        description = "Extract purchase info from ICA",
        category = "Finance",
        targetApps = persistentListOf(AppInfo("com.ica", "ICA", null)),
    ),
    Rule(
        id = "2",
        name = "A very long rule name that keeps going well past the available width of the row",
        description = null,
        category = "Finance and personal budgeting with a very long category name",
        isDryRun = true,
        targetApps = persistentListOf(AppInfo("com.example.verylongappnameexample", "An app with a very long display name", null)),
    ),
    Rule(
        id = "3",
        name = "Muted chats",
        description = null,
        category = "Noise control",
        isActive = false,
        targetApps = persistentListOf(AppInfo("com.a", "A", null), AppInfo("com.b", "B", null)),
        isIncludeMode = false,
    ),
    Rule(id = "4", name = "PostNord Tracker", description = null, category = "Deliveries", targetApps = persistentListOf()),
    Rule(id = "5", name = "OTP codes", description = null, targetApps = persistentListOf()),
)

private val previewActivity = persistentMapOf(
    "1" to RuleMatchActivity(ruleId = "1", matchesLast7Days = 3, lastMatchedAt = now - 2 * HOUR_MS),
    "2" to RuleMatchActivity(ruleId = "2", matchesLast7Days = 1, lastMatchedAt = now - DAY_MS),
    "3" to RuleMatchActivity(ruleId = "3", matchesLast7Days = 0, lastMatchedAt = now - 20 * DAY_MS),
)

private val previewQuickFilters = RuleQuickFilters(
    allCount = 5,
    enabledCount = 4,
    dryRunCount = 1,
    disabledCount = 1,
    categories = listOf(CategoryCount("Finance", 2), CategoryCount("Deliveries", 1), CategoryCount("Noise control", 1)),
    uncategorizedCount = 1,
)

private fun listState(
    filter: RuleFilter = RuleFilter(),
    selectedRuleIds: Set<String> = emptySet(),
    isSelecting: Boolean = false,
) = RulesUiState(
    rules = Resource.Success(previewRules),
    allRules = previewRules,
    filter = filter,
    quickFilters = previewQuickFilters,
    activity = previewActivity,
    quietRuleIds = persistentSetOf("4"),
    isSelecting = isSelecting,
    selectedRuleIds = selectedRuleIds,
)

@Composable
private fun PreviewScreen(uiState: RulesUiState, darkTheme: Boolean = false) {
    NotificappTheme(darkTheme = darkTheme) {
        RulesScreenContent(
            uiState = uiState,
            onEvent = {},
            navigateTo = { _, _ -> },
            onShowFilterSheet = {},
        )
    }
}

// endregion

// region List

@Preview(showBackground = true, name = "List")
@Composable
private fun RulesListPreview() = PreviewScreen(listState(filter = RuleFilter(sortBy = RuleFilter.SortBy.CATEGORY_ASC)))

@Preview(showBackground = true, name = "List (dark)", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RulesListPreviewDark() = PreviewScreen(listState(filter = RuleFilter(sortBy = RuleFilter.SortBy.CATEGORY_ASC)), darkTheme = true)

@Preview(showBackground = true, name = "List (large font)", fontScale = 2f)
@Composable
private fun RulesListPreviewLargeFont() = PreviewScreen(listState())

@Preview(showBackground = true, name = "Filters active")
@Composable
private fun RulesListFilteredPreview() = PreviewScreen(
    listState(filter = RuleFilter(status = RuleFilter.Status.DRY_RUN, selectedCategories = setOf("Finance"), selectedApps = setOf("com.ica", "com.a"))),
)

@Preview(showBackground = true, name = "Selection mode")
@Composable
private fun RulesSelectionPreview() = PreviewScreen(listState(isSelecting = true, selectedRuleIds = setOf("1", "4")))

@Preview(showBackground = true, name = "Selection mode (dark)", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RulesSelectionPreviewDark() = PreviewScreen(listState(isSelecting = true, selectedRuleIds = setOf("1", "4")), darkTheme = true)

// endregion

// region Other states

@Preview(showBackground = true, name = "Loading")
@Composable
private fun RulesLoadingPreview() = PreviewScreen(RulesUiState(rules = Resource.Loading()))

@Preview(showBackground = true, name = "Loading (dark)", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RulesLoadingPreviewDark() = PreviewScreen(RulesUiState(rules = Resource.Loading()), darkTheme = true)

@Preview(showBackground = true, name = "Error")
@Composable
private fun RulesErrorPreview() = PreviewScreen(RulesUiState(rules = Resource.Error(Failure.ApplicationException("Failed to connect to database"))))

@Preview(showBackground = true, name = "Error (dark)", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RulesErrorPreviewDark() = PreviewScreen(
    RulesUiState(rules = Resource.Error(Failure.ApplicationException("Failed to connect to database"))),
    darkTheme = true,
)

@Preview(showBackground = true, name = "Empty explainer", heightDp = 1400)
@Composable
private fun RulesEmptyPreview() = PreviewScreen(RulesUiState(rules = Resource.Success(persistentListOf())))

@Preview(showBackground = true, name = "Empty explainer (dark)", heightDp = 1400, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RulesEmptyPreviewDark() = PreviewScreen(RulesUiState(rules = Resource.Success(persistentListOf())), darkTheme = true)

@Preview(showBackground = true, name = "Empty explainer (large font)", heightDp = 2400, fontScale = 2f)
@Composable
private fun RulesEmptyPreviewLargeFont() = PreviewScreen(RulesUiState(rules = Resource.Success(persistentListOf())))

@Preview(showBackground = true, name = "No results")
@Composable
private fun RulesNoResultsPreview() = PreviewScreen(
    listState(filter = RuleFilter()).copy(rules = Resource.Success(persistentListOf<Rule>().toImmutableList()), searchQuery = "zzz"),
)

@Preview(showBackground = true, name = "No results (dark)", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RulesNoResultsPreviewDark() = PreviewScreen(
    listState(filter = RuleFilter()).copy(rules = Resource.Success(persistentListOf<Rule>().toImmutableList()), searchQuery = "zzz"),
    darkTheme = true,
)

// endregion
