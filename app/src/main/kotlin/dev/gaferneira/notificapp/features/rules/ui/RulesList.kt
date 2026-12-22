package dev.gaferneira.notificapp.features.rules.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.AdvisoryCard
import dev.gaferneira.notificapp.core.designsystem.component.GroupedListCard
import dev.gaferneira.notificapp.core.designsystem.component.SectionHeader
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleMatchActivity
import dev.gaferneira.notificapp.features.rules.contract.ForwardingCard
import dev.gaferneira.notificapp.features.rules.contract.RuleFilter
import dev.gaferneira.notificapp.features.rules.contract.RulesEvent
import dev.gaferneira.notificapp.features.rules.contract.RulesUiState

@Composable
internal fun SuccessState(
    rules: List<Rule>,
    uiState: RulesUiState,
    onEvent: (RulesEvent) -> Unit,
) {
    val tokens = NotificappTheme.tokens
    val hasAnyRules = uiState.allRules.isNotEmpty()
    Column {
        // Nothing to search or filter until the first rule exists.
        if (hasAnyRules) {
            RulesHeader(
                searchQuery = uiState.searchQuery,
                filter = uiState.filter,
                quickFilters = uiState.quickFilters,
                onEvent = onEvent,
            )
            Spacer(modifier = Modifier.height(tokens.spacing.sm))
        }

        when {
            rules.isNotEmpty() -> RulesList(
                rules = rules,
                filter = uiState.filter,
                activity = uiState.activity,
                quietRuleIds = uiState.quietRuleIds,
                selectedRuleIds = uiState.selectedRuleIds.takeIf { uiState.isSelecting },
                forwardingCard = uiState.forwardingCard,
                onEvent = onEvent,
            )
            hasAnyRules -> {
                uiState.forwardingCard?.let { card ->
                    ForwardingSafeguardCard(card = card, onEvent = onEvent)
                    Spacer(modifier = Modifier.height(tokens.spacing.sm))
                }
                NoResultsState(onClearFilters = { onEvent(RulesEvent.OnClearFilters) })
            }
            else -> EmptyRulesState()
        }
    }
}

@Composable
private fun RulesList(
    rules: List<Rule>,
    filter: RuleFilter,
    activity: Map<String, RuleMatchActivity>,
    quietRuleIds: Set<String>,
    selectedRuleIds: Set<String>?,
    forwardingCard: ForwardingCard?,
    onEvent: (RulesEvent) -> Unit,
) {
    val tokens = NotificappTheme.tokens
    // Determine grouping based on sort option. Keys stay language-neutral; headers are resolved
    // to localized labels at render time.
    val groupedRules = remember(rules, filter.sortBy) {
        when (filter.sortBy) {
            RuleFilter.SortBy.CATEGORY_ASC -> rules.groupBy { it.category.orEmpty() }
            RuleFilter.SortBy.STATUS -> rules.groupBy { it.isActive.toString() }
            else -> mapOf("" to rules) // Flat list - no grouping
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.sectionGap),
        contentPadding = PaddingValues(bottom = tokens.spacing.lg),
    ) {
        if (forwardingCard != null) {
            item(key = "forwarding_safeguard") {
                ForwardingSafeguardCard(card = forwardingCard, onEvent = onEvent)
            }
        }
        groupedRules.forEach { (groupKey, groupRules) ->
            item(key = "group_$groupKey") {
                Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.headerGap)) {
                    // Flat lists use a single "" group and show no header. For category grouping "" is
                    // the uncategorized group, which still gets a header.
                    when (filter.sortBy) {
                        RuleFilter.SortBy.CATEGORY_ASC -> SectionHeader(
                            title = stringResource(
                                R.string.rules_group_header,
                                groupKey.ifEmpty { stringResource(R.string.rules_group_uncategorized) },
                                groupRules.size,
                            ),
                        )
                        RuleFilter.SortBy.STATUS -> SectionHeader(
                            title = stringResource(
                                R.string.rules_group_header,
                                stringResource(if (groupKey.toBoolean()) R.string.status_enabled else R.string.status_disabled),
                                groupRules.size,
                            ),
                        )
                        else -> Unit
                    }
                    GroupedListCard(items = groupRules) { rule ->
                        RuleRow(
                            rule = rule,
                            activity = activity[rule.id],
                            isQuiet = rule.id in quietRuleIds,
                            onClick = { onEvent(RulesEvent.OnRuleClick(rule.id)) },
                            onToggleActive = { onEvent(RulesEvent.OnRuleToggleActive(rule.id)) },
                            onLongClick = { onEvent(RulesEvent.OnRuleLongClick(rule.id)) },
                            selected = selectedRuleIds?.let { rule.id in it },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ForwardingSafeguardCard(
    modifier: Modifier = Modifier,
    card: ForwardingCard,
    onEvent: (RulesEvent) -> Unit,
) {
    when (card) {
        ForwardingCard.BLOCKED -> AdvisoryCard(
            modifier = modifier,
            icon = Icons.Outlined.Warning,
            title = stringResource(R.string.outbound_blocked_title),
            message = stringResource(R.string.outbound_blocked_message),
            actionLabel = stringResource(R.string.outbound_blocked_action),
            onAction = { onEvent(RulesEvent.OnForwardingSettingsClicked) },
        )
        ForwardingCard.EXPLAINER -> AdvisoryCard(
            modifier = modifier,
            icon = Icons.Outlined.Info,
            title = stringResource(R.string.outbound_explainer_title),
            message = stringResource(R.string.outbound_explainer_message),
            actionLabel = stringResource(R.string.outbound_explainer_action),
            onAction = { onEvent(RulesEvent.OnForwardingExplainerDismissed) },
        )
    }
}

@Preview
@Preview(uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ForwardingSafeguardCardPreview() {
    NotificappTheme {
        Column(verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.md)) {
            ForwardingSafeguardCard(card = ForwardingCard.BLOCKED, onEvent = {})
            ForwardingSafeguardCard(card = ForwardingCard.EXPLAINER, onEvent = {})
        }
    }
}
