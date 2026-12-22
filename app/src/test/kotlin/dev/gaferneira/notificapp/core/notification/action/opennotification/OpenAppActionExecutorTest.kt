package dev.gaferneira.notificapp.core.notification.action.opennotification

import dev.gaferneira.notificapp.core.notification.action.quickactions.OriginalContentIntent
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.AppInfo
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

class OpenAppActionExecutorTest {
    private val key = "source-key"
    private val app = AppInfo("com.example.auth", "Authenticator")
    private val notification = createTestNotification(sbnKey = key)
    private val target = object : OriginalContentIntent {}
    private val launchTargets = mockk<AppLaunchTargets> {
        every { target(app.packageName) } returns target
    }
    private val capability = mockk<OpenNotificationCapability>(relaxed = true)
    private val platform = mockk<OpenNotificationPlatform> {
        every { isActivity(target) } returns true
        every { isLockedOrLocking() } returns false
    }
    private val direct = mockk<OpenNotificationDirectLauncher>(relaxUnitFun = true)
    private val prompt = mockk<OpenNotificationPromptNotifier>()
    private val executor = OpenAppActionExecutor(launchTargets, OpenTargetDispatcher(platform, capability, direct, prompt))

    private suspend fun execute(behavior: LockedBehavior = LockedBehavior.ASK) = executor.execute(notification, RuleAction.createOpenApp("open", app, behavior), ExtractedFields.EMPTY)

    @Test
    fun `opens the chosen app directly under its own name`() = runTest {
        every { capability.canOpenDirectly() } returns true

        execute() shouldBe ActionOutcome.SUCCESS

        verify(exactly = 1) { direct.launch(target, app.name, LockedBehavior.ASK) }
    }

    @Test
    fun `posts an app alert naming the chosen app`() = runTest {
        every { capability.canPrompt() } returns true
        every { prompt.post(key, app.name, notification.title, target, OpenAlertKind.App(app.packageName)) } returns true

        execute() shouldBe ActionOutcome.SUCCESS
    }

    @Test
    fun `missing app or launcher activity skips`() = runTest {
        every { launchTargets.target(app.packageName) } returns null

        execute() shouldBe ActionOutcome.SKIPPED

        verify { direct wasNot Called }
        verify { prompt wasNot Called }
    }

    @Test
    fun `an action without an app and a notification without a key skip`() = runTest {
        val empty = RuleAction.createOpenApp("open", AppInfo("", ""))

        executor.execute(notification, empty, ExtractedFields.EMPTY) shouldBe ActionOutcome.SKIPPED
        executor.execute(notification.copy(sbnKey = null), RuleAction.createOpenApp("open", app), ExtractedFields.EMPTY) shouldBe ActionOutcome.SKIPPED
        verify { launchTargets wasNot Called }
    }

    @Test
    fun `locked skip does nothing`() = runTest {
        every { platform.isLockedOrLocking() } returns true

        execute(LockedBehavior.SKIP) shouldBe ActionOutcome.SKIPPED

        verify { direct wasNot Called }
        verify { prompt wasNot Called }
    }

    @Test
    fun `an exception while dispatching fails`() = runTest {
        every { capability.canOpenDirectly() } returns true
        every { direct.launch(any(), any(), any()) } throws IllegalStateException()

        execute() shouldBe ActionOutcome.FAILED
    }

    @Test
    fun `coroutine cancellation propagates`() = runTest {
        every { launchTargets.target(app.packageName) } throws CancellationException()

        shouldThrow<CancellationException> { execute() }
    }
}
