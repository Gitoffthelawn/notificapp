package dev.gaferneira.notificapp.features.alarm.ui

/** What the full-screen alarm does with a key event. */
internal enum class AlarmVolumeKeyDecision {
    /** Let the system handle it (volume change, other keys). */
    PassThrough,

    /** Swallow it: the key-up or held repeat of a press that already dismissed the alarm. */
    Consume,

    /** Dismiss the ringing alarm. */
    Dismiss,
}

/**
 * Decides how a key event on the full-screen alarm is handled. Volume keys are taken only while the
 * alarm rings and the shortcut is enabled; otherwise the system adjusts the volume as usual.
 */
internal fun alarmVolumeKeyDecision(isVolumeKey: Boolean, isFirstDown: Boolean, enabled: Boolean, ringing: Boolean): AlarmVolumeKeyDecision = when {
    !isVolumeKey || !enabled || !ringing -> AlarmVolumeKeyDecision.PassThrough
    isFirstDown -> AlarmVolumeKeyDecision.Dismiss
    else -> AlarmVolumeKeyDecision.Consume
}
