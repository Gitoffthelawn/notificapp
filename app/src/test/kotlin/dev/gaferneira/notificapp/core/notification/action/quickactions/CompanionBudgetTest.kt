package dev.gaferneira.notificapp.core.notification.action.quickactions

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class CompanionBudgetTest {
    @Test
    fun `a new companion under budget evicts nothing`() {
        val active = (1..39).map { ActiveCompanion("source-$it", it.toLong()) }

        CompanionBudget.tagsToEvict(active, "new") shouldBe emptyList()
    }

    @Test
    fun `a new companion at budget evicts only the oldest`() {
        val active = (40 downTo 1).map { ActiveCompanion("source-$it", it.toLong()) }

        CompanionBudget.tagsToEvict(active, "new") shouldBe listOf("source-1")
    }

    @Test
    fun `replacing an active companion at budget evicts nothing`() {
        val active = (1..40).map { ActiveCompanion("source-$it", it.toLong()) }

        CompanionBudget.tagsToEvict(active, "source-40") shouldBe emptyList()
    }

    @Test
    fun `a new companion above budget evicts enough oldest companions to reach budget`() {
        val active = listOf(ActiveCompanion("newest", 3), ActiveCompanion("oldest", 1), ActiveCompanion("middle", 2))

        CompanionBudget.tagsToEvict(active, "new", max = 2) shouldBe listOf("oldest", "middle")
    }

    @Test
    fun `companions with the same post time are evicted in tag order`() {
        val active = listOf(ActiveCompanion("b", 1), ActiveCompanion("a", 1))

        CompanionBudget.tagsToEvict(active, "new", max = 2) shouldBe listOf("a")
        CompanionBudget.tagsToEvict(active.reversed(), "new", max = 2) shouldBe listOf("a")
    }
}
