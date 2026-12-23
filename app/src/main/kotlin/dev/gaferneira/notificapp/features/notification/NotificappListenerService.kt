package dev.gaferneira.notificapp.features.notification

import android.app.KeyguardManager
import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.NotificationListenerService.RankingMap
import android.service.notification.StatusBarNotification
import dagger.hilt.android.AndroidEntryPoint
import dev.gaferneira.notificapp.core.common.isBlockedPackage
import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.core.extraction.NotificationButtonMatcher
import dev.gaferneira.notificapp.core.notification.NotificationCaptureFilter
import dev.gaferneira.notificapp.core.notification.NotificationNormalizer
import dev.gaferneira.notificapp.core.notification.ProcessNotificationUseCase
import dev.gaferneira.notificapp.core.notification.action.CurrentTimeProvider
import dev.gaferneira.notificapp.core.notification.action.LiveNotification
import dev.gaferneira.notificapp.core.notification.action.MUTE_SNOOZE_MILLIS
import dev.gaferneira.notificapp.core.notification.action.MuteRemovalPolicy
import dev.gaferneira.notificapp.core.notification.action.MuteRepeatTracker
import dev.gaferneira.notificapp.core.notification.action.NetworkRetryDebouncer
import dev.gaferneira.notificapp.core.notification.action.NotificationMuteWindow
import dev.gaferneira.notificapp.core.notification.action.SnoozeReleaseTracker
import dev.gaferneira.notificapp.core.notification.action.SystemNotificationController
import dev.gaferneira.notificapp.core.notification.action.SystemNotificationControllerHolder
import dev.gaferneira.notificapp.core.notification.action.TapResult
import dev.gaferneira.notificapp.core.notification.action.alarm.AlarmController
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationPromptNotifier
import dev.gaferneira.notificapp.core.notification.action.quickactions.AndroidOriginalContentIntent
import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionNotifier
import dev.gaferneira.notificapp.core.notification.action.quickactions.CompanionRemovalPolicy
import dev.gaferneira.notificapp.core.notification.action.quickactions.OriginalContentIntent
import dev.gaferneira.notificapp.domain.model.TapActionTarget
import dev.gaferneira.notificapp.domain.repository.SelectedAppRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * Android NotificationListenerService that captures notifications from user-selected apps.
 *
 * This service listens for new notifications, filters them based on user preferences,
 * normalizes them, and stores them in the database for processing.
 */
