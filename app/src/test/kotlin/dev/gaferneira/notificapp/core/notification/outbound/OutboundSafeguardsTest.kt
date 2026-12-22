package dev.gaferneira.notificapp.core.notification.outbound

import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.repository.OutboundSendCounter
import dev.gaferneira.notificapp.testutil.OutboundReviewStoreTestSupport
import dev.gaferneira.notificapp.testutil.createTestRule
import dev.gaferneira.notificapp.testutil.fakes.FakeRuleRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class OutboundSafeguardsTest : OutboundReviewStoreTestSupport() {
    private val webhook = RuleAction.createSendWebhook("a", "hook")
    private val armed = createTestRule(actions = listOf(webhook))
    private val indicator: ForwardingIndicatorNotifier = mockk(relaxUnitFun = true)
    private val alert: OutboundReviewNotifier = mockk()

    @Test
    fun `no rules cancels the indicator without posting`() = runTest {
        val counter: OutboundSendCounter = mockk()
        ReconcileForwardingIndicatorUseCase(FakeRuleRepository(), counter, indicator)()

        verify(exactly = 1) { indicator.cancel() }
        verify(exactly = 0) { indicator.show(any(), any()) }
    }

    @Test
    fun `only armed rules count toward the indicator`() = runTest {
        val rules = FakeRuleRepository(
            listOf(
                armed,
                armed.copy(id = "armed-2"),
                armed.copy(id = "dry", isDryRun = true),
                armed.copy(id = "inactive", isActive = false),
                createTestRule(id = "disabled", actions = listOf(webhook.copy(isEnabled = false))),
            ),
        )
        val counter: OutboundSendCounter = mockk()
        coEvery { counter.count(any()) } returns Result.success(12)

        ReconcileForwardingIndicatorUseCase(rules, counter, indicator)()

        verify(exactly = 1) { indicator.show(2, 12) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `rule observation refreshes only when the armed count changes`() = runTest {
        val rules = FakeRuleRepository(listOf(armed))
        val counter: OutboundSendCounter = mockk()
        coEvery { counter.count(any()) } returns Result.success(0)
        val reconcile = ReconcileForwardingIndicatorUseCase(rules, counter, indicator)

        backgroundScope.launch { reconcile.observeRules() }
        runCurrent()
        rules.updateRule(armed.copy(name = "Renamed"))
        runCurrent()
        rules.updateRule(armed.copy(isDryRun = true))
        runCurrent()

        verify(exactly = 1) { indicator.show(1, 0) }
        verify(exactly = 1) { indicator.cancel() }
    }

    @Test
    fun `every enqueue refreshes the count and concurrent first sends alert only once`() = runTest {
        val store = reviewStore()
        store.markPending(armed.id).getOrThrow()
        every { alert.post(armed, "Hook") } returns true
        val onSent = OnOutboundSentUseCase(store, ReconcileForwardingIndicatorUseCase(FakeRuleRepository(listOf(armed)), store, indicator), store, alert)

        coroutineScope {
            launch { onSent(armed, "Hook") }
            launch { onSent(armed, "Hook") }
        }

        verify { indicator.show(1, 2) }
        verify(exactly = 2) { indicator.show(1, any()) }
        verify(exactly = 1) { alert.post(armed, "Hook") }
    }

    @Test
    fun `reviewed rules refresh the indicator without alerting`() = runTest {
        val store = reviewStore()
        val onSent = OnOutboundSentUseCase(store, ReconcileForwardingIndicatorUseCase(FakeRuleRepository(listOf(armed)), store, indicator), store, alert)

        onSent(armed, "Hook")

        verify(exactly = 1) { indicator.show(1, 1) }
        verify(exactly = 0) { alert.post(any(), any()) }
    }
}
