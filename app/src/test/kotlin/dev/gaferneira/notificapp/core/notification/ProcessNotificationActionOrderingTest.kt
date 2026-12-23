package dev.gaferneira.notificapp.core.notification

import dev.gaferneira.notificapp.core.extraction.RuleEngine
import dev.gaferneira.notificapp.core.notification.action.ActionDispatcher
import dev.gaferneira.notificapp.core.notification.action.ExplainedOutcome
import dev.gaferneira.notificapp.core.notification.action.ExplainingActionExecutor
import dev.gaferneira.notificapp.core.notification.action.MuteRemovalSignal
import dev.gaferneira.notificapp.core.notification.action.SystemNotificationController
import dev.gaferneira.notificapp.core.notification.action.SystemNotificationControllerHolder
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationActionExecutor
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationCapability
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationDirectLauncher
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationPlatform
import dev.gaferneira.notificapp.core.notification.action.quickactions.OriginalContentIntent
import dev.gaferneira.notificapp.domain.action.ActionExecutor
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionResult
import dev.gaferneira.notificapp.domain.model.ActionResultReason
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.ConversationId
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.MuteMode
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleExecution
import dev.gaferneira.notificapp.domain.repository.NotificationRepository
import dev.gaferneira.notificapp.domain.repository.RuleExecutionRepository
import dev.gaferneira.notificapp.domain.repository.RuleRepository
import dev.gaferneira.notificapp.testutil.createTestAction
import dev.gaferneira.notificapp.testutil.createTestCondition
import dev.gaferneira.notificapp.testutil.createTestMuteRepeatTracker
import dev.gaferneira.notificapp.testutil.createTestNotification
import dev.gaferneira.notificapp.testutil.createTestReleaseTracker
import dev.gaferneira.notificapp.testutil.createTestRule
import dev.gaferneira.notificapp.testutil.fakes.FakeUserPreferencesRepository
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import javax.inject.Provider

/** Two-phase action execution across all matched rules (ADR 010 / action-execution spec). */
class ProcessNotificationActionOrderingTest {

    private val executed = mutableListOf<String>()
    private val outcomeByType = mutableMapOf<ActionType, ActionOutcome>()
    private val testDispatcher = StandardTestDispatcher()
    private val notification = createTestNotification(title = "ICA Kvantum", sbnKey = "source-key")
    private val overrides = mutableMapOf<ActionType, ActionExecutor>()
    private val releaseTracker = createTestReleaseTracker()
    private var now = 0L
    private val muteRepeatTracker = createTestMuteRepeatTracker { now }
    private lateinit var ruleRepository: RuleRepository
    private lateinit var useCase: ProcessNotificationUseCase

    private inner class Recording(private val type: ActionType) : ActionExecutor {
        override suspend fun execute(notification: Notification, action: RuleAction, extractedFields: ExtractedFields): ActionOutcome {
            executed += action.id
            return outcomeByType[type] ?: ActionOutcome.SUCCESS
        }
    }

    @BeforeEach
    fun setUp() {
        val executors = ActionType.entries.associateWith { type -> Provider<ActionExecutor> { overrides[type] ?: Recording(type) } }
        ruleRepository = mockk()
        val notificationRepository = mockk<NotificationRepository>()
        val executionRepository = mockk<RuleExecutionRepository>()
        val deduplicator = mockk<NotificationDeduplicator>()
        coEvery { deduplicator.isDuplicate(any()) } returns false
        coEvery { notificationRepository.saveNotification(any()) } returns Result.success(Unit)
        coEvery { executionRepository.saveExecution(any(), any(), any()) } returns Result.success(Unit)
        useCase = ProcessNotificationUseCase(
            deduplicator = deduplicator,
            notificationRepository = notificationRepository,
            ruleRepository = ruleRepository,
            ruleEngine = RuleEngine(),
            ruleExecutionRepository = executionRepository,
            actionDispatcher = ActionDispatcher(executors),
            releaseTracker = releaseTracker,
            muteRepeatTracker = muteRepeatTracker,
            userPreferencesRepository = FakeUserPreferencesRepository(),
            ioDispatcher = testDispatcher,
        )
    }

