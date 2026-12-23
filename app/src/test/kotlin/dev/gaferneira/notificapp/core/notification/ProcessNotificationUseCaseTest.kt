package dev.gaferneira.notificapp.core.notification

import dev.gaferneira.notificapp.BuildConfig
import dev.gaferneira.notificapp.core.extraction.RuleEngine
import dev.gaferneira.notificapp.core.notification.action.ActionDispatcher
import dev.gaferneira.notificapp.core.notification.action.SnoozeReleaseTracker
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionResult
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.QuickActionButton
import dev.gaferneira.notificapp.domain.model.QuickActionKind
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.saveDataFields
import dev.gaferneira.notificapp.domain.repository.NotificationRepository
import dev.gaferneira.notificapp.domain.repository.RuleExecutionRepository
import dev.gaferneira.notificapp.domain.repository.RuleRepository
import dev.gaferneira.notificapp.testutil.createTestAction
import dev.gaferneira.notificapp.testutil.createTestCondition
import dev.gaferneira.notificapp.testutil.createTestDayOfWeekCondition
import dev.gaferneira.notificapp.testutil.createTestField
import dev.gaferneira.notificapp.testutil.createTestMuteRepeatTracker
import dev.gaferneira.notificapp.testutil.createTestNotification
import dev.gaferneira.notificapp.testutil.createTestReleaseTracker
import dev.gaferneira.notificapp.testutil.createTestRule
import dev.gaferneira.notificapp.testutil.fakes.FakeUserPreferencesRepository
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId

class ProcessNotificationUseCaseTest {

    private lateinit var deduplicator: NotificationDeduplicator
    private lateinit var notificationRepository: NotificationRepository
    private lateinit var ruleRepository: RuleRepository
    private lateinit var ruleExecutionRepository: RuleExecutionRepository
    private lateinit var actionDispatcher: ActionDispatcher
    private lateinit var userPreferencesRepository: FakeUserPreferencesRepository
    private lateinit var releaseTracker: SnoozeReleaseTracker
    private lateinit var useCase: ProcessNotificationUseCase
    private val testDispatcher = StandardTestDispatcher()
    private val zone = ZoneId.of("UTC")

    @BeforeEach
    fun setUp() {
        deduplicator = mockk()
        notificationRepository = mockk()
        ruleRepository = mockk()
        ruleExecutionRepository = mockk()
        actionDispatcher = mockk()
        userPreferencesRepository = FakeUserPreferencesRepository()
        releaseTracker = createTestReleaseTracker()
        useCase = ProcessNotificationUseCase(
            deduplicator = deduplicator,
            notificationRepository = notificationRepository,
            ruleRepository = ruleRepository,
            ruleEngine = RuleEngine(),
            ruleExecutionRepository = ruleExecutionRepository,
            actionDispatcher = actionDispatcher,
            releaseTracker = releaseTracker,
            muteRepeatTracker = createTestMuteRepeatTracker(),
            userPreferencesRepository = userPreferencesRepository,
            ioDispatcher = testDispatcher,
        )
    }

