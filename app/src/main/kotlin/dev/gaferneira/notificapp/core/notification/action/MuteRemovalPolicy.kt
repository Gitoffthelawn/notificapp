package dev.gaferneira.notificapp.core.notification.action

/** What the removal of a notification says about whether the user saw its conversation. */
enum class MuteRemovalSignal {
    /** A click, a swipe or clear all. */
    READ_BY_USER,

    /** The app took it down: probably read there, unless it posts again right away. */
    REMOVED_BY_APP,
}

internal object MuteRemovalPolicy {
    // NotificationListenerService reason values, mirrored here for JVM use.
    private const val REASON_CLICK = 1
    private const val REASON_CANCEL = 2
    private const val REASON_CANCEL_ALL = 3
    private const val REASON_APP_CANCEL = 8
    private const val REASON_APP_CANCEL_ALL = 9
    private const val REASON_GROUP_SUMMARY_CANCELED = 12

    /**
     * Null when the removal says nothing, above all for a snooze (how a mute takes a notification down for a
     * moment) and for a cancel by a listener, this app included.
     */
    fun signalFor(reason: Int): MuteRemovalSignal? = when (reason) {
        REASON_CLICK, REASON_CANCEL, REASON_CANCEL_ALL -> MuteRemovalSignal.READ_BY_USER
        REASON_APP_CANCEL, REASON_APP_CANCEL_ALL, REASON_GROUP_SUMMARY_CANCELED -> MuteRemovalSignal.REMOVED_BY_APP
        else -> null
    }
}
