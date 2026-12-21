package dev.gaferneira.notificapp.features.rules.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Dataset
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Pin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.BetaBadge
import dev.gaferneira.notificapp.core.designsystem.component.BrandHeroContainer
import dev.gaferneira.notificapp.core.designsystem.component.FlowStepRow
import dev.gaferneira.notificapp.core.designsystem.component.IconBadge
import dev.gaferneira.notificapp.core.designsystem.component.InlineGlyphHint
import dev.gaferneira.notificapp.core.designsystem.component.NotificappCard
import dev.gaferneira.notificapp.core.designsystem.component.SectionHeader
import dev.gaferneira.notificapp.core.designsystem.component.rememberFlowChipWidth
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mapping.ui
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.BETA_ACTION_TYPES

/** Action types featured in the rules explainer, in display order. */
private val explainerActions = listOf(
    ActionType.DISMISS_NOTIFICATION,
    ActionType.SNOOZE_NOTIFICATION,
    ActionType.CREATE_ALARM,
    ActionType.FLASH_ALERT,
    ActionType.READ_ALOUD,
    ActionType.COPY_TO_CLIPBOARD,
    ActionType.QUICK_ACTIONS,
    ActionType.SEND_WEBHOOK,
    ActionType.SEND_REPLY,
    ActionType.SAVE_DATA,
)

private const val ACTION_GRID_COLUMNS = 2

/**
 * First-run state: the user has no rules at all, so the screen teaches what a rule is, what it can
 * match and do, how to try one safely, and points at the bottom bar's create button to start. The
 * content is static (string resources) and checked against `docs/capabilities.md` in review.
 */
@Composable
internal fun EmptyRulesState(modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = tokens.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.sectionGap),
    ) {
        ExplainerHero()
        ExplainerAnatomy()
        ExplainerMatches()
        ExplainerActions()
        ExplainerSafety()
        ExplainerStart()
    }
}

@Composable
private fun ExplainerHero() {
    val tokens = NotificappTheme.tokens
    BrandHeroContainer {
        Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
            Text(
                text = stringResource(R.string.rules_explainer_hero_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.rules_explainer_hero_body),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.onBrandSecondary,
            )
        }
    }
}

/** A titled block: a section header over its content. */
@Composable
private fun ExplainerSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.headerGap)) {
        SectionHeader(title = title)
        content()
    }
}

/**
 * WHEN -> DO, each explained in a sentence: the one idea everything else hangs on. Both chips share
 * the width of the wider one (measured, so translated labels fit). Under the WHEN chip an arrow
 * stretches down the full height of the WHEN explanation and points at the DO chip.
 */
@Composable
private fun ExplainerAnatomy() {
    val tokens = NotificappTheme.tokens
    val chipWidth = rememberFlowChipWidth()
    ExplainerSection(stringResource(R.string.rules_explainer_how_title)) {
        NotificappCard {
            Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                FlowStepRow(
                    label = stringResource(R.string.rules_explainer_when_label),
                    container = tokens.colorScheme.primaryContainer,
                    content = tokens.colorScheme.onPrimaryContainer,
                    chipMinWidth = chipWidth.width,
                    onChipMeasured = chipWidth::onMeasured,
                    showConnector = true,
                ) { AnatomyText(stringResource(R.string.rules_explainer_when_body)) }
                FlowStepRow(
                    label = stringResource(R.string.rules_explainer_do_label),
                    container = tokens.colors.accentContainer,
                    content = tokens.colors.onAccentContainer,
                    chipMinWidth = chipWidth.width,
                    onChipMeasured = chipWidth::onMeasured,
                    showConnector = false,
                ) { AnatomyText(stringResource(R.string.rules_explainer_do_body)) }
            }
        }
    }
}

@Composable
private fun AnatomyText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = NotificappTheme.tokens.colors.textPrimary,
    )
}

@Composable
private fun ExplainerMatches() {
    val tokens = NotificappTheme.tokens
    ExplainerSection(stringResource(R.string.rules_explainer_match_title)) {
        NotificappCard {
            Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
                IconTextRow(Icons.Outlined.Apps, stringResource(R.string.rules_explainer_match_apps))
                IconTextRow(Icons.AutoMirrored.Outlined.Notes, stringResource(R.string.rules_explainer_match_text))
                IconTextRow(Icons.Outlined.Pin, stringResource(R.string.rules_explainer_match_numbers))
                IconTextRow(Icons.Outlined.Dataset, stringResource(R.string.rules_explainer_match_values))
                IconTextRow(Icons.Outlined.CalendarMonth, stringResource(R.string.rules_explainer_match_day))
                IconTextRow(Icons.Outlined.Schedule, stringResource(R.string.rules_explainer_match_time))
            }
        }
    }
}

@Composable
private fun IconTextRow(icon: ImageVector, text: String) {
    val tokens = NotificappTheme.tokens
    Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(tokens.sizes.icon),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Two columns of action tiles; each uses the same icon, label and description as the editor's action picker. */
@Composable
private fun ExplainerActions() {
    val tokens = NotificappTheme.tokens
    ExplainerSection(stringResource(R.string.rules_explainer_do_title)) {
        Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.cardGap)) {
            explainerActions.chunked(ACTION_GRID_COLUMNS).forEach { rowActions ->
                // Tiles size to their own text: an intrinsic-height row under-measures the styled
                // card's padding and clips the description.
                Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.cardGap)) {
                    rowActions.forEach { type -> ActionTile(type, Modifier.weight(1f)) }
                    // An odd last row keeps its tile at half width instead of stretching it.
                    if (rowActions.size < ACTION_GRID_COLUMNS) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ActionTile(type: ActionType, modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    val ui = type.ui()
    NotificappCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
            IconBadge(icon = ui.icon)
            Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(ui.labelRes),
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.colors.textPrimary,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (type in BETA_ACTION_TYPES) BetaBadge()
            }
            Text(
                text = stringResource(ui.descriptionRes),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textSecondary,
            )
        }
    }
}

@Composable
private fun ExplainerSafety() {
    val tokens = NotificappTheme.tokens
    ExplainerSection(stringResource(R.string.rules_explainer_safe_title)) {
        NotificappCard {
            Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
                IconTextRow(Icons.Outlined.History, stringResource(R.string.rules_explainer_safe_history))
                IconTextRow(Icons.Outlined.Science, stringResource(R.string.rules_explainer_safe_dry_run))
            }
        }
    }
}

/**
 * Explains where rules come from and points at the bottom bar's create button (the bar's own
 * arrow bounces above it while there are no rules). No buttons here: "+" is the single way to
 * create a rule.
 */
@Composable
private fun ExplainerStart() {
    val tokens = NotificappTheme.tokens
    ExplainerSection(stringResource(R.string.rules_explainer_start_title)) {
        NotificappCard {
            Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
                Text(
                    text = stringResource(R.string.rules_explainer_start_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.colors.textPrimary,
                )
                InlineGlyphHint(
                    template = stringResource(R.string.rules_explainer_start_hint),
                    contentDescription = stringResource(R.string.rules_explainer_start_hint_a11y),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
