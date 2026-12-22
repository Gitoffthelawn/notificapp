package dev.gaferneira.notificapp.testutil.fakes

import dev.gaferneira.notificapp.domain.repository.OutboundReviewRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update

class FakeOutboundReviewRepository : OutboundReviewRepository {
    private val pending = MutableStateFlow(emptySet<String>())
    private val explainerShown = MutableStateFlow(false)

    val pendingIds: Set<String> get() = pending.value

    override fun observePendingRuleIds() = pending

    override suspend fun markPending(ruleIds: Collection<String>): Result<Set<String>> {
        val previous = pending.getAndUpdate { it + ruleIds }
        return Result.success(ruleIds.toSet() - previous)
    }

    override suspend fun clearAll(ruleIds: Collection<String>): Result<Unit> {
        pending.update { it - ruleIds.toSet() }
        return Result.success(Unit)
    }

    override suspend fun postFirstSendAlert(ruleId: String, post: () -> Boolean): Result<Unit> = error("Sending notifications is outside the ViewModel tests")

    override fun observeExplainerShown() = explainerShown

    override suspend fun markExplainerShown(): Result<Unit> {
        explainerShown.value = true
        return Result.success(Unit)
    }
}
