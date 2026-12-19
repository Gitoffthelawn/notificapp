package dev.gaferneira.notificapp.core.notification.action.alarm

import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.domain.model.normalizeAlarmRepeatIntervalSeconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Re-triggers a ringing alarm every N seconds (the "repeat reminder") until [cancel] is called.
 *
 * Time is driven purely by coroutine `delay` on the injected dispatcher (ADR 008), so tests can use
 * a `StandardTestDispatcher` and virtual time. One instance is owned per [AlarmService]; only one
 * repeat loop runs at a time (a new [start] replaces the previous one).
 *
 * Runs on the main dispatcher on purpose: [AlarmService] handles its commands (Dismiss, Snooze,
 * stop) on the main thread too, so `onRepeat` is serialized with them. A [cancel] from the main
 * thread is therefore always honoured before a pending tick resumes from `delay`, and a repeat can
 * never ring once more after the user dismissed the alarm.
 */
class AlarmRepeatScheduler @Inject constructor(
    @Dispatcher(DispatcherType.Main) dispatcher: CoroutineDispatcher,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private var job: Job? = null

    /**
     * Calls [onRepeat] every [intervalSeconds] (normalized to the allowed range) until cancelled.
     * The first call happens one interval after [start], since the caller rings once itself. An
     * interval of `0` (or negative) means "off": nothing is scheduled and any loop is cancelled.
     */
    @Synchronized
    fun start(intervalSeconds: Int, awaitPass: suspend () -> Unit = {}, onRepeat: () -> Unit) {
        job?.cancel()
        job = null
        val interval = normalizeAlarmRepeatIntervalSeconds(intervalSeconds)
        if (interval <= 0) return
        job = scope.launch {
            while (isActive) {
                awaitPass()
                delay(interval * MS_PER_SECOND)
                onRepeat()
            }
        }
    }

    /** Stops the repeat loop; safe to call when nothing is scheduled. */
    @Synchronized
    fun cancel() {
        job?.cancel()
        job = null
    }

    /** Cancels the loop and releases the scope; the scheduler must not be reused afterwards. */
    @Synchronized
    fun close() {
        job = null
        scope.cancel()
    }

    private companion object {
        const val MS_PER_SECOND = 1_000L
    }
}
