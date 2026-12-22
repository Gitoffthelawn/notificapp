package dev.gaferneira.notificapp.domain.repository

import kotlinx.coroutines.flow.Flow

/** Device-local review state. An absent rule ID is already reviewed. */
interface OutboundReviewRepository {
    fun observePendingRuleIds(): Flow<Set<String>>
    suspend fun markPending(ruleId: String): Result<Unit> = markPending(listOf(ruleId)).map { Unit }

    /** Marks all IDs in one update and returns the IDs that were not already pending. */
    suspend fun markPending(ruleIds: Collection<String>): Result<Set<String>>
    suspend fun clear(ruleId: String): Result<Unit> = clearAll(setOf(ruleId))
    suspend fun clearAll(ruleIds: Collection<String>): Result<Unit>

    /**
     * Invokes [post] only for a pending rule with no posted alert. The callback returns true if the
     * alert was posted. The check, callback and mark are serialized against other review updates.
     */
    suspend fun postFirstSendAlert(ruleId: String, post: () -> Boolean): Result<Unit>

    fun observeExplainerShown(): Flow<Boolean>
    suspend fun markExplainerShown(): Result<Unit>
}
