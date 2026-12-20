package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.core.notification.action.alarm.LatestOnlyPreparer
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LatestOnlyPreparerTest {

    // Keep runTest's scheduler out of the scope context so IO can use its own scheduler.
    private fun TestScope.preparer(io: TestCoroutineScheduler) = LatestOnlyPreparer<String>(
        CoroutineScope(coroutineContext.job + StandardTestDispatcher(testScheduler)),
        StandardTestDispatcher(io),
    )

    @Test
    fun `prepares on IO and delivers the result on main`() = runTest(StandardTestDispatcher()) {
        val io = TestCoroutineScheduler()
        val preparer = preparer(io)
        val events = mutableListOf<String>()

        preparer.start(
            prepare = { "sound".also { events += "prepared" } },
            release = { events += "released $it" },
            onReady = { events += "ready $it" },
        )
        runCurrent()
        events shouldBe emptyList<String>()
        io.runCurrent()
        events shouldBe listOf("prepared")
        runCurrent()
        events shouldBe listOf("prepared", "ready sound")
    }

    @Test
    fun `invalidate during preparation releases the sound without delivering it`() = runTest(StandardTestDispatcher()) {
        val io = TestCoroutineScheduler()
        val preparer = preparer(io)
        val released = mutableListOf<String>()
        val ready = mutableListOf<String?>()

        preparer.start(
            prepare = {
                launch { preparer.invalidate() }
                // Run the main command while the IO preparation is still on the stack.
                testScheduler.runCurrent()
                "sound"
            },
            release = { released += it },
            onReady = { ready += it },
        )
        runCurrent()
        io.runCurrent()
        runCurrent()
        released shouldBe emptyList<String>()
        io.runCurrent()
        runCurrent()

        released shouldBe listOf("sound")
        ready shouldBe emptyList<String?>()
    }

    @Test
    fun `starting a second request during preparation delivers only the second sound`() = runTest(StandardTestDispatcher()) {
        val io = TestCoroutineScheduler()
        val preparer = preparer(io)
        val released = mutableListOf<String>()
        val ready = mutableListOf<String?>()

        preparer.start(
            prepare = {
                launch {
                    preparer.start(
                        prepare = { "second" },
                        release = { released += it },
                        onReady = { ready += it },
                    )
                }
                testScheduler.runCurrent()
                "first"
            },
            release = { released += it },
            onReady = { ready += it },
        )
        runCurrent()
        io.runCurrent()
        runCurrent()
        io.runCurrent()
        runCurrent()

        released shouldBe listOf("first")
        ready shouldBe listOf("second")
    }

    @Test
    fun `preparation failure delivers null`() = runTest(StandardTestDispatcher()) {
        val io = TestCoroutineScheduler()
        val preparer = preparer(io)
        val released = mutableListOf<String>()
        val ready = mutableListOf<String?>()

        preparer.start(
            prepare = { error("Could not prepare sound") },
            release = { released += it },
            onReady = { ready += it },
        )
        runCurrent()
        io.runCurrent()
        runCurrent()

        released shouldBe emptyList<String>()
        ready shouldBe listOf<String?>(null)
    }
}
