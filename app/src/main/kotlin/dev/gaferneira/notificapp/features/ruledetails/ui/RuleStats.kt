package dev.gaferneira.notificapp.features.ruledetails.ui

import android.content.res.Configuration
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.StatTile
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.domain.model.RuleStats
import java.text.DateFormat
import java.util.Date

/**
 * Activity block (no header or card around it): 7-day / 30-day / total tiles and a "Last matched" line, or a compact
 * "No matches yet" line when the rule never matched.
 */
@Composable
internal fun RuleActivitySection(
    stats: RuleStats,
    modifier: Modifier = Modifier,
    onViewActivityLog: () -> Unit = {},
) {
    val tokens = NotificappTheme.tokens
    Column(
        modifier = modifier.testTag(RuleDetailsTestTags.STATS),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
    ) {
        if (stats.totalMatches == 0) {
            Text(
                text = stringResource(R.string.rule_details_stats_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textSecondary,
            )
        } else {
            ActivityContent(stats = stats)
        }
        TextButton(onClick = onViewActivityLog, modifier = Modifier.testTag(RuleDetailsTestTags.ACTIVITY_LOG)) {
            Text(stringResource(R.string.rule_details_activity_log))
        }
    }
}

@Composable
private fun ActivityContent(stats: RuleStats) {
    val tokens = NotificappTheme.tokens
    Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
        StatTile(
            label = stringResource(R.string.rule_details_stats_last_7_days),
            value = stats.matchesLast7Days.toString(),
            modifier = Modifier.weight(1f),
        )
        StatTile(
            label = stringResource(R.string.rule_details_stats_last_30_days),
            value = stats.matchesLast30Days.toString(),
            modifier = Modifier.weight(1f),
        )
        StatTile(
            label = stringResource(R.string.rule_details_stats_total),
            value = stats.totalMatches.toString(),
            modifier = Modifier.weight(1f),
        )
    }
    stats.lastTriggeredAt?.let { lastTriggeredAt ->
        Text(
            text = stringResource(R.string.rule_details_stats_last_matched, formatLastTriggered(lastTriggeredAt)),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.colors.textSecondary,
        )
    }
}

/** "Today 14:32" for same-day triggers, otherwise a medium date + short time, in the app locale. */
@Composable
private fun formatLastTriggered(epochMillis: Long): String {
    // Follow the app's locale (in-app language picker), not just the JVM default.
    val locale = LocalConfiguration.current.locales[0]
    val dateTime = remember(locale) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale) }
    val time = remember(locale) { DateFormat.getTimeInstance(DateFormat.SHORT, locale) }
    val date = Date(epochMillis)
    return if (DateUtils.isToday(epochMillis)) {
        stringResource(R.string.rule_details_stats_today, time.format(date))
    } else {
        dateTime.format(date)
    }
}

// region Previews

private val previewStats = RuleStats(
    totalMatches = 15,
    matchesLast7Days = 4,
    matchesLast30Days = 9,
    liveMatches = 3,
    testModeMatches = 12,
    lastTriggeredAt = System.currentTimeMillis(),
)

@Composable
private fun ActivityPreviewContent(stats: RuleStats) {
    NotificappTheme {
        RuleActivitySection(stats = stats, modifier = Modifier.padding(NotificappTheme.tokens.spacing.gutter))
    }
}

@Preview(showBackground = true)
@Composable
private fun RuleActivityPreview() = ActivityPreviewContent(previewStats)

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RuleActivityPreviewDark() = ActivityPreviewContent(previewStats)

@Preview(showBackground = true)
@Composable
private fun RuleActivityEmptyPreview() = ActivityPreviewContent(RuleStats())

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RuleActivityEmptyPreviewDark() = ActivityPreviewContent(RuleStats())

// endregion
