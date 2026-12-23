package dev.gaferneira.notificapp.core.extraction

import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.NotificationKind
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.ValueComparator
import dev.gaferneira.notificapp.domain.model.ValueDetector
import dev.gaferneira.notificapp.testutil.createTestCondition
import dev.gaferneira.notificapp.testutil.createTestDayOfWeekCondition
import dev.gaferneira.notificapp.testutil.createTestGroupCondition
import dev.gaferneira.notificapp.testutil.createTestNotification
import dev.gaferneira.notificapp.testutil.createTestTimeRangeCondition
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

class RuleMatcherExplainTest {

    private val now = LocalDateTime.of(2026, 7, 6, 12, 30, 45) // a Monday
    private val notification = createTestNotification(title = "Pago recibido", content = "Total 612.40 EUR")

    private fun explain(
        vararg conditions: RuleCondition,
        combinator: ConditionCombinator = ConditionCombinator.ALL,
        extracted: Map<String, ExtractedValue> = emptyMap(),
    ) = RuleMatcher.explain(notification, conditions.toList(), now, combinator, extracted)

    private fun title(value: String, negate: Boolean = false, id: String = "t-$value") = createTestCondition(id = id, condition = MatchingCondition.TITLE, value = value, negate = negate)

    private fun leaf(trace: ConditionsTrace, index: Int = 0) = trace.children[index].shouldBeInstanceOf<ConditionTrace.Leaf>()

    // region Leaf conditions

    @Test
    fun `content condition passing reports the observed field text`() {
        val trace = explain(title("Pago"))

        trace.outcome shouldBe TraceOutcome.PASSED
        leaf(trace).outcome shouldBe TraceOutcome.PASSED
        leaf(trace).observed shouldBe Observed.Text(MatchingCondition.TITLE, "Pago recibido")
    }

    @Test
    fun `content condition failing reports what the notification actually had`() {
        val trace = explain(title("Payment"))

        trace.outcome shouldBe TraceOutcome.FAILED
        leaf(trace).outcome shouldBe TraceOutcome.FAILED
        leaf(trace).observed shouldBe Observed.Text(MatchingCondition.TITLE, "Pago recibido")
    }

    @Test
    fun `content condition on a missing field observes null`() {
        val trace = RuleMatcher.explain(createTestNotification(title = null), listOf(title("x")), now)

        leaf(trace).observed shouldBe Observed.Text(MatchingCondition.TITLE, null)
        leaf(trace).outcome shouldBe TraceOutcome.FAILED
    }

    @Test
    fun `negated content condition passes when the text is absent`() {
        val trace = explain(title("Payment", negate = true))

        leaf(trace).outcome shouldBe TraceOutcome.PASSED
    }

    @Test
    fun `title or content condition observes both texts`() {
        val condition = createTestCondition(condition = MatchingCondition.TITLE_OR_CONTENT, value = "612")

        val trace = explain(condition)

        leaf(trace).outcome shouldBe TraceOutcome.PASSED
        leaf(trace).observed shouldBe Observed.TitleOrContent("Pago recibido", "Total 612.40 EUR")
    }

    @Test
    fun `app name and package conditions observe their own property`() {
        val app = createTestCondition(condition = MatchingCondition.APP_NAME, value = "nope")
        val pkg = createTestCondition(condition = MatchingCondition.PACKAGE_NAME, value = "com.test")

        val trace = explain(app, pkg, combinator = ConditionCombinator.ANY)

        leaf(trace, 0).observed shouldBe Observed.Text(MatchingCondition.APP_NAME, "Test App")
        leaf(trace, 0).outcome shouldBe TraceOutcome.FAILED
        leaf(trace, 1).observed shouldBe Observed.Text(MatchingCondition.PACKAGE_NAME, "com.test.app")
        leaf(trace, 1).outcome shouldBe TraceOutcome.PASSED
    }

    @Test
    fun `invalid regex fails closed even when negated and is surfaced`() {
        val condition = createTestCondition(
            condition = MatchingCondition.TITLE,
            operator = MatchingOperator.REGEX_MATCH,
            value = "([unclosed",
            negate = true,
        )

        val trace = explain(condition)

        trace.outcome shouldBe TraceOutcome.FAILED
        val observed = leaf(trace).observed.shouldBeInstanceOf<Observed.InvalidPattern>()
        observed.pattern shouldBe "([unclosed"
    }

    @Test
    fun `unsupported regex syntax is surfaced as an invalid pattern`() {
        val condition = createTestCondition(
            condition = MatchingCondition.TITLE,
            operator = MatchingOperator.REGEX_MATCH,
            value = "(?=Pago)Pago",
        )

        leaf(explain(condition)).observed.shouldBeInstanceOf<Observed.InvalidPattern>()
    }

