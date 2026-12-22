package dev.gaferneira.notificapp.qafixture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Posts the `post_open` notification without showing any fixture screen, so a check can go Home or lock first. */
class PostOpenReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notifier = QaNotifier(context.applicationContext)
        notifier.ensureChannel()
        notifier.scheduleOpen(
            title = intent.getStringExtra(MainActivity.EXTRA_TITLE).orEmpty(),
            text = intent.getStringExtra(MainActivity.EXTRA_TEXT).orEmpty(),
            marker = intent.getStringExtra(MainActivity.EXTRA_MARKER).orEmpty(),
            delay = "0",
        )
    }
}
