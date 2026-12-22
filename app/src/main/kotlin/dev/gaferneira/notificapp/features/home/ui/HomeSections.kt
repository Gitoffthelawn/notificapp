package dev.gaferneira.notificapp.features.home.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.style.Style
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextOverflow
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.AdvisoryCard
import dev.gaferneira.notificapp.core.designsystem.component.CreateButtonHint
import dev.gaferneira.notificapp.core.designsystem.component.GroupedListCard
import dev.gaferneira.notificapp.core.designsystem.component.NotificappCard
import dev.gaferneira.notificapp.core.designsystem.component.SectionHeader
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.rulesharing.RuleTemplateInfo
import dev.gaferneira.notificapp.core.ui.app.AppIcon
import dev.gaferneira.notificapp.core.ui.rule.RuleTemplateCard
import dev.gaferneira.notificapp.features.home.contract.RecentActivityUi
import dev.gaferneira.notificapp.features.home.contract.RecurringSuggestionUi
import dev.gaferneira.notificapp.util.timeAgo
import kotlinx.collections.immutable.ImmutableList
import java.util.Date

/** Advisory (not broken): a compact card below the hero with a coral icon and a text action. */
@Composable
internal fun BatteryHintCard(onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    AdvisoryCard(
        modifier = modifier,
        icon = Icons.Outlined.BatteryAlert,
        title = stringResource(R.string.home_battery_hint_title),
        message = stringResource(R.string.home_battery_hint_message),
        actionLabel = stringResource(R.string.home_battery_hint_button),
        onAction = onOpenSettings,
    )
}

@Composable
internal fun StarterTemplates(
    templates: ImmutableList<RuleTemplateInfo>,
    onCreateFromTemplate: (RuleTemplateInfo) -> Unit,
    cardStyle: Style = Style,
    cardShape: Shape = MaterialTheme.shapes.large,
) {
    val tokens = NotificappTheme.tokens
    Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
        templates.forEach { template ->
            RuleTemplateCard(
                category = stringResource(template.categoryRes),
                name = stringResource(template.nameRes),
                description = stringResource(template.descriptionRes),
                onClick = { onCreateFromTemplate(template) },
                style = cardStyle,
                shape = cardShape,
                descriptionMaxLines = 2,
            )
        }
        // Every other way to create a rule lives behind the bottom bar's "+": teach it here instead of
        // duplicating its actions, so the user knows where rules come from next time.
        CreateButtonHint()
    }
}

@Composable
internal fun RecurringSuggestionsSection(
    suggestions: ImmutableList<RecurringSuggestionUi>,
    onCreateFromSuggestion: (RecurringSuggestionUi) -> Unit,
    onSkipSimilar: (RecurringSuggestionUi) -> Unit,
) {
    val tokens = NotificappTheme.tokens
    Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.headerGap)) {
        SectionHeader(
            title = stringResource(R.string.home_recurring_title),
            subtitle = stringResource(R.string.home_recurring_subtitle),
            showAccentDot = true,
        )
        Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.cardGap)) {
            suggestions.forEach { suggestion ->
                SuggestionCard(
                    suggestion = suggestion,
                    onCreate = { onCreateFromSuggestion(suggestion) },
                    onSkip = { onSkipSimilar(suggestion) },
                )
            }
        }
    }
}

@Composable
internal fun SuggestionCard(suggestion: RecurringSuggestionUi, onCreate: () -> Unit, onSkip: () -> Unit) {
    val tokens = NotificappTheme.tokens
    val haptics = LocalHapticFeedback.current
    NotificappCard {
        Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
            AppIcon(packageName = suggestion.packageName, appName = suggestion.appName, size = tokens.sizes.appIcon)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xxs)) {
                Text(
                    text = suggestion.appName.uppercase(Locale.current.platformLocale),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = suggestion.sampleTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                suggestion.sampleContent?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = pluralStringResource(R.plurals.home_suggestion_seen_times, suggestion.occurrences, suggestion.occurrences),
                    style = tokens.textStyles.numeric,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = tokens.spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onSkip()
            }) { Text(stringResource(R.string.home_skip_similar)) }
            FilledTonalButton(onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onCreate()
            }) { Text(stringResource(R.string.home_create_rule_from_this)) }
        }
    }
}

@Composable
internal fun RecentActivitySection(
    recentActivity: ImmutableList<RecentActivityUi>,
    onRowClick: (String) -> Unit,
    onSeeAll: () -> Unit,
) {
    val tokens = NotificappTheme.tokens
    Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.headerGap)) {
        SectionHeader(
            title = stringResource(R.string.home_recent_activity_title),
            actionLabel = stringResource(R.string.home_see_all),
            onActionClick = onSeeAll,
        )
        if (recentActivity.isEmpty()) {
            NotificappCard { RecentActivityEmptyState() }
        } else {
            GroupedListCard(items = recentActivity) { activity ->
                RecentActivityRow(
                    activity = activity,
                    // Retention removed the notification: nothing to open, the row is informational.
                    onClick = activity.notificationId?.let { id -> { onRowClick(id) } },
                )
            }
        }
    }
}

@Composable
private fun RecentActivityEmptyState() {
    val tokens = NotificappTheme.tokens
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
    ) {
        Icon(
            imageVector = Icons.Outlined.History,
            contentDescription = null,
            tint = tokens.colors.textMuted,
            modifier = Modifier.size(tokens.sizes.icon),
        )
        Column {
            Text(
                text = stringResource(R.string.home_recent_activity_empty),
                style = MaterialTheme.typography.titleSmall,
                color = tokens.colors.textPrimary,
            )
            Text(
                text = stringResource(R.string.home_recent_activity_empty_hint),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textSecondary,
            )
        }
    }
}

/** Makes a Recent Activity row tappable; a row without a target (its notification was removed) stays inert. */
@Composable
private fun Modifier.openOnClick(onClick: (() -> Unit)?): Modifier = if (onClick != null) {
    clickable(role = Role.Button, onClickLabel = stringResource(R.string.home_recent_activity_open), onClick = onClick)
} else {
    this
}

@Composable
internal fun RecentActivityRow(activity: RecentActivityUi, onClick: (() -> Unit)?) {
    val tokens = NotificappTheme.tokens
    val locale = Locale.current.platformLocale
    val relativeTime = remember(activity.executedAt, locale) { Date(activity.executedAt).timeAgo(locale = locale) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .openOnClick(onClick)
            .heightIn(min = tokens.sizes.minTouchTarget)
            .padding(horizontal = tokens.spacing.cardPadding, vertical = tokens.spacing.md),
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(packageName = activity.packageName, appName = activity.appName, size = tokens.sizes.appIcon)
        Column(modifier = Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = activity.ruleName,
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(text = relativeTime, style = MaterialTheme.typography.bodySmall, color = tokens.colors.textMuted, maxLines = 1)
            }
            val detail = listOfNotNull(activity.subtitle, activity.appName).joinToString(" · ")
            if (detail.isNotBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onClick != null) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = tokens.colors.textMuted,
            )
        }
    }
}
