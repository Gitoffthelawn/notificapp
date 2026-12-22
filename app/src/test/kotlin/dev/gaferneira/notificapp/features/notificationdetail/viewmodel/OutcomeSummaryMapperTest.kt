package dev.gaferneira.notificapp.features.notificationdetail.viewmodel

import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.RuleExecution
import dev.gaferneira.notificapp.domain.model.RuleField.FieldType
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.ActionResultChip
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.ExecutionWithDetails
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.ExtractedFieldDisplay
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.SavedField
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.SavedValue
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.TriggeredActionDisplay
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class OutcomeSummaryMapperTest {

    private fun details(
        ruleName: String,
        dryRun: Boolean = false,
        actions: List<Pair<ActionType, ActionOutcome?>> = emptyList(),
        fields: List<Pair<String, String>> = emptyList(),
    ) = ExecutionWithDetails(
        execution = RuleExecution(id = "e-$ruleName", notificationId = "n", ruleId = "r-$ruleName", ruleName = ruleName, wasDryRun = dryRun),
        ruleId = "r-$ruleName",
        ruleName = ruleName,
        extractedFields = fields.map { (name, value) -> ExtractedFieldDisplay("id-$name", name, FieldType.STRING, value) },
        triggeredActions = actions.mapIndexed { i, (type, outcome) -> TriggeredActionDisplay("a$i", type, outcome) },
    )

    @Test
    fun `a successful open request is recorded even if another attempt failed`() {
        val summary = summarizeOutcome(
            listOf(
                details("A", actions = listOf(ActionType.OPEN_NOTIFICATION to ActionOutcome.SUCCESS)),
                details("B", actions = listOf(ActionType.OPEN_NOTIFICATION to ActionOutcome.FAILED)),
            ),
        )

        summary.openNotificationRequested shouldBe true
        summary.actions shouldBe listOf(ActionResultChip(ActionType.OPEN_NOTIFICATION, ActionOutcome.FAILED))
    }

    @Test
    fun `opening two different apps gives one chip per app and the requested note`() {
        val first = details("A", actions = listOf(ActionType.OPEN_APP to ActionOutcome.SUCCESS))
        val second = details("B", actions = listOf(ActionType.OPEN_APP to ActionOutcome.SKIPPED))

        val summary = summarizeOutcome(
            listOf(
                first.copy(triggeredActions = first.triggeredActions.map { it.copy(appName = "Maps") }),
                second.copy(triggeredActions = second.triggeredActions.map { it.copy(appName = "Mail") }),
            ),
        )

        summary.openNotificationRequested shouldBe true
        summary.actions shouldBe listOf(
            ActionResultChip(ActionType.OPEN_APP, ActionOutcome.SUCCESS, "Maps"),
            ActionResultChip(ActionType.OPEN_APP, ActionOutcome.SKIPPED, "Mail"),
        )
    }

    @Test
    fun `no executions is an empty summary`() {
        summarizeOutcome(emptyList()).let {
            it.handledCount shouldBe 0
            it.dryRunCount shouldBe 0
            it.actions shouldBe emptyList()
            it.savedData shouldBe emptyList()
        }
    }

    @Test
    fun `real runs and dry runs are counted apart and a dry run contributes no action chip`() {
        val summary = summarizeOutcome(
            listOf(
                details("A", actions = listOf(ActionType.DISMISS_NOTIFICATION to ActionOutcome.SUCCESS)),
                details("B", dryRun = true, actions = listOf(ActionType.CREATE_ALARM to null)),
            ),
        )

        summary.handledCount shouldBe 2
        summary.dryRunCount shouldBe 1
        summary.actions shouldBe listOf(ActionResultChip(ActionType.DISMISS_NOTIFICATION, ActionOutcome.SUCCESS))
    }

    @Test
    fun `the same action type across rules is one chip and a failure wins`() {
        val summary = summarizeOutcome(
            listOf(
                details("A", actions = listOf(ActionType.DISMISS_NOTIFICATION to ActionOutcome.SUCCESS)),
                details("B", actions = listOf(ActionType.DISMISS_NOTIFICATION to ActionOutcome.FAILED)),
                details("C", actions = listOf(ActionType.CREATE_ALARM to ActionOutcome.SKIPPED)),
                details("D", actions = listOf(ActionType.CREATE_ALARM to ActionOutcome.SUPPRESSED)),
            ),
        )

        summary.actions shouldBe listOf(
            ActionResultChip(ActionType.DISMISS_NOTIFICATION, ActionOutcome.FAILED),
            ActionResultChip(ActionType.CREATE_ALARM, ActionOutcome.SUPPRESSED),
        )
    }

    @Test
    fun `a field saved with the same value by two rules is shown once`() {
        val summary = summarizeOutcome(
            listOf(details("A", fields = listOf("Amount" to "42")), details("B", fields = listOf("Amount" to "42"))),
        )

        summary.savedData shouldBe listOf(SavedField("Amount", listOf(SavedValue("42", ruleName = null, ruleId = "r-A"))))
    }

    @Test
    fun `a field saved with different values shows each value with its rule`() {
        val summary = summarizeOutcome(
            listOf(details("A", fields = listOf("Amount" to "42")), details("B", fields = listOf("Amount" to "43", "Shop" to "Cafe"))),
        )

        summary.savedData shouldBe listOf(
            SavedField("Amount", listOf(SavedValue("42", "A", "r-A"), SavedValue("43", "B", "r-B"))),
            SavedField("Shop", listOf(SavedValue("Cafe", ruleName = null, ruleId = "r-B"))),
        )
    }

    @Test
    fun `every execution counts, deleted rules and dry runs included, matching the rows shown`() {
        val deleted = details("Gone", actions = listOf(ActionType.SAVE_DATA to ActionOutcome.SUCCESS), fields = listOf("Merchant" to "Cafe"))
            .copy(ruleId = null)

        val summary = summarizeOutcome(listOf(details("A"), details("B", dryRun = true), deleted))

        summary.handledCount shouldBe 3
        summary.dryRunCount shouldBe 1
        summary.savedData shouldBe listOf(SavedField("Merchant", listOf(SavedValue("Cafe", ruleName = null, ruleId = null))))
    }
}
