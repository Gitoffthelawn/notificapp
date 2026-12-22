package dev.gaferneira.notificapp.core.ui.security

import dev.gaferneira.notificapp.domain.repository.OutboundReviewRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeOutboundReviewRepository
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class OutboundAuthorizationTest {
    private val reviews = FakeOutboundReviewRepository()
    private val failure = IllegalStateException("write failed")
    private val authorization = authorization(reviews)

    @Test
    fun `rules are already marked when the write runs`() = runTest {
        authorization.writeWithPendingReviews(listOf("first", "second")) {
            reviews.pendingIds shouldBe setOf("first", "second")
            Result.success(Unit)
        }.isSuccess shouldBe true

        reviews.pendingIds shouldBe setOf("first", "second")
    }

    @Test
    fun `a failed write undoes the new marks`() = runTest {
        authorization.writeWithPendingReviews(listOf("first", "second")) {
            Result.failure<Unit>(failure)
        }.exceptionOrNull() shouldBe failure

        reviews.pendingIds shouldBe emptySet()
    }

    @Test
    fun `a failed write keeps marks that already existed`() = runTest {
        reviews.markPending("existing").getOrThrow()

        authorization.writeWithPendingReviews(listOf("existing", "new")) {
            Result.failure<Unit>(failure)
        }

        reviews.pendingIds shouldBe setOf("existing")
    }

    @Test
    fun `a marking failure skips the write`() = runTest {
        val failingReviews = object : OutboundReviewRepository by reviews {
            override suspend fun markPending(ruleIds: Collection<String>): Result<Set<String>> = Result.failure(failure)
        }

        authorization(failingReviews).writeWithPendingReviews<Unit>(listOf("first", "fail")) {
            error("Write must not run")
        }.exceptionOrNull() shouldBe failure

        reviews.pendingIds shouldBe emptySet()
    }

    private fun authorization(repository: OutboundReviewRepository) = OutboundAuthorization(mockk(), mockk(), repository, mockk())
}