    private fun rule(id: String, vararg actions: RuleAction, dryRun: Boolean = false): Rule = createTestRule(
        id = id,
        isDryRun = dryRun,
        conditions = listOf(createTestCondition(condition = MatchingCondition.TITLE, operator = MatchingOperator.CONTAINS, value = "ICA")),
        actions = actions.toList(),
    )

    private fun RuleExecution.outcomes() = actionResults.associate { it.actionId to it.outcome }

    private fun act(id: String, type: ActionType) = createTestAction(id = id, type = type)

    private suspend fun run(vararg rules: Rule) = run {
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.success(rules.toList())
        useCase.invoke(notification).getOrThrow()
    }

    @Test
    fun `dismiss listed before reply in the same rule runs after the reply`() = runTest(testDispatcher) {
        // Given: a rule listing dismiss first, then reply
        val r = rule("a", act("dismiss", ActionType.DISMISS_NOTIFICATION), act("reply", ActionType.SEND_REPLY))

        // When
        val executions = run(r)

        // Then: reply ran before dismiss, both succeeded
        executed shouldBe listOf("reply", "dismiss")
        executions.single().outcomes() shouldBe mapOf("dismiss" to ActionOutcome.SUCCESS, "reply" to ActionOutcome.SUCCESS)
    }

    @Test
    fun `open captures and hands off the original target before dismissing the same notification`() = runTest(testDispatcher) {
        val target = object : OriginalContentIntent {}
        val controller = mockk<SystemNotificationController> {
            every { originalContentIntent("source-key") } answers {
                executed += "lookup"
                target.takeUnless { "dismiss" in executed }
            }
        }
        val platform = mockk<OpenNotificationPlatform> {
            every { isActivity(target) } returns true
            every { isLockedOrLocking() } returns false
        }
        val capability = mockk<OpenNotificationCapability> { every { canOpenDirectly() } returns true }
        val launcher = OpenNotificationDirectLauncher { captured, _, _ ->
            captured shouldBe target
            executed += "launch"
        }
        overrides[ActionType.OPEN_NOTIFICATION] = OpenNotificationActionExecutor(
            SystemNotificationControllerHolder().apply { set(controller) },
            platform,
            capability,
            launcher,
            mockk(),
        )
        val r = rule("a", act("dismiss", ActionType.DISMISS_NOTIFICATION), RuleAction.createOpenNotification("open"))

        val executions = run(r)

        executed shouldBe listOf("lookup", "launch", "dismiss")
        executions.single().outcomes() shouldBe mapOf("dismiss" to ActionOutcome.SUCCESS, "open" to ActionOutcome.SUCCESS)
    }

    @Test
    fun `dismiss in rule A and snooze in rule B executes only the dismiss and records the snooze as suppressed on B`() = runTest(testDispatcher) {
        // Given
        val a = rule("a", act("dismiss", ActionType.DISMISS_NOTIFICATION))
        val b = rule("b", act("snooze", ActionType.SNOOZE_NOTIFICATION))

        // When
        val executions = run(a, b)

        // Then
        executed shouldBe listOf("dismiss")
        executions.first { it.ruleId == "a" }.outcomes() shouldBe mapOf("dismiss" to ActionOutcome.SUCCESS)
        executions.first { it.ruleId == "b" }.outcomes() shouldBe mapOf("snooze" to ActionOutcome.SUPPRESSED)
    }

    @Test
    fun `a snooze suppressed by a dismiss records the type and the superseded-by-dismiss reason`() = runTest(testDispatcher) {
        // Given
        val a = rule("a", act("dismiss", ActionType.DISMISS_NOTIFICATION))
        val b = rule("b", act("snooze", ActionType.SNOOZE_NOTIFICATION))

        // When
        val executions = run(a, b)

        // Then: each action keeps its own type, and only the suppressed one carries a reason
        executions.first { it.ruleId == "a" }.actionResults shouldBe
            listOf(ActionResult("dismiss", ActionType.DISMISS_NOTIFICATION, ActionOutcome.SUCCESS))
        executions.first { it.ruleId == "b" }.actionResults shouldBe
            listOf(ActionResult("snooze", ActionType.SNOOZE_NOTIFICATION, ActionOutcome.SUPPRESSED, ActionResultReason.SUPERSEDED_BY_DISMISS))
    }

