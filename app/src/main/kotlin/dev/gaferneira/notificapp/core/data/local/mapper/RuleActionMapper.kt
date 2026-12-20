package dev.gaferneira.notificapp.core.data.local.mapper

import dev.gaferneira.notificapp.core.data.local.entity.RuleActionEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleFieldEntity
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.RuleAction
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import timber.log.Timber

/**
 * Mapper functions for converting between RuleAction domain models and RuleActionEntity database models.
 *
 * Decoding policy: an action whose stored `type` is not a known [ActionType] (for example, removed in a
 * later build) is logged and skipped by [toDomainList] so the rule still loads. A later save of that
 * rule will delete the skipped action (diff-sync), same as undecodable fields.
 */
internal object RuleActionMapper {

    /**
     * Convert a RuleAction domain model to a RuleActionEntity.
     *
     * @param domain The domain model
     * @param ruleId The parent rule ID for the foreign key
     * @return The database entity
     */
    private val json = Json { ignoreUnknownKeys = true }

    fun toEntity(domain: RuleAction, ruleId: String, position: Int = 0): RuleActionEntity = RuleActionEntity(
        id = domain.id,
        ruleId = ruleId,
        type = domain.type.name,
        isEnabled = domain.isEnabled,
        config = json.encodeToString(domain.config),
        position = position,
    )

    /** Decodes a stored config, propagating errors for callers that require a complete read. */
    fun decodeConfig(config: String): Map<String, String> = json.decodeFromString(config)

    /**
     * Convert a RuleActionEntity to a RuleAction domain model.
     *
     * @param entity The database entity
     * @param fields Field entities owned by this action (only meaningful for `SAVE_DATA`; ignored otherwise)
     * @return The domain model
     * @throws IllegalArgumentException if the stored type is unknown; list callers use [toDomainList], which skips it
     */
    fun toDomain(entity: RuleActionEntity, fields: List<RuleFieldEntity> = emptyList()): RuleAction = RuleAction(
        id = entity.id,
        type = ActionType.valueOf(entity.type),
        isEnabled = entity.isEnabled,
        config = try {
            decodeConfig(entity.config)
        } catch (e: SerializationException) {
            Timber.d(e, "Failed to deserialize action config for ${entity.id}, using empty map")
            emptyMap()
        },
        fields = if (entity.type == ActionType.SAVE_DATA.name) RuleFieldMapper.toDomainList(fields).toImmutableList() else persistentListOf(),
    )

    /**
     * Convert a list of RuleAction domain models to entities.
     *
     * @param domains The domain models
     * @param ruleId The parent rule ID for all actions
     * @return The database entities
     */
    fun toEntityList(domains: List<RuleAction>, ruleId: String): List<RuleActionEntity> = domains.mapIndexed { index, domain -> toEntity(domain, ruleId, index) }

    /**
     * Convert a list of RuleActionEntity to domain models, attaching each `SAVE_DATA` action's
     * fields from [fieldEntities] (grouped by `action_id`).
     *
     * @param entities The database entities
     * @param fieldEntities All field entities for these actions' rule
     * @return The domain models
     */
    fun toDomainList(entities: List<RuleActionEntity>, fieldEntities: List<RuleFieldEntity> = emptyList()): List<RuleAction> {
        val fieldsByActionId = fieldEntities.groupBy { it.actionId }
        return entities.mapNotNull { entity ->
            if (ActionType.entries.none { it.name == entity.type }) {
                Timber.e("Skipping rule action ${entity.id}: unknown action type '${entity.type}'")
                null
            } else {
                toDomain(entity, fieldsByActionId[entity.id].orEmpty())
            }
        }
    }
}
