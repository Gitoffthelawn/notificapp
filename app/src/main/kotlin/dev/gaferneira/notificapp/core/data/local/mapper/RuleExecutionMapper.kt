package dev.gaferneira.notificapp.core.data.local.mapper

import dev.gaferneira.notificapp.core.data.local.dao.RuleExecutionWithValues
import dev.gaferneira.notificapp.core.data.local.entity.ExtractedFieldValueEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleExecutionEntity
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionResult
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.RuleExecution
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import timber.log.Timber

/**
 * Mapper functions for converting between RuleExecution domain models and RuleExecutionEntity database models.
 *
 * Decoding policy (ADR 015 rules 5-6): `action_results` is a list of [ActionResultDto]. An entry with an
 * unknown action type or a malformed element is skipped (logged); an unknown outcome name keeps the entry
 * with no recorded outcome; malformed JSON yields an empty list. A bad action result never discards the
 * whole execution.
 */
internal object RuleExecutionMapper {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    /** Encode [results] for the `action_results` column. */
    fun encodeActionResults(results: List<ActionResult>): String = json.encodeToString(
        ListSerializer(ActionResultDto.serializer()),
        results.map { ActionResultDto(it.actionId, it.type.name, it.outcome?.name, it.reason) },
    )

    /**
     * The exact text [encodeActionResults] writes for an entry with [outcome], for filtering in SQL.
     * It must follow [ActionResultDto]'s serialized form.
     */
    fun outcomeMarker(outcome: ActionOutcome): String = "\"outcome\":\"${outcome.name}\""

    /** Decode a stored `action_results` column tolerantly (see the mapper's decoding policy). */
    fun decodeActionResults(raw: String): List<ActionResult> = runCatching {
        json.parseToJsonElement(raw).jsonArray.mapNotNull { element -> decodeActionResult(element) }
    }.getOrElse { e ->
        Timber.e(e, "Failed to decode action results")
        emptyList()
    }

    private fun decodeActionResult(element: JsonElement): ActionResult? {
        val dto = runCatching { json.decodeFromJsonElement(ActionResultDto.serializer(), element) }
            .onFailure { e -> Timber.e(e, "Skipping malformed action result") }
            .getOrNull()
        val type = dto?.let { d -> ActionType.entries.firstOrNull { it.name == d.type } }
        if (dto != null && type == null) {
            Timber.e("Skipping action result '${dto.actionId}' with unknown type '${dto.type}'")
        }
        return if (dto != null && type != null) ActionResult(dto.actionId, type, decodeOutcome(dto), dto.reason) else null
    }

    private fun decodeOutcome(dto: ActionResultDto): ActionOutcome? {
        val outcome = dto.outcome?.let { name -> ActionOutcome.entries.firstOrNull { it.name == name } }
        if (dto.outcome != null && outcome == null) {
            Timber.e("Unknown action outcome '${dto.outcome}' for action ${dto.actionId}; recording no outcome")
        }
        return outcome
    }

    /**
     * Convert a RuleExecution domain model to a RuleExecutionEntity.
     *
     * @param domain The domain model
     * @return The database entity
     */
    fun toEntity(domain: RuleExecution): RuleExecutionEntity = RuleExecutionEntity(
        id = domain.id,
        notificationId = domain.notificationId,
        ruleId = domain.ruleId,
        ruleName = domain.ruleName,
        packageName = domain.packageName,
        appName = domain.appName,
        notificationTimestamp = domain.notificationTimestamp,
        notificationUtcOffsetMinutes = domain.notificationUtcOffsetMinutes,
        actionResults = encodeActionResults(domain.actionResults),
        wasDryRun = domain.wasDryRun,
        createdAt = domain.createdAt,
    )

    /**
     * Convert a RuleExecutionEntity to a RuleExecution domain model.
     *
     * @param entity The database entity
     * @param values The execution's extracted field values (empty when the caller does not need them)
     * @return The domain model
     */
    fun toDomain(
        entity: RuleExecutionEntity,
        values: List<ExtractedFieldValueEntity> = emptyList(),
    ): RuleExecution = RuleExecution(
        id = entity.id,
        notificationId = entity.notificationId,
        ruleId = entity.ruleId,
        ruleName = entity.ruleName,
        packageName = entity.packageName,
        appName = entity.appName,
        notificationTimestamp = entity.notificationTimestamp,
        notificationUtcOffsetMinutes = entity.notificationUtcOffsetMinutes,
        extractedValues = ExtractedFieldValueMapper.toDomainList(values),
        actionResults = decodeActionResults(entity.actionResults),
        wasDryRun = entity.wasDryRun,
        createdAt = entity.createdAt,
    )

    /**
     * Convert executions loaded with their values (see `RuleExecutionDao.observeExecutionsForNotification`)
     * to domain models, skipping rows that fail to decode like [toDomainList].
     */
    fun withValuesToDomainList(rows: List<RuleExecutionWithValues>): List<RuleExecution> = rows.mapNotNull { row ->
        runCatching { toDomain(row.execution, row.values) }
            .onFailure { e -> Timber.e(e, "Failed to decode rule execution ${row.execution.id}") }
            .getOrNull()
    }

    /**
     * Convert a list of RuleExecution domain models to entities.
     *
     * @param domains The domain models
     * @return The database entities
     */
    fun toEntityList(domains: List<RuleExecution>): List<RuleExecutionEntity> = domains.map { toEntity(it) }

    /**
     * Convert a list of RuleExecutionEntity to domain models.
     *
     * Rows that fail to decode (e.g. malformed JSON) are logged and skipped rather than
     * failing the entire list/Flow emission.
     *
     * @param entities The database entities
     * @return The domain models
     */
    fun toDomainList(entities: List<RuleExecutionEntity>): List<RuleExecution> = entities.mapNotNull { entity ->
        runCatching { toDomain(entity) }
            .onFailure { e -> Timber.e(e, "Failed to decode rule execution ${entity.id}") }
            .getOrNull()
    }
}
