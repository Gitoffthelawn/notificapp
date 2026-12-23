package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionResultReason
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.ConversationId
import dev.gaferneira.notificapp.domain.model.KeepLatestScope
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.testutil.createTestNotification
import dev.gaferneira.notificapp.testutil.createTestRule
import dev.gaferneira.notificapp.testutil.fakes.FakeRuleExecutionRepository
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class KeepLatestActionExecutorTest {

    private val controller = mockk<SystemNotificationController>(relaxUnitFun = true)
    private val holder = SystemNotificationControllerHolder().apply { set(controller) }
    private val repository = FakeRuleExecutionRepository()
    private val executor = KeepLatestActionExecutor(holder, repository)
    private val rule = createTestRule(id = "rule")
    private val notification = createTestNotification(title = "Ana", sbnKey = "new", timestamp = 100L)

    private fun live(key: String, title: String = "Ana", postTime: Long = 50L) = LiveNotification(
        sbnKey = key,
        conversation = conversationKey(notification.packageName, null, title),
        postTime = postTime,
        isClearable = true,
        isGroupSummary = false,
    )

    private fun inShade(vararg notifications: LiveNotification, matched: Set<String> = notifications.map { it.sbnKey }.toSet()) {
        every { controller.liveNotifications(notification.packageName) } returns notifications.toList()
        repository.matchedKeys = mapOf("rule" to matched)
    }

    private suspend fun run(scope: KeepLatestScope = KeepLatestScope.CONVERSATION) = executor.explain(notification, RuleAction.createKeepLatest("keep", scope), rule)

    private val dismissed = ExplainedOutcome(ActionOutcome.SUCCESS, ActionResultReason.OLDER_DISMISSED)
    private val nothing = ExplainedOutcome(ActionOutcome.SUCCESS, ActionResultReason.NOTHING_OLDER)

    private fun verifyCancelled(vararg keys: String) {
        keys.forEach { verify(exactly = 1) { controller.cancel(it) } }
        verify(exactly = keys.size) { controller.cancel(any()) }
    }

    @Test
    fun `dismisses the older ones of the same conversation only`() = runTest {
        inShade(live("old", "Ana (2 messages)"), live("other", "Leo"), live("new", postTime = 100L))

        run() shouldBe dismissed
        verifyCancelled("old")
    }

    @Test
    fun `a shortcut id keeps conversations with one title apart`() = runTest {
        val message = notification.copy(conversationId = ConversationId("ana"))
        inShade(
            live("same").copy(conversation = conversationKey(message.packageName, ConversationId("ana"), "Ana typing")),
            live("twin").copy(conversation = conversationKey(message.packageName, ConversationId("other"), "Ana")),
        )

        executor.explain(message, RuleAction.createKeepLatest("keep"), rule) shouldBe dismissed
        verifyCancelled("same")
    }

    @Test
    fun `without a title or shortcut id no conversation is assumed`() = runTest {
        inShade(live("old", title = ""))

        executor.explain(notification.copy(title = null), RuleAction.createKeepLatest("keep"), rule) shouldBe nothing
        verifyCancelled()
    }

    @Test
    fun `the app scope dismisses older ones of any conversation`() = runTest {
        inShade(live("old"), live("other", "Leo"))

        run(KeepLatestScope.APP) shouldBe dismissed
        verifyCancelled("old", "other")
    }

    @Test
    fun `never dismisses its own key`() = runTest {
        inShade(live("new", postTime = 10L))

        run(KeepLatestScope.APP) shouldBe nothing
        verifyCancelled()
    }

    @Test
    fun `leaves a newer post alone`() = runTest {
        inShade(live("newer", postTime = 101L))

        run() shouldBe nothing
        verifyCancelled()
    }

    @Test
    fun `of two posts at the same instant only one side can dismiss the other`() = runTest {
        // Keys on both sides of "new": only the smaller one counts as older
        inShade(live("aaa", postTime = 100L), live("zzz", postTime = 100L))

        run() shouldBe dismissed
        verifyCancelled("aaa")
    }

    @Test
    fun `leaves ongoing notifications and group summaries`() = runTest {
        inShade(live("ongoing").copy(isClearable = false), live("summary").copy(isGroupSummary = true))

        run(KeepLatestScope.APP) shouldBe nothing
        verifyCancelled()
    }

    @Test
    fun `never dismisses what the rule did not match`() = runTest {
        inShade(live("mine"), live("unmatched"), matched = setOf("mine"))

        run() shouldBe dismissed
        verifyCancelled("mine")
    }

    @Test
    fun `nothing older is a success`() = runTest {
        inShade()

        run() shouldBe nothing
        verifyCancelled()
    }

    @Test
    fun `skips without a connected listener`() = runTest {
        holder.set(null)

        run() shouldBe ExplainedOutcome(ActionOutcome.SKIPPED)
    }

    @Test
    fun `skips without an SBN key`() = runTest {
        executor.explain(notification.copy(sbnKey = null), RuleAction.createKeepLatest("keep"), rule) shouldBe ExplainedOutcome(ActionOutcome.SKIPPED)
    }

    @Test
    fun `skips without a rule, which says what was matched`() = runTest {
        executor.explain(notification, RuleAction.createKeepLatest("keep"), null) shouldBe ExplainedOutcome(ActionOutcome.SKIPPED)
    }

    @Test
    fun `skips when Android does not say what is in the shade`() = runTest {
        every { controller.liveNotifications(any()) } returns null

        run() shouldBe ExplainedOutcome(ActionOutcome.SKIPPED)
    }

    @Test
    fun `is reported as failed when reading the shade throws`() = runTest {
        every { controller.liveNotifications(any()) } throws SecurityException("not allowed")
        val dispatcher = ActionDispatcher(mapOf(ActionType.KEEP_LATEST to javax.inject.Provider { executor }))

        val outcomes = dispatcher.executeAll(notification, listOf(RuleAction.createKeepLatest("keep")), rule = rule)

        outcomes shouldBe mapOf("keep" to ActionOutcome.FAILED)
    }
}
