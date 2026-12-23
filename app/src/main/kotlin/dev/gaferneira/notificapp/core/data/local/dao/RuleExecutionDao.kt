package dev.gaferneira.notificapp.core.data.local.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Upsert
import dev.gaferneira.notificapp.core.data.local.entity.ExtractedFieldValueEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleExecutionEntity
import dev.gaferneira.notificapp.domain.model.RuleActivity
import dev.gaferneira.notificapp.domain.model.TrendPoint
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for rule executions.
 *
 * Provides CRUD operations and queries for tracking when rules match notifications.
 */
@Dao
internal interface RuleExecutionDao {

    /**
     * Observe all rule executions as a Flow, ordered by most recent first.
     */
    @Query("SELECT * FROM rule_executions ORDER BY created_at DESC")
    fun observeAll(): Flow<List<RuleExecutionEntity>>

    /**
     * Get all rule executions.
     */
    @Query("SELECT * FROM rule_executions ORDER BY created_at DESC")
    suspend fun getAll(): List<RuleExecutionEntity>

    /**
     * Get executions for a specific notification.
     */
    @Query("SELECT * FROM rule_executions WHERE notification_id = :notificationId ORDER BY created_at DESC")
    suspend fun getExecutionsForNotification(notificationId: String): List<RuleExecutionEntity>

    /**
     * Get executions for a specific notification as a Flow, each with its extracted field values.
     *
     * `@Relation` makes Room run one extra `extracted_field_values ... WHERE rule_execution_id IN (...)`
     * query for the whole page of executions (inside one transaction), so there is no per-execution
     * fan-out. The flow re-emits when either table changes.
     */
    @Transaction
    @Query("SELECT * FROM rule_executions WHERE notification_id = :notificationId ORDER BY created_at DESC")
    fun observeExecutionsForNotification(notificationId: String): Flow<List<RuleExecutionWithValues>>

    /**
     * Get executions for a specific rule.
     */
    @Query("SELECT * FROM rule_executions WHERE rule_id = :ruleId ORDER BY created_at DESC")
    suspend fun getExecutionsForRule(ruleId: String): List<RuleExecutionEntity>

    /**
     * Get executions for a specific rule as a Flow.
     */
    @Query("SELECT * FROM rule_executions WHERE rule_id = :ruleId ORDER BY created_at DESC")
    fun observeExecutionsForRule(ruleId: String): Flow<List<RuleExecutionEntity>>

    /**
     * Get executions for notifications from a specific source app, created at or after [since]
     * (epoch millis). Used by the throttle tracker's DB lookback fallback - bounded to at most
     * one window's worth of rows via the `created_at` index, then filtered by action id in
     * Kotlin since a single action id is unique to one rule.
     */
    @Query(
        """
        SELECT * FROM rule_executions re
        WHERE re.package_name = :packageName AND re.created_at >= :since
        ORDER BY re.created_at DESC
        """,
    )
    suspend fun getRecentExecutionsForPackageSince(packageName: String, since: Long): List<RuleExecutionEntity>

    /**
     * Which of [sbnKeys] hold a notification matched by [ruleId] in a live run, judged by the latest
     * notification stored under each key. One query for all the keys; the `(package_name, timestamp)` index
     * narrows both sides, as `sbn_key` has none.
     */
    @Query(
        """
        SELECT n.sbn_key FROM notifications n
        WHERE n.package_name = :packageName AND n.sbn_key IN (:sbnKeys)
          AND EXISTS (
              SELECT 1 FROM rule_executions re
              WHERE re.notification_id = n.id AND re.rule_id = :ruleId AND re.was_dry_run = 0
          )
          AND NOT EXISTS (
              SELECT 1 FROM notifications newer
              WHERE newer.package_name = n.package_name AND newer.sbn_key = n.sbn_key AND newer.timestamp > n.timestamp
          )
        """,
    )
    suspend fun getSbnKeysMatchedByRule(ruleId: String, packageName: String, sbnKeys: List<String>): List<String>

    /**
     * Insert a rule execution, or update it in place when the id already exists.
     *
     * Must be an in-place upsert, never `OnConflictStrategy.REPLACE`: REPLACE deletes the parent row
     * first, which would cascade-delete the execution's `extracted_field_values`.
     */
    @Upsert
    suspend fun upsert(execution: RuleExecutionEntity)

