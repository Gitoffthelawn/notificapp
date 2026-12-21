package dev.gaferneira.notificapp.core.notification.action.quickactions

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Events
import dev.gaferneira.notificapp.MainActivity

internal const val EXTRA_NOTIFICATION_ID = "dev.gaferneira.notificapp.extra.QUICK_ACTION_NOTIFICATION_ID"
internal const val EXTRA_COPY_TEXT = "dev.gaferneira.notificapp.extra.QUICK_ACTION_COPY_TEXT"
internal const val EXTRA_ORIGINAL_KEY = "dev.gaferneira.notificapp.extra.QUICK_ACTION_ORIGINAL_KEY"

internal class AndroidOriginalContentIntent(
    val pendingIntent: PendingIntent,
) : OriginalContentIntent

/** Maps Share to the inner intent so the resolver checks actual share targets. */
internal fun QuickActionTarget.toIntent(context: Context): Intent = when (this) {
    is QuickActionTarget.InsertCalendarEvent ->
        Intent(Intent.ACTION_INSERT, Events.CONTENT_URI)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginEpochMillis)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endEpochMillis)
            .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, allDay)
            .putExtra(Events.TITLE, title)
    is QuickActionTarget.View -> {
        val data = Uri.parse(uri).normalizeScheme()
        Intent(if (data.scheme == "tel") Intent.ACTION_DIAL else Intent.ACTION_VIEW, data)
    }
    is QuickActionTarget.ShareText ->
        Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)
    is QuickActionTarget.CopyText ->
        Intent(context, QuickActionCopyReceiver::class.java)
            .putExtra(EXTRA_COPY_TEXT, text)
    QuickActionTarget.OpenDetails -> Intent(context, MainActivity::class.java)
}
