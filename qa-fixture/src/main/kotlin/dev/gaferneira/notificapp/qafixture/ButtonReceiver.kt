package dev.gaferneira.notificapp.qafixture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/** Records a tap on Mark as read or Archive and updates the source notification. */
class ButtonReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val marker = intent.getStringExtra(EXTRA_MARKER) ?: return
        val label = intent.getStringExtra(EXTRA_LABEL) ?: return
        val id = intent.getIntExtra(EXTRA_ID, -1)
        if (id < 0) return

        Log.i("QaFixture", "Button tapped for $marker: $label")
        QaNotifier(context).showTapped(id, label)
        InteractionStatus.store(context, "Last button tap: $marker: $label")
    }

    companion object {
        const val EXTRA_ID = "notification_id"
        const val EXTRA_MARKER = "marker"
        const val EXTRA_LABEL = "button_label"
    }
}
