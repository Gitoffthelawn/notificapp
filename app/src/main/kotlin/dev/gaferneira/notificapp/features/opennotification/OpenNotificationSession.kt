package dev.gaferneira.notificapp.features.opennotification

import dev.gaferneira.notificapp.core.notification.action.opennotification.OPEN_NOTIFICATION_TIMEOUT_MS

/** Timing and send-once state for a single incoming target. Times use elapsed realtime. */
internal class OpenNotificationSession(
    val arrivedAt: Long,
    consumed: Boolean = false,
    attempts: Int = 0,
    automaticAt: Long? = null,
) {
    val expiresAt: Long = arrivedAt + OPEN_NOTIFICATION_TIMEOUT_MS

    var consumed: Boolean = consumed
        private set
    var attempts: Int = attempts
        private set
    var automaticAt: Long? = automaticAt
        private set

    /** No automatic unlock is left, so only the user can continue. */
    val needsManualUnlock: Boolean
        get() = attempts > 0 && automaticAt == null

    fun focused(now: Long) {
        if (attempts == 0 && automaticAt == null) automaticAt = now + FOCUS_DELAY_MS
    }

    fun lostFocus() {
        if (attempts == 0) automaticAt = null
    }

    fun startedDismissal(automatic: Boolean) {
        attempts = if (automatic) attempts + 1 else MAX_AUTOMATIC_ATTEMPTS
        automaticAt = null
    }

    fun dismissalCancelled(start: Long, now: Long, automatic: Boolean) {
        if (automatic && attempts == 1 && now - start < QUICK_CANCELLATION_MS) {
            automaticAt = now + RETRY_DELAY_MS
        }
    }

    fun consume(now: Long): Boolean {
        if (consumed || now >= expiresAt) return false
        consumed = true
        return true
    }

    private companion object {
        const val MAX_AUTOMATIC_ATTEMPTS = 2
        const val FOCUS_DELAY_MS = 500L
        const val QUICK_CANCELLATION_MS = 1_000L
        const val RETRY_DELAY_MS = 700L
    }
}
