package dev.gaferneira.notificapp.core.notification.action.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.domain.model.VibrationPattern
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Plays a looping alarm sound via [MediaPlayer] and vibrates with a repeating pattern via the
 * platform [Vibrator], holding alarm audio focus for the duration.
 *
 * Bound as a [Singleton] (see `core/di/ActionModule`) so that [stop] — invoked from the alarm
 * foreground service when the user dismisses or snoozes — acts on the very same player and
 * vibration that [play]/[vibrate] started. A per-injection instance would leak an unstoppable ring.
 *
 * [MediaPlayer] with `isLooping` is used instead of `Ringtone.setLooping` so a single code path
 * loops uniformly across the app's whole supported range (minSdk 26); `Ringtone` looping requires
 * API 28.
 */
@Singleton
class AndroidAlarmPlayer @Inject constructor(
    @ApplicationContext private val context: Context,
    @Dispatcher(DispatcherType.Main) mainDispatcher: CoroutineDispatcher,
    @Dispatcher(DispatcherType.IO) ioDispatcher: CoroutineDispatcher,
) : AlarmPlayer {

    private val scope = CoroutineScope(SupervisorJob() + mainDispatcher)
    private val preparer = LatestOnlyPreparer<PreparedSound>(scope, ioDispatcher)

    private val audioManager: AudioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    private val alarmAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private var mediaPlayer: MediaPlayer? = null
    private var soundCompletion = CompletableDeferred<Unit>().apply { complete(Unit) }
    private var preparationDone = CompletableDeferred<Unit>().apply { complete(Unit) }
    private var focusRequest: AudioFocusRequest? = null

    @Synchronized
    override fun play(soundUri: String?, loop: Boolean, onResult: (AlarmSoundResult) -> Unit) {
        stopSound()
        soundCompletion = CompletableDeferred()
        preparationDone = CompletableDeferred()
        preparer.start(
            prepare = { prepareSound(soundUri) },
            release = { it.player.release() },
            onReady = { prepared ->
                val result = if (prepared == null) {
                    soundCompletion.complete(Unit)
                    AlarmSoundResult.FAILED
                } else {
                    startPreparedSound(prepared, soundUri, loop)
                }
                preparationDone.complete(Unit)
                onResult(result)
            },
        )
    }

    private fun prepareSound(soundUri: String?): PreparedSound? {
        val candidates = alarmSoundCandidates(
            customUri = soundUri,
            actualDefaultUri = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)?.toString(),
            builtInDefaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.toString(),
        )
        return candidates.firstNotNullOfOrNull { candidate ->
            preparePlayer(candidate)?.let { PreparedSound(candidate, it) }
        }
    }

    private fun startPreparedSound(prepared: PreparedSound, soundUri: String?, loop: Boolean): AlarmSoundResult {
        val (uri, player) = prepared
        requestAudioFocus()
        mediaPlayer = player
        player.isLooping = loop
        if (!loop) player.setOnCompletionListener { scope.launch { onSoundCompleted(it) } }
        player.setOnErrorListener { failedPlayer, _, _ ->
            scope.launch { onSoundCompleted(failedPlayer) }
            true
        }
        player.start()
        return if (soundUri != null && uri != soundUri) {
            Timber.w("Custom alarm sound was unreadable; playing the default alarm sound")
            AlarmSoundResult.FELL_BACK_TO_DEFAULT
        } else {
            AlarmSoundResult.PLAYED
        }
    }

    private fun preparePlayer(uri: String): MediaPlayer? {
        var player: MediaPlayer? = null
        return runCatching {
            MediaPlayer().also { player = it }.apply {
                setAudioAttributes(alarmAudioAttributes)
                setDataSource(context, Uri.parse(uri))
                prepare()
            }
        }.onFailure { e ->
            player?.release()
            Timber.w(e, "Failed to prepare alarm sound for URI: $uri")
        }.getOrNull()
    }

    @Synchronized
    override fun vibrate(pattern: VibrationPattern, repeat: Boolean) {
        val vibrator = resolveVibrator()
        if (!vibrator.hasVibrator()) return

        // Repeating waveform: wait, buzz, pause, then loop back to repeatIndex until cancelled.
        // A single-cycle pass (-1) is used by the repeat reminder, which re-triggers on its own.
        vibrator.vibrate(VibrationEffect.createWaveform(pattern.timings, if (repeat) pattern.repeatIndex else NO_REPEAT))
    }

    override suspend fun awaitSoundCompletion() {
        val completion = soundCompletion
        preparationDone.await()
        if (soundCompletion !== completion) return

        val limitMs = alarmSoundPassLimitMs(mediaPlayer?.durationOrUnknown() ?: 0)
        if (withTimeoutOrNull(limitMs) { completion.await() } == null) {
            Timber.w("Alarm sound pass did not complete within $limitMs ms; stopping it")
            if (soundCompletion === completion) stopSound()
        }
    }

    private fun MediaPlayer.durationOrUnknown(): Int = runCatching { duration }.getOrDefault(-1)

    @Synchronized
    override fun stop() {
        preparer.invalidate()
        stopSound()
        resolveVibrator().cancel()
    }

    @Synchronized
    private fun onSoundCompleted(player: MediaPlayer) {
        // Single-pass playback finished: free the player and audio focus until the next repeat.
        if (mediaPlayer === player) stopSound()
    }

    private fun stopSound() {
        mediaPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) player.stop()
            }
            player.release()
        }
        mediaPlayer = null
        abandonAudioFocus()
        soundCompletion.complete(Unit)
        preparationDone.complete(Unit)
    }

    private fun requestAudioFocus() {
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(alarmAudioAttributes)
            .build()
        focusRequest = request
        audioManager.requestAudioFocus(request)
    }

    private fun abandonAudioFocus() {
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        focusRequest = null
    }

    private fun resolveVibrator(): Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        manager.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    private data class PreparedSound(val uri: String, val player: MediaPlayer)

    private companion object {
        const val NO_REPEAT = -1
    }
}
