package dev.gaferneira.notificapp.features.ruletemplates.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.HairlineDivider
import dev.gaferneira.notificapp.core.designsystem.component.QuickFilterChip
import dev.gaferneira.notificapp.core.designsystem.component.QuickFilterChipTone
import dev.gaferneira.notificapp.core.designsystem.component.SearchField
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.rulesharing.RuleTemplates
import dev.gaferneira.notificapp.core.rulesharing.TemplateGoal
import dev.gaferneira.notificapp.features.ruletemplates.contract.RuleTemplatesEvent
import dev.gaferneira.notificapp.features.ruletemplates.contract.RuleTemplatesUiState

/** Back arrow and the gallery title. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RuleTemplatesTopBar(onBackClick: () -> Unit, modifier: Modifier = Modifier) {
    TopAppBar(
        modifier = modifier,
        title = {
            Text(
                text = stringResource(R.string.templates_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
        },
        navigationIcon = {
            IconButton(onClick = onBackClick) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
            }
        },
    )
}

/** Search field and the two filter rows. Kept outside the list so they never scroll away. */
@Composable
internal fun TemplateFilters(uiState: RuleTemplatesUiState, onEvent: (RuleTemplatesEvent) -> Unit, modifier: Modifier = Modifier) {
    val spacing = NotificappTheme.tokens.spacing
    Column(modifier = modifier) {
        SearchField(
            query = uiState.query,
            onQueryChange = { onEvent(RuleTemplatesEvent.OnQueryChanged(it)) },
            placeholder = stringResource(R.string.templates_search_hint),
            clearContentDescription = stringResource(R.string.templates_search_clear),
            modifier = Modifier.padding(horizontal = spacing.gutter, vertical = spacing.xs),
        )
        GoalFilterRow(
            selected = uiState.selectedGoal,
            onSelected = { onEvent(RuleTemplatesEvent.OnGoalSelected(it)) },
        )
        TopicFilterRow(
            topics = uiState.topics,
            selected = uiState.selectedTopic,
            onSelected = { onEvent(RuleTemplatesEvent.OnTopicSelected(it)) },
        )
    }
}

/** Single-select goal filter; "All" (null) first. */
@Composable
private fun GoalFilterRow(selected: TemplateGoal?, onSelected: (TemplateGoal?) -> Unit, modifier: Modifier = Modifier) {
    FilterRow(modifier = modifier) {
        item(key = "all") {
            QuickFilterChip(
                label = stringResource(R.string.templates_filter_all),
                selected = selected == null,
                onClick = { onSelected(null) },
                role = Role.RadioButton,
            )
        }
        items(items = TemplateGoal.entries, key = { it.name }) { goal ->
            QuickFilterChip(
                label = stringResource(goal.labelRes),
                selected = selected == goal,
                onClick = { onSelected(goal) },
                role = Role.RadioButton,
            )
        }
    }
}

/** Optional topic filter: at most one selected, and tapping it again clears it. */
@Composable
private fun TopicFilterRow(topics: List<String>, selected: String?, onSelected: (String) -> Unit, modifier: Modifier = Modifier) {
    FilterRow(modifier = modifier) {
        items(items = topics, key = { it }) { topic ->
            QuickFilterChip(
                label = RuleTemplates.categoryLabelRes(topic)?.let { stringResource(it) } ?: topic,
                selected = selected == topic,
                onClick = { onSelected(topic) },
                tone = QuickFilterChipTone.Accent,
            )
        }
    }
}

@Composable
private fun FilterRow(modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) {
    val spacing = NotificappTheme.tokens.spacing
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = spacing.gutter),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Always-visible escape hatch for people who know what they want, visually secondary to the templates. */
@Composable
internal fun StartFromScratchBar(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    Column(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        HairlineDivider()
        OutlinedButton(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(tokens.spacing.gutter)
                .heightIn(min = tokens.sizes.minTouchTarget),
        ) {
            Icon(imageVector = Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(tokens.sizes.iconSmall))
            Text(
                text = stringResource(R.string.home_create_rule_from_scratch),
                modifier = Modifier.padding(start = tokens.spacing.sm),
            )
        }
    }
}