    @Test
    fun `a snooze suppressed by an earlier snooze records the superseded-by-snooze reason`() = runTest(testDispatcher) {
        // Given
        val a = rule("a", act("z1", ActionType.SNOOZE_NOTIFICATION))
        val b = rule("b", act("z2", ActionType.SNOOZE_NOTIFICATION))

        // When
        val executions = run(a, b)

        // Then
        executions.first { it.ruleId == "b" }.actionResults.single().reason shouldBe ActionResultReason.SUPERSEDED_BY_SNOOZE
        executions.first { it.ruleId == "a" }.actionResults.single().reason shouldBe null
    }

    @Test
    fun `two dismisses execute exactly one`() = runTest(testDispatcher) {
        // Given
        val a = rule("a", act("d1", ActionType.DISMISS_NOTIFICATION))
        val b = rule("b", act("d2", ActionType.DISMISS_NOTIFICATION))

        // When
        val executions = run(a, b)

        // Then
        executed shouldBe listOf("d1")
        executions.first { it.ruleId == "b" }.outcomes() shouldBe mapOf("d2" to ActionOutcome.SUPPRESSED)
    }

    @Test
    fun `two snoozes execute the first only`() = runTest(testDispatcher) {
        // Given
        val a = rule("a", act("z1", ActionType.SNOOZE_NOTIFICATION))
        val b = rule("b", act("z2", ActionType.SNOOZE_NOTIFICATION))

        // When
        val executions = run(a, b)

        // Then
        executed shouldBe listOf("z1")
        executions.first { it.ruleId == "b" }.outcomes() shouldBe mapOf("z2" to ActionOutcome.SUPPRESSED)
    }

    @Test
    fun `dry-run rule's terminal action does not suppress anything`() = runTest(testDispatcher) {
        // Given: a dry-run dismiss followed by a real snooze
        val dry = rule("dry", act("d", ActionType.DISMISS_NOTIFICATION), dryRun = true)
        val real = rule("real", act("z", ActionType.SNOOZE_NOTIFICATION))

        // When
        val executions = run(dry, real)

        // Then: the snooze runs; the dry-run records no outcomes
        executed shouldBe listOf("z")
        executions.first { it.ruleId == "real" }.outcomes() shouldBe mapOf("z" to ActionOutcome.SUCCESS)
        executions.first { it.ruleId == "dry" }.actionResults.map { it.outcome } shouldBe listOf(null)
    }

    @Test
    fun `a phase one failure does not stop the terminal phase`() = runTest(testDispatcher) {
        // Given: a reply that fails and a dismiss
        outcomeByType[ActionType.SEND_REPLY] = ActionOutcome.FAILED
        val r = rule("a", act("reply", ActionType.SEND_REPLY), act("dismiss", ActionType.DISMISS_NOTIFICATION))

        // When
        val executions = run(r)

        // Then
        executed shouldBe listOf("reply", "dismiss")
        executions.single().outcomes()["dismiss"] shouldBe ActionOutcome.SUCCESS
        executions.single().outcomes()["reply"] shouldBe ActionOutcome.FAILED
    }

    @Test
    fun `non-terminal actions of every rule run before any terminal action`() = runTest(testDispatcher) {
        // Given: rule A dismisses, rule B has a reply
        val a = rule("a", act("dismiss", ActionType.DISMISS_NOTIFICATION))
        val b = rule("b", act("reply", ActionType.SEND_REPLY))

        // When
        run(a, b)

        // Then
        executed shouldBe listOf("reply", "dismiss")
    }

