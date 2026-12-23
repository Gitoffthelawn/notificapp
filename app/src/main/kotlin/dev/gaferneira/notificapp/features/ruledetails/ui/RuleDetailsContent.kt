package dev.gaferneira.notificapp.features.ruledetails.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mapping.ui
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleStats
import dev.gaferneira.notificapp.features.ruledetails.domain.RuleHealthIssue
import java.text.DateFormat
import java.util.Date

/**
 * Read-only body of the rule details screen: hero, activity, plain-language summary with app
 * scope, the "How it works" rows (conditions and actions open bottom sheets) and a metadata footer.
 */
@Composable
internal fun RuleDetailsContent(
    rule: Rule,
    stats: RuleStats?,
    onToggleActive: () -> Unit,
    onGoLive: () -> Unit,
    healthIssues: List<RuleHealthIssue>,
    onHealthIssueClick: (RuleHealthIssue) -> Unit,
    onViewActivityLog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(tokens.spacing.gutter),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.cardGap),
    ) {
        item {
            RuleHero(
                rule = rule,
                testModeMatches = stats?.testModeMatches ?: 0,
                onToggleActive = onToggleActive,
                onGoLive = onGoLive,
                healthIssues = healthIssues,
                onHealthIssueClick = onHealthIssueClick,
            )
        }
        if (stats != null) {
            item { RuleActivitySection(stats = stats, onViewActivityLog = onViewActivityLog) }
        }
        item { HowItWorksSection(rule = rule) }
        item { RuleMetadataFooter(rule = rule) }
    }
}

/** Muted "Created … · Updated …" line at the end of the page. */
@Composable
private fun RuleMetadataFooter(rule: Rule, modifier: Modifier = Modifier) {
    // Follow the app's locale (in-app language picker), not just the JVM default.
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale) }
    Text(
        text = stringResource(
            R.string.rule_details_metadata,
            formatter.format(Date(rule.createdAt)),
            formatter.format(Date(rule.updatedAt)),
        ),
        style = MaterialTheme.typography.labelSmall,
        color = NotificappTheme.tokens.colors.textMuted,
        modifier = modifier.fillMaxWidth().testTag(RuleDetailsTestTags.METADATA),
    )
}
