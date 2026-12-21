package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.TapActionTarget
import dev.gaferneira.notificapp.testutil.createTestAction
import dev.gaferneira.notificapp.testutil.createTestNotification
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

class TapNotificationActionExecutorTest {

    private val controller = mockk<SystemNotificationController>()
    private val holder = SystemNotificationControllerHolder().apply { set(controller) }
    private val executor = TapNotificationActionExecutor(holder)
    private val notification = createTestNotification(sbnKey = "sbn-key")
    private val target = TapActionTarget.Position(2)
    private val action = RuleAction.createTapNotificationAction(id = "tap", target = target)

    @Test
    fun `missing sbnKey yields SKIPPED without calling the controller`() = runTest {
        val outcome = executor.execute(notification.copy(sbnKey = null), action, ExtractedFields.EMPTY)

        outcome shouldBe ActionOutcome.SKIPPED
        verify(exactly = 0) { controller.tapAction(any(), any()) }
    }

    @Test
    fun `missing target yields SKIPPED without calling the controller`() = runTest {
        val missingTarget = createTestAction(type = ActionType.TAP_NOTIFICATION_ACTION, config = emptyMap())

        val outcome = executor.execute(notification, missingTarget, ExtractedFields.EMPTY)

        outcome shouldBe ActionOutcome.SKIPPED
        verify(exactly = 0) { controller.tapAction(any(), any()) }
    }

    @Test
    fun `invalid target yields SKIPPED without calling the controller`() = runTest {
        val invalidTarget = RuleAction.createTapNotificationAction(id = "tap", target = TapActionTarget.Position(0))

        val outcome = executor.execute(notification, invalidTarget, ExtractedFields.EMPTY)

        outcome shouldBe ActionOutcome.SKIPPED
        verify(exactly = 0) { controller.tapAction(any(), any()) }
    }

    @Test
    fun `disconnected holder yields SKIPPED`() = runTest {
        holder.set(null)

        executor.execute(notification, action, ExtractedFields.EMPTY) shouldBe ActionOutcome.SKIPPED
        verify(exactly = 0) { controller.tapAction(any(), any()) }
    }

    @ParameterizedTest
    @EnumSource(value = TapResult::class, names = ["ListenerDisconnected", "NotificationGone", "NoMatch", "RequiresUnlock"])
    fun `controller skip results yield SKIPPED`(result: TapResult) = runTest {
        every { controller.tapAction("sbn-key", target) } returns result

        executor.execute(notification, action, ExtractedFields.EMPTY) shouldBe ActionOutcome.SKIPPED
        verify(exactly = 1) { controller.tapAction("sbn-key", target) }
    }

    @Test
    fun `dispatch passes the key and target and yields SUCCESS`() = runTest {
        every { controller.tapAction("sbn-key", target) } returns TapResult.Tapped

        executor.execute(notification, action, ExtractedFields.EMPTY) shouldBe ActionOutcome.SUCCESS
        verify(exactly = 1) { controller.tapAction("sbn-key", target) }
    }

    @Test
    fun `dispatch exception yields FAILED`() = runTest {
        every { controller.tapAction("sbn-key", target) } throws IllegalStateException("dispatch failed")

        executor.execute(notification, action, ExtractedFields.EMPTY) shouldBe ActionOutcome.FAILED
    }

    @Test
    fun `cancellation is rethrown`() = runTest {
        val cancellation = CancellationException("cancelled")
        every { controller.tapAction("sbn-key", target) } throws cancellation

        shouldThrow<CancellationException> {
            executor.execute(notification, action, ExtractedFields.EMPTY)
        } shouldBe cancellation
    }
}
