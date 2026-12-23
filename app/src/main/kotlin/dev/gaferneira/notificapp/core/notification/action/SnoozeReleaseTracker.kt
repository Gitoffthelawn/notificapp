package dev.gaferneira.notificapp.core.notification.action

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks notifications expected to reappear after [SnoozeActionExecutor] issues a duration or
 * scheduled snooze, or after [MuteActionExecutor] snoozes one for a moment. The next post for a
 * pending key is treated as the release, leaving the notification visible without running its rules
 * again.
 *
 * Each entry expires after the snooze delay plus a margin equal to the greater of
 * [EXPIRY_MARGIN_MS] and the delay itself, or the margin given to [markPending]. The listener calls [clear] when it observes a removal
 * for a reason other than snoozing. If a release never arrives, [markPending] prunes expired
 * entries and [consumeIfPending] discards an expired entry for the requested key.
 *
 * Mirrors [dev.gaferneira.notificapp.core.notification.NotificationDeduplicator]'s in-memory,
 * mutex-guarded pattern rather than adding persistence for what is inherently transient state. If
 * the listener service process dies between [markPending] and the repost, that one checkpoint's
 * release is treated as a fresh match and re-batched to the next checkpoint instead of shown -
 * self-correcting on the next cycle, same accepted risk class as the deduplicator's cache.
 */
@Singleton
class SnoozeReleaseTracker @Inject constructor(
    private val timeProvider: CurrentTimeProvider,
) {
    private val pendingUntil = mutableMapOf<String, Long>()
    private val mutex = Mutex()

    /**
     * Mark [sbnKey] as expected to reappear from a scheduled release after [snoozeDelayMs]. Call
     * only after a snooze was actually issued. The entry expires [marginMs] after the expected release.
     */
    suspend fun markPending(
        sbnKey: String,
        snoozeDelayMs: Long,
        marginMs: Long = maxOf(EXPIRY_MARGIN_MS, snoozeDelayMs),
    ) = mutex.withLock {
        val now = timeProvider.nowEpochMillis()
        pendingUntil.values.removeAll { it < now }
        pendingUntil[sbnKey] = now + snoozeDelayMs + marginMs
    }

    /** Drop the release expectation for a removed notification. */
    suspend fun clear(sbnKey: String) {
        mutex.withLock { pendingUntil.remove(sbnKey) }
    }

    /** Whether a release of [sbnKey] is still expected, that is, a snooze was issued for it. Does not consume it. */
    suspend fun isPending(sbnKey: String): Boolean = mutex.withLock {
        val deadline = pendingUntil[sbnKey] ?: return@withLock false
        deadline >= timeProvider.nowEpochMillis()
    }

    /** If [sbnKey] was marked pending and has not expired, clear it and return true. Otherwise return false. */
    suspend fun consumeIfPending(sbnKey: String): Boolean = mutex.withLock {
        val deadline = pendingUntil.remove(sbnKey) ?: return@withLock false
        deadline >= timeProvider.nowEpochMillis()
    }

    companion object {
        /**
         * Minimum slack after the expected release. Doze maintenance windows and alarm batching
         * can defer a release by tens of minutes. A missed release can repeatedly re-snooze and
         * hide the notification. A stale flag can leave one genuinely new same-key match visible
         * without applying its rules.
         */
        const val EXPIRY_MARGIN_MS = 60 * 60_000L
    }
}
