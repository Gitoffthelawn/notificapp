package dev.gaferneira.notificapp.core.notification.action.alarm

import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Owns one timeout, serialized with service commands on the main dispatcher. */
class AlarmTimeoutScheduler @Inject constructor(
    @Dispatcher(DispatcherType.Main) dispatcher: CoroutineDispatcher,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private var job: Job? = null

    fun start(seconds: Int, onTimeout: () -> Unit) {
        cancel()
        if (seconds <= 0) return
        job = scope.launch {
            delay(seconds * 1_000L)
            onTimeout()
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
    }

    fun close() {
        scope.cancel()
        job = null
    }
}
