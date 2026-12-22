package dev.gaferneira.notificapp.features.opennotification.ui

import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import androidx.core.os.BundleCompat
import androidx.lifecycle.ViewModel
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.features.opennotification.EXTRA_OPEN_APP_NAME
import dev.gaferneira.notificapp.features.opennotification.EXTRA_OPEN_TARGET
import dev.gaferneira.notificapp.features.opennotification.EXTRA_SKIP_IF_LOCKED
import dev.gaferneira.notificapp.features.opennotification.OpenNotificationSession
import timber.log.Timber

/** Opens one original tap target from a focused window, after unlocking if necessary. */
class OpenNotificationActivity : AppCompatActivity() {
    private val requestStore: OpenNotificationRequestStore by viewModels()
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = Runnable(::updateFocusedWindow)
    private var dismissing = false
    private var lockedAppName by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLegacyWindow()
        val latestIntent = savedInstanceState?.let { BundleCompat.getParcelable(it, STATE_INTENT, Intent::class.java) } ?: intent
        setIntent(latestIntent)

        val request = requestStore.request ?: readRequest(latestIntent, savedInstanceState)
        if (request == null) {
            finish()
            return
        }
        showRequest(request)
        setContent {
            lockedAppName?.let { appName ->
                NotificappTheme {
                    OpenNotificationUnlockScreen(appName = appName, onUnlock = { unlockManually() }, onDecline = ::finish)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val request = readRequest(intent, savedState = null)
        if (request == null) {
            finish()
            return
        }
        showRequest(request)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            updateFocusedWindow()
        } else {
            handler.removeCallbacks(refresh)
            requestStore.request?.session?.lostFocus()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        requestStore.request?.let { request ->
            outState.putParcelable(STATE_INTENT, request.intent)
            outState.putLong(STATE_ARRIVAL, request.session.arrivedAt)
            outState.putBoolean(STATE_CONSUMED, request.session.consumed)
            outState.putInt(STATE_ATTEMPTS, request.session.attempts)
            request.session.automaticAt?.let { outState.putLong(STATE_AUTOMATIC_AT, it) }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun configureLegacyWindow() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
    }

    private fun readRequest(intent: Intent, savedState: Bundle?): OpenNotificationRequest? {
        val target = IntentCompat.getParcelableExtra(intent, EXTRA_OPEN_TARGET, PendingIntent::class.java) ?: return null
        val session = OpenNotificationSession(
            arrivedAt = savedState?.getLong(STATE_ARRIVAL) ?: SystemClock.elapsedRealtime(),
            consumed = savedState?.getBoolean(STATE_CONSUMED) ?: false,
            attempts = savedState?.getInt(STATE_ATTEMPTS) ?: 0,
            automaticAt = savedState?.takeIf { it.containsKey(STATE_AUTOMATIC_AT) }?.getLong(STATE_AUTOMATIC_AT),
        )
        return OpenNotificationRequest(intent, target, intent.getStringExtra(EXTRA_OPEN_APP_NAME).orEmpty(), session)
    }

    private fun showRequest(request: OpenNotificationRequest) {
        handler.removeCallbacksAndMessages(null)
        requestStore.request = request
        dismissing = false
        if (request.session.consumed) {
            finish()
            return
        }
        if (!isLive(request)) return

        lockedAppName = request.appName.takeIf { keyguard.isDeviceLocked }
        handler.postDelayed({ finish() }, (request.session.expiresAt - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
        updateFocusedWindow()
    }

    private fun updateFocusedWindow() {
        handler.removeCallbacks(refresh)
        val request = requestStore.request ?: return
        if (!isLive(request) || !hasWindowFocus()) return
        // A swipe-only lock is not "device locked", but the target would still open behind it.
        if (keyguard.isKeyguardLocked) {
            // Without the unlock screen, a lock that is not "device locked" would stay covered by a transparent window.
            val needsButton = keyguard.isDeviceLocked || (!dismissing && request.session.needsManualUnlock)
            lockedAppName = request.appName.takeIf { needsButton }
            if (!dismissing) scheduleAutomaticUnlock(request)
        } else {
            send(request)
        }
    }

    private fun scheduleAutomaticUnlock(request: OpenNotificationRequest) {
        val now = SystemClock.elapsedRealtime()
        request.session.focused(now)
        val due = request.session.automaticAt ?: return
        if (now >= due) requestUnlock(request, automatic = true) else handler.postDelayed(refresh, due - now)
    }

    private fun unlockManually() {
        val request = requestStore.request ?: return
        if (!isLive(request) || !hasWindowFocus() || dismissing) return
        if (keyguard.isKeyguardLocked) requestUnlock(request, automatic = false) else send(request)
    }

    private fun requestUnlock(request: OpenNotificationRequest, automatic: Boolean) {
        handler.removeCallbacks(refresh)
        dismissing = true
        request.session.startedDismissal(automatic)
        val started = SystemClock.elapsedRealtime()
        keyguard.requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    if (isLive(request)) send(request)
                }

                override fun onDismissCancelled() {
                    if (!isLive(request)) return
                    Timber.d("Open notification unlock cancelled")
                    dismissing = false
                    request.session.dismissalCancelled(started, SystemClock.elapsedRealtime(), automatic)
                    updateFocusedWindow()
                }

                override fun onDismissError() {
                    if (!isLive(request)) return
                    Timber.w("Open notification unlock request failed")
                    dismissing = false
                    updateFocusedWindow()
                }
            },
        )
    }

    private fun isLive(request: OpenNotificationRequest): Boolean {
        if (isFinishing || isDestroyed || requestStore.request !== request) return false
        // The phone can finish locking after the action chose this route, so "Do nothing" is checked here too.
        val skip = request.intent.getBooleanExtra(EXTRA_SKIP_IF_LOCKED, false) && keyguard.isDeviceLocked
        val expired = SystemClock.elapsedRealtime() >= request.session.expiresAt
        if (skip || expired) finish()
        return !skip && !expired && !request.session.consumed
    }

    private fun send(request: OpenNotificationRequest) {
        if (!isLive(request) || !request.session.consume(SystemClock.elapsedRealtime())) return

        lockedAppName = null
        handler.removeCallbacksAndMessages(null)
        try {
            request.target.send(this, 0, null, null, null, null, senderOptions())
        } catch (e: PendingIntent.CanceledException) {
            Timber.d(e, "Open notification target was cancelled")
        } finally {
            handler.postDelayed({ finish() }, FINISH_DELAY_MS)
        }
    }

    @Suppress("DEPRECATION")
    private fun senderOptions(): Bundle? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val options = ActivityOptions.makeBasic()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            options.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        } else {
            options.setPendingIntentBackgroundActivityLaunchAllowed(true)
        }
        return options.toBundle()
    }

    private companion object {
        const val FINISH_DELAY_MS = 500L
        const val STATE_INTENT = "open.latest_intent"
        const val STATE_ARRIVAL = "open.arrived_at"
        const val STATE_CONSUMED = "open.consumed"
        const val STATE_ATTEMPTS = "open.attempts"
        const val STATE_AUTOMATIC_AT = "open.automatic_at"
    }
}

internal data class OpenNotificationRequest(
    val intent: Intent,
    val target: PendingIntent,
    val appName: String,
    val session: OpenNotificationSession,
)

/** Retains a consumed request even if the previous activity saved its bundle before sending. */
internal class OpenNotificationRequestStore : ViewModel() {
    var request: OpenNotificationRequest? = null
}
