package dev.gaferneira.notificapp.core.notification.outbound

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

@Singleton
class ForwardingIndicatorMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val reconcile: Provider<ReconcileForwardingIndicatorUseCase>,
    @Dispatcher(DispatcherType.IO) ioDispatcher: CoroutineDispatcher,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val calendarReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            launchReconcile { it() }
        }
    }

    /** Starts observing off the main thread, including initialization of the encrypted database. */
    fun start() {
        // Only the system can send these protected broadcasts, so no exported flag is needed.
        context.registerReceiver(
            calendarReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            },
        )
        launchReconcile { it.observeRules() }
    }

    private fun launchReconcile(block: suspend (ReconcileForwardingIndicatorUseCase) -> Unit) {
        scope.launch {
            runCatching { block(reconcile.get()) }
                .onFailure {
                    ensureActive()
                    Timber.e(it, "Forwarding indicator update failed")
                }
        }
    }
}