    /**
     * Insert or update multiple rule executions in place (see [upsert]).
     */
    @Upsert
    suspend fun upsertAll(executions: List<RuleExecutionEntity>)

    /**
     * Delete executions for a specific rule.
     */
    @Query("DELETE FROM rule_executions WHERE rule_id = :ruleId")
    suspend fun deleteExecutionsForRule(ruleId: String)

    /**
     * Delete a specific execution by ID.
     */
    @Query("DELETE FROM rule_executions WHERE id = :id")
    suspend fun delete(id: String)

    /**
     * Delete all executions older than a given timestamp.
     */
    @Query("DELETE FROM rule_executions WHERE created_at < :timestamp")
    suspend fun deleteExecutionsOlderThan(timestamp: Long)

    /**
     * Get count of total executions.
     */
    @Query("SELECT COUNT(*) FROM rule_executions")
    suspend fun getCount(): Int

    /**
     * Get count of executions for a specific rule.
     */
    @Query("SELECT COUNT(*) FROM rule_executions WHERE rule_id = :ruleId")
    suspend fun getCountForRule(ruleId: String): Int

    /**
     * Get count of executions for a specific notification.
     */
    @Query("SELECT COUNT(*) FROM rule_executions WHERE notification_id = :notificationId")
    suspend fun getCountForNotification(notificationId: String): Int

    /**
     * Count executions recorded at or after [since] (epoch millis), excluding dry-run rules -
     * Home's "This Week" stats row only counts rules that actually acted.
     */
    @Query("SELECT COUNT(*) FROM rule_executions WHERE created_at >= :since AND was_dry_run = 0")
    fun observeExecutionCountSince(since: Long): Flow<Int>

    /**
     * The most recent non-dry-run executions, joined with their source notification and rule name,
     * for Home's "Recent Activity" feed. Executions survive both rule deletion (`LEFT JOIN rules`: `ruleId`
     * is null, the name falls back to the execution-time snapshot) and retention removing the notification
     * (`LEFT JOIN notifications`: id/title/content are null, the app comes from the execution's snapshot).
     */
    @Query(
        """
        SELECT re.id AS executionId, re.rule_id AS ruleId, COALESCE(r.name, re.rule_name) AS ruleName,
               re.notification_id AS notificationId, n.title AS notificationTitle, n.content AS notificationContent,
               re.package_name AS packageName, re.app_name AS appName, re.created_at AS executedAt
        FROM rule_executions re
        LEFT JOIN notifications n ON re.notification_id = n.id
        LEFT JOIN rules r ON re.rule_id = r.id
        WHERE re.was_dry_run = 0
        ORDER BY re.created_at DESC
        LIMIT :limit
        """,
    )
    fun observeRecentActivity(limit: Int): Flow<List<RecentActivityRow>>

    /**
     * Aggregate match statistics for one rule in a single pass over its rows (served by the
     * `rule_id` index). Always returns exactly one row: with no executions the counts are 0 and
     * `lastTriggeredAt` is null. [since7Days] / [since30Days] are inclusive epoch-millis cutoffs.
     */
    @Query(
        """
        SELECT COUNT(*) AS total,
               COALESCE(SUM(CASE WHEN created_at >= :since7Days THEN 1 ELSE 0 END), 0) AS last7Days,
               COALESCE(SUM(CASE WHEN created_at >= :since30Days THEN 1 ELSE 0 END), 0) AS last30Days,
               COALESCE(SUM(CASE WHEN was_dry_run = 0 THEN 1 ELSE 0 END), 0) AS live,
               COALESCE(SUM(CASE WHEN was_dry_run = 1 THEN 1 ELSE 0 END), 0) AS testMode,
               MAX(created_at) AS lastTriggeredAt
        FROM rule_executions
        WHERE rule_id = :ruleId
        """,
    )
    fun observeRuleStats(ruleId: String, since7Days: Long, since30Days: Long): Flow<RuleStatsRow>

