package dev.gaferneira.notificapp.features.ruleeditor.domain

import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.RuleSummary
import dev.gaferneira.notificapp.domain.model.saveDataFields
import dev.gaferneira.notificapp.domain.model.toSummary
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import java.util.UUID

/**
 * UI model representing a Rule being edited.
 * Groups all Rule-related attributes for cleaner state management.
 */
data class RuleUiModel(
    /** Rule ID - null for new rules */
    val id: String? = null,
    /** Rule name */
    val name: String = "",
    /** Rule description */
    val description: String = "",
    /** Rule category */
    val category: String = "",
    /** Whether the stored rule is switched on. Editing never changes it; ignored for new rules, which start active. */
    val isActive: Boolean = true,
    /** When the stored rule was created - null for new rules */
    val createdAt: Long? = null,
    /**
     * When true, matches are logged but no actions execute. Defaults to false: rules the user
     * builds (from scratch, a notification or a bundled template) act right away. Only rules
     * imported from a file or the clipboard are forced into dry run (untrusted input, see
     * `RuleJsonCodec.withFreshIdentityForImport`).
     */
    val isDryRun: Boolean = false,
    /**
     * When true, after this rule matches and extracts data the source notification's raw text is
     * scrubbed for privacy, keeping only the extracted fields.
     */
    val deleteRawContentAfterExtraction: Boolean = false,
    /** Target app package names (empty = all apps) */
    val targetApps: PersistentList<AppInfo> = persistentListOf(),
    /** When true, [targetApps] is an include-list; when false, an exclude-list. Ignored when empty. */
    val isIncludeMode: Boolean = true,
    /** How [triggers] are combined when matching a notification. Meaningless with fewer than 2 triggers. */
    val conditionLogic: ConditionCombinator = ConditionCombinator.ALL,
    /** List of configured triggers */
    val triggers: PersistentList<RuleCondition> = persistentListOf(),
    /** List of configured actions */
    val actions: PersistentList<RuleAction> = persistentListOf(),
    /** Fields to extract (only for SAVE_DATA action) */
    val fields: PersistentList<RuleField> = persistentListOf(),
) {
    fun toEntity() = Rule(
        id = id ?: UUID.randomUUID().toString(),
        name = name.trim(),
        description = description.takeIf { it.isNotBlank() },
        category = category,
        conditionLogic = conditionLogic,
        conditions = triggers,
        actions = actionsWithFieldsAttached(),
        isActive = id == null || isActive,
        isDryRun = isDryRun,
        deleteRawContentAfterExtraction = deleteRawContentAfterExtraction,
        targetApps = targetApps,
        isIncludeMode = isIncludeMode,
        createdAt = createdAt?.takeIf { id != null } ?: System.currentTimeMillis(),
    )

    /** Plain-language summary of the draft (enabled actions only), built by the shared domain builder. */
    fun toSummary(): RuleSummary = toEntity().toSummary(includeDisabledActions = false)

    /**
     * Attach the draft [fields] to the `SAVE_DATA` action, creating one if the draft has fields
     * but no such action yet. Every other action is passed through untouched.
     */
    private fun actionsWithFieldsAttached(): PersistentList<RuleAction> {
        val hasSaveDataAction = actions.any { it.type == ActionType.SAVE_DATA }
        return when {
            hasSaveDataAction -> actions.map { if (it.type == ActionType.SAVE_DATA) it.copy(fields = fields) else it }.toPersistentList()
            fields.isNotEmpty() -> (actions + RuleAction.createSaveData(id = UUID.randomUUID().toString(), fields = fields)).toPersistentList()
            else -> actions
        }
    }

    companion object {
        /**
         * Creates a [RuleUiModel] from a domain [Rule] for editing in the UI.
         */
        fun fromDomain(rule: Rule): RuleUiModel = RuleUiModel(
            id = rule.id,
            name = rule.name,
            description = rule.description ?: "",
            category = rule.category.orEmpty(),
            isActive = rule.isActive,
            createdAt = rule.createdAt,
            isDryRun = rule.isDryRun,
            deleteRawContentAfterExtraction = rule.deleteRawContentAfterExtraction,
            targetApps = rule.targetApps?.toPersistentList() ?: persistentListOf(),
            isIncludeMode = rule.isIncludeMode,
            conditionLogic = rule.conditionLogic,
            triggers = rule.conditions.toPersistentList(),
            actions = rule.actions.toPersistentList(),
            fields = rule.saveDataFields().toPersistentList(),
        )
    }
}