    @Test
    fun `monitoring paused skips capture entirely without deduplicating, saving, or evaluating rules`() = runTest(testDispatcher) {
        // Given: the global monitoring kill switch is on
        userPreferencesRepository.setMonitoringPaused(true)
        val notification = createTestNotification()

        // When: invoking the use case with a freshly captured notification
        val result = useCase.invoke(notification)

        // Then: an empty success is returned and nothing downstream of the gate ever runs
        result shouldBe Result.success(emptyList())
        coVerify(exactly = 0) { deduplicator.isDuplicate(any()) }
        coVerify(exactly = 0) { notificationRepository.saveNotification(any()) }
        coVerify(exactly = 0) { ruleRepository.getRulesForApp(any()) }
        coVerify(exactly = 0) { ruleExecutionRepository.saveExecution(any(), any(), any()) }
        coVerify(exactly = 0) { actionDispatcher.executeAll(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `blocked package is ignored before dedup, save, or rule evaluation`() = runTest(testDispatcher) {
        listOf(
            "com.google.android.cellbroadcastreceiver",
            "com.android.cellbroadcastreceiver",
            "com.android.systemui",
            BuildConfig.APPLICATION_ID,
        ).forEach { blocked ->
            // Given: a notification from a blocked package (e.g. selected via an imported rule)
            val notification = createTestNotification(packageName = blocked)

            // When: both entry points run
            val captured = useCase.invoke(notification)
            val evaluated = useCase.evaluateAndPersist(notification)

            // Then: nothing is captured or acted on
            captured shouldBe Result.success(emptyList())
            evaluated shouldBe Result.success(emptyList())
        }
        coVerify(exactly = 0) { deduplicator.isDuplicate(any()) }
        coVerify(exactly = 0) { notificationRepository.saveNotification(any()) }
        coVerify(exactly = 0) { ruleRepository.getRulesForApp(any()) }
        coVerify(exactly = 0) { actionDispatcher.executeAll(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `snooze release is skipped without deduplicating, saving, or evaluating rules`() = runTest(testDispatcher) {
        // Given: a notification the OS re-posted because its snooze ended
        val notification = createTestNotification(sbnKey = "sbn-key")
        releaseTracker.markPending("sbn-key", snoozeDelayMs = 60_000L)

        // When: it re-enters the pipeline
        val result = useCase.invoke(notification)

        // Then: it is neither stored again nor re-evaluated (no duplicate inbox entry, no repeated actions)
        result.isSuccess shouldBe true
        result.getOrNull() shouldBe emptyList()
        coVerify(exactly = 0) { deduplicator.isDuplicate(any()) }
        coVerify(exactly = 0) { notificationRepository.saveNotification(any()) }
        coVerify(exactly = 0) { ruleRepository.getRulesForApp(any()) }
    }

    @Test
    fun `a genuinely new notification after a release was consumed is processed normally`() = runTest(testDispatcher) {
        // Given: a release already consumed for this key, and a following post under the same key
        val notification = createTestNotification(sbnKey = "sbn-key")
        releaseTracker.markPending("sbn-key", snoozeDelayMs = 60_000L)
        useCase.invoke(notification)
        coEvery { deduplicator.isDuplicate(any()) } returns false
        coEvery { notificationRepository.saveNotification(any()) } returns Result.success(Unit)
        coEvery { ruleRepository.getRulesForApp(any()) } returns Result.success(emptyList())

        // When: the next post arrives
        useCase.invoke(notification)

        // Then: it is deduplicated, saved and evaluated like any other
        coVerify(exactly = 1) { notificationRepository.saveNotification(any()) }
    }

    @Test
    fun `duplicate notification is skipped without saving or loading rules`() = runTest(testDispatcher) {
        // Given: a notification detected as a duplicate
        val notification = createTestNotification()
        coEvery { deduplicator.isDuplicate(notification) } returns true

        // When: invoking the use case
        val result = useCase.invoke(notification)

        // Then: an empty success is returned and neither save nor rule lookup happen
        result shouldBe Result.success(emptyList())
        coVerify(exactly = 0) { notificationRepository.saveNotification(any()) }
        coVerify(exactly = 0) { ruleRepository.getRulesForApp(any()) }
    }

    @Test
    fun `saveNotification failure short-circuits before loading rules`() = runTest(testDispatcher) {
        // Given: a non-duplicate notification whose save fails
        val notification = createTestNotification()
        val exception = RuntimeException("db error")
        coEvery { deduplicator.isDuplicate(notification) } returns false
        coEvery { notificationRepository.saveNotification(notification) } returns Result.failure(exception)

        // When: invoking the use case
        val result = useCase.invoke(notification)

        // Then: the failure propagates and rules are never loaded
        result.isFailure shouldBe true
        result.exceptionOrNull() shouldBe exception
        coVerify(exactly = 0) { ruleRepository.getRulesForApp(any()) }
    }

    @Test
    fun `no matching rules yields empty success without saving executions`() = runTest(testDispatcher) {
        // Given: a saved notification with no rules configured for its app
        val notification = createTestNotification()
        coEvery { deduplicator.isDuplicate(notification) } returns false
        coEvery { notificationRepository.saveNotification(notification) } returns Result.success(Unit)
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.success(emptyList())

        // When: invoking the use case
        val result = useCase.invoke(notification)

        // Then: an empty success is returned and no execution is saved
        result shouldBe Result.success(emptyList())
        coVerify(exactly = 0) { ruleExecutionRepository.saveExecution(any(), any(), any()) }
    }

    @Test
    fun `disabled rule never runs actions or persists an execution even when it matches`() = runTest(testDispatcher) {
        // Given: a saved notification and a matching rule that the user has disabled
        val notification = createTestNotification(title = "ICA Kvantum")
        val condition = createTestCondition(
            condition = MatchingCondition.TITLE,
            operator = MatchingOperator.CONTAINS,
            value = "ICA",
        )
        val rule = createTestRule(
            id = "rule-1",
            conditions = listOf(condition),
            actions = listOf(createTestAction(id = "action-1")),
            isActive = false,
        )

        coEvery { deduplicator.isDuplicate(notification) } returns false
        coEvery { notificationRepository.saveNotification(notification) } returns Result.success(Unit)
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.success(listOf(rule))

        // When: invoking the use case
        val result = useCase.invoke(notification)

        // Then: nothing matches, no action is dispatched and no execution is saved
        result shouldBe Result.success(emptyList())
        coVerify(exactly = 0) { actionDispatcher.executeAll(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { ruleExecutionRepository.saveExecution(any(), any(), any()) }
    }

    @Test
    fun `matching rule executes actions and persists a rule execution with the reported outcomes`() = runTest(testDispatcher) {
        // Given: a saved notification, one matching rule with one enabled action, and a dispatcher
        // that reports SUCCESS for that action
        val notification = createTestNotification(title = "ICA Kvantum")
        val condition = createTestCondition(
            condition = MatchingCondition.TITLE,
            operator = MatchingOperator.CONTAINS,
            value = "ICA",
        )
        val action = createTestAction(id = "action-1")
        val rule = createTestRule(id = "rule-1", conditions = listOf(condition), actions = listOf(action))

        coEvery { deduplicator.isDuplicate(notification) } returns false
        coEvery { notificationRepository.saveNotification(notification) } returns Result.success(Unit)
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.success(listOf(rule))
        coEvery { actionDispatcher.executeAll(notification, rule.actions, any(), rule, any()) } returns mapOf("action-1" to ActionOutcome.SUCCESS)
        coEvery { ruleExecutionRepository.saveExecution(any(), any(), any()) } returns Result.success(Unit)

        // When: invoking the use case
        val result = useCase.invoke(notification)

        // Then: the result contains one execution reflecting the reported outcome, and it was saved
        result.isSuccess shouldBe true
        val executions = result.getOrThrow()
        executions.size shouldBe 1
        val execution = executions[0]
        execution.ruleId shouldBe "rule-1"
        execution.notificationId shouldBe notification.id
        execution.actionResults shouldBe listOf(ActionResult("action-1", action.type, ActionOutcome.SUCCESS))

        coVerify(exactly = 1) { ruleExecutionRepository.saveExecution(execution, any(), rule.saveDataFields()) }
    }

    @Test
    fun `the execution snapshots the source app and capture time so it outlives the notification`() = runTest(testDispatcher) {
        // Given: a notification with a known app, capture time and UTC offset, and one matching rule
        val notification = createTestNotification(title = "ICA Kvantum").copy(
            appName = "Banking",
            timestamp = 1_700_000_000_000L,
            utcOffsetMinutes = 120,
        )
        val condition = createTestCondition(condition = MatchingCondition.TITLE, operator = MatchingOperator.CONTAINS, value = "ICA")
        val rule = createTestRule(id = "rule-1", conditions = listOf(condition), actions = listOf(createTestAction(id = "action-1")))
        coEvery { deduplicator.isDuplicate(notification) } returns false
        coEvery { notificationRepository.saveNotification(notification) } returns Result.success(Unit)
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.success(listOf(rule))
        coEvery { actionDispatcher.executeAll(notification, rule.actions, any(), rule, any()) } returns mapOf("action-1" to ActionOutcome.SUCCESS)
        coEvery { ruleExecutionRepository.saveExecution(any(), any(), any()) } returns Result.success(Unit)

        // When
        val execution = useCase.invoke(notification).getOrThrow().single()

        // Then: the app and capture time are copied onto the execution
        execution.packageName shouldBe notification.packageName
        execution.appName shouldBe "Banking"
        execution.notificationTimestamp shouldBe 1_700_000_000_000L
        execution.notificationUtcOffsetMinutes shouldBe 120
    }

    @Test
    fun `dry-run Quick actions rule matches without invoking the action dispatcher, and the execution records the flag`() = runTest(testDispatcher) {
        // Given: a saved notification and a matching dry-run rule with an enabled action
        val notification = createTestNotification(title = "ICA Kvantum", sbnKey = "sbn-key")
        val condition = createTestCondition(
            condition = MatchingCondition.TITLE,
            operator = MatchingOperator.CONTAINS,
            value = "ICA",
        )
        val action = RuleAction.createQuickActions("action-1", listOf(QuickActionButton(QuickActionKind.DETAILS)))
        val rule = createTestRule(id = "rule-1", isDryRun = true, conditions = listOf(condition), actions = listOf(action))

        coEvery { deduplicator.isDuplicate(notification) } returns false
        coEvery { notificationRepository.saveNotification(notification) } returns Result.success(Unit)
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.success(listOf(rule))
        coEvery { ruleExecutionRepository.saveExecution(any(), any(), any()) } returns Result.success(Unit)

        // When: invoking the use case
        val result = useCase.invoke(notification)

        // Then: the match is recorded with no action outcomes and wasDryRun set, and the
        // dispatcher is never called - dry-run rules never reach it
        result.isSuccess shouldBe true
        val execution = result.getOrThrow().single()
        execution.wasDryRun shouldBe true
        execution.actionResults shouldBe listOf(ActionResult("action-1", action.type, outcome = null))
        coVerify(exactly = 0) { actionDispatcher.executeAll(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `evaluateAndPersist does not deduplicate or re-save the notification`() = runTest(testDispatcher) {
        // Given: an already-stored notification with no matching rules
        val notification = createTestNotification()
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.success(emptyList())

        // When: re-evaluating rules directly
        val result = useCase.evaluateAndPersist(notification)

        // Then: the result succeeds and dedup/save are never invoked
        result shouldBe Result.success(emptyList())
        coVerify(exactly = 0) { deduplicator.isDuplicate(any()) }
        coVerify(exactly = 0) { notificationRepository.saveNotification(any()) }
    }

    @Test
    fun `fields are persisted when the matched rule has an enabled Extract-data action`() = runTest(testDispatcher) {
        // Given: a matching rule with fields and an enabled SAVE_DATA (Extract data) action
        val notification = createTestNotification(title = "ICA Kvantum")
        val condition = createTestCondition(
            condition = MatchingCondition.TITLE,
            operator = MatchingOperator.CONTAINS,
            value = "ICA",
        )
        val fields = listOf(createTestField(method = RuleField.ExtractionMethod.RegexPattern("\\d+")))
        val action = createTestAction(id = "action-1", type = ActionType.SAVE_DATA, isEnabled = true, fields = fields)
        val rule = createTestRule(id = "rule-1", conditions = listOf(condition), actions = listOf(action))

        coEvery { deduplicator.isDuplicate(notification) } returns false
        coEvery { notificationRepository.saveNotification(notification) } returns Result.success(Unit)
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.success(listOf(rule))
        coEvery { actionDispatcher.executeAll(notification, rule.actions, any(), rule, any()) } returns mapOf("action-1" to ActionOutcome.SUCCESS)
        coEvery { ruleExecutionRepository.saveExecution(any(), any(), any()) } returns Result.success(Unit)

        // When: invoking the use case
        useCase.invoke(notification)

        // Then: the execution is saved with the rule's fields
        coVerify(exactly = 1) { ruleExecutionRepository.saveExecution(any(), any(), fields) }
    }

    @Test
    fun `fields are not persisted when no enabled Extract-data action is present`() = runTest(testDispatcher) {
        // Given: a matching rule with fields but whose only action is a dismiss (no SAVE_DATA)
        val notification = createTestNotification(title = "ICA Kvantum")
        val condition = createTestCondition(
            condition = MatchingCondition.TITLE,
            operator = MatchingOperator.CONTAINS,
            value = "ICA",
        )
        val dismiss = createTestAction(id = "dismiss-1", type = ActionType.DISMISS_NOTIFICATION, isEnabled = true)
        val rule = createTestRule(id = "rule-1", conditions = listOf(condition), actions = listOf(dismiss))

        coEvery { deduplicator.isDuplicate(notification) } returns false
        coEvery { notificationRepository.saveNotification(notification) } returns Result.success(Unit)
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.success(listOf(rule))
        coEvery { actionDispatcher.executeAll(notification, rule.actions, any(), rule, any()) } returns mapOf("dismiss-1" to ActionOutcome.SUCCESS)
        coEvery { ruleExecutionRepository.saveExecution(any(), any(), any()) } returns Result.success(Unit)

        // When: invoking the use case
        useCase.invoke(notification)

        // Then: the execution is still saved (dismiss ran), but with no fields to persist
        coVerify(exactly = 1) { ruleExecutionRepository.saveExecution(any(), any(), emptyList()) }
    }

    @Test
    fun `fields are not persisted when the Extract-data action is disabled`() = runTest(testDispatcher) {
        // Given: a matching rule with fields and a disabled SAVE_DATA action
        val notification = createTestNotification(title = "ICA Kvantum")
        val condition = createTestCondition(
            condition = MatchingCondition.TITLE,
            operator = MatchingOperator.CONTAINS,
            value = "ICA",
        )
        val fields = listOf(createTestField(method = RuleField.ExtractionMethod.RegexPattern("\\d+")))
        val disabledSaveData = createTestAction(id = "save-1", type = ActionType.SAVE_DATA, isEnabled = false, fields = fields)
        val rule = createTestRule(id = "rule-1", conditions = listOf(condition), actions = listOf(disabledSaveData))

        coEvery { deduplicator.isDuplicate(notification) } returns false
        coEvery { notificationRepository.saveNotification(notification) } returns Result.success(Unit)
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.success(listOf(rule))
        coEvery { actionDispatcher.executeAll(notification, rule.actions, any(), rule, any()) } returns emptyMap()
        coEvery { ruleExecutionRepository.saveExecution(any(), any(), any()) } returns Result.success(Unit)

        // When: invoking the use case
        useCase.invoke(notification)

        // Then: no fields are persisted
        coVerify(exactly = 1) { ruleExecutionRepository.saveExecution(any(), any(), emptyList()) }
    }

    @Test
    fun `evaluation uses the notification's arrival time, not the provider's now`() = runTest(testDispatcher) {
        // Given: a Monday-only rule, a notification that arrived Monday 23:59 (UTC), and a clock that
        // already reads Tuesday 00:01
        val arrival = LocalDateTime.of(2026, 7, 6, 23, 59)
        val notification = createTestNotification(timestamp = arrival.atZone(zone).toInstant().toEpochMilli())
        val rule = createTestRule(id = "rule-1", conditions = listOf(createTestDayOfWeekCondition(days = setOf(DayOfWeek.MONDAY))))
        val realEngineUseCase = ProcessNotificationUseCase(
            deduplicator = deduplicator,
            notificationRepository = notificationRepository,
            ruleRepository = ruleRepository,
            ruleEngine = RuleEngine(),
            ruleExecutionRepository = ruleExecutionRepository,
            actionDispatcher = actionDispatcher,
            releaseTracker = releaseTracker,
            muteRepeatTracker = createTestMuteRepeatTracker(),
            userPreferencesRepository = userPreferencesRepository,
            ioDispatcher = testDispatcher,
        )
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.success(listOf(rule))
        coEvery { actionDispatcher.executeAll(any(), any(), any(), any(), any()) } returns emptyMap()
        coEvery { ruleExecutionRepository.saveExecution(any(), any(), any()) } returns Result.success(Unit)

        // When: evaluating
        val result = realEngineUseCase.evaluateAndPersist(notification)

        // Then: the Monday rule matched, since the arrival day (not "now") decides
        result.getOrThrow().size shouldBe 1
    }

    @Test
    fun `evaluation uses the stored capture offset, not the device zone`() = runTest(testDispatcher) {
        // Given: a Monday-only rule and a notification captured Tuesday 00:30 at UTC+02:00, i.e. Monday
        // 22:30Z: the capture-local day was Tuesday while the UTC day is Monday
        val capturedLocal = LocalDateTime.of(2026, 7, 7, 0, 30)
        val offset = java.time.ZoneOffset.ofHours(2)
        val notification = createTestNotification(timestamp = capturedLocal.toInstant(offset).toEpochMilli())
            .copy(utcOffsetMinutes = 120)
        val rule = createTestRule(id = "rule-1", conditions = listOf(createTestDayOfWeekCondition(days = setOf(DayOfWeek.MONDAY))))
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.success(listOf(rule))
        coEvery { actionDispatcher.executeAll(any(), any(), any(), any(), any()) } returns emptyMap()
        coEvery { ruleExecutionRepository.saveExecution(any(), any(), any()) } returns Result.success(Unit)

        // When: evaluating
        val result = useCase.evaluateAndPersist(notification)

        // Then: the Monday-only rule does not match, because the capture-local day was Tuesday
        result.getOrThrow().size shouldBe 0
    }

    @Test
    fun `flagged rule with extracted data redacts the notification's raw content exactly once`() = runTest(testDispatcher) {
        // Given: a matching, non-dry-run rule with deleteRawContentAfterExtraction enabled and an
        // enabled SAVE_DATA action that actually extracts a field
        val notification = createTestNotification(title = "ICA Kvantum", content = "ICA Kvantum 123", rawContent = "ICA Kvantum 123")
        val condition = createTestCondition(condition = MatchingCondition.TITLE, operator = MatchingOperator.CONTAINS, value = "ICA")
        val fields = listOf(createTestField(method = RuleField.ExtractionMethod.RegexPattern("\\d+")))
        val action = createTestAction(id = "action-1", type = ActionType.SAVE_DATA, isEnabled = true, fields = fields)
        val rule = createTestRule(id = "rule-1", deleteRawContentAfterExtraction = true, conditions = listOf(condition), actions = listOf(action))

        coEvery { deduplicator.isDuplicate(notification) } returns false
        coEvery { notificationRepository.saveNotification(notification) } returns Result.success(Unit)
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.success(listOf(rule))
        coEvery { actionDispatcher.executeAll(notification, rule.actions, any(), rule, any()) } returns mapOf("action-1" to ActionOutcome.SUCCESS)
        coEvery { ruleExecutionRepository.saveExecution(any(), any(), any()) } returns Result.success(Unit)
        coEvery { notificationRepository.redactContent(notification.id) } returns Result.success(Unit)

        // When: invoking the use case
        useCase.invoke(notification)

        // Then: redactContent is called exactly once for this notification
        coVerify(exactly = 1) { notificationRepository.redactContent(notification.id) }
    }

    @Test
    fun `flagged rule with no extracted data does not redact`() = runTest(testDispatcher) {
        // Given: a matching, non-dry-run rule with the flag enabled but no SAVE_DATA action, so
        // nothing is ever extracted
        val notification = createTestNotification(title = "ICA Kvantum")
        val condition = createTestCondition(condition = MatchingCondition.TITLE, operator = MatchingOperator.CONTAINS, value = "ICA")
        val action = createTestAction(id = "dismiss-1", type = ActionType.DISMISS_NOTIFICATION)
        val rule = createTestRule(id = "rule-1", deleteRawContentAfterExtraction = true, conditions = listOf(condition), actions = listOf(action))

        coEvery { deduplicator.isDuplicate(notification) } returns false
        coEvery { notificationRepository.saveNotification(notification) } returns Result.success(Unit)
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.success(listOf(rule))
        coEvery { actionDispatcher.executeAll(notification, rule.actions, any(), rule, any()) } returns mapOf("dismiss-1" to ActionOutcome.SUCCESS)
        coEvery { ruleExecutionRepository.saveExecution(any(), any(), any()) } returns Result.success(Unit)

        // When: invoking the use case
        useCase.invoke(notification)

        // Then: redactContent is never called - there's nothing extracted to keep instead
        coVerify(exactly = 0) { notificationRepository.redactContent(any()) }
    }

    @Test
    fun `flagged dry-run rule does not redact even though it would have extracted data`() = runTest(testDispatcher) {
        // Given: a matching dry-run rule with the flag enabled and fields that would extract data
        val notification = createTestNotification(title = "ICA Kvantum", content = "ICA Kvantum 123", rawContent = "ICA Kvantum 123")
        val condition = createTestCondition(condition = MatchingCondition.TITLE, operator = MatchingOperator.CONTAINS, value = "ICA")
        val fields = listOf(createTestField(method = RuleField.ExtractionMethod.RegexPattern("\\d+")))
        val action = createTestAction(id = "action-1", type = ActionType.SAVE_DATA, isEnabled = true, fields = fields)
        val rule = createTestRule(id = "rule-1", isDryRun = true, deleteRawContentAfterExtraction = true, conditions = listOf(condition), actions = listOf(action))

        coEvery { deduplicator.isDuplicate(notification) } returns false
        coEvery { notificationRepository.saveNotification(notification) } returns Result.success(Unit)
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.success(listOf(rule))
        coEvery { ruleExecutionRepository.saveExecution(any(), any(), any()) } returns Result.success(Unit)

        // When: invoking the use case
        useCase.invoke(notification)

        // Then: dry-run rules never act, and that includes never scrubbing raw content
        coVerify(exactly = 0) { notificationRepository.redactContent(any()) }
    }

    @Test
    fun `flag off does not redact even with extracted data`() = runTest(testDispatcher) {
        // Given: a matching rule extracting data but with deleteRawContentAfterExtraction off (default)
        val notification = createTestNotification(title = "ICA Kvantum", content = "ICA Kvantum 123", rawContent = "ICA Kvantum 123")
        val condition = createTestCondition(condition = MatchingCondition.TITLE, operator = MatchingOperator.CONTAINS, value = "ICA")
        val fields = listOf(createTestField(method = RuleField.ExtractionMethod.RegexPattern("\\d+")))
        val action = createTestAction(id = "action-1", type = ActionType.SAVE_DATA, isEnabled = true, fields = fields)
        val rule = createTestRule(id = "rule-1", conditions = listOf(condition), actions = listOf(action))

        coEvery { deduplicator.isDuplicate(notification) } returns false
        coEvery { notificationRepository.saveNotification(notification) } returns Result.success(Unit)
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.success(listOf(rule))
        coEvery { actionDispatcher.executeAll(notification, rule.actions, any(), rule, any()) } returns mapOf("action-1" to ActionOutcome.SUCCESS)
        coEvery { ruleExecutionRepository.saveExecution(any(), any(), any()) } returns Result.success(Unit)

        // When: invoking the use case
        useCase.invoke(notification)

        // Then: no redaction happens - the privacy flag is off
        coVerify(exactly = 0) { notificationRepository.redactContent(any()) }
    }

    @Test
    fun `multiple matches with only one flagged and extracting redacts exactly once`() = runTest(testDispatcher) {
        // Given: two matching rules for the same notification - one flagged and extracting data,
        // the other unflagged
        val notification = createTestNotification(title = "ICA Kvantum", content = "ICA Kvantum 123", rawContent = "ICA Kvantum 123")
        val condition = createTestCondition(condition = MatchingCondition.TITLE, operator = MatchingOperator.CONTAINS, value = "ICA")
        val fields = listOf(createTestField(method = RuleField.ExtractionMethod.RegexPattern("\\d+")))
        val flaggedAction = createTestAction(id = "action-1", type = ActionType.SAVE_DATA, isEnabled = true, fields = fields)
        val flaggedRule = createTestRule(id = "rule-1", deleteRawContentAfterExtraction = true, conditions = listOf(condition), actions = listOf(flaggedAction))
        val plainAction = createTestAction(id = "dismiss-1", type = ActionType.DISMISS_NOTIFICATION)
        val plainRule = createTestRule(id = "rule-2", conditions = listOf(condition), actions = listOf(plainAction))

        coEvery { deduplicator.isDuplicate(notification) } returns false
        coEvery { notificationRepository.saveNotification(notification) } returns Result.success(Unit)
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.success(listOf(flaggedRule, plainRule))
        coEvery { actionDispatcher.executeAll(notification, flaggedRule.actions, any(), flaggedRule, any()) } returns mapOf("action-1" to ActionOutcome.SUCCESS)
        coEvery { actionDispatcher.executeAll(notification, plainRule.actions, any(), plainRule, any()) } returns mapOf("dismiss-1" to ActionOutcome.SUCCESS)
        coEvery { ruleExecutionRepository.saveExecution(any(), any(), any()) } returns Result.success(Unit)
        coEvery { notificationRepository.redactContent(notification.id) } returns Result.success(Unit)

        // When: invoking the use case
        useCase.invoke(notification)

        // Then: redaction happens exactly once, not once per qualifying match
        coVerify(exactly = 1) { notificationRepository.redactContent(notification.id) }
    }

    @Test
    fun `getRulesForApp failure propagates as a failed result`() = runTest(testDispatcher) {
        // Given: a saved notification whose rule lookup fails
        val notification = createTestNotification()
        val exception = RuntimeException("rule lookup error")
        coEvery { deduplicator.isDuplicate(notification) } returns false
        coEvery { notificationRepository.saveNotification(notification) } returns Result.success(Unit)
        coEvery { ruleRepository.getRulesForApp(notification.packageName) } returns Result.failure(exception)

        // When: invoking the use case
        val result = useCase.invoke(notification)

        // Then: the failure propagates
        result.isFailure shouldBe true
        result.exceptionOrNull() shouldBe exception
    }
}
