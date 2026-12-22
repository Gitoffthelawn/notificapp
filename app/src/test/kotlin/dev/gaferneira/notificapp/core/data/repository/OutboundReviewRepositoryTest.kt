package dev.gaferneira.notificapp.core.data.repository

import dev.gaferneira.notificapp.core.data.local.dao.RuleDao
import dev.gaferneira.notificapp.testutil.OutboundReviewStoreTestSupport
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class OutboundReviewRepositoryTest : OutboundReviewStoreTestSupport() {
    @Test
    fun `single and bulk deletion clear pending marks for deleted rules only`() = runTest {
        val review = reviewStore()
        val rules = RuleRepositoryImpl(mockk<RuleDao>(relaxUnitFun = true), mockk(), UnconfinedTestDispatcher(testScheduler), review)
        listOf("single", "bulk-1", "bulk-2", "keep").forEach { review.markPending(it).getOrThrow() }

        rules.deleteRule("single").isSuccess shouldBe true
        review.observePendingRuleIds().first() shouldBe setOf("bulk-1", "bulk-2", "keep")

        rules.deleteRules(listOf("bulk-1", "bulk-2")).isSuccess shouldBe true
        review.observePendingRuleIds().first() shouldBe setOf("keep")
    }

    @Test
    fun `a failed rule deletion keeps its review mark`() = runTest {
        val review = reviewStore()
        val dao = mockk<RuleDao>()
        coEvery { dao.deleteRuleWithRelatedData("keep") } throws IllegalStateException()
        val rules = RuleRepositoryImpl(dao, mockk(), UnconfinedTestDispatcher(testScheduler), review)
        review.markPending("keep").getOrThrow()

        rules.deleteRule("keep").isFailure shouldBe true
        review.observePendingRuleIds().first() shouldBe setOf("keep")
    }

    @Test
    fun `a new local date starts with zero sends`() = runTest {
        val store = reviewStore()
        val today = LocalDate.of(2026, 12, 21)

        store.increment(today).isSuccess shouldBe true

        store.count(today).getOrThrow() shouldBe 1
        store.count(today.plusDays(1)).getOrThrow() shouldBe 0
    }

    @Test
    fun `a blocked alert can retry and rearming starts a fresh review`() = runTest {
        val store = reviewStore()
        store.markPending("rule").getOrThrow()
        var attempts = 0

        store.postFirstSendAlert("rule") {
            attempts++
            false
        }.getOrThrow()
        store.postFirstSendAlert("rule") {
            attempts++
            true
        }.getOrThrow()
        store.postFirstSendAlert("rule") {
            attempts++
            true
        }.getOrThrow()
        attempts shouldBe 2

        store.clear("rule").getOrThrow()
        store.markPending("rule").getOrThrow()
        store.postFirstSendAlert("rule") {
            attempts++
            true
        }.getOrThrow()
        attempts shouldBe 3
    }

    @Test
    fun `explainer is unseen until marked`() = runTest {
        val store = reviewStore()

        store.observeExplainerShown().first() shouldBe false
        store.markExplainerShown().isSuccess shouldBe true
        store.observeExplainerShown().first() shouldBe true
    }

    @Test
    fun `increment keeps counts for the given date and future dates only`() = runTest {
        val store = reviewStore()
        val date = LocalDate.of(2026, 12, 21)
        store.increment(date.plusDays(2)).getOrThrow()
        store.increment(date.minusDays(1)).getOrThrow()
        store.markPending("rule").getOrThrow()

        store.increment(date).getOrThrow()
        store.increment(date).getOrThrow()

        store.count(date.minusDays(1)).getOrThrow() shouldBe 0
        store.count(date).getOrThrow() shouldBe 2
        store.count(date.plusDays(2)).getOrThrow() shouldBe 1
        store.observePendingRuleIds().first() shouldBe setOf("rule")
    }
}
