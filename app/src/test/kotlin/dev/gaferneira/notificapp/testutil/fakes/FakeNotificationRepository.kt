package dev.gaferneira.notificapp.testutil.fakes

import androidx.paging.PagingData
import dev.gaferneira.notificapp.core.common.ContentHasher
import dev.gaferneira.notificapp.core.data.repository.RECENT_BUTTON_NOTIFICATION_LIMIT
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.repository.NotificationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Deterministic in-memory [NotificationRepository] fake for VM tests, backed by a
 * [MutableStateFlow]. The paginated methods return an empty [PagingData] by default (faking
 * Paging3's real pipeline isn't worth the complexity for VM-level tests) - override
 * [pagedNotifications] if a test needs paging content.
 */
class FakeNotificationRepository(initial: List<Notification> = emptyList()) : NotificationRepository {

    private val notifications = MutableStateFlow(initial)

    /** Paging content returned by [observeNotificationsPaged] / [searchNotificationsPaged]. */
    var pagedNotifications: Flow<PagingData<Notification>> = flowOf(PagingData.empty())

    /** Opt-in failure injection: set before a call to make [getNotificationsForBacktest] fail. */
    var backtestError: Throwable? = null

    /** Number of times [getNotificationsForBacktest] has been called, for interaction assertions. */
    var backtestCallCount: Int = 0
        private set

    fun currentNotifications(): List<Notification> = notifications.value

    fun setNotifications(newNotifications: List<Notification>) {
        notifications.value = newNotifications
    }

    override fun observeAllNotifications(): Flow<List<Notification>> = notifications.asStateFlow()

    override fun observeNotificationsByApps(packageNames: List<String>): Flow<List<Notification>> = notifications.asStateFlow()

    /** The `since` bound of the latest [observeNotificationsPaged] / [searchNotificationsPaged] call. */
    var lastPagedSince: Long? = null
        private set

    override fun observeNotificationsPaged(
        packageNames: List<String>,
        isProcessed: Boolean?,
        since: Long?,
    ): Flow<PagingData<Notification>> {
        lastPagedSince = since
        return pagedNotifications
    }

    override fun searchNotificationsPaged(
        query: String,
        packageNames: List<String>,
        isProcessed: Boolean?,
        since: Long?,
    ): Flow<PagingData<Notification>> {
        lastPagedSince = since
        return pagedNotifications
    }

    override fun observeFilteredCount(
        query: String,
        packageNames: List<String>,
        isProcessed: Boolean?,
        since: Long?,
    ): Flow<Int> = notifications.map { list ->
        list.count { n ->
            (packageNames.isEmpty() || n.packageName in packageNames) &&
                (isProcessed == null || n.isProcessed == isProcessed) &&
                (since == null || n.timestamp >= since) &&
                (
                    query.isBlank() ||
                        n.title?.contains(query, ignoreCase = true) == true ||
                        n.content?.contains(query, ignoreCase = true) == true
                    )
        }
    }

    override fun observeNotificationCountsByApp(): Flow<Map<String, Int>> = notifications.map { list ->
        list.groupingBy { it.packageName }.eachCount()
    }

    override suspend fun getNotificationsForBacktest(
        targetPackages: List<String>?,
        isIncludeMode: Boolean,
        limit: Int,
    ): Result<List<Notification>> {
        backtestCallCount++
        backtestError?.let { return Result.failure(it) }
        val filtered = if (targetPackages.isNullOrEmpty()) {
            notifications.value
        } else if (isIncludeMode) {
            notifications.value.filter { it.packageName in targetPackages }
        } else {
            notifications.value.filter { it.packageName !in targetPackages }
        }
        return Result.success(filtered.take(limit))
    }

    override suspend fun recentButtonLabels(packageNames: List<String>, limit: Int): Result<List<String>> = Result.success(
        notifications.value.asSequence()
            .filter { it.packageName in packageNames }
            .sortedByDescending { it.timestamp }
            .take(RECENT_BUTTON_NOTIFICATION_LIMIT)
            .flatMap { it.actionButtons }
            .map { it.label }
            .filter { it.isNotBlank() }
            .distinct()
            .take(limit.coerceAtLeast(0))
            .toList(),
    )

    /** Opt-in failure injection: when set, [observeNotification] fails with this error. */
    var observeError: Throwable? = null