@AndroidEntryPoint
class NotificappListenerService :
    NotificationListenerService(),
    SystemNotificationController {

    @Inject
    lateinit var selectedAppRepository: SelectedAppRepository

    @Inject
    lateinit var normalizer: NotificationNormalizer

    @Inject
    lateinit var timeProvider: CurrentTimeProvider

    @Inject
    lateinit var processNotificationUseCase: ProcessNotificationUseCase

    @Inject
    lateinit var snoozeReleaseTracker: SnoozeReleaseTracker

    @Inject
    lateinit var muteRepeatTracker: MuteRepeatTracker

    @Inject
    lateinit var systemNotificationControllerHolder: SystemNotificationControllerHolder

    @Inject
    lateinit var alarmController: AlarmController

    @Inject
    lateinit var companionNotifier: CompanionNotifier

    @Inject
    lateinit var openNotificationPromptNotifier: OpenNotificationPromptNotifier

    @Inject
    lateinit var networkRetryDebouncer: NetworkRetryDebouncer

    @Inject
    @field:Dispatcher(DispatcherType.IO)
    lateinit var ioDispatcher: CoroutineDispatcher

    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private lateinit var serviceScope: CoroutineScope

    private lateinit var muteWindow: NotificationMuteWindow

    // Written from a coroutine on serviceScope, read from onNotificationPosted() on the system's
    // binder thread - @Volatile ensures the binder thread sees the latest published set.
    @Volatile
    private var enabledPackageNames: Set<String> = emptySet()

    override fun onCreate() {
        super.onCreate()
        serviceScope = CoroutineScope(SupervisorJob() + ioDispatcher)
        muteWindow = NotificationMuteWindow(serviceScope) { muted ->
            requestListenerHints(if (muted) HINT_HOST_DISABLE_NOTIFICATION_EFFECTS else 0)
        }
        Timber.d("NotificationListenerService created")

        // Observe enabled apps
        serviceScope.launch {
            selectedAppRepository.observeEnabledApps()
                .catch { e -> Timber.e(e, "Enabled-apps observation failed; keeping last known list") }
                .collect { apps ->
                    enabledPackageNames = apps.mapTo(mutableSetOf()) { it.packageName }
                    Timber.d("Updated enabled apps: ${apps.size} apps")
                }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        systemNotificationControllerHolder.set(this)
        registerNetworkCallback()
        Timber.d("NotificationListenerService connected")
    }

    override fun onListenerDisconnected() {
        muteWindow.release()
        super.onListenerDisconnected()
        systemNotificationControllerHolder.clear(this)
        unregisterNetworkCallback()
        Timber.d("NotificationListenerService disconnected")
    }

    override fun onDestroy() {
        muteWindow.release()
        super.onDestroy()
        systemNotificationControllerHolder.clear(this)
        unregisterNetworkCallback()
        serviceScope.cancel()
        Timber.d("NotificationListenerService destroyed")
    }

    /**
     * Retries waiting webhook deliveries once the default network is validated (e.g. back on home
     * Wi-Fi with internet). Triggering on `onAvailable` would fire before the network is usable.
     * Trade-off: an unvalidated LAN-only network never reports VALIDATED, so deliveries to it fall
     * back to the 15-minute retry cadence.
     */
    @Synchronized
    private fun registerNetworkCallback() {
        if (networkCallback != null) return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                if (networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                    networkRetryDebouncer.requestAutomaticRetry()
                }
            }
        }
        runCatching {
            (getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager)
                .registerDefaultNetworkCallback(callback)
            networkCallback = callback
        }.onFailure { e -> Timber.e(e, "Failed to register network callback") }
    }

    @Synchronized
    private fun unregisterNetworkCallback() {
        val callback = networkCallback ?: return
        networkCallback = null
        runCatching {
            (getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).unregisterNetworkCallback(callback)
        }.onFailure { e -> Timber.e(e, "Failed to unregister network callback") }
    }

    override fun cancel(sbnKey: String) = cancelNotification(sbnKey)

    override fun mute(sbnKey: String) {
        muteWindow.mute(sbnKey)
        runCatching { snoozeNotification(sbnKey, MUTE_SNOOZE_MILLIS) }
            .onFailure { muteWindow.cancel(sbnKey) }
            .getOrThrow()
    }

    override fun snooze(sbnKey: String, durationMs: Long) = snoozeNotification(sbnKey, durationMs)

    override fun liveNotifications(packageName: String): List<LiveNotification>? = activeNotifications
        ?.filter { it.packageName == packageName }
        ?.map { it.toLiveNotification() }

    override fun isDismissable(sbnKey: String): Boolean {
        val sbn = findActiveNotification(sbnKey)
        if (sbn == null) {
            Timber.d("Cannot clear notification $sbnKey: no longer live")
            return false
        }
        if (!sbn.isClearable) {
            Timber.d("Cannot clear notification $sbnKey: ongoing or no-clear")
        }
        return sbn.isClearable
    }

    override fun reply(sbnKey: String, text: String): Boolean {
        val (action, remoteInput) = findReplyAction(sbnKey) ?: return false

        return runCatching {
            val resultIntent = Intent()
            val results = Bundle().apply { putCharSequence(remoteInput.resultKey, text) }
            RemoteInput.addResultsToIntent(arrayOf(remoteInput), resultIntent, results)
            action.actionIntent.send(this, 0, resultIntent)
            Timber.d("Sent reply to notification $sbnKey")
        }.fold(
            onSuccess = { true },
            onFailure = { e ->
                Timber.e(e, "Failed to send reply to notification $sbnKey")
                false
            },
        )
    }

    /**
     * Look up the live [StatusBarNotification] for [sbnKey] and its first `Notification.Action`
     * with a non-empty `RemoteInput` - the pair [reply] needs to build and send the reply intent.
     * Returns null (logged) if the notification is no longer live or has no such action.
     */
    private fun findReplyAction(sbnKey: String): Pair<Notification.Action, RemoteInput>? {
        val sbn = findActiveNotification(sbnKey)
        if (sbn == null) {
            Timber.d("Cannot reply to notification $sbnKey: no longer live")
            return null
        }

        val replyAction = sbn.notification.actions.orEmpty()
            .firstNotNullOfOrNull { action -> action.remoteInputs?.firstOrNull()?.let { action to it } }
        if (replyAction == null) {
            Timber.d("Cannot reply to notification $sbnKey: no RemoteInput reply action")
        }
        return replyAction
    }

    override fun tapAction(sbnKey: String, target: TapActionTarget): TapResult {
        if (systemNotificationControllerHolder.get() !== this) return TapResult.ListenerDisconnected

        return findActiveNotification(sbnKey)?.let { tapMatchingButton(it.notification, target) }
            ?: TapResult.NotificationGone
    }

    private fun tapMatchingButton(notification: Notification, target: TapActionTarget): TapResult {
        val buttons = notification.tappableButtons()
        val index = NotificationButtonMatcher.match(buttons.map { it.second }, target)
        val action = index?.let { buttons[it].first } ?: return TapResult.NoMatch
        val intent = action.actionIntent

        return when {
            requiresUnlock(action) -> TapResult.RequiresUnlock
            intent == null -> TapResult.NoMatch
            else -> {
                intent.send()
                TapResult.Tapped
            }
        }
    }

    private fun requiresUnlock(action: Notification.Action): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        action.isAuthenticationRequired &&
        getSystemService(KeyguardManager::class.java)?.isDeviceLocked == true

    override fun originalContentIntent(sbnKey: String): OriginalContentIntent? = findActiveNotification(sbnKey)?.notification?.contentIntent?.let(::AndroidOriginalContentIntent)

    private fun findActiveNotification(sbnKey: String): StatusBarNotification? = activeNotifications?.firstOrNull { it.key == sbnKey }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return

        // Before any filter: this may be the repost that lets a mute release its hint.
        muteWindow.onPosted(sbn.key)

        val packageName = sbn.packageName

        // Check if this app is in the user's selected apps list
        if (!isAppEnabled(packageName)) {
            return
        }

        // Skip system notifications and our own app
        if (shouldSkipNotification(sbn)) {
            return
        }

        val raw = sbn.toRawData()
        if (!NotificationCaptureFilter.shouldCapture(raw)) {
            Timber.d("Group summary ${sbn.key} not captured")
            return
        }

        serviceScope.launch {
            try {
                // Normalize the notification
                val appName = packageManager.resolveAppName(packageName)
                val notification = normalizer.normalize(raw, appName, timeProvider.zone())

                // Run the full pipeline: dedup, save, evaluate rules, execute actions, persist executions
                processNotificationUseCase(notification)
                    .onSuccess { executions ->
                        Timber.d("Processed ${executions.size} rule matches for notification ${notification.id}")
                    }
                    .onFailure { e ->
                        Timber.e(e, "Failed to process notification from $packageName")
                    }
            } catch (e: Exception) {
                Timber.e(e, "Error processing notification from $packageName")
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?, rankingMap: RankingMap?, reason: Int) {
        if (sbn == null || sbn.packageName == packageName) return

        val sbnKey = sbn.key
        Timber.d("Notification removed: ${sbn.packageName}_$sbnKey (reason=$reason)")

        if (CompanionRemovalPolicy.shouldCancel(reason)) {
            companionNotifier.cancel(sbnKey)
            openNotificationPromptNotifier.cancel(sbnKey)
        }
        if (reason != REASON_SNOOZED) {
            // Start clearing now so a subsequent same-key post cannot overtake the removal.
            serviceScope.launch(start = CoroutineStart.UNDISPATCHED) {
                snoozeReleaseTracker.clear(sbnKey)
            }
        }

        MuteRemovalPolicy.signalFor(reason)?.let { signal ->
            // Started now for the same reason: the next post must not be judged before this removal.
            serviceScope.launch(start = CoroutineStart.UNDISPATCHED) {
                muteRepeatTracker.onRemoved(sbnKey, signal)
            }
        }

        // Only a genuine user-initiated dismissal should stop the alarm: REASON_CANCEL/_ALL is a
        // swipe or clear-all, REASON_CLICK is an auto-cancel-on-tap. REASON_APP_CANCEL and
        // REASON_LISTENER_CANCEL (the latter is exactly what our own DISMISS_NOTIFICATION rule
        // action triggers via cancelNotification()) are programmatic removals and must NOT stop an
        // alarm a rule just started alongside that same dismiss.
        if (reason != REASON_CANCEL && reason != REASON_CANCEL_ALL && reason != REASON_CLICK) return

        alarmController.stopIfSource(sbnKey)
    }

    /**
     * Check if an app is enabled for monitoring.
     */
    private fun isAppEnabled(packageName: String): Boolean = packageName in enabledPackageNames && !isBlockedPackage(packageName, this.packageName)

    /**
     * Determine if a notification should be skipped.
     */
    private fun shouldSkipNotification(sbn: StatusBarNotification): Boolean {
        // Skip our own app
        if (sbn.packageName == packageName) return true

        // Skip system notifications with no content
        if (sbn.notification?.extras == null) return true

        // Skip notifications without title or text content
        if (!hasTitleOrContent(sbn)) return true

        // Skip ongoing notifications that are just system indicators
        if (sbn.isOngoing && isSystemPackage(sbn.packageName)) return true

        // Skip notifications that are too old (could be from a reboot or service restart)
        val age = System.currentTimeMillis() - sbn.postTime
        if (age > MAX_AGE_MS) return true

        return false
    }

    /**
     * Check if the notification has a title or any text content.
     * Notifications without both are not useful for extraction.
     */
    private fun hasTitleOrContent(sbn: StatusBarNotification): Boolean {
        val extras = sbn.notification.extras

        // Check for title
        val hasTitle = extras.getCharSequence(android.app.Notification.EXTRA_TITLE_BIG)?.isNotBlank() == true ||
            extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.isNotBlank() == true

        // Check for content in various forms
        val hasContent = extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT)?.isNotBlank() == true ||
            extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.isNotBlank() == true ||
            extras.getCharSequenceArray(android.app.Notification.EXTRA_TEXT_LINES)?.isNotEmpty() == true ||
            extras.getCharSequence(android.app.Notification.EXTRA_SUB_TEXT)?.isNotBlank() == true ||
            sbn.notification.tickerText?.isNotBlank() == true

        return hasTitle || hasContent
    }

    /**
     * Check if a package is a system package.
     */
    private fun isSystemPackage(packageName: String): Boolean = packageName.startsWith("android") ||
        packageName.startsWith("com.android.systemui") ||
        packageName.startsWith("com.google.android.gms")

    companion object {
        // Don't process notifications older than 50 minutes
        private const val MAX_AGE_MS = 1000L * 60 * 50
    }
}
