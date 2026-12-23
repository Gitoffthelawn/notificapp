package dev.gaferneira.notificapp.features.ruletemplates.domain

import dev.gaferneira.notificapp.core.extraction.RuleEngine
import dev.gaferneira.notificapp.core.rulesharing.RuleTemplateInfo
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.features.ruletemplates.contract.RuleTemplateItem
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

/**
 * A bundled template ready to be ranked: its catalog [info], the decoded [rule] (null when the
 * asset could not be read or decoded, which only costs it its evidence) and the [localizedName]
 * shown to the user (null when unknown).
 */
data class TemplateCandidate(
    val info: RuleTemplateInfo,
    val rule: Rule?,
    val localizedName: String? = null,
)

/**
 * Pure relevance ranking for the templates screen: no I/O, no Android. Dry-runs each template
 * against recent notifications (same approach as the rule editor's "test against history": each
 * notification is evaluated at the moment it was captured, so day/time conditions are honest).
 *
 * Ordering: not-yet-added templates with evidence (matchCount > 0, highest first), then the rest
 * of the not-yet-added in curated order, then already-added templates in curated order. Ties keep
 * curated order, so with no history the result is exactly the curated order.
 *
 * A template that never looks at the notification (no conditions, or only day/time ones) matches
 * everything, so it never gets evidence (`matchCount = null`).
 */
class TemplateRanker @Inject constructor(private val ruleEngine: RuleEngine) {

    /**
     * @param candidates templates in curated order
     * @param notifications recent captured notifications (older than [NOTIFICATION_WINDOW_MS] before [nowMillis] are ignored)
     * @param userRules rules the user already has, used for [RuleTemplateItem.isAdded]
     */
    fun rank(
        candidates: List<TemplateCandidate>,
        notifications: List<Notification>,
        userRules: List<Rule>,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<RuleTemplateItem> {
        val windowStart = nowMillis - NOTIFICATION_WINDOW_MS
        val recent = notifications.filter { it.timestamp >= windowStart }
        val addedNames = userRules.map { normalize(it.name) }.toSet()

        return candidates
            .map { candidate ->
                RuleTemplateItem(
                    info = candidate.info,
                    matchCount = matchCount(candidate.rule, recent, zone),
                    isAdded = isAdded(candidate, addedNames),
                )
            }
            .withIndex()
            .sortedWith(
                compareBy<IndexedValue<RuleTemplateItem>> { it.value.isAdded }
                    .thenByDescending { it.value.matchCount ?: 0 }
                    .thenBy { it.index },
            )
            .map { it.value }
    }

    private fun matchCount(rule: Rule?, notifications: List<Notification>, zone: ZoneId): Int? {
        if (rule == null || rule.conditions.none { it.looksAtNotification() }) return null
        return notifications.count { notification ->
            val capturedAt = Instant.ofEpochMilli(notification.timestamp).atZone(zone).toLocalDateTime()
            ruleEngine.evaluate(notification, listOf(rule), capturedAt, zone).isNotEmpty()
        }
    }

    /** False for schedule-only conditions, which match any notification captured at the right moment. */
    private fun RuleCondition.looksAtNotification(): Boolean = when (this) {
        is RuleCondition.DayOfWeekCondition, is RuleCondition.TimeRangeCondition -> false
        is RuleCondition.Group -> children.any { it.looksAtNotification() }
        is RuleCondition.ContentMatchCondition,
        is RuleCondition.DetectedValueCondition,
        is RuleCondition.ExtractedValueCondition,
        is RuleCondition.NotificationKindCondition,
        -> true
    }

    /**
     * Heuristic: templates import with fresh ids and nothing on a rule records its origin, so a
     * template counts as added when a user rule has the same name (trimmed, case-insensitive) as
     * the template's English name or its localized name. Renaming the rule hides the "Added" mark.
     */
    private fun isAdded(candidate: TemplateCandidate, addedNames: Set<String>): Boolean = normalize(candidate.info.name) in addedNames ||
        candidate.localizedName?.let { normalize(it) in addedNames } == true

    private fun normalize(name: String) = name.trim().lowercase()

    companion object {
        /** Only notifications from the last 30 days count as evidence. */
        const val NOTIFICATION_WINDOW_MS = 30L * 24 * 60 * 60 * 1000
    }
}
