package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.core.notification.action.alarm.AlarmTimeoutScheduler
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AlarmTimeoutSchedulerTest {
    @Test
    fun `timeout fires once after configured duration`() = runTest {
        val scheduler = AlarmTimeoutScheduler(StandardTestDispatcher(testScheduler))
        var calls = 0
        scheduler.start(60) { calls++ }
        advanceTimeBy(59_999)
        calls shouldBe 0
        advanceTimeBy(1)
        runCurrent()
        calls shouldBe 1
        advanceTimeBy(120_000)
        calls shouldBe 1
        scheduler.close()
    }

    @Test
    fun `replacement and cancellation prevent stale timeouts`() = runTest {
        val scheduler = AlarmTimeoutScheduler(StandardTestDispatcher(testScheduler))
        var first = 0
        var second = 0
        scheduler.start(10) { first++ }
        advanceTimeBy(9_000)
        scheduler.start(10) { second++ }
        advanceTimeBy(9_999)
        first shouldBe 0
        second shouldBe 0
        scheduler.cancel()
        advanceTimeBy(20_000)
        second shouldBe 0
        scheduler.close()
    }

    @Test
    fun `never disables timeout and snooze restart gets full duration`() = runTest {
        val scheduler = AlarmTimeoutScheduler(StandardTestDispatcher(testScheduler))
        var calls = 0
        scheduler.start(0) { calls++ }
        advanceTimeBy(60_000)
        scheduler.start(10) { calls++ }
        advanceTimeBy(9_000)
        scheduler.cancel()
        advanceTimeBy(60_000)
        scheduler.start(10) { calls++ }
        advanceTimeBy(9_999)
        calls shouldBe 0
        advanceTimeBy(1)
        runCurrent()
        calls shouldBe 1
        scheduler.close()
    }
}
