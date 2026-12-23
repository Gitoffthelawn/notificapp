package dev.gaferneira.notificapp.core.data.local.mapper

import dev.gaferneira.notificapp.core.data.local.entity.RuleConditionEntity
import dev.gaferneira.notificapp.core.rulesharing.dto.ConditionDto
import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.NotificationKind
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.ValueComparator
import dev.gaferneira.notificapp.domain.model.ValueDetector
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonPrimitive
import timber.log.Timber
import java.time.DayOfWeek
import java.time.LocalTime

/**
 * Mapper functions for converting between [RuleCondition] domain models and [RuleConditionEntity]
 * database models, via the polymorphic [ConditionDto] payload.  The same [ConditionDto] hierarchy is reused by `RuleWireMapper`
 * for the wire format - see that class's documentation for the accepted storage/wire coupling
 * this introduces.
 *
 * Decoding policy (fail closed): a condition whose payload cannot be decoded (unknown `type`, or an
 * unknown enum/day name or bad time inside it) is NOT dropped - dropping would broaden matching.
 * It decodes to a [RuleCondition.DayOfWeekCondition] with an empty day set, which the domain defines
 * as matching no day, so the rule loads in the list/editor but that condition never matches (under
 * ALL the rule never fires; under ANY the other conditions still decide). Nested unreadable children
 * make the whole top-level payload unreadable. A later save rewrites it as the placeholder.
 */
internal object RuleConditionMapper {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * Convert a [RuleCondition] domain model to a [RuleConditionEntity].
     *
     * @param domain The domain model
     * @param ruleId The parent rule ID for the foreign key
     * @return The database entity
     */
    fun toEntity(domain: RuleCondition, ruleId: String, position: Int = 0): RuleConditionEntity = RuleConditionEntity(
        id = domain.id,
        ruleId = ruleId,
        payload = json.encodeToString(ConditionDto.serializer(), domain.toDto()),
        position = position,
    )

    /**
     * Convert a [RuleConditionEntity] to a [RuleCondition] domain model.
     *
     * @param entity The database entity
     * @return The domain model
     */
    fun toDomain(entity: RuleConditionEntity): RuleCondition = runCatching {
        json.decodeFromString(ConditionDto.serializer(), entity.payload).toDomain()
    }.getOrElse { e ->
        Timber.e(e, "Unreadable condition ${entity.id}; it will never match")
        RuleCondition.DayOfWeekCondition(id = entity.id, days = emptySet())
    }

    /**
     * Convert a list of [RuleCondition] domain models to entities.
     *
     * @param domains The domain models
     * @param ruleId The parent rule ID for all conditions
     * @return The database entities
     */
    fun toEntityList(domains: List<RuleCondition>, ruleId: String): List<RuleConditionEntity> = domains.mapIndexed { index, domain -> toEntity(domain, ruleId, index) }

    /**
     * Convert a list of [RuleConditionEntity] to domain models.
     *
     * @param entities The database entities
     * @return The domain models
     */
    fun toDomainList(entities: List<RuleConditionEntity>): List<RuleCondition> = entities.map { toDomain(it) }

    private fun RuleCondition.toDto(): ConditionDto = when (this) {
        is RuleCondition.ContentMatchCondition -> ConditionDto.ContentMatch(
            id = id,
            condition = condition.name,
            operator = operator.name,
            values = values,
            ignoreCase = ignoreCase,
            negate = negate,
        )
        is RuleCondition.ExtractedValueCondition -> ConditionDto.ExtractedValue(
            id = id,
            fieldId = fieldId,
            comparator = comparator.name,
            value = value,
            negate = negate,
        )
        is RuleCondition.DetectedValueCondition -> ConditionDto.DetectedValue(
            id = id,
            detector = detector.name,
            source = source.name,
            occurrence = occurrence,
            comparator = comparator.name,
            value = value,
            unit = unit,
            negate = negate,
        )
        is RuleCondition.DayOfWeekCondition -> ConditionDto.DayOfWeek(
            id = id,
            days = days.map { it.name },
        )
        is RuleCondition.NotificationKindCondition -> ConditionDto.NotificationKind(
            id = id,
            // Unlike the other enums, stored by wire name: the payload is the same as in a rule file
            kinds = kinds.map { json.encodeToJsonElement(NotificationKind.serializer(), it).jsonPrimitive.content },
        )
        is RuleCondition.TimeRangeCondition -> ConditionDto.TimeRange(
            id = id,
            start = start.toString(),
            end = end.toString(),
        )
        is RuleCondition.Group -> ConditionDto.Group(
            id = id,
            combinator = combinator.name,
            children = children.map { it.toDto() },
        )
    }

    private fun ConditionDto.toDomain(): RuleCondition = when (this) {
        is ConditionDto.ContentMatch -> {
            RuleCondition.ContentMatchCondition(
                id = id,
                condition = MatchingCondition.valueOf(condition),
                operator = MatchingOperator.valueOf(operator),
                values = values,
                ignoreCase = ignoreCase,
                negate = negate,
            )
        }
        is ConditionDto.ExtractedValue -> RuleCondition.ExtractedValueCondition(
            id = id,
            fieldId = fieldId,
            comparator = ValueComparator.valueOf(comparator),
            value = value,
            negate = negate,
        )
        is ConditionDto.DetectedValue -> RuleCondition.DetectedValueCondition(
            id = id,
            detector = ValueDetector.valueOf(detector),
            source = MatchingCondition.valueOf(source),
            occurrence = occurrence,
            comparator = ValueComparator.valueOf(comparator),
            value = value,
            unit = unit,
            negate = negate,
        )
        is ConditionDto.NotificationKind -> RuleCondition.NotificationKindCondition(
            id = id,
            kinds = kinds.map { json.decodeFromJsonElement(NotificationKind.serializer(), JsonPrimitive(it)) }.toSet(),
        )
        is ConditionDto.DayOfWeek -> RuleCondition.DayOfWeekCondition(
            id = id,
            days = days.map { DayOfWeek.valueOf(it) }.toSet(),
        )
        is ConditionDto.TimeRange -> RuleCondition.TimeRangeCondition(
            id = id,
            start = LocalTime.parse(start),
            end = LocalTime.parse(end),
        )
        is ConditionDto.Group -> RuleCondition.Group(
            id = id,
            combinator = ConditionCombinator.fromStorageValue(combinator),
            children = children.map { it.toDomain() }.toImmutableList(),
        )
    }
}