    @Test
    fun `live actions run first, then one mute, then the other actions, across rules`() = runTest(testDispatcher) {
        // Given: mutes listed last, the second one in the second rule
        val a = rule("a", act("webhook", ActionType.SEND_WEBHOOK), act("reply", ActionType.SEND_REPLY), act("mute-a", ActionType.MUTE_NOTIFICATION))
        val b = rule("b", act("save", ActionType.SAVE_DATA), act("tap", ActionType.TAP_NOTIFICATION_ACTION), act("mute-b", ActionType.MUTE_NOTIFICATION))

        // When
        val executions = run(a, b)

        // Then: one mute executes and both rules record its outcome
        executed shouldBe listOf("reply", "tap", "mute-a", "webhook", "save")
        executions.first { it.ruleId == "a" }.outcomes()["mute-a"] shouldBe ActionOutcome.SUCCESS
        executions.first { it.ruleId == "b" }.outcomes()["mute-b"] shouldBe ActionOutcome.SUCCESS
    }

    @Test
    fun `every mute records the outcome of the one that executed`() = runTest(testDispatcher) {
        outcomeByType[ActionType.MUTE_NOTIFICATION] = ActionOutcome.SKIPPED

        val executions = run(rule("a", act("m1", ActionType.MUTE_NOTIFICATION)), rule("b", act("m2", ActionType.MUTE_NOTIFICATION)))

        executed shouldBe listOf("m1")
        executions.flatMap { it.actionResults }.map { it.outcome } shouldBe listOf(ActionOutcome.SKIPPED, ActionOutcome.SKIPPED)
    }

    @Test
    fun `a dismiss that removes the notification supersedes the mute`() = runTest(testDispatcher) {
        val r = rule("a", act("mute", ActionType.MUTE_NOTIFICATION), act("dismiss", ActionType.DISMISS_NOTIFICATION))

        val executions = run(r)

        executed shouldBe listOf("dismiss")
        executions.single().actionResults.first() shouldBe
            ActionResult("mute", ActionType.MUTE_NOTIFICATION, ActionOutcome.SUPPRESSED, ActionResultReason.SUPERSEDED_BY_DISMISS)
    }

    @Test
    fun `an issued snooze supersedes the mute`() = runTest(testDispatcher) {
        overrides[ActionType.SNOOZE_NOTIFICATION] = object : ActionExecutor {
            override suspend fun execute(notification: Notification, action: RuleAction, extractedFields: ExtractedFields): ActionOutcome {
                executed += action.id
                releaseTracker.markPending("source-key", snoozeDelayMs = 60_000L)
                return ActionOutcome.SUCCESS
            }
        }

        val executions = run(rule("a", act("mute", ActionType.MUTE_NOTIFICATION), act("snooze", ActionType.SNOOZE_NOTIFICATION)))

        executed shouldBe listOf("snooze")
        executions.single().actionResults.first() shouldBe
            ActionResult("mute", ActionType.MUTE_NOTIFICATION, ActionOutcome.SUPPRESSED, ActionResultReason.SUPERSEDED_BY_SNOOZE)
    }

    @Test
    fun `a throttle drop supersedes the mute`() = runTest(testDispatcher) {
        outcomeByType[ActionType.SNOOZE_NOTIFICATION] = ActionOutcome.SUPPRESSED

        val executions = run(rule("a", act("mute", ActionType.MUTE_NOTIFICATION), act("snooze", ActionType.SNOOZE_NOTIFICATION)))

        executed shouldBe listOf("snooze")
        executions.single().outcomes()["mute"] shouldBe ActionOutcome.SUPPRESSED
    }

    @Test
    fun `a snooze that passed the notification through is followed by the mute`() = runTest(testDispatcher) {
        // Given: SUCCESS without a pending release, as outside a recurrence window
        val r = rule("a", act("mute", ActionType.MUTE_NOTIFICATION), act("snooze", ActionType.SNOOZE_NOTIFICATION), act("webhook", ActionType.SEND_WEBHOOK))

        val executions = run(r)

        executed shouldBe listOf("webhook", "snooze", "mute")
        executions.single().outcomes()["mute"] shouldBe ActionOutcome.SUCCESS
    }

