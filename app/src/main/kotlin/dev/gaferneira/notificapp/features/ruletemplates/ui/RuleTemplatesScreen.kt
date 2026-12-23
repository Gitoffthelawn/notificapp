package dev.gaferneira.notificapp.features.ruletemplates.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.FilterEmptyState
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.core.ui.navigation.NavOptions
import dev.gaferneira.notificapp.core.ui.navigation.Routes
import dev.gaferneira.notificapp.core.ui.navigation.Screen
import dev.gaferneira.notificapp.core.ui.rule.RuleTemplateCard
import dev.gaferneira.notificapp.features.ruletemplates.contract.RuleTemplateItem
import dev.gaferneira.notificapp.features.ruletemplates.contract.RuleTemplatesEffect
import dev.gaferneira.notificapp.features.ruletemplates.contract.RuleTemplatesEvent
import dev.gaferneira.notificapp.features.ruletemplates.contract.RuleTemplatesUiState
import dev.gaferneira.notificapp.features.ruletemplates.viewmodel.RuleTemplatesViewModel

/** Description lines shown per template; the longest catalog descriptions fit in three. */
private const val DESCRIPTION_MAX_LINES = 3

@Composable
fun RuleTemplatesScreen(
    navigateTo: (Screen, NavOptions?) -> Unit,
    navigateBack: () -> Unit,
    viewModel: RuleTemplatesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    CollectOneOffEffects(viewModel.effect) { effect ->
        when (effect) {
            // Keep the gallery on the back stack: backing out of the editor returns to it so the
            // user can pick a different template.
            is RuleTemplatesEffect.OpenRuleEditor -> navigateTo(
                Routes.ruleEditor(templateAssetFileName = effect.templateAssetFileName),
                null,
            )
        }
    }

    RuleTemplatesContent(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        navigateBack = navigateBack,
    )
}

@Composable
internal fun RuleTemplatesContent(
    uiState: RuleTemplatesUiState,
    onEvent: (RuleTemplatesEvent) -> Unit,
    navigateBack: () -> Unit,
) {
    val tokens = NotificappTheme.tokens
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = { RuleTemplatesTopBar(onBackClick = navigateBack) },
        bottomBar = { StartFromScratchBar(onClick = { onEvent(RuleTemplatesEvent.OnStartFromScratch) }) },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TemplateFilters(uiState = uiState, onEvent = onEvent)
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = tokens.spacing.gutter, vertical = tokens.spacing.xs),
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.cardGap),
            ) {
                item(key = "subtitle") {
                    Text(
                        text = stringResource(R.string.templates_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.colors.textSecondary,
                    )
                }
                items(items = uiState.templates, key = { it.info.assetFileName }) { item ->
                    TemplateCard(item = item, onClick = { onEvent(RuleTemplatesEvent.OnTemplateClick(item.info)) })
                }
                if (uiState.templates.isEmpty()) {
                    item(key = "empty") {
                        FilterEmptyState(
                            onClearFilters = { onEvent(RuleTemplatesEvent.OnClearFilters) },
                            modifier = Modifier.fillParentMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplateCard(item: RuleTemplateItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val template = item.info
    val matchCount = item.matchCount
    RuleTemplateCard(
        category = stringResource(template.categoryRes),
        name = stringResource(template.nameRes),
        description = stringResource(template.descriptionRes),
        onClick = onClick,
        modifier = modifier,
        descriptionMaxLines = DESCRIPTION_MAX_LINES,
        statusText = when {
            item.isAdded -> stringResource(R.string.templates_added)
            matchCount != null && matchCount > 0 ->
                pluralStringResource(R.plurals.templates_evidence_matches, matchCount, matchCount)
            else -> null
        },
    )
}