    @Test
    fun `valid regex that does not match keeps the observed text`() {
        val condition = createTestCondition(
            condition = MatchingCondition.TITLE,
            operator = MatchingOperator.REGEX_MATCH,
            value = "^Payment$",
        )

        leaf(explain(condition)).observed shouldBe Observed.Text(MatchingCondition.TITLE, "Pago recibido")
    }

    @Test
    fun `day of week condition observes the actual day`() {
        val pass = explain(createTestDayOfWeekCondition(days = setOf(DayOfWeek.MONDAY)))
        val fail = explain(createTestDayOfWeekCondition(days = setOf(DayOfWeek.FRIDAY)))

        leaf(pass).outcome shouldBe TraceOutcome.PASSED
        leaf(fail).outcome shouldBe TraceOutcome.FAILED
        leaf(fail).observed shouldBe Observed.DayOfWeek(DayOfWeek.MONDAY)
    }

    @Test
    fun `time range condition observes the minute-truncated time`() {
        val pass = explain(createTestTimeRangeCondition(start = LocalTime.of(12, 0), end = LocalTime.of(13, 0)))
        val fail = explain(createTestTimeRangeCondition(start = LocalTime.of(1, 0), end = LocalTime.of(2, 0)))

        leaf(pass).outcome shouldBe TraceOutcome.PASSED
        leaf(fail).outcome shouldBe TraceOutcome.FAILED
        leaf(fail).observed shouldBe Observed.Time(LocalTime.of(12, 30))
    }

    @Test
    fun `extracted value condition observes the typed value`() {
        val condition = RuleCondition.ExtractedValueCondition("e1", "amount", ValueComparator.GREATER_THAN, "500")
        val value = ExtractedValue(RuleField.FieldType.NUMBER, "612.40", number = 612.4)

        val pass = explain(condition, extracted = mapOf("amount" to value))
        val missing = explain(condition)

        leaf(pass).outcome shouldBe TraceOutcome.PASSED
        leaf(pass).observed shouldBe Observed.Extracted("amount", value)
        leaf(missing).outcome shouldBe TraceOutcome.FAILED
        leaf(missing).observed shouldBe Observed.Extracted("amount", null)
    }

    @Test
    fun `extracted value condition failing on the operand reports the observed value`() {
        val condition = RuleCondition.ExtractedValueCondition("e1", "amount", ValueComparator.GREATER_THAN, "1000")
        val value = ExtractedValue(RuleField.FieldType.NUMBER, "612.40", number = 612.4)

        val trace = explain(condition, extracted = mapOf("amount" to value))

        leaf(trace).outcome shouldBe TraceOutcome.FAILED
        leaf(trace).observed shouldBe Observed.Extracted("amount", value)
    }

    @Test
    fun `detected value condition exposes the inspection lazily`() {
        val condition = RuleCondition.DetectedValueCondition(
            id = "d1",
            detector = ValueDetector.AMOUNT,
            comparator = ValueComparator.GREATER_THAN,
            value = "500",
        )

        val trace = explain(condition)

        leaf(trace).outcome shouldBe TraceOutcome.PASSED
        val observed = leaf(trace).observed.shouldBeInstanceOf<Observed.Detected>()
        observed.inspection shouldBe RuleEngine().inspectDetectedValue(notification, condition)
        observed.inspection.reading?.number shouldBe 612.40
    }

    @Test
    fun `detected value condition failing keeps the reading that was compared`() {
        val condition = RuleCondition.DetectedValueCondition(
            id = "d1",
            detector = ValueDetector.AMOUNT,
            comparator = ValueComparator.GREATER_THAN,
            value = "1000",
        )

        val trace = explain(condition)

        leaf(trace).outcome shouldBe TraceOutcome.FAILED
        leaf(trace).observed.shouldBeInstanceOf<Observed.Detected>().inspection.reading?.number shouldBe 612.40
    }

    // endregion

    // region Combinators and short-circuit

    @Test
    fun `empty list passes as a global rule`() {
        val trace = explain()

        trace.outcome shouldBe TraceOutcome.PASSED
        trace.children shouldBe emptyList()
    }

    @Test
    fun `empty list passes under ANY too`() {
        explain(combinator = ConditionCombinator.ANY).outcome shouldBe TraceOutcome.PASSED
    }

    @Test
    fun `ALL short-circuits on the first failure and marks the rest not evaluated`() {
        val trace = explain(title("Pago"), title("Payment"), title("recibido"), title("zzz"))

        trace.combinator shouldBe ConditionCombinator.ALL
        trace.outcome shouldBe TraceOutcome.FAILED
        trace.children.map { it.outcome } shouldBe listOf(
            TraceOutcome.PASSED,
            TraceOutcome.FAILED,
            TraceOutcome.NOT_EVALUATED,
            TraceOutcome.NOT_EVALUATED,
        )
        leaf(trace, 2).observed shouldBe null
        leaf(trace, 2).condition.id shouldBe "t-recibido"
    }

