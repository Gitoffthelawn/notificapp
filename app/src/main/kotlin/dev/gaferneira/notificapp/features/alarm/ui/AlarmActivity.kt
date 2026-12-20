package dev.gaferneira.notificapp.features.alarm.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.notification.action.alarm.AlarmRequest
import dev.gaferneira.notificapp.core.notification.action.alarm.AlarmService
import dev.gaferneira.notificapp.core.notification.action.alarm.AlarmStateHolder
import dev.gaferneira.notificapp.domain.model.AlarmBackgroundType
import dev.gaferneira.notificapp.domain.model.DEFAULT_ALARM_BACKGROUND_IMAGE_IS_DARK
import dev.gaferneira.notificapp.domain.model.DEFAULT_ALARM_SNOOZE_DURATION_MINUTES
import dev.gaferneira.notificapp.domain.model.DEFAULT_ALARM_SNOOZE_ENABLED
import dev.gaferneira.notificapp.domain.model.DEFAULT_ALARM_SNOOZE_MAX_COUNT
import dev.gaferneira.notificapp.features.alarm.viewmodel.AlarmScreenViewModel
import javax.inject.Inject

/**
 * Full-screen, phone-call-style UI for a ringing alarm. Raised by [AlarmService]'s full-screen
 * intent over the lock screen. Displays the triggering notification's content with large Dismiss
 * and Snooze controls that drive the same [AlarmService] stop path; the ring itself is owned by the
 * service (ADR 013), never by this Activity.
 */
@AndroidEntryPoint
class AlarmActivity : AppCompatActivity() {

    @Inject
    lateinit var alarmStateHolder: AlarmStateHolder

    private val viewModel: AlarmScreenViewModel by viewModels()

    private var stopRequested = false

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val decision = alarmVolumeKeyDecision(
            isVolumeKey = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN,
            isFirstDown = event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0,
            enabled = viewModel.volumeButtonsEnabled.value == true,
            ringing = alarmStateHolder.isRinging.value,
        )
        return when (decision) {
            AlarmVolumeKeyDecision.PassThrough -> super.dispatchKeyEvent(event)
            AlarmVolumeKeyDecision.Consume -> true
            AlarmVolumeKeyDecision.Dismiss -> {
                requestStop(AlarmService.dismissIntent(this))
                true
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        setupBackPressHandler()

        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
        val appName = intent.getStringExtra(EXTRA_APP_NAME).orEmpty()
        val snoozeEnabled = intent.getBooleanExtra(EXTRA_SNOOZE_ENABLED, DEFAULT_ALARM_SNOOZE_ENABLED)
        val snoozeDurationMinutes = intent.getIntExtra(
            EXTRA_SNOOZE_DURATION_MINUTES,
            DEFAULT_ALARM_SNOOZE_DURATION_MINUTES,
        )
        val snoozeCount = intent.getIntExtra(EXTRA_SNOOZE_COUNT, 0)
        val snoozeMaxCount = intent.getIntExtra(EXTRA_SNOOZE_MAX_COUNT, DEFAULT_ALARM_SNOOZE_MAX_COUNT)
        val backgroundType = AlarmBackgroundType.fromName(intent.getStringExtra(EXTRA_BACKGROUND_TYPE))
        val backgroundPresetId = intent.getStringExtra(EXTRA_BACKGROUND_PRESET_ID)
        val backgroundImageUri = intent.getStringExtra(EXTRA_BACKGROUND_IMAGE_URI)
        val backgroundImageIsDark = intent.getBooleanExtra(EXTRA_BACKGROUND_IMAGE_IS_DARK, DEFAULT_ALARM_BACKGROUND_IMAGE_IS_DARK)

        setContent {
            NotificappTheme {
                val ringing by alarmStateHolder.isRinging.collectAsStateWithLifecycle()
                AlarmScreen(
                    ui = AlarmCallUi(
                        content = AlarmUi(
                            title = title.ifBlank { stringResource(R.string.alarm_notification_title) },
                            text = text,
                            appName = appName,
                        ),
                        snooze = AlarmSnoozeUi(
                            enabled = snoozeEnabled,
                            durationMinutes = snoozeDurationMinutes,
                            count = snoozeCount,
                            maxCount = snoozeMaxCount,
                        ),
                        background = AlarmBackgroundUi(
                            type = backgroundType,
                            presetId = backgroundPresetId,
                            imageUri = backgroundImageUri,
                            imageIsDark = backgroundImageIsDark,
                        ),
                    ),
                    isRinging = ringing,
                    onRingStopped = ::finishAfterStop,
                    onDismiss = { requestStop(AlarmService.dismissIntent(this@AlarmActivity)) },
                    onSnooze = { requestStop(AlarmService.snoozeIntent(this@AlarmActivity)) },
                )
            }
        }
    }

    private fun requestStop(command: Intent) {
        if (stopRequested) return
        startService(command)
        finishAfterStop()
    }

    private fun finishAfterStop() {
        stopRequested = true
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        // Only a real exit (e.g. swiped from Recents) dismisses; a rotation recreates this screen.
        if (isFinishing && !stopRequested && alarmStateHolder.isRinging.value) {
            startService(AlarmService.dismissIntent(this))
        }
    }

    private fun setupBackPressHandler() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    requestStop(AlarmService.dismissIntent(this@AlarmActivity))
                }
            },
        )
    }

    private fun showOverLockScreen() {
        // Keep the display on while the alarm rings; the flag ends with this screen.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
    }

    companion object {
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_TEXT = "extra_text"
        private const val EXTRA_APP_NAME = "extra_app_name"
        private const val EXTRA_SNOOZE_ENABLED = "extra_snooze_enabled"
        private const val EXTRA_SNOOZE_DURATION_MINUTES = "extra_snooze_duration_minutes"
        private const val EXTRA_SNOOZE_COUNT = "extra_snooze_count"
        private const val EXTRA_SNOOZE_MAX_COUNT = "extra_snooze_max_count"
        private const val EXTRA_BACKGROUND_TYPE = "extra_background_type"
        private const val EXTRA_BACKGROUND_PRESET_ID = "extra_background_preset_id"
        private const val EXTRA_BACKGROUND_IMAGE_URI = "extra_background_image_uri"
        private const val EXTRA_BACKGROUND_IMAGE_IS_DARK = "extra_background_image_is_dark"

        /** Launch intent for the full-screen alarm, carrying the display content of [request]. */
        fun intent(context: Context, request: AlarmRequest): Intent = Intent(context, AlarmActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(EXTRA_TITLE, request.title)
            .putExtra(EXTRA_TEXT, request.text)
            .putExtra(EXTRA_APP_NAME, request.appName)
            .putExtra(EXTRA_SNOOZE_ENABLED, request.snoozeEnabled)
            .putExtra(EXTRA_SNOOZE_DURATION_MINUTES, request.snoozeDurationMinutes)
            .putExtra(EXTRA_SNOOZE_COUNT, request.snoozeCount)
            .putExtra(EXTRA_SNOOZE_MAX_COUNT, request.snoozeMaxCount)
            .putExtra(EXTRA_BACKGROUND_TYPE, request.backgroundType.name)
            .putExtra(EXTRA_BACKGROUND_PRESET_ID, request.backgroundPresetId)
            .putExtra(EXTRA_BACKGROUND_IMAGE_URI, request.backgroundImageUri)
            .putExtra(EXTRA_BACKGROUND_IMAGE_IS_DARK, request.backgroundImageIsDark)
    }
}