    @Test
    fun `a dismiss that did not succeed is followed by the mute`() = runTest(testDispatcher) {
        outcomeByType[ActionType.DISMISS_NOTIFICATION] = ActionOutcome.FAILED

        run(rule("a", act("mute", ActionType.MUTE_NOTIFICATION), act("dismiss", ActionType.DISMISS_NOTIFICATION)))

        executed shouldBe listOf("dismiss", "mute")
    }

    @Test
    fun `dry-run rule never mutes`() = runTest(testDispatcher) {
        // Given
        val dry = rule("dry", act("mute", ActionType.MUTE_NOTIFICATION), dryRun = true)

        // When
        val executions = run(dry)

        // Then
        executed shouldBe emptyList()
        executions.single().actionResults.map { it.outcome } shouldBe listOf(null)
    }

    private fun repeats(id: String, windowMinutes: Int = 10) = RuleAction.createMute(id, MuteMode.ONLY_REPEATS, windowMinutes)

    private suspend fun post(conversation: String, vararg rules: Rule): List<RuleExecution> {
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.success(rules.toList())
        return useCase.invoke(notification.copy(conversationId = ConversationId(conversation))).getOrThrow()
    }

    @Test
    fun `only repeats leaves the first alone, mutes the second and leaves another conversation alone`() = runTest(testDispatcher) {
        val r = rule("a", repeats("m"))

        val first = post("family", r)
        executed shouldBe emptyList()
        post("family", r)
        post("work", r)

        executed shouldBe listOf("m")
        first.single().outcomes() shouldBe mapOf("m" to ActionOutcome.SUCCESS)
    }

    @Test
    fun `only repeats records whether it alerted or was silenced`() = runTest(testDispatcher) {
        val r = rule("a", repeats("m"))

        val first = post("family", r).single().actionResults.single()
        val second = post("family", r).single().actionResults.single()

        first shouldBe ActionResult("m", ActionType.MUTE_NOTIFICATION, ActionOutcome.SUCCESS, ActionResultReason.FIRST_ALERTED)
        second shouldBe ActionResult("m", ActionType.MUTE_NOTIFICATION, ActionOutcome.SUCCESS, ActionResultReason.REPEAT_MUTED)
    }

    @Test
    fun `a first match silenced by another rule claims neither reason`() = runTest(testDispatcher) {
        post("family", rule("b", repeats("old")))

        val executions = post("family", rule("a", repeats("new")), rule("b", repeats("old")))

        executions.first { it.ruleId == "a" }.actionResults.single().reason shouldBe null
        executions.first { it.ruleId == "b" }.actionResults.single().reason shouldBe ActionResultReason.REPEAT_MUTED
    }

    @Test
    fun `a muted repeat does not extend the window`() = runTest(testDispatcher) {
        val r = rule("a", repeats("m", windowMinutes = 2))

        post("family", r)
        now = 119_999L
        post("family", r)
        now = 120_000L
        post("family", r)

        executed shouldBe listOf("m")
    }

    @Test
    fun `after the user reads the chat the next message alerts again`() = runTest(testDispatcher) {
        val r = rule("a", repeats("m"))

        post("family", r)
        post("family", r)
        executed shouldBe listOf("m")
        muteRepeatTracker.onRemoved("source-key", MuteRemovalSignal.READ_BY_USER)
        val third = post("family", r)

        executed shouldBe listOf("m")
        third.single().actionResults.single().reason shouldBe ActionResultReason.FIRST_ALERTED
    }

    @Test
    fun `a new window length starts fresh`() = runTest(testDispatcher) {
        post("family", rule("a", repeats("m", windowMinutes = 10)))
        post("family", rule("a", repeats("m", windowMinutes = 30)))

        executed shouldBe emptyList()
    }

