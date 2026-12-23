package dev.gaferneira.notificapp.testutil.fakes

import androidx.paging.PagingData
import dev.gaferneira.notificapp.domain.model.ActivityLogEntry
import dev.gaferneira.notificapp.domain.model.ActivityLogFilter
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.repository.ActivityLogRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

/** Records the filters it is asked for; the filtering itself belongs to the DAO tests. */
class FakeActivityLogRepository : ActivityLogRepository {

    val apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val hasExecutions = MutableStateFlow(true)
    val requestedFilters = mutableListOf<ActivityLogFilter>()

    override fun observeEntries(filter: ActivityLogFilter): Flow<PagingData<ActivityLogEntry>> {
        requestedFilters += filter
        return flowOf(PagingData.empty())
    }

    override fun observeApps(): Flow<List<AppInfo>> = apps

    override fun observeHasExecutions(): Flow<Boolean> = hasExecutions
}
