package dev.gaferneira.notificapp.features.rules.contract

import dev.gaferneira.notificapp.core.rulesharing.PendingRuleExport
import dev.gaferneira.notificapp.core.rulesharing.WebhookRequirement
import dev.gaferneira.notificapp.core.ui.Resource
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleMatchActivity
import dev.gaferneira.notificapp.domain.model.WEBHOOK_REF_KEY
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf

/**
 * Data class representing the state of rules with filtered results.
 *
 * @property rules The list of filtered rules based on search query and filter
 * @property allRules The complete list of unfiltered rules from the repository
 * @property searchQuery Current search query string
 * @property filter Current applied filter and sort
 * @property quickFilters Counts behind the quick-filter chip row, derived from [allRules]
 * @property activity Per-rule match activity (last 7 days + last match) keyed by rule id; empty
 * while loading or when the activity query fails
 */
data class PendingActivation(val rules: List<Rule>, val gated: List<Rule>, val bulk: Boolean)

enum class ForwardingCard { BLOCKED, EXPLAINER }

data class RulesUiState(
    val forwardingCard: ForwardingCard? = null,
    val pendingActivation: PendingActivation? = null,
    val rules: Resource<ImmutableList<Rule>> = Resource.Loading(),
    val allRules: ImmutableList<Rule> = persistentListOf(),
    val searchQuery: String = "",
    val filter: RuleFilter = RuleFilter(),
    val quickFilters: RuleQuickFilters = RuleQuickFilters(),
    val activity: ImmutableMap<String, RuleMatchActivity> = persistentMapOf(),
    /** Enabled rules that have not run for a while (the Insights "quiet rule" warning, minus the muted ones) */
    val quietRuleIds: ImmutableSet<String> = persistentSetOf(),
    /** A successfully decoded, not-yet-saved import (rules with fresh identities + the webhooks they need) awaiting user confirmation */
    val pendingImport: PendingRuleImport? = null,
    /** Wire names of actions dropped from the pending import because this app version doesn't recognize them */
    val importSkippedActions: List<String> = emptyList(),
    /** Names of extraction fields dropped from the pending import because their method is unsupported by this app version */
    val importSkippedFields: List<String> = emptyList(),
    /** Wire names of imported actions switched off because they need a device-local target (e.g. a webhook) the file can't carry */
    val importNeedsSetupActions: List<String> = emptyList(),
    /** Message to show when decoding an imported rule fails */
    val importError: UiText? = null,
    /** True while the list is in multi-select mode (started with a long press) */
    val isSelecting: Boolean = false,
    /** IDs of the rules selected for export; only meaningful while [isSelecting] */
    val selectedRuleIds: Set<String> = emptySet(),
    /** True while the "delete N rules?" confirmation is shown */
    val showDeleteConfirmation: Boolean = false,
    /** Export waiting for the user to confirm that its webhooks (URLs) are included; null when none */
    val pendingExport: PendingRuleExport? = null,
) {
    /** The rule shown in the import confirmation dialog: the first one of the pending import. */
    val importPreview: Rule? get() = pendingImport?.rules?.firstOrNull()
}

/**
 * Counts behind the quick-filter chip row. Always computed over every rule (not the filtered
 * list), so chip counts stay stable while filtering.
 *
 * @property enabledCount Rules the ENABLED status matches (active, dry-run ones included)
 * @property dryRunCount Rules the DRY_RUN status matches (active and in dry-run)
 * @property disabledCount Rules the DISABLED status matches (not active)
 * @property categories Named categories with their rule count, sorted case-insensitively
 * @property uncategorizedCount Rules without a category
 */
data class RuleQuickFilters(
    val allCount: Int = 0,
    val enabledCount: Int = 0,
    val dryRunCount: Int = 0,
    val disabledCount: Int = 0,
    val categories: List<CategoryCount> = emptyList(),
    val uncategorizedCount: Int = 0,
)

/** A rule category and how many rules use it. */
data class CategoryCount(val name: String, val count: Int)

/**
 * Decoded import awaiting confirmation: [rules] are ready to save once [webhooks] are resolved against
 * local ones. A file with several rules goes through a selection step; [selectedRuleIds] (all by default)
 * says which of them will be imported.
 */
data class PendingRuleImport(
    val rules: List<Rule>,
    val webhooks: List<WebhookRequirement>,
    val selectedRuleIds: Set<String> = rules.map { it.id }.toSet(),
) {
    /** More than one rule: the user picks which ones to import. */
    val needsSelection: Boolean get() = rules.size > 1

    val selectedRules: List<Rule> get() = rules.filter { it.id in selectedRuleIds }

    /** Only the webhooks the selected rules actually use. */
    val selectedWebhooks: List<WebhookRequirement>
        get() {
            val refs = selectedRules.flatMap { rule -> rule.actions.mapNotNull { it.config[WEBHOOK_REF_KEY] } }.toSet()
            return webhooks.filter { it.ref in refs }
        }
}