    @Test
    fun `an every-match mute runs first and opens no only-repeats window`() = runTest(testDispatcher) {
        val executions = post("family", rule("a", repeats("r")), rule("b", act("e", ActionType.MUTE_NOTIFICATION)))
        executed shouldBe listOf("e")
        executions.flatMap { it.actionResults }.map { it.outcome } shouldBe listOf(ActionOutcome.SUCCESS, ActionOutcome.SUCCESS)

        // Nothing was heard, so the next one is still a first for the only-repeats rule
        post("family", rule("a", repeats("r")))

        executed shouldBe listOf("e")
    }

    @Test
    fun `an every-match mute that was skipped leaves the notification heard`() = runTest(testDispatcher) {
        outcomeByType[ActionType.MUTE_NOTIFICATION] = ActionOutcome.SKIPPED
        post("family", rule("a", repeats("r")), rule("b", act("e", ActionType.MUTE_NOTIFICATION)))

        post("family", rule("a", repeats("r")))

        executed shouldBe listOf("e", "r")
    }

    @Test
    fun `a first for one rule does not stop another rule's repeat mute, and nothing is opened by a muted one`() = runTest(testDispatcher) {
        post("family", rule("b", repeats("old")))

        val executions = post("family", rule("a", repeats("new")), rule("b", repeats("old")))
        executed shouldBe listOf("old")
        executions.flatMap { it.actionResults }.map { it.outcome } shouldBe listOf(ActionOutcome.SUCCESS, ActionOutcome.SUCCESS)

        post("family", rule("a", repeats("new")))
        executed shouldBe listOf("old")
    }

    @Test
    fun `rules sharing an action id keep separate windows`() = runTest(testDispatcher) {
        post("family", rule("a", repeats("action-1")))

        post("family", rule("b", repeats("action-1")))

        executed shouldBe emptyList()
    }

    @Test
    fun `a dismissed notification opens no window`() = runTest(testDispatcher) {
        post("family", rule("a", repeats("m"), act("dismiss", ActionType.DISMISS_NOTIFICATION)))

        post("family", rule("a", repeats("m")))

        executed shouldBe listOf("dismiss")
    }

    @Test
    fun `dry-run only-repeats mute opens no window`() = runTest(testDispatcher) {
        post("family", rule("a", repeats("m"), dryRun = true))

        post("family", rule("a", repeats("m")))

        executed shouldBe emptyList()
    }

    @Test
    fun `keep latest runs with the other actions, before the dismiss that removes the new one`() = runTest(testDispatcher) {
        val r = rule("a", act("dismiss", ActionType.DISMISS_NOTIFICATION), act("keep", ActionType.KEEP_LATEST))

        run(r)

        executed shouldBe listOf("keep", "dismiss")
    }

    @Test
    fun `keep latest still runs when the new notification is snoozed or muted`() = runTest(testDispatcher) {
        val r = rule("a", act("mute", ActionType.MUTE_NOTIFICATION), act("keep", ActionType.KEEP_LATEST), act("snooze", ActionType.SNOOZE_NOTIFICATION))

        run(r)

        executed shouldBe listOf("keep", "snooze", "mute")
    }

    @Test
    fun `a keep latest records the reason its executor gives`() = runTest(testDispatcher) {
        overrides[ActionType.KEEP_LATEST] = object : ExplainingActionExecutor {
            override suspend fun explain(notification: Notification, action: RuleAction, rule: Rule?) = ExplainedOutcome(ActionOutcome.SUCCESS, ActionResultReason.OLDER_DISMISSED)
        }

        val executions = run(rule("a", act("keep", ActionType.KEEP_LATEST)))

        executions.single().actionResults shouldBe
            listOf(ActionResult("keep", ActionType.KEEP_LATEST, ActionOutcome.SUCCESS, ActionResultReason.OLDER_DISMISSED))
    }

    @Test
    fun `a dry-run keep latest never runs`() = runTest(testDispatcher) {
        run(rule("a", act("keep", ActionType.KEEP_LATEST), dryRun = true))

        executed shouldBe emptyList<String>()
    }
}
