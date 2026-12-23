package dev.gaferneira.notificapp.domain.repository

import androidx.paging.PagingData
import dev.gaferneira.notificapp.domain.model.ActivityLogEntry
import dev.gaferneira.notificapp.domain.model.ActivityLogFilter
import dev.gaferneira.notificapp.domain.model.AppInfo
import kotlinx.coroutines.flow.Flow

/** Read-only history of rule executions, for the activity log. */
interface ActivityLogRepository {

    /** Executions matching [filter], newest first, in pages. */
    fun observeEntries(filter: ActivityLogFilter): Flow<PagingData<ActivityLogEntry>>

    /** Every app that has at least one recorded execution, by name. */
    fun observeApps(): Flow<List<AppInfo>>

    /** Whether any execution is recorded at all, dry runs included. */
    fun observeHasExecutions(): Flow<Boolean>
}
