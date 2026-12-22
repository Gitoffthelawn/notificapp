package dev.gaferneira.notificapp.testutil.fakes

import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.appliesToPackage
import dev.gaferneira.notificapp.domain.repository.RuleRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Deterministic in-memory [RuleRepository] fake for VM tests, backed by a [MutableStateFlow] so
 * writes are immediately visible to [observeAllRules] collectors - unlike a dynamic mock returning
 * a snapshot flow, this lets tests assert "the observed stream reflects a write" behavior.
 *
 * [saveError] is an opt-in failure injection hook: set it before an operation to make the next
 * mutating call return `Result.failure(saveError)` instead of succeeding.
 */
class FakeRuleRepository(initial: List<Rule> = emptyList()) : RuleRepository {

    private val rules = MutableStateFlow(initial)

    var saveError: Throwable? = null

    fun currentRules(): List<Rule> = rules.value

    fun setRules(newRules: List<Rule>) {
        rules.value = newRules
    }

    override fun observeAllRules(): Flow<List<Rule>> = rules.asStateFlow()

    override fun observeRule(id: String): Flow<Rule?> = rules.map { list -> list.find { it.id == id } }

    var getAllRulesError: Throwable? = null

    override suspend fun getAllRules(): Result<List<Rule>> = getAllRulesError?.let { Result.failure(it) } ?: Result.success(rules.value)

    override suspend fun getRule(id: String): Result<Rule?> = Result.success(rules.value.find { it.id == id })

    /** Number of [getRules] calls, to assert batching. */
    var getRulesCallCount: Int = 0
        private set

    /** Opt-in failure injection for [getRules]. */
    var getRulesError: Throwable? = null

    override suspend fun getRules(ids: Collection<String>): Result<List<Rule>> {
        getRulesCallCount++
        getRulesError?.let { return Result.failure(it) }
        return Result.success(rules.value.filter { it.id in ids })
    }

    /** Opt-in failure injection for [getRulesForApp]. */
    var rulesForAppError: Throwable? = null

    override suspend fun getRulesForApp(packageName: String): Result<List<Rule>> = rulesForAppError?.let { Result.failure(it) } ?: Result.success(
        rules.value.filter { rule -> rule.appliesToPackage(packageName) },
    )

    override suspend fun saveRule(rule: Rule): Result<Unit> {
        saveError?.let { return Result.failure(it) }
        rules.update { list -> list.filterNot { it.id == rule.id } + rule }
        return Result.success(Unit)
    }

    override suspend fun updateRule(rule: Rule): Result<Unit> {
        saveError?.let { return Result.failure(it) }
        rules.update { list -> list.map { if (it.id == rule.id) rule else it } }
        return Result.success(Unit)
    }

    override suspend fun deleteRule(id: String): Result<Unit> {
        rules.update { list -> list.filterNot { it.id == id } }
        return Result.success(Unit)
    }

    /** Opt-in failure injection for [deleteRules] and [setRulesActive]; nothing is changed when set. */
    var bulkError: Throwable? = null

    override suspend fun deleteRules(ids: Collection<String>): Result<Unit> {
        bulkError?.let { return Result.failure(it) }
        rules.update { list -> list.filterNot { it.id in ids } }
        return Result.success(Unit)
    }

    override suspend fun setRulesActive(ids: Collection<String>, active: Boolean): Result<Unit> {
        bulkError?.let { return Result.failure(it) }
        rules.update { list -> list.map { if (it.id in ids) it.copy(isActive = active) else it } }
        return Result.success(Unit)
    }

    override suspend fun toggleRuleActive(id: String): Result<Unit> {
        rules.update { list -> list.map { if (it.id == id) it.copy(isActive = !it.isActive) else it } }
        return Result.success(Unit)
    }

    override suspend fun getRuleCount(): Result<Int> = Result.success(rules.value.size)

    override suspend fun getActiveRuleCount(): Result<Int> = Result.success(rules.value.count { it.isActive })

    override suspend fun isImageUriReferencedByOtherAlarmAction(uri: String, excludingActionId: String): Result<Boolean> = Result.success(false)
}
