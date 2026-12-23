package dev.gaferneira.notificapp.features.ruletemplates.domain

import dev.gaferneira.notificapp.core.extraction.RuleEngine
import dev.gaferneira.notificapp.core.rulesharing.RuleTemplateInfo
import dev.gaferneira.notificapp.core.rulesharing.TemplateGoal
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.testutil.createTestNotification
import dev.gaferneira.notificapp.testutil.createTestRule
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneOffset

class TemplateRankerTest {

    private val ranker = TemplateRanker(RuleEngine())

    // 2026-11-19 is a Thursday.
    private val now = LocalDateTime.of(2026, 11, 19, 12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val thursdayNoon = now
    private val fridayNoon = now + DAY_MS

    private fun info(id: String, name: String = id) = RuleTemplateInfo(
        assetFileName = "$id.json",
        name = name,
        description = "",
        category = "Test",
        nameRes = 0,
        descriptionRes = 0,
        categoryRes = 0,
        goal = TemplateGoal.QUIET,
        keywordsRes = 0,
    )

    private fun containing(word: String) = createTestRule(
        conditions = listOf(
            RuleCondition.ContentMatchCondition(
                id = "c-$word",
                condition = MatchingCondition.TEXT_CONTENT,
                operator = MatchingOperator.CONTAINS,
                values = listOf(word),
            ),
        ),
    )

    private fun candidate(id: String, rule: Rule?, localizedName: String? = null, name: String = id) = TemplateCandidate(info(id, name), rule, localizedName)

    private fun notification(content: String, timestamp: Long = now - 1000, id: String = content + timestamp) = createTestNotification(id = id, content = content, timestamp = timestamp)

    private fun List<dev.gaferneira.notificapp.features.ruletemplates.contract.RuleTemplateItem>.ids() = map { it.info.assetFileName.removeSuffix(".json") }

    @Test
    fun `the bundled bank template gets no evidence from a download progress notification`() {
        // Given: the real bank template and a bare-number download notification next to a real payment
        val json = checkNotNull(javaClass.classLoader?.getResourceAsStream("rules/bank-payment-tracker.json")).bufferedReader().use { it.readText() }
        val bank = dev.gaferneira.notificapp.core.rulesharing.RuleJsonCodec.decode(json).getOrThrow().single().rule
        val candidates = listOf(candidate("bank-payment-tracker", bank))

        // When
        val download = ranker.rank(candidates, listOf(createTestNotification(id = "d", title = "Downloading update", content = "42 MB of 120 MB", timestamp = now - 1000)), emptyList(), now)
        val payment = ranker.rank(candidates, listOf(createTestNotification(id = "p", title = "Card alert", content = "You paid \$42.00 at Store", timestamp = now - 1000)), emptyList(), now)

        // Then
        download.single().matchCount shouldBe 0
        payment.single().matchCount shouldBe 1
    }

    @Test
    fun `templates with more matches in recent history rank first`() {
        // Given: "bank" matches twice, "parcel" three times
        val candidates = listOf(candidate("bank", containing("bank")), candidate("parcel", containing("parcel")))
        val history = listOf(notification("bank 1"), notification("bank 2"), notification("parcel 1"), notification("parcel 2"), notification("parcel 3"))

        // When
        val ranked = ranker.rank(candidates, history, emptyList(), now)

        // Then: highest evidence first, with the counts exposed
        ranked.ids() shouldContainExactly listOf("parcel", "bank")
        ranked.map { it.matchCount } shouldContainExactly listOf(3, 2)
    }

    @Test
    fun `ties and templates without evidence keep curated order`() {
        // Given: b and c tie with one match, a and d match nothing
        val candidates = listOf(
            candidate("a", containing("alpha")),
            candidate("b", containing("beta")),
            candidate("c", containing("gamma")),
            candidate("d", containing("delta")),
        )
        val history = listOf(notification("beta"), notification("gamma"))

        // When
        val ranked = ranker.rank(candidates, history, emptyList(), now)

        // Then
        ranked.ids() shouldContainExactly listOf("b", "c", "a", "d")
    }

    @Test
    fun `with no history the order is exactly the curated order`() {
        val candidates = listOf(candidate("a", containing("x")), candidate("b", containing("y")), candidate("c", containing("z")))

        val ranked = ranker.rank(candidates, emptyList(), emptyList(), now)

        ranked.ids() shouldContainExactly listOf("a", "b", "c")
        ranked.map { it.matchCount } shouldContainExactly listOf(0, 0, 0)
    }

    @Test
    fun `a template without conditions gets no evidence and does not jump to the top`() {
        // Given: a match-everything template listed before one with real evidence
        val candidates = listOf(candidate("everything", createTestRule(conditions = emptyList())), candidate("bank", containing("bank")))

        // When
        val ranked = ranker.rank(candidates, listOf(notification("bank 1")), emptyList(), now)

        // Then
        ranked.ids() shouldContainExactly listOf("bank", "everything")
        ranked.last().matchCount shouldBe null
    }

    @Test
    fun `a template that only checks the schedule gets no evidence`() {
        // Given: a day-only template, which would match anything captured on that day
        val thursday = createTestRule(conditions = listOf(RuleCondition.DayOfWeekCondition(id = "d", days = setOf(DayOfWeek.THURSDAY))))
        val candidates = listOf(candidate("schedule", thursday), candidate("bank", containing("bank")))

        // When
        val ranked = ranker.rank(candidates, listOf(notification("bank 1")), emptyList(), now, ZoneOffset.UTC)

        // Then
        ranked.ids() shouldContainExactly listOf("bank", "schedule")
        ranked.last().matchCount shouldBe null
    }

    @Test
    fun `a template whose rule could not be decoded has no evidence`() {
        val ranked = ranker.rank(listOf(candidate("broken", null)), listOf(notification("x")), emptyList(), now)

        ranked.single().matchCount shouldBe null
    }

    @Test
    fun `added templates sink to the end keeping their relative order`() {
        // Given: the user already has rules named like a and b (English / localized, trimmed, any case)
        val candidates = listOf(
            candidate("a", containing("alpha"), name = "Alpha rule"),
            candidate("b", containing("beta"), localizedName = "Regla beta"),
            candidate("c", containing("gamma")),
            candidate("d", containing("delta")),
        )
        val userRules = listOf(createTestRule(id = "1", name = "  alpha RULE "), createTestRule(id = "2", name = "regla beta"))
        val history = listOf(notification("alpha"), notification("alpha 2"), notification("delta"))

        // When
        val ranked = ranker.rank(candidates, history, userRules, now)

        // Then: even a template with the strongest evidence moves down once added
        ranked.ids() shouldContainExactly listOf("d", "c", "a", "b")
        ranked.map { it.isAdded } shouldContainExactly listOf(false, false, true, true)
    }

    @Test
    fun `day-of-week conditions are evaluated at the notification's captured time`() {
        // Given: a Friday-only text template and one notification captured on Thursday, one on Friday
        val friday = createTestRule(conditions = containing("sale").conditions + RuleCondition.DayOfWeekCondition(id = "d", days = setOf(DayOfWeek.FRIDAY)))
        val history = listOf(notification("sale", thursdayNoon - 1000, "thu"), notification("sale", fridayNoon - 1000, "fri"))

        // When: ranked as of the day after both were captured (wall-clock now is irrelevant)
        val ranked = ranker.rank(listOf(candidate("friday", friday)), history, emptyList(), fridayNoon, ZoneOffset.UTC)

        // Then: only the Friday notification counts
        ranked.single().matchCount shouldBe 1
    }

    @Test
    fun `notifications older than the window are ignored`() {
        val old = notification("bank", timestamp = now - TemplateRanker.NOTIFICATION_WINDOW_MS - DAY_MS)

        val ranked = ranker.rank(listOf(candidate("bank", containing("bank"))), listOf(old), emptyList(), now)

        ranked.single().matchCount shouldBe 0
    }

    private companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
