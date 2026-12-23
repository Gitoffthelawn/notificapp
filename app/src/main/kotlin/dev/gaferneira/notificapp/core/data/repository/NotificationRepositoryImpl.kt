package dev.gaferneira.notificapp.core.data.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import dev.gaferneira.notificapp.core.common.ContentHasher
import dev.gaferneira.notificapp.core.common.Failure
import dev.gaferneira.notificapp.core.common.toFailureResult
import dev.gaferneira.notificapp.core.data.local.dao.FtsQuerySanitizer
import dev.gaferneira.notificapp.core.data.local.dao.NotificationDao
import dev.gaferneira.notificapp.core.data.local.dao.NotificationWithOutcomeRow
import dev.gaferneira.notificapp.core.data.local.entity.NotificationEntity
import dev.gaferneira.notificapp.core.data.local.mapper.NotificationButtonMapper
import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.NotificationOutcome
import dev.gaferneira.notificapp.domain.repository.NotificationRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

/**
 * Implementation of [NotificationRepository].
 *
 * Follows Repository Pattern (ADR 005) with:
 * - Local data source (Room DAO) for database operations
 * - Result<T> return type for explicit error handling (ADR 006)
 * - Injected coroutine dispatchers for testability (ADR 008)
 */
internal class NotificationRepositoryImpl @Inject constructor(
    private val dao: NotificationDao,
    @Dispatcher(DispatcherType.IO) private val ioDispatcher: CoroutineDispatcher,
) : NotificationRepository {

    override fun observeAllNotifications(): Flow<List<Notification>> = dao.getAll()
        .map { entities -> entities.map { it.toModel() } }
        .flowOn(ioDispatcher)

    override fun observeNotificationsByApps(packageNames: List<String>): Flow<List<Notification>> = dao.getByPackageNames(packageNames)
        .map { entities -> entities.map { it.toModel() } }
        .flowOn(ioDispatcher)

    override fun observeNotificationsPaged(
        packageNames: List<String>,
        isProcessed: Boolean?,
        since: Long?,
    ): Flow<PagingData<Notification>> {
        val hasPackageFilter = packageNames.isNotEmpty()

        return Pager(
            config = PagingConfig(
                pageSize = PAGE_SIZE,
                prefetchDistance = PREFETCH_DISTANCE,
                enablePlaceholders = false,
                initialLoadSize = INITIAL_LOAD_SIZE,
            ),
            pagingSourceFactory = {
                dao.getFilteredPaged(
                    packageNames = if (hasPackageFilter) packageNames else emptyList(),
                    hasPackageFilter = hasPackageFilter,
                    isProcessed = isProcessed,
                    since = since,
                )
            },
        ).flow
            .map { pagingData -> pagingData.map { it.toModel() } }
            .flowOn(ioDispatcher)
    }

    override fun searchNotificationsPaged(
        query: String,
        packageNames: List<String>,
        isProcessed: Boolean?,
        since: Long?,
    ): Flow<PagingData<Notification>> {
        val hasPackageFilter = packageNames.isNotEmpty()

        return Pager(
            config = PagingConfig(
                pageSize = PAGE_SIZE,
                prefetchDistance = PREFETCH_DISTANCE,
                enablePlaceholders = false,
                initialLoadSize = INITIAL_LOAD_SIZE,
            ),
            pagingSourceFactory = {
                dao.searchFilteredPaged(
                    ftsQuery = FtsQuerySanitizer.toMatchExpression(query),
                    packageNames = if (hasPackageFilter) packageNames else emptyList(),
                    hasPackageFilter = hasPackageFilter,
                    isProcessed = isProcessed,
                    since = since,
                )
            },
        ).flow
            .map { pagingData -> pagingData.map { it.toModel() } }
            .flowOn(ioDispatcher)
    }

    override suspend fun getNotificationsForBacktest(
        targetPackages: List<String>?,
        isIncludeMode: Boolean,
        limit: Int,
    ): Result<List<Notification>> = withContext(ioDispatcher) {
        try {
            val entities = if (targetPackages.isNullOrEmpty()) {
                dao.getRecent(limit)
            } else if (isIncludeMode) {
                dao.getRecentByPackageNames(targetPackages, limit)
            } else {
                dao.getRecentByPackageNamesExcluding(targetPackages, limit)
            }
            Result.success(entities.map { it.toModel() })
        } catch (e: Exception) {
            Timber.e(e, "Failed to get notifications for backtest")
            e.toFailureResult()
        }
    }

    override suspend fun recentButtonLabels(packageNames: List<String>, limit: Int): Result<List<String>> = withContext(ioDispatcher) {
        dbCatching("Failed to get recent notification button labels") {
            if (packageNames.isEmpty() || limit <= 0) {
                emptyList()
            } else {
                dao.getRecentByPackageNames(packageNames, RECENT_BUTTON_NOTIFICATION_LIMIT)
                    .asSequence()
                    .flatMap { NotificationButtonMapper.decode(it.actionButtons) }
                    .map { it.label }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(limit)
                    .toList()
            }
        }
    }

    override fun observeNotification(id: String): Flow<Notification?> = dao.observeById(id)
        .map { entity -> entity?.toModel() }
        .catch { e ->
            Timber.e(e, "Failed to observe notification: $id")
            throw Failure.analyzeCause(e)
        }
        .flowOn(ioDispatcher)

    override suspend fun getNotification(id: String): Result<Notification?> = withContext(ioDispatcher) {
        try {
            val entity = dao.getById(id)
            Result.success(entity?.toModel())
        } catch (e: Exception) {
            Timber.e(e, "Failed to get notification: $id")
            e.toFailureResult()
        }
    }

    override suspend fun getUnprocessedNotifications(): Result<List<Notification>> = withContext(ioDispatcher) {
        try {
            val entities = dao.getUnprocessed()
            Result.success(entities.map { it.toModel() })
        } catch (e: Exception) {
            Timber.e(e, "Failed to get unprocessed notifications")
            e.toFailureResult()
        }
    }

    override suspend fun searchNotifications(query: String): Result<List<Notification>> = withContext(ioDispatcher) {
        try {
            val entities = dao.search(FtsQuerySanitizer.toMatchExpression(query))
            Result.success(entities.map { it.toModel() })
        } catch (e: Exception) {
            Timber.e(e, "Failed to search notifications: $query")
            e.toFailureResult()
        }
    }

    override suspend fun saveNotification(notification: Notification): Result<Unit> = withContext(ioDispatcher) {
        try {
            dao.upsert(notification.toEntity())
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to save notification: ${notification.id}")
            e.toFailureResult()
        }
    }

    override suspend fun markAsProcessed(id: String): Result<Unit> = withContext(ioDispatcher) {
        try {
            dao.markAsProcessed(id)
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to mark notification as processed: $id")
            e.toFailureResult()
        }
    }

    override suspend fun redactContent(notificationId: String): Result<Unit> = withContext(ioDispatcher) {
        try {
            dao.redactContent(notificationId)
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to redact content for notification: $notificationId")
            e.toFailureResult()
        }
    }

    override suspend fun deleteNotification(id: String): Result<Unit> = withContext(ioDispatcher) {
        try {
            dao.deleteWithCollectedData(id)
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to delete notification: $id")
            e.toFailureResult()
        }
    }

    override suspend fun deleteNotifications(ids: List<String>): Result<Unit> = withContext(ioDispatcher) {
        if (ids.isEmpty()) return@withContext Result.success(Unit)
        try {
            dao.deleteManyWithCollectedData(ids)
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to delete ${ids.size} notifications")
            e.toFailureResult()
        }
    }

    override suspend fun deleteOlderThan(timestamp: Long): Result<Unit> = withContext(ioDispatcher) {
        try {
            dao.deleteOlderThan(timestamp)
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to delete old notifications")
            e.toFailureResult()
        }
    }

    override suspend fun deleteAll(): Result<Unit> = withContext(ioDispatcher) {
        try {
            dao.deleteAllWithCollectedData()
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to delete all notifications")
            e.toFailureResult()
        }
    }

    override suspend fun deleteByApp(packageName: String): Result<Unit> = withContext(ioDispatcher) {
        try {
            dao.deleteByPackageNameWithCollectedData(packageName)
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to delete notifications for app: $packageName")
            e.toFailureResult()
        }
    }

    override suspend fun getNotificationCount(): Result<Int> = withContext(ioDispatcher) {
        try {
            val count = dao.getCount()
            Result.success(count)
        } catch (e: Exception) {
            Timber.e(e, "Failed to get notification count")
            e.toFailureResult()
        }
    }

    override suspend fun getUnprocessedCount(): Result<Int> = withContext(ioDispatcher) {
        try {
            val count = dao.getUnprocessedCount()
            Result.success(count)
        } catch (e: Exception) {
            Timber.e(e, "Failed to get unprocessed count")
            e.toFailureResult()
        }
    }

    override suspend fun hasRecentDuplicate(packageName: String, contentHash: String, lookbackMs: Long): Result<Boolean> = withContext(ioDispatcher) {
        try {
            val since = System.currentTimeMillis() - lookbackMs
            Result.success(dao.existsRecentDuplicate(packageName, contentHash, since))
        } catch (e: Exception) {
            Timber.e(e, "Failed to check recent duplicate for: $packageName")
            e.toFailureResult()
        }
    }

    override fun observeFilteredCount(
        query: String,
        packageNames: List<String>,
        isProcessed: Boolean?,
        since: Long?,
    ): Flow<Int> {
        val hasPackageFilter = packageNames.isNotEmpty()
        val flow = if (query.isBlank()) {
            dao.observeFilteredCount(
                packageNames = packageNames,
                hasPackageFilter = hasPackageFilter,
                isProcessed = isProcessed,
                since = since,
            )
        } else {
            dao.observeSearchFilteredCount(
                ftsQuery = FtsQuerySanitizer.toMatchExpression(query),
                packageNames = packageNames,
                hasPackageFilter = hasPackageFilter,
                isProcessed = isProcessed,
                since = since,
            )
        }
        return flow.flowOn(ioDispatcher)
    }

    override fun observeNotificationCountsByApp(): Flow<Map<String, Int>> = dao.observeCountsByPackage()
        .map { rows -> rows.associate { it.packageName to it.count } }
        .flowOn(ioDispatcher)

    override fun observeAppsWithNotifications(): Flow<List<AppInfo>> = dao.observeAppsWithLatestName()
        .map { rows -> rows.map { AppInfo(packageName = it.packageName, name = it.appName) } }
        .flowOn(ioDispatcher)

    override fun observeActiveAppCountSince(since: Long): Flow<Int> = dao.observeActiveAppCountSince(since)
        .flowOn(ioDispatcher)

    override fun observeRecentSince(since: Long, limit: Int): Flow<List<Notification>> = dao.observeRecentSince(since, limit)
        .map { entities -> entities.map { it.toModel() } }
        .flowOn(ioDispatcher)

    override fun observeCountSince(since: Long): Flow<Int> = dao.observeCountSince(since)
        .flowOn(ioDispatcher)

    override fun observeProcessedCountSince(since: Long): Flow<Int> = dao.observeProcessedCountSince(since)
        .flowOn(ioDispatcher)
}

