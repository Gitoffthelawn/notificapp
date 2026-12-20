package dev.gaferneira.notificapp.core.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import dev.gaferneira.notificapp.core.data.local.entity.RuleActionEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleConditionEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleFieldEntity
import dev.gaferneira.notificapp.core.data.local.entity.RuleTargetAppEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for extraction rules.
 *
 * Provides CRUD operations and queries for rule management.
 */
@Dao
internal interface RuleDao {

    /**
     * Observe all rules as a Flow, ordered by most recently updated first.
     */
    @Query("SELECT * FROM rules ORDER BY updated_at DESC")
    fun observeAll(): Flow<List<RuleEntity>>

    /**
     * Observe a single rule row by ID; emits `null` once the row no longer exists.
     */
    @Query("SELECT * FROM rules WHERE id = :id")
    fun observeById(id: String): Flow<RuleEntity?>

    /**
     * Get all rules.
     */
    @Query("SELECT * FROM rules ORDER BY updated_at DESC")
    suspend fun getAll(): List<RuleEntity>

    /**
     * Get a specific rule by ID.
     */
    @Query("SELECT * FROM rules WHERE id = :id")
    suspend fun getById(id: String): RuleEntity?

    /**
     * Batched form of [getById]; ids without a row are simply absent from the result.
     */
    @Query("SELECT * FROM rules WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<RuleEntity>

    /**
     * Get rules that apply to a specific app package.
     * Mirrors [Rule.appliesToPackage]: global rules, include-mode rules listing this app,
     * and exclude-mode rules NOT listing this app.
     */
    @Query(
        """
        SELECT r.* FROM rules r
        WHERE NOT EXISTS (SELECT 1 FROM rule_target_apps ta WHERE ta.rule_id = r.id)
           OR (r.is_include_mode = 1 AND EXISTS
               (SELECT 1 FROM rule_target_apps ta WHERE ta.rule_id = r.id AND ta.package_name = :packageName))
           OR (r.is_include_mode = 0 AND NOT EXISTS
               (SELECT 1 FROM rule_target_apps ta WHERE ta.rule_id = r.id AND ta.package_name = :packageName))
        ORDER BY r.updated_at DESC
        """,
    )
    suspend fun getRulesForApp(packageName: String): List<RuleEntity>

    /**
     * Get only active rules for a specific app.
     */
    @Query(
        """
        SELECT r.* FROM rules r
        WHERE r.is_active = 1
          AND (
            NOT EXISTS (SELECT 1 FROM rule_target_apps ta WHERE ta.rule_id = r.id)
            OR (r.is_include_mode = 1 AND EXISTS
                (SELECT 1 FROM rule_target_apps ta WHERE ta.rule_id = r.id AND ta.package_name = :packageName))
            OR (r.is_include_mode = 0 AND NOT EXISTS
                (SELECT 1 FROM rule_target_apps ta WHERE ta.rule_id = r.id AND ta.package_name = :packageName))
          )
        ORDER BY r.updated_at DESC
        """,
    )
    suspend fun getActiveRulesForApp(packageName: String): List<RuleEntity>

    /**
     * Insert or update a rule row in place. Never use REPLACE here: it deletes the existing row
     * first, and the FK `ON DELETE CASCADE` on `rule_executions` would wipe the rule's history.
     */
    @Upsert
    suspend fun upsert(rule: RuleEntity)

    /**
     * Insert or update target app associations.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE) // replace-ok: leaf table, no cascade children
    suspend fun insertTargetApps(apps: List<RuleTargetAppEntity>)

    /**
     * Delete all target app associations for a rule.
     */
    @Query("DELETE FROM rule_target_apps WHERE rule_id = :ruleId")
    suspend fun deleteTargetAppsForRule(ruleId: String)

    /**
     * Delete a rule by ID.
     */
    @Query("DELETE FROM rules WHERE id = :id")
    suspend fun delete(id: String)

    /**
     * Toggle rule active state.
     */
    @Query("UPDATE rules SET is_active = NOT is_active WHERE id = :id")
    suspend fun toggleActive(id: String)

    /**
     * Get count of all rules.
     */
    @Query("SELECT COUNT(*) FROM rules")
    suspend fun getCount(): Int

    /**
     * Get count of active rules.
     */
    @Query("SELECT COUNT(*) FROM rules WHERE is_active = 1")
    suspend fun getActiveCount(): Int

    /**
     * Get target apps for a specific rule.
     */
    @Query("SELECT package_name FROM rule_target_apps WHERE rule_id = :ruleId")
    suspend fun getTargetAppsForRule(ruleId: String): List<String>

    /**
     * Batched form of [getTargetAppsForRule] for a set of rules - avoids an N+1 fan-out when
     * assembling multiple rules at once (e.g. [observeAll], [getAll], [getRulesForApp]).
     */
    @Query("SELECT * FROM rule_target_apps WHERE rule_id IN (:ruleIds)")
    suspend fun getTargetAppsForRules(ruleIds: List<String>): List<RuleTargetAppEntity>

    @Transaction
    suspend fun saveRuleWithApps(rule: RuleEntity, apps: List<String>?) {
        upsert(rule)
        deleteTargetAppsForRule(rule.id)
        if (!apps.isNullOrEmpty()) {
            insertTargetApps(
                apps.map { packageName ->
                    RuleTargetAppEntity(rule.id, packageName)
                },
            )
        }
    }

    /**
     * Update only the rule metadata without touching target apps or fields.
     * Use saveRuleWithAppsAndFields if you need to update related data as well.
     */
    @Transaction
    suspend fun updateRule(rule: RuleEntity) {
        upsert(rule)
    }

    // ========== Rule Condition Operations ==========

    /**
     * Get all conditions for a specific rule.
     */
    @Query("SELECT * FROM rule_conditions WHERE rule_id = :ruleId ORDER BY position, id")
    suspend fun getConditionsForRule(ruleId: String): List<RuleConditionEntity>

    /**
     * Batched form of [getConditionsForRule] for a set of rules - avoids an N+1 fan-out when
     * assembling multiple rules at once (e.g. [observeAll], [getAll], [getRulesForApp]).
     */
    @Query("SELECT * FROM rule_conditions WHERE rule_id IN (:ruleIds) ORDER BY position, id")
    suspend fun getConditionsForRules(ruleIds: List<String>): List<RuleConditionEntity>

    /**
     * Get all conditions for a specific rule as a Flow.
     */
    @Query("SELECT * FROM rule_conditions WHERE rule_id = :ruleId ORDER BY position, id")
    fun observeConditionsForRule(ruleId: String): Flow<List<RuleConditionEntity>>

    /**
     * Insert or update conditions in place (no delete, so FK cascades never fire).
     */
    @Upsert
    suspend fun upsertConditions(conditions: List<RuleConditionEntity>)

    /**
     * Delete all conditions for a rule.
     */
    @Query("DELETE FROM rule_conditions WHERE rule_id = :ruleId")
    suspend fun deleteConditionsForRule(ruleId: String)

    /** Delete the rule's conditions whose id is not in [keepIds]. */
    @Query("DELETE FROM rule_conditions WHERE rule_id = :ruleId AND id NOT IN (:keepIds)")
    suspend fun deleteConditionsForRuleExcept(ruleId: String, keepIds: List<String>)

    // ========== Rule Action Operations ==========

    /**
     * Get all actions for a specific rule.
     */
    @Query("SELECT * FROM rule_actions WHERE rule_id = :ruleId ORDER BY position, id")
    suspend fun getActionsForRule(ruleId: String): List<RuleActionEntity>

    /**
     * Batched form of [getActionsForRule] for a set of rules - avoids an N+1 fan-out when
     * assembling multiple rules at once (e.g. [observeAll], [getAll], [getRulesForApp]).
     */
    @Query("SELECT * FROM rule_actions WHERE rule_id IN (:ruleIds) ORDER BY position, id")
    suspend fun getActionsForRules(ruleIds: List<String>): List<RuleActionEntity>

    /**
     * Get all actions for a specific rule as a Flow.
     */
    @Query("SELECT * FROM rule_actions WHERE rule_id = :ruleId ORDER BY position, id")
    fun observeActionsForRule(ruleId: String): Flow<List<RuleActionEntity>>

    /** Stored action configs of the given type, including disabled actions. */
    @Query("SELECT config FROM rule_actions WHERE type = :type")
    suspend fun getActionConfigsByType(type: String): List<String>

    /**
     * Actions of a given [type] (e.g. `CREATE_ALARM`) whose opaque JSON `config` column contains
     * [uri] as a substring, excluding [excludingActionId]. `config` has no indexed field to query
     * against directly, so this `LIKE` narrows the candidate set to near-zero before the caller
     * deserializes the (few) matches to confirm an exact URI match and guard against substring
     * false positives.
     */
    @Query("SELECT * FROM rule_actions WHERE type = :type AND id != :excludingActionId AND config LIKE '%' || :uri || '%'")
    suspend fun getActionsByTypeReferencingUri(type: String, uri: String, excludingActionId: String): List<RuleActionEntity>

    /**
     * Insert or update actions in place (no delete, so FK cascades never fire).
     */
    @Upsert
    suspend fun upsertActions(actions: List<RuleActionEntity>)

    /**
     * Delete all actions for a rule.
     */
    @Query("DELETE FROM rule_actions WHERE rule_id = :ruleId")
    suspend fun deleteActionsForRule(ruleId: String)

    /** Delete the rule's actions whose id is not in [keepIds]; cascades to their `rule_fields`. */
    @Query("DELETE FROM rule_actions WHERE rule_id = :ruleId AND id NOT IN (:keepIds)")
    suspend fun deleteActionsForRuleExcept(ruleId: String, keepIds: List<String>)

    // ========== Rule Field Operations ==========

    /**
     * Get all fields owned by a specific action (the rule's `SAVE_DATA` action, in practice).
     */
    @Query("SELECT * FROM rule_fields WHERE action_id = :actionId ORDER BY position, id")
    suspend fun getFieldsForAction(actionId: String): List<RuleFieldEntity>

    /**
     * Batched form of [getFieldsForAction] for a set of actions - avoids an N+1 fan-out when
     * assembling multiple rules at once (e.g. [observeAll], [getAll], [getRulesForApp]).
     */
    @Query("SELECT * FROM rule_fields WHERE action_id IN (:actionIds) ORDER BY position, id")
    suspend fun getFieldsForActions(actionIds: List<String>): List<RuleFieldEntity>

    /**
     * Insert or update fields in place (no delete, so FK cascades to `extracted_field_values`
     * never fire).
     */
    @Upsert
    suspend fun upsertFields(fields: List<RuleFieldEntity>)

    /**
     * Delete all fields owned by a specific action. Not required for the combined save/delete
     * operations below (their action deletes already cascade to `rule_fields`), but kept for
     * callers that need to clear a single action's fields without touching the rest of the rule.
     */
    @Query("DELETE FROM rule_fields WHERE action_id = :actionId")
    suspend fun deleteFieldsForAction(actionId: String)

    /** Delete fields of any of the rule's actions whose id is not in [keepIds]. */
    @Query(
        """
        DELETE FROM rule_fields
        WHERE action_id IN (SELECT id FROM rule_actions WHERE rule_id = :ruleId)
          AND id NOT IN (:keepIds)
        """,
    )
    suspend fun deleteFieldsForRuleExcept(ruleId: String, keepIds: List<String>)

    /** Delete the rule's target apps whose package is not in [keepPackages]. */
    @Query("DELETE FROM rule_target_apps WHERE rule_id = :ruleId AND package_name NOT IN (:keepPackages)")
    suspend fun deleteTargetAppsForRuleExcept(ruleId: String, keepPackages: List<String>)

    // ========== Combined Operations ==========

    /**
     * Save a rule and its children by diff-sync: rows are upserted in place and only the ids that
     * are no longer present are deleted. A delete-all/reinsert (or `REPLACE`) would cascade through
     * `rule_executions` and `extracted_field_values` and erase the rule's execution history on
     * every edit.
     */
    @Transaction
    suspend fun saveRuleWithRelatedData(
        rule: RuleEntity,
        fields: List<RuleFieldEntity>,
        conditions: List<RuleConditionEntity>,
        actions: List<RuleActionEntity>,
        apps: List<String>?,
    ) {
        upsert(rule)
        deleteConditionsForRuleExcept(rule.id, conditions.map { it.id })
        // Deleting a stale action cascades to its own rule_fields (and their extracted values).
        deleteActionsForRuleExcept(rule.id, actions.map { it.id })
        upsertConditions(conditions)
        upsertActions(actions)
        upsertFields(fields)
        deleteFieldsForRuleExcept(rule.id, fields.map { it.id })
        val packages = apps.orEmpty()
        deleteTargetAppsForRuleExcept(rule.id, packages)
        insertTargetApps(packages.map { RuleTargetAppEntity(rule.id, it) })
    }

    /**
     * Delete a rule and all its related data (cascades to actions -> fields, conditions, and
     * target apps via FK constraints).
     */
    @Transaction
    suspend fun deleteRuleWithRelatedData(ruleId: String) {
        deleteConditionsForRule(ruleId)
        deleteActionsForRule(ruleId)
        deleteTargetAppsForRule(ruleId)
        delete(ruleId)
    }

    /**
     * Delete several rules and their related data in one transaction (same cascade as
     * [deleteRuleWithRelatedData]); chunked to stay under SQLite's bound-variable limit.
     */
    @Transaction
    suspend fun deleteRulesWithRelatedData(ruleIds: Collection<String>) {
        ruleIds.chunked(SQL_ID_CHUNK).forEach { chunk ->
            deleteConditionsForRules(chunk)
            deleteActionsForRules(chunk)
            deleteTargetAppsForRules(chunk)
            deleteByIds(chunk)
        }
    }

    /** Set the active flag of several rules in one transaction (chunked, see [deleteRulesWithRelatedData]). */
    @Transaction
    suspend fun setActiveForRules(ruleIds: Collection<String>, active: Boolean) {
        ruleIds.chunked(SQL_ID_CHUNK).forEach { setActiveForChunk(it, active) }
    }

    @Query("DELETE FROM rule_conditions WHERE rule_id IN (:ruleIds)")
    suspend fun deleteConditionsForRules(ruleIds: List<String>)

    @Query("DELETE FROM rule_actions WHERE rule_id IN (:ruleIds)")
    suspend fun deleteActionsForRules(ruleIds: List<String>)

    @Query("DELETE FROM rule_target_apps WHERE rule_id IN (:ruleIds)")
    suspend fun deleteTargetAppsForRules(ruleIds: List<String>)

    @Query("DELETE FROM rules WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("UPDATE rules SET is_active = :active WHERE id IN (:ids)")
    suspend fun setActiveForChunk(ids: List<String>, active: Boolean)

    /** Number of rules, enabled or not. */
    @Query("SELECT COUNT(*) FROM rules")
    fun observeCount(): Flow<Int>

    /**
     * Enabled rules with no non-dry-run execution at or after [since] (epoch millis) whose last save
     * (the later of creation and last edit) was at or before [settledBefore]: a rule created or edited
     * recently has not had time to match anything yet. [QuietRuleRow.lastSavedAt] lets callers size the quiet span.
     */
    @Query(
        """
        SELECT r.id AS ruleId, r.name AS ruleName, MAX(r.created_at, r.updated_at) AS lastSavedAt FROM rules r
        WHERE r.is_active = 1 AND MAX(r.created_at, r.updated_at) <= :settledBefore AND NOT EXISTS (
            SELECT 1 FROM rule_executions re
            WHERE re.rule_id = r.id AND re.was_dry_run = 0 AND re.created_at >= :since
        )
        ORDER BY r.name ASC, r.id ASC
        """,
    )
    fun observeQuietRulesSince(since: Long, settledBefore: Long): Flow<List<QuietRuleRow>>

    /**
     * Enabled dry-run rules whose last save (the later of creation and last edit) was at or before
     * [savedBefore]. Dry run has no timestamp of its own, so the last save is the closest proxy for "in dry run since".
     */
    @Query(
        """
        SELECT r.id AS ruleId, r.name AS ruleName, MAX(r.created_at, r.updated_at) AS lastSavedAt FROM rules r
        WHERE r.is_active = 1 AND r.is_dry_run = 1 AND MAX(r.created_at, r.updated_at) <= :savedBefore
        ORDER BY r.name ASC, r.id ASC
        """,
    )
    fun observeDryRunRulesSavedBefore(savedBefore: Long): Flow<List<QuietRuleRow>>

    /**
     * One row per (enabled include-mode rule, target app that is not monitored): the app is missing
     * from `selected_apps` or disabled there. [UnmonitoredTargetRow.appName] falls back to the package name.
     */
    @Query(
        """
        SELECT r.id AS ruleId, r.name AS ruleName, t.package_name AS packageName,
               COALESCE(sa.app_name, t.package_name) AS appName
        FROM rules r
        JOIN rule_target_apps t ON t.rule_id = r.id
        LEFT JOIN selected_apps sa ON sa.package_name = t.package_name
        WHERE r.is_active = 1 AND r.is_include_mode = 1 AND (sa.package_name IS NULL OR sa.is_enabled = 0)
        ORDER BY r.name ASC, r.id ASC, appName ASC, t.package_name ASC
        """,
    )
    fun observeUnmonitoredTargets(): Flow<List<UnmonitoredTargetRow>>
}

/** Projection for [RuleDao.observeUnmonitoredTargets]. */
internal data class UnmonitoredTargetRow(val ruleId: String, val ruleName: String, val packageName: String, val appName: String)

/** Projection for [RuleDao.observeQuietRulesSince]: [lastSavedAt] is the later of the rule's creation and last edit. */
internal data class QuietRuleRow(val ruleId: String, val ruleName: String, val lastSavedAt: Long)

/** Max ids per `IN (...)` query; SQLite allows 999 bound variables on older Android versions. */
private const val SQL_ID_CHUNK = 500
