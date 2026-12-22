package dev.gaferneira.notificapp.core.notification.action.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.domain.model.AlarmBackgroundConfig
import dev.gaferneira.notificapp.domain.model.AlarmBackgroundType
import dev.gaferneira.notificapp.domain.model.AlarmPlaybackTiming
import dev.gaferneira.notificapp.domain.model.DEFAULT_ALARM_BACKGROUND_IMAGE_IS_DARK
import dev.gaferneira.notificapp.domain.model.DEFAULT_ALARM_FULLSCREEN_ENABLED
import dev.gaferneira.notificapp.domain.model.DEFAULT_ALARM_REPEAT_INTERVAL_SECONDS
import dev.gaferneira.notificapp.domain.model.DEFAULT_ALARM_SNOOZE_DURATION_MINUTES
import dev.gaferneira.notificapp.domain.model.DEFAULT_ALARM_SNOOZE_ENABLED
import dev.gaferneira.notificapp.domain.model.DEFAULT_ALARM_SNOOZE_MAX_COUNT
import dev.gaferneira.notificapp.domain.model.DEFAULT_ALARM_SOUND_ENABLED
import dev.gaferneira.notificapp.domain.model.DEFAULT_ALARM_VIBRATION_ENABLED
import dev.gaferneira.notificapp.domain.model.VibrationPattern
import dev.gaferneira.notificapp.domain.model.normalizeAlarmRepeatIntervalSeconds
import dev.gaferneira.notificapp.domain.model.normalizeAlarmSilenceAfterSeconds
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import timber.log.Timber
import javax.inject.Inject

/**
 * Foreground service that owns a ringing [dev.gaferneira.notificapp.domain.model.ActionType.CREATE_ALARM]
 * alarm for its whole lifetime: looping audio + repeating vibration (via [AlarmPlayer]) plus the
 * ongoing Dismiss/Snooze notification. Decoupling playback from the notification-listener coroutine
 * that triggered it lets playback outlive notification processing.
 *
 * Commands arrive as intents: [ACTION_START] (from [AndroidAlarmController] and the snooze re-ring),
 * [ACTION_DISMISS] and [ACTION_SNOOZE] (from the notification actions), and [ACTION_STOP_FOR_SOURCE]
 * (from [AndroidAlarmController] when the notification that triggered the ringing alarm is
 * dismissed). Per ADR 013 the alarm's lifetime is owned here, not by `AlarmActionExecutor`.
 */
@AndroidEntryPoint
class AlarmService : Service() {

    @Inject
    lateinit var alarmPlayer: AlarmPlayer

    @Inject
    lateinit var alarmStateHolder: AlarmStateHolder

    @Inject
    lateinit var alarmRepeatScheduler: AlarmRepeatScheduler

    @Inject
    lateinit var alarmUiIntentFactory: AlarmUiIntentFactory

    @Inject
    lateinit var alarmTimeoutScheduler: AlarmTimeoutScheduler
    private var timeoutWakeLock: PowerManager.WakeLock? = null
    private var current: AlarmRequest = EMPTY_REQUEST
    private var soundFellBack = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> handleStart(intent)
            ACTION_DISMISS -> handleDismiss()
            ACTION_SNOOZE -> handleSnooze()
            ACTION_STOP_FOR_SOURCE -> handleStopForSource(intent)
            else -> {
                // Unknown/null intent (e.g. a system restart): make sure we don't leave a
                // half-started foreground service lingering.
                promoteToForeground()
                stopAlarm()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        // Defensive: never leave audio/vibration running if the service dies for any reason.
        releaseTimeoutWakeLock()
        alarmTimeoutScheduler.close()
        alarmRepeatScheduler.close()
        alarmPlayer.stop()
        super.onDestroy()
    }

