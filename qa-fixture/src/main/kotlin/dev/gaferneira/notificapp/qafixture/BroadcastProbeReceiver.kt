package dev.gaferneira.notificapp.qafixture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/** Records the extras sent to the fixture by a broadcast action. */
class BroadcastProbeReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION") // The probe reports extras without assuming their value types.
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != ACTION) return

        val extras = intent.extras
        val keys = extras?.keySet().orEmpty().sorted()
        val values = keys.associateWith { key ->
            extras?.get(key).toString().replace("\r", "\\r").replace("\n", "\\n")
        }
        val payload = keys.joinToString { key -> "$key=${values.getValue(key)}" }
        Log.i("QaFixture", "Broadcast received: $action extras=$payload")

        val displayOrder = listOf("title", "text").filter(values::containsKey) + (keys - setOf("title", "text"))
        val status = displayOrder.joinToString { key -> "$key=${values.getValue(key)}" }
        InteractionStatus.store(context, "Broadcast: $status")
    }

    private companion object {
        const val ACTION = "dev.gaferneira.notificapp.qafixture.BROADCAST_PROBE"
    }
}