    /** Opt-in failure injection: set before a call to make [deleteNotification] fail. */
    var deleteError: Throwable? = null

    override fun observeNotification(id: String): Flow<Notification?> {
        observeError?.let { error -> return flow { throw error } }
        return notifications.map { list -> list.find { it.id == id } }
    }

    override suspend fun getNotification(id: String): Result<Notification?> = Result.success(notifications.value.find { it.id == id })

    override suspend fun getUnprocessedNotifications(): Result<List<Notification>> = Result.success(notifications.value.filterNot { it.isProcessed })

    override suspend fun searchNotifications(query: String): Result<List<Notification>> = Result.success(
        notifications.value.filter {
            it.title?.contains(query, ignoreCase = true) == true || it.content?.contains(query, ignoreCase = true) == true
        },
    )

    override suspend fun saveNotification(notification: Notification): Result<Unit> {
        notifications.update { list -> list.filterNot { it.id == notification.id } + notification }
        return Result.success(Unit)
    }

    override suspend fun markAsProcessed(id: String): Result<Unit> {
        notifications.update { list -> list.map { if (it.id == id) it.copy(isProcessed = true) else it } }
        return Result.success(Unit)
    }

    /** Number of times [redactContent] has been called, for interaction assertions. */
    var redactContentCallCount: Int = 0
        private set

    /** IDs passed to [redactContent], in call order. */
    val redactedNotificationIds: MutableList<String> = mutableListOf()

    override suspend fun redactContent(notificationId: String): Result<Unit> {
        redactContentCallCount++
        redactedNotificationIds += notificationId
        notifications.update { list ->
            list.map { if (it.id == notificationId) it.copy(rawContent = "", content = null, title = null, actionButtons = emptyList()) else it }
        }
        return Result.success(Unit)
    }

    override suspend fun deleteNotification(id: String): Result<Unit> {
        deleteError?.let { return Result.failure(it) }
        notifications.update { list -> list.filterNot { it.id == id } }
        return Result.success(Unit)
    }

    override suspend fun deleteNotifications(ids: List<String>): Result<Unit> {
        deleteError?.let { return Result.failure(it) }
        notifications.update { list -> list.filterNot { it.id in ids } }
        return Result.success(Unit)
    }

    override suspend fun deleteOlderThan(timestamp: Long): Result<Unit> {
        notifications.update { list -> list.filterNot { it.timestamp < timestamp } }
        return Result.success(Unit)
    }

    override suspend fun deleteAll(): Result<Unit> {
        notifications.value = emptyList()
        return Result.success(Unit)
    }

    override suspend fun deleteByApp(packageName: String): Result<Unit> {
        notifications.update { list -> list.filterNot { it.packageName == packageName } }
        return Result.success(Unit)
    }

    override suspend fun getNotificationCount(): Result<Int> = Result.success(notifications.value.size)

    override suspend fun hasRecentDuplicate(packageName: String, contentHash: String, lookbackMs: Long): Result<Boolean> {
        val since = System.currentTimeMillis() - lookbackMs
        val found = notifications.value.any {
            it.packageName == packageName &&
                it.timestamp > since &&
                ContentHasher.hash(it.packageName, it.title, it.content) == contentHash
        }
        return Result.success(found)
    }

    override suspend fun getUnprocessedCount(): Result<Int> = Result.success(notifications.value.count { !it.isProcessed })

    override fun observeAppsWithNotifications(): Flow<List<AppInfo>> = MutableStateFlow(
        notifications.value.map { AppInfo(packageName = it.packageName, name = it.appName) }.distinctBy { it.packageName },
    ).asStateFlow()

    override fun observeActiveAppCountSince(since: Long): Flow<Int> = notifications.map { list ->
        list.filter { it.timestamp >= since }.map { it.packageName }.toSet().size
    }

    override fun observeRecentSince(since: Long, limit: Int): Flow<List<Notification>> = notifications.map { list ->
        list.filter { it.timestamp >= since }
            .sortedByDescending { it.timestamp }
            .take(limit)
    }

    override fun observeCountSince(since: Long): Flow<Int> = notifications.map { list ->
        list.count { it.timestamp >= since }
    }

    override fun observeProcessedCountSince(since: Long): Flow<Int> = notifications.map { list ->
        list.count { it.isProcessed && it.timestamp >= since }
    }
}
