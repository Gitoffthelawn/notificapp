package dev.gaferneira.notificapp.features.ruletemplates.domain

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class TemplateSearchTest {

    private val fields = listOf("Bank payment tracker", "Saves the amount", "Finance", "money card")

    @Test
    fun `a blank query matches`() {
        matchesQuery("   ", fields) shouldBe true
    }

    @Test
    fun `matching ignores case`() {
        matchesQuery("BANK", fields) shouldBe true
    }

    @Test
    fun `every word must appear, in any field`() {
        matchesQuery("  bank   money finance amount ", fields) shouldBe true
        matchesQuery("bank parcel", fields) shouldBe false
    }

    @Test
    fun `a word does not match across two fields`() {
        matchesQuery("trackersaves", fields) shouldBe false
    }
}