    private fun handleStart(intent: Intent) {
        alarmTimeoutScheduler.cancel()
        releaseTimeoutWakeLock()
        current = intent.toAlarmRequest()
        soundFellBack = false

        if (!current.suppressNotification) {
            // Without the ongoing notification there is no Dismiss/Snooze, so a ring would be
            // unstoppable. AndroidAlarmController already guards this for the normal path; this covers
            // the AlarmManager snooze re-ring, which starts the service directly.
            if (!alarmNotificationsAvailable(this)) {
                Timber.w("Alarm not rung: notifications are disabled, so it could not be stopped")
                promoteToForeground()
                stopAlarm()
                return
            }

            if (!promoteToForeground()) {
                stopAlarm()
                return
            }
        }

        // Single active alarm: stop any prior ring before starting this one.
        alarmRepeatScheduler.cancel()
        alarmPlayer.stop()
        ring()
        alarmStateHolder.setRinging(true, current.sourceKey)
        val startedAt = System.currentTimeMillis()
        acquireTimeoutWakeLock(current.silenceAfterSeconds)
        alarmTimeoutScheduler.start(current.silenceAfterSeconds) {
            val missed = current
            stopAlarm()
            if (!missed.isPreview) postMissedAlarm(missed, startedAt)
        }
        // Repeat reminder: wait for the single pass, then re-fire after the configured silent gap.
        // With interval 0 the scheduler is idle and the sound and vibration loop continuously.
        alarmRepeatScheduler.start(current.repeatIntervalSeconds, awaitPass = {
            coroutineScope {
                val sound = async { if (current.soundEnabled) alarmPlayer.awaitSoundCompletion() }
                if (current.vibrationEnabled) delay(current.vibrationPattern.timings.sum())
                sound.await()
            }
        }) {
            if (alarmStateHolder.isRinging.value) ring()
        }
    }

    /**
     * Plays the sound and vibration for [current]: looping continuously when the repeat reminder
     * is off, or a single pass when it is on (the scheduler re-triggers it).
     */
    private fun ring() {
        val continuous = current.repeatIntervalSeconds <= 0
        if (current.soundEnabled) {
            alarmPlayer.play(current.soundUri, loop = continuous) { result ->
                if (result == AlarmSoundResult.FELL_BACK_TO_DEFAULT && !soundFellBack) {
                    soundFellBack = true
                    if (!current.suppressNotification) promoteToForeground()
                }
            }
        }
        if (current.vibrationEnabled) alarmPlayer.vibrate(current.vibrationPattern, repeat = continuous)
    }

    private fun handleDismiss() {
        if (!current.suppressNotification) promoteToForeground()
        stopAlarm()
    }

    /**
     * Stops the ringing alarm if it was started by the notification identified by
     * [EXTRA_SOURCE_KEY] — called when that notification is dismissed. Re-checks against [current]
     * even though [AndroidAlarmController.stopIfSource] already checked [AlarmStateHolder] before
     * sending this intent, since the ringing alarm can change between that check and delivery.
     *
     * Also cancels any pending snooze re-rings for this source, so the alarm doesn't restart after
     * the user dismisses the notification (e.g., dismissed during snooze wait).
     */
    private fun handleStopForSource(intent: Intent) {
        val sourceKey = intent.getStringExtra(EXTRA_SOURCE_KEY)
        when {
            sourceKey != null && sourceKey == current.sourceKey -> {
                cancelPendingReRing()
                if (!current.suppressNotification) promoteToForeground()
                stopAlarm()
            }
            current == EMPTY_REQUEST -> {
                // Cold-started solely for this stop request (the ring already ended naturally just
                // before this intent arrived): nothing to stop, but don't leave a half-started
                // foreground service lingering.
                promoteToForeground()
                stopAlarm()
            }
            else -> {
                // A different alarm is genuinely ringing right now (lost the race against
                // AndroidAlarmController.stopIfSource's state check): leave it running.
            }
        }
    }

    private fun handleSnooze() {
        if (!current.suppressNotification) promoteToForeground()
        // Snooze disabled, or already exhausted: stop instead of re-ringing. The notification's
        // Snooze action is already omitted in this case (see buildNotification), but this guard
        // also covers the AlarmActivity Snooze button, which reads its own (extra-carried) copy of
        // this state and could theoretically race with a stale UI.
        if (!current.canSnoozeAgain) {
            stopAlarm()
            return
        }
        scheduleReRing(current)
        stopAlarm()
    }