    /**
     * Per-rule activity for every rule that has executions, in a single GROUP BY pass (no per-rule
     * queries). Counts ALL executions (live and dry-run) at or after [since]; `lastMatchedAt` is the
     * latest execution overall. Executions whose rule was deleted (`rule_id` NULL) are skipped.
     */
    @Query(
        """
        SELECT rule_id AS ruleId,
               COALESCE(SUM(CASE WHEN created_at >= :since THEN 1 ELSE 0 END), 0) AS matchesSince,
               MAX(created_at) AS lastMatchedAt
        FROM rule_executions
        WHERE rule_id IS NOT NULL
        GROUP BY rule_id
        """,
    )
    fun observeRuleActivity(since: Long): Flow<List<RuleActivityRow>>

    /**
     * Rule matches per local calendar day in [since, until) (epoch millis), non-dry-run only. Days
     * without matches are omitted; the repository zero-fills them. Same `localtime` bucketing as
     * `DataBrowserDao.getTrend`. Assumes SQLite's `localtime` equals `ZoneId.systemDefault()`, which
     * `InsightsRepositoryImpl` uses to zero-fill the missing days.
     */
    @Query(
        """
        SELECT strftime('%Y-%m-%d', created_at / 1000, 'unixepoch', 'localtime') AS date, COUNT(*) AS count
        FROM rule_executions
        WHERE was_dry_run = 0 AND created_at >= :since AND created_at < :until
        GROUP BY date
        ORDER BY date ASC
        """,
    )
    fun observeDailyCountsBetween(since: Long, until: Long): Flow<List<TrendPoint>>

    /** Raw `action_results` JSON of every non-dry-run execution in [since, until) that recorded any. */
    @Query(
        """
        SELECT action_results FROM rule_executions
        WHERE was_dry_run = 0 AND created_at >= :since AND created_at < :until AND action_results != '[]'
        """,
    )
    fun observeActionResultsBetween(since: Long, until: Long): Flow<List<String>>

    /**
     * Raw `action_results` JSON per local calendar day in [since, until), same filter and `localtime`
     * bucketing as [observeDailyCountsBetween]; the repository counts the failed ones per day.
     */
    @Query(
        """
        SELECT strftime('%Y-%m-%d', created_at / 1000, 'unixepoch', 'localtime') AS date, action_results AS actionResults
        FROM rule_executions
        WHERE was_dry_run = 0 AND created_at >= :since AND created_at < :until AND action_results != '[]'
        """,
    )
    fun observeDailyActionResultsBetween(since: Long, until: Long): Flow<List<DailyOutcomesRow>>

    /**
     * Raw `action_results` JSON with the owning rule, same filter as [observeActionResultsBetween]. Each
     * entry carries its own action type snapshot, so the repository can group per (action type, rule)
     * without consulting the current rule. Deleted rules (`LEFT JOIN`) have a null `ruleId` and their
     * snapshot name.
     */
    @Query(
        """
        SELECT re.rule_id AS ruleId, COALESCE(r.name, re.rule_name) AS ruleName, re.action_results AS actionResults
        FROM rule_executions re
        LEFT JOIN rules r ON re.rule_id = r.id
        WHERE re.was_dry_run = 0 AND re.created_at >= :since AND re.created_at < :until AND re.action_results != '[]'
        """,
    )
    fun observeRuleActionResultsBetween(since: Long, until: Long): Flow<List<RuleOutcomesRow>>

    /**
     * Most active rules by non-dry-run runs in [since, until), busiest first, capped at [limit].
     * Includes deleted rules (`LEFT JOIN`): they have a null `ruleId` and their snapshot name.
     */
    @Query(
        """
        SELECT re.rule_id AS ruleId, COALESCE(r.name, re.rule_name) AS ruleName, COUNT(*) AS runCount
        FROM rule_executions re
        LEFT JOIN rules r ON re.rule_id = r.id
        WHERE re.was_dry_run = 0 AND re.created_at >= :since AND re.created_at < :until
        GROUP BY re.rule_id, COALESCE(r.name, re.rule_name)
        ORDER BY runCount DESC, ruleName ASC, re.rule_id ASC
        LIMIT :limit
        """,
    )
    fun observeTopRulesBetween(since: Long, until: Long, limit: Int): Flow<List<RuleActivity>>

    /**
     * Non-dry-run runs since [since] of every enabled rule that ran, one row per rule (no cap, no
     * deleted rules): the input of the "rule too broad" warning.
     */
    @Query(
        """
        SELECT r.id AS ruleId, r.name AS ruleName, COUNT(*) AS runCount
        FROM rule_executions re
        JOIN rules r ON re.rule_id = r.id
        WHERE r.is_active = 1 AND re.was_dry_run = 0 AND re.created_at >= :since
        GROUP BY r.id, r.name
        """,
    )
    fun observeEnabledRuleRunCountsSince(since: Long): Flow<List<RuleActivity>>