/**
 * Convert Entity to Domain Model.
 */
private fun NotificationEntity.toModel(): Notification = Notification(
    id = this.id,
    packageName = this.packageName,
    appName = this.appName,
    title = this.title,
    content = this.content,
    rawContent = this.rawContent,
    timestamp = this.timestamp,
    isProcessed = this.isProcessed || this.appliedRulesCount > 0,
    appliedRulesCount = this.appliedRulesCount,
    sbnKey = this.sbnKey,
    utcOffsetMinutes = this.utcOffsetMinutes,
    actionButtons = NotificationButtonMapper.decode(actionButtons),
    category = this.category,
)

/**
 * Convert a paged inbox row (notification plus its rule-outcome aggregates) to the Domain Model.
 */
internal fun NotificationWithOutcomeRow.toModel(): Notification = notification.toModel().copy(
    outcome = NotificationOutcome(
        executionCount = executionCount,
        liveExecutionCount = liveExecutionCount,
        hasFailedAction = hasFailedAction,
    ),
)

/**
 * Convert Domain Model to Entity.
 */
private fun Notification.toEntity(): NotificationEntity = NotificationEntity(
    id = this.id,
    packageName = this.packageName,
    appName = this.appName,
    title = this.title,
    content = this.content,
    rawContent = this.rawContent,
    timestamp = this.timestamp,
    isProcessed = this.isProcessed || this.appliedRulesCount > 0,
    appliedRulesCount = this.appliedRulesCount,
    sbnKey = this.sbnKey,
    utcOffsetMinutes = this.utcOffsetMinutes,
    contentHash = ContentHasher.hash(this.packageName, this.title, this.content),
    actionButtons = NotificationButtonMapper.encode(actionButtons),
    category = this.category,
)

/**
 * Paging configuration constants.
 */
internal const val RECENT_BUTTON_NOTIFICATION_LIMIT = 100

private const val PAGE_SIZE = 50
private const val PREFETCH_DISTANCE = 100
private const val INITIAL_LOAD_SIZE = 100