    /**
     * Single stop routine used by every stop branch: releases audio/vibration, removes the ongoing
     * notification, and stops the service.
     */
    private fun stopAlarm() {
        alarmTimeoutScheduler.cancel()
        releaseTimeoutWakeLock()
        alarmStateHolder.setRinging(false)
        alarmRepeatScheduler.cancel()
        alarmPlayer.stop()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun acquireTimeoutWakeLock(seconds: Int) {
        if (seconds <= 0) return
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        timeoutWakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Notificapp:alarmTimeout").apply {
            acquire(seconds * 1_000L + WAKE_LOCK_CLEANUP_MARGIN_MS)
        }
    }

    private fun releaseTimeoutWakeLock() {
        timeoutWakeLock?.let { if (it.isHeld) it.release() }
        timeoutWakeLock = null
    }

    private fun postMissedAlarm(request: AlarmRequest, startedAt: Long) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = NotificationManagerCompat.from(this)
        val channel = NotificationChannel(MISSED_CHANNEL_ID, getString(R.string.alarm_missed_channel_name), NotificationManager.IMPORTANCE_LOW).apply {
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
        val content = when {
            request.title.isBlank() -> request.text.ifBlank { getString(R.string.alarm_notification_text) }
            request.text.isBlank() -> request.title
            else -> getString(R.string.alarm_notification_content, request.title, request.text)
        }
        val notification = NotificationCompat.Builder(this, MISSED_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(getString(R.string.alarm_missed_notification_title))
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setSubText(request.appName.ifBlank { null })
            .setWhen(request.sourceTimestamp.takeIf { it > 0 } ?: startedAt)
            .setShowWhen(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setSilent(true)
            .setAutoCancel(true)
            .apply { openAppIntent()?.let(::setContentIntent) }
            .build()
        runCatching { manager.notify("alarm_missed_$startedAt", MISSED_NOTIFICATION_ID, notification) }
            .onFailure { Timber.w(it, "Could not post missed alarm notification") }
    }

    private fun scheduleReRing(request: AlarmRequest) {
        // Carry the incremented snooze count through the re-ring's own start intent, since
        // handleStart rebuilds `current` from scratch from the intent extras — this is the only
        // way the counter survives from one ring episode to the next re-ring.
        val reRingRequest = request.copy(snoozeCount = request.snoozeCount + 1)
        val delayMs = request.snoozeDurationMinutes * MINUTES_TO_MS
        val alarmManager = getSystemService(ALARM_SERVICE) as AlarmManager
        val triggerAt = System.currentTimeMillis() + delayMs
        // A suppressed alarm never calls promoteToForeground/startForeground, so the re-ring must
        // not be started via the foreground-service entry point either, or the service would crash
        // for not calling startForeground() within the OS time limit.
        val pendingIntent = if (request.suppressNotification) {
            PendingIntent.getService(
                this,
                REQUEST_RE_RING,
                startIntent(this, reRingRequest),
                PENDING_INTENT_FLAGS,
            )
        } else {
            PendingIntent.getForegroundService(
                this,
                REQUEST_RE_RING,
                startIntent(this, reRingRequest),
                PENDING_INTENT_FLAGS,
            )
        }
        // Inexact on purpose: a minutes-long snooze does not need SCHEDULE_EXACT_ALARM, and
        // setAndAllowWhileIdle still fires through Doze.
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        Timber.d("Alarm snoozed; will re-ring in ${delayMs / MINUTES_TO_MS} min")
    }

    private fun cancelPendingReRing() {
        val alarmManager = getSystemService(ALARM_SERVICE) as AlarmManager
        val pendingIntent = PendingIntent.getService(
            this,
            REQUEST_RE_RING,
            Intent(this, AlarmService::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_UPDATE_CURRENT,
        ) ?: return
        alarmManager.cancel(pendingIntent)
        Timber.d("Cancelled pending snooze re-ring")
    }

    /**
     * Promote to foreground with the ongoing alarm notification. Wrapped defensively so an
     * unexpected framework failure does not crash the service while an alarm is ringing.
     */
    private fun promoteToForeground(): Boolean {
        ensureChannel()
        return runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), foregroundServiceType())
        }.onFailure { e ->
            Timber.w(e, "Could not post the ongoing alarm notification")
        }.isSuccess
    }

