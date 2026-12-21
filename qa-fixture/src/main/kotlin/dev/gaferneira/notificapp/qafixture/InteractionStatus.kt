package dev.gaferneira.notificapp.qafixture

import android.content.Context

/** Stores a receiver's status line until the fixture screen next resumes. */
internal object InteractionStatus {
    private const val PREFS = "qa_fixture"
    private const val KEY_PENDING_STATUS = "pending_status"

    fun store(context: Context, status: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_PENDING_STATUS, status)
            .apply()
    }

    fun consume(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val status = prefs.getString(KEY_PENDING_STATUS, null) ?: return null
        prefs.edit().remove(KEY_PENDING_STATUS).apply()
        return status
    }
}
