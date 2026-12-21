package dev.gaferneira.notificapp.core.notification.action.quickactions

/** Cancels companions only for confirmed user or source-app removals. */
internal object CompanionRemovalPolicy {
    // NotificationListenerService reason values, mirrored here for JVM use.
    const val REASON_CLICK = 1
    const val REASON_CANCEL = 2
    const val REASON_CANCEL_ALL = 3
    const val REASON_APP_CANCEL = 8
    const val REASON_APP_CANCEL_ALL = 9
    const val REASON_LISTENER_CANCEL = 10
    const val REASON_LISTENER_CANCEL_ALL = 11
    const val REASON_GROUP_SUMMARY_CANCELED = 12
    const val REASON_SNOOZED = 18

    private val cancelReasons = setOf(REASON_CLICK, REASON_CANCEL, REASON_CANCEL_ALL, REASON_APP_CANCEL, REASON_APP_CANCEL_ALL, REASON_GROUP_SUMMARY_CANCELED)

    // A group summary cancelled by the user or source app cascades to its children, so it cancels
    // the companion too. Keep listener cancellations (including cancel-all), snoozes, and unknown reasons. The
    // companion's timeout bounds its lifetime when the removal reason is ambiguous.
    fun shouldCancel(reason: Int): Boolean = reason in cancelReasons
}
