package dev.gaferneira.notificapp.core.data.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import dev.gaferneira.notificapp.core.common.Failure
import dev.gaferneira.notificapp.core.data.local.dao.RuleExecutionDao
import dev.gaferneira.notificapp.core.data.local.mapper.ActivityLogMapper
import dev.gaferneira.notificapp.core.data.local.mapper.RuleExecutionMapper
import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.domain.model.ActivityLogEntry
import dev.gaferneira.notificapp.domain.model.ActivityLogFilter
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.repository.ActivityLogRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import timber.log.Timber
import javax.inject.Inject

/** [ActivityLogRepository] over [RuleExecutionDao]; filtering happens in SQL so paging stays correct. */
internal class ActivityLogRepositoryImpl @Inject constructor(
    private val dao: RuleExecutionDao,
    @Dispatcher(DispatcherType.IO) private val ioDispatcher: CoroutineDispatcher,
) : ActivityLogRepository {

    override fun observeEntries(filter: ActivityLogFilter): Flow<PagingData<ActivityLogEntry>> = Pager(
        config = PagingConfig(pageSize = PAGE_SIZE, enablePlaceholders = false),
        pagingSourceFactory = {
            dao.getActivityLogPaged(
                ruleId = filter.ruleId,
                packageNames = filter.packageNames.toList(),
                hasPackageFilter = filter.packageNames.isNotEmpty(),
                includeDryRun = filter.includeDryRun,
                outcomeMarker = filter.outcome?.let(RuleExecutionMapper::outcomeMarker),
            )
        },
    ).flow
        .map { pagingData -> pagingData.map(ActivityLogMapper::toDomain) }
        .flowOn(ioDispatcher)

    override fun observeApps(): Flow<List<AppInfo>> = dao.observeExecutionApps()
        .map { rows -> rows.map { AppInfo(it.packageName, it.appName.ifBlank { it.packageName }) } }
        .catch { e ->
            Timber.e(e, "Failed to observe the apps with executions")
            throw Failure.analyzeCause(e)
        }
        .flowOn(ioDispatcher)

    override fun observeHasExecutions(): Flow<Boolean> = dao.observeHasExecutions()
        .catch { e ->
            Timber.e(e, "Failed to observe whether there are executions")
            throw Failure.analyzeCause(e)
        }
        .flowOn(ioDispatcher)

    private companion object {
        const val PAGE_SIZE = 30
    }
}
