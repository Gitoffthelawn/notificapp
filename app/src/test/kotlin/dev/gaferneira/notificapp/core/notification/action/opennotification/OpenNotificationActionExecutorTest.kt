package dev.gaferneira.notificapp.core.notification.action.opennotification

import android.app.PendingIntent
import dev.gaferneira.notificapp.core.notification.action.SystemNotificationController
import dev.gaferneira.notificapp.core.notification.action.SystemNotificationControllerHolder
import dev.gaferneira.notificapp.core.notification.action.quickactions.OriginalContentIntent
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ExtractedFields
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.testutil.createTestNotification
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.Called
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class OpenNotificationActionExecutorTest {
    private val key = "source-key"
    private val notification = createTestNotification(sbnKey = key)
    private val target = object : OriginalContentIntent {}
    private val holder = SystemNotificationControllerHolder()
    private val controller = mockk<SystemNotificationController> {
        every { originalContentIntent(key) } returns target
    }
    private val capability = mockk<OpenNotificationCapability>(relaxed = true)
    private val platform = mockk<OpenNotificationPlatform>(relaxUnitFun = true) {
        every { isActivity(target) } returns true
        every { isLockedOrLocking() } returns false
    }
    private val direct = mockk<OpenNotificationDirectLauncher>(relaxUnitFun = true)
    private val prompt = mockk<OpenNotificationPromptNotifier>()
    private val executor = OpenNotificationActionExecutor(holder, platform, capability, direct, prompt)

    init {
        holder.set(controller)
    }

    private suspend fun execute(behavior: LockedBehavior = LockedBehavior.ASK) = executor.execute(notification, RuleAction.createOpenNotification("open", behavior), ExtractedFields.EMPTY)

    @Test
    fun `re-evaluation without a source key skips`() = runTest {
        executor.execute(notification.copy(sbnKey = null), RuleAction.createOpenNotification("open"), ExtractedFields.EMPTY) shouldBe ActionOutcome.SKIPPED
        verify(exactly = 0) { controller.originalContentIntent(any()) }
    }

    @Test
    fun `disconnected listener skips`() = runTest {
        holder.set(null)

        execute() shouldBe ActionOutcome.SKIPPED
    }

    @Test
    fun `missing target or removed source skips`() = runTest {
        every { controller.originalContentIntent(key) } returns null

        execute() shouldBe ActionOutcome.SKIPPED
    }

    @Test
    fun `non activity sends without consulting lock or capabilities`() = runTest {
        every { platform.isActivity(target) } returns false

        execute(LockedBehavior.SKIP) shouldBe ActionOutcome.SUCCESS

        verify(exactly = 1) { platform.send(target) }
        verify(exactly = 0) { platform.isLockedOrLocking() }
        verify { capability wasNot Called }
    }

    @Test
    fun `locked skip does not launch or post`() = runTest {
        every { platform.isLockedOrLocking() } returns true
        every { capability.canOpenDirectly() } returns true

        execute(LockedBehavior.SKIP) shouldBe ActionOutcome.SKIPPED

        verify { direct wasNot Called }
        verify { prompt wasNot Called }
    }

    @Test
    fun `direct handoff succeeds while locked with ask`() = runTest {
        every { platform.isLockedOrLocking() } returns true
        every { capability.canOpenDirectly() } returns true

        execute() shouldBe ActionOutcome.SUCCESS

        verify(exactly = 1) { direct.launch(target, notification.appName, LockedBehavior.ASK) }
        verify { prompt wasNot Called }
    }

    @Test
    fun `direct handoff carries skip so the activity can recheck the lock`() = runTest {
        every { capability.canOpenDirectly() } returns true

        execute(LockedBehavior.SKIP) shouldBe ActionOutcome.SUCCESS

        verify(exactly = 1) { direct.launch(target, notification.appName, LockedBehavior.SKIP) }
    }

    @Test
    fun `prompt handoff succeeds with the original handle`() = runTest {
        every { capability.canPrompt() } returns true
        every { prompt.post(key, notification.appName, notification.title, target, OpenAlertKind.Notification) } returns true

        execute() shouldBe ActionOutcome.SUCCESS
    }

    @Test
    fun `blocked prompt skips even if blocked after planning`() = runTest {
        execute() shouldBe ActionOutcome.SKIPPED
        verify { prompt wasNot Called }

        every { capability.canPrompt() } returns true
        every { prompt.post(key, notification.appName, notification.title, target, OpenAlertKind.Notification) } returns false
        execute() shouldBe ActionOutcome.SKIPPED
    }

    @Test
    fun `cancelled pending intent fails`() = runTest {
        every { platform.isActivity(target) } returns false
        every { platform.send(target) } throws mockk<PendingIntent.CanceledException>()

        execute() shouldBe ActionOutcome.FAILED
    }

    @Test
    fun `launch exception fails`() = runTest {
        every { capability.canOpenDirectly() } returns true
        every { direct.launch(any(), any(), any()) } throws IllegalStateException()

        execute() shouldBe ActionOutcome.FAILED
    }

    @Test
    fun `coroutine cancellation propagates`() = runTest {
        every { controller.originalContentIntent(key) } throws CancellationException()

        shouldThrow<CancellationException> { execute() }
    }
}