    private fun buildNotification(): Notification {
        val text = current.text.ifBlank { getString(R.string.alarm_notification_text) }
        val sourceContent = if (current.title.isBlank()) {
            text
        } else {
            getString(R.string.alarm_notification_content, current.title, text)
        }
        val content = if (soundFellBack) {
            "$sourceContent\n${getString(R.string.alarm_notification_sound_fallback)}"
        } else {
            sourceContent
        }
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(getString(R.string.alarm_notification_title))
            .setContentText(content)
            .setSubText(current.appName.ifBlank { null })
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setContentIntent(fullScreenIntent())
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setAutoCancel(false)
            // Android 14+ lets users swipe away ongoing foreground-service notifications. The
            // service keeps running, so treat a swipe as Dismiss or the ring becomes unstoppable.
            .setDeleteIntent(actionIntent(ACTION_DISMISS, REQUEST_DISMISS))
            .addAction(0, getString(R.string.alarm_action_stop), actionIntent(ACTION_DISMISS, REQUEST_DISMISS))

        // Only offer Snooze while it's still enabled and not yet exhausted for this episode.
        if (current.canSnoozeAgain) {
            builder.addAction(0, getString(R.string.alarm_action_snooze), actionIntent(ACTION_SNOOZE, REQUEST_SNOOZE))
        }

        // Only raise the call-style full-screen UI when this alarm is configured for it; otherwise
        // it stays a plain (heads-up) notification.
        if (current.fullScreenEnabled) {
            builder.setFullScreenIntent(fullScreenIntent(), true)
        }
        return builder.build()
    }

