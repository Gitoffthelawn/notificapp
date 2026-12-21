package dev.gaferneira.notificapp.core.data.local.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import dev.gaferneira.notificapp.core.data.local.entity.NotificationEntity
import dev.gaferneira.notificapp.domain.model.AppActivity
import dev.gaferneira.notificapp.domain.model.TrendPoint
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for managing notifications in the database.
 */
/** Ids bound per statement by bulk deletes; well under SQLite's 999-variable limit on old devices. */
private const val DELETE_CHUNK_SIZE = 500

@Dao
internal interface NotificationDao {

    /**
     * Get all notifications as a Flow, ordered by timestamp descending (newest first).
     */
    @Query("SELECT * FROM notifications ORDER BY timestamp DESC")
    fun getAll(): Flow<List<NotificationEntity>>

    /**
     * Get the most recently captured notifications, bounded by [limit].
     * Used for rule backtesting so a preview never materializes the full table.
     */
    @Query("SELECT * FROM notifications ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecent(limit: Int): List<NotificationEntity>

    /**
     * Get the most recently captured notifications for specific apps, bounded by [limit].
     */
    @Query(
        "SELECT * FROM notifications WHERE package_name IN (:packageNames) " +
            "ORDER BY timestamp DESC LIMIT :limit",
    )
    suspend fun getRecentByPackageNames(packageNames: List<String>, limit: Int): List<NotificationEntity>

    /**
     * Get the most recently captured notifications EXCLUDING specific apps, bounded by [limit].
     * This mirrors RuleDao's exclude-mode NOT EXISTS branch for backtesting exclude rules.
     */
    @Query(
        "SELECT * FROM notifications WHERE package_name NOT IN (:packageNames) " +
            "ORDER BY timestamp DESC LIMIT :limit",
    )
    suspend fun getRecentByPackageNamesExcluding(packageNames: List<String>, limit: Int): List<NotificationEntity>

    /**
     * Get notifications for a specific app.
     */
    @Query("SELECT * FROM notifications WHERE package_name = :packageName ORDER BY timestamp DESC")
    fun getByPackageName(packageName: String): Flow<List<NotificationEntity>>

    /**
     * Get notifications for specific apps (for filtering by selected apps).
     */
    @Query("SELECT * FROM notifications WHERE package_name IN (:packageNames) ORDER BY timestamp DESC")
    fun getByPackageNames(packageNames: List<String>): Flow<List<NotificationEntity>>

    /**
     * Get paginated notifications with optional app and status filters.
     * NULL or empty packageNames means no app filter.
     * NULL isProcessed means no status filter.
     * NULL since means no date bound; otherwise only notifications at or after it (epoch millis).
     *
     * Each row also carries its rule-outcome summary, computed by correlated sub-selects on the
     * `rule_executions(notification_id)` index so a page costs one query (no N+1). A failed action is
     * detected on the stored `action_results` JSON (`"outcome":"FAILED"`, the compact form written by
     * `RuleExecutionMapper`); dry runs record no outcomes, so only live runs can match.
     */
    @Query(
        """
        SELECT n.*,
            (SELECT COUNT(*) FROM rule_executions re WHERE re.notification_id = n.id) AS execution_count,
            (SELECT COUNT(*) FROM rule_executions re WHERE re.notification_id = n.id AND re.was_dry_run = 0) AS live_execution_count,
            EXISTS(
                SELECT 1 FROM rule_executions re
                WHERE re.notification_id = n.id AND re.action_results LIKE '%"outcome":"FAILED"%'
            ) AS has_failed_action
        FROM notifications n
        WHERE (n.package_name IN (:packageNames) OR :hasPackageFilter = 0)
        AND (:isProcessed IS NULL OR n.is_processed = :isProcessed)
        AND (:since IS NULL OR n.timestamp >= :since)
        ORDER BY n.timestamp DESC
    """,
    )
    fun getFilteredPaged(
        packageNames: List<String>,
        hasPackageFilter: Boolean,
        isProcessed: Boolean?,
        since: Long?,
    ): PagingSource<Int, NotificationWithOutcomeRow>

    /**
     * Search paginated notifications with optional app and status filters, backed by the
     * `notifications_fts` FTS4 index (DATA-04) instead of a non-sargable `LIKE '%term%'` scan.
     * [ftsQuery] must already be a valid FTS4 MATCH expression (see [FtsQuerySanitizer]).
     */
    @Query(
        """
        SELECT n.*,
            (SELECT COUNT(*) FROM rule_executions re WHERE re.notification_id = n.id) AS execution_count,
            (SELECT COUNT(*) FROM rule_executions re WHERE re.notification_id = n.id AND re.was_dry_run = 0) AS live_execution_count,
            EXISTS(
                SELECT 1 FROM rule_executions re
                WHERE re.notification_id = n.id AND re.action_results LIKE '%"outcome":"FAILED"%'
            ) AS has_failed_action
        FROM notifications n
        JOIN notifications_fts fts ON n.rowid = fts.rowid
        WHERE (n.package_name IN (:packageNames) OR :hasPackageFilter = 0)
        AND (:isProcessed IS NULL OR n.is_processed = :isProcessed)
        AND (:since IS NULL OR n.timestamp >= :since)
        AND notifications_fts MATCH :ftsQuery
        ORDER BY n.timestamp DESC
    """,
    )
    fun searchFilteredPaged(
        ftsQuery: String,
        packageNames: List<String>,
        hasPackageFilter: Boolean,
        isProcessed: Boolean?,
        since: Long?,
    ): PagingSource<Int, NotificationWithOutcomeRow>

    /**
     * Get a specific notification by ID.
     */
    @Query("SELECT * FROM notifications WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): NotificationEntity?

    /**
     * Observe a single notification by ID; emits `null` when it does not exist or is deleted
     * (retention cleanup, clear data) while observed.
     */
    @Query("SELECT * FROM notifications WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<NotificationEntity?>

    /**
     * Get unprocessed notifications (for rule matching).
     */
    @Query("SELECT * FROM notifications WHERE is_processed = 0 ORDER BY timestamp ASC")
    suspend fun getUnprocessed(): List<NotificationEntity>

    /**
     * Get recent notifications (last X hours).
     */
    @Query("SELECT * FROM notifications WHERE timestamp > :since ORDER BY timestamp DESC")
    suspend fun getSince(since: Long): List<NotificationEntity>

    /**
     * Check whether a matching content hash already exists for this app within the lookback
     * window, without pulling rows into Kotlin to re-hash them (PERF-006).
     */
    @Query(
        "SELECT EXISTS(SELECT 1 FROM notifications " +
            "WHERE package_name = :packageName AND content_hash = :contentHash AND timestamp > :since)",
    )
    suspend fun existsRecentDuplicate(packageName: String, contentHash: String, since: Long): Boolean

    /**
     * Search notifications by content, backed by the `notifications_fts` FTS4 index (DATA-04).
     * [ftsQuery] must already be a valid FTS4 MATCH expression (see [FtsQuerySanitizer]).
     */
    @Query(
        """
        SELECT n.* FROM notifications n
        JOIN notifications_fts fts ON n.rowid = fts.rowid
        WHERE notifications_fts MATCH :ftsQuery
        ORDER BY n.timestamp DESC
    """,
    )
    suspend fun search(ftsQuery: String): List<NotificationEntity>

    /**
     * Insert a notification, or update it in place when the id already exists.
     *
     * Must be an in-place upsert, never `OnConflictStrategy.REPLACE`: REPLACE deletes the parent row
     * first, which fires the `ON DELETE SET NULL` of its `rule_executions` and would detach them. An in-place update also keeps the `rowid` that the `notifications_fts` external-content
     * index is keyed on, so Room's FTS sync triggers stay consistent.
     */
    @Upsert
    suspend fun upsert(notification: NotificationEntity)

    /**
     * Insert or update multiple notifications in place (see [upsert]).
     */
    @Upsert
    suspend fun upsertAll(notifications: List<NotificationEntity>)

    /**
     * Mark a notification as processed.
     */
    @Query("UPDATE notifications SET is_processed = 1 WHERE id = :id")
    suspend fun markAsProcessed(id: String)

    /**
     * Mark multiple notifications as processed.
     */
    @Query("UPDATE notifications SET is_processed = 1 WHERE id IN (:ids)")
    suspend fun markAsProcessed(ids: List<String>)

    /**
     * Scrub a notification's free-text fields and button labels for privacy (`deleteRawContentAfterExtraction`),
     * keeping the row itself - and therefore its rule executions and extracted field values - intact.
     */
    @Query("UPDATE notifications SET raw_content = '', content = NULL, title = NULL, action_buttons = '[]' WHERE id = :id")
    suspend fun redactContent(id: String)

    /**
     * Delete a notification.
     */
    @Delete
    suspend fun delete(notification: NotificationEntity)

    /**
     * Delete a notification by ID. Its rule executions stay (`notification_id` becomes `NULL`); use
     * [deleteWithCollectedData] for the user-facing "delete this notification" action.
     */
    @Query("DELETE FROM notifications WHERE id = :id")
    suspend fun deleteById(id: String)

    /**
     * Retention: delete notifications older than [before]. Only the raw notification goes; rule executions
     * and extracted values are captured data and stay (`rule_executions.notification_id` is `ON DELETE SET NULL`).
     */
    @Query("DELETE FROM notifications WHERE timestamp < :before")
    suspend fun deleteOlderThan(before: Long)

    /**
     * Delete all notifications of a specific app, leaving their rule executions in place; use
     * [deleteByPackageNameWithCollectedData] to remove the app's collected data as well.
     */
    @Query("DELETE FROM notifications WHERE package_name = :packageName")
    suspend fun deleteByPackageName(packageName: String)

    /**
     * Delete all notifications, leaving rule executions in place; use [deleteAllWithCollectedData]
     * for "Clear all data".
     */
    @Query("DELETE FROM notifications")
    suspend fun deleteAll()

    @Query("DELETE FROM rule_executions WHERE notification_id = :notificationId")
    suspend fun deleteExecutionsForNotification(notificationId: String)

    @Query("DELETE FROM rule_executions WHERE package_name = :packageName")
    suspend fun deleteExecutionsForPackage(packageName: String)

    @Query("DELETE FROM rule_executions")
    suspend fun deleteAllExecutions()

    /**
     * Explicit user deletion of one notification: removes it together with its rule executions
     * (extracted values cascade from the executions) in one transaction.
     */
    @Transaction
    suspend fun deleteWithCollectedData(id: String) {
        deleteExecutionsForNotification(id)
        deleteById(id)
    }

    @Query("DELETE FROM notifications WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM rule_executions WHERE notification_id IN (:ids)")
    suspend fun deleteExecutionsForNotifications(ids: List<String>)

    /**
     * Explicit bulk deletion from the Inbox: like [deleteWithCollectedData] for every id in [ids], all in
     * one transaction. Ids are bound in chunks so a large selection stays under SQLite's variable limit.
     */
    @Transaction
    suspend fun deleteManyWithCollectedData(ids: List<String>) {
        ids.chunked(DELETE_CHUNK_SIZE).forEach { chunk ->
            deleteExecutionsForNotifications(chunk)
            deleteByIds(chunk)
        }
    }

    /**
     * Explicit deletion of an app's data: its notifications and every execution recorded for the app
     * (matched by the execution's package snapshot, so executions whose notification is already gone
     * are included), in one transaction.
     */
    @Transaction
    suspend fun deleteByPackageNameWithCollectedData(packageName: String) {
        deleteExecutionsForPackage(packageName)
        deleteByPackageName(packageName)
    }

    /**
     * "Clear all data": every notification, rule execution and extracted value (values cascade from
     * executions), in one transaction. Rules, webhooks and monitored apps are untouched.
     */
    @Transaction
    suspend fun deleteAllWithCollectedData() {
        deleteAllExecutions()
        deleteAll()
    }

    /**
     * Get the count of all notifications.
     */
    @Query("SELECT COUNT(*) FROM notifications")
    suspend fun getCount(): Int

    /**
     * Get the count of notifications for a specific app.
     */
    @Query("SELECT COUNT(*) FROM notifications WHERE package_name = :packageName")
    suspend fun getCountByPackageName(packageName: String): Int

    /**
     * Get the count of unprocessed notifications.
     */
    @Query("SELECT COUNT(*) FROM notifications WHERE is_processed = 0")
    suspend fun getUnprocessedCount(): Int

    /**
     * Get every distinct package with notifications, paired with its most recent app name, in a
     * single query.
     */
    @Query(
        """
        SELECT n.package_name AS packageName, n.app_name AS appName
        FROM notifications n
        WHERE n.timestamp = (
            SELECT MAX(n2.timestamp) FROM notifications n2 WHERE n2.package_name = n.package_name
        )
        GROUP BY n.package_name
        ORDER BY n.app_name ASC
        """,
    )
    fun observeAppsWithLatestName(): Flow<List<AppWithLatestName>>

    /**
     * Count notifications with the same optional app and status filters as [getFilteredPaged].
     */
    @Query(
        """
        SELECT COUNT(*) FROM notifications
        WHERE (package_name IN (:packageNames) OR :hasPackageFilter = 0)
        AND (:isProcessed IS NULL OR is_processed = :isProcessed)
        AND (:since IS NULL OR timestamp >= :since)
    """,
    )
    fun observeFilteredCount(
        packageNames: List<String>,
        hasPackageFilter: Boolean,
        isProcessed: Boolean?,
        since: Long?,
    ): Flow<Int>

    /**
     * Count notifications with the same filters as [searchFilteredPaged].
     * [ftsQuery] must already be a valid FTS4 MATCH expression (see [FtsQuerySanitizer]).
     */
    @Query(
        """
        SELECT COUNT(*) FROM notifications n
        JOIN notifications_fts fts ON n.rowid = fts.rowid
        WHERE (n.package_name IN (:packageNames) OR :hasPackageFilter = 0)
        AND (:isProcessed IS NULL OR n.is_processed = :isProcessed)
        AND (:since IS NULL OR n.timestamp >= :since)
        AND notifications_fts MATCH :ftsQuery
    """,
    )
    fun observeSearchFilteredCount(
        ftsQuery: String,
        packageNames: List<String>,
        hasPackageFilter: Boolean,
        isProcessed: Boolean?,
        since: Long?,
    ): Flow<Int>

    /** Number of notifications per package. */
    @Query("SELECT package_name AS packageName, COUNT(*) AS count FROM notifications GROUP BY package_name")
    fun observeCountsByPackage(): Flow<List<PackageNotificationCount>>

    /**
     * Increment the applied rules count for a notification.
     */
    @Query("UPDATE notifications SET applied_rules_count = applied_rules_count + 1, is_processed = 1 WHERE id = :id")
    suspend fun incrementAppliedRulesCount(id: String)

    /**
     * Count distinct apps with at least one notification at or after [since] (epoch millis), as a
     * Flow - Home's "apps active this week" stat.
     */
    @Query("SELECT COUNT(DISTINCT package_name) FROM notifications WHERE timestamp >= :since")
    fun observeActiveAppCountSince(since: Long): Flow<Int>

    /**
     * The most recent notifications at or after [since] (epoch millis), bounded by [limit], as a
     * Flow - feeds Home's recurring-notification suggester with a bounded, reactive candidate set.
     */
    @Query("SELECT * FROM notifications WHERE timestamp >= :since ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecentSince(since: Long, limit: Int): Flow<List<NotificationEntity>>

    /**
     * Count notifications logged at or after [since] (epoch millis), as a Flow - Home's "records
     * this week" stat.
     */
    @Query("SELECT COUNT(*) FROM notifications WHERE timestamp >= :since")
    fun observeCountSince(since: Long): Flow<Int>

    /**
     * Count processed notifications logged at or after [since] (epoch millis), as a Flow - Home's
     * "Handled by rules" stat. Uses the exact predicates of [getFilteredPaged] with the PROCESSED
     * status (`is_processed = 1`) and the same date bound, so the tile matches the list it opens.
     */
    @Query("SELECT COUNT(*) FROM notifications WHERE is_processed = 1 AND timestamp >= :since")
    fun observeProcessedCountSince(since: Long): Flow<Int>

    /** Count notifications logged in [since, until) (epoch millis): the Insights overview tile for a bounded window. */
    @Query("SELECT COUNT(*) FROM notifications WHERE timestamp >= :since AND timestamp < :until")
    fun observeCountBetween(since: Long, until: Long): Flow<Int>

    /** Count processed notifications logged in [since, until); same predicate as [observeProcessedCountSince] plus the upper bound. */
    @Query("SELECT COUNT(*) FROM notifications WHERE is_processed = 1 AND timestamp >= :since AND timestamp < :until")
    fun observeProcessedCountBetween(since: Long, until: Long): Flow<Int>

    /**
     * Captured notifications per local calendar day in [since, until) (epoch millis); sums to
     * [observeCountBetween]. Days without notifications are omitted (the repository zero-fills them).
     * Same `localtime` bucketing as `RuleExecutionDao.observeDailyCountsBetween`.
     */
    @Query(
        """
        SELECT strftime('%Y-%m-%d', timestamp / 1000, 'unixepoch', 'localtime') AS date, COUNT(*) AS count
        FROM notifications
        WHERE timestamp >= :since AND timestamp < :until
        GROUP BY date
        ORDER BY date ASC
        """,
    )
    fun observeDailyCountsBetween(since: Long, until: Long): Flow<List<TrendPoint>>

    /** Processed notifications per local calendar day in [since, until); sums to [observeProcessedCountBetween]. */
    @Query(
        """
        SELECT strftime('%Y-%m-%d', timestamp / 1000, 'unixepoch', 'localtime') AS date, COUNT(*) AS count
        FROM notifications
        WHERE is_processed = 1 AND timestamp >= :since AND timestamp < :until
        GROUP BY date
        ORDER BY date ASC
        """,
    )
    fun observeDailyProcessedCountsBetween(since: Long, until: Long): Flow<List<TrendPoint>>

    /**
     * Busiest source apps by notifications logged in [since, until), capped at [limit]. The label
     * is the package's most recent `app_name` (ties on timestamp broken by `id`), not an arbitrary
     * row of the group.
     */
    @Query(
        """
        SELECT (
            SELECT n2.app_name FROM notifications n2
            WHERE n2.package_name = notifications.package_name
            ORDER BY n2.timestamp DESC, n2.id DESC LIMIT 1
        ) AS appName, package_name AS packageName, COUNT(*) AS count FROM notifications
        WHERE timestamp >= :since AND timestamp < :until
        GROUP BY package_name
        ORDER BY count DESC, package_name ASC
        LIMIT :limit
        """,
    )
    fun observeTopAppsBetween(since: Long, until: Long, limit: Int): Flow<List<AppActivity>>
}

/** Projection for [NotificationDao.observeAppsWithLatestName]. */
internal data class AppWithLatestName(val packageName: String, val appName: String)

/** Projection for [NotificationDao.observeCountsByPackage]. */
internal data class PackageNotificationCount(val packageName: String, val count: Int)
