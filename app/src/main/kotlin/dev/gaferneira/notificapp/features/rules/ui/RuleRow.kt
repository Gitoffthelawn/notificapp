package dev.gaferneira.notificapp.features.rules.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BedtimeOff
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextOverflow
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.IconBadge
import dev.gaferneira.notificapp.core.designsystem.component.StatusPill
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.app.AppIcon
import dev.gaferneira.notificapp.core.ui.utils.getCategoryIcon
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleMatchActivity
import dev.gaferneira.notificapp.util.timeAgo
import java.util.Date

/** A disabled rule keeps its layout but reads as switched off. */
private const val DISABLED_ICON_ALPHA = 0.5f

/**
 * A rule's row inside a grouped card: icon | name (+ dry-run pill) / scope and category / recent
 * activity | enable switch (or a checkbox in multi-select mode). Every text line is single-line with
 * ellipsis so long names or app names never push the switch off-screen, even at large font scales.
 * The card owns the shape and dividers, so the row only paints its own selection tint.
 *
 * @param activity The rule's recent matches, or null when it has never matched.
 * @param isQuiet Whether the enabled rule has not run for a while; a dry-run rule keeps its own pill instead.
 * @param selected null in normal mode; otherwise the row is in multi-select mode and shows a checkbox.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RuleRow(
    rule: Rule,
    activity: RuleMatchActivity?,
    onClick: () -> Unit,
    onToggleActive: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean? = null,
    isQuiet: Boolean = false,
) {
    val tokens = NotificappTheme.tokens
    // Only a single-app include-mode rule actually targets this one app; in exclude mode a
    // single listed app is the app the rule does NOT apply to, so it must not drive the icon.
    val primaryApp = rule.targetApps?.takeIf { rule.isIncludeMode && it.size == 1 }?.firstOrNull()
    val toggleDescription = stringResource(R.string.rules_card_toggle_cd, rule.name)
    val scopeLabel = ruleScopeLabel(rule, primaryApp)
    val secondaryLabel = rule.category?.takeIf { it.isNotBlank() }
        ?.let { stringResource(R.string.rules_card_scope_category, scopeLabel, it) }
        ?: scopeLabel
    val rowTint = if (selected == true) tokens.iconBadgeContainerSubtle else Color.Transparent

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(rowTint)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .heightIn(min = tokens.sizes.minTouchTarget)
            .padding(horizontal = tokens.spacing.cardPadding, vertical = tokens.spacing.md),
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RuleRowInfo(
            rule = rule,
            primaryApp = primaryApp,
            secondaryLabel = secondaryLabel,
            activity = activity,
            isQuiet = isQuiet,
            modifier = Modifier.weight(1f),
        )
        RuleRowTrailing(rule = rule, selected = selected, onToggleActive = onToggleActive, toggleDescription = toggleDescription)
    }
}

/** Enable switch in normal mode, selection checkbox in multi-select mode ([selected] != null). */
@Composable
private fun RuleRowTrailing(
    rule: Rule,
    selected: Boolean?,
    onToggleActive: (Boolean) -> Unit,
    toggleDescription: String,
) {
    if (selected != null) {
        Checkbox(checked = selected, onCheckedChange = null)
    } else {
        Switch(
            checked = rule.isActive,
            onCheckedChange = onToggleActive,
            modifier = Modifier.semantics {
                contentDescription = toggleDescription
            },
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
        )
    }
}

/**
 * Short scope label: "N apps" for multi-app rules instead of a raw joined list, which would be an
 * unbounded line length.
 */
@Composable
private fun ruleScopeLabel(rule: Rule, primaryApp: AppInfo?): String {
    val apps = rule.targetApps
    return when {
        apps.isNullOrEmpty() -> stringResource(R.string.rules_scope_all_apps)
        !rule.isIncludeMode -> stringResource(R.string.rules_scope_all_except, apps.size)
        apps.size == 1 -> primaryApp?.name ?: stringResource(R.string.rules_scope_one_app)
        else -> stringResource(R.string.rules_scope_n_apps, apps.size)
    }
}

@Composable
private fun RuleRowInfo(
    rule: Rule,
    primaryApp: AppInfo?,
    secondaryLabel: String,
    activity: RuleMatchActivity?,
    isQuiet: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    val offDescription = stringResource(R.string.rules_card_state_off)
    val isOff = !rule.isActive
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {
            if (isOff) stateDescription = offDescription
        },
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RuleRowIcon(rule = rule, primaryApp = primaryApp, modifier = if (isOff) Modifier.alpha(DISABLED_ICON_ALPHA) else Modifier)

        Column(modifier = Modifier.weight(1f)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = rule.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isOff) tokens.colors.textSecondary else tokens.colors.textPrimary,
                    // The full name always shows, wrapping as needed; it is how rules are told apart.
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (rule.isDryRun) {
                    StatusPill(icon = Icons.Outlined.Science, text = stringResource(R.string.status_dry_run))
                } else if (isQuiet && rule.isActive) {
                    StatusPill(icon = Icons.Outlined.BedtimeOff, text = stringResource(R.string.rules_card_quiet))
                }
            }
            Text(
                text = secondaryLabel,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = ruleActivityText(activity),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The app's launcher icon for a single-app rule, otherwise a badge with the category icon. */
@Composable
private fun RuleRowIcon(rule: Rule, primaryApp: AppInfo?, modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    if (primaryApp != null) {
        AppIcon(packageName = primaryApp.packageName, appName = primaryApp.name, modifier = modifier, size = tokens.sizes.iconBadge)
    } else {
        IconBadge(icon = getCategoryIcon(rule.category.orEmpty()), modifier = modifier)
    }
}

/** "Matched 3× this week · 2 hours ago", "Last matched 3 weeks ago" or "No matches yet". */
@Composable
private fun ruleActivityText(activity: RuleMatchActivity?): String {
    val lastMatchedAt = activity?.lastMatchedAt ?: return stringResource(R.string.rules_activity_none)
    val locale = Locale.current.platformLocale
    val relativeTime = remember(lastMatchedAt, locale) { Date(lastMatchedAt).timeAgo(locale = locale) }
    return if (activity.matchesLast7Days > 0) {
        pluralStringResource(R.plurals.rules_activity_recent, activity.matchesLast7Days, activity.matchesLast7Days, relativeTime)
    } else {
        stringResource(R.string.rules_activity_last, relativeTime)
    }
}
