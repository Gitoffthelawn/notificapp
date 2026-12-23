package dev.gaferneira.notificapp.core.notification.action

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationMuteWindowTest {

    /** Every value sent to the system, in order: `true` requests the hint, `false` releases it. */
    private val calls = mutableListOf<Boolean>()

    private fun TestScope.window() = NotificationMuteWindow(this) { calls += it }

    private fun TestScope.advance(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }

    @Test
    fun `without a repost the hint is held until the safety timeout`() = runTest {
        val window = window()

        window.mute("a")
        calls shouldBe listOf(true)

        advance(MUTE_TIMEOUT_MILLIS - 1)
        calls shouldBe listOf(true)

        advance(1)
        calls shouldBe listOf(true, false)
    }

    @Test
    fun `the repost releases the hint a short margin later`() = runTest {
        val window = window()
        window.mute("a")
        advance(800)

        window.onPosted("a")
        advance(MUTE_RELEASE_MARGIN_MILLIS - 1)
        calls shouldBe listOf(true)

        advance(1)
        calls shouldBe listOf(true, false)
    }

    @Test
    fun `later posts of a reposted key do not extend the margin`() = runTest {
        val window = window()
        window.mute("a")
        window.onPosted("a")
        advance(MUTE_RELEASE_MARGIN_MILLIS - 1)

        window.onPosted("a")
        advance(1)

        calls shouldBe listOf(true, false)
    }

    @Test
    fun `a post of another notification is ignored`() = runTest {
        val window = window()
        window.mute("a")

        window.onPosted("b")
        advance(MUTE_RELEASE_MARGIN_MILLIS)

        calls shouldBe listOf(true)
        window.release()
    }

    @Test
    fun `the hint stays while another muted notification has not been reposted`() = runTest {
        val window = window()
        window.mute("a")
        window.mute("b")

        window.onPosted("a")
        advance(MUTE_RELEASE_MARGIN_MILLIS)
        calls shouldBe listOf(true, true)

        window.onPosted("b")
        advance(MUTE_RELEASE_MARGIN_MILLIS)
        calls shouldBe listOf(true, true, false)
    }

    @Test
    fun `muting a key again restarts its timeout and the earlier release never fires`() = runTest {
        val window = window()
        window.mute("a")
        window.onPosted("a")

        window.mute("a")
        advance(MUTE_TIMEOUT_MILLIS - 1)
        calls shouldBe listOf(true, true)

        advance(1)
        calls shouldBe listOf(true, true, false)
    }

    @Test
    fun `cancelling the only pending mute releases at once`() = runTest {
        val window = window()
        window.mute("a")

        window.cancel("a")
        advanceUntilIdle()

        calls shouldBe listOf(true, false)
    }

    @Test
    fun `cancelling one mute keeps the hint for the others`() = runTest {
        val window = window()
        window.mute("a")
        window.mute("b")

        window.cancel("a")

        calls shouldBe listOf(true, true)
        window.release()
    }

    @Test
    fun `release frees the hint at once and only once`() = runTest {
        val window = window()
        window.mute("a")
        window.mute("b")

        window.release()
        advanceUntilIdle()
        window.release()

        calls shouldBe listOf(true, true, false)
    }

    @Test
    fun `release without a mute does nothing`() = runTest {
        window().release()

        calls shouldBe emptyList()
    }

    @Test
    fun `a cancelled scope never requests a hint it could not release`() = runTest {
        val scope = CoroutineScope(coroutineContext + Job())
        val window = NotificationMuteWindow(scope) { calls += it }
        scope.cancel()

        window.mute("a")

        calls shouldBe emptyList()
    }

    @Test
    fun `a failing release does not propagate`() = runTest {
        val window = NotificationMuteWindow(this) { muted -> if (!muted) throw SecurityException("disconnected") else calls += muted }

        window.mute("a")
        advanceUntilIdle()

        calls shouldBe listOf(true)
    }
}