/**
 * UI Events for RulesScreen.
 */
sealed interface RulesEvent {
    data object OnResume : RulesEvent
    data object OnForwardingSettingsClicked : RulesEvent
    data object OnForwardingExplainerDismissed : RulesEvent
    data class DeviceCredentialResult(val granted: Boolean) : RulesEvent
    data object LoadRules : RulesEvent
    data object Refresh : RulesEvent
    data class OnRuleClick(val ruleId: String) : RulesEvent
    data class OnRuleToggleActive(val ruleId: String) : RulesEvent

    /** Long press on a rule: starts multi-select with it selected (or toggles it when already selecting). */
    data class OnRuleLongClick(val ruleId: String) : RulesEvent

    /** Leaves multi-select mode, dropping the selection. */
    data object OnSelectionCleared : RulesEvent

    /** Selects every rule currently shown (respecting search and filters). */
    data object OnSelectAllClicked : RulesEvent

    /** Asks for confirmation before deleting the selected rules. */
    data object OnDeleteSelectedClicked : RulesEvent
    data object OnDeleteSelectedConfirmed : RulesEvent
    data object OnDeleteSelectedCancelled : RulesEvent

    /** Enables every selected rule. */
    data object OnEnableSelectedClicked : RulesEvent

    /** Disables every selected rule. */
    data object OnDisableSelectedClicked : RulesEvent

    /** Exports the selected rules to a user-chosen file. */
    data object OnSaveSelectedClicked : RulesEvent

    /** Exports the selected rules through the share sheet. */
    data object OnShareSelectedClicked : RulesEvent

    /** The file picker returned; [uri] is null when the user cancelled it. */
    data class OnSaveLocationChosen(val uri: String?) : RulesEvent

    /** User confirmed the webhook warning of the pending export. */
    data object OnExportConfirmed : RulesEvent

    /** User cancelled the webhook warning: nothing is exported. */
    data object OnExportCancelled : RulesEvent
    data object OnAddRuleClick : RulesEvent
    data class OnSearchQueryChange(val query: String) : RulesEvent
    data class OnFilterChange(val filter: RuleFilter) : RulesEvent

    /** Tap on a status quick-filter chip: sets [RuleFilter.status]. */
    data class OnQuickStatusSelected(val status: RuleFilter.Status) : RulesEvent

    /** Tap on a category quick-filter chip: toggles [name] in the filter; null is "Uncategorized". */
    data class OnQuickCategoryToggled(val name: String?) : RulesEvent

    /** Dismisses the "N apps" chip: clears the selected apps and the global-rules toggle. */
    data object OnClearAppFilter : RulesEvent

    /** Removes a single active filter (tap on a dismissible chip under the search bar). */
    data class OnRemoveFilter(val chip: RuleFilterChip) : RulesEvent

    /**
     * Resets the search query and every filter dimension ("no results" empty state action).
     * The sort order is not a filter and is kept.
     */
    data object OnClearFilters : RulesEvent
    data class OnRuleTextReceived(val text: String) : RulesEvent

    /** A document was chosen to import: from the in-app picker or opened from outside the app. It is read off the main thread. */
    data class OnRuleFileChosen(val uri: String) : RulesEvent
    data class OnImportRuleToggled(val ruleId: String) : RulesEvent

    /** Checks or unchecks every rule of the multi-rule import selection. */
    data class OnImportSelectAllChanged(val selectAll: Boolean) : RulesEvent
    data object OnImportConfirmed : RulesEvent
    data object OnImportCancelled : RulesEvent
    data object OnDismissImportError : RulesEvent
}

/**
 * UI Effects (one-time events) for RulesScreen.
 */
sealed interface RulesEffect {
    data class OpenForwardingSettings(val appNotificationsBlocked: Boolean) : RulesEffect
    data class RequestDeviceCredential(val ruleName: String, val destinationLabel: UiText) : RulesEffect
    data class RequestBulkDeviceCredential(val count: Int) : RulesEffect
    data class NavigateToRuleDetails(val ruleId: String) : RulesEffect
    data class NavigateToRuleEditor(val ruleId: String? = null) : RulesEffect
    data class ShowError(val message: UiText) : RulesEffect
    data class ShowSuccess(val message: UiText) : RulesEffect

    /** Open the system file picker (create document) proposing [fileName]; answered by [RulesEvent.OnSaveLocationChosen] */
    data class LaunchSaveFile(val fileName: String) : RulesEffect