    /**
     * The activity log: executions newest first, filtered in SQL so paging stays correct. Every column is
     * the execution's own snapshot, so no join is needed; `rule_id` and `notification_id` are NULL once
     * the rule or notification is gone.
     *
     * [outcomeMarker] (see `RuleExecutionMapper.outcomeMarker`) keeps runs where any action recorded that
     * outcome. `instr` is exact and case-sensitive, and the marker's unescaped quotes can't occur inside a
     * JSON string value, so an action id or reason can't cause a match.
     */
    @Query(
        """
        SELECT id AS executionId, rule_id AS ruleId, rule_name AS ruleName, notification_id AS notificationId,
               package_name AS packageName, app_name AS appName, created_at AS createdAt,
               was_dry_run AS wasDryRun, action_results AS actionResults
        FROM rule_executions
        WHERE (:ruleId IS NULL OR rule_id = :ruleId)
          AND (:hasPackageFilter = 0 OR package_name IN (:packageNames))
          AND (:includeDryRun = 1 OR was_dry_run = 0)
          AND (:outcomeMarker IS NULL OR instr(action_results, :outcomeMarker) > 0)
        ORDER BY created_at DESC, id DESC
        """,
    )
    fun getActivityLogPaged(
        ruleId: String?,
        packageNames: List<String>,
        hasPackageFilter: Boolean,
        includeDryRun: Boolean,
        outcomeMarker: String?,
    ): PagingSource<Int, ActivityLogRow>

    /** Each source app that has executions, for the activity log's app filter. */
    @Query(
        """
        SELECT package_name AS packageName, MAX(app_name) AS appName
        FROM rule_executions
        WHERE package_name != ''
        GROUP BY package_name
        ORDER BY appName COLLATE NOCASE, packageName
        """,
    )
    fun observeExecutionApps(): Flow<List<ExecutionAppRow>>

    /** Whether any execution is recorded, dry runs included. */
    @Query("SELECT EXISTS(SELECT 1 FROM rule_executions)")
    fun observeHasExecutions(): Flow<Boolean>
}

/** An execution together with its extracted field values (see [RuleExecutionDao.observeExecutionsForNotification]). */
internal data class RuleExecutionWithValues(
    @Embedded val execution: RuleExecutionEntity,
    @Relation(parentColumn = "id", entityColumn = "rule_execution_id")
    val values: List<ExtractedFieldValueEntity>,
)

/** Projection for [RuleExecutionDao.observeRuleStats]. */
internal data class RuleStatsRow(
    val total: Int,
    val last7Days: Int,
    val last30Days: Int,
    val live: Int,
    val testMode: Int,
    val lastTriggeredAt: Long?,
)

/** Projection for [RuleExecutionDao.observeRuleActivity]. */
internal data class RuleActivityRow(
    val ruleId: String,
    val matchesSince: Int,
    val lastMatchedAt: Long?,
)

/** Projection for [RuleExecutionDao.observeRecentActivity]. */
internal data class RecentActivityRow(
    val executionId: String,
    val ruleId: String?,
    val ruleName: String,
    val notificationId: String?,
    val notificationTitle: String?,
    val notificationContent: String?,
    val packageName: String,
    val appName: String,
    val executedAt: Long,
)

/** Projection for [RuleExecutionDao.observeDailyActionResultsBetween]. */
internal data class DailyOutcomesRow(val date: String, val actionResults: String)

/** Projection for [RuleExecutionDao.observeRuleActionResultsBetween]. */
internal data class RuleOutcomesRow(val ruleId: String?, val ruleName: String, val actionResults: String)

/** Projection for [RuleExecutionDao.getActivityLogPaged]. */
internal data class ActivityLogRow(
    val executionId: String,
    val ruleId: String?,
    val ruleName: String,
    val notificationId: String?,
    val packageName: String,
    val appName: String,
    val createdAt: Long,
    val wasDryRun: Boolean,
    val actionResults: String,
)

/** Projection for [RuleExecutionDao.observeExecutionApps]. */
internal data class ExecutionAppRow(val packageName: String, val appName: String)