    private fun actionIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, AlarmService::class.java).setAction(action)
        return PendingIntent.getForegroundService(this, requestCode, intent, PENDING_INTENT_FLAGS)
    }

    /**
     * Full-screen intent that raises the call-style alarm UI, built by [alarmUiIntentFactory] so
     * this pipeline-layer service never depends on `core/ui`/Compose directly. The system shows
     * this full-screen over the lock screen / when the screen is off, and degrades to the
     * heads-up notification otherwise (or when `USE_FULL_SCREEN_INTENT` is not granted).
     */
    private fun fullScreenIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        REQUEST_FULL_SCREEN,
        alarmUiIntentFactory.createFullScreenIntent(this, current),
        PENDING_INTENT_FLAGS,
    )

    /** Opens Notificapp from the missed-alarm notification; null if the app has no launcher entry. */
    private fun openAppIntent(): PendingIntent? = packageManager.getLaunchIntentForPackage(packageName)?.let { launch ->
        PendingIntent.getActivity(this, REQUEST_OPEN_APP, launch, PENDING_INTENT_FLAGS)
    }

    private fun ensureChannel() {
        // The service plays the sound and drives vibration itself, so the channel is silent to
        // avoid a second sound stacking on top of the looping MediaPlayer.
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.alarm_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = getString(R.string.alarm_channel_description)
            setSound(null, null)
            enableVibration(false)
        }
        NotificationManagerCompat.from(this).createNotificationChannel(channel)
    }

    private fun foregroundServiceType(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
    } else {
        0
    }

    private fun Intent.toAlarmRequest(): AlarmRequest = AlarmRequest(
        soundUri = getStringExtra(EXTRA_SOUND_URI),
        title = getStringExtra(EXTRA_TITLE).orEmpty(),
        text = getStringExtra(EXTRA_TEXT).orEmpty(),
        appName = getStringExtra(EXTRA_APP_NAME).orEmpty(),
        snoozeCount = getIntExtra(EXTRA_SNOOZE_COUNT, 0),
        options = AlarmRingOptions(
            presentation = AlarmPresentationOptions(
                vibrationEnabled = getBooleanExtra(EXTRA_VIBRATION_ENABLED, DEFAULT_ALARM_VIBRATION_ENABLED),
                fullScreenEnabled = getBooleanExtra(EXTRA_FULLSCREEN_ENABLED, DEFAULT_ALARM_FULLSCREEN_ENABLED),
                soundEnabled = getBooleanExtra(EXTRA_SOUND_ENABLED, DEFAULT_ALARM_SOUND_ENABLED),
                vibrationPattern = VibrationPattern.fromId(getStringExtra(EXTRA_VIBRATION_PATTERN)),
            ),
            snooze = AlarmSnoozeSettings(
                enabled = getBooleanExtra(EXTRA_SNOOZE_ENABLED, DEFAULT_ALARM_SNOOZE_ENABLED),
                durationMinutes = getIntExtra(EXTRA_SNOOZE_DURATION_MINUTES, DEFAULT_ALARM_SNOOZE_DURATION_MINUTES),
                maxCount = getIntExtra(EXTRA_SNOOZE_MAX_COUNT, DEFAULT_ALARM_SNOOZE_MAX_COUNT),
            ),
            background = AlarmBackgroundConfig(
                type = AlarmBackgroundType.fromName(getStringExtra(EXTRA_BACKGROUND_TYPE)),
                presetId = getStringExtra(EXTRA_BACKGROUND_PRESET_ID),
                imageUri = getStringExtra(EXTRA_BACKGROUND_IMAGE_URI),
                imageIsDark = getBooleanExtra(EXTRA_BACKGROUND_IMAGE_IS_DARK, DEFAULT_ALARM_BACKGROUND_IMAGE_IS_DARK),
            ),
            suppressNotification = getBooleanExtra(EXTRA_SUPPRESS_NOTIFICATION, false),
            isPreview = getBooleanExtra(EXTRA_IS_PREVIEW, false),
            sourceTimestamp = getLongExtra(EXTRA_SOURCE_TIMESTAMP, 0),
            timing = AlarmPlaybackTiming(
                silenceAfterSeconds = normalizeAlarmSilenceAfterSeconds(getIntExtra(EXTRA_SILENCE_AFTER_SECONDS, 0)),
                repeatIntervalSeconds = normalizeAlarmRepeatIntervalSeconds(
                    getIntExtra(EXTRA_REPEAT_INTERVAL_SECONDS, DEFAULT_ALARM_REPEAT_INTERVAL_SECONDS),
                ),
            ),
        ),
        sourceKey = getStringExtra(EXTRA_SOURCE_KEY),
    )

    companion object {
        internal const val CHANNEL_ID = "alarm_ringing"
        private const val NOTIFICATION_ID = 1001
        private const val MISSED_NOTIFICATION_ID = 1002
        private const val MISSED_CHANNEL_ID = "alarm_missed"

        private const val ACTION_START = "dev.gaferneira.notificapp.action.ALARM_START"
        private const val ACTION_DISMISS = "dev.gaferneira.notificapp.action.ALARM_DISMISS"
        private const val ACTION_SNOOZE = "dev.gaferneira.notificapp.action.ALARM_SNOOZE"
        private const val ACTION_STOP_FOR_SOURCE = "dev.gaferneira.notificapp.action.ALARM_STOP_FOR_SOURCE"

        private const val EXTRA_SOUND_URI = "extra_sound_uri"
        private const val EXTRA_VIBRATION_ENABLED = "extra_vibration_enabled"
        private const val EXTRA_FULLSCREEN_ENABLED = "extra_fullscreen_enabled"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_TEXT = "extra_text"
        private const val EXTRA_APP_NAME = "extra_app_name"
        private const val EXTRA_SOUND_ENABLED = "extra_sound_enabled"
        private const val EXTRA_VIBRATION_PATTERN = "extra_vibration_pattern"
        private const val EXTRA_SNOOZE_ENABLED = "extra_snooze_enabled"
        private const val EXTRA_SNOOZE_DURATION_MINUTES = "extra_snooze_duration_minutes"
        private const val EXTRA_SNOOZE_MAX_COUNT = "extra_snooze_max_count"
        private const val EXTRA_SNOOZE_COUNT = "extra_snooze_count"
        private const val EXTRA_BACKGROUND_TYPE = "extra_background_type"
        private const val EXTRA_BACKGROUND_PRESET_ID = "extra_background_preset_id"
        private const val EXTRA_BACKGROUND_IMAGE_URI = "extra_background_image_uri"
        private const val EXTRA_BACKGROUND_IMAGE_IS_DARK = "extra_background_image_is_dark"
        private const val EXTRA_SUPPRESS_NOTIFICATION = "extra_suppress_notification"
        private const val EXTRA_IS_PREVIEW = "extra_is_preview"
        private const val EXTRA_SOURCE_KEY = "extra_source_key"
        private const val EXTRA_SOURCE_TIMESTAMP = "extra_source_timestamp"
        private const val EXTRA_SILENCE_AFTER_SECONDS = "extra_silence_after_seconds"
        private const val EXTRA_REPEAT_INTERVAL_SECONDS = "extra_repeat_interval_seconds"

        private const val REQUEST_DISMISS = 1
        private const val REQUEST_SNOOZE = 2
        private const val REQUEST_RE_RING = 3
        private const val REQUEST_FULL_SCREEN = 4
        private const val REQUEST_OPEN_APP = 5

        private const val PENDING_INTENT_FLAGS =
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        /** Minutes-to-milliseconds conversion for [AlarmRequest.snoozeDurationMinutes]. */
        private const val MINUTES_TO_MS = 60_000L
        private const val WAKE_LOCK_CLEANUP_MARGIN_MS = 5_000L

        private val EMPTY_REQUEST = AlarmRequest(
            soundUri = null,
            title = "",
            text = "",
            appName = "",
        )

        /** Build the [ACTION_START] intent that rings the alarm described by [request]. */
        fun startIntent(context: Context, request: AlarmRequest): Intent = Intent(context, AlarmService::class.java)
            .setAction(ACTION_START)
            .putExtra(EXTRA_SOUND_URI, request.soundUri)
            .putExtra(EXTRA_VIBRATION_ENABLED, request.vibrationEnabled)
            .putExtra(EXTRA_FULLSCREEN_ENABLED, request.fullScreenEnabled)
            .putExtra(EXTRA_TITLE, request.title)
            .putExtra(EXTRA_TEXT, request.text)
            .putExtra(EXTRA_APP_NAME, request.appName)
            .putExtra(EXTRA_SOUND_ENABLED, request.soundEnabled)
            .putExtra(EXTRA_VIBRATION_PATTERN, request.vibrationPattern.id)
            .putExtra(EXTRA_SNOOZE_ENABLED, request.snoozeEnabled)
            .putExtra(EXTRA_SNOOZE_DURATION_MINUTES, request.snoozeDurationMinutes)
            .putExtra(EXTRA_SNOOZE_MAX_COUNT, request.snoozeMaxCount)
            .putExtra(EXTRA_SNOOZE_COUNT, request.snoozeCount)
            .putExtra(EXTRA_BACKGROUND_TYPE, request.backgroundType.name)
            .putExtra(EXTRA_BACKGROUND_PRESET_ID, request.backgroundPresetId)
            .putExtra(EXTRA_BACKGROUND_IMAGE_URI, request.backgroundImageUri)
            .putExtra(EXTRA_BACKGROUND_IMAGE_IS_DARK, request.backgroundImageIsDark)
            .putExtra(EXTRA_SUPPRESS_NOTIFICATION, request.suppressNotification)
            .putExtra(EXTRA_IS_PREVIEW, request.isPreview)
            .putExtra(EXTRA_SOURCE_KEY, request.sourceKey)
            .putExtra(EXTRA_REPEAT_INTERVAL_SECONDS, request.repeatIntervalSeconds)
            .putExtra(EXTRA_SILENCE_AFTER_SECONDS, request.silenceAfterSeconds)
            .putExtra(EXTRA_SOURCE_TIMESTAMP, request.sourceTimestamp)

        /** Intent that dismisses the ringing alarm — used by the alarm UI's Dismiss control. */
        fun dismissIntent(context: Context): Intent = Intent(context, AlarmService::class.java).setAction(ACTION_DISMISS)

        /** Intent that snoozes the ringing alarm — used by the alarm UI's Snooze control. */
        fun snoozeIntent(context: Context): Intent = Intent(context, AlarmService::class.java).setAction(ACTION_SNOOZE)

        /**
         * Intent that stops the ringing alarm only if it was started by the notification
         * identified by [sourceKey] — used by [AndroidAlarmController.stopIfSource] when that
         * notification is dismissed.
         */
        fun stopForSourceIntent(context: Context, sourceKey: String): Intent = Intent(context, AlarmService::class.java)
            .setAction(ACTION_STOP_FOR_SOURCE)
            .putExtra(EXTRA_SOURCE_KEY, sourceKey)
    }
}