    /** Open the system share sheet for the already written file at [uri] */
    data class ShareFile(val uri: String) : RulesEffect
}

/**
 * Filter and sort configuration for rules.
 *
 * Filters (status, categories, apps) narrow the list; [sortBy] only orders it. Sort is therefore
 * NOT an "active filter": it never counts in [isActive] / [activeFilterCount] (badge, "Clear
 * filters" empty-state action) and [withoutFilters] keeps it. Matching lives in
 * [RuleFilter.matches] (see `RuleFiltering.kt`).
 *
 * @property status Status filter: ENABLED = every active rule (dry-run ones included), DRY_RUN =
 * active rules in dry-run, DISABLED = inactive rules
 * @property selectedCategories Selected category names (OR)
 * @property includeUncategorized Also match rules whose category is null (part of the category dimension)
 * @property selectedApps Selected package names (OR). A rule matches when it MENTIONS the app in
 * its target list, in include or exclude mode. Global rules do not match by default.
 * @property includeGlobalRules Only meaningful when [selectedApps] is not empty: additionally match
 * every rule that would run for a selected app (global rules and exclude-mode rules not excluding it)
 */
data class RuleFilter(
    val status: Status = Status.ALL,
    val selectedCategories: Set<String> = emptySet(),
    val includeUncategorized: Boolean = false,
    val selectedApps: Set<String> = emptySet(),
    val includeGlobalRules: Boolean = false,
    val sortBy: SortBy = SortBy.CATEGORY_ASC,
) {
    enum class Status {
        ALL,
        ENABLED,
        DISABLED,

        /** Active rules in dry-run. Appended last: persisted by name, so the order is free. */
        DRY_RUN,
    }

    enum class SortBy {
        CATEGORY_ASC, // Group by category, categories A-Z, rules by name
        NAME_ASC, // Flat list, rules A-Z
        NAME_DESC, // Flat list, rules Z-A
        CREATED_NEWEST, // Flat list, newest first
        CREATED_OLDEST, // Flat list, oldest first
        UPDATED_RECENT, // Flat list, recently modified first
        STATUS, // Group by status (Active first)
    }

    /** True when the category dimension has any selection (named categories or uncategorized). */
    val hasCategoryFilter: Boolean get() = selectedCategories.isNotEmpty() || includeUncategorized

    /** Returns true if any filter dimension is active. Sort is ignored by design. */
    fun isActive(): Boolean = activeFilterCount() > 0

    /** Count of active filter dimensions (status, categories, apps), each counted once. */
    fun activeFilterCount(): Int {
        var count = 0
        if (status != Status.ALL) count++
        if (hasCategoryFilter) count++
        if (selectedApps.isNotEmpty()) count++
        return count
    }

    /** Same sort, every filter dimension reset. */
    fun withoutFilters(): RuleFilter = RuleFilter(sortBy = sortBy)

    /** The individual active filters, in display order, for the dismissible chips row. */
    fun activeChips(): List<RuleFilterChip> = buildList {
        if (status != Status.ALL) add(RuleFilterChip.Status(status))
        selectedCategories.sortedBy { it.lowercase() }.forEach { add(RuleFilterChip.Category(it)) }
        if (includeUncategorized) add(RuleFilterChip.Uncategorized)
        selectedApps.sorted().forEach { add(RuleFilterChip.App(it)) }
        if (selectedApps.isNotEmpty() && includeGlobalRules) add(RuleFilterChip.GlobalRules)
    }

    /** Returns this filter with the single filter represented by [chip] removed. */
    fun without(chip: RuleFilterChip): RuleFilter = when (chip) {
        is RuleFilterChip.Status -> copy(status = Status.ALL)
        is RuleFilterChip.Category -> copy(selectedCategories = selectedCategories - chip.name)
        RuleFilterChip.Uncategorized -> copy(includeUncategorized = false)
        is RuleFilterChip.App -> (selectedApps - chip.packageName).let { apps ->
            // The global-rules toggle is meaningless without apps; never leave it dangling.
            copy(selectedApps = apps, includeGlobalRules = includeGlobalRules && apps.isNotEmpty())
        }
        RuleFilterChip.GlobalRules -> copy(includeGlobalRules = false)
    }
}

/** One removable entry of the active-filters chips row. */
sealed interface RuleFilterChip {
    data class Status(val status: RuleFilter.Status) : RuleFilterChip
    data class Category(val name: String) : RuleFilterChip
    data object Uncategorized : RuleFilterChip
    data class App(val packageName: String) : RuleFilterChip
    data object GlobalRules : RuleFilterChip
}
