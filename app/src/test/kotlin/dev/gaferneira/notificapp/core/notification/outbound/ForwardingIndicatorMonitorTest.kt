package dev.gaferneira.notificapp.core.notification.outbound

import android.app.Application
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.repository.OutboundSendCounter
import dev.gaferneira.notificapp.testutil.createTestRule
import dev.gaferneira.notificapp.testutil.fakes.FakeRuleRepository
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import javax.inject.Provider

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ForwardingIndicatorMonitorTest {
    @Test
    fun `calendar broadcasts refresh the count without rule changes or sends`() = runTest {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val rule = createTestRule(actions = listOf(RuleAction.createSendWebhook("action", "hook")))
        val counter = mockk<OutboundSendCounter>()
        val notifier = mockk<ForwardingIndicatorNotifier>(relaxUnitFun = true)
        val reconcile = ReconcileForwardingIndicatorUseCase(FakeRuleRepository(listOf(rule)), counter, notifier)
        coEvery { counter.count(any()) } returns Result.success(12)
        ForwardingIndicatorMonitor(application, Provider { reconcile }, StandardTestDispatcher(testScheduler)).start()
        testScheduler.runCurrent()
        verify(exactly = 1) { notifier.show(1, 12) }

        listOf(Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)
            .forEachIndexed { index, action ->
                coEvery { counter.count(any()) } returns Result.success(index)
                application.sendBroadcast(Intent(action))
                shadowOf(Looper.getMainLooper()).idle()
                testScheduler.runCurrent()

                verify(exactly = 1) { notifier.show(1, index) }
            }
    }
}
