package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.core.notification.action.quickactions.OriginalContentIntent
import dev.gaferneira.notificapp.domain.model.TapActionTarget

/**
 * Narrow interface over the Android system notification operations that action executors need.
 *
 * Implemented by `NotificappListenerService` (the only component that can call
 * `cancelNotification`/`snoozeNotification`, inherited from `NotificationListenerService`) and
 * published to [SystemNotificationControllerHolder] while the listener is connected.
 */
interface SystemNotificationController {
    fun cancel(sbnKey: String)
    fun snooze(sbnKey: String, durationMs: Long)

    /**
     * Silences the live notification [sbnKey] and returns at once. It asks Android to suppress notification
     * sound and vibration, then snoozes the notification for [MUTE_SNOOZE_MILLIS]: the removal stops the
     * alert already playing, and the suppression keeps the repost silent. Neither step is enough alone.
     * The suppression is device-wide, so another alert arriving meanwhile is silenced too, and Android may
     * not honour it.
     */
    fun mute(sbnKey: String)

    /**
     * The notifications [packageName] has in the shade right now, or null when Android does not say. May throw,
     * like any read of `activeNotifications`.
     */
    fun liveNotifications(packageName: String): List<LiveNotification>?

    /**
     * Whether the notification identified by [sbnKey] is still live and may be cleared by the
     * listener (`StatusBarNotification.isClearable`, which is false for ongoing / no-clear
     * notifications such as media players or foreground-service notices). `cancelNotification` is a
     * silent no-op on those, so callers use this to report SKIPPED instead of a false SUCCESS.
     *
     * @return `false` when the notification is not clearable or is no longer in `activeNotifications`.
     */
    fun isDismissable(sbnKey: String): Boolean

    /**
     * Reply to the notification identified by [sbnKey] using its Android direct-reply
     * (`RemoteInput`) action, if it has one.
     *
     * This is inherently fragile: only apps that expose a `Notification.Action` with a non-empty
     * `RemoteInput` support it, the notification must still be live (present in
     * `activeNotifications`), and delivering the built `PendingIntent` can fail for reasons outside
     * our control (the target app crashed, revoked the pending intent, etc). None of that is a bug
     * in this app - it's the nature of poking another app's notification via a reply action it may
     * or may not have wired up - so this never throws to the caller.
     *
     * @return `true` if a reply was actually dispatched, `false` if the notification has no usable
     * reply action, is no longer live, or dispatch failed for any reason.
     */
    fun reply(sbnKey: String, text: String): Boolean

    /** Returns the current source body-tap target if the notification is still live. */
    fun originalContentIntent(sbnKey: String): OriginalContentIntent? = null

    /** Dispatches the first live button matching [target]. Dispatch exceptions propagate to the executor. */
    fun tapAction(sbnKey: String, target: TapActionTarget): TapResult
}

/**
 * One notification in the shade, reduced to what decides whether a keep-latest action takes it down.
 *
 * @property conversation Built as for captured notifications, see [conversationKey]
 * @property isClearable False for ongoing and no-clear notifications, which a listener cannot cancel
 */
data class LiveNotification(
    val sbnKey: String,
    val conversation: ConversationKey,
    val postTime: Long,
    val isClearable: Boolean,
    val isGroupSummary: Boolean,
)

enum class TapResult {
    Tapped,
    ListenerDisconnected,
    NotificationGone,
    NoMatch,

    /** The matched button requires authentication and the device is locked. */
    RequiresUnlock,
}
