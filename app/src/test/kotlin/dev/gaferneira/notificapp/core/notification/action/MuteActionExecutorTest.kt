package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.testutil.createTestAction
import dev.gaferneira.notificapp.testutil.createTestNotification
import dev.gaferneira.notificapp.testutil.createTestReleaseTracker
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class MuteActionExecutorTest {

    private val controller = mockk<SystemNotificationController>(relaxed = true) {
        every { isDismissable("sbn-key") } returns true
    }
    private val holder = SystemNotificationControllerHolder()
    private val releaseTracker = createTestReleaseTracker()
    private val executor = MuteActionExecutor(holder, releaseTracker)
    private val action = createTestAction(type = ActionType.MUTE_NOTIFICATION)

    private suspend fun execute(sbnKey: String? = "sbn-key") = executor.execute(createTestNotification(sbnKey = sbnKey), action, ExtractedFields.EMPTY)

    @Test
    fun `disconnected listener yields SKIPPED without expecting a repost`() = runTest {
        execute() shouldBe ActionOutcome.SKIPPED

        releaseTracker.isPending("sbn-key") shouldBe false
    }

    @Test
    fun `notification without sbnKey yields SKIPPED without muting`() = runTest {
        holder.set(controller)

        execute(sbnKey = null) shouldBe ActionOutcome.SKIPPED

        verify(exactly = 0) { controller.mute(any()) }
    }

    @Test
    fun `a notification that is gone or ongoing yields SKIPPED without muting`() = runTest {
        holder.set(controller)
        every { controller.isDismissable("sbn-key") } returns false

        execute() shouldBe ActionOutcome.SKIPPED

        verify(exactly = 0) { controller.mute(any()) }
        releaseTracker.isPending("sbn-key") shouldBe false
    }

    @Test
    fun `requesting the mute yields SUCCESS and expects the repost`() = runTest {
        holder.set(controller)

        execute() shouldBe ActionOutcome.SUCCESS

        verify(exactly = 1) { controller.mute("sbn-key") }
        releaseTracker.isPending("sbn-key") shouldBe true
    }

    @Test
    fun `a throwing request yields FAILED and stops expecting a repost`() = runTest {
        holder.set(controller)
        every { controller.mute("sbn-key") } throws SecurityException("not bound")

        execute() shouldBe ActionOutcome.FAILED

        releaseTracker.isPending("sbn-key") shouldBe false
    }

    @Test
    fun `a repost that never comes stops being expected after a minute`() = runTest {
        var now = 0L
        val tracker = SnoozeReleaseTracker(mockk { every { nowEpochMillis() } answers { now } })
        holder.set(controller)
        MuteActionExecutor(holder, tracker).execute(createTestNotification(sbnKey = "sbn-key"), action, ExtractedFields.EMPTY)

        now = MUTE_SNOOZE_MILLIS + 60_000L
        tracker.isPending("sbn-key") shouldBe true

        now += 1
        tracker.isPending("sbn-key") shouldBe false
    }
}
