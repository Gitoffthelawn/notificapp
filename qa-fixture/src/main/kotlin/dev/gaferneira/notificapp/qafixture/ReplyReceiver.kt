package dev.gaferneira.notificapp.qafixture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.RemoteInput

/**
 * Receives the text typed (or sent by Notificapp's Send reply action) into the `Reply` action of a reply-able message.
 * Makes it observable without UI: logs `Reply received for <marker>: <text>` (tag `QaFixture`), updates the same
 * notification to `Replied: <text>`, and stores it for the activity's status line.
 */
class ReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_TEXT)?.toString() ?: return
        val marker = intent.getStringExtra(EXTRA_MARKER).orEmpty()
        Log.i(TAG, "Reply received for $marker: $text")
        val title = intent.getStringExtra(EXTRA_TITLE) ?: QaNotifier.REPLY_TITLE
        QaNotifier(context).showReplied(intent.getIntExtra(EXTRA_ID, 0), text, title)
        InteractionStatus.store(context, "Last reply: $marker: $text")
    }

    companion object {
        const val TAG = "QaFixture"
        const val EXTRA_ID = "notification_id"
        const val EXTRA_MARKER = "marker"
        const val EXTRA_TITLE = "title"
        const val KEY_TEXT = "reply_text"
    }
}
