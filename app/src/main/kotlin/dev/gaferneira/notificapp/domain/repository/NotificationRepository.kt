package dev.gaferneira.notificapp.domain.repository

import androidx.paging.PagingData
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.Notification
import kotlinx.coroutines.flow.Flow

/**
 * Repository for managing captured notifications.
 *
 * This interface defines the contract for notification operations following
 * the Repository Pattern per ADR 005.
 */
interface NotificationRepository {

    /**
     * Observe all notifications as a Flow, ordered by timestamp descending.
     */
    fun observeAllNotifications(): Flow<List<Notification>>

    /**
     * Observe notifications for specific apps.
     */
    fun observeNotificationsByApps(packageNames: List<String>): Flow<List<Notification>>

    /**
     * Get paginated notifications with optional app and status filters.
     *
     * @param packageNames Filter by app package names (empty = all apps)
     * @param isProcessed Filter by processed status (null = all statuses)
     * @param since Inclusive lower bound on the notification timestamp, epoch millis (null = no bound)
     */
    fun observeNotificationsPaged(
        packageNames: List<String> = emptyList(),
        isProcessed: Boolean? = null,
        since: Long? = null,
    ): Flow<PagingData<Notification>>

    /**
     * Search paginated notifications with optional app and status filters.
     *
     * @param query Search query for title/content
     * @param packageNames Filter by app package names (empty = all apps)
     * @param isProcessed Filter by processed status (null = all statuses)
     * @param since Inclusive lower bound on the notification timestamp, epoch millis (null = no bound)
     */
    fun searchNotificationsPaged(
        query: String,
        packageNames: List<String> = emptyList(),
        isProcessed: Boolean? = null,
        since: Long? = null,
    ): Flow<PagingData<Notification>>

    /**
     * Get the most recently captured notifications, optionally filtered to specific apps.
     * Used for rule backtesting; bounded by [limit] so a preview can never load the full table.
     *
     * @param targetPackages Filter by app package names (null or empty = no app filter)
     * @param isIncludeMode When true, include only [targetPackages]; when false, exclude them.
     *   Ignored when [targetPackages] is null or empty.
     * @param limit Maximum number of notifications to return
     */
    suspend fun getNotificationsForBacktest(
        targetPackages: List<String>?,
        isIncludeMode: Boolean = true,
        limit: Int,
    ): Result<List<Notification>>

    /**
     * Distinct, non-blank button labels from recent notifications of [packageNames], newest first.
     * Returns at most [limit] labels, or an empty list for no packages or a non-positive limit.
     */
    suspend fun recentButtonLabels(packageNames: List<String>, limit: Int): Result<List<String>>

    /**
     * Count the notifications that [observeNotificationsPaged] / [searchNotificationsPaged] would
     * list for the same filters, as a Flow. Feeds the Inbox filter sheet's live "Show N" count.
     *
     * @param query Search query for title/content (blank = no text search)
     * @param packageNames Filter by app package names (empty = all apps)
     * @param isProcessed Filter by processed status (null = all statuses)
     * @param since Inclusive lower bound on the notification timestamp, epoch millis (null = no bound)
     */
    fun observeFilteredCount(
        query: String = "",
        packageNames: List<String> = emptyList(),
        isProcessed: Boolean? = null,
        since: Long? = null,
    ): Flow<Int>

    /**
     * Number of notifications per app package, for every app that has at least one.
     */
    fun observeNotificationCountsByApp(): Flow<Map<String, Int>>

    /**
     * Get a specific notification by ID.
     */
    suspend fun getNotification(id: String): Result<Notification?>

    /**
     * Observe one notification. Emits `null` when it does not exist, and again with `null` if it is
     * deleted while observed (retention cleanup, clear data, manual delete). Collection fails with
     * a [dev.gaferneira.notificapp.core.common.Failure] on a storage error.
     */
    fun observeNotification(id: String): Flow<Notification?>

    /**
     * Get unprocessed notifications for rule matching.
     */
    suspend fun getUnprocessedNotifications(): Result<List<Notification>>

    /**
     * Search notifications by content.
     */
    suspend fun searchNotifications(query: String): Result<List<Notification>>

    /**
     * Save a new notification.
     */
    suspend fun saveNotification(notification: Notification): Result<Unit>

    /**
     * Mark a notification as processed.
     */
    suspend fun markAsProcessed(id: String): Result<Unit>

    /**
     * Scrub a notification's text and action buttons for privacy, keeping the
     * row, its rule executions, and any extracted field values intact. Used when a rule matches
     * with `deleteRawContentAfterExtraction` enabled and actually extracted data.
     */
    suspend fun redactContent(notificationId: String): Result<Unit>

    /**
     * Delete a notification at the user's request, together with the rule executions and extracted
     * values recorded for it.
     */
    suspend fun deleteNotification(id: String): Result<Unit>

    /**
     * Delete several notifications at the user's request (Inbox multi-select), each with its rule
     * executions and extracted values, atomically: either all go or none does. Empty [ids] is a no-op.
     */
    suspend fun deleteNotifications(ids: List<String>): Result<Unit>

    /**
     * Retention cleanup: delete notifications older than [timestamp]. Only the raw notifications go;
     * rule executions and extracted values stay until the user deletes them.
     */
    suspend fun deleteOlderThan(timestamp: Long): Result<Unit>

    /**
     * Delete an app's notifications together with every rule execution and extracted value recorded for it.
     */
    suspend fun deleteByApp(packageName: String): Result<Unit>

    /**
     * Delete every notification together with every rule execution and extracted value ("Clear all
     * data"); rules, webhooks and monitored apps are untouched.
     */
    suspend fun deleteAll(): Result<Unit>

    /**
     * Get the total count of notifications.
     */
    suspend fun getNotificationCount(): Result<Int>

    /**
     * Check whether a notification with [contentHash] was already saved for [packageName]
     * within [lookbackMs]. Used for deduplication (PERF-006: answered by a single indexed
     * DB existence check instead of re-hashing every recent row in Kotlin).
     */
    suspend fun hasRecentDuplicate(packageName: String, contentHash: String, lookbackMs: Long): Result<Boolean>

    /**
     * Get the count of unprocessed notifications.
     */
    suspend fun getUnprocessedCount(): Result<Int>

    /**
     * Get all unique apps that have notifications, sorted by name.
     */
    fun observeAppsWithNotifications(): Flow<List<AppInfo>>

    /**
     * Count distinct apps with at least one notification at or after [since] (epoch millis).
     */
    fun observeActiveAppCountSince(since: Long): Flow<Int>

    /**
     * The most recent notifications at or after [since] (epoch millis), bounded by [limit], most
     * recent first.
     */
    fun observeRecentSince(since: Long, limit: Int): Flow<List<Notification>>

    /**
     * Count notifications logged at or after [since] (epoch millis).
     */
    fun observeCountSince(since: Long): Flow<Int>

    /**
     * Count processed notifications logged at or after [since] (epoch millis) - exactly what
     * [observeNotificationsPaged] lists with `isProcessed = true` and the same [since].
     */
    fun observeProcessedCountSince(since: Long): Flow<Int>
}
