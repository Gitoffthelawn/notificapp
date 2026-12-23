package dev.gaferneira.notificapp.core.data.local.mapper

import dev.gaferneira.notificapp.core.data.local.dao.ActivityLogRow
import dev.gaferneira.notificapp.domain.model.ActivityLogEntry

/** Maps [ActivityLogRow] to [ActivityLogEntry], decoding the outcomes tolerantly (see [RuleExecutionMapper]). */
internal object ActivityLogMapper {

    fun toDomain(row: ActivityLogRow): ActivityLogEntry = ActivityLogEntry(
        executionId = row.executionId,
        ruleId = row.ruleId,
        ruleName = row.ruleName,
        notificationId = row.notificationId,
        packageName = row.packageName,
        appName = row.appName,
        createdAt = row.createdAt,
        wasDryRun = row.wasDryRun,
        actions = RuleExecutionMapper.decodeActionResults(row.actionResults),
    )
}