    @Test
    fun `ALL with every condition passing evaluates all of them`() {
        val trace = explain(title("Pago"), title("recibido"))

        trace.outcome shouldBe TraceOutcome.PASSED
        trace.children.map { it.outcome } shouldBe listOf(TraceOutcome.PASSED, TraceOutcome.PASSED)
    }

    @Test
    fun `ANY short-circuits on the first pass and marks the rest not evaluated`() {
        val trace = explain(title("nope"), title("Pago"), title("recibido"), combinator = ConditionCombinator.ANY)

        trace.outcome shouldBe TraceOutcome.PASSED
        trace.children.map { it.outcome } shouldBe listOf(
            TraceOutcome.FAILED,
            TraceOutcome.PASSED,
            TraceOutcome.NOT_EVALUATED,
        )
    }

    @Test
    fun `ANY with no passing condition fails and evaluates all of them`() {
        val trace = explain(title("xx"), title("yy"), combinator = ConditionCombinator.ANY)

        trace.outcome shouldBe TraceOutcome.FAILED
        trace.children.map { it.outcome } shouldBe listOf(TraceOutcome.FAILED, TraceOutcome.FAILED)
    }

    // endregion

    // region Groups

    @Test
    fun `nested group is traced recursively with its own combinator`() {
        val group = createTestGroupCondition(
            id = "g",
            combinator = ConditionCombinator.ANY,
            children = listOf(title("nope"), title("Pago")),
        )

        val trace = explain(group, title("recibido"))

        trace.outcome shouldBe TraceOutcome.PASSED
        val node = trace.children[0].shouldBeInstanceOf<ConditionTrace.Group>()
        node.combinator shouldBe ConditionCombinator.ANY
        node.outcome shouldBe TraceOutcome.PASSED
        node.children.map { it.outcome } shouldBe listOf(TraceOutcome.FAILED, TraceOutcome.PASSED)
    }

    @Test
    fun `failing group short-circuits ALL and skipped group children are not evaluated`() {
        val failing = createTestGroupCondition(id = "g1", children = listOf(title("nope")))
        val skipped = createTestGroupCondition(
            id = "g2",
            children = listOf(title("a"), createTestGroupCondition(id = "g3", children = listOf(title("b")))),
        )

        val trace = explain(failing, skipped)

        trace.outcome shouldBe TraceOutcome.FAILED
        val skippedNode = trace.children[1].shouldBeInstanceOf<ConditionTrace.Group>()
        skippedNode.outcome shouldBe TraceOutcome.NOT_EVALUATED
        skippedNode.children[0].outcome shouldBe TraceOutcome.NOT_EVALUATED
        val inner = skippedNode.children[1].shouldBeInstanceOf<ConditionTrace.Group>()
        inner.outcome shouldBe TraceOutcome.NOT_EVALUATED
        inner.children.single().outcome shouldBe TraceOutcome.NOT_EVALUATED
    }

    @Test
    fun `empty group fails closed`() {
        val trace = explain(createTestGroupCondition(id = "g", children = emptyList()))

        trace.outcome shouldBe TraceOutcome.FAILED
        val node = trace.children.single().shouldBeInstanceOf<ConditionTrace.Group>()
        node.outcome shouldBe TraceOutcome.FAILED
        node.children shouldBe emptyList()
    }

    // endregion

    // region Parity with matches

    @Test
    fun `matches agrees with explain outcome`() {
        val cases = listOf(
            emptyList(),
            listOf(title("Pago")),
            listOf(title("Payment")),
            listOf(title("Pago"), title("Payment")),
            listOf(createTestGroupCondition(children = emptyList())),
            listOf(createTestGroupCondition(combinator = ConditionCombinator.ANY, children = listOf(title("x"), title("Pago")))),
        )
        for (combinator in ConditionCombinator.entries) {
            for (conditions in cases) {
                RuleMatcher.matches(notification, conditions, now, combinator) shouldBe
                    (RuleMatcher.explain(notification, conditions, now, combinator).outcome == TraceOutcome.PASSED)
            }
        }
    }

    // endregion

    @Test
    fun `a kind condition reports the declared kind, or that none was saved`() {
        val condition = RuleCondition.NotificationKindCondition(id = "k", kinds = setOf(NotificationKind.MESSAGE))

        listOf("promo" to NotificationKind.PROMOTION, null to null).forEach { (category, kind) ->
            val trace = RuleMatcher.explain(createTestNotification(category = category), listOf(condition), LocalDateTime.of(2026, 7, 6, 12, 0))

            val leaf = trace.children.single() as ConditionTrace.Leaf
            leaf.outcome shouldBe TraceOutcome.FAILED
            leaf.observed shouldBe Observed.Kind(kind)
        }
    }
}
