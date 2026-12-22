package dev.gaferneira.notificapp.features.ruledetails.domain

import dev.gaferneira.notificapp.core.extraction.UserRegex
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.opensScreen
import dev.gaferneira.notificapp.domain.model.saveDataFields
import java.util.concurrent.TimeUnit

/** Where tapping a [RuleHealthIssue] leads. */
enum class RuleHealthAction { OPEN_APP_SELECTION, OPEN_SETTINGS, EDIT_RULE, TEST_AGAINST_NOTIFICATION }

/** One static finding about a rule that explains why it may never run. Ordered by how blocking it is. */
sealed interface RuleHealthIssue {
    val action: RuleHealthAction

    /** Monitoring is paused globally: no notification is captured, so no rule runs. */
    data object MonitoringPaused : RuleHealthIssue {
        override val action = RuleHealthAction.OPEN_SETTINGS
    }

    /** The rule's "Only these apps" scope lists apps that are not monitored ([appNames] in scope order). */
    data class UnmonitoredApps(val appNames: List<String>) : RuleHealthIssue {
        override val action = RuleHealthAction.OPEN_APP_SELECTION
    }

    /** A regex in a condition or Save data field does not compile or uses unsupported RE2 syntax. */
    data object InvalidPattern : RuleHealthIssue {
        override val action = RuleHealthAction.EDIT_RULE
    }

    /** A Save data field has a empty start or end anchor, so it can never extract. */
    data object EmptyAnchors : RuleHealthIssue {
        override val action = RuleHealthAction.EDIT_RULE
    }

    /** The enabled action can neither open an activity directly nor post its alert. */
    data object CannotOpenNotifications : RuleHealthIssue {
        override val action = RuleHealthAction.EDIT_RULE
    }

    /** The app an enabled Open an app action would open is not installed. */
    data class OpenAppMissing(val appName: String) : RuleHealthIssue {
        override val action = RuleHealthAction.EDIT_RULE
    }

    /** Active for a while, no matches in 30 days although notifications from its apps were captured. */
    data object Idle : RuleHealthIssue {
        override val action = RuleHealthAction.TEST_AGAINST_NOTIFICATION
    }
}

/** What the checker needs to know besides the rule. A null [monitoredPackages] / [matchesLast30Days] means "not loaded": that check is skipped. */
data class RuleHealthInput(
    val rule: Rule,
    /** Packages of the apps currently monitored (enabled). */
    val monitoredPackages: Set<String>? = null,
    val monitoringPaused: Boolean = false,
    val matchesLast30Days: Int? = null,
    /** Whether a notification from the rule's scope apps was stored in the last 30 days. */
    val hasRecentScopeNotifications: Boolean = false,
    val now: Long,
    /** Null until the phone's availability has been read. */
    val openNotificationAvailability: OpenNotificationAvailability? = null,
    /** Names of the apps that enabled Open an app actions point to and that can't be launched. */
    val missingOpenApps: List<String> = emptyList(),
)

/** Pure, I/O-free rule health checks shown as attention rows on Rule details. */
object RuleHealthChecker {

    const val IDLE_MIN_AGE_DAYS = 14L
    const val IDLE_WINDOW_DAYS = 30L

    fun check(input: RuleHealthInput): List<RuleHealthIssue> = listOfNotNull(
        RuleHealthIssue.MonitoringPaused.takeIf { input.monitoringPaused },
        unmonitoredApps(input),
        RuleHealthIssue.InvalidPattern.takeIf { hasInvalidPattern(input.rule) },
        RuleHealthIssue.EmptyAnchors.takeIf { hasEmptyAnchors(input.rule) },
        RuleHealthIssue.CannotOpenNotifications.takeIf { cannotOpenNotifications(input) },
        input.missingOpenApps.firstOrNull()?.takeIf { input.rule.isActive }?.let(RuleHealthIssue::OpenAppMissing),
        RuleHealthIssue.Idle.takeIf { isIdle(input) },
    )

    /** The cheap preconditions of the idle check, so callers only query stored notifications when it could apply. */
    fun isIdleCandidate(rule: Rule, matchesLast30Days: Int?, now: Long): Boolean = rule.isActive &&
        !rule.isDryRun &&
        matchesLast30Days == 0 &&
        now - rule.createdAt > TimeUnit.DAYS.toMillis(IDLE_MIN_AGE_DAYS)

    private fun cannotOpenNotifications(input: RuleHealthInput): Boolean = input.openNotificationAvailability == OpenNotificationAvailability.BLOCKED &&
        input.rule.isActive &&
        input.rule.actions.any { it.isEnabled && it.type.opensScreen }

    private fun isIdle(input: RuleHealthInput) = input.hasRecentScopeNotifications &&
        isIdleCandidate(input.rule, input.matchesLast30Days, input.now)

    private fun unmonitoredApps(input: RuleHealthInput): RuleHealthIssue? {
        val rule = input.rule
        val monitored = input.monitoredPackages
        val targets = rule.targetApps.orEmpty().takeIf { rule.isIncludeMode }.orEmpty()
        val missing = if (monitored == null) emptyList() else targets.filter { it.packageName !in monitored }
        return missing.takeIf { it.isNotEmpty() }?.let { RuleHealthIssue.UnmonitoredApps(it.map { app -> app.name }) }
    }

    private fun hasInvalidPattern(rule: Rule): Boolean = rule.conditions.any { it.hasInvalidRegex() } ||
        rule.saveDataFields().any { (it.method as? RuleField.ExtractionMethod.RegexPattern)?.pattern?.let { p -> !UserRegex.isValid(p) } == true }

    private fun RuleCondition.hasInvalidRegex(): Boolean = when (this) {
        is RuleCondition.ContentMatchCondition -> operator == MatchingOperator.REGEX_MATCH && values.any { !UserRegex.isValid(it) }
        is RuleCondition.Group -> children.any { it.hasInvalidRegex() }
        else -> false
    }

    /** Same condition the extractor reports as StartAnchorEmpty / EndAnchorEmpty (a lone space is a valid anchor). */
    private fun hasEmptyAnchors(rule: Rule): Boolean = rule.saveDataFields().any {
        val method = it.method
        method is RuleField.ExtractionMethod.TextBetweenAnchors && (method.startAnchor.isEmpty() || method.endAnchor.isEmpty())
    }
}
