package dev.gaferneira.notificapp.core.notification.action.quickactions

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.core.notification.action.ClipboardController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/** Copies the resolved text and removes the companion after a successful copy. */
@AndroidEntryPoint
class QuickActionCopyReceiver : BroadcastReceiver() {
    @Inject
    lateinit var clipboardController: ClipboardController

    @Inject
    lateinit var notifier: CompanionNotifier

    @Inject
    @Dispatcher(DispatcherType.Main)
    lateinit var mainDispatcher: CoroutineDispatcher

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val originalKey = intent.getStringExtra(EXTRA_ORIGINAL_KEY)
        val text = intent.getStringExtra(EXTRA_COPY_TEXT)
        if (originalKey.isNullOrBlank() || text.isNullOrBlank()) return

        val pendingResult = goAsync()
        CoroutineScope(mainDispatcher).launch {
            try {
                runCatching {
                    clipboardController.copy(text)
                    notifier.cancel(originalKey)
                }.onFailure { e ->
                    if (e is CancellationException) throw e
                    Timber.e(e, "Failed to handle quick action copy")
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
