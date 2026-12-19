package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.core.notification.action.alarm.AlarmRepeatScheduler
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AlarmRepeatSchedulerTest {

    private fun TestScope.scheduler() = AlarmRepeatScheduler(StandardTestDispatcher(testScheduler))

    @Test
    fun `repeats every interval until cancelled`() = runTest {
        // Given: a 60 s repeat
        val scheduler = scheduler()
        var ticks = 0
        scheduler.start(60) { ticks++ }

        // When: 3 minutes and a bit pass
        advanceTimeBy(59_000)
        ticks shouldBe 0
        advanceTimeBy(2_000)
        ticks shouldBe 1
        advanceTimeBy(125_000)

        // Then: it re-fired once per interval
        ticks shouldBe 3

        // And: no more ticks after cancel (e.g. user dismissed)
        scheduler.cancel()
        advanceTimeBy(600_000)
        ticks shouldBe 3
        scheduler.close()
    }

    @Test
    fun `quiet interval starts after the pass completes and replacement cancels waiting`() = runTest {
        val scheduler = scheduler()
        val pass = CompletableDeferred<Unit>()
        var ticks = 0
        scheduler.start(10, awaitPass = { pass.await() }) { ticks++ }
        advanceTimeBy(30_000)
        ticks shouldBe 0
        pass.complete(Unit)
        runCurrent()
        advanceTimeBy(9_999)
        ticks shouldBe 0
        advanceTimeBy(2)
        ticks shouldBe 1
        scheduler.start(0) { ticks++ }
        advanceTimeBy(30_000)
        ticks shouldBe 1
        scheduler.close()
    }

    @Test
    fun `cancel before a due tick is dispatched prevents it`() = runTest {
        // Given: a 60 s repeat whose first tick is due but not yet dispatched
        val scheduler = scheduler()
        var ticks = 0
        scheduler.start(60) { ticks++ }
        advanceTimeBy(60_000)
        ticks shouldBe 0

        // When: the alarm is dismissed before the dispatcher runs the due tick
        scheduler.cancel()
        runCurrent()
        advanceTimeBy(600_000)

        // Then: the due tick never rings
        ticks shouldBe 0
        scheduler.close()
    }

    @Test
    fun `interval zero schedules nothing`() = runTest {
        val scheduler = scheduler()
        var ticks = 0

        scheduler.start(0) { ticks++ }
        advanceTimeBy(3_600_000)

        ticks shouldBe 0
        scheduler.close()
    }

    @Test
    fun `interval zero cancels a running loop`() = runTest {
        val scheduler = scheduler()
        var ticks = 0
        scheduler.start(30) { ticks++ }
        advanceTimeBy(31_000)

        scheduler.start(0) { ticks++ }
        advanceTimeBy(300_000)

        ticks shouldBe 1
        scheduler.close()
    }

    @Test
    fun `interval below minimum is clamped to 10 seconds`() = runTest {
        val scheduler = scheduler()
        var ticks = 0
        scheduler.start(1) { ticks++ }

        advanceTimeBy(9_000)
        ticks shouldBe 0
        advanceTimeBy(2_000)
        ticks shouldBe 1
        scheduler.close()
    }

    @Test
    fun `starting again replaces the previous loop`() = runTest {
        val scheduler = scheduler()
        var first = 0
        var second = 0
        scheduler.start(10) { first++ }
        scheduler.start(10) { second++ }

        advanceTimeBy(25_000)

        first shouldBe 0
        second shouldBe 2
        scheduler.close()
    }

    @Test
    fun `close stops repeating`() = runTest {
        val scheduler = scheduler()
        var ticks = 0
        scheduler.start(10) { ticks++ }

        scheduler.close()
        advanceTimeBy(100_000)

        ticks shouldBe 0
    }
}
