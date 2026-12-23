package dev.gaferneira.notificapp.core.notification.action

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import timber.log.Timber

/** How long the hint outlives the repost: Android decides the alert after notifying listeners. */
const val MUTE_RELEASE_MARGIN_MILLIS = 500L

/** Releases the hint when the repost of a muted notification never comes. */
const val MUTE_TIMEOUT_MILLIS = 5_000L

/** How long the muted notification is snoozed: the removal is what cuts the sound already playing. */
const val MUTE_SNOOZE_MILLIS = 500L

/**
 * Thread-safe hold-and-release window over the listener's "disable notification effects" hint.
 *
 * The hint is held while any muted notification is still to be reposted. [mute] requests it without
 * suspending; [onPosted] releases that notification's share [MUTE_RELEASE_MARGIN_MILLIS] after its repost,
 * or [MUTE_TIMEOUT_MILLIS] does if no repost comes.
 *
 * @property scope Runs the delayed releases; its dispatcher also drives the delay
 * @property setMuted Requests (`true`) or releases (`false`) the system hint
 */
class NotificationMuteWindow(
    private val scope: CoroutineScope,
    private val setMuted: (Boolean) -> Unit,
) {
    private class Pending(val release: Job, val reposted: Boolean)

    private val pending = mutableMapOf<String, Pending>()

    /** Does nothing once [scope] is cancelled: the hint could never be released. */
    @Synchronized
    fun mute(key: String) {
        if (!scope.isActive) return
        setMuted(true)
        schedule(key, MUTE_TIMEOUT_MILLIS, reposted = false)
    }

    /** Call for every posted notification; only the first repost of a muted [key] matters. */
    @Synchronized
    fun onPosted(key: String) {
        if (pending[key]?.reposted == false) schedule(key, MUTE_RELEASE_MARGIN_MILLIS, reposted = true)
    }

    /** Drops the mute of [key], when its request failed. */
    @Synchronized
    fun cancel(key: String) {
        val removed = pending.remove(key) ?: return
        removed.release.cancel()
        unmuteIfIdle()
    }

    /** Releases an open window at once, for listener teardown. */
    @Synchronized
    fun release() {
        if (pending.isEmpty()) return
        pending.values.forEach { it.release.cancel() }
        pending.clear()
        unmuteIfIdle()
    }

    private fun schedule(key: String, delayMillis: Long, reposted: Boolean) {
        pending[key]?.release?.cancel()
        // Lazy, so the job is in the map before it can run.
        val job = scope.launch(start = CoroutineStart.LAZY) {
            delay(delayMillis)
            expire(key, coroutineContext.job)
        }
        pending[key] = Pending(job, reposted)
        job.start()
    }

    /** [job] identifies the release, for one that was already past its delay when superseded. */
    @Synchronized
    private fun expire(key: String, job: Job) {
        if (pending[key]?.release !== job) return
        pending.remove(key)
        unmuteIfIdle()
    }

    private fun unmuteIfIdle() {
        if (pending.isNotEmpty()) return
        runCatching { setMuted(false) }
            .onFailure { e -> Timber.w(e, "Failed to release the mute hint") }
    }
}
